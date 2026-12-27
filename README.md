<p align="center">
  <img src="app/src/main/res/drawable-nodpi/ktv_logo.png" width="132" alt="麦动 KTV Logo">
</p>

<h1 align="center">麦动 KTV · Maidong KTV</h1>

<p align="center"><b>电视大屏当舞台，手机扫码当点歌台 —— 开机即唱的开源 KTV</b></p>

<p align="center">
  <a href="https://github.com/himushroom/maidong-ktv/releases"><img src="https://img.shields.io/badge/家庭版-GitHub%20Releases-2f81f7?style=flat-square" alt="家庭版发布页"></a>
  <img src="https://img.shields.io/badge/platform-Android%20TV%20%7C%20Mobile-3DDC84?style=flat-square&amp;logo=android&amp;logoColor=white" alt="platform">
  <img src="https://img.shields.io/badge/Android-5.0%2B%20(API%2021)-3DDC84?style=flat-square" alt="minSdk">
  <img src="https://img.shields.io/badge/Kotlin-1.9.22-7F52FF?style=flat-square&amp;logo=kotlin&amp;logoColor=white" alt="kotlin">
  <img src="https://img.shields.io/badge/Gradle-8.13-02303A?style=flat-square&amp;logo=gradle&amp;logoColor=white" alt="gradle">
  <a href="./LICENSE"><img src="https://img.shields.io/badge/license-学习交流%20%2F%20禁止商用-orange?style=flat-square" alt="license"></a>
</p>

<p align="center">
  <a href="https://github.com/ktv668899/maidong-ktv/stargazers"><img src="https://img.shields.io/github/stars/ktv668899/maidong-ktv?style=flat-square&amp;logo=github&amp;label=stars" alt="stars"></a>
  <a href="https://github.com/ktv668899/maidong-ktv/forks"><img src="https://img.shields.io/github/forks/ktv668899/maidong-ktv?style=flat-square&amp;logo=github&amp;label=forks" alt="forks"></a>
  <a href="https://github.com/ktv668899/maidong-ktv/issues"><img src="https://img.shields.io/github/issues/ktv668899/maidong-ktv?style=flat-square&amp;color=e05d44" alt="issues"></a>
  <img src="https://img.shields.io/github/last-commit/ktv668899/maidong-ktv?style=flat-square&amp;color=6f42c1" alt="last commit">
  <a href="https://gitee.com/weishilong/maidong-ktv"><img src="https://img.shields.io/badge/Gitee-weishilong%2Fmaidong--ktv-C71D23?style=flat-square&amp;logo=gitee&amp;logoColor=white" alt="gitee"></a>
</p>

<p align="center"><i>遥控器点歌 · 手机扫码 · 四人合唱 · 原伴唱切换 · 在线更新</i></p>

---

## 家庭版在线更新

**从 1.6.3 起，电视端启动时会自动检查并下载新版。** 在电视上用遥控器确认安装即可。手机话筒网页随电视端一起更新，下次重新扫码就能使用。

| 你现在的情况 | 怎么操作 |
| --- | --- |
| 电视仍在使用家庭版 1.6.2 或更早版本 | 先用 U 盘或 ADB 将同一签名的家庭版 1.6.3 或更高版本覆盖安装一次。请保留旧应用和数据。 |
| 电视提示「家庭版 … 已下载」 | 选择「现在安装」，按系统提示确认。首次更新可能需要允许麦动安装应用。 |
| 正在播放歌曲或使用手机话筒 | 自动下载完成后只显示短提示。安装会中断播放，建议唱完再操作。 |
| 刚才选了「稍后」，或者想主动检查 | 打开 **设置 → 应用更新 → 检查更新**，有新版时按提示安装。 |

![家庭版电视端的设置界面，应用更新一栏右侧为检查更新按钮](docs/home-update.png)

