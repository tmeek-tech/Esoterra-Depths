#!/usr/bin/env python3
"""Quick test: runs only the unit tests a change touches, instead of the whole suite (over 20 minutes on Fizywig, an
hour or more in the cloud).

What it runs, for the files changed since this branch left dev (or main, for a fix to a release; committed, staged,
unstaged and new):
  - every test class that ran code from a changed file the last time it ran (the test map, below),
  - every test class that names a changed class in its compiled code (or, before a compile, in its source),
  - every test class that reads a changed resource (its path, or a file name like it, in the test's strings),
  - a changed test class itself,
  - the guards: CommonClassesTest when any Java code changed (no client type in common code), and, when the generator
    or the data changed, a check that tools/gen_data.py still writes exactly the data in the repo (run in a scratch copy,
    the repo is not touched) and tools/check_data.py.
Classes whose tests are all tagged slow are left out unless --slow is given.

The test map: every run (unless --no-record) runs the tests under JaCoCo's agent (the build's -PtestMap) and keeps,
for each test class, the source files whose code it ran, each with a hash of the file then, and how long it took.
The map is shared by every cloud thread in project files (QUICKTEST_MAP sets another path), so each run makes it
fresher. A test class the map has never seen is still picked by the classes it names. --catch-up also picks the test
classes whose recorded files changed since they last ran (other threads' merges): use it before handing over a build.
A whole map comes from one full recording run (--all, or the same Gradle line on Fizywig and --import).
A test class tagged unrecorded (@Tag("unrecorded"): the big world-generation tests, which JaCoCo's agent makes 3 to
25 times slower, GalleriesFieldTest 139 s plain and 17 minutes recorded) is left out of recording runs by the build
and runs in a Gradle run of its own without the agent. The map keeps what it ran when a recording last caught it
(--record-all records them too, minutes each), hashed again at each run; with none it is picked by the classes it
names.

Usage (from the repo root or anywhere):
  python3 tools/quicktest.py                 pick the tests the changes touch, run them, record what they ran
  python3 tools/quicktest.py --plan          only show the pick and why, with the time each took last
  python3 tools/quicktest.py --since REF     changes since REF instead of since this branch left dev (or main)
  python3 tools/quicktest.py --files A B     as if A and B had changed (repo-relative paths)
  python3 tools/quicktest.py --area creature [--area world/lava]   every test class under those test packages
  python3 tools/quicktest.py --tests SkeinGaitTest 'Giant*'          these test classes (simple names, globs)
  python3 tools/quicktest.py --catch-up      also the tests whose recorded code changed since they last ran
  python3 tools/quicktest.py --all           the whole suite (slow tests left out), recording all of it
  python3 tools/quicktest.py --status        how much of the suite the map knows, and how fresh it is
  python3 tools/quicktest.py --import DIR    merge a recording made elsewhere (DIR holds classes/ and test-results/)
Options: --slow (include slow-tagged tests), --record-all (record the tests tagged unrecorded too), --heap 4g (test
  JVM heap; default 4g when 9 GB are free, else 2g), --no-record (run without JaCoCo), --warm (keep a Gradle daemon
  for the next run; ./gradlew --stop ends it), --rerun (run even what Gradle has up to date), --compile (compile before
  picking), --gradle-arg ARG (repeatable).
Exit: 0 all picked tests passed (or nothing to run), 1 a test or a guard failed, 2 the tool or the build failed.
"""
import argparse
import datetime
import fnmatch
import hashlib
import json
import os
import re
import shutil
import struct
import subprocess
import sys
import tempfile
import time
import xml.etree.ElementTree as ET
from pathlib import Path

# ---------------------------------------------------------------------------------------------------- this repo
ROOT = Path(__file__).resolve().parent.parent
MOD_PACKAGE = "com/explorationremix/"              # the mod's classes, by VM name
MAIN_JAVA, TEST_JAVA = "src/main/java/", "src/test/java/"
RESOURCES = "src/main/resources/"
MAIN_CLASSES = ROOT / "build/classes/java/main"
TEST_CLASSES = ROOT / "build/classes/java/test"
RESULTS = ROOT / "build/test-results/test"
RECORDS = ROOT / "build/test-map/classes"          # TestMapListener's output under -PtestMap
RUN_LOG = ROOT / "build/test-map/last-run.log"
SHARED_MAP = Path("/mnt/project-files/exploration-remix/test-map/depths-test-map.json")
LOCAL_MAP = ROOT / "build/test-map/test-map.json"
GUARD_JAVA = "com.explorationremix.CommonClassesTest"   # bytecode check that common code names no client type
NOT_DEPS = ("com/explorationremix/testmap/",)       # the recorder itself
TEST_ANNOTATIONS = re.compile(r"@(Test|ParameterizedTest|RepeatedTest|TestFactory|TestTemplate)\b")
SLOW_TAG = re.compile(r'@Tag\(\s*"slow"\s*\)')
UNRECORDED_TAG = re.compile(r'@Tag\(\s*"unrecorded"\s*\)')   # too heavy under JaCoCo: run without the agent
BASE_BRANCHES = ("origin/dev", "dev", "origin/main", "main")   # work branches from dev, a fix to a release from main
LONG_RUN = 600                                      # seconds: past this, the standing rule sends a run to Fizywig


