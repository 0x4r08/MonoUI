# MonoUI v2.0.0 R8 keep rules.
# The manifest declares these components, and Android invokes their entry points
# by reflection/framework callbacks. Keep them and their lifecycle methods intact,
# including AppWidget/launcher callback entry points used by v2.0.0.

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
    protected void onActivityResult(int, int, android.content.Intent);
    public void onConfigurationChanged(android.content.res.Configuration);
    public void onTrimMemory(int);
}

# MonoHomeActivity: CATEGORY_HOME launcher entry point and lifecycle callbacks.
-keep class com.monoui.app.MonoHomeActivity { *; }
-keepclassmembers class com.monoui.app.MonoHomeActivity {
    protected void onCreate(android.os.Bundle);
    protected void onStart();
    protected void onResume();
    protected void onPause();
    protected void onStop();
    protected void onDestroy();
    protected void onSaveInstanceState(android.os.Bundle);
    protected void onRestoreInstanceState(android.os.Bundle);
    protected void onNewIntent(android.content.Intent);
    protected void onActivityResult(int, int, android.content.Intent);
    public void onConfigurationChanged(android.content.res.Configuration);
    public void onTrimMemory(int);
}

# MonoLiveWallpaperService: wallpaper engine lifecycle callbacks.
-keep class com.monoui.app.wallpaper.MonoLiveWallpaperService { *; }
-keep class com.monoui.app.wallpaper.MonoLiveWallpaperService$Engine { *; }
-keepclassmembers class com.monoui.app.wallpaper.MonoLiveWallpaperService {
    public void onCreate();
    public void onDestroy();
    public void onTrimMemory(int);
    public android.service.wallpaper.WallpaperService$Engine onCreateEngine();
}
-keepclassmembers class com.monoui.app.wallpaper.MonoLiveWallpaperService$Engine {
    public void onCreate(android.view.SurfaceHolder);
    public void onDestroy();
    public void onVisibilityChanged(boolean);
    public void onSurfaceChanged(android.view.SurfaceHolder, int, int, int, int);
    public void onSurfaceCreated(android.view.SurfaceHolder);
    public void onSurfaceDestroyed(android.view.SurfaceHolder);
    public android.app.WallpaperColors onComputeColors();
}
