# MonoUI R8 keep rules.
# The manifest declares these components, and Android invokes their entry points
# by reflection/framework callbacks. Keep them and their lifecycle methods intact.

# MainActivity: launcher entry point and lifecycle callbacks.
-keep class com.monoui.app.MainActivity { *; }
-keepclassmembers class com.monoui.app.MainActivity {
    protected void onCreate(android.os.Bundle);
    protected void onStart();
    protected void onResume();
    protected void onPause();
    protected void onStop();
    protected void onDestroy();
    protected void onSaveInstanceState(android.os.Bundle);
    protected void onRestoreInstanceState(android.os.Bundle);
    protected void onNewIntent(android.content.Intent);
    public void onConfigurationChanged(android.content.res.Configuration);
}

# Quick Settings tiles: TileService framework callbacks.
-keep class com.monoui.app.tiles.MonoThemeTileService { *; }
-keep class com.monoui.app.tiles.GrayscaleTileService { *; }
-keepclassmembers class com.monoui.app.tiles.MonoThemeTileService {
    public void onStartListening();
    public void onClick();
    public void onTileAdded();
    public void onTileRemoved();
}
-keepclassmembers class com.monoui.app.tiles.GrayscaleTileService {
    public void onStartListening();
    public void onClick();
    public void onTileAdded();
    public void onTileRemoved();
}

# Shizuku on-device grant flow: the client library uses reflection/binder helpers,
# and Shizuku instantiates ShizukuGrantService by class name in a separate process.
-keep class rikka.shizuku.** { *; }
-keep class moe.shizuku.** { *; }
-keep class com.monoui.app.grant.** { *; }
