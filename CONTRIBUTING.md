# 参与贡献

## 开发环境

- JDK 17 或更高版本（推荐 JDK 21）
- Android SDK Platform 35
- Android SDK Build-Tools 35.0.0

```bash
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

## 提交准则

1. **保持纯本地与最小权限原则**：不添加任何联网上报、统计 SDK 或扩大 VPN 接管范围的逻辑。
2. **状态机单测先行**：修改 `LandscapeAdSkipper` 时请同步补充或更新 `LandscapeAdSkipperTest` 中的 JUnit 用例，确保 `./gradlew :app:testDebugUnitTest` 全部通过。
3. **禁止提交敏感与构建产物**：请勿提交 `local.properties`、`keystore.properties`、`*.jks`、`*.apk`、个人设备序列号、未脱敏日志或账号截图。
4. **更新记录**：功能或适配变更请同步记录至 `CHANGELOG.md`。
