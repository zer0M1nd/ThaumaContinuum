<p align="center">
  <img src=".github/assets/logo-zh.png" alt="神秘承续" width="820">
</p>

# 神秘承续（Thauma Continuum）

[English](README.md) | **简体中文**

从扫描世界、认识要素开始，解锁研究、炼金、注魔、法杖与傀儡自动化，在 Minecraft 1.20.1 中重温神秘时代 4 的探索与魔法科技。

## 项目声明

本项目为 Azanor 创作的 Minecraft 模组《神秘时代 4》（Thaumcraft 4，Minecraft 1.7.10）在 Minecraft 1.20.1（Forge）下的非官方重制。

作者与 Mojang Studios、Microsoft、Azanor 或 Team CoFH 均无关联。

本项目不分发任何未经授权的原始资源文件，也不重用未经授权的原始代码。本项目可单独使用，但单独使用时不包含任何游戏内资源；为使本项目正常读取资源，需将《神秘时代 4》（`4.2.3.5`，Minecraft `1.7.10`）置于游戏运行目录的 `thaumacont/` 文件夹内（切勿放入 `mods/`，独立服务端无需此文件），或导入任何兼容的社区资源包。

AI 使用声明：本项目使用生成式 AI 进行开发，原创内容中含有使用生成式 AI 创作的资源。

## 运行环境

- **基础平台**：Minecraft `1.20.1`、Forge `47.4.0` 及以上（`47.x`）、Java `17`。
- **前置与联动**：必需前置为 [TerraBlender](https://www.curseforge.com/minecraft/mc-mods/terrablender) `[3.0.1.7,3.1)` 与 [Curios API](https://www.curseforge.com/minecraft/mc-mods/curios) `[5.14.1,6)`；可选联动声明见 [`mods.toml`](src/main/resources/META-INF/mods.toml)。

## 如何构建

安装 JDK 17（配置 `JAVA_HOME`）与 Python 3.8+，在仓库根目录执行：

```sh
python dependencies/prepare.py
./gradlew assemble
```

Windows PowerShell 下可执行 `py -3 dependencies/prepare.py` 与 `.\gradlew.bat assemble`。构建主包输出至 `build/libs/Thauma-Continuum-<版本>.jar`。

## 参与维护与扩展开发

- 欢迎基于本项目开发附属模组、数据包或资源包。如果扩展实现缺少所需的 API，欢迎在 [GitHub Issues](https://github.com/zer0M1nd/ThaumaContinuum/issues) 提出——我们期待一个内部无需 Mixin 的扩展生态。
- 推荐仓库：[MCModding](https://github.com/zer0M1nd/MCModding)（配合 Agent 参与维护）与 [Thaumifier](https://github.com/zer0M1nd/Thaumifier)（辅助编写魔导手册风格的文本）。

## 许可

本项目以 **Thauma Continuum License** 发布：源码公开供阅读、个人构建、提交贡献及开发独立第三方附属与数据包；允许免费非商业整合包按条款收录，禁止未经授权的再分发与任何收费整合包，并包含作者休眠满一年自动转为 MIT 协议的条款。完整条款见 [`LICENSE`](LICENSE)，原作署名与运行时外部资源声明见 [`CREDITS.md`](CREDITS.md) 与 [`NOTICE`](NOTICE)。外部与第三方材料沿用其各自条款。
