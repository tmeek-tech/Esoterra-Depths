package com.explorationremix.testmap;

import org.junit.platform.engine.TestExecutionResult;
import org.junit.platform.engine.TestSource;
import org.junit.platform.engine.support.descriptor.ClassSource;
import org.junit.platform.launcher.TestExecutionListener;
import org.junit.platform.launcher.TestIdentifier;
import org.junit.platform.launcher.TestPlan;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * Records which of the mod's classes each test class runs, for {@code tools/quicktest.py}'s pick of the tests a change
 * touches. It does nothing unless the build's {@code -PtestMap} is given, which runs the tests under JaCoCo's agent and
 * names a folder in the system property {@code testmap.dir}. Then, as each top-level test class finishes, the agent's
 * counts since that class started are read and cleared, and every class of the mod (main or test code) with any of its
 * code run is written one to a line to {@code <testmap.dir>/<test class>.classes}. The tests run one class at a time
 * in one JVM, so what ran between a class's start and end is that class's own. A class whose code ran only in its
 * static initialiser counts for the first test class to load it, so the quick test also picks tests by the classes
 * they name.
 */
public final class TestMapListener implements TestExecutionListener {
    private static final String DIR = System.getProperty("testmap.dir");
    /** The mod's classes, by their VM name; Minecraft's and the libraries' are not counted (or instrumented). */
    private static final String PREFIX = "com/explorationremix/";

    private Object agent;
    private Method executionData;

    @Override
    public void testPlanExecutionStarted(TestPlan plan) {
        if (DIR == null) return;
        try {
            Class<?> rt = Class.forName("org.jacoco.agent.rt.RT");
            agent = rt.getMethod("getAgent").invoke(null);
            executionData = agent.getClass().getMethod("getExecutionData", boolean.class);
            Files.createDirectories(Path.of(DIR));
        } catch (ReflectiveOperationException | LinkageError | IOException e) {
            System.err.println("[testmap] JaCoCo's agent is not running, nothing is recorded: " + e);
            agent = null;
        }
    }

    @Override
    public void executionStarted(TestIdentifier id) {
        // what ran before this class (the engine's discovery, the class before it) is not this class's
        if (agent != null && topClass(id) != null) take();
    }

    @Override
    public void executionFinished(TestIdentifier id, TestExecutionResult result) {
        String cls = agent == null ? null : topClass(id);
        if (cls == null) return;
        byte[] data = take();
        if (data == null) return;
        try {
            List<String> lines = new ArrayList<>(classesRun(data));
            Files.write(Path.of(DIR, cls + ".classes"), lines, StandardCharsets.UTF_8);
        } catch (IOException e) {
            System.err.println("[testmap] could not record " + cls + ": " + e);
        }
    }

    /** The test class an identifier stands for, if it is a top-level class (nested classes count for their outer one). */
    private static String topClass(TestIdentifier id) {
        TestSource source = id.getSource().orElse(null);
        if (!(source instanceof ClassSource cs) || !id.isContainer()) return null;
        String name = cs.getClassName();
        return name.indexOf('$') >= 0 ? null : name;
    }

    /** The agent's counts since the last call, which it then clears. */
    private byte[] take() {
        try {
            return (byte[]) executionData.invoke(agent, true);
        } catch (ReflectiveOperationException e) {
            System.err.println("[testmap] could not read JaCoCo's counts: " + e);
            agent = null;
            return null;
        }
    }

    /**
     * The mod's classes with any code run, from JaCoCo's execution data (its exec format: a header block, session
     * blocks, then one block per class that was hit: id, VM name and the probes as a packed boolean array).
     */
    static Set<String> classesRun(byte[] data) throws IOException {
        Set<String> run = new TreeSet<>();
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(data));
        while (in.available() > 0) {
            int block = in.readByte();
            switch (block) {
                case 0x01 -> { in.readChar(); in.readChar(); }                // header: magic number, format version
                case 0x10 -> { in.readUTF(); in.readLong(); in.readLong(); }  // session: id, start, dump
                case 0x11 -> {
                    in.readLong();
                    String name = in.readUTF();
                    int probes = varInt(in);
                    boolean hit = false;
                    for (int i = 0; i < (probes + 7) / 8; i++) hit |= in.readByte() != 0;
                    if (hit && name.startsWith(PREFIX)) run.add(name);
                }
                default -> throw new IOException("unknown JaCoCo block " + block);
            }
        }
        return run;
    }

    private static int varInt(DataInputStream in) throws IOException {
        int b = in.readByte() & 0xFF;
        return (b & 0x80) == 0 ? b : (b & 0x7F) | (varInt(in) << 7);
    }
}
