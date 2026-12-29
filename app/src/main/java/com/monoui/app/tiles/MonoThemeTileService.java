package com.monoui.app.tiles;

import android.annotation.SuppressLint;
import android.app.PendingIntent;
import android.content.Intent;
import android.os.Build;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

import com.monoui.app.core.ApiCapabilities;
import com.monoui.app.core.ThemeEngine;
import com.monoui.app.core.ThemeJsonMerger;
import com.monoui.app.core.ThemeStyle;

/**
 * Quick Settings tile that toggles the SystemUI monochrome theme.
 * Toggles are lock-screen protected and launch the app when permission is missing.
 */
public class MonoThemeTileService extends TileService {

    private static final int REQUEST_CODE_OPEN_APP = 4101;
    private static final String ACTIVITY_CLASS = "com.monoui.app.MainActivity";

    @Override
    public void onStartListening() {
        super.onStartListening();
        updateTile();
    }

    @Override
    public void onClick() {
        super.onClick();
        if (isLocked()) {
            unlockAndRun(this::handleToggle);
        } else {
            handleToggle();
        }
    }

    private void handleToggle() {
        if (!ThemeEngine.hasPermission(this)) {
            launchMainActivity();
            return;
        }
        boolean active = ThemeEngine.isMonochromeActive(this);
        boolean ok;
        if (ApiCapabilities.requiresLegacyAccentKey(Build.VERSION.SDK_INT)) {
            if (active) {
                ok = ThemeEngine.resetToDefault(this);
            } else {
                // Legacy tiers have no theme_style; use the Pure Monochrome palette so
                // ON/OFF produce distinct accent_color/system_palette state.
                ok = ThemeEngine.applyTheme(this, "FFFFFF", ThemeStyle.MONOCHROMATIC);
            }
        } else {
            String palette = ThemeEngine.getCurrentPalette(this);
            ThemeStyle targetStyle = ThemeJsonMerger.resolveMonoTileTargetStyle(
                active, Build.VERSION.SDK_INT);
            ok = ThemeEngine.applyTheme(this, palette, targetStyle);
        }
        if (!ok) {
            launchMainActivity();
            return;
        }
        updateTile();
    }

    // The Intent overload is only reachable below API 34 (minSdk 31); API 34+ always uses
    // the required PendingIntent overload. Lint cannot see through the SDK_INT guard.
    @SuppressLint("StartActivityAndCollapseDeprecated")
    @SuppressWarnings("deprecation")
    private void launchMainActivity() {
        Intent intent = new Intent();
        intent.setClassName(this, ACTIVITY_CLASS);
        // NEW_TASK is required from a TileService; SINGLE_TOP + CLEAR_TOP deliver
        // onNewIntent to an existing MainActivity so a missing permission gate refreshes.
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
            | Intent.FLAG_ACTIVITY_SINGLE_TOP
            | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            PendingIntent pendingIntent = PendingIntent.getActivity(
                this, REQUEST_CODE_OPEN_APP, intent,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_CANCEL_CURRENT);
            startActivityAndCollapse(pendingIntent);
        } else {
            startActivityAndCollapse(intent);
        }
    }

    private void updateTile() {
        Tile tile = getQsTile();
        if (tile == null) {
            return;
        }
        boolean active = ThemeEngine.isMonochromeActive(this);
        tile.setState(active ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
        tile.setSubtitle(active ? "On" : "Off");
        tile.updateTile();
    }
}
