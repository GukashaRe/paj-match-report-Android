# 平安京对局档案（Android · Kotlin + Jetpack Compose）

用 **Shizuku** 以只读 shell 身份读取《决战！平安京》写在 `Android/data` 下的客户端对数日志，
在手机上离线解析并展示对局档案。纯 Kotlin + Jetpack Compose，不注入、不修改游戏、不 root、网络权限仅用于加载玩家头像图片。

> 个人复盘工具，非官方；仅用于赛后查看自己设备上的日志。

## 截图

| 首页（Shizuku 状态 + 日志选择） | 报告（总览 + 对局列表） | 对局详情（展开） |
|---|---|---|
| ![home](docs/screenshots/home.png) | ![report](docs/screenshots/report.png) | ![detail](docs/screenshots/avatars.png) |

玩家头像来自日志 `players_info[guid].icon`：字符串是自定义头像 URL（`http://moba.fp.ps.netease.com/...`），加载成功显示圆头像；数字是默认头像 id（没有 URL），或网络失败时显示昵称首字占位。

### 赛前悬浮窗

开启后默认显示为一个 **圆形悬浮球**（应用图标裁圆，54dp；有新对局数据时右上角亮金点）：

![overlay ball](docs/screenshots/overlay_ball.png)

- 单击圆球 → 展开紧凑面板（约 20% 屏高，左右两列 5v5）
- 按住圆球可拖动；**拖到屏幕左/右边缘 → 吸附并隐藏**，只在边缘留 26dp 弧边；单击弧边再展开
- 面板标题栏：`圆球`（收成球并靠边隐藏）· `详情 ▾` · `停止`；把面板标题栏拖到左右边缘也会收成靠边圆球
- 靠边隐藏效果（右边缘只露一小段弧）：

![overlay docked](docs/screenshots/overlay_docked.png)

紧凑面板（点圆球后）：

![overlay compact](docs/screenshots/overlay_compact.png)

点「详情 ▾」后（对齐表格，自动按内容收缩、最高 62% 屏高、可滚动）：

![overlay detail](docs/screenshots/overlay_detail.png)

首页「③ 赛前悬浮窗（BP/加载阶段）」→ 授予「显示在其他应用上层」权限 → 开启。

- 前台服务常驻悬浮窗，**每 3 秒**通过 Shizuku 只读**增量**读取最新 `log.txt`（只读新增字节，按 0x0A 切行，UTF-8 解码不跨块）
- 检测到新的 `Recieve CombatGameStart`（进入加载阶段）就刷新：双方 10 人的 **阵营**（我方/敌方）、**昵称**、**类型**（真人/人机）、**段位、段位分、匹配分、隐藏分、修正分**、**组队标记**（双排/三排/四排/五排）、**实验分组**（S/L/H/P）、**位置/补位字段**（倾向 / 主 / 用 / 推荐 / 补位，按日志原始数值显示）
- 简单汇总：我方平均隐藏分 / 敌方平均隐藏分、我方平均匹配分 / 敌方平均匹配分、我 vs 队均隐藏分差（队均不含我）、是否全队最低分
- **默认紧凑不挡视野**：只显示两行汇总 + 我方/敌方两列 5v5（每行：昵称 + 隐藏分 + 「双/三/四/五」「机」小标记）；文字用小号、面板约 20% 屏高
- 点「详情 ▾」：同一面板切换为对齐表格（昵称 | 段 | 段位分 | 匹配 | 隐藏 | 修正），每人第二行显示真人/人机、组队、实验组与位置/补位字段；点「收起 ▴」回到紧凑模式
- 悬浮窗可拖动（按住标题）、右上角「停止」；通知栏也有停止按钮
- 仅本机显示：不联网、不上传、不公屏播报、不自动 BP；不修改任何已有报告/统计逻辑


## 功能（v0.4.0）

- Shizuku 状态检测 / 权限申请 / 一键打开 Shizuku 管理器
- 通过 Shizuku **UserService**（运行在 uid=2000 的 shell 进程）列出候选游戏日志目录、
  分块读取 `log*.txt`（单次 256KB，避开 Binder 事务上限）
- **自动适配不同渠道 / 机型**：用 `PackageManager` 读取本机应用列表（应用名 + 包名；manifest 声明 `QUERY_ALL_PACKAGES`），
  按应用名含「平安京」或包名含 `netease.moba` 找出所有已安装的平安京渠道（应用列表页会显示「已检测到平安京安装：应用名（包名）」）；
  再由 Shizuku 只读服务在 `Android/data/<包名>` 与 `Android/media/<包名>` 下**递归查找含 `log*.txt` 的目录**（最多 6 层），
  不再假设固定包名或固定相对路径。历史渠道包名仍作兜底；支持填自定义目录
