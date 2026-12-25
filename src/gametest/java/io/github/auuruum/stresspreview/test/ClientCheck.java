package io.github.auuruum.stresspreview.test;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllDataComponents;
import com.simibubi.create.AllItems;
import com.simibubi.create.content.kinetics.KineticNetwork;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.ValueSettingsScreen;
import com.simibubi.create.foundation.blockEntity.behaviour.scrollValue.ScrollValueBehaviour;
import io.github.auuruum.stresspreview.StressPreview;
import io.github.auuruum.stresspreview.client.ForecastTracker;
import io.github.auuruum.stresspreview.forecast.Forecast;
import io.github.auuruum.stresspreview.forecast.Forecaster;
import io.github.auuruum.stresspreview.forecast.NetworkTotals;
import io.github.auuruum.stresspreview.forecast.Placement;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Direction.Axis;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BiConsumer;

/**
 * Plays through real placements in a real client: aim, read the tooltip's forecast, take a screenshot, right click,
 * then compare with the server. Also compares the forecast made only from client data. Run with {@code runClientCheck}.
 */
@EventBusSubscriber(modid = StressPreview.ID, value = Dist.CLIENT)
public final class ClientCheck {
    private static final boolean ACTIVE = Boolean.getBoolean("create_stress_preview.clientCheck");
    private static final int BUILD = 0, AIM = 30, READ = 60, CLICK = 62, COMPARE = 80, STEP_LENGTH = 85;

    /**
     * @param target block to aim at, relative to the scenario origin
     * @param face   face to aim at
     * @param check  a kinetic block of the resulting network, or null when the placed block should break
     */
    private record Scenario(String name, ItemStack held, BlockPos target, Direction face, BlockPos check, BiConsumer<ServerLevel, BlockPos> build) {}

    private static final List<Scenario> SCENARIOS = new ArrayList<>();
    private static final List<String> REPORT = new ArrayList<>();
    private static int ticks = -1, failures;
    private static ForecastTracker.Shown shown;
    private static Forecast approximate;
    private static String storedTotals;

    private ClientCheck() {}

    private static void addScenarios() {
        ItemStack press = AllBlocks.MECHANICAL_PRESS.asStack(), shaft = AllBlocks.SHAFT.asStack();
        add("press-fits", press, 4, Direction.EAST, new BlockPos(5, 0, 0), (level, o) -> powered(level, o, 3));
        add("press-overloads", press, 5, Direction.EAST, new BlockPos(6, 0, 0), (level, o) -> powered(level, o, 4));
        addOnFloor("shaft-wakes-dead-line", shaft, new BlockPos(2, 0, 0), (level, o) -> {
            powered(level, o, 0);
            Rigs.set(level, o.east(3), Rigs.PRESS_X);
            Rigs.set(level, o.east(4), Rigs.PRESS_X);
        });
        addOnFloor("shaft-joins-networks", shaft, new BlockPos(2, 0, 0), (level, o) -> joined(level, o, -Rigs.SPEED));
        addOnFloor("shaft-conflict", shaft, null, (level, o) -> joined(level, o, Rigs.SPEED));
        add("motor-adds-capacity", AllBlocks.CREATIVE_MOTOR.asStack(), 5, Direction.EAST, new BlockPos(4, 0, 0), (level, o) -> powered(level, o, 4));
        add("water-wheel-depends", AllBlocks.WATER_WHEEL.asStack(), 2, Direction.EAST, new BlockPos(1, 0, 0), (level, o) -> {
            powered(level, o, 0);
            Rigs.set(level, o.east(2), Rigs.shaft(Axis.X));
        });
        add("cog-is-quiet", AllBlocks.COGWHEEL.asStack(), 1, Direction.EAST, new BlockPos(1, 0, 0), (level, o) -> {
            powered(level, o, 0);
            Rigs.set(level, o.east(), Rigs.cog(Axis.X));
        });
        ItemStack belt = AllItems.BELT_CONNECTOR.asStack();
        SCENARIOS.add(new Scenario("belt-wakes-press", belt, new BlockPos(1, 0, 3), Direction.EAST, new BlockPos(1, 0, 3), (level, o) -> {
            powered(level, o, 0);
            Rigs.set(level, o.offset(1, 0, 3), Rigs.shaft(Axis.X));
            Rigs.set(level, o.offset(0, 0, 3), Rigs.PRESS_X);
        }));
    }

