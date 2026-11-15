# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.
#
# For more details, see
#   http://developer.android.com/guide/developing/tools/proguard.html

# If your project uses WebView with JS, uncomment the following
# and specify the fully qualified class name to the JavaScript interface
# class:
#-keepclassmembers class fqcn.of.javascript.interface.for.webview {
#   public *;
#}

# Uncomment this to preserve the line number information for
# debugging stack traces.
#-keepattributes SourceFile,LineNumberTable

# If you keep the line number information, uncomment this to
# hide the original source file name.
#-renamesourcefileattribute SourceFile

# Google Tink (used transitively by androidx.security.crypto's
# EncryptedSharedPreferences, see :core:security) references an annotation-only
# dependency that's compileOnly and never present at runtime.
-dontwarn com.google.errorprone.annotations.Immutable

# slf4j's LoggerFactory looks up this binder reflectively and falls back to a
# no-op logger when it's absent (its normal behavior off Android) - it's not
# actually missing anything.
-dontwarn org.slf4j.impl.StaticLoggerBinder

# Navigation Compose type-safe routes obtain kotlinx.serialization serializers from
# route KClass/KType metadata at runtime. R8 may otherwise rename/strip the generated
# serializer/Companion classes even though the app compiles and assembleRelease
# succeeds, causing an immediate startup crash such as:
# "Serializer for class '<obfuscated>' is not found."
#
# Keep this deliberately narrow to route packages; domain/data payload classes keep
# normal R8 optimization/obfuscation.
-keep,allowoptimization class com.mrperfectlyfine.petu.ui.navigation.** { *; }
-keep,allowoptimization class com.mrperfectlyfine.petu.feature.**.ui.navigation.** { *; }
-keepattributes RuntimeVisibleAnnotations,RuntimeInvisibleAnnotations,AnnotationDefault,InnerClasses,EnclosingMethod,Signature
