package com.monoui.app.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileWriter;
import java.lang.reflect.Constructor;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.junit.Test;

public class CommandRunnerTest {

    /**
     * Child fixture launched in a separate JVM to exercise real stdout pipes and exit codes.
     */
    public static final class Child {
        public static void main(String[] args) {
            if (args.length > 0 && "error".equals(args[0])) {
                // Emits a provider failure immediately before exit 0; must never be lost.
                System.out.print("Error while accessing provider: SecurityException");
                System.out.flush();
                return;
            }
            if (args.length > 0 && "flood".equals(args[0])) {
                StringBuilder builder = new StringBuilder(6000);
                for (int i = 0; i < 6000; i++) {
                    builder.append('x');
                }
                System.out.print(builder);
                System.out.flush();
                return;
            }
            if (args.length > 0 && "sleep".equals(args[0])) {
                if (args.length > 1) {
                    try (FileWriter writer = new FileWriter(args[1])) {
                        writer.write(currentPid());
                    } catch (Exception ignored) {
                        // Test fails if the PID sentinel cannot be written.
                    }
                }
                try {
                    Thread.sleep(5000L);
                } catch (InterruptedException ignored) {
                    Thread.currentThread().interrupt();
                }
                return;
            }
            System.out.print("newline-based-error-marker\nSecurityException trailing-marker\n");
            System.out.flush();
        }
    }

    private static String[] childArgs(String... childArgs) {
        String javaBinary = System.getProperty("java.home") + "/bin/java";
        String classpath = System.getProperty("java.class.path");
        String[] command = new String[4 + childArgs.length];
        command[0] = javaBinary;
        command[1] = "-cp";
        command[2] = classpath;
        command[3] = "com.monoui.app.core.CommandRunnerTest$Child";
        for (int i = 0; i < childArgs.length; i++) {
            command[4 + i] = childArgs[i];
        }
        return command;
    }

    @Test
    public void utilityClassCannotBeInstantiated() throws Exception {
        Constructor<CommandRunner> constructor = CommandRunner.class.getDeclaredConstructor();
        assertTrue(Modifier.isPrivate(constructor.getModifiers()));
    }

    @Test
    public void capturesTrailingExitZeroErrorMarkerPrintedImmediatelyBeforeExit() {
        for (int attempt = 0; attempt < 5; attempt++) {
            CommandRunner.Result result =
                CommandRunner.run(childArgs("error"), 5000L, 4096);
            assertFalse("attempt " + attempt + " must not time out", result.timedOut);
            assertEquals("attempt " + attempt, 0, result.exitCode);
            assertTrue("attempt " + attempt + " lost trailing output: [" + result.output + "]",
                result.output.contains("Error while accessing provider"));
            assertEquals("attempt " + attempt,
                IconCommandParser.IconToggleStatus.OEM_LAUNCHER_BLOCKED,
                IconCommandParser.parseCommandOutput(result.exitCode, result.output, null));
        }
    }

    @Test
    public void boundsCaptureToMaxCharsWhileStillDrainingExitZeroProcess() {
        CommandRunner.Result result = CommandRunner.run(childArgs("flood"), 5000L, 4096);
        assertFalse(result.timedOut);
        assertEquals(0, result.exitCode);
        assertEquals(4096, result.output.length());
        assertTrue(result.output.startsWith("xxx"));
        assertEquals(4096, CommandRunner.MAX_CAPTURE_CHARS);
        assertEquals(5000L, CommandRunner.DEFAULT_TIMEOUT_MS);
    }

