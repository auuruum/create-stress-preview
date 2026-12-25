package io.github.auuruum.stresspreview.test;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.KineticNetwork;
import com.simibubi.create.content.kinetics.belt.item.BeltConnectorItem;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import io.github.auuruum.stresspreview.StressPreview;
import io.github.auuruum.stresspreview.forecast.Forecast;
import io.github.auuruum.stresspreview.forecast.Forecast.Outcome;
import io.github.auuruum.stresspreview.forecast.Forecaster;
import io.github.auuruum.stresspreview.forecast.NetworkTotals;
import io.github.auuruum.stresspreview.forecast.Placement;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Direction.Axis;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.io.PrintWriter;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Forecasts a placement, really makes it, then compares the forecast with what Create did. Covers every kinetic block
 * in the registry, including addons, plus hand-written cases.
 */
@GameTestHolder(StressPreview.ID)
@PrefixGameTestTemplate(false)
public final class ForecastGameTest {
    private static final int GAP = 9, ROW = 32, LARGEST_TURNING_GRID = 45;
    /** These switch themselves right after placement, so their final speed cannot be known. Their SU must still match. */
    private static final Set<String> SPEED_UNKNOWN = Set.of("create_connected:centrifugal_clutch", "create_connected:freewheel_clutch");

    /** Ways to offer rotation to a block. */
    private enum Probe { SHAFT_SIDE, SHAFT_BELOW, SHAFT_ABOVE, SMALL_COG, LARGE_COG, SIDE_COG }

    private static final class Case {
        String name;
        Placement placement;
        BlockPos check;
        Runnable place;
        Forecast exact, walked;
        boolean untouched;
        int blocksBefore;
        int highest, expectedHighest = -1;
    }

    private final List<Case> cases = new ArrayList<>();
    private final Map<String, Integer> kineticBlocks = new TreeMap<>();
    private final Set<String> neverConnected = new TreeSet<>();
    private final ServerLevel level;
    private int nextCell;

