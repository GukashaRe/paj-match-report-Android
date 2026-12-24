# 平安京对局档案 · paj-match-report-Android

《决战！平安京》本地对局日志解析工具（Android）——**Kotlin + Jetpack Compose + Shizuku 只读读取**。

> 个人复盘工具 · **非官方** · 与网易 / 平安京官方无任何关联 · 详见 [DISCLAIMER.md](DISCLAIMER.md)

[![Kotlin](https://img.shields.io/badge/Kotlin-2.5.0-7F52FF?logo=kotlin&logoColor=white)](https://kotlinlang.org/)
[![Compose BOM](https://img.shields.io/badge/Compose%20BOM-2026.12.00-4285F4?logo=jetpackcompose&logoColor=white)](https://developer.android.com/jetpack/compose)
[![minSdk](https://img.shields.io/badge/minSdk-26%20(Android%208.0)-3DDC84?logo=android&logoColor=white)]()
[![License](https://img.shields.io/badge/License-MIT-2E8B57.svg)](LICENSE)
[![Version](https://img.shields.io/badge/version-0.12.0-informational)]()

<!-- 若创建了 GitHub Release，可把此处换成下载链接 -->

## 目录

- [这是什么](#这是什么)
- [功能](#功能)
- [截图](#截图)
- [下载与安装](#下载与安装)
- [使用](#使用)
- [权限说明与隐私](#权限说明与隐私)
- [工作原理](#工作原理)
- [构建](#构建)
- [测试](#测试)
- [项目结构](#项目结构)
- [已知限制与 FAQ](#已知限制与-faq)
- [版本历史](#版本历史)
- [相关项目](#相关项目)
- [官方质疑 Q&A](#官方质疑-qa)
- [参与贡献](#参与贡献)
- [免责声明与许可](#免责声明与许可)

## 这是什么

用 **Shizuku** 以只读的 ADB shell 身份，在手机上直接读取《决战！平安京》客户端写在
`Android/data/<包名>/…` 下的对局日志，并在本机解析成可读的报表与赛前悬浮窗。

- 纯 Kotlin + Jetpack Compose，无 Rust / JNI
- 无注入、不改游戏、不改包、不 root
- **不上传日志**；解析全部在本机完成
- 与桌面版 [paj-match-report](https://github.com/GukashaRe/paj-match-report) 的解析口径对齐
- 当前版本：**0.12.0**（versionCode 18）

## 功能

- **Shizuku 只读读取**：通过官方推荐的 **UserService + AIDL**（运行在 uid=2000 的 shell 进程）列出目录、分块读取 `log*.txt`（256KB/次，避开 Binder 1MB 事务上限），只提供只读方法
- **自动适配不同渠道 / 机型**：
  - 用 `PackageManager` 读取**本机应用列表（应用名 + 包名）**，按应用名含「平安京」或包名含 `netease.moba` 找出已安装的渠道；界面显示「已检测到平安京安装：应用名（包名）」
  - 由 Shizuku 只读服务在 `Android/data/<包名>` 与 `Android/media/<包名>` 下**递归查找含 `log*.txt` 的目录**（最多 6 层，4000 项 / 8 个目录上限），不再假设固定相对路径
  - 历史硬编码渠道包名做兜底；也支持手填自定义目录
  - **多渠道共存**：检测到多个平安京安装时，「日志文件」卡片会显示渠道选择器（`自动（全部）` / 各渠道）；切换后立即只列该渠道的日志；自动模式下每条日志标注所属渠道；悬浮窗同步跟随该选择（自动时取最新写入的日志）
- **式神胜率榜（官方数据，实时）**：首页入口「查看式神胜率榜」；打开时通过 OkHttp GET 官方 `g78_op_stat_hero_rank_new_v2/free_convey`（不带 callback，直接 JSON，`hero_type=&limit=200&mode=-127`），显示 142 位式神的 **胜率 / 出场率 / KDA / 场均击杀**；支持按这四项排序、手动刷新、错误重试，并显示官方数据日期（dateid）。还支持**按式神名称模糊搜索**（连续子串、顺序子序列如「白主」→ 白藏主、式神 ID）、**按主推荐分路筛选**（上/中/野/下/辅），以及社区口径的 **「分路加权」参考排名**（把四项数据分别换算成全榜百分位，再按分路权重加权：辅助击杀权重为 0、打野提高击杀权重等；页面「加权说明」弹窗给出完整公式/权重并明确非官方排名）。点式神打开详情；式神详情页也会显示该式神的官方胜率/出场率/KDA/场均击杀与胜率排名。只 GET 公开数据，不上传任何本机信息
- **式神详情（点击查看）**：对局卡片里的英雄名 / Ban 名带下划线，点击弹出式神详情：定位、推荐分路、标签、评分、基础属性与成长、技能（含描述与技能成长）、推荐加点、推荐灵咒（名称/图标/冷却/解锁等级/染色技能描述，点卡片看官方预览图）、推荐阴阳术（名称/图标/染色说明）、推荐装备、式神攻略、传记、皮肤、CV；**技能描述、灵咒描述与阴阳术说明按官方标记染色**（法术伤害紫、物理伤害红、回复绿、控制金等，浅色/深色主题分别适配可读色）；官方未解析的模板占位符（如 `{damage[1].base}`）已过滤/显示为 `?`；并显示**式神大头照/立绘**（256×512 卡片图）、每个技能的**官方缩略图**、全部**皮肤预览缩略图**（点缩略图可看大图）——图片 URL 来自官方 `g78_pics` 映射，加载需联网（HTTPS CDN），失败显示首字占位；数据离线内置（来源官方 `free_convey` + `g78_pics` + `g78_mantra` + `g78_talent`）
- **对局分享图（系统分享）**：每张对局卡片底部右侧新增「分享图 ↗」→ 本机 Canvas 生成 1080px 宽 PNG（写入 `cache/share/`）→ 通过 `FileProvider` 临时授权 + 系统分享面板 `ACTION_SEND` 分享到社交 App。分享图**只包含敌我阵容**：结果、日期时间、时长、我的式神，我方/敌方各 5 人（自己昵称完整；**其他玩家昵称仅保留首字符 + ＊**；隐藏分、人机标记、队伍隐均）。**不包含**服务器名、cid/subid、对局/地图 ID、IP/nat、网络 KCP/RTT/FPS、聊天、ban 列表、其他玩家头像、GUID 等数据
- **设置页（首页右上角齿轮）**：
  - **应用内更新**：默认启动时静默检查 GitHub latest release；也可手动「检查更新」。有新版本时弹窗显示版本/更新说明/大小，点「下载更新」下载 APK；下载通道可选「直连 GitHub」或「gh-proxy」（经 `https://gh-proxy.com/` 前缀代理 API、APK 与 `SHA256SUMS.txt`）；下载完成后校验大小，并尽量用 Release 的 `SHA256SUMS.txt` 校验 SHA-256，再通过 FileProvider 交给系统安装器（需用户在系统弹窗确认并允许「安装未知应用」，应用不会静默安装）。已下载的更新包在 `cache/updates/`
  - **主题色设置**：6 套主题色种子（松绿 / 金桂 / 湖蓝 / 绯红 / 紫藤 / 樱花），自动随系统深色/浅色；**「Material3 主题（动态取色）」开关**（Android 12+ 使用 Material You 壁纸动态取色；关闭时使用所选主题色）
  - **缓存管理**：显示 `cacheDir` 当前缓存大小（分享图 PNG、已下载的更新包等），「清理缓存」会清理文件缓存、图片内存 LRU、式神详情/榜单内存缓存并刷新大小显示
  - **GitHub 页面**（浏览器打开仓库）、**关于**（版本、非官方声明）与**鸣谢名单**弹窗（Shizuku / Compose / AndroidX / Material Icons / Kotlin / OkHttp / 官方公开数据 / gh-proxy / 贡献者）
  - 全站 UI 使用 **Material Icons Extended**：设置、搜索、筛选、排序、奖杯、刷新、返回、关闭、下载、清理、分享、展开/收起、Shizuku/悬浮窗等均有图标并带 `contentDescription`
- **纯 Kotlin 日志解析**（桌面版 `pyval` / `logparse` / `aggregate` 移植）：
  - 对局基础：时间、结果、时长、英雄/Ban、加载耗时、地图、战斗服、cid/subid；**式神 ID → 中文名**（内置 142 位式神离线映射，例如 1076 → 白藏主、1022 → 般若；未知 ID 回退显示原数字）
  - 10 名玩家的昵称、人机、段位、段位分、匹配分、隐藏分、修正分、组队、实验组（S/L/H/P）
  - **玩家头像**：`players_info[guid].icon` 是 URL 时加载显示（圆形；8MB 内存 LRU + 失败负数缓存）；数字 icon（默认头像 id）或无网络/加载失败时用昵称首字占位
  - 网络：KCP 卡顿次数/累计/最长、RTT 均值/峰值、建链、重连、断连原因
  - 体验：加载 FPS（avg/med/jank/freeze/最差单帧）、热状态、信号/快捷语、投降轮次与最高票、打字发言
  - 匹配：等待时间、取消次数、按 `map_guid` 关联
- **汇总**：局数/胜负/胜率、真人局/人机局、KCP 合计、最差网络局、平均隐藏分/匹配分、平均时长、每日汇总（多天日志时）
- **多文件**：按 `map_guid` 去重、按日期/时刻排序、重编号
- **赛前悬浮窗（见下）**：圆球形态 + 紧凑面板 + 详情表格；每 3 秒只读增量轮询 `log.txt`
- **本地状态**：选择即时反映、返回后保留报告、解析进度条

尚未移植到 UI 的桌面版报告：S 组 vs 非 S 组 z 检验、隐藏分冻结、趋势 sparkline、玩家相遇、实验分组分布等（解析字段已就绪，可在 `parse/Stats.kt` 扩展）。

## 截图

| 首页（Shizuku 状态 + 日志选择） | 报告（总览 + 对局列表） | 对局详情（展开） |
|---|---|---|
| ![home](docs/screenshots/home.png) | ![report](docs/screenshots/report.png) | ![detail](docs/screenshots/avatars.png) |

### 赛前悬浮窗

默认是 **应用图标裁圆的 54dp 悬浮球**（有新对局数据时右上角亮金点）：

![overlay ball](docs/screenshots/overlay_ball.png)

- 单击圆球 → 展开紧凑面板（约 20% 屏高，左右两列 5v5）
- 按住圆球拖动；**拖到屏幕左/右边缘 → 吸附并隐藏**，只在边缘留 26dp 弧边；单击弧边再展开
- 面板标题栏：`圆球`（收成球并靠边隐藏）· `详情 ▾` · `停止`；把面板标题栏拖到左右边缘也会收成靠边圆球
- 靠边隐藏效果（右边缘只露一小段弧）：

![overlay docked](docs/screenshots/overlay_docked.png)

紧凑面板（点圆球后）：

![overlay compact](docs/screenshots/overlay_compact.png)

点「详情 ▾」后（对齐表格，自动按内容收缩、最高 62% 屏高、可滚动）：

![overlay detail](docs/screenshots/overlay_detail.png)

### 式神详情（点击英雄 / Ban 名）

对局卡片里的英雄名和 Ban 名都带下划线，点一下即可查看该式神的官方详情（文本离线内置，图片联网加载）：

![hero detail](docs/screenshots/hero_detail.png)

皮肤预览缩略图（可横向滑动；点缩略图看大图）：

![hero skins](docs/screenshots/hero_skins.png)

![hero skin preview](docs/screenshots/hero_skin_preview.png)

推荐灵咒（名称 / 图标 / 冷却 / 解锁等级 / 染色描述；点卡片看官方预览图）：

![hero mantras](docs/screenshots/hero_mantra.png)

![hero mantra preview](docs/screenshots/hero_mantra_preview.png)

推荐阴阳术（名称 / 图标 / 染色说明；官方 0 空槽位不显示）：

![hero talents](docs/screenshots/hero_talent.png)

式神胜率榜（官方数据；可按胜率 / 出场率 / KDA / 场均击杀排序，点式神看详情）：

![hero rank](docs/screenshots/hero_rank.png)

式神榜：名称搜索 / 分路筛选 / 分路加权参考排名（社区口径，非官方）：

![rank search](docs/screenshots/rank_search.png)

![rank weighted](docs/screenshots/rank_weighted.png)

分路加权说明（权重与公式，透明可核对）：

![rank weight info](docs/screenshots/rank_weight_info.png)

### 设置页

首页右上角齿轮进入：启动时更新检查、直连 / gh-proxy、6 套主题色 + Material3 动态取色开关、缓存大小/清理、GitHub 页面、关于与鸣谢名单。

![settings](docs/screenshots/settings.png)

### 对局分享图

每张对局卡片底部右侧「分享图 ↗」：只分享敌我阵容，**自己昵称完整，其他玩家昵称仅保留首字符 + ＊**；不含服务器/网络/聊天等数据。

![share image](docs/screenshots/share_image.png)

通过系统分享面板选择社交 App（分享图写入 `cache/share/`，由 `FileProvider` 临时授权；应用本身不上传）：

![share sheet](docs/screenshots/share_sheet.png)

## 下载与安装

1. 安装并启动 [Shizuku](https://shizuku.rikka.app/)（Android 11+ 可以直接「无线调试」启动；每次重启后通常需要重新启动 Shizuku；不需要 root）。
2. 获取 APK：
   - [下载 v0.11.0 APK](https://github.com/GukashaRe/paj-match-report-Android/releases/download/v0.11.0/paj-log-android-0.11.0.apk)（1.77 MB）
   - SHA-256：`3bf14b2da3981799c05a230e9a787dad62166e2bbeecc2a944b330d87118ff15`
   - 或从 [Releases](https://github.com/GukashaRe/paj-match-report-Android/releases) 页面下载，也可以按 [构建](#构建) 自行编译。
   - 同 Release 还附带 `SHA256SUMS.txt`；v0.5.1 起 APK 由 GitHub Actions 在 Release 发布时自动构建并用 gh CLI 上传。
   - **v0.11.0 APK 由专属 release 签名密钥签名**（证书 DN `CN=GukashaRe, OU=PajLog, O=GukashaRe`；证书 SHA-256 `037c953a2456e8fef7c28f720f112ec0c340bc5a9e242bd38bec78327562c246`）。
3. 用系统安装器安装 APK（允许「安装未知应用」；release 与旧版同签名，可直接覆盖安装）。
4. 打开「平安京对局档案」→「授予 Shizuku 权限」→ 在 Shizuku 弹窗里选 **Allow all the time**。

最低系统：Android 8.0（API 26）；targetSdk 37。需要在设备上已安装 Shizuku；**HarmonyOS NEXT 无 ADB，不可用**。

## 使用

1. 打开应用，首页 ① 卡片显示 Shizuku 状态；授权后会自动连接只读读取服务并列出日志（默认全选）。
2. 「② 日志文件」上方会显示检测到的平安京安装（应用名 + 包名）与日志目录；「全选 / 全不选」可调选择；自定义目录输入框可手动指定目录后「扫描此目录」。
3. 点「读取并分析（N 个文件）」→ 进入「对局报告」：顶部总览，多天日志出现「每日汇总」；点对局卡片展开详情（服务器、网络、10 人明细、个人定位、头像）；卡片里的英雄名 / Ban 名带下划线，点击可打开式神详情弹窗。首页还有「式神胜率榜（官方数据）」入口，可查看/排序官方胜率榜（无需 Shizuku）。每张对局卡片底部右侧有「分享图 ↗」，可生成只含敌我阵容的脱敏分享图并调起系统分享面板（自己昵称完整，其他玩家昵称仅保留首字符 + ＊）。首页右上角齿轮可打开「设置」：应用内更新（直连 / gh-proxy）、主题色与 Material3 动态取色、缓存管理、GitHub 页面、关于与鸣谢名单。
4. 「③ 赛前悬浮窗」：授予「显示在其他应用上层」权限 → 开启。开启后每 3 秒通过 Shizuku 只读增量读取最新 `log.txt`；出现新的 `Recieve CombatGameStart`（进入加载阶段）时刷新：
   - 双方 10 人：阵营（我方/敌方）、昵称、类型（真人/人机）、段位、段位分、匹配分、隐藏分、修正分、组队标记（双排/三排/四排/五排）、实验分组（S/L/H/P）、位置/补位字段（倾向 / 主 / 用 / 推荐 / 补位，日志原始数值）
   - 简单汇总：我方平均隐藏分 / 敌方平均隐藏分、我方平均匹配分 / 敌方平均匹配分、我 vs 队均隐藏分差（队均不含我）、是否全队最低分
   - 悬浮窗仅本机显示：不联网、不上传、不公屏播报、不自动 BP、不做自动决策/战术建议

> 靠边隐藏后，建议直接点击露出的弧边展开；屏幕边缘的滑动可能被全面屏手势导航当成「返回」。想移动它，先点开面板再拖 / 或点圆球收起后再拖。

## 权限说明与隐私

| 权限 | 用途 |
|---|---|
| `moe.shizuku.manager.permission.API_V23` | Shizuku API 权限（用户在 Shizuku 弹窗手动授予；只读日志文件） |
| `QUERY_ALL_PACKAGES` | **仅本机**读取应用列表（应用名 + 包名），识别各渠道平安京安装并定位其日志目录；不上传 |
| `INTERNET` | 访问官方公开资源：CDN 图片（玩家头像 `moba.fp.ps.netease.com`，允许 http 明文；式神大头照/技能图标/皮肤/灵咒预览 `yysmoba.fp.ps.netease.com` HTTPS）与官方胜率榜 API（`comp-sync.webapp.163.com` HTTPS，只 GET 公开数据）；以及可选的 GitHub Releases 更新检查/下载（`api.github.com`、`github.com`，或设置里的 `gh-proxy.com` 前缀代理，HTTPS）；不发送日志、账号或设备标识；无网络不影响日志解析与离线详情文本，图片/榜单会显示占位或错误重试 |
| `REQUEST_INSTALL_PACKAGES` | 仅用于应用内更新：下载新 APK 后交给系统安装器，必须由用户在系统弹窗确认并允许「安装未知应用」；应用不会静默安装 |
| `SYSTEM_ALERT_WINDOW` | 赛前悬浮窗（悬浮球 / 面板） |
| `FOREGROUND_SERVICE`、`FOREGROUND_SERVICE_SPECIAL_USE`、`POST_NOTIFICATIONS` | 悬浮窗前台服务与通知栏常驻提示（可随时停止） |

- **不申请**：存储读写（除 Shizuku 只读服务外）、位置、相机、麦克风、通讯录、短信、电话等权限
- **应用内更新与网络**：只有开启「启动时检查并下载更新」或手动点「检查更新」时，才访问 GitHub Releases（`api.github.com`、`github.com`，或用户在设置里选择的 `gh-proxy.com` 前缀代理）；请求不带日志、昵称、GUID、账号或设备标识；下载的 APK 保存在 `cacheDir/updates/`，属于缓存可清理；安装始终由系统安装器与用户确认。关闭开关后启动不会自动检查更新
- **不包含**：账号登录、云同步、广告、统计/崩溃 SDK；日志与解析结果永远不离开设备
- 日志里有昵称、角色 GUID、IP 等，分享前请自行脱敏；本应用**不提供原始日志导出/云上传**，只提供本机生成的脱敏「分享图」
- **分享图边界**：仅含结果、日期时间、时长、我的式神、我方/敌方阵容（昵称、人机标记、隐藏分、队伍隐均）；自己昵称完整，其他玩家昵称只保留首字符、其余为＊；**不含**服务器名、cid/subid、对局/地图 ID、IP/nat、网络 KCP/RTT/FPS、聊天、ban 列表、其他玩家头像、GUID 等数据。分享图只在本机生成，只有你主动在系统分享面板选择 App 时才会由你发送给第三方
- 第三方细节与完整条款见 [DISCLAIMER.md](DISCLAIMER.md)

## 工作原理

```
日志文件（任意扩展名）
  │  ① 应用列表：PackageManager → 应用名/包名 → 平安京渠道包（+ 历史渠道兜底）
  │  ② Shizuku UserService（uid 2000，只读）：findLogDirs → 找到含 log*.txt 的目录
  │     listDir / fileSize / readChunk（256KB/次）→ UTF-8 文本
  ▼
纯 Kotlin 解析：PyLiteral → LogScanner（逐行事件识别 + inWindow/inNet 窗口归属）
  │  → Match / Conn 模型 → Stats（合并去重 / 总览 / 每日 / 个人定位）
  ▼
Compose 界面：首页 / 报告 / 对局详情 / 头像与式神图片（OkHttp + LRU）
      + 赛前悬浮窗：前台服务，每 3 秒只读增量 log.txt → LogScanner.scanPreMatch → 悬浮球/面板/详情表格
```

**Shizuku 交互**（`data/AppController.kt` + `shell/PajLogService.kt`）：

- `Shizuku.pingBinder()` 判断服务；`checkSelfPermission()` / `requestPermission()` 申请 API 权限；
  `ShizukuProvider` 由 `dev.rikka.shizuku:provider` 提供（manifest 已声明，API 权限由库合并）。
- 读取走 `Shizuku.bindUserService(UserServiceArgs(ComponentName(packageName, PajLogService::class.java.name)).daemon(false).processNameSuffix("log").version(3), conn)`。
- UserService 进程由 Shizuku 以 shell 身份拉起，可以直接 `File("/storage/emulated/0/Android/data/...")`；
  它**不执行任何 shell 命令**，只提供 `listDir`、`readChunk`、`fileSize`、`findLogDirs`（只读；无写入/删除/执行）。
- AIDL 方法全部带 id；`destroy() = 16777114` 是 Shizuku 约定。
- 读文件：`readChunk(path, offset, 256*1024)` 循环拼接 → UTF-8 解码（去 BOM）→ 解析。

**解析口径**与桌面版一致：隐藏分取 `model_rank_elo`（0 视为无数据）；真人/人机局看敌方是否全 `is_robot`；
KCP 卡顿窗口 `inNet` = 开局 −2s 到结束 +15s；`inWindow` = 本局开始 → 下一局开始。差异：单文件扫描（不分块并行）、
`myGuid` 取合并后第一局的 guid。

## 构建

要求：Android Studio（或 JDK 17+）、Android SDK Platform **37.1**（Compose BOM 2026.12 要求 compileSdk 37.1）、
Build-Tools 36+。`app/build.gradle.kts` 固定：AGP **9.5.3**、Gradle **9.9.4**、Kotlin **2.5.0**、Compose BOM **2026.12.00**。

```powershell
$env:JAVA_HOME = "$env:LOCALAPPDATA\Programs\Android Studio\jbr"   # 或任意 JDK 17+
$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"
.\gradlew.bat :app:assembleRelease                # 产物：app\build\outputs\apk\release\app-release.apk
.\gradlew.bat :app:testDebugUnitTest             # 单元测试（10 个，含日志对照、分享脱敏、分路加权与版本比较）
```

- 依赖镜像已配置：`settings.gradle.kts` 优先阿里云（gradle-plugin / google / public），回退 `google()`/`mavenCentral()`；
  Gradle Wrapper 下载走腾讯云镜像（`gradle/wrapper/gradle-wrapper.properties`）。
- **release 正式构建**：开启 R8 代码压缩/优化（`isMinifyEnabled = true`）+ 资源压缩（`isShrinkResources = true`），
  规则在 `app/proguard-rules.pro`（保留 Shizuku UserService、AIDL Stub 与 Shizuku API 类名，避免反射实例化被裁）。
  R8 后 APK 从约 **8.9 MB → 1.28 MB**（约 −86%）。
- 本地构建默认仍用 debug 签名（`signingConfig = debug`），与旧版本同签名可直接覆盖安装（个人自用）。
- 也支持用环境变量提供稳定签名（本地可选 / CI secrets 自动使用）：`ANDROID_KEYSTORE_FILE`（keystore 文件路径）、
  `ANDROID_KEYSTORE_PASSWORD`、`ANDROID_KEY_ALIAS`、`ANDROID_KEY_PASSWORD`；未设置时自动回退 debug 签名。
  正式对外分发请使用自己的发布签名。
- 如需可复现的 GitHub Actions 发布流水线，可仿照桌面版 [paj-match-report](https://github.com/GukashaRe/paj-match-report) 的 `.github/workflows/`。

## 自动发布（GitHub Actions + gh CLI）

工作流：`.github/workflows/release.yml` —— **只在「发布 Release」时运行**（`on: release: types: [published]`），
平时 push 不会触发，也**不依赖本机打包/上传**。

流程（ubuntu-latest）：

1. 检出该 Release 对应的 tag；校验 `tag`（`vX.Y.Z`）与 `app/build.gradle.kts` 的 `versionName` 一致（不一致直接失败）
2. `actions/setup-java@v4`（JDK 21 / temurin）+ `android-actions/setup-android@v3`，安装 SDK Platform 37.1、build-tools 36
3. `./gradlew :app:testDebugUnitTest`（10 个单测；没有真实日志 fixture 时相应测试自动 skip）
4. `./gradlew :app:assembleRelease`（R8 + 资源压缩）
5. 生成 `paj-log-android-<version>.apk` 与 `SHA256SUMS.txt`，上传为 workflow artifact 备份
6. **用 `gh release upload "$TAG" … --clobber`** 把 APK 与校验和附到触发本次运行的 GitHub Release（`permissions: contents: write`）

### 发版步骤（无需本地上传）

1. 改 `app/build.gradle.kts` 的 `versionName` / `versionCode` 并提交推送到 `main`
2. 在 GitHub 网页 **Releases → Draft a new release**，新建 tag `vX.Y.Z`（与 `versionName` 相同），点 **Publish release**
   - 或 `gh release create vX.Y.Z --title "vX.Y.Z" --notes "..."`
3. 发布后 Actions 自动构建并在几分钟内把 `paj-log-android-vX.Y.Z.apk`、`SHA256SUMS.txt` 上传到该 Release

### Release 签名（已配置）

本仓库（`GukashaRe/paj-match-report-Android`）已在 **Settings → Secrets and variables → Actions** 配置专属 release 签名：

| Secret | 内容（值不公开） |
|---|---|
| `ANDROID_KEYSTORE_BASE64` | 专属 release keystore（PKCS12，RSA 4096，有效期 100 年）的 Base64 |
| `ANDROID_KEYSTORE_PASSWORD` | keystore 密码 |
| `ANDROID_KEY_ALIAS` | `pajlog` |
| `ANDROID_KEY_PASSWORD` | key 密码 |

- 证书 DN：`CN=GukashaRe, OU=PajLog, O=GukashaRe, L=Unknown, ST=Unknown, C=CN`
- 证书 SHA-256：`037c953a2456e8fef7c28f720f112ec0c340bc5a9e242bd38bec78327562c246`
- 工作流把 secret 解码到 runner 临时文件并通过 `ANDROID_KEYSTORE_FILE` 交给 Gradle，release 用该签名。
- **keystore 与密码只保存在作者本机**（`signing/` 目录，不提交 git、不进入 CI 日志）；请自行备份。丢失后无法再发布同签名的升级包。
- 没有配置 secrets 的情况下工作流会回退 debug 签名（每次 runner 的 debug key 不同，不能覆盖旧版）。
- 因为签名与早期本地 debug 签名不同，**首次安装 v0.5.1 或之后版本需要先卸载旧版本**；之后由同一 release key 签名的版本可直接覆盖升级。

## 测试

`app/src/test/java/com/gukashare/pajlog/` 下的 `LogScannerTest.kt`、`SharePrivacyTest.kt`、`HeroRankStrengthTest.kt`、`VersionCompareTest.kt`（JUnit，JVM，共 10 个）：

- `pythonLiteralParserHandlesLogShapes`：Python 字面量解析（单引号、True/None、整数/浮点、`\u` 转义）
- `realLogParityWithDesktopCli`：读取 12-04 测试日志（优先环境变量 `PAJ_TEST_LOG`，否则 `../../2026年12月5日00点19分.txt`），
  断言与桌面 CLI 输出一致：4 局、3 胜 1 负、英雄 1022/1135/1039/1076、匹配等待 23/48/19/1s、第 2 局投降 3 轮最高 5 票、打字 9 条 90 字等。找不到日志时自动跳过（Assume）
- `preMatchSnapshotFromCombatLine`：赛前快照（10 人、人机/真人、平均隐藏分 1170.8 / 1209 / 1404.8、我的 1156、组队与位置字段）
- `gameCandidateMatching`：应用名/包名 → 平安京渠道匹配规则
- `heroIdToNameMapping`：142 位式神 ID → 名称映射（如 1076 → 白藏主）
- `SharePrivacyTest.maskNameKeepsSelfAndMasksOthers`：分享图昵称脱敏——自己完整；其他人仅保留首字符 + ＊；空名/单字符/代理对
- `HeroRankStrengthTest.laneWeightsAreNormalizedAndLaneSpecific`：分路权重各自合计 1；辅助击杀权重为 0、未知分路有默认权重
- `HeroRankStrengthTest.weightedScoreUsesLaneWeightsAndPercentiles`：分路百分位与加权分数计算（辅助击杀不计分、打野高击杀加权更高等）
- `HeroRankStrengthTest.nameFuzzySearchSupportsSubstringIdAndSubsequence`：式神名称连续子串 / 去空白 / 顺序子序列（「白主」）/ ID 搜索
- `VersionCompareTest.comparesSemverTagsAndCurrentVersion`：更新版本比较（`v0.12.0 > 0.11.0`、`0.9.9 < 0.11.0` 等）

## 项目结构

```
app/src/main/java/com/gukashare/pajlog/
├── MainActivity.kt                    入口（ComponentActivity + setContent）
├── shell/PajLogService.kt             Shizuku UserService：只读 listDir / readChunk / fileSize / findLogDirs
├── data/AppController.kt              Compose 状态机：Shizuku 权限/绑定/读文件/解析进度/报告
├── data/GameApps.kt                   PackageManager 应用列表 → 平安京渠道 → 候选根目录（只读本机）
├── data/HeroDetails.kt                读取 assets/hero_details.json → 式神详情模型与内存缓存
├── data/HeroRank.kt                   官方式神胜率榜：OkHttp GET + JSON 解析 + 进程缓存
├── data/HeroRankStrength.kt           分路加权参考分（百分位归一化 + 分路权重 + 名称模糊匹配，纯 Kotlin）
├── data/AppSettingsStore.kt           设置单一状态源（SharedPreferences）：更新开关/通道、主题色、Material3 动态取色
├── data/CacheManager.kt               cacheDir 大小统计与清理
├── data/UpdateCenter.kt               应用内更新：GitHub latest release → 直连/gh-proxy 下载 → SHA-256 校验 → 系统安装器
├── data/VersionCompare.kt             语义版本比较（纯 Kotlin）
├── data/NetworkClient.kt              共享 OkHttpClient（图片、官方榜单 API、更新检查/下载）
├── share/ShareImage.kt                 对局分享图 Canvas 渲染（1080px PNG；只含敌我阵容）+ FileProvider 导出 Intent
├── share/SharePrivacy.kt               分享图昵称脱敏规则（自己完整，他人首字符 + ＊；纯 Kotlin 可单测）
├── overlay/PreMatchOverlayService.kt  赛前悬浮窗：前台服务、圆球/面板/详情、3 秒增量轮询、独立 Shizuku 绑定
├── overlay/OverlayBallView.kt         圆形悬浮球 View（应用图标裁圆 + 金环 + 新数据提示点）
├── parse/
│   ├── PV.kt                          Python 字面量解析（pyval.rs 移植）
│   ├── Models.kt                      Player / Match / Conn / NetStat / FpsStat
│   ├── PreMatch.kt                    赛前快照数据类（10 人基础信息 + 简单汇总）
│   ├── LogScanner.kt                  逐行事件识别 + 按窗口归属（scan.rs 移植）+ scanPreMatch
│   ├── Stats.kt                       合并去重、总览、每日汇总、个人定位
│   └── Format.kt                      时间/数字格式化与均值
└── ui/
    ├── App.kt                         Compose 界面：HomeScreen / ReportScreen / MatchCard / TeamBlock / OverlayCard
    ├── Avatars.kt                     图片加载与缓存：OkHttp + BitmapFactory + 8MB LRU 缓存
    ├── HeroDetailDialog.kt            点击英雄/Ban 名后的式神详情弹窗
    ├── HeroMarkup.kt                  官方技能颜色标记 → Compose AnnotatedString（主题适配）
    ├── HeroRankScreen.kt              首页入口 + 式神榜（名称搜索 / 分路筛选 / 分路加权 / 加权说明 / 详情）
    ├── Theme.kt                       6 套 Material3 主题色种子 + 系统深浅色 + Android 12+ 动态取色
    ├── SettingsScreen.kt              设置页（更新 / 主题 / 缓存 / GitHub / 关于 / 鸣谢）
    ├── UpdateDialog.kt                全局更新弹窗（发现新版本 / 下载进度 / 安装 / 失败 / 已最新）
    ├── RemoteImage.kt                 远程图片（式神大头照/技能图标/皮肤预览），复用头像 LRU 缓存
    └── ShareMatchButton.kt            对局卡片「分享图」按钮（后台渲染 PNG + 系统分享面板）
app/src/main/assets/hero_details.json   离线式神详情（官方 free_convey + g78_pics + g78_mantra + g78_talent 精简，142 位 + 14 灵咒 + 62 阴阳术，约 1.0MB）
app/src/main/aidl/com/gukashare/pajlog/IPajLogService.aidl
app/src/main/res/xml/network_security_config.xml   仅 moba.fp.ps.netease.com 允许 http
app/src/main/res/xml/file_paths.xml        FileProvider 仅暴露 cache/share/（分享图）与 cache/updates/（更新 APK）
app/src/test/java/com/gukashare/pajlog/LogScannerTest.kt
app/src/test/java/com/gukashare/pajlog/SharePrivacyTest.kt   分享图昵称脱敏单测
app/src/test/java/com/gukashare/pajlog/HeroRankStrengthTest.kt   分路加权与名称模糊搜索单测
app/src/test/java/com/gukashare/pajlog/VersionCompareTest.kt   更新版本比较单测
app/proguard-rules.pro                R8 保留规则
docs/screenshots/                     README 截图
DISCLAIMER.md                         免责声明
```

## 已知限制与 FAQ

**Q：为什么需要 Shizuku，不能用普通存储权限？**
A：Android 11+ 普通应用无法访问其他应用的 `Android/data`；Shizuku 借 ADB shell 身份（uid 2000）只读访问。它没有 root，也读不了 `/data/data` 私有目录，只能读 shell 能读到的日志文件。

**Q：会封号吗？算外挂吗？**
A：本工具只读本机日志、不注入不修改、不自动操作，没有游戏内影响；但它仍是第三方工具，是否允许请以游戏用户协议和您所在平台规则为准。详见 [DISCLAIMER.md](DISCLAIMER.md)。

**Q：重启后悬浮窗/读取失效？**
A：Shizuku 在非 root 模式下重启设备后需要重新启动（Android 11+ 可用无线调试）；启动后回到应用点「刷新状态」。

**Q：华为/鸿蒙能用吗？**
A：Android / EMUI / HarmonyOS 4 及以下（带 ADB/无线调试）通常可用；**HarmonyOS NEXT** 使用 HDC 无 ADB，Shizuku 无法启动，不可用。部分 EMUI 无「无线调试」入口，需要电脑 ADB 启动 Shizuku。

**Q：为什么赛前悬浮窗在 BP 早期没有数据？**
A：`CombatGameStart` 之前的 `MatchSuccess` 日志只有 guid/组队/人机标记，没有段位、隐藏分、匹配分等字段；完整 10 人基础信息在加载阶段（`CombatGameStart`）才出现，之前显示「等待进入下一局」。

**Q：靠边隐藏的球拖不出来？**
A：点露出的弧边先展开面板（或再点「圆球」收起后拖动）；屏幕边缘滑动可能被系统当成返回手势。

**其它限制**

- 没有 SAF 导入兜底；没有持久化缓存/增量解析（解析在内存完成，单文件几 MB 无压力）。
- 赛前悬浮窗是前台服务（通知栏常驻，可停止）；应用进程被系统杀死后悬浮窗随即结束。
- 玩家头像网络仅允许 `moba.fp.ps.netease.com` 的明文 http；离线/加载失败自动回退昵称首字。数字 `icon` 没有对应 URL，也显示首字。
- 式神大头照、技能图标、皮肤预览图来自官方 CDN `yysmoba.fp.ps.netease.com`（HTTPS）；无网络或加载失败时大头照/皮肤显示名称首字、技能图标留空，不影响详情文本。
- 式神胜率榜是实时官方接口：打开榜单/详情时 GET `comp-sync.webapp.163.com`（不传 callback），无网络或接口异常时显示错误与重试，不影响日志解析与离线详情。数据每天更新（以界面 dateid 为准），查询参数使用全部分路/综合模式的 `hero_type=&limit=200&mode=-127`；榜单只按 App 进程缓存。名称搜索/分路筛选/分路加权都在本机基于官方数据计算；「分路加权」是社区自定参考指标，不是官方排名，权重与公式在页面「加权说明」中可查看。
- 悬浮窗只监听当前最新日志文件（优先 `log.txt`，否则最新修改的 `log*.txt`）的新增内容；日志轮转/截断会从头重读。
- 位置/补位字段（`tendency` / `tendency_main` / `tendency_used` / `recommend_positions` / `is_fill_in`）只显示原始数值，不解释位掩码含义。
- 应用列表探测需要 `QUERY_ALL_PACKAGES`；没有检测到时仍尝试历史渠道目录，也可手动填目录。递归查找上限 6 层 / 4000 项 / 8 个目录。
- 日志格式若变化，解析会漏字段而不是崩溃（缺省显示 `—`）。
- 依赖镜像若全部不可达，会自动回退官方仓库。

## 版本历史

| 版本 | 变更 |
|---|---|
| 0.12.0 | 胜率榜新增名称模糊搜索 / 按主推荐分路筛选 / 社区口径「分路加权」参考排名与权重说明；新增设置页：启动时检查更新 + 手动检查、直连/gh-proxy 下载通道、下载后校验并交系统安装器、6 套主题色 + Material3 动态取色开关、缓存大小/清理、GitHub 页面、关于与鸣谢名单；全站加入 Material Icons Extended 图标；新增 HeroRankStrengthTest 3 个与 VersionCompareTest 1 个（共 10 个单测） |
| 0.11.0 | 新增对局分享图：对局卡片「分享图 ↗」→ 本机生成 1080px PNG，经 FileProvider + 系统分享面板分享到社交 App；**只含敌我阵容**（自己昵称完整，其他玩家昵称仅保留首字符 + ＊；隐藏分/人机标记/队伍隐均），不含服务器/网络/聊天/其他玩家头像等数据；新增 `SharePrivacyTest`（共 6 个单测） |
| 0.10.0 | 新增「式神胜率榜」：首页入口 + 实时拉取官方 `g78_op_stat_hero_rank_new_v2/free_convey`（不带 callback），展示胜率/出场率/KDA/场均击杀，可按四项排序、刷新与重试；点式神进详情；详情页显示该式神官方胜率数据与胜率排名。抽取共享 OkHttpClient |
| 0.9.0 | 接入官方 `g78_talent/free_convey?`：推荐阴阳术由 ID 变为名称 + 图标 + **染色说明**；62 个阴阳术全部内置，`0` 空槽位不显示；hero-names 工作流同时抓取并校验四个接口 |
| 0.8.0 | 接入官方 `g78_mantra/free_convey?`：推荐灵咒由 ID 变为名称 + 图标 + 冷却 + 解锁等级 + **染色技能描述**，点灵咒卡片看官方预览图；14 个灵咒全部内置；hero-names 工作流同时抓取并校验三个接口 |
| 0.7.1 | 图片网络请求从 HttpURLConnection 迁移到 **OkHttp 5.5.1**（connect/read/call 超时、跟随重定向、连接重试；仍复用同一个 8MB LRU + 失败缓存；R8 自动带 OkHttp consumer rules） |
| 0.7.0 | 式神详情新增式神大头照/立绘、技能缩略图、皮肤预览图（点开大图）；图片 URL 来自官方 `g78_pics/api?` 的 path_dict HTTPS 映射；hero-names 工作流同时抓取并校验两个接口；`hero_details.json` 约 1.0 MB |
| 0.6.1 | 多渠道共存时可选择渠道（自动/指定渠道，悬浮窗同步跟随，日志标注所属渠道）；技能描述按官方标记染色（法术伤害紫/物理伤害红等）；过滤技能成长模板占位符（`{damage[1].base}` 等）并替换描述中未解析占位符 |
| 0.6.0 | 点击英雄名 / Ban 名查看式神详情（式神技能、属性/成长、加点、装备、攻略、传记、皮肤、CV）；新增离线 `assets/hero_details.json`（约 720 KB）；hero-names 工作流同步/校验 `Heroes.kt` + `hero_details.json` |
| 0.5.1 | 新增 GitHub Actions 自动发布工作流（仅 Release published 触发，gh CLI 上传 APK/校验和）；已配置专属 release 签名 secrets 并重跑发布（证书 SHA-256 `037c953a…`）；`versionName` 与 tag 一致性校验 |
| 0.5.0 | 式神 ID → 中文名称离线映射（142 位，数据来源 `https://comp-sync.webapp.163.com/g78_hero/free_convey`，抓取 2026-12-21）；英雄与 Ban 列表显示中文名，未知 ID 回退原数字 |
| 0.4.1 | **R8 正式 release 构建**（体积 8.9 MB → 1.28 MB）；补齐 README、DISCLAIMER、LICENSE；发布到 GitHub |
| 0.4.0 | 读取本机应用列表（应用名+包名）识别平安京渠道；Shizuku 递归查找日志目录（`findLogDirs`）适配不同机型/渠道 |
| 0.3.0 | 悬浮窗改为应用图标圆球；拖到屏幕边缘自动吸附隐藏（留 26dp 弧边） |
| 0.2.1 | 悬浮窗默认紧凑面板（约 20% 屏高）+ 点击「详情」展开对齐表格；详情高度按内容收缩 |
| 0.2.0 | 新增赛前悬浮窗（前台服务，每 3 秒只读增量轮询 log.txt） |
| 0.1.1 | 显示玩家自定义头像（`players_info.icon` URL） |
| 0.1.0 | 首个版本：Shizuku 只读读取 + Compose 报告页 + 纯 Kotlin 解析内核 |

## 数据来源

- **式神数据**：网易公开的四个接口，随工作流每周同步：
  - <https://comp-sync.webapp.163.com/g78_hero/free_convey>：142 位式神（ID 1001–1156）的名称 / 定位 / 属性 / 技能 / 装备 / 皮肤等
  - <https://comp-sync.webapp.163.com/g78_pics/api?>：`path_dict` 资源相对路径 → CDN 图片 URL（`https://yysmoba.fp.ps.netease.com/...`），用于式神卡片大头照 / 头像、技能缩略图、皮肤预览图 / 头像
  - <https://comp-sync.webapp.163.com/g78_mantra/free_convey?>：14 个灵咒（灵咒ID / 灵咒名称 / 技能冷却 / 解锁等级 / 灵咒技能描述 / 图标路径 / 预览图片路径），用于把推荐灵咒显示成名称、图标、冷却与染色描述，并支持预览图
  - <https://comp-sync.webapp.163.com/g78_talent/free_convey?>：62 个阴阳术（阴阳术ID / 阴阳术名称 / 阴阳术说明 / 图标路径），用于把推荐阴阳术显示成名称、图标与染色说明；官方数据用 `0` 表示空槽位，界面不显示
  - `parse/Heroes.kt`：只含 `式神ID` → `式神名称` 离线映射（英雄/Ban 显示）
  - `assets/hero_details.json`：式神详情离线资产（定位、推荐分路、标签、评分、基础属性/成长、技能与技能成长、推荐加点、推荐灵咒、推荐阴阳术、推荐装备、攻略、传记、皮肤、CV；含 142 张式神卡片大头照、142 个头像、710 个技能图标、883 款皮肤的预览/头像 URL、14 个灵咒的名称/图标/预览图/染色描述、62 个阴阳术的名称/图标/染色说明；约 1.0 MB；技能/灵咒/阴阳术文本保留官方颜色标记由客户端渲染；运行时不联网查表，图片显示时才联网加载）
  - 可运行 `scripts/update-heroes.py <free_convey.json> <g78_pics.json> <g78_mantra.json> <g78_talent.json>` 重新生成这两份文件（接口结构或数据变化时需自行调整）
- **式神胜率榜（实时，不随工作流同步）**：<https://comp-sync.webapp.163.com/g78_op_stat_hero_rank_new_v2/free_convey?hero_type=&limit=200&mode=-127>；字段 `win_rate`（胜率）/ `battle_rate`（出场率）/ `kda` / `avg_kill_cnt`（场均击杀）/ `hero_type`（1 侍 2 巫 3 射 4 忍 5 守 6 祝）/ `dateid`（数据日期）；`callback` 是可选 JSONP 参数，客户端不带它直接拿 JSON。由客户端打开榜单/详情时实时 GET，不嵌入 APK。
- 该等数据与游戏名称、图片的版权归网易所有，本项目仅将其用于本机图标/Ban 名称与式神详情展示。

### 式神映射的自动校验 / 更新（GitHub Actions）

`.github/workflows/hero-names.yml`：

- **定时**：每周一 02:37 UTC（北京时间 10:37）抓取官方 `free_convey`、`g78_pics/api?`、`g78_mantra/free_convey?`、`g78_talent/free_convey?` JSON → 运行 `scripts/update-heroes.py free_convey.json g78_pics.json g78_mantra.json g78_talent.json` 重新生成 `Heroes.kt` **和** `assets/hero_details.json` → 校验（≥100 位、ID 唯一、名称非空、已知 ID 1022/1076/1135 存在；详情 142 位、关键式神有名称/技能/属性/大头照/技能图标/皮肤图；灵咒 14 个且推荐灵咒都有名称/图标/描述；阴阳术 62 个且推荐阴阳术（非 0）都有名称/图标/说明）
- **有变化**：`schedule` / 手动 `workflow_dispatch` 时自动以 `github-actions[bot]` 提交并推送到 `main`（`chore(heroes): 同步网易式神数据（自动更新）`）；无变化则 no-op
- **手动运行**：Actions 页面选 **Hero names sync → Run workflow**
- **PR 校验**：改动 `Heroes.kt` / `hero_details.json` / `scripts/update-heroes.py` / 本工作流的 PR 会重新抓取并比对；若任一份已过期则检查失败并提示更新命令
- 网络失败或返回结构异常时直接失败，不会改动文件

## 相关项目

- 桌面版命令行：[GukashaRe/paj-match-report](https://github.com/GukashaRe/paj-match-report)（Rust；更完整的群体统计/网络报告；Android 版可复用其解析口径）
- [Shizuku](https://shizuku.rikka.app/)（RikkaApps）

## 官方质疑 Q&A

如果官方或他人对本项目提出疑问/质疑（是否外挂、数据来源、图片版权、隐私、数据准确性、官方沟通渠道等），请先看 [QA.md](QA.md)。

- QA 按「可能的发难点」逐条整理，并引用官方微信公众号「决战平安京官方」文章《内务组来信|九周年暨S36赛季开发进度分享》（2026-11-13）的原话来对照；
- **性质说明**：QA 是社区自发整理的沟通备忘，**不是官方文件，不代表官方立场**；引用官方原话不等于官方认可、授权或背书本项目；
- 原文谈的是 S36 版本计划，不是在谈第三方工具；如官方有新的明确规则或通知，以官方最新公告和法律法规为准，本项目会配合调整或停止相关功能。

## 参与贡献

欢迎 Issue、文档修正、数据更新与代码 PR！提交前请先阅读 [DISCLAIMER.md](DISCLAIMER.md) 与 [CONTRIBUTING.md](CONTRIBUTING.md)。

- **Issue**：[新建 Issue](https://github.com/GukashaRe/paj-match-report-Android/issues/new/choose) —— 提供「🐞 Bug 反馈 / ✨ 功能建议 / ❓ 使用问题」三种表单；请按表单提供版本、机型、Shizuku 状态、复现步骤，**不要上传未脱敏的完整日志**。
- **Pull Request**：请使用 [PR 模板](.github/PULL_REQUEST_TEMPLATE.md)，说明变更内容、验证方式并完成检查清单。
- **贡献者指南**：[CONTRIBUTING.md](CONTRIBUTING.md) —— 开发环境、构建与测试、代码结构、官方数据生成脚本与 `Hero names sync` 流程、AIDL/R8/联网隐私约定、维护者发布流程等。
- 本项目只做只读本机日志复盘；**不接受**外挂、注入、自动操作 / BP、公屏播报、绕过检测或上传隐私数据的需求。

## 免责声明与许可

- 完整免责声明：[DISCLAIMER.md](DISCLAIMER.md)（请务必阅读）
- 本项目与网易 / 《决战！平安京》官方无关；游戏名称、商标、头像与日志内容版权归其各自权利人所有。
- 本仓库代码采用 **MIT License**，见 [LICENSE](LICENSE)。
