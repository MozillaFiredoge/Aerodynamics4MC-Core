# 在生存模式里用上风

在海边丢下一根羽毛，再丢一枚铜锭。等它们落地，站到一堵实心墙的背风面再试一次。把羽毛捡回来，就能解锁风向标配方。

[GitHub 发布页](https://github.com/MozillaFiredoge/Aerodynamics4MC-Core/releases) · [Modrinth](https://modrinth.com/mod/aerodynamics4mc/versions) · [1.0 基础玩法](https://raw.githubusercontent.com/MozillaFiredoge/Aerodynamics4MC-Core/main/docs/media/aerodynamics4mc-1.0-en.mp4) · [1.1 风场与飞艇](https://raw.githubusercontent.com/MozillaFiredoge/Aerodynamics4MC-Core/main/docs/media/aerodynamics4mc-1.1-en.mp4) · [生存配方与搭建图解（英文）](../FIELD-GUIDE.md#survival-recipes)

## 安装

**想直接玩迎风湾风场或飞艇？** 从 [GitHub 发布页](https://github.com/MozillaFiredoge/Aerodynamics4MC-Core/releases) 选 `Windward-Cove-1.1.0-Create.mrpack`（三张风场图）或 `Windward-Cove-1.1.0-Aeronautics.mrpack`（含风场在内的全部十张联动图）。用支持导入 `.mrpack` 的启动器新建实例，启动器会装好所需模组。进入「单人游戏」选地图即可。

**想在自己的世界里玩？** 使用 Java 21。按下表选择标准包，把里面的 **Core 主包** 和 **Content 玩法包** 两个 JAR 解压到实例的 `mods/`。Fabric 还要另装 Fabric API。用启动器单独安装时，如果只装了主包，记得补上同版本的玩法包。联机时服务器和每位玩家都要装同一组文件。

| 游戏版本 | 加载器 | GitHub 标准包 |
| --- | --- | --- |
| 1.21.1 | NeoForge | `Aerodynamics4MC-1.1.0-neoforge-1.21.1.zip` |
| 1.21.11 | NeoForge | `Aerodynamics4MC-1.1.0-neoforge-1.21.11.zip` |
| 1.21.11 | Fabric | `Aerodynamics4MC-1.1.0-fabric-1.21.11.zip` |

升级前备份整个存档，包括 `aerodynamics4mc/weather/`。移出旧版 A4MC 文件，同时更新主包、玩法包和你在用的联动包。帆船、驾驶舱风仪、风扇和天气都可以独立于 Create 使用。

**从 1.0 升级的玩家请留意天气。** 1.1.0 默认开启自然天气。新世界和旧存档里从未指定天气模式的维度都会采用新默认值。之前明确选过的 `classic`、`observe` 或 `natural` 会保留。无需重新生成地形。想继续用经典天气，管理员可在对应维度运行 `/aero weather classic`。

## 从演示里挑一件事亲手试试

单独下载地图时，把存档 ZIP 解压到 `saves/`，确认目录结构是 `saves/世界名/level.dat`。想回到开场时刻，重新解压到另一个文件夹即可。

### 风场与飞艇 · 仅限 NeoForge 1.21.1

手动安装时，风场需要在 Core 和 Content 之外加装 **Create 6.0.10**。飞艇还需要 **Sable 2.0.6、Create Aeronautics 1.3.3 整合包和 A4MC 1.1.0 联动包**。详见[安装清单和十张地图](create-wind-zh.md#安装)。

| 试玩存档 | 先做什么 |
| --- | --- |
| [错列风场](../examples/windward-cove/Windward-Cove-Wake.zip) | 空手右键启动后排青、绿两台风车，再启动海上的橙色风车。哪一排灯变短了？蹲下拿风速计右键青色轴承，沿白线去空轴承复测。 |
| [停风不停工](../examples/windward-cove/Windward-Cove-Reserve.zip) | 启动两台风车，等橙色线的储量灯亮到一半。沿橙线下楼，空手右键铜阀门手轮外圈关闸。看风车停下后哪条线还在粉碎粗铜。 |
| [顺风货运](../examples/windward-cove/Windward-Cove-Cruise.zip) | 空手右键放飞牌，用第 3 格风速计点左边的风仪。顺风时打开船尾拉杆，再拿第 2 格遥控器对空右键，按 W 去绿门交货。进港前收帆，用 S 倒飞回家。[完整航线](create-wind-zh.md#顺风货运) |

### 基础玩法 · 三种安装组合都可玩

下面的存档用 1.21.1 格式制作。进入 1.21.11 前请单独复制一份。

| 试玩存档 | 先做什么 |
| --- | --- |
| [风扇工坊](../examples/windward-cove/Windward-Cove-Workshop.zip) | 开主风扇，按一次发货按钮。看金锭落进蓝线末端的漏斗。拉下侧风扇拉杆再发一件，这次看橙线。 |
| [海边温室](../examples/windward-cove/Windward-Cove-Greenhouse.zip) | 顺着绿地毯找到温室。等室温升到 27°C，看窗户自动打开。旁边的橙色温室需要你亲手通风。 |
| [借风取信 · 东渡](../examples/round-trip/Sail-Eastbound.zip) | 打开气象图，点金点右边一格。看完去程和回程，再从红旗出航，去青旗旁的木桶取纸，带回红旗。 |
| [听雨](../examples/windward-cove/Windward-Cove-Rain-on-the-Bay.zip) | 朝灯塔走几步，等栈桥的警钟响。雨落到脚边时，退回铜屋檐下听一听。打开天气和环境音量，关闭光影包可以看到完整雨幕。 |
| [海崖飞场](../examples/windward-cove/Windward-Cove-Flight.zip) | 副手拿风速计，沿黄线起跳，展开鞘翅穿过彩门。再空着副手飞一次，比一比落点。 |

**开船时**，轻点 W 升帆，松手让船自动调帆，A / D 掌舵。正顶风时可以走之字，风弱时按住 W 划桨。气象图的虚线标出弱风段，去程和回程都按此刻的风计算。取到信后记得再看一眼。

## 在自己的世界里

新世界刚开始可能风平浪静。等地表升温，再去海岸和山坡测风。陆地和水面受热、冷却的速度不同，白天吹向岸边的风，夜间可能转向外海。用气象图选航线，到现场再用风速计检查树木和建筑挡掉了多少风。

管理员可用 `/aero weather` 查看当前维度的模式。用 `/aero weather observe` 可以保留经典天气，同时在后台试算自然天气。用 `/aero weather natural` 切回自然天气。切换后等下一轮刷新再测。

**用风点亮红石灯。** 给[驾驶舱风仪](create-wind-zh.md#借风驾驶舱)的四个侧面各贴一盏灯。风往哪边吹，对应的灯就会亮。想测风速，接一个比较器。也可以用织布机给橙色旗帜加一道白色横条纹，竖在栅栏顶上当风向袋。

**搭一座小风洞。** 让风扇水平吹，在前方第四个空气格下做记号。用风速计点地面，再用 16 块整流罩围住第一、第二个空气格，搭出两个中心留空的 3×3 方环。回到原来的点再测一次。示例中，风扇读数从 1.70 m/s 升到了 2.58 m/s。

如果想看自己搭的建筑、汽车或飞机周围的气流，可以试试[离线风洞 Wind Lab](wind-lab.md)。选取一面墙，先算一次，在中间开个窗，再用 `/aero_lab compare` 算一次。把探针放在窗后，看看气流有没有反向。这个实验需要本机支持 OpenCL，普通生存玩法可以独立运行。

[迎风湾全部试玩](../examples/windward-cove/README.md) · [两条往返航线与操作](../examples/round-trip/README.md) · [天气如何利用已有地图](thermal-weather.md) · [返回首页](../README.md)
