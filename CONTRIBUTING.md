# 贡献指南（Contributing）

感谢你愿意改进「平安京对局档案（Android）」！无论是问题反馈、文档修正、数据更新还是代码 PR 都欢迎。

开始之前请先阅读 [README](README.md) 与 [DISCLAIMER.md](DISCLAIMER.md)。

## 项目边界（请先确认）

本项目是 **只读本机日志** 的个人复盘工具，坚持：

- 只用 **Shizuku** 以只读方式读取本机游戏写出的日志；不注入、不修改游戏、不 root、不绕过检测；
- 不提供自动 BP、自动操作、脚本、公屏播报或任何影响游戏公平性的功能；
- 不上传日志、应用列表、账号、设备标识等本机隐私数据；
- 联网只访问官方公开资源：玩家头像与式神/技能/皮肤/灵咒图片的官方 CDN，以及官方公开的式神胜率榜 API；
- 头像、式神文字/图片/灵咒/阴阳术等数据来自网易公开接口，版权归网易所有，本项目仅用于本机展示。

**不接受**外挂、注入、修改客户端/内存、自动化操作、绕过检测、读取他人隐私数据等方向的 Issue 或 PR。

请保持友善、尊重不同机型/渠道/消费习惯的玩家；不要提交或传播他人的隐私日志。

## 提交 Issue

