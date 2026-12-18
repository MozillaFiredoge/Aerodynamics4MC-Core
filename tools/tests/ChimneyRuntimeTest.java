package com.aerodynamics4mc.runtime;

import com.aerodynamics4mc.block.ChimneyDraft;
import com.aerodynamics4mc.block.WindTurbineProbeBlock;
import com.aerodynamics4mc.block.WindTurbineProbeBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** The game clock is paused in this fixture, tick the real vanilla campfire and cargo explicitly. */
public final class ChimneyRuntimeTest {
    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }

    public static void run(ServerLevel world) {
        var fire = WindTunnelRuntimeTest.fixture(world,7,180,7);
        var inlet = fire.west().above();
        var stone = Blocks.STONE_BRICKS.defaultBlockState();
        var camp = Blocks.CAMPFIRE.defaultBlockState().setValue(BlockStateProperties.LIT,true);
        world.setBlockAndUpdate(fire.below(),stone);
        world.setBlockAndUpdate(fire,camp);
        check(ChimneyDraft.sample(world,fire.above()).height()==0,"Open fire became a stack");
        var block = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("aerodynamics4mc","wind_turbine_probe"));
        world.setBlockAndUpdate(fire.west(),block.defaultBlockState().setValue(WindTurbineProbeBlock.TUNNEL_MODE,true));
        var probe = (WindTurbineProbeBlockEntity) world.getBlockEntity(fire.west());
        final int height = 12;
        double shortSpeed = 0;
        for (int y=1;y<=height;y++) {
            for (var side : Direction.Plane.HORIZONTAL) {
                if (y==1 && side==Direction.WEST) continue;
                world.setBlockAndUpdate(fire.above(y).relative(side),side==Direction.NORTH?Blocks.GLASS.defaultBlockState():stone);
            }
            if (y==3) shortSpeed=ChimneyDraft.sample(world,inlet).velocity().x;
        }
        var player = new WindTunnelRuntimeTest.TestPlayer(world);
        player.setPos(inlet.getX()-1,fire.getY(),inlet.getZ()+.5);
        var meter = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("aerodynamics4mc","wind_meter")));
        WindTunnelRuntimeTest.use(world,player,inlet.below(),Direction.UP,meter);
        var goal = world.getServer().getAdvancements().get(ResourceLocation.fromNamespaceAndPath("aerodynamics4mc","wind_tunnel/campfire_draft"));
        check(goal!=null && player.getAdvancements().getOrStartProgress(goal).isDone(),"Missing chimney measurement");
        var fanGoal = world.getServer().getAdvancements().get(ResourceLocation.fromNamespaceAndPath("aerodynamics4mc","wind_tunnel/steady_flow"));
        check(!player.getAdvancements().getOrStartProgress(fanGoal).isDone(),"Chimney awarded fan advancement");
        var high = ChimneyDraft.sample(world,inlet);
        double speed = high.velocity().x;
        check(shortSpeed>0 && shortSpeed<2.5 && speed>2.5 && high.height()==height,"Invalid height response");
        check(ChimneyDraft.sample(world,fire.above(height+1)).velocity().y==speed,"Missing updraft");
        var outlet = fire.above(height + 1);
        check(ChimneyDraft.plumeAt(world, outlet) == speed && ChimneyDraft.plumeAt(world, outlet.above(3)) == speed * .5
                && ChimneyDraft.plumeAt(world, outlet.above(6)) == 0, "Gliding plume did not decay above the outlet");
        check(ChimneyDraft.plumeAt(world, outlet.below()) == 0 && ChimneyDraft.plumeAt(world, outlet.west()) == 0,
                "Lift leaked into or beside the flue");
        check(ChimneyDraft.sample(world,inlet.west()).height()==0,"Draft reached outside mouth");
        probe.sampleNow(world,probe.getBlockState());
        int signal=probe.redstonePower();
        check(signal>0,"Inlet probe missed flow");
        var parcel = new ItemEntity(world,inlet.getX()+.5,inlet.getY()+.1,inlet.getZ()+.5,
                new ItemStack(Items.COPPER_INGOT),0,0,0);
        check(world.addFreshEntity(parcel),"Could not create cargo");
        var ticker = camp.getTicker(world,BlockEntityType.CAMPFIRE);
        for (int tick=0; tick<900 && parcel.isAlive() && parcel.getY()<fire.getY()+height+1; tick++) {
            if ((tick&1)==0) ticker.tick(world,fire,camp,BlockEntityType.CAMPFIRE.getBlockEntity(world,fire));
            parcel.tick();
        }
        check(parcel.isAlive() && parcel.getY()>=fire.getY()+height+1,"Cargo stalled at "+parcel.position());
        parcel.discard();
        for (var obstruction : new BlockPos[]{inlet,inlet.west(),fire.above(6),fire.above(height+1)}) {
            world.setBlockAndUpdate(obstruction,stone);
            check(ChimneyDraft.sample(world,fire.above(2)).height()==0,"Obstructed stack at "+obstruction);
            world.setBlockAndUpdate(obstruction,Blocks.AIR.defaultBlockState());
        }
        var wall=fire.east().above(6);
        world.setBlockAndUpdate(wall,Blocks.AIR.defaultBlockState());
        check(ChimneyDraft.sample(world,inlet).height()==0,"Leaking stack remained sealed");
        world.setBlockAndUpdate(wall,stone);
        world.setBlockAndUpdate(fire,camp.setValue(BlockStateProperties.LIT,false));
        probe.sampleNow(world,probe.getBlockState());
        check(ChimneyDraft.plumeAt(world, outlet) == 0, "Extinguished fire still gave lift");
        check(probe.redstonePower()==0 && ChimneyDraft.sample(world,inlet).height()==0,"Extinguished fire drove air");
        world.setBlockAndUpdate(fire,camp);
        check(ChimneyDraft.sample(world,inlet).velocity().x==speed,"Relighting changed geometry");
        check(NaturalExposure.openness(world,fire.above(5),1,0)==0,"Outside wind crossed chimney wall");
        check(NaturalExposure.openness(world,fire.above(height+2),1,0)==1,"Open sky sheltered");
        System.out.printf(java.util.Locale.ROOT,
                "CHIMNEY_PASS 3m=%.3f 12m=%.3f dT=%.2f signal=%d cargo exit, leak, cap, air intake, relight%n",
                shortSpeed,speed,high.riseK(),signal);
    }
}
