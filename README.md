# TimeFan

![TimeFan 莫比乌斯表盘静态帧](docs/mobius-preview.png)

> 图为莫比乌斯表盘的一帧静态预览；动画需安装 APK 查看。


TimeFan 是一款用 Kotlin 从零编写的极简番茄钟。视觉方向是“高奢编辑感”：石灰白纸面、黑色墨字、Playfair Display 艺术字体、细线表盘，以及从 [Kyant0/AndroidLiquidGlass](https://github.com/Kyant0/AndroidLiquidGlass) 移植的液态玻璃。

- 应用名：**TimeFan**
- 包名：`com.tourisain.timefan`
- 最低系统：Android 8.0（API 26）
- 目标系统：Android 15（API 35）
- 当前版本：**1.7.1**（versionCode 14）

## 设计

- 全身石灰白（lime-white）材质，文字与图形只用墨黑及其中性灰
- 顶栏只保留最左侧的 **TimeFan** 艺术字，和最右侧的设置按钮垂直对齐
- 不再显示应用图标、中文副标题、统计卡、页脚、重置/跳过按钮
- 主界面只剩：品牌字、模式切换、细线表盘、一个液态玻璃主按钮
- 表盘内不再放模式名、状态字和进度圆点，只保留大号 Playfair 衬线倒计时
- 圆圈改为半扭转的莫比乌斯墨带：一条边在环行一周后翻成另一条边，环带在扭转处收成刃口
- 表盘动画按屏幕帧率连续计算；莫比乌斯带、光晕、珠点和文字透明度共享同一个 6.4 秒呼吸节奏
- 进度、光晕与文字透明度使用带速度的临界阻尼弹簧，起步与停靠都有连续加速度，不瞬移、不硬停
- 完成时只出现一次低强度、缓慢的墨色光晕，不闪、不炸、不堆叠
- 墨带几何在运行期间保持稳定，不再随呼吸缩放或摆动；呼吸只体现在透明度、光晕、珠点和文字上
- 墨带起点是一段很长的锥形笔触，从纸面中生长出来，没有平口方块或渐变灰块
- 所有自定义触摸控件关闭系统默认矩形焦点框，运行与暂停状态不再出现额外方框
- 轻点表盘开始 / 暂停；长按表盘重置当前计时
- 设置面板保留三档时长、自动开始、提示音、触感反馈、专注背景音和“关于”
- 三项时长都支持预设值或自定义分钟数
- 设置抽屉没有下拉拖拽条，也没有滚动进度条
- 偏好与音效行只保留主标题，无副标题小字，主标题与右侧开关/导入对齐
- 液态玻璃按钮不再绘制任何描边或边缘高光，完全依靠玻璃本身的折射、雾面和柔光定义，避免底部出现任何线条
- 支持横屏：表盘在右，模式切换与主按钮在左，顶栏横跨全宽
- 图标为石灰白底 + 居中的黑色 Playfair 艺术字母 **Tf**，无底部微排版
- 背景不再保留巨型 T 虚影
- 自带 Playfair Display（OFL）字体，用于品牌字、倒计时和图标

## 液态玻璃

主按钮、模式切换玻璃条、设置圆钮都使用 `LiquidGlassRenderer`：

- 从 AndroidLiquidGlass 移植的圆角 SDF 折射 AGSL 着色器（`RoundedRectRefractionShaderString`）
- 同项目中的方向性边缘高光着色器（`DefaultHighlightShaderString`）
- 玻璃背后的纸面与细颗粒会被裁切、轻微模糊，再通过折射着色器绘制
- Android 13+ 使用 `RuntimeShader`；旧系统自动降级为模糊半透明玻璃
- 项目本身是 Compose Multiplatform；本项目以 Android `View` 重写了同样的光学逻辑，没有引入 Compose 依赖
- 原项目 Apache-2.0，本项目的移植部分保留相同许可与署名；许可全文在 `app/src/main/assets/licenses/AndroidLiquidGlass-LICENSE.txt`

## 功能

- 专注 / 短休息 / 长休息三种模式，默认 25 / 5 / 15 分钟
- 开始、暂停、继续；轻点表盘同样可以切换
- 每完成 4 个专注自动进入长休息
- 三档时长都支持 1–180 / 1–60 / 1–120 分钟的自定义输入
- 自动开始、完成提示音、触感反馈
- 可导入本地 mp3 / m4a / wav / ogg / flac 作为专注背景音，只在专注运行时循环
- 新增「钢琴厅」：100 首公版/CC 钢琴录音，独立页面选择、试听并设为专注背景音
- 钢琴厅录音来自 Wikimedia Commons，页面标注作曲家、演奏者、许可和来源；选中即应用为专注背景音，在线播放并按需缓存最近 7 首
- 关闭钢琴厅后，如果正在专注会立即接上所选曲目；如果尚未开始，下次专注自动使用
- 联网只发生在打开/试听/播放钢琴厅曲目时；计时、年轮和本地导入功能完全离线
- 默认完成音效重制为更柔和的暖色钟声；前后台通知使用同一套声音但不会叠加
- 触感反馈升级为 Android 11+ 的原生“轻锤 + 清点”组合，旧系统回退到柔和双脉冲
- “关于”显示软件名、版本和开发者 `tourisain@163.com`，不再有材质说明小字
- 新增「专注年轮」：长按顶栏 TimeFan，或设置最下方的“专注年轮”进入
- 年轮以 365 个日刻度记录每天是否有专注；本周专注、番茄、连续天数集中展示
- 六枚墨印：初次落笔、四轮完整、七日有光、二十五小时、百枚番茄、沉静四小时
- 连续天数采用宽容规则：允许一天休息，连续两天没有专注才中断
- 成就不弹窗；解锁时只让完成光晕多一次呼吸，墨印安静出现在年轮页
- 年轮页只保留标题、年轮、本周一行、六枚墨印和关闭；副标题、分隔线、卡片、栏目名、页脚与未解锁说明全部删除
- 365 天刻度预生成三条 Path，动画只做整体淡入与轻微缩放，不再逐帧创建日期或执行数百次绘制
- 今日数据仍在本地记录，但按“极简”要求不再展示统计区域
- 前台服务 + 唤醒锁：退到后台或息屏后继续计时
- 常驻通知支持暂停 / 结束；完成时发送完成提醒
- 状态本地持久化，进程被回收后可以恢复
- 无广告、无账户；除钢琴厅按需流媒体外不联网，无第三方运行时依赖

## 安装

发行版 APK 在 `dist/`：

```text
dist/TimeFan-1.7.1.apk
dist/TimeFan-1.7.1.apk.sha256
dist/TimeFan-1.7.1-verify.txt
```

把 APK 传到手机后点击安装；或使用 adb：

```bash
adb install -r dist/TimeFan-1.7.1.apk
```

首次开始计时时，Android 13 及以上会请求通知权限。拒绝不影响计时，只是不会显示后台通知。App 使用 `specialUse` 类型前台服务来保证番茄钟在后台持续运行。

## 版本与自动更新

`version.properties` 保存最近一次发行版本。`scripts/release.sh` 每次正常构建都会按 Android 规范递增：

| 命令 | versionCode | versionName |
| --- | --- | --- |
| `bash scripts/release.sh` | +1 | patch +1（1.7.1 → 1.7.2） |
| `bash scripts/release.sh --minor` | +1 | minor +1（1.7.1 → 1.8.0） |
| `bash scripts/release.sh --major` | +1 | major +1（1.3.0 → 2.0.0） |
| `bash scripts/release.sh --rebuild` | 不变 | 不变，重新构建 |
| `bash scripts/release.sh --initial` | 不变 | 不变，首次构建 |

`versionCode` 只增不减，确保覆盖安装和后续升级；`versionName` 使用语义化版本。构建成功后脚本才会写回 `version.properties`，失败不会污染版本号。

每次构建自动完成：

1. arm64 原生 `aapt2` 编译资源，并注入 `versionCode` / `versionName` / `minSdk` / `targetSdk` / `compileSdk`
2. Kotlin 编译，D8 生成 `classes.dex`
3. 打包 `assets/fonts` 字体
4. zipalign 与压缩检查（`resources.arsc` 必须未压缩）
5. 固定 release keystore 的 APK Signature Scheme v2 + v3 签名
6. `apksigner verify`、`zipalign -c`、`aapt2 dump badging` 三重校验
7. 输出 APK、SHA-256 和完整验签报告到 `dist/`

## 签名密钥

首次构建会自动生成：

```text
keystore/timefan-release.jks
keystore/keystore.properties   # 600 权限，含随机密码
```

**请务必备份 `keystore/`。** Android 只允许同签名的 APK 覆盖安装；丢失密钥后，已安装的 TimeFan 将无法直接升级，只能卸载重装。`keystore/` 已加入 `.gitignore`，不要上传到公开仓库。

证书主体：

```text
CN=Tourisain, OU=TimeFan, O=Tourisain, L=Shanghai, ST=Shanghai, C=CN
```

## 构建环境

本机是 arm64 Android 上的 Ubuntu proot。Google 官方 build-tools 的 `aapt2` 是 x86_64 二进制，无法直接运行，因此本项目使用：

- Ubuntu 原生 arm64 `aapt2`（链接时使用 API 34 的 `android.jar`，因为该 aapt2 无法读取 API 35 的资源表）
- API 35 的 `android.jar` 供 Kotlin 编译
- 独立 R8/D8 jar
- Kotlin 2.1.0 编译器
- `apksigner` / `zipalign`

默认工具路径（可用环境变量覆盖）：

```text
/root/timefan-tools/kotlinc/bin/kotlinc
/root/timefan-tools/kotlinc/lib/kotlin-stdlib.jar
/root/timefan-tools/android-35/android.jar
/root/timefan-tools/android-34-ext12/android.jar
/root/timefan-tools/r8.jar
```

依赖：JDK 17+、Kotlin、`aapt2`、`zipalign`、`apksigner`、`zip`、`unzip`、`python3`。

## 源码结构

```text
app/src/main/
  AndroidManifest.xml
  assets/fonts/             Playfair Display 字体与 OFL 许可
  assets/licenses/          AndroidLiquidGlass Apache-2.0 许可
  assets/piano_catalog.json 100 首公版钢琴曲目元数据（不含音频）
  java/com/tourisain/timefan/
    MainActivity.kt          极简界面装配、状态栏、设置入口
    TimerEngine.kt           计时状态机、持久化、每日统计
    TimerService.kt          前台服务、唤醒锁、通知
    TimerNotifications.kt    通知渠道与通知构建
    TimeFanApp.kt            Application 初始化
    SoundPlayer.kt           完成提示音
    AmbientSound.kt          本地/远程专注背景音、流媒体缓存
    AchievementStore.kt      专注日史、宽容连续、六枚墨印
    PianoCatalog.kt          100 首公版钢琴曲目元数据
    Haptics.kt               触感反馈
    ui/
      BackdropView.kt        石灰白纸面、颗粒与柔光
      LiquidGlassRenderer.kt AndroidLiquidGlass 的 View 移植
      LiquidControls.kt      液态玻璃主按钮与设置圆钮
      SegmentedControl.kt    液态玻璃模式切换
      TimerRingView.kt       细线表盘与衬线倒计时
      SettingsSheet.kt       极简设置面板、时长自定义、音效导入
      AboutDialog.kt         版本与开发者信息
      AchievementDialog.kt   专注年轮、本周数据与墨印
      YearRingView.kt        365 天专注刻度年轮
      PianoHallDialog.kt     钢琴厅曲目选择、试听与来源许可
      TimeInputDialog.kt     自定义分钟输入
      IosSwitch.kt           墨黑开关
      Palette.kt             单一石灰白 / 墨黑配色
      Ui.kt                  字体、单位、背景工具
  res/                       自适应图标、启动页、通知图标、提示音
scripts/release.sh           自动版本 + 构建 + 签名 + 校验
version.properties           当前发行版本
docs/                        图标与界面预览
dist/                        发行版 APK、SHA-256、验签报告
```

## 许可与署名

- Liquid glass 折射与高光着色器：移植自 [Kyant0/AndroidLiquidGlass](https://github.com/Kyant0/AndroidLiquidGlass)，Apache License 2.0
- Playfair Display 字体：SIL Open Font License 1.1，许可全文在 `app/src/main/assets/fonts/OFL.txt`
- 其余 Kotlin 源码为本项目原创

## 说明

- 界面固定为石灰白纸面，不随系统深色模式反色；这是刻意的单一材质选择。
- 计时数据仅保存在 `SharedPreferences`；导入的背景音复制到应用私有目录，不上传。
- 钢琴厅只播放 Wikimedia Commons 的公版/CC 录音；曲库本身不含音频，联网时按需流式播放并缓存到应用私有目录。
- 钢琴厅演奏者来自原录音标注，不代表全部为当代名家；许可与来源可在曲目长按详情中查看。
- 强制停止应用或重启手机后，系统会清除前台服务，计时不会跨重启继续；正常退到后台、锁屏不受影响。
- 本项目按用户要求构建为可直接侧载的发行版 APK，不包含应用商店上架所需的应用签名上传密钥或 Play 审核材料。

## 开源许可

本项目**源代码**采用 [PolyForm Noncommercial License 1.0.0](LICENSE)（该许可属于「源码可用」许可，并非 OSI 定义的开源许可）：

- 可以自由学习、研究、修改、二次开发和再分发；
- **仅限非商业用途**；任何商业使用都必须事先取得作者的书面许可；
- 再分发或发布修改版本时，须保留本许可证及原有的版权与署名声明。

如需商业授权，请联系作者：tourisain <tourisain@163.com>。

Copyright © 2026 tourisain

注意：

- 本仓库不包含发布签名密钥（`*.jks`、`keystore.properties`、`local.properties`）与构建产物，自行构建请使用自己的签名配置。
- 第三方组件、字体、素材仍遵循其原有许可证，详见正文中的第三方声明 / 许可与署名或仓库内的许可文件。
- 特别注意：`third_party/p7zip/` 以及由它构建的 `app/src/main/jniLibs/libp7zip.so` 等属于第三方代码，遵循 GNU LGPL 2.1 / GPL 2.0 及 unRAR 许可限制，**不受本项目的非商业许可覆盖**；再分发时须同时遵守其原有许可并提供对应源码。

