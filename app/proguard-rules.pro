# TVBox OS
-keep class com.tvbox.os.data.** { *; }
-keepclassmembers class * { @androidx.annotation.Keep <fields>; }
-dontwarn org.nanohttpd.**
-dontwarn com.google.zxing.**
