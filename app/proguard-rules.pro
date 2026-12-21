-keep class com.ridecopilot.TaferApplication { *; }
-keep class com.ridecopilot.CopilotNotificationListenerService { *; }
-keep class com.ridecopilot.RideOfferAccessibilityService { *; }
-keep class com.ridecopilot.OfferOverlayService { *; }
-keep class com.ridecopilot.BubbleService { *; }
-keep class com.ridecopilot.BootReceiver { *; }
-keep class com.ridecopilot.ConfigSyncJobService { *; }

# Keep OkHttp / ML Kit / Kotlin metadata safe under R8
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn com.google.mlkit.**
-keepattributes Signature,InnerClasses,EnclosingMethod