请使用仓库的 Issue 表单（[新建 Issue](https://github.com/GukashaRe/paj-match-report-Android/issues/new/choose)）：

- **🐞 Bug 反馈**：可复现的问题（解析、界面、悬浮窗、图片/榜单加载、安装/构建等）
- **✨ 功能建议**：只读日志复盘范围内的新功能或改进
- **❓ 使用问题**：安装、Shizuku、权限、日志目录等用法疑问

提交前：

1. 先搜索已有 Issues 和 [README 的 FAQ](README.md#已知限制与-faq)；
2. Bug 请写明 App 版本、机型/系统版本、Shizuku 版本与状态、游戏渠道（包名，多渠道请注明选中的渠道）；
3. 提供最小复现步骤与期望行为；
4. **不要上传完整原始日志**：日志可能包含其他玩家昵称 / GUID / IP 等信息；只粘贴相关的 10–30 行并先脱敏；
5. 截图请遮挡他人的昵称、GUID、头像等隐私信息；
6. 如果是安全问题（例如可被利用的路径/权限问题），请不要在公开 Issue 贴出敏感细节，直接通过 GitHub 联系维护者 [@GukashaRe](https://github.com/GukashaRe)。

## 开发环境

| 需求 | 版本 / 说明 |
|---|---|
| JDK | 17 及以上（推荐 Android Studio 自带 JBR；CI 用 Temurin 21） |
| Android SDK | Platform **37.1**（Compose BOM 2026.12 要求 compileSdk 37.1） |
| Build-Tools | 36+（当前构建用 36.0.0） |
| Gradle | 9.9.4（Wrapper 自带；下载走腾讯云镜像） |
| AGP / Kotlin | 9.5.3 / 2.5.0 |
| 测试 | JUnit 4（`LogScannerTest` + `SharePrivacyTest` + `HeroRankStrengthTest` + `VersionCompareTest`，JVM 单测，共 10 个） |

Windows 示例：

```powershell
cd paj-log-android
$env:JAVA_HOME = "$env:LOCALAPPDATA\Programs\Android Studio\jbr"   # 或任意 JDK 17+
$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"

.\gradlew.bat :app:testDebugUnitTest
.\gradlew.bat :app:assembleRelease        # 产物 app\build\outputs\apk\release\app-release.apk
```

macOS / Linux：`chmod +x gradlew` 后用 `./gradlew :app:testDebugUnitTest` 等命令。

依赖镜像在 `settings.gradle.kts`：优先阿里云（`gradle-plugin` / `google` / `public`），失败回退 `google()` / `mavenCentral()`。
release 默认用 debug 签名方便本地安装自测；**不要提交自己的 release keystore / 密码**。CI 用仓库 secrets 里的专属 release 签名。

## 测试

`app/src/test/java/com/gukashare/pajlog/LogScannerTest.kt`：

1. `pythonLiteralParserHandlesLogShapes`：Python 字面量解析
2. `realLogParityWithDesktopCli`：与桌面 CLI 的口径对照（第 4 局英雄 1076、等待 1s 等）；找不到真实日志 fixture 时自动跳过
3. `preMatchSnapshotFromCombatLine`：赛前快照解析
4. `gameCandidateMatching`：渠道包匹配
5. `heroIdToNameMapping`：142 位式神 ID→名称映射
6. `SharePrivacyTest.maskNameKeepsSelfAndMasksOthers`：分享图昵称脱敏（自己完整；其他人仅保留首字符 + ＊；空名/单字符/代理对）
7. `HeroRankStrengthTest.laneWeightsAreNormalizedAndLaneSpecific`：分路权重归一化、辅助击杀权重为 0、未知分路默认权重
8. `HeroRankStrengthTest.weightedScoreUsesLaneWeightsAndPercentiles`：分路加权百分位分数计算
9. `HeroRankStrengthTest.nameFuzzySearchSupportsSubstringIdAndSubsequence`：名称模糊搜索（子串 / 去空白 / 顺序子序列 / ID）
10. `VersionCompareTest.comparesSemverTagsAndCurrentVersion`：更新版本比较

`realLogParityWithDesktopCli` 的真实日志寻找顺序：环境变量 `PAJ_TEST_LOG` → `../../2026年12月5日00点19分.txt`（相对于模块）→ 绝对路径；不存在时 `Assume` 跳过。
**不要为了测试把真实原始日志提交到仓库**；本地可通过 `PAJ_TEST_LOG` 指到你自己的日志。

UI / 网络 / 图片 / 悬浮窗 / 胜率榜等没有 JVM 单测覆盖时，请在 PR 里写明设备或模拟器上的验证步骤与结果。

## 代码结构速览

```
app/src/main/java/com/gukashare/pajlog/
├── data/AppController.kt        Compose 状态机（Shizuku 权限/绑定、读文件、解析进度、报告）
├── data/GameApps.kt             PackageManager 应用列表 → 平安京渠道 → 候选根目录 + 渠道选择偏好
├── data/HeroDetails.kt          读取 assets/hero_details.json（式神/灵咒/阴阳术详情模型 + 缓存）
├── data/HeroRank.kt             官方式神胜率榜：OkHttp GET + 解析 + 进程缓存
├── data/NetworkClient.kt        共享 OkHttpClient（图片与胜率榜共用）
├── shell/PajLogService.kt       Shizuku UserService（只读 listDir/readChunk/fileSize/findLogDirs）
├── overlay/                     赛前悬浮窗（前台服务、圆球、面板/详情）
├── parse/                       Kotlin 解析内核（PV / LogScanner / Stats / PreMatch / Heroes）
└── ui/                          App.kt（首页/报告）、HeroDetailDialog、HeroMarkup、HeroRankScreen、Avatars、RemoteImage
```

其它重要文件：

- `app/src/main/aidl/.../IPajLogService.aidl`：UserService 的只读接口（方法都带 id；`destroy` 是 Shizuku 约定）
- `app/src/main/assets/hero_details.json`：**生成文件**（见下节）
- `app/src/main/java/.../parse/Heroes.kt`：**生成文件**（ID → 名称）
- `scripts/update-heroes.py`：官方数据 → 生成上面两个文件
- `.github/workflows/hero-names.yml`：每周数据抓取/校验/自动提交 + PR 校验
- `.github/workflows/release.yml`：发布 Release 时云端构建 R8 APK 并用 `gh` 上传
- `app/proguard-rules.pro`：R8 保留规则（Shizuku UserService / AIDL 等，避免反射实例化被裁）

## 数据更新（Heroes.kt / hero_details.json）

**不要手改** `parse/Heroes.kt` 与 `assets/hero_details.json`，请用脚本从官方接口重新生成：

1. 下载四个官方公开 JSON 到仓库外（或临时目录，提交前删除）：

   - `https://comp-sync.webapp.163.com/g78_hero/free_convey` → `free_convey.json`
   - `https://comp-sync.webapp.163.com/g78_pics/api?` → `g78_pics.json`
   - `https://comp-sync.webapp.163.com/g78_mantra/free_convey?` → `g78_mantra.json`
   - `https://comp-sync.webapp.163.com/g78_talent/free_convey?` → `g78_talent.json`

2. 运行：

   ```bash
   python scripts/update-heroes.py free_convey.json g78_pics.json g78_mantra.json g78_talent.json
   ```

3. 检查生成的两个文件与 `git diff`；`Hero names sync` 会在 PR 上重新抓取并校验是否一致。

说明：

- `g78_pics` 的 `path_dict` 提供资源路径 → CDN URL（式神卡片大头照、头像、技能图标、皮肤预览、灵咒图标/预览图）。
- `g78_mantra` 提供 14 个灵咒（名称/冷却/解锁等级/描述/图标/预览图）；式神推荐的灵咒 ID 必须全部能解析。
- `g78_talent` 提供 62 个阴阳术（名称/说明/图标）；官方用 `0` 表示空槽位，界面不显示；非 0 的推荐阴阳术 ID 必须全部可解析。
- 技能/灵咒/阴阳术文本**保留官方 `#cRRGGBB` 颜色标记**（由 `ui/HeroMarkup.kt` 渲染）；颜色/占位符在 `scripts/update-heroes.py` 里处理（`{damage[1].base}` 等未解析模板会被过滤或替换为 `?`）。
- 不要提交原始接口 JSON、临时截图或 `free_convey_tmp.json` 之类文件；仓库只保留生成后的 `Heroes.kt` / `hero_details.json`。
- 官方胜率榜（`g78_op_stat_hero_rank_new_v2/free_convey?hero_type=&limit=200&mode=-127`）**不嵌入 APK**，由 `data/HeroRank.kt` 在打开榜单/详情时实时 GET（OkHttp，不带 callback，直接 JSON）；如需调整字段解析请同步 README / 隐私说明。

## 修改 Shizuku / AIDL 的注意事项

- `PajLogService` 只允许**只读**操作（列目录、读字节、找日志目录）；不要添加写入/删除/执行任意 shell 的接口。
- 修改 AIDL 方法集合后，请同时更新 `AppController.kt` 与 `PreMatchOverlayService.kt` 里的 `serviceArgs.version(...)`，否则旧 UserService 缓存可能没有新接口。
- 涉及反射/UserService 的新类要在 `app/proguard-rules.pro` 中确认 release R8 后仍可实例化（Shizuku 按类名字符串反射拉起 `PajLogService`）。
- 至少验证：Shizuku 授权 → 只读服务连接 → 列表日志 → 读取/分析 → 悬浮窗（若相关）；并说明验证设备/系统版本。

## 联网与隐私要求

- 新增网络请求必须：
  - 明确说明用途与目标域名，并更新 `README.md` / `DISCLAIMER.md` 的权限与隐私说明；
  - 只访问官方公开资源，**不上传**日志、应用列表、账号、设备标识等本机数据；
  - 优先 HTTPS；只有确需明文 http 时才在 `res/xml/network_security_config.xml` 为具体域名放行，并在 PR 说明原因；
  - 复用 `data/NetworkClient.kt` 的 OkHttpClient（或说明为何需要单独配置），做好超时、出错兜底与离线回退。
- 不要打印/提交 token、keystore 密码、完整原始日志或含他人隐私的截图。
- **应用内更新/主题/缓存等设置**：设置持久化在 `pajlog_settings` SharedPreferences；更新只允许访问 GitHub Releases 或设置里的 gh-proxy；不得加入静默安装或绕过系统安装确认；新增网络用途必须同步 README / DISCLAIMER / QA 的隐私说明。
- **分享图隐私边界**：分享图只允许展示敌我阵容等有限信息；其他玩家昵称必须走 `share/SharePrivacy.maskName()` 脱敏（自己完整），不得加入服务器名 / cid / subid / IP / nat / 对局 ID / 网络 KCP/RTT/FPS / 聊天 / ban / 其他玩家头像 / GUID 等数据。修改分享图内容时必须同步 README / DISCLAIMER 并保留 `SharePrivacyTest`。
- `QUERY_ALL_PACKAGES` 仅用于本机识别平安京渠道（不上传）；不要扩大用途。

## 提交 PR

1. Fork 仓库 → 从 `main` 建分支（如 `fix/overlay-drag`、`feat/hero-note`）；
2. 尽量一个 PR 只做一件事，避免顺手大重构；保持现有代码风格（Kotlin + Jetpack Compose；文案中文；R8 规则更新放在 `proguard-rules.pro`）；
3. 按 [PR 模板](.github/PULL_REQUEST_TEMPLATE.md) 填写：做了什么、变更类型、验证方式、检查清单；UI 变更请附截图；
4. 本地先跑测试与 release 构建（见上）；如果改动了官方数据相关文件，等 `Hero names sync` 的 PR 校验通过；
5. 提交信息建议使用 Conventional Commits（如 `feat(heroes): ...`、`fix(overlay): ...`、`docs: ...`）；
6. 可以直接提交到本仓库的分支或从 fork 发 PR。维护者可能会请求修改或补充测试/截图；合并前请确保讨论已解决。

### 提交/合并前检查

- [ ] `.\gradlew.bat :app:testDebugUnitTest` 通过（10 个）
- [ ] `.\gradlew.bat :app:assembleRelease` 通过
- [ ] 设备/模拟器手动验证（写明 Android 版本/机型）
- [ ] 没有提交 keystore、密码、token、原始隐私日志、无关文件
- [ ] 涉及数据资产时已用脚本重新生成（没有手改）
- [ ] 涉及权限/联网/域名时文档已同步
- [ ] 涉及分享图时：只含敌我阵容，其他玩家昵称已按 `SharePrivacy` 脱敏，不含服务器/网络/聊天数据
- [ ] 若涉及更新：只访问 GitHub Releases / gh-proxy，不静默安装；若涉及设置：说明是否写入 SharedPreferences；若涉及主题：浅色/深色与动态取色可用
- [ ] PR 描述清楚、变更聚焦

### AI 辅助贡献

使用 AI 工具写代码/文档是可以的，但提交者需要自己审阅并对结果负责：请在本地或模拟器上实际运行验证，不要提交未经验证的生成代码、凭据或编造的数据。使用生成内容时请遵守相关工具的许可与仓库的 MIT 许可。

## 维护者发布流程（供参考）

1. 更新 `app/build.gradle.kts` 的 `versionName` / `versionCode`，同步 README / 版本历史；
2. 提交并推送 `main`，创建并推送同名 tag（如 `v0.10.0`，必须与 `versionName` 一致）；
3. 在 GitHub 创建并 **Publish release**（或 `gh release create vX.Y.Z --title ... --notes ...`，不需要附带本地文件）；
4. `Release APK` workflow 会自动测试、R8 构建、上传 `paj-log-android-X.Y.Z.apk` 与 `SHA256SUMS.txt` 到该 Release；
5. 发布后把 README 的下载链接与 SHA-256 更新到新版本；
6. 周期性的 `Hero names sync` 会在每周一 02:37 UTC 自动拉取四个官方数据接口、校验、必要时提交更新（也可在 Actions 页面手动 Run workflow）。

**不要**在普通 PR 里随意改 `.github/workflows/release.yml` 的签名 secrets / 发布触发逻辑；发布由维护者操作。发布签名 keystore 与密码只保存在维护者本机/仓库 secrets，不进入仓库。

## 许可

通过提交 Issue/PR 或贡献文档，即表示你同意以本仓库的 **MIT License** 许可你的贡献，并同意遵守 [DISCLAIMER.md](DISCLAIMER.md)。

再次感谢！🎉
