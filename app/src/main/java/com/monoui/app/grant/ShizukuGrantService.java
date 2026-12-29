package com.monoui.app.grant;

import android.content.Context;
import android.os.RemoteException;

import com.monoui.app.core.CommandRunner;
import com.monoui.app.core.IconCommandParser;

/**
 * One-shot Shizuku UserService. Runs with ADB-shell (or root) identity in a separate
 * app_process and grants WRITE_SECURE_SETTINGS / toggles themed icons via allowlisted
 * ProcessBuilder argv with a 5-second timeout, destroyForcibly() on timeout, bounded
 * 4096-char stream capture and anti-false-positive output parsing (CommandRunner).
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
        CommandRunner.Result result = CommandRunner.run(new String[] {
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
        CommandRunner.Result result = CommandRunner.run(args);
        if (result.timedOut) {
            return IconCommandParser.IconToggleStatus.TIMEOUT.name();
        }
        return IconCommandParser.parseCommandOutput(result.exitCode, result.output, null).name();
    }

    @Override
    public void destroy() {
        System.exit(0);
    }
}
