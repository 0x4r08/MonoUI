package com.monoui.app.core;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Pure-Java validation and output parsing for the Shizuku-themed-icon content command.
 * Zero Android imports; launcher package names are strictly allowlisted before use.
 */
public final class IconCommandParser {

    public enum IconToggleStatus {
        APPLIED,
        UNSUPPORTED_ANDROID_VERSION,
        SHIZUKU_UNAVAILABLE,
        OEM_LAUNCHER_BLOCKED,
        INVALID_LAUNCHER,
        TIMEOUT,
        ERROR
    }

    private static final Pattern LAUNCHER_PACKAGE_PATTERN =
        Pattern.compile("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z][a-zA-Z0-9_]*)+$");
    private static final int MAX_PACKAGE_LENGTH = 128;
    private static final String CONTENT_URI_SUFFIX = ".grid_control/icon_themed";
    private static final String[] BLOCKED_MARKERS = {
        "error while accessing provider",
        "securityexception",
        "permission denial",
        "exception",
        "could not find provider",
        "failed",
        "unknown url"
    };

    private IconCommandParser() {
    }

    /**
     * Validates a launcher package name against the strict ASCII package allowlist.
     *
     * @throws IllegalArgumentException for null, empty, oversized, traversal, or shell payloads
     */
    public static String sanitizeLauncherPackage(String pkg) {
        if (pkg == null) {
            throw new IllegalArgumentException("Launcher package must not be null");
        }
        if (pkg.isEmpty() || pkg.length() > MAX_PACKAGE_LENGTH) {
            throw new IllegalArgumentException("Launcher package has invalid length");
        }
        if (!LAUNCHER_PACKAGE_PATTERN.matcher(pkg).matches()) {
            throw new IllegalArgumentException("Launcher package contains invalid characters");
        }
        return pkg;
    }

    /**
     * Builds the exact 6-element argv for {@code content update} against the launcher's
     * grid_control provider. Never invokes a shell.
     */
    public static String[] buildContentUpdateArgs(String launcherPkg, boolean enable) {
        String safePkg = sanitizeLauncherPackage(launcherPkg);
        return new String[] {
            "content",
            "update",
            "--uri",
            "content://" + safePkg + CONTENT_URI_SUFFIX,
            "--bind",
            "boolean_value:b:" + enable
        };
    }

    /**
     * Anti-false-positive parser: provider/security failures reported while exit code is 0
     * are classified as OEM_LAUNCHER_BLOCKED; non-zero exits without markers are ERROR.
     */
    public static IconToggleStatus parseCommandOutput(int exitCode, String stdout, String stderr) {
        String combined = (stdout == null ? "" : stdout) + "\n" + (stderr == null ? "" : stderr);
        String lower = combined.toLowerCase(Locale.US);
        for (String marker : BLOCKED_MARKERS) {
            if (lower.contains(marker)) {
                return IconToggleStatus.OEM_LAUNCHER_BLOCKED;
            }
        }
        if (exitCode == 0) {
            return IconToggleStatus.APPLIED;
        }
        return IconToggleStatus.ERROR;
    }
}
