package com.aerodynamics4mc.block;

import com.aerodynamics4mc.ModTemplate;
import com.aerodynamics4mc.api.GameplayWindSample;
import com.aerodynamics4mc.api.SamplePolicy;
import com.aerodynamics4mc.api.minecraft.AeroMinecraftVectors;
import com.aerodynamics4mc.api.minecraft.AeroMinecraftWindApi;
import com.aerodynamics4mc.runtime.AeroServerRuntime;
import com.aerodynamics4mc.runtime.FanAirflow;
import com.aerodynamics4mc.runtime.MovingAir;
import com.aerodynamics4mc.vehicle.AirResponse;
import com.aerodynamics4mc.vehicle.FlightAir;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
//? <1.21.11 {
/*import net.minecraft.world.InteractionResultHolder;
*///?}
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
//? >=1.21.11 {
import net.minecraft.world.item.component.TooltipDisplay;
//?}
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Consumer;

public final class WindMeterItem extends Item {
	private static final Identifier TUNNEL_ADVANCEMENT = Identifier.fromNamespaceAndPath(ModTemplate.MOD_ID, "wind_tunnel/steady_flow");
	private static final Identifier DRAFT_ADVANCEMENT = Identifier.fromNamespaceAndPath(ModTemplate.MOD_ID, "wind_tunnel/campfire_draft");
	private static final Identifier MAIL_ADVANCEMENT = Identifier.fromNamespaceAndPath(ModTemplate.MOD_ID, "wind_tunnel/wind_mail");
	private static final Identifier ROOM_ADVANCEMENT = Identifier.fromNamespaceAndPath(ModTemplate.MOD_ID, "wind_tunnel/room_air");
	private static final Identifier GREENHOUSE_ADVANCEMENT = Identifier.fromNamespaceAndPath(ModTemplate.MOD_ID, "wind_tunnel/greenhouse");
	private static final String GARDEN = "message.aerodynamics4mc.greenhouse.";
	private static final String ROOM = "message.aerodynamics4mc.room_gauge.";
	private static final String CATCHER = "message.aerodynamics4mc.wind_catcher.";
	private static final double CALM_HORIZONTAL_SPEED_MPS = 0.05;
	// Keep the automatic once-a-second report from immediately covering a manual course reading.
	private final Map<Player, Integer> courseUntil = new WeakHashMap<>();
	private static final String[] DIRECTION_KEYS = {
			"north",
			"north_east",
			"east",
			"south_east",
			"south",
			"south_west",
			"west",
			"north_west"
	};

	public WindMeterItem(Properties properties) {
		super(properties);
	}

	@Override
	//? >=1.21.11 {
	public InteractionResult use(Level world, Player user, InteractionHand hand) {
		return readWind(world, user, hand, user.position().add(0.0, 1.2, 0.0));
	}
	//?} <1.21.11 {
	/*public InteractionResultHolder<ItemStack> use(Level world, Player user, InteractionHand hand) {
		return new InteractionResultHolder<>(readWind(world, user, hand, user.position().add(0.0, 1.2, 0.0)), user.getItemInHand(hand));
	}
	*///?}

	@Override
	//? >=1.21.11 {
	public void inventoryTick(ItemStack stack, ServerLevel level, Entity entity, net.minecraft.world.entity.EquipmentSlot slot) {
	//?} else {
	/*public void inventoryTick(ItemStack stack, Level world, Entity entity, int slot, boolean selected) {
		if (!(world instanceof ServerLevel level)) return;
	*///?}
		if (!(entity instanceof ServerPlayer player)) return;
		if (player.getOffhandItem() == stack) {
			FlightAir.tick(level, player);
			return;
		}
		if (player.getMainHandItem() != stack || (level.getGameTime() + player.getId()) % 20 != 0) return;
		if (player.tickCount < courseUntil.getOrDefault(player, 0)) return;
		var frame = MovingAir.at(level, player.getEyePosition(), player);
		if (frame != null) {
			showAboard(player, frame.read(level));
			return;
		}
		var head = BlockPos.containing(player.getEyePosition());
		var room = RoomClimate.recent(level, head);
		if (room != null) {
			roomSummary(player, room);
			return;
		}
		var watch = AeroServerRuntime.stormWatchAt(level, head);
		if (watch == null || watch.signal() == 0) return;
		String key = switch (watch.stage()) {
			case LOCAL -> level.canSeeSky(head) ? "outside" : "sheltered";
			case NEARBY -> "approach";
			default -> "building";
		};
		double amount = switch (watch.stage()) {
			case LOCAL -> watch.rainMmHour();
			case NEARBY -> watch.nearbyMmHour();
			default -> watch.cloudMm();
		};
		player.displayClientMessage(Component.translatable("message.aerodynamics4mc.watch." + key, format(amount))
				.withStyle(watch.signal() == 15 ? ChatFormatting.AQUA : ChatFormatting.GOLD), true);
	}