电视只查询[本仓库的正式发布](https://github.com/himushroom/maidong-ktv/releases)。如果只是合并了代码，或发布的是草稿、预发布版，电视不会收到新版。下载后，应用会核对文件大小、包名、版本及签名。如果 GitHub 提供 SHA-256 摘要，也会核对摘要。

<details>
<summary>维护者如何发布电视端更新</summary>

1. 在 `app/build.gradle` 中递增 `versionCode` 和 `versionName`。使用 `-PhomeBuild=true` 构建电视端，包名应为 `com.local.ktv.home`。沿用已安装家庭版的签名密钥，勿将密钥或签名凭据上传到仓库。
2. 在本仓库创建 GitHub Release。标签与 APK 的三段版本号一致，例如版本 `1.6.4` 使用标签 `v1.6.4`。
3. 将已签名的电视 APK 重命名为 `maidong-ktv-home.apk` 或 `maidong-ktv-home-1.6.4.apk`（版本号按实际替换），作为附件上传。发布为最新正式版。
4. 在安装了较早版本的电视上打开「设置 → 应用更新 → 检查更新」，确认能发现新版并覆盖安装。

</details>

## 家庭版 · 手机话筒

**最多 4 部手机可以同时开麦合唱**，iPhone 和安卓手机可混用。电视端保留原来的实体麦克风、USB 热插拔和功放调音。手机传声是独立的可选功能，默认关闭。手机点歌网页继续使用原来的 HTTP 服务，只控制点歌和音量。

1. 电视和手机接入同一个可信家庭网络。电视打开「扫码点歌」，遥控器向下选「手机话筒 → 开启话筒」。也可从「设置 → 声音设置」进入。
2. 安卓 6.0 及以上可安装本项目的 `mic` 模块，输入电视 IP 和六位话筒码，点「开始传声」，允许录音。请保持在前台。锁屏或切换应用会停麦，建议先点歌。
3. **多人网页话筒，iPhone 用 Safari，安卓用支持麦克风的 Chrome**（电视安卓 5.0 及以上）。每个人扫「手机话筒」里的同一个专用码，在浏览器点「点击开麦」。允许麦克风和本地网络，保持前台，切到后台自动停麦。点歌和话筒是两个不同的二维码，建议先点好歌。首次打开通常需要先配置信任，见下文。
4. 看到「已收到声音」或「合唱中」说明电视收到有效音频包。先调低电视音量，再说话试音。用「－ / ＋」或点歌页的手机话筒滑块控制人声。按返回可继续唱，点「关闭话筒」才停止接收。切换网络、电视应用退到后台、两分钟未收到有效包也会关闭。再次开启会换码。
5. 话筒网页使用独立的 HTTPS 端口 8764，凭本次二维码中的随机令牌上传音频，关闭话筒即失效。安卓原生传声使用 [VBAN Audio](https://vb-audio.com/Voicemeeter/VBANProtocol_Specifications.pdf) 明文 UDP 6980，六位码仅用于区分音频流。只在可信家庭网络使用，切勿映射到公网。网页和安卓原生应用共用这 4 个名额。网页可单独调整自己的人声强度，电视控制总音量。满员后先让一人关麦，约一秒后再加入。手机音频不落盘、不参与录音评分。外接麦克风能否直接扩音取决于硬件。

### 网页话筒首次设置

每部手机分别设置。安卓若提示证书问题，先在电视选「首次设置」，在手机上核对完整 SHA-256 指纹与电视一致后，使用系统的 CA 证书安装入口。根证书会影响整台手机，无法核对或系统禁止安装时请改用安卓话筒应用。不要忽略浏览器警告。

#### iPhone

如果 Safari 显示证书警告，请先返回电视「手机话筒 → 首次设置」，不要跳过警告。此时电视临时开放本机根证书下载，设置页最多保留十分钟。

- 用系统相机扫设置页的码，在 Safari 下载 Maidong KTV 证书。打开「设置 → 通用 → VPN 与设备管理」检查待安装项目。仅在确认来源、内容只有该证书、SHA-256 指纹与电视显示的全部 64 位一致时安装。不一致或无法核实时请停止。
- 根证书的信任范围是整个系统。参照 [Apple 官方说明](https://support.apple.com/zh-cn/102390) 在「设置 → 通用 → 关于本机 → 证书信任设置」只开启刚核对过的那一项。电视点「返回扫码」，重新扫话筒码。若仍有警告，请检查时间、IP 和证书是否匹配。
- 每台电视独立生成，根签名密钥只在初次签发时使用，不写入文件。仅服务器私钥及证书链保存在应用的非备份目录。电视 IP 改变、证书期满（180 天）或清空数据后需重新设置。建议路由器给电视保留固定地址。不再使用时先关闭信任，再在「VPN 与设备管理」中移除对应描述文件。

### 家庭版开发与测试

开发调试可运行 `./gradlew -Pandroid.useAndroidX=true -PhomeBuild=true :app:assembleDebug :mic:assembleDebug :app:testDebugUnitTest`。家庭版构建使用独立包名，关闭 GlogCenter 远程日志、上游 APK 更新检查和脚本热更新，家庭版只从本仓库检查应用更新。在线曲库、设备心跳和歌曲源仍使用原有网络服务。发布构建需自行配置签名并保管好密钥。单测覆盖 VBAN 数据包、格式、来源、乱序、重连、多人混音、名额释放、更新版本筛选和安装包完整性检查。实机验收时请另测延迟、啸叫及外接设备。

## 🎤 这是什么

**麦动 KTV** 是一套跑在 Android TV / 电视盒子 / 横屏一体机上的**本地 KTV 点歌应用**：电视负责出画面与声音，手机扫一下屏幕上的二维码就变成点歌台 —— 不用机顶盒、不用点歌机、不用另买曲库硬盘。

- **电视端**：遥控器方向键 + 确认键走完全程，点歌 → 排队 → 下载 → 播放 → 切歌，全程不碰鼠标。
- **手机端**：同一局域网内打开内置网页，搜歌、点歌、置顶、切原伴唱、调均衡器，比遥控器打字快十倍。
- **曲库**：接官方 Muse 曲库同步，歌名、歌手、语种、分类、热门榜都是现成的，落地到本地 SQLite，断网也能翻。
- **播放**：IJK 内核优先硬解，边下边唱不卡顿，片头、原伴唱、音轨切换按 KTV 习惯做全。

一句话：**把「KTV 包厢」搬回客厅，只花一台电视的钱。**

> **仓库说明**：主仓在 [Gitee](https://gitee.com/weishilong/maidong-ktv)，本仓库为 GitHub 同步镜像，代码与标签保持对象级一致。
> **内容框架来源**：[gitee.com/yangyachao-X/maidong-ktv](https://gitee.com/yangyachao-X/maidong-ktv) —— 本项目在其界面与功能框架基础上，用 **DSH（DeepSeek Harness）** 重写了内核与数据源（曲库同步、歌曲源接入、设备认证、风控应对、远程日志、广告拦截）。

## ✨ 为什么值得一试

| | |
|---|---|
| 🖥 **双端联动** | 电视出画面，手机点歌；已点 / 已唱 / 正在唱实时同步，多人抢麦不打架 |
| 🎮 **遥控器优先** | 焦点环、方向键导航、长按快捷操作全链路适配，老人小孩都会用 |
| ⏱ **边下边唱** | 已下载直接入队；未下载的后台下载，完成后自动接上队列，不打断当前这首歌 |
| 🎚 **原唱 / 伴唱** | 一键切音轨，切换时保留播放进度与暂停状态，不用从头再来 |
| 📚 **官方曲库** | Muse 增量同步 + 本地 SQLite，断网也能翻歌单、看收藏 |
| 🧩 **一份 APK 通吃** | 同时打包 `armeabi-v7a` 与 `arm64-v8a`，老盒子新电视都能装 |

## 🕹 功能总览

### 点歌与检索
- 首页聚合**热门排行、新歌、歌名、歌星、常唱、收藏、分类、本地歌曲**入口。
- 全网检索 + 本地过滤，支持语种筛选、分页浏览、首字母键盘快搜。
- 歌星页按头像标签分类，进歌手主页直接看 TA 的全部曲目。
- 支持**批量点歌、置顶、收藏 / 取消收藏**，已点列表可调整顺序。

### 播放与演唱
- IJK 播放器负责本地与下载歌曲，小窗与全屏无缝切换，翻页点歌不断流。
- 播放 / 暂停 / 切歌 / 重唱 / 进度拖动，全部遥控器可达。
- **原唱 ↔ 伴唱**实时切换，音轨状态跟随暂停恢复。
- 片头信息、播放提示、暂停常驻提示按大屏观看距离重新排版。
- 内置均衡器，以及画面比例、自动全屏、音画同步等偏好设置。

### 手机点歌（局域网）
- 电视端启动本地 HTTP 服务并生成二维码，手机扫码即用，**无需安装 App**。
- 手机端可搜歌、点歌、切歌、切原伴唱、调均衡器、查看已点队列。
- 与服务端同源，操作结果与电视端界面**实时互相同步**。

### 曲库、更新与运维
- **曲库**：官方 Muse 同步（RSA 登录 + 增量文件校验），不再依赖代码仓库托管数据库文件。
- **[家庭版在线更新](#家庭版在线更新)** 支持启动时自动检查、后台下载和遥控器确认安装。
- **家庭版** 关闭了上游脚本热更新和远程日志。手机网页随电视端 APK 更新。

## 🧱 架构一览

```
┌──────────────────────── 电视端 (Android TV) ────────────────────────┐
│  MainActivity ── 焦点 / 导航 / 播放编排                              │
│      ├── SongLibrary · MuseDatabase ── 本地曲库 (SQLite)             │
│      ├── SongOkDownloadManager ── 下载队列 · 断点续传 · 边下边唱      │
│      ├── KtvVideoView (IJK) ── 解码 / 渲染 / 音轨切换                │
│      ├── HomeUpdater ── 家庭版更新检查、下载与安装包验证            │
│      └── LocalRemoteServer ── 局域网 HTTP 服务 + 二维码              │
└──────────────┬──────────────────────────────────┬──────────────────┘
               │ Muse 曲库同步 (RSA)               │ 局域网扫码
        ┌──────▼────────┐                  ┌──────▼─────────┐
        │ 官方曲库服务   │                  │ 手机浏览器      │
        └───────────────┘                  │ (点歌台 / 遥控) │
               │                           └────────────────┘
               │ 取播放地址（签名 + token）
        ┌──────▼────────┐
        │ 歌曲源 / CDN   │──→ .ts 视频流 ──→ 下载 → 校验 → 播放
        └───────────────┘
```

## 📥 下载与安装

**方式一：装现成 APK**

家庭版请在[本仓库的 Releases](https://github.com/himushroom/maidong-ktv/releases) 中查找 `maidong-ktv-home.apk` 或带版本号的家庭版电视 APK。若暂无附件，请使用已有的家庭版安装包或自行编译。上游安装包无法覆盖更新家庭版。

首次安装可用 U 盘，或将文件命名为 `maidong-ktv-home.apk` 后用 ADB 安装。后续升级请参考[家庭版在线更新](#家庭版在线更新)。

```bash
adb connect 192.168.1.x:5555            # 电视需先开启「网络调试」
adb install -r maidong-ktv-home.apk
```

**方式二：自己编译源码** —— 见下一节。

> 首次启动需联网完成曲库初始化（视网络数十秒到数分钟）；之后断网也能浏览已同步的歌单。

## 🔧 从源码编译

### 环境要求

| 项目 | 要求 |
|---|---|
| JDK | OpenJDK **17** |
| Android SDK | `compileSdk 35` · `minSdk 21` · `targetSdk 25` |
| Gradle | 使用仓库自带 wrapper（**8.13**），无需单独安装 |
| 系统 | Linux / macOS / Windows 命令行均可 |

```bash
export ANDROID_HOME=/path/to/android-sdk
export ANDROID_SDK_ROOT=$ANDROID_HOME
yes | sdkmanager --licenses > /dev/null
sdkmanager "platforms;android-35" "build-tools;35.0.0" "platform-tools"
```

### 配置签名

`app/build.gradle` 默认读取**仓库上一级目录**的密钥文件：

```groovy
storeFile file("../../ktv_keystore.jks")
storePassword "123456"
keyAlias "ktv"
keyPassword "123456"
```

没有密钥就自己生成一份，或临时把 `signingConfigs.release` 换成 `signingConfigs.debug`：

```bash
keytool -genkeypair -v -keystore ../ktv_keystore.jks \
  -alias ktv -keyalg RSA -keysize 2048 -validity 10000 \
  -storepass 123456 -keypass 123456 \
  -dname "CN=Maidong KTV, OU=Dev, O=Maidong, L=Beijing, ST=Beijing, C=CN"
```

### 编译与安装

```bash
export JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64   # 按本机实际路径调整
./gradlew -Pandroid.useAndroidX=true -PhomeBuild=true :app:assembleRelease
adb install -r app/build/outputs/apk/release/app-release.apk
```

产物为已签名 release APK，内含 `armeabi-v7a` 与 `arm64-v8a` 双 ABI。

## 📁 目录结构

```
maidong-ktv/
├── app/
│   ├── src/main/java/com/local/ktv/
│   │   ├── MainActivity.kt            # 主界面 / 播放 / 下载编排
│   │   ├── MuseDbSync.kt              # 官方曲库同步
│   │   ├── MuseDatabase.kt            # 曲库访问（SQLite）
│   │   ├── SongOkDownloadManager.kt   # 下载队列 · 断点续传
│   │   ├── LocalRemoteServer.kt       # 手机点歌 HTTP 服务
│   │   ├── KtvJsBridge.kt             # JS 桥（HTTP / RSA / 热更新）
│   │   └── player/                    # IJK 播放器封装 · 音轨切换
│   ├── src/main/assets/mobile/        # 手机点歌页（HTML / CSS / JS）
│   ├── src/main/jniLibs/              # IJK 双 ABI so
│   └── src/main/res/                  # 资源 / 证书
├── tools/                             # 辅助脚本
└── build.gradle / settings.gradle / gradlew
```

## ❓ 常见问题

| 现象 | 处理 |
|---|---|
| 曲库初始化失败 | 确认电视能访问 `mconn.cherryonline.cn`；设置页提供「重置数据库」 |
| 点歌提示 403 / 拿不到播放地址 | 多为歌曲源对陌生出口 IP 的试用窗口到期，重启光猫更换公网 IP 后恢复 |
| 推送了代码却显示「暂无可用更新」 | 检查本仓库是否已发布版本号更高的正式版，并附上符合命名要求的家庭版 APK。 |
| 电视无法检查更新或下载失败 | 确认电视能访问 GitHub API 及发布附件，并检查剩余存储空间。若系统限制应用内安装，可继续用 U 盘覆盖升级。 |
| 提示安装包签名不匹配 | 停止安装并核对安装包来源，使用与已安装家庭版签名一致的电视 APK。 |
| 安装报 `NO_MATCHING_ABIS` | 用的是裁剪过 ABI 的包；本项目已同时打包 v7a 与 arm64 |
| 想改签名 / 精简 ABI | 编辑 `app/build.gradle` 的 `signingConfigs` 与 `ndk.abiFilters` 后重编 |

## 📜 许可与声明

本项目**完全免费、公开源码**，仅供个人学习与技术交流。完整条款见 [LICENSE](./LICENSE)，要点：

- **禁止任何形式的营利性使用**：不得打包售卖、硬件预装、收费技术支持，或以本软件承接商业 KTV 运营。
- **二次分发须保留本协议与原作者信息**，衍生版本同样必须免费、开源、禁止商用。
- **如果您是付费买到的本软件，说明您被骗了**，请立即向平台举报并申请退款。
- 本项目基于上游「[麦动 KTV](https://gitee.com/yangyachao-X/maidong-ktv)」的界面与功能框架改造，内核与数据源部分重写；上游框架版权归原作者所有。
- 歌曲、MV 及曲库内容版权归各版权方所有，请遵守所在地区法律法规。

## 🙏 致谢

- 上游框架作者 [yangyachao-X](https://gitee.com/yangyachao-X) 提供的界面与交互基础
- [IJKPlayer](https://github.com/bilibili/ijkplayer) 提供的播放内核
- 所有提交 Issue、反馈机型兼容问题的使用者

<p align="center"><sub>如果这个项目帮你在客厅唱上了歌，欢迎点个 ⭐ Star</sub></p>
