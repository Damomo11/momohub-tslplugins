# MomoHub Plugins

Optional server plugins for [MomoHub](https://github.com/Damomo11/momohub) 0.2.0 or later.

Add `Damomo11/momohub-tslplugins` in the plugin sources tab, then install a plugin from Discover while connected to its server.

## 容器寻物 · Loot Tracker

需要 MomoHub 0.3.10 或更新版本，以及允许通过 Servux 读取容器内容的服务器。支持 Minecraft 1.21.11 和 26.1–26.3。

1. 从 MomoHub 的「插件 → 发现」安装「容器寻物」，重启游戏后进入服务器，在「已安装」中启用。
2. 点击「配置」或输入 `/loottracker`。在「物品」和「容器」页分别多选，左侧添加，右侧移除。可按名称、ID 或分类查找。点击「保存」后对当前服务器生效。
3. 默认在水平 192 格内的已加载区块中查找箱子和木桶，目标为任意等级的迅捷潜行附魔书和唱片残片。命中时显示青色轮廓与物品图标。同一物品 ID 仅显示一次，超过四种时显示额外种数。可以在 MomoHub 中绑定插件开关快捷键。

「自定义物品」支持物品 ID、精确显示名或两者同时匹配。例如填入 `minecraft:paper` 和 `兑换券`，即可只找名为「兑换券」的纸。移出已选列表后，可在「自定义」分类里删除规则。未注册的物品 ID 可按原始 ID 匹配，缺少客户端模型时使用纸张图标。

插件只读取服务器返回的直接物品栏，不会自动开箱。未生成战利品的箱子可能只返回战利品表，生成实际物品后才可识别。大箱子按两半分别查询。服务器未提供 Servux 数据时不会显示推测结果。

构建时在 MomoHub 项目根目录运行 `./gradlew -p momohub-plugins/tracker-addon :test :catalog`。独立检出插件仓库时，在 `tracker-addon` 使用 Java 25 和 Gradle 9.8，传入 `-PmomoHubJar=<MomoHub 通用 JAR 的绝对路径>`。`:catalog` 生成仓库根目录的 `loot-tracker.jar` 并更新 `catalog.json`。

## TSL Atlas

Find nearby structures and biomes, bookmark locations, and follow custom routes with 1–256 stops. Biome locations represent 64-block grid cells.

[TSL map data](https://map.zenoxs.cn/api/v1/ext/tsldatapack/manifest.json) · December 19, 2026

## Quick Creeper Portal Cleanup

Requires MomoHub 0.2.5 or later. Install or update the add-on from MomoHub, restart Minecraft, and enable it from the installed list.

1. Light the Nether portal.
2. Hold the middle mouse button and sweep across the obsidian you want to mark. Start on a marked block to erase instead.
3. Detonate the creeper. Once the portal blocks disappear, marked obsidian is mined within reach.

The settings let you adjust the range or enable single-hit mode. Put the pickaxe you want to use first in your hotbar.

Created by Damomo1.
