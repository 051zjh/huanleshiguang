# 第三方组件与开源借鉴声明

本项目在开发、构建和分发过程中借鉴或包含了以下开源项目与第三方组件。各组件的版权和许可归其各自作者所有。

## 净屏 (JingPing) — 上游基础架构借鉴

- 项目地址：<https://github.com/Goblin1024/jingping>
- 许可证：MIT License (`Copyright (c) 2026 JingPing contributors`)
- 说明：本项目在净屏 `v1.1.8` 的基础上进行独立重构与功能演进，沿用了其应用级本地 `VpnService` + `127.0.0.1` `Socks5Server` 广告域名过滤底座、广告域名关联学习以及无障碍开屏跳过/红包挂件处理的基础设计，并重构了全新 UI、包结构、红果横屏自动连播有界状态机（`LandscapeAdSkipper`）及竖屏广告落稳自动翻页机制。

## tun2socks

- Maven 坐标：`com.ooimi.library:tun2socks:1.0.4`
- 许可证：Apache License 2.0
- 上游核心项目：<https://github.com/xjasonlyu/tun2socks>
- Android AAR 仓库：<https://github.com/yinshuai0324/AndroidLibraryX>
- 说明：该 AAR 内的 `libgojni.so` 由 `xjasonlyu/tun2socks`（含 gVisor 网络栈组件）经 `gomobile bind` 编译生成，按其各自上游许可证使用。

## Google ML Kit

- Maven 坐标：`com.google.mlkit:text-recognition-chinese:16.0.1`
- 条款：Google ML Kit 使用条款（<https://developers.google.com/ml-kit/terms>）

## Android Gradle Plugin、Gradle 与 JUnit

- Android Gradle Plugin & Gradle：Apache License 2.0，仅用于构建，不随 APK 分发。
- JUnit (`junit:junit:4.13.2`)：Eclipse Public License 1.0，仅用于本地单元测试，不随 APK 分发。