    @Test
    public void normalExitDrainsTrailingMarkerEvenWhenDeadlineAlreadyExpired() throws Exception {
        final StringBuilder sink = new StringBuilder();
        final CountDownLatch started = new CountDownLatch(1);
        Thread reader = new Thread(() -> {
            started.countDown();
            try {
                Thread.sleep(60L);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
            synchronized (sink) {
                sink.append("Error while accessing provider: SecurityException");
            }
        }, "test-delayed-reader");
        reader.start();
        assertTrue(started.await(1, TimeUnit.SECONDS));
        long expiredDeadline = System.nanoTime() - TimeUnit.SECONDS.toNanos(1);
        boolean joined = CommandRunner.joinReaderForCleanup(reader, false, expiredDeadline);
        assertTrue("normal-exit drain must use fixed budget independent of expired deadline", joined);
        String captured;
        synchronized (sink) {
            captured = sink.toString();
        }
        assertTrue(captured.contains("Error while accessing provider"));
        assertEquals(IconCommandParser.IconToggleStatus.OEM_LAUNCHER_BLOCKED,
            IconCommandParser.parseCommandOutput(0, captured, null));
    }

    @Test
    public void timeoutDestroysChildForciblyAndReportsTimeoutWithinBudget() throws Exception {
        File pidFile = File.createTempFile("monoui-child-pid", ".txt");
        try {
            long startNanos = System.nanoTime();
            CommandRunner.Result result =
                CommandRunner.run(childArgs("sleep", pidFile.getAbsolutePath()), 2000L, 4096);
            long elapsedMs = (System.nanoTime() - startNanos) / 1_000_000L;
            assertTrue("child should time out", result.timedOut);
            assertTrue("timeout should stay bounded, elapsed=" + elapsedMs,
                elapsedMs < 4500L);
            long pid = waitForPidFile(pidFile);
            assertTrue("child PID sentinel was not written", pid > 0L);
            boolean stillAlive = waitDead(pid, 1500L);
            if (stillAlive) {
                try {
                    new ProcessBuilder("/bin/kill", "-9", Long.toString(pid)).start().waitFor();
                } catch (Exception ignored) {
                    // Best effort cleanup for a failing assertion.
                }
            }
            assertFalse("timed-out child process must be forcibly destroyed", stillAlive);
        } finally {
            pidFile.delete();
        }
    }

    private static String currentPid() throws Exception {
        return new File("/proc/self").getCanonicalFile().getName();
    }

    private static long waitForPidFile(File pidFile) throws Exception {
        for (int i = 0; i < 30; i++) {
            if (pidFile.isFile() && pidFile.length() > 0L) {
                String raw = readSmallFile(pidFile);
                if (!raw.isEmpty()) {
                    try {
                        return Long.parseLong(raw);
                    } catch (NumberFormatException ignored) {
                        return -1L;
                    }
                }
            }
            Thread.sleep(50L);
        }
        return -1L;
    }

    private static boolean waitDead(long pid, long timeoutMs) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMs);
        while (System.nanoTime() < deadline) {
            if (!isProcessAlive(pid)) {
                return false;
            }
            Thread.sleep(50L);
        }
        return isProcessAlive(pid);
    }

    private static boolean isProcessAlive(long pid) {
        File statFile = new File("/proc/" + pid + "/stat");
        String stat = readSmallFile(statFile);
        if (stat.isEmpty()) {
            return new File("/proc/" + pid).exists();
        }
        int closeParen = stat.lastIndexOf(')');
        if (closeParen >= 0 && closeParen + 2 < stat.length()) {
            char state = stat.charAt(closeParen + 2);
            if (state == 'Z' || state == 'X') {
                return false;
            }
        }
        return true;
    }

    private static String readSmallFile(File file) {
        try (FileInputStream in = new FileInputStream(file)) {
            byte[] buffer = new byte[2048];
            int read = in.read(buffer);
            if (read <= 0) {
                return "";
            }
            return new String(buffer, 0, read, StandardCharsets.UTF_8).trim();
        } catch (Exception ignored) {
            return "";
        }
    }

    @Test
    public void invalidArgsFailClosedWithoutLaunchingProcess() {
        CommandRunner.Result nullArgs = CommandRunner.run(null);
        assertEquals(-1, nullArgs.exitCode);
        assertEquals("", nullArgs.output);
        assertFalse(nullArgs.timedOut);

        CommandRunner.Result emptyArgs = CommandRunner.run(new String[0]);
        assertEquals(-1, emptyArgs.exitCode);

        CommandRunner.Result badTimeout = CommandRunner.run(childArgs("error"), 0L, 4096);
        assertEquals(-1, badTimeout.exitCode);
        CommandRunner.Result badCap = CommandRunner.run(childArgs("error"), 1000L, 0);
        assertEquals(-1, badCap.exitCode);

        CommandRunner.Result missingBinary = CommandRunner.run(new String[] {
            "/nonexistent/monoui-test-binary"
        });
        assertEquals(-1, missingBinary.exitCode);
        assertFalse(missingBinary.timedOut);
    }
}
