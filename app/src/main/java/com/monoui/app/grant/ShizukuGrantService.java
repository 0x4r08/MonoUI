package com.monoui.app.grant;

import android.content.Context;
import android.os.RemoteException;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

/**
 * One-shot Shizuku UserService. Runs with ADB-shell (or root) identity in a separate
 * app_process and grants WRITE_SECURE_SETTINGS to MonoUI via {@code pm grant}.
 */
public class ShizukuGrantService extends IPrivilegeService.Stub {

    private static final String PACKAGE_NAME = "com.monoui.app";
    private static final String PERMISSION = "android.permission.WRITE_SECURE_SETTINGS";

    /** Required no-arg constructor for older Shizuku versions. */
    public ShizukuGrantService() {
    }

    /** Preferred constructor on Shizuku v13+. */
    public ShizukuGrantService(Context context) {
    }

    @Override
    public boolean grantSecureSettings() throws RemoteException {
        Process process = null;
        try {
            process = new ProcessBuilder(
                "/system/bin/pm", "grant", "--user", "0", PACKAGE_NAME, PERMISSION)
                .redirectErrorStream(true)
                .start();
            StringBuilder output = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                    process.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    output.append(line).append('\n');
                }
            }
            boolean finished = process.waitFor(10, TimeUnit.SECONDS);
            if (!finished) {
                process.destroy();
                return false;
            }
            return process.exitValue() == 0;
        } catch (Throwable ignored) {
            if (process != null) {
                process.destroy();
            }
            return false;
        }
    }

    @Override
    public void destroy() {
        System.exit(0);
    }
}
