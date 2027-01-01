# 三重圣相·炽天使 — 静态实体测试工程

**目标环境：** Minecraft Java 1.21.1 / NeoForge 21.1.267 / Java 21 / GeckoLib 4.9.6。

本工程用于首次游戏内静态展示：注册实体、加载 GeckoLib 模型与贴图、提供 `/summon` 召唤。暂不包含动画、战斗 AI、技能或第二阶段。

> 说明：本测试包只接入角色主体、三个头颅、六翼、甲胄和光环；不包含模型中的手持道具部件。原始建模数据请自行保留备份。

## 你需要安装

1. JDK 21（安装后在命令提示符输入 `java -version`，确认显示 21）。
2. IntelliJ IDEA Community 或其他支持 Gradle 的 IDE（可选，但推荐）。
3. 游戏运行实例需要 NeoForge 1.21.1 和 GeckoLib NeoForge 1.21.1 4.9.6。

## 最简单的 Windows 构建方法

1. 解压整个 ZIP。
2. 双击 `build_windows.bat`。首次运行会从 Gradle 官方站点下载 Gradle 8.12，并从 Maven 仓库下载 NeoForge、GeckoLib 开发依赖。
3. 成功后，模组 JAR 位于 `build/libs/seraphim-0.1.0.jar`。
4. 将该 JAR 与 GeckoLib NeoForge 1.21.1 对应版本的 JAR 一起放进你正在使用的实例 `mods` 文件夹。
5. 用 Minecraft 1.21.1 + NeoForge 启动。

如果首次构建失败，请把 `build_windows.bat` 窗口最后约 40 行报错复制给 ChatGPT。不要只发“失败了”。

## 游戏内测试

进入创造模式世界，执行：

```mcfunction
/summon seraphim:seraphim_phase1 ~ ~ ~
```

实体是静态展示体：没有移动 AI、攻击 AI 或动画。实体尺寸预设约 4.5 × 6.25 格，若模型边缘被裁切，后续再调整实体尺寸和渲染边界。

## 项目结构

- `src/main/java`：模组入口、实体注册、GeckoLib 模型与渲染器。
- `src/main/resources/assets/seraphim/geo/entity`：静态实体几何。
- `src/main/resources/assets/seraphim/textures/entity`：模型贴图。
- `src/main/resources/assets/seraphim/animations/entity`：空动画资源占位。

## 验证状态

此交付已进行 JSON 语法、骨骼父级、贴图尺寸和资源路径检查。当前执行环境没有安装 Gradle，且无法从此处完成联网 Gradle 构建，所以**尚未声称 JAR 已成功编译或在 Minecraft 中实测**。
