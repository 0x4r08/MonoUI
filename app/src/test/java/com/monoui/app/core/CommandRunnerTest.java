package com.monoui.app.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.lang.reflect.Constructor;
import java.lang.reflect.Modifier;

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
                try {
                    Thread.sleep(3000L);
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
    public void timeoutDestroysChildForciblyAndReportsTimeoutWithinBudget() {
        long startNanos = System.nanoTime();
        CommandRunner.Result result = CommandRunner.run(childArgs("sleep"), 200L, 4096);
        long elapsedMs = (System.nanoTime() - startNanos) / 1_000_000L;
        assertTrue("child should time out", result.timedOut);
        assertTrue("timeout should stay bounded, elapsed=" + elapsedMs, elapsedMs < 2500L);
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