	@Override
	public InteractionResult useOn(UseOnContext context) {
		Player player = context.getPlayer();
		if (player == null) {
			return InteractionResult.PASS;
		}
		BlockPos clicked = context.getClickedPos();
		var state = context.getLevel().getBlockState(clicked);
		var block = state.getBlock();
		if (block instanceof WindDialBlock && !player.isShiftKeyDown() && context.getLevel() instanceof ServerLevel world) {
			var course = WindDialBlock.course(world, clicked, state);
			if (course != null) {
				player.displayClientMessage(course, true);
				courseUntil.put(player, player.tickCount + 40);
				cooldown(player, context.getHand());
				return InteractionResult.SUCCESS;
			}
		}
		if (block instanceof WindVaneBlock && context.getLevel() instanceof ServerLevel world
				&& world.getBlockEntity(clicked) instanceof WindVaneBlockEntity vane) {
			vane.sampleNow(world, state);
			WindVaneBlock.showWatch(player, vane.watch());
			if (vane.aboard() != null) {
				showAboard(player, vane.aboard());
				cooldown(player, context.getHand());
				return InteractionResult.SUCCESS;
			}
		}
		if (block instanceof RoomGaugeBlock) {
			if (context.getLevel() instanceof ServerLevel world) {
				showRoom(player, RoomClimate.measure(world, RoomGaugeBlock.interior(clicked, state)), true);
				if (player.isShiftKeyDown()) RoomGaugeBlock.showMode(player, state, false);
				cooldown(player, context.getHand());
			}
			return InteractionResult.SUCCESS;
		}
		if (block instanceof DoorBlock || block instanceof TrapDoorBlock || block instanceof FenceGateBlock) {
			if (context.getLevel() instanceof ServerLevel world) {
				var room = RoomClimate.fromOpening(world, clicked);
				if (room == null) {
					player.displayClientMessage(Component.translatable(ROOM + "closed").withStyle(ChatFormatting.GRAY), true);
				} else {
					showRoom(player, room, true);
				}
				cooldown(player, context.getHand());
			}
			return InteractionResult.SUCCESS;
		}
		if (block instanceof WindCatcherBlock) {
			if (context.getLevel() instanceof ServerLevel server) {
				var inspection = WindLine.inspect(server, clicked);
				if (inspection.line() == null) {
					var room = RoomClimate.measure(server, clicked.below());
					if (room != null && room.vent(clicked) != null) {
						showRoom(player, room, true);
						cooldown(player, context.getHand());
						return InteractionResult.SUCCESS;
					}
					player.displayClientMessage(Component.translatable(CATCHER + inspection.problem())
							.withStyle(ChatFormatting.GOLD), true);
					player.displayClientMessage(Component.translatable(CATCHER + "build")
							.withStyle(ChatFormatting.GRAY), false);
					return InteractionResult.SUCCESS;
				}
			}
			return readWind(context.getLevel(), player, context.getHand(), Vec3.atCenterOf(clicked.below()));
		}
		if (block instanceof CampfireBlock) {
			if (context.getLevel() instanceof ServerLevel server && ChimneyDraft.sample(server,clicked.above()).height()==0
					&& RoomClimate.measure(server, clicked.above()) == null) {
				player.displayClientMessage(Component.translatable("message.aerodynamics4mc.wind_meter.build_flue")
						.withStyle(ChatFormatting.GOLD), false);
			}
			return readWind(context.getLevel(),player,context.getHand(),Vec3.atCenterOf(clicked.above()));
		}
		BlockPos point = clicked.relative(context.getClickedFace());
		return readWind(context.getLevel(), player, context.getHand(), Vec3.atCenterOf(point));
	}