    /** Opens the settings of a speed controller, points at 86 RPM and confirms. Three presses can only take 85. */
    private static void stepSpeed(Minecraft mc, int phase) {
        BlockPos o = new BlockPos(0, -50, SCENARIOS.size() * 12), controller = o.east(2);
        ServerLevel level = mc.getSingleplayerServer().overworld();
        ServerPlayer player = mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
        switch (phase) {
            case BUILD -> mc.getSingleplayerServer().execute(() -> {
                player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                look(player, level, o, new BlockPos(2, 0, 0), Direction.SOUTH);
                Rigs.motor(level, o, Direction.EAST, Rigs.SPEED);
                Rigs.set(level, o.east(), Rigs.shaft(Axis.X));
                Rigs.controller(level, controller);
                for (int i = 1; i <= 3; i++)
                    Rigs.set(level, controller.above().north(i), Rigs.PRESS_Z);
            });
            case AIM -> openSpeedSettings(mc, controller);
            // The cursor of a window without focus does not follow the game, so tell the game directly
            case AIM + 5 -> pointAt(mc, 86);
            case READ -> {
                shown = ForecastTracker.shown();
                Screenshot.grab(mc.gameDirectory, "speed-controller.png", mc.getMainRenderTarget(), message -> { });
            }
            case CLICK -> confirmSpeed(mc);
            case COMPARE -> mc.getSingleplayerServer().executeBlocking(() -> {
                KineticBlockEntity be = (KineticBlockEntity) level.getBlockEntity(controller);
                double load = be.getOrCreateNetwork().calculateStress();
                boolean ok = shown != null && shown.exact() && shown.placement().equals(new Placement.Speed(controller, 86)) && shown.highestSpeed() == 85
                    && Math.abs(shown.forecast().after().load() - load) < 0.1 && shown.forecast().overloaded() && be.isOverStressed();
                if (!ok)
                    failures++;
                REPORT.add((ok ? "ok   " : "FAIL ") + "speed-controller | shown " + shown + " | actual load=" + load + " stopped=" + be.isOverStressed());
            });
            default -> { }
        }
    }

    static void openSpeedSettings(Minecraft mc, BlockPos controller) {
        var speed = ((SmartBlockEntity) mc.level.getBlockEntity(controller)).getBehaviour(ScrollValueBehaviour.TYPE);
        mc.setScreen(new ValueSettingsScreen(controller, speed.createBoard(mc.player, (BlockHitResult) mc.hitResult), speed.getValueSettings(),
            speed::newSettingHovered, speed.netId()));
    }

    static void confirmSpeed(Minecraft mc) {
        mc.screen.mouseReleased(mc.mouseHandler.xpos() * mc.getWindow().getGuiScaledWidth() / mc.getWindow().getScreenWidth(),
            mc.mouseHandler.ypos() * mc.getWindow().getGuiScaledHeight() / mc.getWindow().getScreenHeight(), 1);
    }

