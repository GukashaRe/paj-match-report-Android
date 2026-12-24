## 这个 PR 做了什么

<!-- 简要说明解决了什么问题、怎么解决的；关联 Issue 请写 Fixes #123 -->

## 变更类型

- [ ] Bug 修复
- [ ] 新功能 / 改进
- [ ] 文档 / Issue 模板 / CI
- [ ] 官方数据更新（`Heroes.kt` / `hero_details.json`）
- [ ] 重构 / 性能 / 构建

## 验证

- [ ] `.\gradlew.bat :app:testDebugUnitTest` 通过（10 个单元测试）
- [ ] `.\gradlew.bat :app:assembleRelease` 通过（R8 release 构建）
- [ ] 已在设备/模拟器上手动验证（Android 版本、机型：________）
- [ ] UI 变更已附截图或录屏
- [ ] 如果改了 Shizuku / AIDL：已重新连接只读服务并验证日志读取与悬浮窗
- [ ] 如果改了 `hero_details.json` / `Heroes.kt`：已运行 `python scripts/update-heroes.py ...` 重新生成，并通过 `Hero names sync` 校验

## 检查清单

- [ ] 已阅读 [CONTRIBUTING.md](../CONTRIBUTING.md) 和 [DISCLAIMER.md](../DISCLAIMER.md)
- [ ] 保持**只读本机日志**：没有注入、修改游戏、自动操作 / BP、公屏播报或绕过检测
- [ ] 不会上传日志、应用列表、账号、设备标识等本机隐私数据
- [ ] 没有提交 keystore、密码、token、完整私有日志或无关的大文件
- [ ] 若修改分享图：只包含敌我阵容，其他玩家昵称已按 `SharePrivacy` 规则脱敏，不含服务器/网络/聊天/对局 ID 等数据
- [ ] 若修改更新/设置：更新只访问 GitHub Releases / gh-proxy，不静默安装；主题在浅色/深色/动态取色下正常；缓存清理不误删设置或日志
- [ ] 若新增联网域名 / 权限：已更新 `DISCLAIMER.md`、`README.md` 与（如确需明文 http）`network_security_config.xml`
- [ ] 若修改 AIDL / UserService 接口：已在 `AppController` 与 `PreMatchOverlayService` 同步提升 `serviceArgs.version`
- [ ] 文档（README / 截图 / 版本历史）已随行为变化更新
- [ ] 提交信息清晰（建议 Conventional Commits，如 `feat(heroes): ...`）

## 给 reviewer 的备注

<!-- 可选：设计取舍、需要特别检查的地方、尚未完成的事项 -->