	private static void cooldown(Player user, InteractionHand hand) {
		user.getCooldowns().addCooldown(user.getItemInHand(hand), 10);
	}

	private InteractionResult readWind(Level world, Player user, InteractionHand hand, Vec3 samplePos) {
		if (world.isClientSide()) {
			return InteractionResult.SUCCESS;
		}
		if (!(world instanceof ServerLevel serverLevel) || !(user instanceof ServerPlayer serverPlayer)) {
			return InteractionResult.PASS;
		}

		cooldown(user, hand);
		var frame = MovingAir.at(serverLevel, samplePos, serverPlayer);
		if (frame != null) {
			showAboard(serverPlayer, frame.read(serverLevel));
			return InteractionResult.SUCCESS;
		}
		serverLevel.sendParticles(ParticleTypes.END_ROD, samplePos.x, samplePos.y, samplePos.z, 1, 0, 0, 0, 0);
		var line = WindLine.at(serverLevel, BlockPos.containing(samplePos));
		if (line != null) {
			readLine(serverLevel, serverPlayer, line);
			return InteractionResult.SUCCESS;
		}
		var fan = FanAirflow.measure(serverLevel, BlockPos.containing(samplePos));
		GameplayWindSample weather = AeroMinecraftWindApi.sampleGameplay(serverPlayer, samplePos, SamplePolicy.SERVER_COARSE_ONLY);
		var column = AeroServerRuntime.surfaceWeatherAt(serverLevel,BlockPos.containing(samplePos));
		var draft = ChimneyDraft.sample(serverLevel,BlockPos.containing(samplePos));
		if (draft.height() == 0 && !fan.hasFan()) {
			var room = RoomClimate.measure(serverLevel, BlockPos.containing(samplePos));
			if (room != null) {
				showRoom(user, room, true);
				return InteractionResult.SUCCESS;
			}
		}
		if (draft.height() > 0) {
			var reading = Component.translatable("message.aerodynamics4mc.wind_meter.draft",
					draft.height(), format(draft.riseK()), velocityReading(draft.velocity()));
			if (fan.velocity().lengthSqr() > 0) {
				reading.append(Component.translatable("message.aerodynamics4mc.wind_meter.combined",
						velocityReading(draft.velocity().add(fan.velocity()))));
			}
			user.displayClientMessage(reading.withStyle(ChatFormatting.GOLD), true);
			var goal = serverLevel.getServer().getAdvancements().get(DRAFT_ADVANCEMENT);
			if (goal != null) serverPlayer.getAdvancements().award(goal,"measured");
		} else if (column != null && !fan.hasFan()) {
			user.displayClientMessage(Component.translatable("message.aerodynamics4mc.wind_meter.natural",
					velocityReading(new Vec3(column.east(),0,column.south())),
					signed(column.groundK()-column.airK()), format(column.rainMmHour())).withStyle(ChatFormatting.AQUA), true);
		} else {
			String reading = fan.blowing() && fan.sucking() ? "mixed" : fan.sucking() ? "sucking"
					: fan.blowing() ? "blowing" : "reading";
			user.displayClientMessage(Component.translatable("message.aerodynamics4mc.wind_meter." + reading,
					velocityReading(fan.velocity()), weather.hasFlow() ? velocityReading(AeroMinecraftVectors.effectiveVelocity(weather))
							: Component.translatable("message.aerodynamics4mc.wind_meter.unavailable")).withStyle(ChatFormatting.AQUA), true);
		}
		if (column != null && user.isShiftKeyDown()) {
			double speed = Math.hypot(column.east(), column.south());
			var exposure = AirResponse.exposure(column.airK() - 273.15, speed,
					column.rainMmHour() >= 0.085 && serverLevel.canSeeSky(BlockPos.containing(samplePos)));
			user.displayClientMessage(Component.translatable("message.aerodynamics4mc.flight."
					+ exposure.name().toLowerCase(Locale.ROOT), format(speed), format(FlightAir.liftAt(serverLevel,
					BlockPos.containing(samplePos)))).withStyle(ChatFormatting.GOLD), false);
			user.displayClientMessage(Component.translatable("message.aerodynamics4mc.wind_meter.surface",
					percent(column.waterFraction()),format(column.groundK()-273.15),format(column.airK()-273.15),
					signed(column.pressurePa()),format(column.cloudMm()),format(column.rainMmHour()),format(column.soilMm()))
					.withStyle(ChatFormatting.AQUA),false);
		}
		if (fan.nativeFan().nearestFanDistance() >= 4 && fan.nativeFan().speed() >= 2.5) {
			var advancement = serverLevel.getServer().getAdvancements().get(TUNNEL_ADVANCEMENT);
			if (advancement != null) {
				serverPlayer.getAdvancements().award(advancement, "measured");
			}
		}
		if (!user.isShiftKeyDown()) {
			return InteractionResult.SUCCESS;
		}

		GameplayWindSample sample = AeroMinecraftWindApi.sampleGameplay(serverPlayer, samplePos, SamplePolicy.GAMEPLAY_SERVER_ONLY);
		if (!sample.hasFlow()) {
			user.displayClientMessage(Component.translatable("message.aerodynamics4mc.wind_meter.no_flow").withStyle(ChatFormatting.GRAY), false);
			return InteractionResult.SUCCESS;
		}

		Vec3 effective = AeroMinecraftVectors.effectiveVelocity(sample);
		Vec3 mean = AeroMinecraftVectors.meanVelocity(sample);
		Vec3 gust = AeroMinecraftVectors.gustVelocity(sample);
		Component direction = directionComponent(effective);
		user.displayClientMessage(
				Component.translatable(
						"message.aerodynamics4mc.wind_meter.summary",
						format(sample.effectiveSpeedMetersPerSecond()),
						direction,
						signed(effective.x),
						signed(effective.y),
						signed(effective.z)
				).withStyle(ChatFormatting.AQUA),
				false
		);
		user.displayClientMessage(
				Component.translatable(
						"message.aerodynamics4mc.wind_meter.mean_gust",
						format(sample.meanSpeedMetersPerSecond()),
						signed(mean.x),
						signed(mean.y),
						signed(mean.z),
						format(gust.length()),
						signed(sample.updraftMetersPerSecond())
				).withStyle(ChatFormatting.GRAY),
				false
		);
		user.displayClientMessage(
				Component.translatable(
						"message.aerodynamics4mc.wind_meter.gameplay",
						format(sample.turbulenceIntensity()),
						format(sample.windShearMagnitudePerBlock()),
						percent(sample.shelterFactor()),
						format(sample.ablMixingStrength())
				).withStyle(ChatFormatting.DARK_AQUA),
				false
		);
		user.displayClientMessage(
				Component.translatable(
						"message.aerodynamics4mc.wind_meter.source",
						sample.sourceLevel().name(),
						sample.authority().name(),
						percent(sample.confidence()),
						signed(sample.pressure())
				).withStyle(ChatFormatting.DARK_GRAY),
				false
		);
		if (sample.hasTemperature() || sample.hasHumidity()) {
			user.displayClientMessage(
					Component.translatable(
							"message.aerodynamics4mc.wind_meter.atmosphere",
							sample.hasTemperature() ? format(sample.temperatureKelvin() - 273.15f) : "n/a",
							sample.hasHumidity() ? percent(sample.humidity()) : "n/a",
							format(sample.ablStability())
					).withStyle(ChatFormatting.DARK_AQUA),
					false
			);
		}
		return InteractionResult.SUCCESS;
	}