    static void pointAt(Minecraft mc, int speed) {
        Vec2 point = ((ValueSettingsScreen) mc.screen).getCoordinateOfValue(1, speed);
        double scale = mc.getWindow().getGuiScale();
        try {
            for (var axis : java.util.Map.of("xpos", point.x * scale, "ypos", point.y * scale).entrySet()) {
                var field = net.minecraft.client.MouseHandler.class.getDeclaredField(axis.getKey());
                field.setAccessible(true);
                field.setDouble(mc.mouseHandler, axis.getValue());
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void add(String name, ItemStack held, int targetX, Direction face, BlockPos check, BiConsumer<ServerLevel, BlockPos> build) {
        SCENARIOS.add(new Scenario(name, held, new BlockPos(targetX, 0, 0), face, check, build));
    }

    /** The gap between two builds is only reachable from above, so the block goes onto a floor block at x = 2. */
    private static void addOnFloor(String name, ItemStack held, BlockPos check, BiConsumer<ServerLevel, BlockPos> build) {
        SCENARIOS.add(new Scenario(name, held, new BlockPos(2, -1, 0), Direction.UP, check, (level, o) -> {
            Rigs.set(level, o.offset(2, -1, 0), Blocks.STONE.defaultBlockState());
            build.accept(level, o);
        }));
    }

    /** Motor, shaft, then presses. */
    private static void powered(ServerLevel level, BlockPos o, int presses) {
        Rigs.motor(level, o, Direction.EAST, Rigs.SPEED);
        Rigs.set(level, o.east(), Rigs.shaft(Axis.X));
        for (int i = 0; i < presses; i++)
            Rigs.set(level, o.east(2 + i), Rigs.PRESS_X);
    }

    private static void joined(ServerLevel level, BlockPos o, int otherSpeed) {
        powered(level, o, 0);
        Rigs.set(level, o.east(3), Rigs.PRESS_X);
        Rigs.motor(level, o.east(4), Direction.WEST, otherSpeed);
    }

    @SubscribeEvent
    static void tick(ClientTickEvent.Post event) {
        if (!ACTIVE)
            return;
        Minecraft mc = Minecraft.getInstance();
        try {
            if (ticks < 0 && mc.screen instanceof TitleScreen && mc.getOverlay() == null)
                createWorld(mc);
            else if (mc.player != null && mc.getSingleplayerServer() != null)
                step(mc);
        } catch (Throwable t) {
            REPORT.add("CRASHED " + t);
            StressPreview.LOGGER.error("Client check crashed", t);
            finish(mc);
        }
    }

    private static void createWorld(Minecraft mc) {
        ticks = 0;
        addScenarios();
        mc.options.pauseOnLostFocus = false;
        LevelSettings settings = new LevelSettings("client-check", GameType.CREATIVE, false, Difficulty.PEACEFUL, true, new GameRules(), WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel("client-check", settings, new WorldOptions(0, false, false),
            registries -> registries.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(), mc.screen);
    }

    private static void step(Minecraft mc) {
        int index = ticks / STEP_LENGTH, phase = ticks % STEP_LENGTH;
        ticks++;
        if (index == SCENARIOS.size()) {
            stepSpeed(mc, phase);
            return;
        }
        if (index > SCENARIOS.size()) {
            finish(mc);
            return;
        }
        Scenario s = SCENARIOS.get(index);
        BlockPos o = new BlockPos(0, -50, index * 12);
        ServerLevel level = mc.getSingleplayerServer().overworld();
        ServerPlayer player = mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
        switch (phase) {
            case BUILD -> mc.getSingleplayerServer().execute(() -> {
                Rigs.weakenCreativeMotors();
                level.setDayTime(6000);
                player.getAbilities().flying = true;
                player.onUpdateAbilities();
                player.setItemSlot(EquipmentSlot.HEAD, AllItems.GOGGLES.asStack());
                ItemStack held = s.held.copy();
                if (AllItems.BELT_CONNECTOR.isIn(held))
                    held.set(AllDataComponents.BELT_FIRST_SHAFT, o.east());
                player.setItemInHand(InteractionHand.MAIN_HAND, held);
                look(player, level, o, s.target, s.face);
                s.build.accept(level, o);
            });
            // Again, because the client may have drifted while the chunk loaded
            case AIM -> mc.getSingleplayerServer().execute(() -> look(player, level, o, s.target, s.face));
            case READ -> {
                shown = ForecastTracker.shown();
                approximate = null;
                Placement placement = placement(s, mc);
                if (placement != null)
                    approximate = Forecaster.forecast(mc.level, placement, NetworkTotals::walked);
                storedTotals = storedTotals(mc, o.east());
                Screenshot.grab(mc.gameDirectory, s.name + ".png", mc.getMainRenderTarget(), message -> { });
            }
            case CLICK -> mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, (BlockHitResult) mc.hitResult);
            case COMPARE -> {
                storedTotals += " then " + storedTotals(mc, o.east());
                mc.getSingleplayerServer().executeBlocking(() -> compare(s, level, o));
            }
            default -> { }
        }
    }

    private static Placement placement(Scenario s, Minecraft mc) {
        if (!(mc.hitResult instanceof BlockHitResult hit))
            return null;
        if (AllItems.BELT_CONNECTOR.isIn(s.held))
            return new Placement.Belt(mc.player.getMainHandItem().get(AllDataComponents.BELT_FIRST_SHAFT), hit.getBlockPos());
        var block = net.minecraft.world.level.block.Block.byItem(s.held.getItem());
        var context = new net.minecraft.world.item.context.BlockPlaceContext(mc.player, InteractionHand.MAIN_HAND, s.held, hit);
        return new Placement.Single(context.getClickedPos(), block.getStateForPlacement(context));
    }

    private static void look(ServerPlayer player, ServerLevel level, BlockPos o, BlockPos target, Direction face) {
        Vec3 aim = Vec3.atCenterOf(o.offset(target)).relative(face, 0.5);
        Vec3 eye = aim.relative(face, 2.6).add(0, 0.7, 1);
        Vec3 d = aim.subtract(eye);
        float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z)), pitch = (float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z)));
        player.teleportTo(level, eye.x, eye.y - player.getEyeHeight(), eye.z, yaw, pitch);
    }

    /** What a naive client-only mod would show: the totals Create last synced to this block. */
    static String storedTotals(Minecraft mc, BlockPos pos) {
        if (!(mc.level.getBlockEntity(pos) instanceof KineticBlockEntity be))
            return "none";
        var network = be.saveWithoutMetadata(mc.level.registryAccess()).getCompound("Network");
        return network.getFloat("Stress") + "/" + network.getFloat("Capacity");
    }

    private static void compare(Scenario s, ServerLevel level, BlockPos o) {
        Forecast f = shown == null ? null : shown.forecast();
        boolean ok = f != null && shown.exact();
        String actual;
        if (s.check == null) {
            BlockPos placed = o.offset(s.target).relative(s.face);
            actual = level.getBlockState(placed).isAir() ? "gone" : "still there";
            ok = ok && actual.equals("gone") && f.outcome() == Forecast.Outcome.BREAKS_CONFLICT;
        } else if (level.getBlockEntity(o.offset(s.check)) instanceof KineticBlockEntity be && be.hasNetwork()) {
            KineticNetwork network = be.getOrCreateNetwork();
            actual = String.format(Locale.ROOT, "load=%.1f capacity=%.1f stopped=%s", network.calculateStress(), network.calculateCapacity(), be.isOverStressed());
            ok = ok && Math.abs(f.after().load() - network.calculateStress()) < 0.1 && Math.abs(f.after().capacity() - network.calculateCapacity()) < 0.1
                && f.overloaded() == be.isOverStressed();
        } else {
            actual = "nothing at " + s.check;
            ok = false;
        }
        boolean clientMatches = f != null && f.equals(approximate);
        if (!ok || !clientMatches)
            failures++;
        REPORT.add((ok ? "ok   " : "FAIL ") + s.name + " | shown " + shown + " | client-only " + (clientMatches ? "same" : "DIFFERENT " + approximate)
            + " | totals stored in the client shaft " + storedTotals + " | actual " + actual);
    }

    private static void finish(Minecraft mc) {
        ticks = Integer.MIN_VALUE;
        try (PrintWriter out = new PrintWriter(Files.newBufferedWriter(Path.of("report.txt")))) {
            out.println("failures: " + failures);
            REPORT.forEach(out::println);
        } catch (java.io.IOException e) {
            StressPreview.LOGGER.error("Could not write the report", e);
        }
        mc.stop();
    }
}