    private ForecastGameTest(ServerLevel level) {
        this.level = level;
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void forecastsMatchCreate(GameTestHelper helper) {
        Rigs.weakenCreativeMotors();
        ForecastGameTest test = new ForecastGameTest(helper.getLevel());
        for (int x = -1; x <= ROW * GAP / 16 + 1; x++)
            for (int z = 60; z <= 78; z++) {
                test.level.setChunkForced(x, z, true);
                test.level.getChunk(x, z);
            }
        Map<Probe, BlockPos> samples = new EnumMap<>(Probe.class);
        helper.runAtTickTime(5, () -> {
            for (Probe probe : Probe.values())
                samples.put(probe, test.build(probe));
        });
        helper.runAtTickTime(40, () -> {
            test.addEveryBlock(samples);
            test.addScenarios();
            test.addSpeedScenarios();
        });
        helper.runAtTickTime(100, test::forecastAndPlace);
        helper.runAtTickTime(150, () -> {
            List<String> failures = test.compare();
            if (!failures.isEmpty())
                helper.fail(failures.size() + " wrong forecasts, see report.txt. First: " + failures.getFirst());
            helper.succeed();
        });
    }

    @GameTest(template = "empty")
    public static void packetsSurviveTheTrip(GameTestHelper helper) {
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), helper.getLevel().registryAccess());
        for (Placement placement : List.of(new Placement.Single(new BlockPos(1, -2, 3), Rigs.PRESS_X), new Placement.Belt(BlockPos.ZERO, new BlockPos(5, 0, 0)),
            new Placement.Speed(BlockPos.ZERO, -15))) {
            Placement.STREAM_CODEC.encode(buffer, placement);
            helper.assertTrue(placement.equals(Placement.STREAM_CODEC.decode(buffer)), "placement changed: " + placement);
        }
        Forecast forecast = new Forecast(Outcome.CONNECTED, -32, new NetworkTotals(1, 2), new NetworkTotals(3, 4), 2, true);
        Forecast.STREAM_CODEC.encode(buffer, forecast);
        helper.assertTrue(forecast.equals(Forecast.STREAM_CODEC.decode(buffer)), "forecast changed");
        helper.succeed();
    }

    /** Grids of cogwheels, up to beyond the size limit. The turning ones stay smaller, because Create itself can run out of stack. Times go to large-networks.txt. */
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void largeNetworksAreFastEnough(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        int[] sides = {20, 45, 63, 70};
        for (int x = -1; x <= 5; x++)
            for (int z = 125; z <= 130; z++) {
                level.setChunkForced(x, z, true);
                level.getChunk(x, z);
            }
        helper.runAtTickTime(5, () -> {
            for (int i = 0; i < sides.length; i++) {
                BlockPos o = new BlockPos(0, 100, 2010 + i * 16), controller = o.east(2);
                Rigs.motor(level, o, Direction.EAST, Rigs.SPEED);
                Rigs.set(level, o.east(), Rigs.shaft(Axis.X));
                Rigs.controller(level, controller);
                Rigs.set(level, controller.above().south(), Rigs.shaft(Axis.Z));
                cogGrid(level, controller.above().south(2), Math.min(sides[i], LARGEST_TURNING_GRID));
                cogGrid(level, controller.above().south(8), sides[i]);
            }
        });
        helper.runAtTickTime(40, () -> {
            List<String> report = new ArrayList<>(), problems = new ArrayList<>();
            for (int i = 0; i < sides.length; i++) {
                BlockPos controller = new BlockPos(2, 100, 2010 + i * 16);
                Map<String, Placement> placements = new TreeMap<>(Map.of(
                    "add a cog", new Placement.Single(controller.south(2), Rigs.cog(Axis.Z)),
                    "start a dead grid", new Placement.Single(controller.above().south(7), Rigs.motor(Direction.SOUTH)),
                    "change the controller", new Placement.Speed(controller, 32)));
                for (var entry : placements.entrySet())
                    for (boolean exact : new boolean[]{true, false}) {
                        NetworkTotals.Source totals = exact ? NetworkTotals::exact : NetworkTotals::walked;
                        int side = entry.getKey().startsWith("start") ? sides[i] : Math.min(sides[i], LARGEST_TURNING_GRID);
                        String name = side * side + " cogs, " + entry.getKey() + (exact ? ", exact" : ", walked");
                        try {
                            long worst = 0, total = 0;
                            Forecast forecast = null;
                            int highest = 0, runs = 10;
                            for (int run = 0; run < runs; run++) {
                                long start = System.nanoTime();
                                forecast = Forecaster.forecast(level, entry.getValue(), totals);
                                highest = Forecaster.highestSpeed(level, entry.getValue(), totals);
                                long time = System.nanoTime() - start;
                                worst = Math.max(worst, time);
                                total += time;
                            }
                            report.add(String.format(Locale.ROOT, "%s: average %.2f ms, worst %.2f ms, %s, highest %d", name, total / 1e6 / runs, worst / 1e6, forecast.outcome(), highest));
                        } catch (Throwable e) {
                            problems.add(name + ": " + e);
                        }
                        if (!gridTurnsAt(level, controller.above().south(8), sides[i], 0)
                            || !gridTurnsAt(level, controller.above().south(2), Math.min(sides[i], LARGEST_TURNING_GRID), 16))
                            problems.add(name + ": the forecast changed the world");
                    }
            }
            report.addAll(problems);
            try {
                java.nio.file.Files.write(java.nio.file.Path.of("large-networks.txt"), report);
            } catch (java.io.IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
            if (!problems.isEmpty())
                helper.fail(problems.size() + " problems with large networks. First: " + problems.getFirst());
            helper.succeed();
        });
    }

    private static boolean gridTurnsAt(ServerLevel level, BlockPos corner, int side, float speed) {
        for (int x = 0; x < side; x++)
            for (int y = 0; y < side; y++)
                if (Math.abs(((KineticBlockEntity) level.getBlockEntity(corner.offset(x, y, 0))).getTheoreticalSpeed()) != speed)
                    return false;
        return true;
    }

    private static void cogGrid(ServerLevel level, BlockPos corner, int side) {
        for (int x = 0; x < side; x++)
            for (int y = 0; y < side; y++)
                Rigs.set(level, corner.offset(x, y, 0), Rigs.cog(Axis.Z));
    }

    private void addEveryBlock(Map<Probe, BlockPos> samples) {
        for (Block block : BuiltInRegistries.BLOCK) {
            ResourceLocation id = BuiltInRegistries.BLOCK.getKey(block);
            if (!(block instanceof EntityBlock entityBlock)
                || !(entityBlock.newBlockEntity(BlockPos.ZERO, block.defaultBlockState()) instanceof KineticBlockEntity))
                continue;
            kineticBlocks.merge(id.getNamespace(), 1, Integer::sum);
            boolean connected = false;
            for (Probe probe : Probe.values()) {
                int taken = 0;
                for (BlockState state : block.getStateDefinition().getPossibleStates()) {
                    if (taken == 6 || !isPlaceable(block.defaultBlockState(), state)
                        || !state.canSurvive(level, samples.get(probe)))
                        continue;
                    if (forecast(new Placement.Single(samples.get(probe), state)).outcome() == Outcome.IDLE)
                        continue;
                    taken++;
                    connected = true;
                    single(id + " " + probe + " #" + taken, build(probe), state);
                }
            }
            if (!connected)
                neverConnected.add(id.toString());
        }
    }

    /** Items only choose an orientation. They never place, say, a half-charged battery. */
    private static boolean isPlaceable(BlockState defaultState, BlockState state) {
        return state.getProperties().stream().allMatch(property ->
            property.getValueClass() == Direction.class || property.getValueClass() == Axis.class || property.getName().contains("axis")
                || state.getValue(property).equals(defaultState.getValue(property)));
    }

    private void addScenarios() {
        for (int presses : new int[]{3, 4}) {
            BlockPos o = cell();
            Rigs.motor(level, o, Direction.EAST, Rigs.SPEED);
            line(o.east(), presses, Rigs.PRESS_X);
            single("scenario: press number " + (presses + 1), o.east(presses + 1), Rigs.PRESS_X);
        }
        {
            BlockPos o = cell();
            Rigs.motor(level, o, Direction.EAST, Rigs.SPEED);
            line(o.east(), 5, Rigs.PRESS_X);
            Rigs.set(level, o.east(6), Rigs.shaft(Axis.X));
            single("scenario: motor rescues an overloaded network", o.east(7), Rigs.motor(Direction.WEST));
        }
        {
            BlockPos o = cell();
            Rigs.motor(level, o, Direction.EAST, Rigs.SPEED);
            Rigs.set(level, o.east(), Rigs.shaft(Axis.X));
            line(o.east(3), 3, Rigs.PRESS_X);
            single("scenario: shaft wakes a dead line", o.east(2), Rigs.shaft(Axis.X));
        }
        for (int other : new int[]{64, -64, 32, -32, 128, -128}) {
            BlockPos o = cell();
            Rigs.motor(level, o, Direction.EAST, Rigs.SPEED);
            Rigs.set(level, o.east(), Rigs.PRESS_X);
            Rigs.set(level, o.east(3), Rigs.PRESS_X);
            Rigs.motor(level, o.east(4), Direction.WEST, other);
            single("scenario: shaft joins 64 RPM and " + other + " RPM", o.east(2), Rigs.shaft(Axis.X));
        }
        for (int other : new int[]{8, -8, 16, -16, 64, -64}) {
            BlockPos o = cell();
            Rigs.motor(level, o, Direction.EAST, other);
            line(o.east(), 2, Rigs.PRESS_X);
            single("scenario: 16 RPM motor added to " + other + " RPM", o.east(3), Rigs.motor(Direction.WEST));
        }
        {
            BlockPos o = cell();
            line(o, 2, Rigs.PRESS_X);
            single("scenario: motor on a dead line", o.east(2), Rigs.motor(Direction.WEST));
        }
        {
            BlockPos o = cell(), target = o.east();
            Rigs.motor(level, o, Direction.EAST, Rigs.SPEED);
            BlockState pressZ = Rigs.PRESS_X.setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH);
            Rigs.set(level, target.north(), pressZ);
            Rigs.set(level, target.south(), pressZ);
            single("scenario: gearbox wakes two presses", target, AllBlocks.GEARBOX.getDefaultState().setValue(BlockStateProperties.AXIS, Axis.Y));
        }
        {
            BlockPos o = cell(), a = o.above();
            Rigs.motor(level, o, Direction.UP, Rigs.SPEED);
            for (BlockPos cog : List.of(a, a.east(), a.south()))
                Rigs.set(level, cog, Rigs.cog(Axis.Y));
            single("scenario: cog closes a 2x2 loop", a.east().south(), Rigs.cog(Axis.Y));
        }
        {
            BlockPos o = cell(), a = o.above();
            Rigs.motor(level, o, Direction.UP, 256);
            Rigs.set(level, a, Rigs.largeCog(Axis.Y));
            single("scenario: small cog would exceed 256 RPM", a.east().south(), Rigs.cog(Axis.Y));
        }

        belt("scenario: belt wakes a dead line", 64, 0, false);
        belt("scenario: belt wakes a dead line with a pulley", 64, 0, true);
        belt("scenario: belt joins equal networks", 64, 64, false);
        belt("scenario: belt joins a slower network", 64, 32, false);
        belt("scenario: belt joins a faster network", 64, 128, true);
    }

    /** 2048 SU against three presses: 85 RPM is the last speed that works. */
    private void addSpeedScenarios() {
        for (int speed : new int[]{1, 16, 85, 86, 256, -16, -85, -86}) {
            BlockPos o = cell(), controller = o.east(2);
            Rigs.motor(level, o, Direction.EAST, Rigs.SPEED);
            Rigs.set(level, o.east(), Rigs.shaft(Axis.X));
            Rigs.controller(level, controller);
            for (int i = 1; i <= 3; i++)
                Rigs.set(level, controller.above().south(i), Rigs.PRESS_Z);
            speed("scenario: controller to " + speed, controller, speed, 85);
        }
        // The motor drives the cogwheel, and the presses are on the controller's shaft
        for (int speed : new int[]{16, 85, 86, -86}) {
            BlockPos o = cell(), controller = o.east(2);
            Rigs.motor(level, controller.above().south(), Direction.NORTH, Rigs.SPEED);
            Rigs.controller(level, controller);
            for (int i = 1; i <= 3; i++)
                Rigs.set(level, controller.east(i), Rigs.PRESS_X);
            speed("scenario: controller driven by its cogwheel to " + speed, controller, speed, 85);
        }
        // A cogwheel pair doubles the speed behind the controller, so more than 128 breaks a block
        for (int speed : new int[]{100, 128, 129}) {
            BlockPos o = cell(), controller = o.east(2), end = controller.above().south();
            Rigs.motor(level, o, Direction.EAST, Rigs.SPEED);
            Rigs.set(level, o.east(), Rigs.shaft(Axis.X));
            Rigs.controller(level, controller);
            Rigs.set(level, end, Rigs.shaft(Axis.Z));
            Rigs.set(level, end.south(), Rigs.largeCog(Axis.Z));
            Rigs.set(level, end.south().east().above(), Rigs.cog(Axis.Z));
            speed("scenario: geared up controller to " + speed, controller, speed, 128);
        }
        // Two generators, each behind its own controller, feed one line
        for (int speed : new int[]{8, 15, 17, 32, 170, 171, -8, -32}) {
            BlockPos o = cell(), controller = o.east(2);
            for (BlockPos start : List.of(o, o.south(4))) {
                Rigs.motor(level, start, Direction.EAST, Rigs.SPEED);
                Rigs.set(level, start.east(), Rigs.shaft(Axis.X));
                Rigs.controller(level, start.east(2));
            }
            for (int i = 1; i <= 3; i++)
                Rigs.set(level, controller.above().south(i), Rigs.PRESS_Z);
            speed("scenario: one of two controllers to " + speed, controller, speed, -1);
        }
        // A second generator sits directly on the line behind the controller
        for (int speed : new int[]{8, 32, 33, 128, -8, -64}) {
            BlockPos o = cell(), controller = o.east(2);
            Rigs.motor(level, o, Direction.EAST, Rigs.SPEED);
            Rigs.set(level, o.east(), Rigs.shaft(Axis.X));
            Rigs.controller(level, controller);
            Rigs.setTargetSpeed(level, controller, 64);
            Rigs.set(level, controller.above().south(), Rigs.PRESS_Z);
            Rigs.motor(level, controller.above().south(2), Direction.NORTH, 32);
            speed("scenario: controller against a 32 RPM motor to " + speed, controller, speed, -1);
        }
    }

    private void speed(String name, BlockPos controller, int speed, int expectedHighest) {
        add(name, new Placement.Speed(controller, speed), controller, () -> Rigs.setTargetSpeed(level, controller, speed));
        cases.getLast().expectedHighest = expectedHighest;
    }

    /** Two parallel shafts four blocks apart, each with a press behind it. */
    private void belt(String name, int firstSpeed, int secondSpeed, boolean pulley) {
        BlockPos o = cell(), first = o.east(), second = first.south(4);
        Rigs.motor(level, o, Direction.EAST, firstSpeed);
        if (secondSpeed != 0)
            Rigs.motor(level, o.south(4), Direction.EAST, secondSpeed);
        for (BlockPos shaft : List.of(first, second)) {
            Rigs.set(level, shaft, Rigs.shaft(Axis.X));
            Rigs.set(level, shaft.east(), Rigs.PRESS_X);
        }
        if (pulley) {
            Rigs.set(level, first.south(2), Rigs.shaft(Axis.X));
            Rigs.set(level, first.south(2).east(), Rigs.PRESS_X);
        }
        add(name, new Placement.Belt(first, second), second, () -> BeltConnectorItem.createBelts(level, first, second));
    }

    private void forecastAndPlace() {
        for (Case c : cases) {
            Map<BlockPos, String> before = snapshot(c.check);
            c.blocksBefore = before.size();
            c.exact = forecast(c.placement);
            c.walked = Forecaster.forecast(level, c.placement, NetworkTotals::walked);
            c.highest = Forecaster.highestSpeed(level, c.placement, NetworkTotals::exact);
            c.untouched = before.equals(snapshot(c.check));
        }
        cases.forEach(c -> c.place.run());
    }

    private List<String> compare() {
        List<String> failures = new ArrayList<>(), scenarios = new ArrayList<>();
        Map<String, Integer> passed = new TreeMap<>();
        for (Case c : cases) {
            String block = c.name.split(" ")[0];
            Forecast f = c.exact;
            String actual = "gone";
            boolean ok;
            if (c.placement instanceof Placement.Speed && f.outcome().name().startsWith("BREAKS_OTHER")) {
                int broken = c.blocksBefore - snapshot(c.check).size();
                actual = broken + " blocks broke, controller " + (level.getBlockEntity(c.check) == null ? "gone" : "still there");
                ok = broken > 0 && level.getBlockEntity(c.check) != null;
            } else if (level.getBlockEntity(c.check) instanceof KineticBlockEntity be) {
                KineticNetwork network = be.hasNetwork() ? be.getOrCreateNetwork() : null;
                double load = network == null ? 0 : network.calculateStress(), capacity = network == null ? 0 : network.calculateCapacity();
                actual = String.format(Locale.ROOT, "rpm=%.1f load=%.1f capacity=%.1f stopped=%s", be.getTheoreticalSpeed(), load, capacity, be.isOverStressed());
                ok = f.outcome() == Outcome.CONNECTED && near(f.after().load(), load) && near(f.after().capacity(), capacity)
                    && f.overloaded() == be.isOverStressed()
                    && (SPEED_UNKNOWN.contains(block) || near(f.speed(), be.getTheoreticalSpeed()));
            } else
                ok = f.outcome().name().startsWith("BREAKS");
            ok &= (c.expectedHighest < 0 || c.highest == c.expectedHighest) && c.untouched && f.outcome() == c.walked.outcome() && f.joined() == c.walked.joined()
                && near(f.before().load(), c.walked.before().load()) && near(f.before().capacity(), c.walked.before().capacity())
                && near(f.after().load(), c.walked.after().load()) && near(f.after().capacity(), c.walked.after().capacity());
            String line = (ok ? "ok   " : "FAIL ") + c.name + " | forecast " + f + " | walked " + (f.equals(c.walked) ? "same" : c.walked) + " | highest " + c.highest + " | actual " + actual
                + (c.untouched ? "" : " | FORECAST CHANGED THE WORLD");
            if (ok)
                passed.merge(block.split(":")[0], 1, Integer::sum);
            else
                failures.add(line);
            if (block.equals("scenario:"))
                scenarios.add(line);
        }
        try (PrintWriter out = new PrintWriter("report.txt")) {
            out.println("cases: " + cases.size() + ", failed: " + failures.size());
            out.println("passed: " + passed);
            out.println("kinetic blocks: " + kineticBlocks);
            out.println("never connected to a probe: " + neverConnected);
            scenarios.forEach(out::println);
            out.println("--- failures");
            failures.forEach(out::println);
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
        return failures;
    }

    private static boolean near(double a, double b) {
        return Math.abs(a - b) <= 0.01 + Math.abs(b) * 1e-4;
    }

    private Forecast forecast(Placement placement) {
        return Forecaster.forecast(level, placement, NetworkTotals::exact);
    }

    private Map<BlockPos, String> snapshot(BlockPos center) {
        Map<BlockPos, String> snapshot = new HashMap<>();
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-7, -3, -4), center.offset(4, 3, 4)))
            if (level.getBlockEntity(pos) instanceof KineticBlockEntity be) {
                KineticNetwork network = be.hasNetwork() ? be.getOrCreateNetwork() : null;
                snapshot.put(pos.immutable(), level.getBlockState(pos) + " " + be.getTheoreticalSpeed() + " " + be.source + " " + be.network
                    + (network == null ? "" : " " + network.getSize() + " " + network.calculateStress() + " " + network.calculateCapacity()));
            }
        return snapshot;
    }

    private void line(BlockPos start, int length, BlockState state) {
        for (int i = 0; i < length; i++)
            Rigs.set(level, start.east(i), state);
    }

    private void single(String name, BlockPos pos, BlockState state) {
        add(name, new Placement.Single(pos, state), pos, () -> Rigs.set(level, pos, state));
    }

    private void add(String name, Placement placement, BlockPos check, Runnable place) {
        Case c = new Case();
        c.name = name;
        c.placement = Objects.requireNonNull(placement);
        c.check = check;
        c.place = place;
        cases.add(c);
    }

    private BlockPos cell() {
        int index = nextCell++;
        return new BlockPos(index % ROW * GAP, 100, 1000 + index / ROW * GAP);
    }

    /** Builds a running rig and returns the free spot next to it. */
    private BlockPos build(Probe probe) {
        BlockPos o = cell();
        Direction facing = switch (probe) {
            case SHAFT_SIDE, SIDE_COG -> Direction.EAST;
            case SHAFT_ABOVE -> Direction.DOWN;
            default -> Direction.UP;
        };
        BlockPos output = o.relative(facing);
        Rigs.motor(level, o, facing, Rigs.SPEED);
        Rigs.set(level, output, switch (probe) {
            case SMALL_COG, SIDE_COG -> Rigs.cog(facing.getAxis());
            case LARGE_COG -> Rigs.largeCog(facing.getAxis());
            default -> Rigs.shaft(facing.getAxis());
        });
        return switch (probe) {
            case SMALL_COG -> output.east();
            case LARGE_COG -> output.east().south();
            case SIDE_COG -> output.above();
            default -> output.relative(facing);
        };
    }
}
