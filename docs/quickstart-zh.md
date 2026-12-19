# 在生存模式里用上风

在海边丢下一根羽毛，再丢一枚铜锭。等它们落地，站到一堵实心墙的背风面再试一次。把羽毛捡回来，就能解锁风向标配方。

[下载 1.0.0](https://github.com/MozillaFiredoge/Aerodynamics4MC-Core/releases/tag/1.0.0) · [Modrinth](https://modrinth.com/mod/aerodynamics4mc/versions) · [1.0 实机演示](media/aerodynamics4mc-1.0-en.mp4) · [完整配方与搭建图解（英文）](../FIELD-GUIDE.md#survival-recipes)

## 安装

使用 Java 21。从同一版本页下载 **Core 主包** `aerodynamics4mc-…jar` 和 **Content 玩法包** `aerodynamics4mc-content-…jar`，放进实例的 `mods/`。如果启动器只装了主包，记得补上玩法包。联机时服务器和每位玩家都要装同一组文件。

| 游戏版本 | 加载器 | 需要安装 |
| --- | --- | --- |
| 1.21.1 | NeoForge | Core、Content |
| 1.21.11 | NeoForge | Core、Content |
| 1.21.11 | Fabric | Fabric API、Core、Content |

升级前备份整个存档，包括 `aerodynamics4mc/weather/`。移出旧包，同时换上两个新包。普通游玩用不到源码包、Javadoc 或额外的联动包。

## 从演示里挑一件事亲手试试

把存档解压到 `saves/`，确认目录结构是 `saves/世界名/level.dat`。存档使用 1.21.1 格式，用 1.21.11 打开时请用单独的副本。想回到演示开始的时刻，重新解压一份即可。

| 试玩存档 | 先做什么 |
| --- | --- |
| [风扇工坊](../examples/windward-cove/Windward-Cove-Workshop.zip) | 开主风扇，按一次发货按钮。看金锭落进蓝线末端的漏斗。拉下侧风扇拉杆再发一件，这次看橙线。 |
| [海边温室](../examples/windward-cove/Windward-Cove-Greenhouse.zip) | 顺着绿地毯找到温室。等室温升到 27°C，看窗户自动打开。旁边的橙色温室需要你亲手通风。 |
| [借风取信 · 东渡](../examples/round-trip/Sail-Eastbound.zip) | 打开气象图，点金点右边一格。看完去程和回程，再从红旗出航，去青旗旁的木桶取纸，带回红旗。 |
| [听雨](../examples/windward-cove/Windward-Cove-Rain-on-the-Bay.zip) | 朝灯塔走几步，等栈桥的警钟响。雨落到脚边时，退回铜屋檐下听一听。打开天气和环境音量，关闭光影包可以看到完整雨幕。 |
| [海崖飞场](../examples/windward-cove/Windward-Cove-Flight.zip) | 副手拿风速计，沿黄线起跳，展开鞘翅穿过彩门。再空着副手飞一次，比一比落点。 |

**开船时**，轻点 W 升帆，松手让船自动调帆，A / D 掌舵。正顶风时可以走之字，风弱时按住 W 划桨。气象图的虚线标出弱风段，去程和回程都按此刻的风计算。取到信后记得再看一眼。

## 在自己的世界里

从 1.1 起，新世界和旧存档中没有指定天气模式的维度都默认使用自然天气。陆地和水面受热的差异会影响风雨，原有种子、地形和建筑都能沿用。升级时会保留每个维度已保存的选择。

管理员可以用 `/aero weather` 查看当前模式，用 `/aero weather classic` 选择经典天气，用 `/aero weather observe` 在经典天气下同时试算自然天气。用 `/aero weather natural` 恢复自然天气。1.0.0 默认使用经典天气，也可以用这条指令开启自然天气。

想要一处随时能测的气流，可以先做一座小风洞。让风扇水平吹，在前方第四个空气格下做记号。用风速计点地面，再用 16 块风道围住第一、第二个空气格，搭出两个中心留空的 3×3 方环。回到原来的点再测一次。示例中，风扇读数从 1.70 m/s 升到了 2.58 m/s。

如果想看自己搭的建筑、汽车或飞机周围的气流，可以试试[离线风洞 Wind Lab](wind-lab.md)。选取一面墙，先算一次，在中间开个窗，再用 `/aero_lab compare` 算一次。把探针放在窗后，看看气流有没有反向。这个实验需要本机支持 OpenCL，普通生存玩法可以独立运行。

[迎风湾全部试玩](../examples/windward-cove/README.md) · [两条往返航线与操作](../examples/round-trip/README.md) · [天气如何利用已有地图](thermal-weather.md) · [返回首页](../README.md)