- 纯 Kotlin 日志解析（桌面版 `paj-match-report` 的 `logparse` / `pyval` / `aggregate` 移植）：
  - 对局基础：时间、结果、时长、英雄/Ban、加载耗时、地图、战斗服、cid/subid
  - 10 名玩家的昵称、人机、段位、段位分、匹配分、隐藏分、修正分、组队、实验组（S/L/H/P）
  - **玩家头像**：`players_info.icon` 为 URL 时加载并显示（圆形，8MB 内存 LRU 缓存 + 失败负数缓存）；数字 icon 用昵称首字占位
  - 网络：KCP 卡顿次数/累计/最长、RTT 均值/峰值、建链、重连、断连原因
  - 体验：加载 FPS（avg/med/jank/freeze/最差单帧）、热状态、信号/快捷语、投降轮次与最高票、打字发言
  - 匹配：等待时间、取消次数、匹配成功与 `map_guid` 的关联
- 汇总：局数/胜负/胜率、真人局/人机局、KCP 合计、最差网络局、平均隐藏分/匹配分、平均时长、每日汇总
- 多文件：按 `map_guid` 去重、按日期/时刻排序、重编号
- 本地状态：选择变化即时反映；返回后保留报告；解析进度条
- **赛前悬浮窗**：前台服务 + `TYPE_APPLICATION_OVERLAY`，每 3 秒增量轮询 log.txt 的 CombatGameStart，显示双方 10 人基础信息与简单汇总（只读本机日志，不联网）；默认是应用图标圆球，单击展开紧凑面板（约 20% 屏高），拖到屏幕边缘会吸附隐藏成弧边，点「详情」展开对齐表格

尚未移植到 UI 的桌面版报告：S 组 vs 非 S 组 z 检验、隐藏分冻结、趋势 sparkline、玩家相遇、实验分组分布等（解析层字段已就绪，见 `parse/Stats.kt` 的扩展点）。

## 构建

要求：Android Studio（或 JDK 17+）、Android SDK Platform **37.1**（Compose BOM 2026.12 要求 compileSdk 37.1）、
Build-Tools 36+。`gradle.properties` / `app/build.gradle.kts` 固定了 AGP 9.5.3、Gradle 9.9.4、Kotlin 2.5.0、Compose BOM 2026.12.00。

1. 用 Android Studio 打开本目录，等待 Gradle Sync；首次会自动下载依赖。
2. 或命令行（Windows）：

```powershell
$env:JAVA_HOME = "$env:LOCALAPPDATA\Programs\Android Studio\jbr"   # 或任意 JDK 17+
$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"
.\gradlew.bat :app:assembleRelease                # 产物：app\build\outputs\apk\release\app-release.apk
.\gradlew.bat :app:testDebugUnitTest             # 单元测试（含真实日志对照，见下）
```

依赖镜像已配置：`settings.gradle.kts` 优先阿里云（gradle-plugin / google / public），回退 google()/mavenCentral()；
Gradle Wrapper 下载走腾讯云镜像（`gradle/wrapper/gradle-wrapper.properties`）。
release 构建使用 debug 签名（`signingConfig = debug`），方便自用直接安装；正式发布请自备签名。

## 使用

