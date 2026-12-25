-keep class com.ridecopilot.TaferApplication { *; }
-keep class com.ridecopilot.CopilotNotificationListenerService { *; }
-keep class com.ridecopilot.RideOfferAccessibilityService { *; }
-keep class com.ridecopilot.OfferOverlayService { *; }
-keep class com.ridecopilot.BubbleService { *; }
-keep class com.ridecopilot.BootReceiver { *; }
-keep class com.ridecopilot.ConfigSyncJobService { *; }
-keep class com.ridecopilot.UpdateActivity { *; }

# Strip verbose/debug/info logs from release builds (smaller DEX, zero logcat leakage)
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
    public static int i(...);
}

# Optimize aggressively while keeping OkHttp / ML Kit / Kotlin metadata safe under R8 full mode
-optimizationpasses 5
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn com.google.mlkit.**
-dontwarn io.sentry.**
-keepattributes Signature,InnerClasses,EnclosingMethod
