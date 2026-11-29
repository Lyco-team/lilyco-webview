# Lilyco 跨平台设计系统

统一品牌令牌、应用中心、详情、运行窗口及交互语义，不强制统一 UI 工具链。Android 使用 Compose Material 3，桌面及其他平台可消费同一 JSON/CSS 令牌，后续再实现原生适配。

- 应用中心：搜索、响应式卡片、启动和管理。
- 运行窗口：返回、刷新、加载状态、沉浸模式。
- 主题：默认 Lilyco 品牌色，系统深浅色自动切换；动态系统配色可作为后续用户选项。
- 720dp 以上使用多列布局，窄屏单列；系统安全区由平台处理。
- 业务应用内容不受管理器主题强制覆盖。
- 修改 design-system/tokens.json 后运行 python3 scripts/generate-theme.py；生成文件须提交。
- Rust Manifest 和安全策略保持独立于 UI。

当前仅 Android 消费 Kotlin 令牌；CSS 已生成，桌面 UI、Swift/ArkUI 适配尚未实现。