def rel(p):
    return Path(p).resolve().relative_to(ROOT).as_posix()


def say(*a):
    print(*a, flush=True)


# ---------------------------------------------------------------------------------------------------- git
def git(*args, check=True):
    r = subprocess.run(["git", *args], cwd=ROOT, capture_output=True, text=True)
    if check and r.returncode != 0:
        raise RuntimeError(f"git {' '.join(args)}: {r.stderr.strip()}")
    return r.stdout


def merge_base(ref=None):
    """The commit the changes are counted from, and what it is: REF itself if given, else where this branch left dev,
    or main for a fix to a release: of the merge bases with those branches, the nearest (fewest commits behind HEAD;
    on a tie dev's)."""
    if ref:
        return git("rev-parse", "--verify", ref + "^{commit}").strip(), ref
    best = None
    for b in BASE_BRANCHES:
        r = subprocess.run(["git", "merge-base", "HEAD", b], cwd=ROOT, capture_output=True, text=True)
        if r.returncode != 0:
            continue
        base = r.stdout.strip()
        ahead = int(git("rev-list", "--count", base + "..HEAD").strip())
        if best is None or ahead < best[0]:
            best = (ahead, base, b.split("/")[-1])
    if best is None:
        raise RuntimeError("no dev or main branch to compare with: give --since REF")
    return best[1], "where this branch left " + best[2]


def changed_files(base):
    """Files changed since base: committed, staged, unstaged, deleted and new (renames as a delete and an add)."""
    out = set(git("diff", "--name-only", "--no-renames", base).split())
    out |= set(git("ls-files", "--others", "--exclude-standard").split())
    return sorted(f for f in out if f)


def head():
    return git("rev-parse", "--short", "HEAD").strip()


# ---------------------------------------------------------------------------------------------------- sources
def file_hash(path):
    p = ROOT / path
    if not p.is_file():
        return "gone"
    return hashlib.sha1(p.read_bytes()).hexdigest()[:12]


class Source:
    """A test source file: its class, whether it holds tests, whether they are all slow, and its words and strings."""

    def __init__(self, path):
        self.path = path
        self.fqn = path[len(TEST_JAVA):-len(".java")].replace("/", ".")
        self.simple = self.fqn.rsplit(".", 1)[-1]
        self.text = (ROOT / path).read_text(encoding="utf-8", errors="replace")
        code = re.sub(r"/\*.*?\*/|//[^\n]*", " ", self.text, flags=re.S)
        self.tests = len(TEST_ANNOTATIONS.findall(code))
        head_, _, body = code.partition("class " + self.simple)
        class_slow = bool(SLOW_TAG.search(head_[-400:]))
        method_slow = len(SLOW_TAG.findall(body))
        self.slow_only = self.tests > 0 and (class_slow or method_slow >= self.tests)
        self.unrecorded = bool(UNRECORDED_TAG.search(head_[-400:]))
        self.words = set(re.findall(r"\b[A-Z][A-Za-z0-9_]*\b", code))
        self.strings = re.findall(r'"((?:[^"\\\n]|\\.)*)"', self.text)


def test_sources():
    out = {}
    for p in sorted((ROOT / TEST_JAVA).rglob("*.java")):
        s = Source(rel(p))
        out[s.fqn] = s
    return out


def java_class_of(path):
    """com.x.Foo for src/(main|test)/java/com/x/Foo.java."""
    for root in (MAIN_JAVA, TEST_JAVA):
        if path.startswith(root) and path.endswith(".java"):
            return path[len(root):-5].replace("/", ".")
    return None


# ---------------------------------------------------------------------------------------------------- class files
def read_class(data):
    """(this class's VM name, its SourceFile, the mod classes its constant pool names), from a class file's bytes."""
    if data[:4] != b"\xca\xfe\xba\xbe":
        return None
    u2 = lambda i: struct.unpack_from(">H", data, i)[0]
    u4 = lambda i: struct.unpack_from(">I", data, i)[0]
    count, i, idx = u2(8), 10, 1
    utf8, class_ref = {}, {}
    while idx < count:
        tag = data[i]
        if tag == 1:
            n = u2(i + 1)
            utf8[idx] = data[i + 3:i + 3 + n].decode("utf-8", "replace")
            i += 3 + n
        elif tag == 7:
            class_ref[idx] = u2(i + 1)
            i += 3
        elif tag in (8, 16, 19, 20):
            i += 3
        elif tag == 15:
            i += 4
        elif tag in (3, 4, 9, 10, 11, 12, 17, 18):
            i += 5
        elif tag in (5, 6):
            i += 9
            idx += 1
        else:
            return None
        idx += 1
    this = utf8.get(class_ref.get(u2(i + 2)), "")
    i += 6
    i += 2 + 2 * u2(i)                                  # interfaces
    for _ in range(2):                                  # fields, then methods
        n = u2(i)
        i += 2
        for _ in range(n):
            a = u2(i + 6)
            i += 8
            for _ in range(a):
                i += 6 + u4(i + 2)
    source = None
    for _ in range(u2(i)):
        if utf8.get(u2(i + 2)) == "SourceFile":
            source = utf8.get(u2(i + 8))
        i += 6 + u4(i + 4)
    refs = set()
    for s in utf8.values():
        if MOD_PACKAGE in s:
            refs.update(re.findall(r"com/explorationremix/[A-Za-z0-9_/$]+", s))
    refs.discard(this)
    return this, source, refs


