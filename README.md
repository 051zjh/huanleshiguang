# 欢乐时光 (HuanLeShiGuang)

免 Root、纯本机静默运行的 Android 短剧看片辅助工具，重点针对 **红果短剧**、**红果漫剧** 与 **番茄小说 / 短剧** 进行自动化去打扰与连播增强。

> 本项目借鉴自开源项目 **[净屏 (JingPing)](https://github.com/Goblin1024/jingping)**（MIT License），在此向原作者致谢。

---

## 核心特性

1. **红果横屏自动连播（有界状态机 `LandscapeAdSkipper`）**
   - 横屏全屏看剧遇到集间强制读秒（如 8 秒）广告时，无需苦等倒计时：自动发送一次系统返回退回竖屏重置 → 自动校准连续播放集数 → 落稳约 `0.8s` 后自动上滑进入下一集 → 落稳后自动点击唯一「全屏观看」入口恢复横屏续播（全程约 `2.2s`）。
   - 跨 ROM 深度适配：通过 `DisplayManager` 物理参数 + 前台活动窗口 `rootBounds` + 竖屏专属控件三重方向判定，兼容 ColorOS / OriginOS / HyperOS（Android 8.0 ～ Android 16）。
   - 安全有界保护：每轮严格限制最多 1 次返回、1 次上滑、1 次全屏点击（含 `dispatchGesture` 坐标手势兜底）；检测到用户触屏接管、换剧换季、离开播放器或超时立即中止，绝不乱滑。
2. **竖屏片间广告自动上滑**
   - 普通无读秒广告：等待垂直 `ViewPager` 翻页动画落稳（约 `0.52s`）后自动上滑进入下一集，避免翻页中途丢手势。
   - 竖屏读秒广告：支持暗色幕布遮挡广告画面，倒计时归零瞬间自动衔接上滑进入下一集。
3. **悬浮领奖挂件清理与防摇一摇误跳**
   - 自动识别播放页右侧「立即领取」「听读赚钱」等金币红包悬浮挂件，自动暂停露出原生关闭按钮并选择永久关闭。
   - 检测无触屏状态下的第三方购物/外部应用拉起（摇一摇误跳），自动返回原短剧应用。
4. **可选的本地广告域名拦截（`VpnService` + 本地回环 `SOCKS5`）**
   - 仅接管已启用短剧应用的流量（通过 `addAllowedApplication` 分流，不影响微信、浏览器等其他应用）。
   - `SOCKS5` 仅绑定本机 `127.0.0.1`，在 DNS 查询、HTTP `Host` 与 TLS `ClientHello` SNI 阶段按域名规则阻断已知广告 SDK 请求，不连接任何外部代理服务器，不解密 HTTPS 内容。
5. **全新去模板化界面与一键测试诊断**
   - 采用暖白纸感配色与自定义平滑胶囊开关（`PillSwitch`），开箱即用，无需手工调配复杂规则。
   - 底部内置折叠式「高级选项与测试反馈」面板，支持一键复制脱敏状态机轨迹（`landscape_trace`），便于跨机型适配排障。

---

## 下载与快速上手

前往 **[GitHub Releases](../../releases/latest)** 下载最新正式签名安装包：

- **`欢乐时光-v1.2.1-安卓手机正式版.apk`**（约 27 MB，`arm64-v8a`，推荐绝大多数安卓手机安装）
- **`欢乐时光-v1.2.1-全架构兼容版(含模拟器).apk`**（约 50 MB，含 `arm64-v8a` + `x86_64`，供电脑安卓模拟器使用）

### 3 步开启

1. **安装 APK**：下载安装后打开 **欢乐时光**（默认已开启「自动跳过广告」「红果横屏连播」「切集后自动全屏」）。
2. **开启无障碍服务**：点击首页 **「前往系统设置开启」**，在系统无障碍的「已下载的应用 / 已安装的服务」中打开 **「欢乐时光 · 看剧助手」**。
   - *Android 13～16「受限制的设置」解锁*：若开关呈灰色无法点击，先点一次灰色开关 → 回桌面长按「欢乐时光」图标 → 应用信息 → 右上角 `⋮` → 选择 **「允许受限制的设置」** → 返回无障碍页面即可正常开启。
3. **锁定后台**：在系统多任务界面将「欢乐时光」卡片下拉加锁，并将省电策略设为「允许后台运行 / 无限制」，避免看剧途中被系统回收无障碍服务。

---

## 工程结构

```text
app/src/main/java/com/huanleshiguang/app/
├── MainActivity.java            # 主界面（暖白纸感 UI、胶囊开关、折叠诊断与日志复制）
├── AdAccessibilityService.java  # 无障碍核心调度、横竖屏方向识别、竖屏广告上滑、挂件清理与离线 OCR
├── LandscapeAdSkipper.java      # 纯 Java 红果横屏连播有界状态机（可离线单测回放）
├── DnsFilterVpnService.java     # 仅针对目标短剧应用的本地 VPN 分流服务
├── Socks5Server.java            # 127.0.0.1 本地 SOCKS5 转发与 DNS / HTTP Host / TLS SNI 过滤
├── DnsRules.java / DnsCodec.java# 广告域名规则匹配与 DNS 报文编解码
├── AdDomainLearner.java         # 广告出现前近期域名本地关联学习
├── Prefs.java                   # 本地配置存储与环形状态机诊断轨迹
└── TargetApps.java              # 目标短剧应用包名定义
```

---

## 本地构建与单元测试

环境要求：**JDK 17+**、**Android SDK Platform 35**、**Build-Tools 35.0.0**。

```bash
# 运行横屏连播状态机 JUnit 单元测试
./gradlew :app:testDebugUnitTest

# 构建 Debug APK（默认包含 arm64-v8a 与 x86_64）
./gradlew :app:assembleDebug

# 构建仅手机端 arm64-v8a 的精简正式包（需先按 keystore.properties.example 配置签名）
./gradlew :app:assembleRelease -PabiFilters=arm64-v8a
```

---

## 隐私与安全边界

- **零云端通信**：应用自身不包含任何业务服务器、统计埋点或日志上传逻辑；所有界面节点识别、局部截图离线中文 OCR 与域名统计均在手机本机内存或私有目录完成。
- **最小接管范围**：本地网络过滤默认关闭；开启时仅对用户勾选的短剧应用生效，无勾选目标应用时隧道自动置空，绝不接管全机流量。

---

## 致谢

- **[净屏 (JingPing)](https://github.com/Goblin1024/jingping)**（[@Goblin1024](https://github.com/Goblin1024)，MIT License）
- **[xjasonlyu/tun2socks](https://github.com/xjasonlyu/tun2socks)** / `com.ooimi.library:tun2socks:1.0.4`（Apache License 2.0）
- **Google ML Kit Text Recognition Chinese** `com.google.mlkit:text-recognition-chinese:16.0.1`

详见 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) 与 [LICENSE](LICENSE)。