	@Override
	//? >=1.21.11 {
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> tooltip, TooltipFlag type) {
		tooltip.accept(Component.translatable("item.aerodynamics4mc.wind_meter.tooltip").withStyle(ChatFormatting.GRAY));
		tooltip.accept(Component.translatable("item.aerodynamics4mc.wind_meter.fire").withStyle(ChatFormatting.GOLD));
		tooltip.accept(Component.translatable("item.aerodynamics4mc.wind_meter.flight").withStyle(ChatFormatting.AQUA));
	}
	//?} <1.21.11 {
	/*public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag type) {
		tooltip.add(Component.translatable("item.aerodynamics4mc.wind_meter.tooltip").withStyle(ChatFormatting.GRAY));
		tooltip.add(Component.translatable("item.aerodynamics4mc.wind_meter.fire").withStyle(ChatFormatting.GOLD));
		tooltip.add(Component.translatable("item.aerodynamics4mc.wind_meter.flight").withStyle(ChatFormatting.AQUA));
	}
	*///?}

	private static void roomSummary(Player user, RoomClimate.Reading room) {
		var flow = room.vents().isEmpty() ? Component.translatable(ROOM + "sealed")
				: Component.translatable(ROOM + "exchange", format(room.exchange()));
		var bed = room.greenhouse();
		if (bed != null && bed.planted() > 0) {
			var status = Component.translatable(GARDEN + bed.status().name().toLowerCase(Locale.ROOT),
					bed.eligible().size(), bed.progress() + "%");
			var color = switch (bed.status()) {
				case GROWING, RIPE -> ChatFormatting.WHITE;
				case HOT, DRY -> ChatFormatting.GOLD;
				default -> ChatFormatting.AQUA;
			};
			user.displayClientMessage(Component.translatable(GARDEN + "reading",
					format(room.insideK() - 273.15), flow, status.withStyle(color)).withStyle(ChatFormatting.WHITE), true);
			return;
		}
		user.displayClientMessage(Component.translatable(ROOM + "reading", format(room.insideK() - 273.15),
				format(room.outsideK() - 273.15), signed(room.rise()), flow)
				.withStyle(room.rise() > 15 ? ChatFormatting.GOLD : ChatFormatting.AQUA), true);
	}

	static void showRoom(Player user, RoomClimate.Reading room, boolean meter) {
		if (room == null) {
			user.displayClientMessage(Component.translatable(ROOM + "missing").withStyle(ChatFormatting.GOLD), true);
			return;
		}
		roomSummary(user, room);
		if (user.isShiftKeyDown()) {
			user.displayClientMessage(Component.translatable(ROOM + "details", room.volume(), room.fires(),
					room.vents().size(), room.signal()).withStyle(ChatFormatting.GRAY), false);
			var bed = room.greenhouse();
			if (bed != null) {
				user.displayClientMessage(Component.translatable(ROOM + "reading", format(room.insideK() - 273.15),
						format(room.outsideK() - 273.15), signed(room.rise()),
						Component.translatable(ROOM + "exchange", format(room.exchange()))).withStyle(ChatFormatting.AQUA), false);
				user.displayClientMessage(Component.translatable(GARDEN + "details", bed.exposed(), bed.glass(),
						format(bed.watts() / 1000), bed.eligible().size(), bed.planted(), bed.progress() + "%")
						.withStyle(ChatFormatting.GREEN), false);
			}
			if (room.vents().size() < 2) {
				user.displayClientMessage(Component.translatable(ROOM + "hint").withStyle(ChatFormatting.GOLD), false);
			} else if (room.exchange() < .05) {
				user.displayClientMessage(Component.translatable(ROOM + "still").withStyle(ChatFormatting.GOLD), false);
			}
			for (var vent : room.vents().stream().limit(6).toList()) {
				if (Math.abs(vent.inward()) < .005) continue;
				var side = Component.translatable("message.aerodynamics4mc.wind_meter.direction." + vent.out().getSerializedName());
				user.displayClientMessage(Component.translatable(ROOM + (vent.inward() > 0 ? "in" : "out"), side,
						vent.pos().getY(), format(Math.abs(vent.inward())))
						.withStyle(vent.inward() > 0 ? ChatFormatting.AQUA : ChatFormatting.YELLOW), false);
			}
		}
		if (meter && user instanceof ServerPlayer player && user.level() instanceof ServerLevel world
				&& room.greenhouse() != null && room.greenhouse().status() == Greenhouse.Status.GROWING
				&& room.exchange() >= .2 && room.fires() == 0) {
			var goal = world.getServer().getAdvancements().get(GREENHOUSE_ADVANCEMENT);
			if (goal != null) player.getAdvancements().award(goal, "measured");
		}
		if (meter && user instanceof ServerPlayer player && user.level() instanceof ServerLevel world
				&& room.fires() > 0 && room.rise() > 1 && room.exchange() >= .2) {
			var goal = world.getServer().getAdvancements().get(ROOM_ADVANCEMENT);
			if (goal != null) player.getAdvancements().award(goal, "measured");
		}
	}

	private static void readLine(ServerLevel level, ServerPlayer player, WindLine.Line line) {
		var reading = line.read(level);
		var capacity = Component.translatable(CATCHER + "cargo." + reading.capacity());
		var message = Component.translatable(CATCHER + "flow", format(Math.abs(reading.pressurePa())),
				velocityReading(reading.velocity()), capacity);
		player.displayClientMessage(message.withStyle(reading.capacity() > 0 ? ChatFormatting.AQUA : ChatFormatting.GOLD), true);
		if (reading.problem() != null) {
			player.displayClientMessage(Component.translatable(CATCHER + reading.problem()).withStyle(ChatFormatting.GOLD), false);
		}
		if (player.isShiftKeyDown()) {
			Vec3 passive = line.velocity(reading.windSpeed());
			player.displayClientMessage(Component.translatable(CATCHER + "detail", line.length(), line.lining(),
					velocityReading(passive), reading.receivingSignal()).withStyle(ChatFormatting.GRAY), false);
		}
		if (Math.abs(reading.windSpeed()) >= WindPressure.LIGHT_SLIDE && reading.capacity() > 0) {
			var goal = level.getServer().getAdvancements().get(MAIL_ADVANCEMENT);
			if (goal != null) player.getAdvancements().award(goal, "measured");
		}
	}

	static void showAboard(Player player, MovingAir.Reading reading) {
		player.displayClientMessage(Component.translatable("message.aerodynamics4mc.wind_meter.aboard",
				velocityReading(reading.apparent()), velocityReading(reading.ground())).withStyle(ChatFormatting.AQUA), true);
	}

	private static Component velocityReading(Vec3 velocity) {
		if (velocity.length() < 0.005) {
			return Component.literal("0.00 m/s");
		}
		return Component.translatable("message.aerodynamics4mc.wind_meter.velocity", format(velocity.length()), directionComponent(velocity));
	}

	private static Component directionComponent(Vec3 velocity) {
		double horizontalSpeed = velocity.horizontalDistance();
		if (Math.abs(velocity.y) > horizontalSpeed && Math.abs(velocity.y) >= CALM_HORIZONTAL_SPEED_MPS) {
			return Component.translatable(velocity.y > 0 ? "message.aerodynamics4mc.wind_meter.direction.up"
					: "message.aerodynamics4mc.wind_meter.direction.down");
		}
		if (horizontalSpeed < CALM_HORIZONTAL_SPEED_MPS) {
			return Component.translatable("message.aerodynamics4mc.wind_meter.direction.calm");
		}
		double degreesClockwiseFromNorth = Math.toDegrees(Math.atan2(velocity.x, -velocity.z));
		int index = Math.floorMod((int) Math.round(degreesClockwiseFromNorth / 45.0), DIRECTION_KEYS.length);
		return Component.translatable("message.aerodynamics4mc.wind_meter.direction." + DIRECTION_KEYS[index]);
	}

	private static String format(double value) {
		return String.format(Locale.ROOT, "%.2f", value);
	}

	private static String signed(double value) {
		return String.format(Locale.ROOT, "%+.2f", value);
	}

	private static String percent(double value) {
		double clamped = Math.max(0.0, Math.min(1.0, Double.isFinite(value) ? value : 0.0));
		return String.format(Locale.ROOT, "%.0f%%", clamped * 100.0);
	}
}
