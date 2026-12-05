# Keep Android Manifest components
-keep public class * extends android.app.Activity
-keep public class * extends android.app.Service
-keep public class * extends android.content.BroadcastReceiver
-keep public class * extends android.app.admin.DeviceAdminReceiver

# Keep DataStore & Kotlin coroutines metadata
-keepclassmembers class * {
    @androidx.annotation.Keep <methods>;
}
-dontwarn kotlinx.coroutines.**
