package com.monoui.app.core;

import android.app.Activity;
import android.app.role.RoleManager;
import android.app.WallpaperManager;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;

/**
 * Safe intent navigation into built-in Android/OEM settings with ordered
 * fallbacks. Zero restricted permissions and zero AccessibilityService code:
 * color correction, Home role, wallpaper/style, live wallpaper picker, App Info.
 */
public final class SystemSettingsNavigator {

    public static final int REQUEST_ROLE_HOME = 7101;
    public static final String ICON_PACK_STUDIO_PACKAGE = "ginlemon.iconpackstudio";

    /**
     * Settings public SDK 36 android.jar does not expose ACTION_COLOR_CORRECTION_SETTINGS.
     * This AOSP settings action is only tried after resolveActivity and try/catch.
     */
    private static final String ACTION_COLOR_SPACE_SETTINGS =
        "com.android.settings.ACCESSIBILITY_COLOR_SPACE_SETTINGS";

    private SystemSettingsNavigator() {
    }

    /** Returns true when MonoUI is the active default HOME launcher. */
    public static boolean isDefaultHome(Context context) {
        if (context == null) {
            return false;
        }
        RoleManager roleManager = context.getSystemService(RoleManager.class);
        if (roleManager != null) {
            try {
                if (roleManager.isRoleHeld(RoleManager.ROLE_HOME)) {
                    return true;
                }
            } catch (RuntimeException ignored) {
                // Fall through to resolve-activity detection.
            }
        }
        PackageManager packageManager = context.getPackageManager();
        if (packageManager == null) {
            return false;
        }
        ResolveInfo info = packageManager.resolveActivity(
            new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),
            PackageManager.MATCH_DEFAULT_ONLY);
        return info != null && info.activityInfo != null
            && context.getPackageName().equals(info.activityInfo.packageName);
    }

    /**
     * Returns RoleManager.createRequestRoleIntent(ROLE_HOME) when the role is
     * available and not already held, or null to trigger the settings fallback.
     */
    public static Intent createDefaultHomeRoleIntent(Context context) {
        if (context == null) {
            return null;
        }
        RoleManager roleManager = context.getSystemService(RoleManager.class);
        if (roleManager == null) {
            return null;
        }
        try {
            if (!roleManager.isRoleAvailable(RoleManager.ROLE_HOME)
                    || roleManager.isRoleHeld(RoleManager.ROLE_HOME)) {
                return null;
            }
            return roleManager.createRequestRoleIntent(RoleManager.ROLE_HOME);
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** Opens the Home role request when available, else Home settings, else Settings. */
    public static boolean openDefaultHomeSettings(Context context) {
        Intent roleIntent = createDefaultHomeRoleIntent(context);
        if (roleIntent != null && startSafely(context, roleIntent)) {
            return true;
        }
        if (startSafely(context, new Intent(Settings.ACTION_HOME_SETTINGS))) {
            return true;
        }
        return startSafely(context, new Intent(Settings.ACTION_SETTINGS));
    }

    /**
     * Opens the built-in color correction screen with an ordered fallback chain:
     * color-space settings (resolve + try/catch only) -> Accessibility -> Display -> Settings.
     */
    public static boolean openColorCorrectionSettings(Context context) {
        if (context == null) {
            return false;
        }
        Intent colorSpace = new Intent(ACTION_COLOR_SPACE_SETTINGS);
        if (canResolve(context, colorSpace) && startSafely(context, colorSpace)) {
            return true;
        }
        if (startSafely(context, new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))) {
            return true;
        }
        if (startSafely(context, new Intent(Settings.ACTION_DISPLAY_SETTINGS))) {
            return true;
        }
        return startSafely(context, new Intent(Settings.ACTION_SETTINGS));
    }

    /**
     * Tries OEM wallpaper/personalization package shortcuts in order, then
     * ACTION_SET_WALLPAPER, then Display settings.
     */
    public static boolean openWallpaperAndStyle(Context context, OemProfile.OemFamily family) {
        if (context == null) {
            return false;
        }
        PackageManager packageManager = context.getPackageManager();
        String[] packages = OemProfile.getStyleShortcutPackages(family);
        for (String pkg : packages) {
            if (pkg == null || pkg.trim().isEmpty() || packageManager == null) {
                continue;
            }
            Intent launch = packageManager.getLaunchIntentForPackage(pkg);
            if (launch != null && startSafely(context, launch)) {
                return true;
            }
            Intent explicitWallpaper = new Intent(Intent.ACTION_SET_WALLPAPER).setPackage(pkg);
            if (canResolve(context, explicitWallpaper)
                    && startSafely(context, explicitWallpaper)) {
                return true;
            }
        }
        if (startSafely(context, new Intent(Intent.ACTION_SET_WALLPAPER))) {
            return true;
        }
        if (startSafely(context, new Intent(Settings.ACTION_DISPLAY_SETTINGS))) {
            return true;
        }
        return startSafely(context, new Intent(Settings.ACTION_SETTINGS));
    }

    /**
     * Opens the system live wallpaper preview for MonoLiveWallpaperService, with
     * LIVE_WALLPAPER_CHOOSER and ACTION_SET_WALLPAPER fallbacks.
     */
    public static boolean openLiveWallpaperPicker(Context context, ComponentName serviceComponent) {
        if (context == null) {
            return false;
        }
        if (serviceComponent != null) {
            Intent change = new Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER);
            change.putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, serviceComponent);
            if (canResolve(context, change) && startSafely(context, change)) {
                return true;
            }
        }
        Intent chooser = new Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER);
        if (canResolve(context, chooser) && startSafely(context, chooser)) {
            return true;
        }
        return startSafely(context, new Intent(Intent.ACTION_SET_WALLPAPER));
    }

    /** Opens the system App Info screen (uninstall/force-stop) without extra permissions. */
    public static boolean openAppInfo(Context context, String packageName) {
        if (context == null || packageName == null || packageName.trim().isEmpty()) {
            return false;
        }
        Intent intent = new Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", packageName.trim(), null));
        if (startSafely(context, intent)) {
            return true;
        }
        return startSafely(context, new Intent(Settings.ACTION_SETTINGS));
    }

    /** Returns true only when Icon Pack Studio is installed on this device. */
    @SuppressWarnings("deprecation")
    public static boolean isIconPackStudioInstalled(Context context) {
        if (context == null) {
            return false;
        }
        Context application = context.getApplicationContext();
        Context safe = application != null ? application : context;
        PackageManager packageManager = safe.getPackageManager();
        if (packageManager == null) {
            return false;
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                packageManager.getPackageInfo(
                    ICON_PACK_STUDIO_PACKAGE, PackageManager.PackageInfoFlags.of(0L));
            } else {
                packageManager.getPackageInfo(ICON_PACK_STUDIO_PACKAGE, 0);
            }
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        } catch (RuntimeException e) {
            return false;
        }
    }

    /**
     * Opens Icon Pack Studio when installed, otherwise launches the implicit Play
     * Store market details intent fail-closed without any network permission.
     */
    public static boolean openIconPackStudio(Context context) {
        if (context == null) {
            return false;
        }
        if (isIconPackStudioInstalled(context)) {
            PackageManager packageManager = context.getPackageManager();
            if (packageManager != null) {
                try {
                    Intent launch = packageManager.getLaunchIntentForPackage(
                        ICON_PACK_STUDIO_PACKAGE);
                    if (launch != null && startSafely(context, launch)) {
                        return true;
                    }
                } catch (RuntimeException ignored) {
                    // Fall through to the Play Store details intent.
                }
            }
        }
        Intent market = new Intent(Intent.ACTION_VIEW,
            Uri.parse("market://details?id=" + ICON_PACK_STUDIO_PACKAGE));
        return startSafely(context, market);
    }

    private static boolean canResolve(Context context, Intent intent) {
        PackageManager packageManager = context.getPackageManager();
        if (packageManager == null) {
            return false;
        }
        try {
            return intent.resolveActivity(packageManager) != null;
        } catch (RuntimeException e) {
            return false;
        }
    }

    private static boolean startSafely(Context context, Intent intent) {
        if (context == null || intent == null) {
            return false;
        }
        Intent safeIntent = new Intent(intent);
        if (!(context instanceof Activity)) {
            safeIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        }
        try {
            context.startActivity(safeIntent);
            return true;
        } catch (ActivityNotFoundException | SecurityException e) {
            return false;
        }
    }
}
