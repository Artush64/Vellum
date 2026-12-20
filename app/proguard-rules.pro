# Keep Vellum model, parser, renderer, and network classes intact under R8
-keep class com.designviewer.app.model.** { *; }
-keep class com.designviewer.app.parser.** { *; }
-keep class com.designviewer.app.android.VellumBridgeClient { *; }
-keep class com.designviewer.app.android.BridgeArchicadStatus { *; }
-keep class com.designviewer.app.android.BridgeStatus { *; }
-keep class com.designviewer.app.android.BridgeFileItem { *; }
-keep class com.designviewer.app.android.DiscoveredBridge { *; }
-keep class com.designviewer.app.android.BridgePull3DResult { *; }
-keep class com.designviewer.app.ui.viewers.Model3DCameraState { *; }
-keep class com.designviewer.app.ui.viewers.Camera3DTarget { *; }

# Keep Android FileProvider & MainActivity intact
-keep class androidx.core.content.FileProvider { *; }
-keep class com.designviewer.app.MainActivity { *; }

# Coroutines & Kotlin reflection metadata
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-dontwarn kotlinx.coroutines.**
-dontwarn sun.misc.Unsafe