class ClassIndex:
    """The compiled classes of main and test: each class's source file, and the classes each test source names."""

    def __init__(self):
        self.source_of = {}          # VM name -> repo path of its .java
        self.names = {}              # repo path of a .java -> VM names its classes name
        self.ok = MAIN_CLASSES.is_dir() and TEST_CLASSES.is_dir()
        for root, java in ((MAIN_CLASSES, MAIN_JAVA), (TEST_CLASSES, TEST_JAVA)):
            if not root.is_dir():
                continue
            for p in root.rglob("*.class"):
                got = read_class(p.read_bytes())
                if not got:
                    continue
                this, source, refs = got
                pkg = this.rsplit("/", 1)[0] if "/" in this else ""
                src = f"{java}{pkg}/{source}" if source else f"{java}{this.split('$')[0]}.java"
                self.source_of[this] = src
                self.names.setdefault(src, set()).update(refs)

    def file_of(self, vm):
        """The source file of a class, by the index or by its name."""
        if vm in self.source_of:
            return self.source_of[vm]
        top = vm.split("$")[0]
        for java in (MAIN_JAVA, TEST_JAVA):
            if (ROOT / f"{java}{top}.java").is_file():
                return f"{java}{top}.java"
        return None

    def files_named_by(self, src):
        return {f for f in (self.file_of(c) for c in self.names.get(src, ())) if f and f != src}


# ---------------------------------------------------------------------------------------------------- the map
def map_path():
    env = os.environ.get("QUICKTEST_MAP")
    if env:
        return Path(env)
    return SHARED_MAP if SHARED_MAP.parent.parent.is_dir() else LOCAL_MAP


def load_map(path):
    try:
        with open(path, encoding="utf-8") as f:
            m = json.load(f)
        if m.get("format") == 1:
            return m
    except (OSError, ValueError):
        pass
    return {"format": 1, "tests": {}}


def save_map(path, updates):
    """Writes the new entries over the map as it is now on disk (another thread may have written since it was read)."""
    path.parent.mkdir(parents=True, exist_ok=True)
    m = load_map(path)
    m["tests"].update(updates)
    m["updated"] = now()
    tmp = path.with_name(f".{path.name}.{os.getpid()}.tmp")
    tmp.write_text(json.dumps(m, indent=1, sort_keys=True), encoding="utf-8")
    os.replace(tmp, path)


