# Fr3velora — keep rules for release minify/shrink

# Application + entry points
-keep class id.fr3velora.Fr3veloraApp { *; }
-keep class id.fr3velora.MainActivity { *; }
-keep class id.fr3velora.HostService { *; }
-keep class id.fr3velora.TermService { *; }
-keep class id.fr3velora.BootReceiver { *; }
-keep class id.fr3velora.ErrorActionReceiver { *; }
-keep class id.fr3velora.service.PaymentNotificationListener { *; }

# Native / JNI symbols referenced by name
-keepclasseswithmembernames class * {
    native <methods>;
}
-keep class id.fr3velora.** { *; }

# Coroutines / Flow
-keepnames class kotlinx.coroutines.** { *; }
-dontwarn kotlinx.coroutines.**

# JSON used reflectively in payment queue / cloud payloads
-keepclassmembers class * {
    @org.json.** <fields>;
}
-keep class org.json.** { *; }

# Termux terminal-view
-keep class com.termux.** { *; }
-dontwarn com.termux.**

# Apache Commons Compress / XZ (rootfs install)
-keep class org.apache.commons.compress.** { *; }
-keep class org.tukaani.xz.** { *; }
-dontwarn org.apache.commons.compress.**
-dontwarn org.tukaani.xz.**

# AndroidX / Compose
-dontwarn androidx.**
-keep class androidx.datastore.** { *; }

# Enums used across process boundaries / serialization
-keepclassmembers enum id.fr3velora.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# R8 full mode: keep Parcelable / Serializable if any appear later
-keepclassmembers class * implements android.os.Parcelable {
    public static final ** CREATOR;
}
