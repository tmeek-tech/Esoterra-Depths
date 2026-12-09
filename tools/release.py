#!/usr/bin/env python3
"""Release: move main to the build players get, and tag it.

main holds the version that was last released; work lands on dev first (docs: "Branches and releases"). A release
moves main forward to the dev commit the published jar was built from, only ever by a fast-forward, and tags that
commit v<version>. A fix to a release is merged into main first, from a branch off main, with a fourth number on the
version it fixes (0.39.0 fixed is 0.39.0.1); releasing it tags main where it is, and main is then merged into dev.

  python3 tools/release.py 0.39.0          what releasing 0.39.0 would do (changes nothing): main to dev's newest
                                           commit at that version, so docs merged after the build go with it
  python3 tools/release.py 0.39.0 --go     do it: push main forward (never forced), then push the tag v0.39.0
  python3 tools/release.py 0.39.0.1 --go   a fix merged into main: tag main where it is
  python3 tools/release.py                 what dev's newest commit is, and what releasing it would do
  python3 tools/release.py --commit SHA    a given commit instead of one found by version

It fetches origin's branches and tags first (--no-fetch skips that) and stops, changing nothing, when the commit is
on neither dev nor main, when its version is already tagged or not above the last release's, or when main has commits
the commit lacks (merge main into dev, build, and release that build). The pull requests since the last release are
listed, for the release notes.
Exit: 0 released (or the plan shown), 1 stopped by a check, 2 git failed.
"""
import argparse
import re
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent


class GitError(Exception):
    pass


def git(*args):
    r = subprocess.run(["git", *args], cwd=ROOT, capture_output=True, text=True)
    if r.returncode != 0:
        raise GitError(f"git {' '.join(args)}: {r.stderr.strip()}")
    return r.stdout.strip()


def ok(*args):
    return subprocess.run(["git", *args], cwd=ROOT, capture_output=True, text=True).returncode == 0


def ref(name):
    """The commit a ref names, or None."""
    r = subprocess.run(["git", "rev-parse", "--verify", "--quiet", name + "^{commit}"], cwd=ROOT, capture_output=True,
                       text=True)
    return r.stdout.strip() or None


def version_key(v):
    return [int(p) if p.isdigit() else -1 for p in re.split(r"[.-]", v)]


def properties(commit):
    """gradle.properties at the commit, as a dict."""
    out = {}
    for line in git("show", f"{commit}:gradle.properties").splitlines():
        k, sep, v = line.partition("=")
        if sep and not k.lstrip().startswith("#"):
            out[k.strip()] = v.strip()
    return out


def find(version):
    """The newest commit on dev's line whose version is this one (docs merged after the build go with it), else main's
    tip if it is (a fix merged into main)."""
    for line in ("origin/dev", "origin/main"):
        if not ref(line):
            continue
        for c in git("rev-list", "--first-parent", "-n", "500", line).split():
            v = properties(c).get("mod_version", "")
            if v == version:
                return c
            if line == "origin/main" or (v and version_key(v) < version_key(version)):
                break   # main: only its tip; dev: only older builds from here
    return None


