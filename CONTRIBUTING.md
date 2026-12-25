# 参与贡献

感谢你愿意改进 TimeFan！欢迎提 issue 和 Pull Request。

## 开始之前

- 先搜索已有 [Issues](https://github.com/tourisain/TimeFan/issues)，避免重复；
- 较大的改动建议先开 issue 讨论方向；
- 一个 PR 尽量只做一件事，保持改动聚焦。

## 开发与提交

1. Fork 本仓库并克隆到本地；
2. 新建分支，例如 `git checkout -b fix/your-topic`；
3. 按 README 的「构建」部分准备自己的 Android SDK 与签名配置；
4. 提交前本地构建并验证主要流程；
5. 提交信息简洁说明改了什么、为什么。

## 代码风格

- Kotlin 遵循官方代码风格（4 空格缩进），沿用现有结构与命名；
- 不引入与现有设计语言不一致的第三方 UI 依赖；
- 界面改动请在 PR 中附截图或说明。

## 不要提交

- 签名密钥（`*.jks`、`signing/`、`keystore.properties`）与 `local.properties`；
- `build/`、`.gradle/`、`dist/` 等本地产物；
- 与本次改动无关的格式化或重排。

## 文档

- 功能或行为变化时同步更新 `README.md` 与 `CHANGELOG.md`；
- 新增第三方代码或素材时，补充 `THIRD_PARTY_NOTICES.md` 并确认许可证兼容。

## 许可

提交 PR 即表示你同意将本次贡献按本项目的 [Creative Commons Attribution-NonCommercial-ShareAlike 4.0 International (CC BY-NC-SA 4.0)](LICENSE) 授权。本项目仅限非商业使用，商业使用须事先取得作者许可。

## 安全问题

请勿在公开 issue 中披露漏洞，按 [SECURITY.md](SECURITY.md) 私下报告。
