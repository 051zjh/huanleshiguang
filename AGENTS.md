# HuanLeShiGuang (欢乐时光) Agent Guide

## 项目概述

- 免 Root、纯本机运行的 Android 短剧看片辅助工具（包名 `com.huanleshiguang.app`），重点适配红果短剧（`com.phoenix.read`）、红果漫剧（`com.kylin.read`）与番茄小说 / 短剧（`com.dragon.read`）。
- 基于开源项目 [净屏 (JingPing)](https://github.com/Goblin1024/jingping)（MIT License）重构演进。
- Java 17，`minSdk 26`，`targetSdk 35`，支持 `arm64-v8a`（手机精简包）与 `x86_64`（模拟器兼容）。

## 核心安全与行为约束

1. **零外联与隐私边界**：禁止引入任何第三方中转服务器、远程日志上报或 HTTPS 解密逻辑；所有无障碍节点识别、局部截图离线 OCR 与域名统计只能在本机内存或应用私有目录处理。
2. **有界横屏连播状态机（`LandscapeAdSkipper`）**：
   - 仅对已启用的红果短剧横屏广告场景生效，每轮最多执行 1 次系统返回、1 次竖屏上滑、1 次「全屏观看」点击（含最多 1 次手势点击兜底）。
   - 任何超时、换剧换季、集数越界、用户主动触屏或离开播放器必须立即停止，不得无限重试。
3. **VPN 分流最小化（`DnsFilterVpnService`）**：
   - 仅通过 `addAllowedApplication` 接管已启用的目标短剧应用；无已启用目标应用时隧道必须保持空闲，绝不能回退为全局设备接管。
   - `Socks5Server` 只能监听 `127.0.0.1`。

## 构建与回归验证

修改状态机或无障碍逻辑后，必须先运行全部 JUnit 单元测试：

```bash
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

不要向仓库提交 `local.properties`、`keystore.properties`、`*.jks`、`*.keystore`、`*.apk`、未脱敏设备日志或私人截图。