def changes(old, new):
    """What new has that old lacks, by pull request: '#N title' for each merge on new's first-parent line."""
    rows = []
    for entry in filter(None, (e.strip() for e in git("log", "--first-parent", "--format=%s%x1f%b%x1e",
                                                      f"{old}..{new}").split("\x1e"))):
        subject, _, body = entry.partition("\x1f")
        pr = re.match(r"Merge pull request (#\d+)", subject)
        title = next((l.strip() for l in body.splitlines() if l.strip()), subject)
        rows.append(f"{pr.group(1)} {title}" if pr else subject)
    return rows


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__.split("\n\n")[0], formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("version", nargs="?", help="the version to release, as the published jar names it")
    ap.add_argument("--commit", help="release this commit (default: found by version, else dev's newest)")
    ap.add_argument("--go", action="store_true", help="release it (without: only show what would happen)")
    ap.add_argument("--no-fetch", action="store_true", help="use the origin refs as they are")
    args = ap.parse_args(argv)

    if not args.no_fetch:
        git("fetch", "--tags", "origin")
    main_tip, dev = ref("origin/main"), ref("origin/dev")
    if not main_tip:
        print("no origin/main here")
        return 2
    shallow = git("rev-parse", "--is-shallow-repository") == "true"
    hint = " (this clone is shallow: git fetch --unshallow origin, then run again)" if shallow else ""
    if args.commit:
        commit = ref(args.commit)
        if not commit:
            print(f"no commit {args.commit}")
            return 1
    elif args.version:
        commit = find(args.version)
        if not commit:
            print(f"no commit at version {args.version} on dev's line or main's tip{hint}")
            return 1
    elif dev:
        commit = dev
    else:
        print("no origin/dev here: name a --commit")
        return 1
    short = commit[:8]
    props = properties(commit)
    version, name = props.get("mod_version", ""), props.get("mod_name", ROOT.name)
    if args.version and version != args.version:
        print(f"{short} is version {version or '(none)'}, not {args.version}")
        return 1
    if not version:
        print(f"no mod_version in gradle.properties at {short}")
        return 1
    tag = "v" + version

    if commit != main_tip and not (dev and ok("merge-base", "--is-ancestor", commit, dev)) \
            and not ok("merge-base", "--is-ancestor", commit, main_tip):
        print(f"{short} is on neither dev nor main{hint}: release a build of dev, or a fix merged into main")
        return 1
    tagged = ref(f"refs/tags/{tag}")
    if tagged:
        if tagged == commit and ok("merge-base", "--is-ancestor", commit, main_tip):
            print(f"{tag} is already released, at {short}")
            return 0
        print(f"{tag} is already a tag, at {tagged[:8]}, not {short}")
        return 1
    tags = [t[1:] for t in git("tag", "--list", "v*").split() if re.fullmatch(r"v\d+(\.\d+)*", t)]
    last = max(tags, key=version_key) if tags else None
    if last and version_key(version) <= version_key(last):
        print(f"{short} is {version}, not above the last release, {last}: build it with a higher version first")
        return 1
    if commit != main_tip and ok("merge-base", "--is-ancestor", commit, main_tip):
        print(f"{short} ({version}) is older than main's tip: main already has it")
        return 1
    if not ok("merge-base", "--is-ancestor", main_tip, commit):
        behind = git("rev-list", "--count", f"{commit}..{main_tip}")
        print(f"main has {behind} commit(s) that {short} lacks (a fix to a release?){hint}: merge main into dev, "
              "build that, and release the build")
        return 1

    if commit != main_tip:
        count = git("rev-list", "--count", f"{main_tip}..{commit}")
        print(f"Release {name} {version}: main moves {main_tip[:8]} -> {short} ({count} commits, a fast-forward), "
              f"and {tag} tags {short}.")
        since, rows = "main", changes(main_tip, commit)
    else:
        print(f"Release {name} {version}: main stays at {short}, and {tag} tags it.")
        since = f"v{last}" if last else None
        rows = changes(ref(f"refs/tags/v{last}"), commit) if last else []
    if since:
        print(f"Pull requests since {since} ({len(rows)}):")
        for row in rows:
            print("  " + row)
    if not args.go:
        print("\nNothing changed. Run again with --go to release.")
        return 0

    if commit != main_tip:
        git("push", "origin", f"{commit}:refs/heads/main")   # not forced: git refuses anything but a fast-forward
    git("push", "origin", f"{commit}:refs/tags/{tag}")
    git("fetch", "--tags", "origin")
    print(f"\nReleased: main is at {short}, tagged {tag}.")
    if dev and not ok("merge-base", "--is-ancestor", commit, dev):
        print("This is a fix on main: merge main into dev now, so dev has it too.")
    return 0


if __name__ == "__main__":
    try:
        sys.exit(main())
    except GitError as e:
        print(e)
        sys.exit(2)
