# AdbLink R8 keep rules

# LSPosed 入口：assets/xposed_init 里按类名反射加载，不能改名、不能被裁掉
-keep class dev.adbp.console.xposed.AdbHook { *; }
-keep class dev.adbp.console.xposed.** { *; }

# Compose viewModel() 通过反射创建 AdbViewModel(Application)
-keep class dev.adbp.console.AdbViewModel { <init>(android.app.Application); *; }

# Xposed API 是 compileOnly，运行时由 LSPosed 提供
-dontwarn de.robv.android.xposed.**

# 保留行号和源文件名，堆栈/日志可读
-keepattributes LineNumberTable,SourceFile
