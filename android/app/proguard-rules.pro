# JNI entry points are looked up by name from Rust: keep the bridge class and its native methods.
-keep class io.github.bruno0416.app.core.bridge.NativeEngine { *; }
-keepclasseswithmembernames class * { native <methods>; }
