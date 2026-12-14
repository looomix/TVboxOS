# TVBox OS
-keep class com.tvbox.os.data.** { *; }
-keepclassmembers class * { @androidx.annotation.Keep <fields>; }
-dontwarn org.nanohttpd.**
-dontwarn com.google.zxing.**

# libmpv 通过 JNI 按方法名回调，混淆后原生层找不到符号会直接崩
-keep class dev.jdtech.mpv.** { *; }
-keepclasseswithmembernames class * { native <methods>; }
-dontwarn dev.jdtech.mpv.**

# 局域网配置页用 NanoHTTPD 的反射式路由与注解
-keep class org.nanohttpd.** { *; }
-keepclassmembers class org.nanohttpd.** { *; }

# 崩溃日志里保留行号，否则堆栈全是 a.b.c
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
