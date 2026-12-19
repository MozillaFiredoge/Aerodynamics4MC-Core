package windtest;

import com.aerodynamics4mc.api.A4mcId;
import com.aerodynamics4mc.api.AeroAtmosphereApi;
import com.aerodynamics4mc.api.AeroBackgroundWindSample;
import com.simibubi.create.content.redstone.link.controller.LinkedControllerItem;
import com.simibubi.create.content.redstone.link.controller.LinkedControllerServerHandler;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.joml.Vector3d;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

/** Drive the saved controller through Create. Only the fake player's position follows the vehicle. */
abstract class AirshipFlight {
    static final BlockPos RECEIVER = new BlockPos(-27, 85, 66);
    ServerLevel level;
    FakePlayer pilot;
    private ItemStack control;
    private ItemStack cargo;
    private AutoCloseable provider;
    volatile float east, south;

    AirshipFlight() {
        if (!Boolean.getBoolean("a4mc.windtest")) return;
        NeoForge.EVENT_BUS.addListener(this::start);
        NeoForge.EVENT_BUS.addListener(this::tick);
        NeoForge.EVENT_BUS.addListener(this::stop);
    }

    private void start(ServerStartedEvent e) {
        level = e.getServer().overworld();
        pilot = FakePlayerFactory.getMinecraft(level);
        pilot.setPos(27.5, 85, 66.5);
        if (!level.players().contains(pilot)) level.players().add(pilot);
        try {
            var data = NbtIo.readCompressed(Path.of("flight.dat"), NbtAccounter.unlimitedHeap());
            var items = data.getCompound("Data").getCompound("Player").getList("Inventory", Tag.TAG_COMPOUND);
            for (int i = 0; i < items.size(); i++) {
                var tag = items.getCompound(i);
                var stack = ItemStack.parseOptional(level.registryAccess(), tag);
                if (tag.getByte("Slot") == 1) control = stack;
                if (tag.getByte("Slot") == 3) cargo = stack;
            }
        } catch (IOException ex) {
            throw new AssertionError("Unable to read the flight inventory", ex);
        }
        check(control != null && control.getItem() instanceof LinkedControllerItem, "Missing controller");
        check(cargo != null && cargo.is(Items.COPPER_INGOT) && cargo.getCount() == 8, "Missing copper");
    }

    private void stop(ServerStoppingEvent e) {
        level.players().remove(pilot);
        try {
            if (provider != null) provider.close();
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    final void run(String command) {
        var server = level.getServer();
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command);
    }

    final void input(boolean... down) {
        for (int i = 0; i < 6; i++) {
            var frequency = LinkedControllerItem.toFrequency(control, i);
            LinkedControllerServerHandler.receivePressed(level, pilot.blockPosition(), pilot.getUUID(),
                    List.of(frequency), i < down.length && down[i]);
        }
    }

    final ServerSubLevel craft() {
        var all = SubLevelContainer.getContainer(level).getAllSubLevels();
        check(all.size() == 1, "Expected one airship, found " + all.size());
        var ship = all.getFirst();
        var p = ship.logicalPose().position();
        pilot.setPos(p.x(), p.y()+1, p.z());
        check(ship.logicalPose().transformNormal(new Vector3d(0, 1, 0), new Vector3d()).y > 0.90, "Excessive tilt");
        return ship;
    }

    final void launch(BlockPos p) {
        var sign = (SignBlockEntity) level.getBlockEntity(p);
        check(sign.isFacingFrontText(pilot) && sign.executeClickCommandsIfPresent(pilot, level, p, true),
                "Launch sign did not fire");
        run("sable forceload add @e");
    }

    final void deliver() {
        deliver(RECEIVER);
    }

    final void deliver(BlockPos target) {
        var receiver = (Container) level.getBlockEntity(target);
        check(receiver.isEmpty(), "Barrel already full");
        receiver.setItem(0, cargo.split(8));
        receiver.setChanged();
    }

    final void beginTrials() {
        input();
        run("sable remove @e");
        provider = AeroAtmosphereApi.registerBackgroundWindProvider(A4mcId.of("minecraft", "overworld"),
                (w, x, z) -> AeroBackgroundWindSample.available(east, south));
    }

    abstract void tick(ServerTickEvent.Post e);

    static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
}
