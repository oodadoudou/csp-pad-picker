<p align="center">
  <img src="assets/readme/csp-pad-picker-hero.svg" width="100%" alt="CSP Pad Picker">
</p>
<p align="center"><strong>在安卓平板的 CLIP STUDIO PAINT 里按明度取色，一键看灰度。</strong></p>
<p align="center">
  <img alt="Platform" src="https://img.shields.io/badge/platform-Android%2014%2B-lightgrey?style=flat-square">
  <img alt="CLIP STUDIO PAINT 5.2.1" src="https://img.shields.io/badge/CLIP%20STUDIO%20PAINT-5.2.1-lightgrey?style=flat-square">
</p>
<p align="center"><a href="README.md">English</a> | 简体中文</p>

<p align="center">
  <img src="assets/readme/screenshots/picker.webp" width="240" alt="同一明度的颜色、滑条和色板">
  <img src="assets/readme/screenshots/wheel.webp" width="240" alt="色环、HSV 滑条和色板">
  <img src="assets/readme/screenshots/small.webp" width="180" alt="缩小后的取色器，只有色盘和明度滑条">
</p>
<p align="center">
  <img src="assets/readme/screenshots/grey-off.webp" width="49%" alt="四种色相和四种明度的笔触">
  <img src="assets/readme/screenshots/grey-on.webp" width="49%" alt="同样的笔触变成灰度：四种色相几乎一样，四种明度依然分明">
</p>

> [!IMPORTANT]
> 非官方应用，CELSYS 不提供支持。只在 Wacom MovinkPad 14（安卓 15）和 CLIP STUDIO PAINT 5.2.1 上测过。

---

### 功能

- **取色器**：悬浮在画布上的小窗，列出同一明度的所有颜色，换色相不影响明暗。与 CSP 的颜色双向同步。
- **展开**：有明度、饱和度、色相滑条，还能混合两种颜色，也可以切换成像颜料一样混合，比如蓝加黄得到绿。
- **色环**：换成 CSP 那样的色环和三角，展开后可以选 HSV、RGB 滑条，都开或都关也行。
- **色板和历史**：展开后可以存常用颜色，也能找回最近用过的。
- **灰度**：点一下，画布变成黑白灰，方便看素描关系，再点一下变回彩色。面板保持彩色，画笔照常使用，不会改动画本身。
- **中英双语**：跟随系统语言，也可以在安卓设置里单独指定。

它不能让笔刷变快。苹果芯片 Mac 上的加速请看 [CSP Mac Turbo](https://github.com/oodadoudou/csp-mac-turbo)。

### 开始使用

1. 在平板上打开[下载页](https://github.com/oodadoudou/csp-pad-picker/releases/latest)，下载 `.apk` 文件，安装并打开。安卓询问时，允许浏览器安装应用。
2. 点**浮窗**，在列表里找到 **CSP 取色器**并打开。
3. 点**打开 CSP**，再点小窗上的吸管图标。
4. 点 CSP 命令栏里的手机图标，取色器会自己连上，不需要手机或别的设备。

如果安卓提示“受限制的设置”：打开**设置 → 应用 → CSP 取色器**，点右上角 **⋮**，选**允许受限制的设置**，再做第 2 步。

看灰度：点半黑半白的圆形图标，选**单个应用**，再选 CLIP STUDIO PAINT。平板锁屏或重启后，安卓会再问一次。

如果变灰的位置不对，点取色器上的方框图标，把边缘拖到画布边上。

### 使用须知

- CSP 同一时间只能连一台设备，连了取色器就不能再连手机。
- 灰度画面比笔慢约 12 毫秒。
- 应用只和同一台平板上的 CSP 通信，不向网络发送任何内容，也不保存画面。

### 开发

编译需要 JDK 17 以上，以及带 platform 35 和 build-tools 的 Android SDK。SDK 不在 Homebrew 目录时，请设置 `ANDROID_HOME`。

```bash
./build.sh
```

`tools/test.sh` 在电脑上检查颜色计算和窗口排列，不需要平板。

不设置 `KEYSTORE` 和 `KEY_PASS` 时用本机的调试密钥签名，这样的包不能覆盖安装正式版。

安卓的录屏权限没有“始终允许”。在自己的平板上可以用 adb 打开：

```bash
adb shell appops set io.github.oodadoudou.csppadpicker PROJECT_MEDIA allow
adb shell "settings put global hidden_api_blacklist_exemptions 'Landroid/view/ViewRootImpl;->getSurfaceControl,Landroid/view/SurfaceControl\$Transaction;->setSkipScreenshot'"
```

之后应用不用询问就能录整个屏幕。第二条会向平板上的所有应用开放两个安卓内部接口，灰度要靠它们把自己排除在录屏之外。撤销：

```bash
adb shell appops set io.github.oodadoudou.csppadpicker PROJECT_MEDIA default
adb shell settings delete global hidden_api_blacklist_exemptions
```

与 CSP 的连接参考了 [clipremote](https://github.com/chocolatkey/clipremote)（MIT）整理的协议。颜料混色参考了 [spectral.js](https://github.com/rvanwijnen/spectral.js)（[MIT](res/raw/spectral_js_license.txt)）。
