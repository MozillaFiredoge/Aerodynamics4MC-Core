# Create 与 Create Aeronautics 的风场联动调研

2026-12-19 · Aerodynamics4MC 1.0.0 · Minecraft Java 1.21.1 · NeoForge

[1.1 试玩存档和实测结果](create-wind-zh.md) · 下文保留 1.0 的联动前基线。

**建议先让一艘没有发动机的小艇靠风离岸。** 玩家在码头丢一根羽毛，松开小艇，船就顺着羽毛飘走的方向慢慢移动。转动一面现成的对称风帆，船速跟着变。回港时，岸上两组鼓风机可以把它送进泊位。这是原型目标，下面先说明今天装上模组实际能玩到什么。

## 第一次玩时，先认这几样东西

| 玩家会遇到的东西 | 现有玩法 | 与风的关系 |
| --- | --- | --- |
| Create 鼓风机 | 给背面的轴输入转速，转向决定吹或吸。搭配水、火、熔岩能批量加工物品 | [Create 的气流](https://github.com/Creators-of-Create/Create/blob/mc1.21.1-6.0.10/src/main/java/com/simibubi/create/content/kinetics/fan/AirCurrent.java#L69-L178)负责实体和加工。转速会影响风程，加工耗时有自己的规则 |
| Create 风车轴承 | 组装带风帆的结构，给工厂供旋转动力 | [输出根据帆数和配置计算](https://github.com/Creators-of-Create/Create/blob/mc1.21.1-6.0.10/src/main/java/com/simibubi/create/content/contraptions/bearing/WindmillBearingBlockEntity.java#L66-L74)。把它直接改成看天供电，会影响已有工厂 |
| Simulated 物理组装器 | 用强力胶或蜂蜜胶选中一组方块，再拉下[组装器](https://github.com/Creators-of-Aeronautics/Simulated-Project/blob/1080f2a98658bd4444586c5b8fd2d7776eadb4ab/simulated/common/src/main/java/dev/simulated_team/simulated/ponder/scenes/PhysicsAssemblerScenes.java)的拉杆 | [Sable](https://modrinth.com/mod/sable) 让这一组方块作为能受力、能旋转、仍可交互的整体运动。普通建筑、轨道列车和固定轴承上的机构有各自的运动约束 |
| 普通风帆 / 对称风帆 | [游戏内教学](https://github.com/Creators-of-Aeronautics/Simulated-Project/blob/1080f2a98658bd4444586c5b8fd2d7776eadb4ab/simulated/common/src/main/java/dev/simulated_team/simulated/ponder/scenes/SymmetricSailScenes.java#L125-L325)展示了如何用帆做机翼、转向面和稳定面 | 普通帆能产生升力。[对称帆的升力系数为零](https://github.com/Creators-of-Aeronautics/Simulated-Project/blob/1080f2a98658bd4444586c5b8fd2d7776eadb4ab/simulated/common/src/main/java/dev/simulated_team/simulated/content/blocks/symmetric_sail/SymmetricSailBlock.java#L184-L192)，适合观察风压。两种帆在飞机上都已有用途 |
| Aeronautics 浮空水晶、热气球、螺旋桨 | 提供悬浮、浮升、主动推进等不同手段 | [浮空水晶](https://github.com/Creators-of-Aeronautics/Simulated-Project/blob/1080f2a98658bd4444586c5b8fd2d7776eadb4ab/aeronautics/common/src/main/java/dev/eriksonn/aeronautics/content/ponder/scenes/LevititeScenes.java)在低速时抑制运动。只测一艘悬停艇很容易低估气流作用 |

## 实测一 · 同一组方块，风向反转会怎样

用同一种子的新超平坦世界做了两组实验。临时测试模组放入一个 NeoForge 模拟玩家以激活天气，通过 [A4MC 背景风接口](wind-sampling-api.md)分别给出沿 X 轴的 +12 和 −12 m/s 目标。地面读数会随风场演化。放手时，释放点的实测水平平均风 X 分量分别为 **+5.45 和 −5.39 m/s**，40 tick 后为 +4.47 和 −4.47 m/s。正值朝东。

从同一高度释放无动力结构，使用 `/sable info` 记录中心位置。下面是 **40 游戏 tick 后的水平位移**，单位为格。

| 结构 | 风吹向东 | 风吹向西 |
| --- | ---: | ---: |
| 3×3 橡木板墙 | 0.00 | 0.00 |
| 3×3 Simulated 对称风帆，法线沿 X 轴 | 0.00 | 0.00 |
| 3×3 Create 普通风帆，朝东 | +8.39 | +8.39 |
| 1 块 A4MC NACA 0012 机翼，水平放置，朝西 | +2.35 | −1.39 |

**普通帆看起来被吹走了，实际跟着帆面朝向走。** 加做了一次同场对照，向西的风中同时释放两片相反朝向的普通帆，40 tick 后分别移动 +8.39 和 −8.39 格。这个结果和 [Sable 默认计算](https://github.com/ryanhcode/sable/blob/c0e0030d868a19054ac2e839c1900c9090b453fd/common/src/main/java/dev/ryanhcode/sable/api/block/BlockSubLevelLiftProvider.java#L141-L194)一致。它用结构平移和转动求帆面速度，下降也能产生侧向升力。

A4MC 机翼用作验证风场生效的对照。反向来流时，调试信息显示部分攻角超出了已有翼型表的范围。这里比较方向，无法据此比较不同结构的气动效率或推断整架飞机的操控感。

[查看两次释放的全部 40 条位置与风速记录](create-aeronautics-drop.csv)。每隔 10 tick 采样一次，风速取各释放点固定高度，位置取移动结构的中心。表中的 east 和 west 分别表示吹向东和吹向西。两组都是受控风测试，未测自然天气出现概率。

## 实测二 · 鼓风机装在船上，和装在岸上有什么区别

- **装在船上已有推进力。** 三个相同的浮空结构各装一台朝东的创造马达、一台鼓风机和四块浮空水晶。经过 196 个正常游戏 tick，输入 −128、0、+128 RPM 的结构沿 X 分别移动了 +4.52、0.00、−4.52 格。[Sable 已经让鼓风机提供推力](https://github.com/ryanhcode/sable/blob/c0e0030d868a19054ac2e839c1900c9090b453fd/neoforge/src/main/java/dev/ryanhcode/sable/neoforge/mixin/compatibility/create/fans_provide_force/EncasedFanBlockEntityMixin.java#L17-L61)，再给装载它的船加一次推力会重复计算。
- **岸上能吹动物品。** 两条独立石质跑道分别用 128 RPM 的 Create 鼓风机和默认 A4MC 风扇。从 X=3.5 放出的圆石在 28 tick 后分别到了 X=7.72 和 6.63。这里只验证风扇在工作。
- **岸上的风还吹不动受测的帆。** 同时让三片 3×3 对称帆从两面 3×15 风扇墙前方及无风扇的对照区下落。28 tick 后三片的 X 都是 5.50，高度都是 71.28。单台鼓风机对着一块浮空水晶或带对称帆的浮空水晶，也没有测出横移。
- **两种仪器还看不见 Create 的风。** 在单台风扇正前方第 4 格直接读取[风速计](../src/content/java/com/aerodynamics4mc/block/WindMeterItem.java#L199)和[风洞模式探针](../src/content/java/com/aerodynamics4mc/block/WindTurbineProbeBlockEntity.java#L54)共用的 [FanAirflow](../src/main/java/com/aerodynamics4mc/runtime/FanAirflow.java#L41)，A4MC 风扇为 1.70 m/s，Create 鼓风机为 0。[目前只识别自家启用的风扇](../src/content/java/com/aerodynamics4mc/officialcontent/BuiltinAeroContentBootstrap.java#L61)。这里的 0 指局部风扇分量，天气读数独立，未测试客户端界面。

## 联动建议

**第一步，先让现成结构吃到风。** 用一份可选兼容包，拿无动力轻艇做样机。船体有轻微漂移，迎风面积、遮挡和质量决定差异。转帆可以改变速度，进防波堤后风力下降。保留现有飞机起飞和操纵手感，先给强侧风、偏航力矩及飞行操控变化单独的试验开关。不要把所有对称帆当成大船帆，很多人用它做尾翼。

**第二步，让只装 Create 的玩家也能用仪表。** 接入[鼓风机提供的方向](https://github.com/Creators-of-Create/Create/blob/mc1.21.1-6.0.10/src/main/java/com/simibubi/create/content/kinetics/fan/EncasedFanBlockEntity.java#L57-L87)和 [AirCurrent 已算出的有效风程](https://github.com/Creators-of-Create/Create/blob/mc1.21.1-6.0.10/src/main/java/com/simibubi/create/content/kinetics/fan/AirCurrent.java#L69-L178)，在风速计上区分吹、吸和天气风。探针可以驱动红石，给堵料报警、离合器切换或备用风机使用。先把 RPM 到等效风速的换算当作游戏标定。让 Create 继续负责实体、传送带和加工，避免把这股风再送进 A4MC 的物品推送逻辑。现有兼容包硬依赖 Sable、Simulated 和 Aeronautics，单装 Create 的支持需要独立加载。

**第三步，做出靠泊玩法。** 先让固定的两种风扇都能推过路船体。反转鼓风机能把小艇拉回，关掉离合器或封住风道就停止。把移动风源吹别的船、船上风向标、船载仪表区分地面风和相对风留给下一轮。继续保留轻便的 A4MC 红石风扇和风管。

### 实现时优先验证的四件事

1. [现有兼容层](../src/compatCreateAeronautics/java/com/aerodynamics4mc/compat/createaeronautics/AirfoilWingBlock.java#L173)把力施加在 A4MC 的翼型方块上。[相对风采样](../src/compatCreateAeronautics/java/com/aerodynamics4mc/compat/createaeronautics/CreateAeronauticsFlightPolarService.java#L608)可参考。普通结构可用服务器游戏风采样，在世界坐标取暴露面风速，在 [Sable 子步事件](https://github.com/ryanhcode/sable/blob/c0e0030d868a19054ac2e839c1900c9090b453fd/common/src/main/java/dev/ryanhcode/sable/sublevel/system/SubLevelPhysicsSystem.java#L254-L278)里按实际时间步换算为[冲量](https://github.com/ryanhcode/sable/blob/c0e0030d868a19054ac2e839c1900c9090b453fd/common/src/main/java/dev/ryanhcode/sable/api/physics/force/QueuedForceGroup.java#L25-L32)，由 Sable 同步位置。无需实时 OpenCL。
2. 保留原有升阻力，只加环境风导致的增量。零风条件下原作品应保持原轨迹。给船体和帆的贡献去重，跳过已由旧机翼处理的表面，排除本船风扇对本船的再次作用。先测横向合力，再测偏航和侧翻。
3. 只处理已加载的活动结构。缓存局部迎风面，按结构变化更新，采样点有上限。旧的[翼型诊断](../src/compatCreateAeronautics/java/com/aerodynamics4mc/compat/createaeronautics/CreateAeronauticsFlightPolarService.java#L78)会调用[逐格扫描](../src/compatCreateAeronautics/java/com/aerodynamics4mc/compat/createaeronautics/CreateAeronauticsWingScanner.java#L68)，先把诊断改成按需运行，再拿多船测服务器开销。不能照搬到每个物理子步。
4. 回归测试至少覆盖无风、反风、帆转 90°、船进背风处、载具固定和释放、风扇正反转、原厂洗矿、双人同步和旧飞机起飞。第一轮以「同一艘无动力艇，老玩家能靠风向标预测它驶向哪边」为验收点。

### 同类项目

[PMWeather Aeronautics](https://modrinth.com/mod/pmweather-aeronautics-compat) 已有结构受风、轮胎抓地阈值和重复施力保护。[Create Atmospherics](https://www.curseforge.com/minecraft/mc-mods/aeronautics-wind-and-weather) 做了定制帆、收帆和海况。[Twistermill](https://modrinth.com/mod/create-twistermill) 连接天气与 Create 动力系统。[Sable AeroDynamic](https://modrinth.com/project/3F0nO3Lg) 侧重形状与飞行气动。这些是项目页面声明，未同服混装。整合包需要能单独关闭结构受风，防止多个模组叠加同类力。

## 复测环境与边界

- Java 21，NeoForge 21.1.268，本机回环专用服务器。[Create 6.0.10](https://modrinth.com/mod/create/version/UjX6dr61)、[Sable 2.0.6](https://modrinth.com/mod/sable/version/fg9dTRz9)、[Create Aeronautics 1.3.3](https://modrinth.com/mod/create-aeronautics/version/demX2roU) 和 [A4MC 1.0.0](https://modrinth.com/mod/aerodynamics4mc) 的 Core、Content、Compat 共六个发布 JAR，均核对了 Modrinth 的 SHA-512。Simulated、Aeronautics 和 Offroad 已在[整合发行包](https://modrinth.com/mod/create-aeronautics)内。
- Aeronautics 1.3.3 包内元数据要求 NeoForge ≥21.1.247，[本项目开发配置](../stonecutter.properties.toml#L62)当前为 21.1.213。建议先设独立联动测试环境。Modrinth [1.0.0 兼容包的版本元数据](https://api.modrinth.com/v2/version/pCgSWbEY)中依赖列表为空，建议补上 Core 和对应外部依赖，避免玩家漏装。
- 六包直接测试启动、物理回调和船载推进。风速及落体实验增加临时观测模组，调用公开风场接口并使用 `/sable assemble area` 组装。种子 421908，第 160 tick 在 X=5.5、Y=80.5 释放，四组 Z 分别为 0.5、12.5、18.5、24.5。两组方向用独立世界，避免风场转向时的滞后。上述结果限于这些版本和结构，未实测真人驾驶、完整生存装配、多人延迟或大型整合包性能。