1. 手机上安装 [Shizuku](https://shizuku.rikka.app/) 并按官方指引启动（Android 11+ 可「无线调试」启动；每次重启后需要重新启动 Shizuku）。
2. 打开本应用 → 点「授予 Shizuku 权限」→ 在 Shizuku 弹窗里选 **Allow all the time**。
3. 授权后应用会绑定只读 UserService 并自动列出 `log*.txt`（默认全选）。
4. 点「读取并分析」→ 进入「对局报告」：顶部总览，多天时出现每日汇总，对局卡片点开看详情（服务器、网络、10 人明细、个人定位）。

## 架构

```
app/src/main/java/com/gukashare/pajlog/
├── MainActivity.kt                  入口（ComponentActivity + setContent）
├── shell/PajLogService.kt           Shizuku UserService：运行在 shell 进程，只读 listDir / readChunk
├── data/AppController.kt            Compose 状态机：Shizuku 权限/绑定/读文件/解析进度/报告
├── data/GameApps.kt                 PackageManager 应用列表 → 筛选平安京渠道 → 候选根目录（只读本机）
├── overlay/PreMatchOverlayService.kt  赛前悬浮窗：前台服务、悬浮窗 View、3 秒增量轮询、独立 Shizuku 绑定
├── parse/
│   ├── PV.kt                        Python 字面量解析（pyval.rs 移植）
│   ├── Models.kt                    Player / Match / Conn / NetStat / FpsStat
│   ├── PreMatch.kt                  赛前快照数据类（10 人基础信息 + 简单汇总）
│   ├── LogScanner.kt                逐行事件识别 + 按窗口归属（scan.rs 移植）+ scanPreMatch（新增）
│   ├── Stats.kt                     合并去重、总览、每日汇总、个人定位
│   └── Format.kt                    时间/数字格式化与均值
└── ui/App.kt                        Compose 界面：HomeScreen / ReportScreen / MatchCard / TeamBlock
├── ui/Avatars.kt                    零依赖头像加载：HttpURLConnection + BitmapFactory + LRU 缓存
app/src/main/aidl/com/gukashare/pajlog/IPajLogService.aidl
app/src/test/java/.../LogScannerTest.kt
```

**Shizuku 交互**（`AppController` + `PajLogService`）：

- `Shizuku.pingBinder()` 判断服务是否在运行；`checkSelfPermission()` / `requestPermission()` 申请 API 权限；
  `ShizukuProvider` 由 `dev.rikka.shizuku:provider` 提供（manifest 已声明，API permission 由库合并）。
- 读取走 `Shizuku.bindUserService(UserServiceArgs(ComponentName(packageName, PajLogService::class.java.name)).daemon(false).processNameSuffix("log").version(1), conn)`。
- UserService 进程由 Shizuku 以 shell 身份拉起，所以可以直接 `File("/storage/emulated/0/Android/data/...")`；
  它不执行任何 shell 命令，只提供 `listDir` 和 `readChunk`（只读，无写入/删除/执行）。
- AIDL 方法全部带 id；`destroy() = 16777114` 是 Shizuku 约定。
- 读文件：`readChunk(path, offset, 256*1024)` 循环拼接 → UTF-8 解码（去 BOM）→ 解析。

**解析**与桌面版 `paj-match-report` 的事件/口径一致（见其 `docs/ARCHITECTURE.md`）。差异：单文件扫描（不分块并行）、
`myGuid` 取合并后第一局的 guid；实验组/组队字段已解析并展示在详情里。比较明确的单位：隐藏分取 `model_rank_elo`（0 视为无数据）；
真人/人机局 = 敌方是否全部 `is_robot`；KCP 卡顿同口径（`inNet` = 开局−2s 到结束+15s）。

## 测试

`LogScannerTest`：

- `pythonLiteralParserHandlesLogShapes`：Python 字面量解析（单引号、True/None、\u 转义等）
- `realLogParityWithDesktopCli`：读取 12-04 测试日志（优先环境变量 `PAJ_TEST_LOG`，否则 `../../2026年12月5日00点19分.txt`），
  断言与桌面 CLI 输出一致：4 局、3 胜 1 负、英雄 1022/1135/1039/1076、匹配等待 23/48/19/1s、
  第 2 局投降 3 轮最高 5 票、打字 9 条 90 字等。找不到日志时自动跳过（Assume）。

## 已知限制 / 待办

- 需要 Shizuku 在运行（重启后要重新启动；HarmonyOS NEXT 无 ADB 不可用）。
- 很多 OEM 的 `Android/data` 读取行为有差异；首次使用先确认日志目录可列出。
- 未做 SAF 导入兜底；未做缓存/增量解析；解析在内存中完成（单文件几 MB 无压力）。
- 头像加载需要联网（仅 `moba.fp.ps.netease.com` 的 http 图片，`network_security_config` 只对该域名放行明文）；离线或加载失败时自动退回昵称首字。数字 `icon`（默认头像 id）没有对应 URL，也显示首字。
- 赛前悬浮窗需要「显示在其他应用上层」权限（`SYSTEM_ALERT_WINDOW`）与正在运行的 Shizuku；是前台服务（通知栏常驻，可停止）。应用进程被系统杀死后悬浮窗随即结束。
- 悬浮窗只监听当前最新日志文件（优先 `log.txt`，否则最新修改的 `log*.txt`）的新增内容；检测到日志被轮转/截断会从头重读。它只在日志出现 `CombatGameStart` 后才显示完整信息（`MatchSuccess` 阶段还没有分数数据）。
- 位置/补位字段（`tendency` / `tendency_main` / `tendency_used` / `recommend_positions` / `is_fill_in`）只显示原始数值，不解释位掩码含义。
- 应用列表探测需要 `QUERY_ALL_PACKAGES` 权限（仅本机读取应用名/包名，不上传）；没检测到时仍会尝试历史渠道目录，也可手动填日志目录。递归查找只读列目录（`findLogDirs`，最多 6 层/4000 项/8 个结果）。
- 日志格式若变化，解析会漏字段而不是崩溃（缺省显示 `—`）。
- 依赖镜像若全部不可达，会自动回退官方仓库（`settings.gradle.kts`）。
