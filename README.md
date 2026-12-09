# Fingerface (API 102 现代重构版)

本项目基于开源项目 **[topjohnwu/Fingerface](https://github.com/topjohnwu/Fingerface)** 进行二次开发与现代化改造。

核心原理是将应用对旧版 `FingerprintManager` 的调用劫持并重定向到系统 `BiometricManager` 与 `BiometricPrompt`，使仅支持指纹识别的应用也能够调起人脸识别或统一生物识别弹窗。

## 主要改动说明

相比原版 [topjohnwu/Fingerface](https://github.com/topjohnwu/Fingerface)（v1.1.1），本版本做了以下升级与优化：

1. **迁移至现代 libxposed API 102**
   - 依赖由旧版 `de.robv.android.xposed:api:82` 升级为 `io.github.libxposed:api:102.0.0` 与 `io.github.libxposed:service:102.0.1`，移除 `legacy` 模块标识。
   - 使用 `META-INF/xposed/module.prop` 与 `java_init.list` 声明模块入口，入口类继承 `XposedModule` 并采用拦截器链（`hook(...).intercept { ... }`）。
   - 移除第三方 `RemotePreferences` 与 `PreferenceProvider`，改用框架原生的 `XposedServiceHelper` / `getRemotePreferences()` 进行跨进程配置同步。

2. **构建环境与 Android 高版本适配**
   - 升级至 Gradle 8.2、AGP 8.2.2、Kotlin 1.9.22（`minSdk 29`、`compileSdk / targetSdk 34`）。
   - 适配 Android 11+ 的 `BiometricManager.canAuthenticate(Authenticators)` 新接口，补全双参数 `hasSystemFeature(String, int)` 的 Hook。
   - 修复点击系统弹窗“取消”按钮仅关闭弹窗而未通知宿主回调导致部分应用卡死的问题（主动触发 `BIOMETRIC_ERROR_USER_CANCELED`）。

3. **ColorOS / Android SystemUI 弹窗遮挡修复与文案优化**
   - 针对部分系统（如 ColorOS 17 / Android 17）在进入等待确认状态时，圆形开锁图标与底部“继续”按钮坐标重叠的问题，新增对 `com.android.systemui`（同时兼容 `OplusAuthBiometricView` / `OplusAuthBiometricFingerprintAndFaceView` 与 `BiometricViewBinder`）的 Hook。
   - 支持在进入确认状态时自动隐藏遮挡图标，并将确认按钮文案从“继续”改为“确认继续”。

4. **全新设置界面与默认策略调整**
   - 将原简易弹窗重构为自适应深色/浅色主题的完整设置页面，并展示 LSPosed 服务连接状态。
   - 提供三个实时生效的独立开关（均**默认开启**）：
     - **二次点击确认**：识别成功后需手动点击确认按钮才完成认证，防止支付误触。
     - **移除确认页遮挡图标**：等待确认时隐藏按钮上方的圆形解锁图标。
     - **按钮文案改为“确认继续”**：将确认按钮文字替换为“确认继续”。

## 使用要求与配置

- Android 10.0 及以上系统
- 支持 **libxposed API 102** 的 Xposed 框架（如新版 LSPosed / Vector 2.2+）
- 在管理器中启用模块后，作用域请勾选：**需要使用人脸/生物识别的目标应用**，以及 **系统界面（`com.android.systemui`）**（用于弹窗去遮挡与按钮改名）。

## License

遵循原项目 [LICENSE.md](LICENSE.md)（MIT License）。
