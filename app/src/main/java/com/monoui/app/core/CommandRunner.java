package com.monoui.app.core;

import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

/**
 * Pure-Java allowlisted process runner shared by the Shizuku UserService.
 * Uses ProcessBuilder(String[]) only, enforces a 5-second overall budget with
 * destroyForcibly() on timeout, drains bounded combined output (<=4096 chars)
 * completely on normal exit, and exposes package-private hooks for JVM tests.
 */
public final class CommandRunner {

    public static final long DEFAULT_TIMEOUT_MS = 5000L;
    public static final int MAX_CAPTURE_CHARS = 4096;
    private static final int READER_BUFFER_CHARS = 512;
    private static final long NORMAL_DRAIN_JOIN_MS = 500L;
    private static final long TIMEOUT_CLEANUP_JOIN_MS = 250L;

    public static final class Result {
        public final int exitCode;
        public final String output;
        public final boolean timedOut;

        Result(int exitCode, String output, boolean timedOut) {
            this.exitCode = exitCode;
            this.output = output == null ? "" : output;
            this.timedOut = timedOut;
        }
    }

    private CommandRunner() {
    }

    public static Result run(String[] args) {
        return run(args, DEFAULT_TIMEOUT_MS, MAX_CAPTURE_CHARS);
    }

    static Result run(String[] args, long timeoutMs, int maxCaptureChars) {
        if (args == null || args.length == 0 || timeoutMs <= 0L || maxCaptureChars <= 0) {
            return new Result(-1, "", false);
        }
        Process process = null;
        final StringBuilder captured = new StringBuilder();
        Thread readerThread = null;
        boolean timedOut = false;
        int exitCode = -1;
        long deadlineNanos = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMs);
        try {
            process = new ProcessBuilder(args)
                .redirectErrorStream(true)
                .start();
            final Process started = process;
            readerThread = new Thread(
                () -> captureBounded(started, captured, maxCaptureChars),
                "monoui-ipc-reader");
            readerThread.setDaemon(true);
            readerThread.start();

            long remainingMs = Math.max(1L,
                TimeUnit.NANOSECONDS.toMillis(deadlineNanos - System.nanoTime()));
            boolean finished = process.waitFor(remainingMs, TimeUnit.MILLISECONDS);
            if (!finished) {
                timedOut = true;
                process.destroyForcibly();
                closeProcessStreams(process);
            } else {
                exitCode = process.exitValue();
            }
        } catch (InterruptedException e) {
            timedOut = true;
            Thread.currentThread().interrupt();
            if (process != null) {
                process.destroyForcibly();
                closeProcessStreams(process);
            }
        } catch (Throwable ignored) {
            if (process != null) {
                try {
                    process.destroyForcibly();
                } catch (Throwable ignoredDestroy) {
                    // Best effort cleanup only.
                }
                closeProcessStreams(process);
            }
            return new Result(-1, "", false);
        } finally {
            if (process != null) {
                if (readerThread != null) {
                    joinReaderForCleanup(readerThread, timedOut, deadlineNanos);
                }
                if (!timedOut) {
                    // Normal exit: join the reader first so trailing stdout/stderr is never lost.
                    closeProcessStreams(process);
                }
            }
        }
        String output;
        synchronized (captured) {
            output = captured.toString();
        }
        return new Result(exitCode, output, timedOut);
    }

    /**
     * Normal exit always gets a fixed bounded drain window independent of the command
     * deadline so trailing output is not lost when the process exits near the deadline.
     * Timeout keeps a short cleanup join bounded by remaining deadline budget.
     */
    static boolean joinReaderForCleanup(Thread readerThread, boolean timedOut,
            long deadlineNanos) {
        if (readerThread == null) {
            return true;
        }
        long joinBudget;
        if (timedOut) {
            long remainingCleanupMs = Math.max(0L,
                TimeUnit.NANOSECONDS.toMillis(deadlineNanos - System.nanoTime()));
            joinBudget = Math.min(TIMEOUT_CLEANUP_JOIN_MS, remainingCleanupMs);
        } else {
            joinBudget = NORMAL_DRAIN_JOIN_MS;
        }
        if (joinBudget > 0L) {
            try {
                readerThread.join(joinBudget);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return false;
            }
        }
        return !readerThread.isAlive();
    }

    private static void captureBounded(Process process, StringBuilder sink, int maxCaptureChars) {
        try (InputStream input = process.getInputStream();
                Reader reader = new InputStreamReader(input, StandardCharsets.UTF_8)) {
            char[] buffer = new char[READER_BUFFER_CHARS];
            int read;
            while ((read = reader.read(buffer)) != -1) {
                synchronized (sink) {
                    if (sink.length() < maxCaptureChars) {
                        int toAppend = Math.min(read, maxCaptureChars - sink.length());
                        sink.append(buffer, 0, toAppend);
                    }
                }
            }
        } catch (IOException ignored) {
            // Timeout kill or stream close ends the drain; partial bounded capture is still parsed.
        }
    }

    private static void closeProcessStreams(Process process) {
        closeQuietly(process.getInputStream());
        closeQuietly(process.getOutputStream());
        closeQuietly(process.getErrorStream());
    }

    private static void closeQuietly(Closeable closeable) {
        if (closeable == null) {
            return;
        }
        try {
            closeable.close();
        } catch (IOException ignored) {
            // Best effort cleanup.
        }
    }
}
