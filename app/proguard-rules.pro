# R8 混淆/优化规则（release 正式构建）
#
# Shizuku UserService 会被 Shizuku 管理器按「类名字符串」反射实例化
# （UserServiceArgs(ComponentName(packageName, PajLogService::class.java.name))），
# 因此 PajLogService 及其 AIDL Stub/接口必须保留原名与原成员，不能混淆或裁掉。
-keep class com.gukashare.pajlog.shell.PajLogService { *; }
-keep class com.gukashare.pajlog.IPajLogService { *; }
-keep class com.gukashare.pajlog.IPajLogService$Stub { *; }
-keep class com.gukashare.pajlog.IPajLogService$Stub$Proxy { *; }

# AIDL 生成的接口 / Stub 基础类型
-keep interface android.os.IInterface { *; }
-keep class android.os.Binder { *; }

# Shizuku API（其内部也使用反射访问隐藏 API / 系统服务）
-keep class rikka.shizuku.** { *; }
-keep class moe.shizuku.** { *; }
-dontwarn rikka.shizuku.**
-dontwarn moe.shizuku.**

# 保留注解与泛型签名（Compose / 协程反射用得到）
-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod

# Compose runtime 自带 consumer rules；协程自带 consumer rules，无需额外保留。

# 可选：保留行号，便于崩溃排查（会略增体积）
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
