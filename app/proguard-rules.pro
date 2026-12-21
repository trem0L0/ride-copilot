-keep class com.ridecopilot.TaferApplication { *; }
-keep class com.ridecopilot.CopilotNotificationListenerService { *; }
-keep class com.ridecopilot.RideOfferAccessibilityService { *; }
-keep class com.ridecopilot.OfferOverlayService { *; }
-keep class com.ridecopilot.ConfigSyncJobService { *; }

# Keep OkHttp / Kotlin metadata safe if minification is enabled later
-dontwarn okhttp3.**
-dontwarn okio.**
-keepattributes Signature,InnerClasses,EnclosingMethod
