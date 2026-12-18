package com.aerodynamics4mc.client;

import com.aerodynamics4mc.runtime.TunnelExperiment;
import com.aerodynamics4mc.runtime.TunnelGrid;
import com.aerodynamics4mc.runtime.TunnelWorker;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
//? >=1.21.11 {
import net.minecraft.util.Util;
//?} <1.21.11 {
/*import net.minecraft.Util;
*///?}

import java.lang.ref.WeakReference;
import java.nio.file.Files;
import java.nio.file.Path;

/** Local Brigadier commands only. Neither endpoints nor results travel through the server. */
public final class WindLabCommands {
    private static WeakReference<ClientLevel> selectionWorld = new WeakReference<>(null);
    private static BlockPos first, second;
    private static TunnelExperiment.Result baseline, latest;
    private static Thread job;
    private static int completed;

    private WindLabCommands() {}

    public static <S> void register(CommandDispatcher<S> dispatcher) {
        var root = LiteralArgumentBuilder.<S>literal("aero_lab").executes(ctx -> status());
        root.then(LiteralArgumentBuilder.<S>literal("status").executes(ctx -> status()));
        for (String mark : new String[]{"first", "second"}) {
            root.then(LiteralArgumentBuilder.<S>literal(mark)
                    .executes(ctx -> mark(mark.equals("first"), false))
                    .then(LiteralArgumentBuilder.<S>literal("here").executes(ctx -> mark(mark.equals("first"), true))));
        }
        var run = LiteralArgumentBuilder.<S>literal("run").executes(ctx -> start(null, false));
        for (String direction : new String[]{"east", "south", "west", "north"}) {
            run.then(LiteralArgumentBuilder.<S>literal(direction).executes(ctx -> start(direction, false)));
        }
        root.then(run);
        root.then(LiteralArgumentBuilder.<S>literal("compare").executes(ctx -> start(null, true)));
        root.then(LiteralArgumentBuilder.<S>literal("cancel").executes(ctx -> {
            if (job == null) return status();
            job.interrupt();
            return tell("Cancelling…", "正在取消…");
        }));
        root.then(LiteralArgumentBuilder.<S>literal("open").executes(ctx -> {
            if (latest == null || !Files.isRegularFile(latest.viewer())) return status();
            Util.getPlatform().openPath(latest.viewer());
            return 1;
        }));
        dispatcher.register(root);
    }

    private static int tell(String en, String zh) {
        Minecraft game = Minecraft.getInstance();
        if (game.player != null) {
            boolean chinese = game.getLanguageManager().getSelected().startsWith("zh");
            game.player.displayClientMessage(Component.literal("§bWind Lab §8/ §r" + (chinese ? zh : en)), false);
        }
        return 1;
    }

    private static int status() {
        if (job != null) {
            String progress = completed + "/" + TunnelWorker.FRAMES + "  ·  /aero_lab cancel";
            return tell("Running " + progress, "计算中 " + progress);
        }
        return tell("Aim at opposite corners. /aero_lab first → second → run → open. Edit and compare.",
                "瞄准两个对角方块。/aero_lab first → second → run → open，改造后用 compare 对照。");
    }

    private static int mark(boolean start, boolean here) {
        Minecraft game = Minecraft.getInstance();
        if (job != null || game.player == null || game.level == null) return status();
        BlockPos pos;
        if (here) pos = game.player.blockPosition();
        else if (game.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) {
            pos = hit.getBlockPos();
        } else return tell("Look at a block or add here.", "请瞄准一个方块，或加 here 选择脚下位置。");
        if (selectionWorld.get() != game.level) {
            selectionWorld = new WeakReference<>(game.level);
            first = second = null;
        }
        baseline = null;
        if (start) first = pos.immutable();
        else second = pos.immutable();
        String suffix = "  " + pos.toShortString();
        return tell((start ? "First" : "Second") + suffix, (start ? "第一角" : "第二角") + suffix);
    }

    private static int start(String direction, boolean compare) {
        Minecraft game = Minecraft.getInstance();
        ClientLevel world = game.level;
        if (job != null || world == null || game.player == null || selectionWorld.get() != world
                || first == null || second == null) return status();
        if (compare && baseline == null) return tell("Run a baseline first.", "请先用 run 建立基准。");
        if (compare) direction = baseline.direction();
        else if (direction == null) direction = game.player.getDirection().getName();
        int minX = Math.min(first.getX(), second.getX());
        int minY = Math.min(first.getY(), second.getY());
        int minZ = Math.min(first.getZ(), second.getZ());
        int width = Math.abs(first.getX() - second.getX()) + 1;
        int height = Math.abs(first.getY() - second.getY()) + 1;
        int depth = Math.abs(first.getZ() - second.getZ()) + 1;
        if (Math.max(width, Math.max(height, depth)) > 32) {
            return tell("Select up to 32 blocks on each axis.", "选区长、宽、高各不能超过 32 格。");
        }
        TunnelGrid grid = new TunnelGrid(width, height, depth, direction);
        // Capture once on the game thread. Only a fixed-size byte array goes to the worker.
        for (BlockPos p : BlockPos.betweenClosed(first, second)) {
            if (!world.hasChunkAt(p) || world.isOutsideBuildHeight(p)) {
                return tell("Move closer. Part of the selection is unavailable.", "部分选区未加载或越界，请靠近后重试。");
            }
            var state = world.getBlockState(p);
            if (state.isAir()) continue;
            int x = p.getX() - minX, y = p.getY() - minY, z = p.getZ() - minZ;
            state.getCollisionShape(world, p).forAllBoxes((a,b,c,d,e,f) ->
                    grid.fill(x+a, y+b, z+c, x+d, y+e, z+f));
        }
        if (grid.isEmpty()) return tell("No solid blocks found.", "没有找到带碰撞体积的方块。");
        Path root = game.gameDirectory.toPath().resolve("aerodynamics4mc/wind-lab");
        TunnelExperiment.Result reference = compare ? baseline : null;
        completed = 0;
        job = new Thread(() -> calculate(game, root, grid, reference), "A4MC offline wind tunnel");
        job.setDaemon(true);
        job.start();
        String info = "  " + width + "×" + height + "×" + depth + "  → " + direction + "  ·  /aero_lab status";
        return tell("Solving" + info, "正在计算" + info);
    }

    private static void calculate(Minecraft game, Path root, TunnelGrid grid, TunnelExperiment.Result reference) {
        Thread owner = Thread.currentThread();
        try {
            var result = TunnelExperiment.run(root, grid.solid, grid.scale, grid.direction, reference,
                    frame -> game.execute(() -> { if (job == owner) completed = frame; }));
            game.execute(() -> {
                if (job != owner) return;
                job = null;
                if (reference == null) baseline = result;
                latest = result;
                tell("Ready · /aero_lab open", "计算完毕 · /aero_lab open 打开回放");
            });
        } catch (Exception ex) {
            boolean cancelled = ex instanceof InterruptedException || owner.isInterrupted();
            game.execute(() -> {
                if (job != owner) return;
                job = null;
                if (cancelled) tell("Cancelled.", "已取消。");
                else tell("Failed · " + ex.getMessage(), "计算失败 · " + ex.getMessage());
            });
        }
    }

    public static void disconnect() {
        if (job != null) job.interrupt();
        job = null;
        baseline = latest = null;
        first = second = null;
        selectionWorld.clear();
    }
}
