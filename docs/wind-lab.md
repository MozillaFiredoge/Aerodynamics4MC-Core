# Wind Lab · 离线风洞

## 先做一扇窗

1.0.0 的 Windows x86-64 和 Linux x86-64、ARM64 版本支持 OpenCL。macOS ARM64 版可正常游玩并查看导出的网页回放，无法在本机运行离线风洞。

将匹配游戏版本和加载器的 Core 与 Content 两个 JAR 放进实例的 `mods/`，使用 Java 21。Fabric 另需 Fabric API。风洞在客户端用单独的 Java 进程调用本机 OpenCL。它会和游戏共用硬件资源，使用 CPU 的 OpenCL 驱动可能很慢。已生成的回放可以直接用浏览器打开，无需安装模组。

1. 沿南北方向搭一面宽 8 格、高 6 格、厚 1 格的实心墙。瞄准左下和右上两个方块，分别输入 `/aero_lab first` 和 `/aero_lab second`。两个端点都会包含在内。要把空气选为端点，可以站在那个位置，加上 `here`，例如 `/aero_lab first here`。
2. 输入 `/aero_lab run east`，让气流向东吹。也可用 `west`、`north`、`south`，省略时按人物面朝的水平方向吹。用 `/aero_lab status` 看进度，`/aero_lab cancel` 取消计算。
3. 等 A 完成后，在墙中心拆掉 2×2 格。**保留原来的两个角**，输入 `/aero_lab compare`。B 沿用 A 的风向、选区和比例。可以多次修改并与 A 比较。重新选点会清除基准，重新完成 `run` 会替换基准。
4. 等待完成提示，输入 `/aero_lab open`。在任一侧的切片上拖动探针，两边会一起移动。观察窗后约一格处的「沿风向」读数，负值表示回流。大字和曲线显示速率，B − A 表示速率之差。导出的 CSV 还包含沿风向、向上、向右三个有符号的速度分量。

拖动三维视图旋转，滚轮缩放。Q 滑杆决定显示哪些旋转占优的区域，表面颜色代表风速。平面流线表示该帧速度在切片上的投影。斜线区用于出口阻尼，尽量在它前面取样。用新版浏览器打开，三维视图需要 WebGL 2。

## 把建筑放进风洞

选区每边最多 32 格，所有区块都要已加载。只采集选区内的静态方块碰撞箱。想看地面的影响，就把地面也选进去。选区越紧凑，单个方块分到的网格越多。细翼、栏杆、缝隙可能被加厚或合并。不会采集移动实体、旋转的桨叶、风扇推力或热源，也不会把计算结果写回世界。

入口固定为 10 m/s，网格为 128×64×64，每格每边用 1 到 4 个网格单元。每 160 步保存一次，共 24 帧，从启动阶段开始记录。小风洞的边界、分辨率和数值耗散都影响结果。适合观察回流、射流和尾迹的变化，不能据此给飞机评定升阻力或预测能否起飞。

在实例目录的 `aerodynamics4mc/wind-lab/run-*/` 下，`wind.html` 内嵌了本次回放需要的全部数据，双击即可重看。保留 `solid.bin`、`flow.gz` 和 `log.txt` 便于复查。离开世界会取消未完成的任务并清空当前选区。已完成的文件会一直保留，建议定期归档或清理。计算失败时先查看 `log.txt` 中的设备和驱动信息。

## Try the window experiment

OpenCL is enabled on Windows x86-64 and Linux x86-64/ARM64. The macOS ARM64 build supports regular gameplay and viewing exported replays, but cannot run the offline solver.

Install matching Core and Content JARs in `mods/` for your loader and Minecraft version with Java 21. Fabric also needs Fabric API. The client runs the solver in a separate process using local OpenCL. The solver shares hardware with your game. CPU OpenCL can be slow. An exported replay opens in a recent browser on its own.

1. Build a solid wall eight blocks north to south, six high and one thick. Aim at diagonally opposite corner blocks and use `/aero_lab first` and `/aero_lab second`. Both are included. Append `here` to mark the block at your feet, even in air.
2. Use `/aero_lab run east` to blow **towards** the east. Other options are `west`, `north`, `south` or your current facing if omitted. Use `/aero_lab status` to check progress and `/aero_lab cancel` to stop.
3. When A finishes, cut a 2×2 window in the middle. Keep both marks and use `/aero_lab compare`. Each comparison reuses A's direction and scale. Marking a corner clears A. Completing another `run` replaces it.
4. When B finishes, use `/aero_lab open`. Drag the shared probe about one block behind the opening. Negative streamwise velocity means reverse flow. The chart and B − A use speed magnitude. The CSV includes signed velocity components along the wind, up and to the right.

Drag to orbit and scroll to zoom. Change the Q threshold to reveal rotation-dominated regions coloured by speed. The 3D view needs WebGL 2. Slice streamlines follow the in-plane velocity at one instant. Avoid the hatched outlet damping zone when sampling.

## Scope and storage

Select up to 32 loaded blocks per axis. Only static block collision boxes in the selection are captured. Include the ground if needed. A tighter selection can give finer detail. Thin wings and narrow gaps may merge. Moving entities, rotors, fan forces and heat sources are excluded. Results stay local and do not affect the world.

The inlet is 10 m/s on a 128×64×64 grid with 1–4 cells per block along each axis. The 24 snapshots are spaced 160 steps apart and include startup. Finite boundaries, coarse geometry and numerical dissipation limit the results to qualitative comparisons of wakes, jets and recirculation. Do not infer aircraft lift, drag or takeoff performance.

Find completed runs under `aerodynamics4mc/wind-lab/run-*/` in the instance directory. Open the self-contained `wind.html` to replay a run. Keep `solid.bin`, `flow.gz` and `log.txt` for inspection. Check the log for device and driver errors. Leaving the world cancels active work and clears the selection. Completed runs stay on disk until you archive or remove them.