def now():
    return datetime.datetime.now(datetime.timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")


# ---------------------------------------------------------------------------------------------------- the pick
class Pick:
    def __init__(self):
        self.why = {}                # test fqn -> reasons

    def add(self, fqn, reason):
        r = self.why.setdefault(fqn, [])
        if reason not in r:
            r.append(reason)


def resource_hits(src, changed_res):
    """The changed files a test reads, by the strings in its code:
      - a string that ends a changed file's path, with a name before its extension ("lang/en_us.json", "plants.py");
      - a folder string (three or more slashes) that a changed file's path starts with, when the rest of that path
        starts with another of its strings: ASSETS = ".../assets/esoterra_depths" with "textures/particle/" reads the
        particle textures, not every asset;
      - for a file under src/main/resources, its name (without a numbered variant) as an id or a part of one, as in
        "esoterra_depths:glowbell" or "block/glowbell" (strings with spaces, messages, are not ids)."""
    hits = []
    strings = [t.strip() for t in src.strings if len(t.strip()) >= 4]
    subpaths = [t for t in strings if "/" in t and " " not in t]
    for f in changed_res:
        under = f[len(RESOURCES):] if f.startswith(RESOURCES) else f
        stem = re.sub(r"(_\d+)?(\.png\.mcmeta|\.\w+)$", "", under.rsplit("/", 1)[-1])
        for t in strings:
            named = re.search(r"\w{2,}\.(json|png|py|ogg|nbt|mcmeta|toml|txt)$", t)
            if named and (f.endswith(t) or under.endswith(t)) and (len(t) == len(f) or f[-len(t) - 1] in "/" or
                                                                    under == t or f.endswith("/" + t)):
                hits.append(f)
                break
            if t.count("/") >= 3 and " " not in t:
                root = t.rstrip("/") + "/"
                for path in (f, under):
                    if path.startswith(root):
                        rest = path[len(root):]
                        if any(rest.startswith(u.lstrip("/")) for u in subpaths if u is not t and not u.startswith(root)):
                            hits.append(f)
                            break
                else:
                    continue
                break
            if f.startswith(RESOURCES) and len(stem) >= 5 and " " not in t \
                    and re.search(r"(^|[/:_.])" + re.escape(stem) + r"($|[/:_.])", t):
                hits.append(f)
                break
    return hits


def pick_tests(args, sources, index, tmap, changed):
    pick = Pick()
    changed_java = [f for f in changed if f.endswith(".java") and f.startswith((MAIN_JAVA, TEST_JAVA))]
    changed_other = [f for f in changed if f not in changed_java]
    changed_set = set(changed)
    simple_of = {f: f.rsplit("/", 1)[-1][:-5] for f in changed_java}
    tests = {fqn: s for fqn, s in sources.items() if s.tests}

    for fqn, s in tests.items():
        if s.path in changed_set:
            pick.add(fqn, "the test changed")
        rec = tmap["tests"].get(fqn)
        if rec:
            ran = sorted(set(rec["deps"]) & changed_set - {s.path})
            if ran:
                pick.add(fqn, "ran " + ", ".join(Path(f).name for f in ran[:3]) + (" ..." if len(ran) > 3 else ""))
        if index.ok and s.path in index.names:
            named = sorted(index.files_named_by(s.path) & set(changed_java))
        else:                                            # before a compile: the simple names in its source
            named = sorted(f for f in changed_java if simple_of[f] in s.words and f != s.path)
        if named:
            pick.add(fqn, "names " + ", ".join(Path(f).stem for f in named[:3]) + (" ..." if len(named) > 3 else ""))
        hits = resource_hits(s, changed_other)
        if hits:
            pick.add(fqn, "reads " + ", ".join(Path(f).name for f in hits[:2]) + (" ..." if len(hits) > 2 else ""))
        if args.catch_up:
            if not rec:
                pick.add(fqn, "never recorded")
            else:
                moved = [f for f, h in rec["deps"].items() if file_hash(f) != h]
                if moved:
                    pick.add(fqn, "since its last run: " + ", ".join(Path(f).name for f in moved[:2])
                             + (" ..." if len(moved) > 2 else ""))

    if any(f.startswith(MAIN_JAVA) for f in changed) or any(f.endswith("mixins.json") for f in changed):
        if GUARD_JAVA in tests:
            pick.add(GUARD_JAVA, "guard: Java code changed")

    for a in args.area or []:
        pre = a.strip("/").replace("/", ".").replace("\\", ".")
        for fqn in tests:
            if fqn.startswith("com.explorationremix." + pre + "."):
                pick.add(fqn, "area " + a)
    for pat in args.tests or []:
        hit = False
        for fqn, s in tests.items():
            if fnmatch.fnmatchcase(s.simple, pat) or fnmatch.fnmatchcase(fqn, pat):
                pick.add(fqn, "asked for")
                hit = True
        if not hit:
            say(f"  no test class matches {pat}")
    if args.all:
        for fqn in tests:
            pick.add(fqn, "the whole suite")

    left_slow = sorted(f for f in pick.why if tests[f].slow_only) if not args.slow else []
    for f in left_slow:
        del pick.why[f]
    return pick, left_slow


def untested(changed, tmap, index, sources):
    """Changed main classes no recorded test ran and no test names: worth a word, since nothing here checks them."""
    ran = set()
    for rec in tmap["tests"].values():
        ran.update(rec["deps"])
    named = set()
    if index.ok:
        for s in sources.values():
            if s.tests:
                named |= index.files_named_by(s.path)
    out = []
    for f in changed:
        if f.startswith(MAIN_JAVA) and f.endswith(".java") and (ROOT / f).is_file() and f not in ran and f not in named:
            out.append(f)
    return out


# ---------------------------------------------------------------------------------------------------- guards
def check_generated(changed):
    """When the generator or its output changed: run tools/gen_data.py in a scratch copy (tools/ and the resources
    copied, the Java read where it is) and list every file it would write differently or remove, so data written by
    hand (which the next run of the generator wipes) or a generator change not yet run shows now."""
    gen = ROOT / "tools/gen_data.py"
    if not gen.is_file() or not any(f.startswith(("tools/", RESOURCES)) for f in changed):
        return None
    with tempfile.TemporaryDirectory(prefix="quicktest-gen-") as tmp:
        t = Path(tmp)
        shutil.copytree(ROOT / "tools", t / "tools", ignore=shutil.ignore_patterns("__pycache__"))
        shutil.copytree(ROOT / RESOURCES, t / RESOURCES)
        (t / "src/main").mkdir(parents=True, exist_ok=True)
        os.symlink(ROOT / MAIN_JAVA, t / MAIN_JAVA.rstrip("/"))
        r = subprocess.run([sys.executable, "-I", str(t / "tools/gen_data.py")], cwd=t, capture_output=True, text=True)
        if r.returncode != 0:
            return ["gen_data.py failed:"] + (r.stdout + r.stderr).strip().splitlines()[-12:]
        diffs = []
        a, b = ROOT / RESOURCES, t / RESOURCES
        names = {p.relative_to(a).as_posix() for p in a.rglob("*") if p.is_file()}
        names |= {p.relative_to(b).as_posix() for p in b.rglob("*") if p.is_file()}
        for n in sorted(names):
            pa, pb = a / n, b / n
            if not pb.exists():
                diffs.append(f"removes   {RESOURCES}{n}")
            elif not pa.exists():
                diffs.append(f"adds      {RESOURCES}{n}")
            elif pa.read_bytes() != pb.read_bytes():
                diffs.append(f"rewrites  {RESOURCES}{n}")
        return diffs


def check_data():
    p = ROOT / "tools/check_data.py"
    if not p.is_file():
        return None
    r = subprocess.run([sys.executable, "-I", str(p)], cwd=ROOT, capture_output=True, text=True)
    return None if r.returncode == 0 else (r.stdout + r.stderr).strip().splitlines()[-12:]


# ---------------------------------------------------------------------------------------------------- running
def gradle_cmd():
    return [str(ROOT / ("gradlew.bat" if os.name == "nt" else "gradlew"))]


def default_heap():
    try:
        with open("/proc/meminfo") as f:
            free_kb = next(int(l.split()[1]) for l in f if l.startswith("MemAvailable:"))
        return "4g" if free_kb > 9 * 1024 * 1024 else None
    except (OSError, StopIteration, ValueError):
        return None


INTERESTING = re.compile(r"^(> Task :(compileJava|compileTestJava|test)\b|.* FAILED$|BUILD (SUCCESSFUL|FAILED)|FAILURE:|\* What went wrong|"
                         r"error:|.*\.java:\d+: error|Execution failed|Could not|> There were failing tests)")


def run_gradle(fqns, args, record, append=False):
    cmd = gradle_cmd() + ["--console=plain", "test"]
    for f in fqns:
        cmd += ["--tests", f]
    if record:
        cmd.append("-PtestMap")
    if args.slow:
        cmd.append("-PslowTests")
    if record and args.record_all:
        cmd.append("-PrecordAll")
    heap = args.heap or default_heap()
    if heap:
        cmd.append(f"-PtestHeap={heap}")
    if args.warm:
        cmd.append("--daemon")
    if args.rerun:
        cmd.append("--rerun")
    cmd += args.gradle_arg or []
    RUN_LOG.parent.mkdir(parents=True, exist_ok=True)
    say(f"\n$ {' '.join(Path(c).name if i == 0 else c for i, c in enumerate(cmd[:4]))} ... ({len(fqns)} classes"
        f"{', heap ' + heap if heap else ''}{', recording' if record else ''}); full log {rel(RUN_LOG)}")
    t0 = time.time()
    with open(RUN_LOG, "a" if append else "w", encoding="utf-8") as log:
        p = subprocess.Popen(cmd, cwd=ROOT, stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True, bufsize=1)
        tail = []
        for line in p.stdout:
            log.write(line)
            tail = (tail + [line.rstrip()])[-40:]
            if INTERESTING.match(line.strip()):
                say("  " + line.rstrip())
        p.wait()
    return p.returncode, time.time() - t0, tail


def read_results(fqns, since):
    """Per test class run after `since`: (tests, failed, skipped, seconds, [failures])."""
    out = {}
    for fqn in fqns:
        p = RESULTS / f"TEST-{fqn}.xml"
        if not p.is_file() or p.stat().st_mtime < since:
            continue
        try:
            root = ET.parse(p).getroot()
        except ET.ParseError:
            continue
        fails = []
        for case in root.iter("testcase"):
            for bad in list(case.findall("failure")) + list(case.findall("error")):
                msg = (bad.get("message") or bad.text or "").strip().splitlines()
                fails.append(f"{case.get('name')}: {msg[0][:220] if msg else bad.tag}")
        out[fqn] = (int(root.get("tests", 0)), int(root.get("failures", 0)) + int(root.get("errors", 0)),
                    int(root.get("skipped", 0)), float(root.get("time", 0)), fails)
    return out


def record(fqns, results, sources, index, since, rec_dir=RECORDS, commit=None):
    """Map entries for the test classes that ran and left a record (the classes they ran, as source files, hashed)."""
    updates = {}
    for fqn in fqns:
        p = rec_dir / f"{fqn}.classes"
        if fqn not in results or not p.is_file() or p.stat().st_mtime < since:
            continue
        deps = {sources[fqn].path} if fqn in sources else set()
        for vm in p.read_text(encoding="utf-8").split():
            if vm.startswith(NOT_DEPS):
                continue
            f = index.file_of(vm)
            if f:
                deps.add(f)
        tests, failed, skipped, secs, _ = results[fqn]
        updates[fqn] = {"when": now(), "commit": commit or head(), "seconds": None if secs is None else round(secs, 2),
                        "result": "unknown" if secs is None else
                        "failed" if failed else ("skipped" if tests == skipped else "passed"),
                        "deps": {f: file_hash(f) for f in sorted(deps)}}
    return updates


def record_plain(fqns, results, sources, known):
    """Map entries for test classes run without the agent (tagged unrecorded): their time and result, and what they
    ran as a recording once found it (a recording run with -PrecordAll), hashed again now that they passed or failed on
    this code; with none, their own source, and the pick finds them by the classes they name."""
    updates = {}
    for fqn in fqns:
        if fqn not in results:
            continue
        tests, failed, skipped, secs, _ = results[fqn]
        deps = set(known.get(fqn, {}).get("deps", ())) or ({sources[fqn].path} if fqn in sources else set())
        updates[fqn] = {"when": now(), "commit": head(), "seconds": round(secs, 2), "unrecorded": True,
                        "result": "failed" if failed else ("skipped" if tests == skipped else "passed"),
                        "deps": {f: file_hash(f) for f in sorted(deps)}}
    return updates


def compile_classes(args):
    """Compiles main and test code, so the pick can read the classes each test names (a few seconds when warm)."""
    cmd = gradle_cmd() + ["--console=plain", "testClasses"] + (["--daemon"] if args.warm else []) + (args.gradle_arg or [])
    say("compiling (testClasses) so the pick can read the compiled classes ...")
    r = subprocess.run(cmd, cwd=ROOT, capture_output=True, text=True)
    if r.returncode != 0:
        lines = (r.stdout + r.stderr).splitlines()
        say("\n".join("  " + l for l in lines if "error" in l.lower() or "FAILED" in l)[:4000] or "\n".join(lines[-30:]))
        return False
    return True


# ---------------------------------------------------------------------------------------------------- commands
def show_plan(pick, left_slow, tmap, sources, changed, base_note):
    if base_note:
        say(base_note)
    for f in changed[:25]:
        say("  " + f)
    if len(changed) > 25:
        say(f"  ... and {len(changed) - 25} more")
    total, unknown = 0.0, 0
    rows = []
    for fqn in sorted(pick.why, key=lambda f: sources[f].fqn):
        rec = tmap["tests"].get(fqn)
        secs = rec.get("seconds") if rec else None
        if secs is None:
            unknown += 1
        else:
            total += secs
        short = fqn.replace("com.explorationremix.", "")
        why = "; ".join(pick.why[fqn]) + ("; runs without JaCoCo (tagged unrecorded)" if sources[fqn].unrecorded else "")
        rows.append((short, "   ?  " if secs is None else f"{secs:5.0f} s", why))
    if rows:
        width = max(len(r[0]) for r in rows)
        say(f"\nTest classes to run ({len(rows)}, about {fmt_secs(total)} by their last runs"
            + (f", {unknown} never timed" if unknown else "") + "):")
        for short, secs, why in rows:
            say(f"  {short.ljust(width)}  {secs}  {why}")
    else:
        say("\nNo test class touches these changes.")
    if left_slow:
        say(f"Left out, all their tests are slow (--slow runs them): {', '.join(f.rsplit('.', 1)[-1] for f in left_slow)}")
    build = [f for f in changed if f in ("build.gradle", "settings.gradle", "gradle.properties")
             or f.startswith("gradle/")]
    if build and any(f != "gradle.properties" for f in build):
        say(f"Note: the build changed ({', '.join(build)}). A change to dependencies or to how tests run can touch "
            "any test; --all runs them all.")
    if total > LONG_RUN:
        say(f"Over {LONG_RUN // 60} minutes: the standing rule runs this on Fizywig (see the tool's doc, --import).")
    return total


def fmt_secs(s):
    return f"{s:.0f} s" if s < 90 else f"{s / 60:.1f} min"


def cmd_status(tmap, sources, path):
    tests = {f: s for f, s in sources.items() if s.tests}
    rec = tmap["tests"]
    plain = sorted(f for f in tests if tests[f].unrecorded)
    known = [f for f in tests if f in rec and not tests[f].unrecorded]
    stale = [f for f in known if any(file_hash(d) != h for d, h in rec[f]["deps"].items())]
    say(f"test map: {path}" + ("" if path.exists() else " (none yet)"))
    say(f"  {len(known)} of {len(tests)} test classes recorded, {len(stale)} with code changed since their last run")
    if known:
        whens = sorted(rec[f]["when"] for f in known)
        say(f"  recorded {whens[0]} to {whens[-1]}; their last runs add up to "
            f"{fmt_secs(sum(rec[f].get('seconds') or 0 for f in known))}"
            + (f" ({sum(1 for f in known if rec[f].get('seconds') is None)} not timed)"
               if any(rec[f].get('seconds') is None for f in known) else ""))
        failed = [f for f in known if rec[f].get("result") == "failed"]
        if failed:
            say("  failed when last run: " + ", ".join(f.rsplit(".", 1)[-1] for f in failed))
        slowest = sorted(known, key=lambda f: -(rec[f].get("seconds") or 0))[:6]
        say("  slowest: " + ", ".join(f"{f.rsplit('.', 1)[-1]} {fmt_secs(rec[f].get('seconds') or 0)}" for f in slowest))
    if plain:
        def plain_note(f):
            e = rec.get(f)
            if not e:
                return f.rsplit(".", 1)[-1] + " (not run here yet)"
            ran = "what it ran recorded" if len(e["deps"]) > 1 else "nothing recorded"
            last = f", {fmt_secs(e['seconds'])} when last run" if e.get("seconds") is not None else ""
            return f"{f.rsplit('.', 1)[-1]} ({ran}{last})"
        say(f"  run without the agent ({len(plain)}, tagged unrecorded): " + ", ".join(plain_note(f) for f in plain))
    never = sorted(f.rsplit(".", 1)[-1] for f in tests
                   if f not in rec and not tests[f].slow_only and not tests[f].unrecorded)
    if never:
        say(f"  never recorded ({len(never)}): " + ", ".join(never[:30]) + (" ..." if len(never) > 30 else ""))


def cmd_import(directory, sources, index, path):
    d = Path(directory)
    rec_dir = d / "classes" if (d / "classes").is_dir() else d
    res_dir = d / "test-results" if (d / "test-results").is_dir() else d
    global RESULTS
    RESULTS = res_dir
    fqns = sorted(p.name[:-len(".classes")] for p in rec_dir.glob("*.classes"))
    have = load_map(path)["tests"]
    keep = [f for f in fqns if f in have]                # recorded here since: newer than what comes in
    fqns = [f for f in fqns if f not in have]
    # A run stopped before its end leaves no XML of its own (Gradle writes them when the test task ends): an XML older
    # than the record is another run's. Then the time is the gap since the record before it (the classes run one at a
    # time and each record is written as its class ends; the first has no gap), and the result is unknown; for a class
    # tagged unrecorded, which quick runs run without the agent, the other run's time if it was one without it.
    mtime = {f: (rec_dir / f"{f}.classes").stat().st_mtime for f in fqns}
    order = sorted(fqns, key=lambda f: mtime[f])
    gap = {f: mtime[f] - mtime[order[i - 1]] for i, f in enumerate(order) if i > 0}
    xml = read_results(fqns, 0)
    results = {}
    for f in fqns:
        x = xml.get(f)
        if x and (RESULTS / f"TEST-{f}.xml").stat().st_mtime >= mtime[f] - 60:
            results[f] = x
        elif f in sources and sources[f].unrecorded:
            results[f] = (0, 0, 0, x[3] if x else None, [])
        else:
            results[f] = (0, 0, 0, gap.get(f), [])
    updates = record(fqns, results, sources, index, 0, rec_dir)
    for f, e in updates.items():                         # a time from the gaps or another run: the result is unknown
        if results[f][0] == 0:
            e["result"] = "unknown"
    save_map(path, updates)
    timed = sum(1 for f in updates if updates[f]["result"] != "unknown")
    say(f"imported {len(updates)} test classes into {path} ({timed} with the recording's own results; hashed "
        f"against this checkout, {head()}: import on the commit the recording ran on)"
        + (f"; kept {len(keep)} recorded here since: {', '.join(f.rsplit('.', 1)[-1] for f in keep)}" if keep else ""))
    return 0


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__.split("\n\n")[0], formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--plan", action="store_true", help="show the pick, run nothing")
    ap.add_argument("--since", metavar="REF", help="count changes from REF (default: where this branch left dev or main)")
    ap.add_argument("--files", nargs="+", metavar="PATH", help="as if these files had changed")
    ap.add_argument("--area", action="append", metavar="PKG", help="every test class under this test package")
    ap.add_argument("--tests", nargs="+", metavar="NAME", help="these test classes (simple names, full names, globs)")
    ap.add_argument("--catch-up", action="store_true", help="also tests whose recorded code changed since they ran")
    ap.add_argument("--all", action="store_true", help="the whole suite (slow-tagged left out unless --slow)")
    ap.add_argument("--status", action="store_true", help="what the test map knows")
    ap.add_argument("--import", dest="import_dir", metavar="DIR", help="merge a recording made elsewhere")
    ap.add_argument("--slow", action="store_true", help="include slow-tagged tests (-PslowTests)")
    ap.add_argument("--heap", metavar="SIZE", help="test JVM heap, e.g. 4g")
    ap.add_argument("--no-record", action="store_true", help="run without JaCoCo; the map is not updated")
    ap.add_argument("--record-all", action="store_true",
                    help="record the test classes tagged unrecorded too (-PrecordAll: minutes each under JaCoCo)")
    ap.add_argument("--warm", action="store_true", help="use (and keep) a Gradle daemon")
    ap.add_argument("--compile", action="store_true", help="compile first, so the pick reads up-to-date classes")
    ap.add_argument("--rerun", action="store_true", help="run the picked tests even if Gradle has them up to date")
    ap.add_argument("--gradle-arg", action="append", metavar="ARG", help="passed on to Gradle")
    args = ap.parse_args(argv)

    path = map_path()
    tmap = load_map(path)
    sources = test_sources()

    if args.status:
        cmd_status(tmap, sources, path)
        return 0

    if args.compile and not args.import_dir:
        if not compile_classes(args):
            say("the code does not compile: fix that first")
            return 2
    # The classes compiled last time are enough to see which classes a test names: a test whose own code names
    # something new has changed itself, and is picked for that. With none compiled, its source's words stand in.
    index = ClassIndex()
    if args.import_dir:
        return cmd_import(args.import_dir, sources, index, path)

    explicit = args.area or args.tests or args.all
    if args.files:
        changed, note = sorted(args.files), f"As if changed ({len(args.files)}):"
    elif explicit and not args.since and not args.catch_up:
        changed, note = [], ""
    else:
        base, since = merge_base(args.since)
        changed = changed_files(base)
        note = f"{len(changed)} files changed since {git('rev-parse', '--short', base).strip()} ({since}):"
    pick, left_slow = pick_tests(args, sources, index, tmap, changed)
    show_plan(pick, left_slow, tmap, sources, changed, note)
    lone = untested(changed, tmap, index, sources)
    if lone:
        say("No test runs or names: " + ", ".join(Path(f).name for f in lone)
            + ("" if tmap["tests"] else "  (the test map is empty: --status)"))

    gen = check_generated(changed)
    data = check_data() if any(f.startswith(("tools/", RESOURCES)) for f in changed) else None
    guard_failed = False
    if gen is not None:
        if gen:
            guard_failed = True
            say(f"\nGuard: tools/gen_data.py would change {len(gen)} files of the repo's data (hand-written data is"
                " wiped by the next run; run gen_data.py and commit what it writes):")
            for l in gen[:20]:
                say("  " + l)
            if len(gen) > 20:
                say(f"  ... and {len(gen) - 20} more")
        else:
            say("\nGuard: tools/gen_data.py writes exactly the repo's data.")
    if data:
        guard_failed = True
        say("\nGuard: tools/check_data.py failed:")
        for l in data:
            say("  " + l)

    if args.plan or not pick.why:
        return 1 if guard_failed else 0

    fqns = sorted(pick.why)
    rec_on = not args.no_record
    # a class tagged unrecorded runs in a Gradle run of its own without JaCoCo (the build leaves it out of -PtestMap)
    plain = [f for f in fqns if rec_on and sources[f].unrecorded and not args.record_all]
    start = time.time() - 1
    code, secs, tail, results = 0, 0.0, [], {}
    for group, rec in (([f for f in fqns if f not in plain], rec_on), (plain, False)):
        if not group:
            continue
        if group is plain:
            say("\nWithout JaCoCo (tagged unrecorded): " + ", ".join(f.rsplit(".", 1)[-1] for f in plain))
        t0 = time.time() - 1
        c, t_secs, t_tail = run_gradle(group, args, rec, append=bool(tail))
        results.update(read_results(group, t0))          # now: the next run's test task deletes these XMLs
        secs += t_secs
        if c != 0 and code == 0:
            code, tail = c, t_tail
        elif code == 0:
            tail = t_tail
    if not results and any(l.strip() == "> Task :test UP-TO-DATE" for l in tail):
        say("\nGradle has these tests up to date: they passed with this same code last time (--rerun runs them anyway).")
        return 1 if guard_failed else 0
    ran = sum(r[0] - r[2] for r in results.values())
    failed = {f: r for f, r in results.items() if r[1]}
    say(f"\n{len(results)} of {len(fqns)} classes ran, {ran} tests, in {fmt_secs(secs)} (Gradle included)")
    for f, r in sorted(failed.items()):
        say(f"FAILED {f.replace('com.explorationremix.', '')}: {r[1]} of {r[0]}")
        for line in r[4][:6]:
            say("    " + line)
    if code != 0 and not failed:
        say("Gradle failed before the tests reported:")
        for l in tail[-25:]:
            say("  " + l)
    if rec_on:
        updates = record([f for f in fqns if f not in plain], results, sources, ClassIndex(), start)
        updates.update(record_plain(plain, results, sources, load_map(path)["tests"]))
        if updates:
            save_map(path, updates)
            say(f"test map: {len(updates)} classes recorded in {path}")
    if code != 0 and not failed:
        return 2
    return 1 if failed or guard_failed else 0


if __name__ == "__main__":
    try:
        sys.exit(main())
    except RuntimeError as e:
        say(f"quicktest: {e}")
        sys.exit(2)
