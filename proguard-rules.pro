# 音璃 release R8 rules.

# LSPosed reads this class name from META-INF/xposed/java_init.list and loads it
# reflectively. Keep the entry point and its libxposed overrides intact.
-keep class io.github.whitemoon319.yinli.ModuleMain { *; }

# Manifest components are instantiated/invoked by the Android framework.
-keep class io.github.whitemoon319.yinli.SettingsActivity { *; }
-keep class io.github.whitemoon319.yinli.SettingsProvider { *; }

# The bundled SuperLyric API talks to SuperLyric over binder and references the
# hidden framework class android.os.ServiceManager, which is absent from android.jar.
-dontwarn android.os.ServiceManager
-keep class com.hchen.superlyricapi.** { *; }

# QuickJS wrapper: JNI looks these classes/methods up by name, and our JS bridge
# lambdas implement JSCallFunction. Keep the wrapper and bridge classes intact.
-keep class com.whl.quickjs.wrapper.** { *; }
-keep class com.whl.quickjs.android.** { *; }
-dontwarn com.whl.quickjs.**

# Keep line numbers in crash reports; mapping.txt is retained alongside the build.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
