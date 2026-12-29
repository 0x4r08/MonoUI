package com.monoui.app.grant;

import android.content.Context;
import android.os.RemoteException;

import com.monoui.app.core.IconCommandParser;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

/**
 * One-shot Shizuku UserService. Runs with ADB-shell (or root) identity in a separate
 * app_process and grants WRITE_SECURE_SETTINGS / toggles themed icons via allowlisted
 * ProcessBuilder argv with a 5-second timeout and bounded stream capture.
 */
public class ShizukuGrantService extends IPrivilegeService.Stub {

    private static final String PACKAGE_NAME = "com.monoui.app";
    private static final String PERMISSION = "android.permission.WRITE_SECURE_SETTINGS";
    private static final long TIMEOUT_MS = 5000L;
    private static final int MAX_CAPTURE_CHARS = 4096;
    private static final long CLEANUP_JOIN_MS = 250L;
    private static final int READER_BUFFER_CHARS = 512;

    /** Required no-arg constructor for older Shizuku versions. */
    public ShizukuGrantService() {
    }

    /** Preferred constructor on Shizuku v13+. */
    public ShizukuGrantService(Context context) {
    }

    @Override
    public boolean grantSecureSettings() throws RemoteException {
        CommandResult result = runCommand(new String[] {
            "/system/bin/pm", "grant", "--user", "0", PACKAGE_NAME, PERMISSION
        });
        if (result.timedOut) {
            return false;
        }
        return IconCommandParser.parseCommandOutput(result.exitCode, result.output, null)
            == IconCommandParser.IconToggleStatus.APPLIED;
    }

    @Override
    public String setThemedIcons(String launcherPkg, boolean enable) throws RemoteException {
        final String[] args;
        try {
            args = IconCommandParser.buildContentUpdateArgs(launcherPkg, enable);
        } catch (IllegalArgumentException e) {
            return IconCommandParser.IconToggleStatus.INVALID_LAUNCHER.name();
        }
        CommandResult result = runCommand(args);
        if (result.timedOut) {
            return IconCommandParser.IconToggleStatus.TIMEOUT.name();
        }
        return IconCommandParser.parseCommandOutput(result.exitCode, result.output, null).name();
    }

    private CommandResult runCommand(String[] args) {
        Process process = null;
        final StringBuilder captured = new StringBuilder();
        Thread readerThread = null;
        boolean timedOut = false;
        int exitCode = -1;
        long deadlineNanos = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(TIMEOUT_MS);
        try {
            process = new ProcessBuilder(args)
                .redirectErrorStream(true)
                .start();
            final Process started = process;
            readerThread = new Thread(() -> captureBounded(started, captured),
                "monoui-ipc-reader");
            readerThread.setDaemon(true);
            readerThread.start();

            long remainingMs = Math.max(1L, TimeUnit.NANOSECONDS.toMillis(
                deadlineNanos - System.nanoTime()));
            boolean finished = process.waitFor(remainingMs, TimeUnit.MILLISECONDS);
            if (!finished) {
                timedOut = true;
                process.destroyForcibly();
            } else {
                exitCode = process.exitValue();
            }
        } catch (Throwable ignored) {
            if (process != null) {
                try {
                    process.destroyForcibly();
                } catch (Throwable ignoredDestroy) {
                    // Best effort cleanup only.
                }
            }
            return new CommandResult(-1, "", false);
        } finally {
            if (process != null) {
                closeQuietly(process.getInputStream());
                closeQuietly(process.getOutputStream());
                closeQuietly(process.getErrorStream());
            }
            if (readerThread != null) {
                long remainingCleanupMs = Math.max(0L,
                    TimeUnit.NANOSECONDS.toMillis(deadlineNanos - System.nanoTime()));
                long joinMs = Math.min(CLEANUP_JOIN_MS, remainingCleanupMs);
                if (joinMs > 0L) {
                    try {
                        readerThread.join(joinMs);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                }
            }
        }
        String output;
        synchronized (captured) {
            output = captured.toString();
        }
        return new CommandResult(exitCode, output, timedOut);
    }

    private static void captureBounded(Process process, StringBuilder sink) {
        try (InputStream input = process.getInputStream();
                Reader reader = new InputStreamReader(input, StandardCharsets.UTF_8)) {
            char[] buffer = new char[READER_BUFFER_CHARS];
            int read;
            while ((read = reader.read(buffer)) != -1) {
                synchronized (sink) {
                    if (sink.length() < MAX_CAPTURE_CHARS) {
                        int remaining = MAX_CAPTURE_CHARS - sink.length();
                        int toAppend = Math.min(read, remaining);
                        sink.append(buffer, 0, toAppend);
                    }
                }
            }
        } catch (IOException ignored) {
            // Process timeout/kill closes the stream; partial capture is still parsed.
        }
    }

    private static void closeQuietly(java.io.Closeable closeable) {
        if (closeable == null) {
            return;
        }
        try {
            closeable.close();
        } catch (IOException ignored) {
            // Best effort cleanup.
        }
    }

    @Override
    public void destroy() {
        System.exit(0);
    }

    private static final class CommandResult {
        final int exitCode;
        final String output;
        final boolean timedOut;

        CommandResult(int exitCode, String output, boolean timedOut) {
            this.exitCode = exitCode;
            this.output = output == null ? "" : output;
            this.timedOut = timedOut;
        }
    }
}
