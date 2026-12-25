# TimeFan

> 极简番茄钟：莫比乌斯表盘、液态玻璃与专注计时。

![TimeFan banner](docs/banner.png)

[![License](https://img.shields.io/badge/license-CC%20BY--NC--SA%204.0-111111)](LICENSE)
[![Latest release](https://img.shields.io/github/v/release/tourisain/TimeFan?color=111111)](https://github.com/tourisain/TimeFan/releases/latest)
![Platform](https://img.shields.io/badge/Android-8.0%2B-3DDC84)
![Language](https://img.shields.io/badge/Kotlin-7F52FF?logo=kotlin&logoColor=white)

[下载 APK](https://github.com/tourisain/TimeFan/releases/latest) · [更新日志](CHANGELOG.md) · [问题反馈](https://github.com/tourisain/TimeFan/issues) · [参与贡献](CONTRIBUTING.md)

## 简介

TimeFan 是一款用 Kotlin 从零编写的极简番茄钟：石灰白纸面、墨黑文字、Playfair Display 艺术字体、细线表盘、莫比乌斯墨带，以及从 [AndroidLiquidGlass](https://github.com/Kyant0/AndroidLiquidGlass) 移植的液态玻璃按钮。它不依赖 Jetpack Compose，界面全部由 Android `View`、`Canvas` 与 AGSL 着色器绘制。

- 应用名：**TimeFan**
- 包名：`com.tourisain.timefan`
- 当前版本：**1.7.1**（versionCode 14）
- 最低系统：Android 8.0（API 26）

## 特性

- **专注 / 短休息 / 长休息**三档模式，默认 25 / 5 / 15 分钟，每档支持 1–180 / 1–60 / 1–120 分钟自定义。
- **莫比乌斯表盘**：半扭转墨带、细线刻度与大号 Playfair 倒计时；轻点开始 / 暂停，长按重置。
- 每完成 4 个专注自动进入长休息；支持自动开始、完成提示音与触感反馈。
- **专注背景音**：可导入本地 mp3 / m4a / wav / ogg / flac，只在专注运行时循环。
- **钢琴厅**：100 首公版或 CC 许可的钢琴录音，来自 Wikimedia Commons；在线试听并按需缓存最近 7 首，曲目详情标注作曲家、演奏者、许可与来源。
- **专注年轮**：365 个日刻度记录专注历史，展示本周数据、连续天数与六枚墨印；连续天数采用允许一天休息的宽容规则。
- 前台服务 + 唤醒锁保证退到后台或息屏后继续计时；常驻通知支持暂停 / 结束，完成时发送提醒。
- 状态本地持久化，进程被回收后可恢复；支持横屏布局。
- 无广告、无账户、无统计；除钢琴厅按需流式播放外不联网。

## 预览

![TimeFan 设计预览](docs/preview-main.png)

> 图为按真实布局参数生成的静态设计预览；墨带的呼吸与手势动画需安装 APK 查看。

## 下载安装

最新版 APK 通过 [GitHub Releases](https://github.com/tourisain/TimeFan/releases/latest) 发布：

- `TimeFan-1.7.1.apk`（[下载](https://github.com/tourisain/TimeFan/releases/download/v1.7.1/TimeFan-1.7.1.apk)）
- SHA-256：

```text
b184032de515c48e94f00095a3bb384f57eb156d8e8e0bec293738437578b91e  TimeFan-1.7.1.apk
```

也可以使用 adb 安装：

```bash
adb install -r TimeFan-1.7.1.apk
```

首次开始计时时，Android 13 及以上会请求通知权限；拒绝不影响计时，只是不显示后台通知。应用使用 `specialUse` 类型前台服务以在后台持续运行。

## 构建

本项目不使用 Gradle / Android Studio 工程，而是通过 `scripts/release.sh` 直接调用 Kotlin 编译器与 Android SDK 工具链，因此需要先准备：

- JDK 17+、Kotlin 2.1.0 编译器与 `kotlin-stdlib.jar`
- R8 / D8（`r8.jar`）
- `aapt2`、`zipalign`、`apksigner`、`zip`、`unzip`、`python3`
- 供 Kotlin 编译的 API 35 `android.jar`，以及供 `aapt2` 链接的 API 34 扩展 `android.jar`

脚本默认读取 `/root/timefan-tools/` 下的工具路径，可用环境变量覆盖：

```text
KOTLINC_BIN    kotlinc 可执行文件
KOTLIN_STDLIB  kotlin-stdlib.jar
ANDROID_JAR    Kotlin 编译用 android.jar
LINK_JAR       aapt2 链接用 android.jar
R8_JAR         r8.jar
```

常用命令（当前版本位于 `version.properties`）：

```bash
bash scripts/release.sh --initial   # 首次构建，保持当前版本
bash scripts/release.sh             # 递增 patch 与 versionCode 后构建
bash scripts/release.sh --minor     # 递增 minor
bash scripts/release.sh --major     # 递增 major
bash scripts/release.sh --rebuild   # 同版本重新构建
```

构建成功后会在 `dist/` 生成 APK、SHA-256 与验签报告。**发布签名密钥不在仓库中**；首次构建会自动生成 `keystore/timefan-release.jks` 与密码文件，请自行妥善备份，不要提交到公开仓库。

## 项目结构

```text
app/src/main/
  AndroidManifest.xml
  assets/fonts/              Playfair Display 字体与 OFL 许可
  assets/licenses/           AndroidLiquidGlass Apache-2.0 许可
  assets/piano_catalog.json  100 首公版钢琴曲目元数据（不含音频）
  java/com/tourisain/timefan/
    MainActivity.kt          界面装配、状态栏、设置入口
    TimerEngine.kt           计时状态机、持久化、每日统计
    TimerService.kt          前台服务、唤醒锁、通知
    TimerNotifications.kt    通知渠道与通知构建
    TimeFanApp.kt            Application 初始化
    SoundPlayer.kt           完成提示音
    AmbientSound.kt          本地 / 远程背景音与流媒体缓存
    AchievementStore.kt      专注日史、宽容连续与墨印
    PianoCatalog.kt          钢琴厅曲目元数据
    Haptics.kt               触感反馈
    ui/                      表盘、墨带动画、液态玻璃、设置与年轮等界面
  res/                       图标、启动页、通知图标
docs/                        横幅、预览图与预览生成脚本
scripts/release.sh           版本 + 构建 + 签名 + 校验
version.properties           当前发行版本
```

## 技术栈

- Kotlin 2.1.0，纯 Android `View` / `Canvas`，无 Jetpack Compose 依赖
- Android 13+ 使用 AGSL `RuntimeShader` 实现液态玻璃折射，旧系统自动降级为模糊半透明玻璃
- `SharedPreferences` 本地持久化、前台服务与通知、`MediaPlayer` / 流媒体缓存
- Playfair Display 字体、AndroidLiquidGlass 移植着色器

## 权限与隐私

| 权限 | 用途 |
| --- | --- |
| `INTERNET` | 仅在打开、试听或播放钢琴厅曲目时联网 |
| `POST_NOTIFICATIONS` | 后台计时与完成提醒 |
| `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_SPECIAL_USE` | 保持计时在后台运行 |
| `WAKE_LOCK` | 息屏时继续计时 |
| `VIBRATE` | 触感反馈 |

- 计时、年轮与设置仅保存在本机 `SharedPreferences`；导入的背景音复制到应用私有目录，不上传。
- 联网只发生在钢琴厅流媒体播放与缓存时；无广告、无统计、无账号。
- 钢琴厅只播放 Wikimedia Commons 的公版 / CC 录音，曲库本身不含音频。

## 第三方与致谢

- 液态玻璃折射与高光着色器移植自 [Kyant0/AndroidLiquidGlass](https://github.com/Kyant0/AndroidLiquidGlass)，Apache License 2.0。
- Playfair Display 字体：SIL Open Font License 1.1。
- 钢琴厅录音：Wikimedia Commons 的公版 / CC 作品，逐曲标注来源与许可。

完整声明见 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)。

## 许可证

本项目**源代码**采用 [Creative Commons Attribution-NonCommercial-ShareAlike 4.0 International（CC BY-NC-SA 4.0）](LICENSE)：

- **署名**：再分发或修改时须保留作者署名（tourisain）与许可链接，并说明是否做过修改；
- **非商业**：不得将本项目用于商业目的；商业使用必须事先取得作者的书面许可；
- **相同方式共享**：基于本项目创作的派生作品须以相同的 CC BY-NC-SA 4.0 许可发布。

该许可证不是 OSI 认可的软件开源许可证。

商业授权请联系作者：tourisain <tourisain@163.com>。

Copyright © 2026 tourisain

本仓库不包含发布签名密钥（`*.jks`、`keystore.properties`、`local.properties`）与构建产物；APK 仅通过 Releases 提供。第三方组件、字体与素材仍遵循各自原有的许可证。
## 参与贡献

欢迎通过 [Issues](https://github.com/tourisain/TimeFan/issues) 反馈问题或提出建议，也欢迎提交 Pull Request。请先阅读 [CONTRIBUTING.md](CONTRIBUTING.md) 与 [CODE_OF_CONDUCT.md](CODE_OF_CONDUCT.md)；安全问题请按 [SECURITY.md](SECURITY.md) 私下报告。

## 联系

- 作者：tourisain
- 邮箱：tourisain@163.com
