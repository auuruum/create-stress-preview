package proto;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.KineticNetwork;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.scrollValue.ScrollValueBehaviour;
import com.simibubi.create.infrastructure.config.AllConfigs;
import com.simibubi.create.infrastructure.config.CStress;
import net.createmod.catnip.placement.IPlacementHelper;
import net.createmod.catnip.placement.PlacementHelpers;
import net.createmod.catnip.placement.PlacementOffset;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Direction.Axis;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.io.PrintWriter;
import java.util.*;

/** PROTOTYPE. Forecast first, then really place the block, then compare with what Create did. */
@GameTestHolder("csp_proto")
@PrefixGameTestTemplate(false)
public class ForecastTest {
    static final int GAP = 7, ROW = 40, SPEED = 64;

    static final class Cell {
        String name; BlockPos target; BlockState state; Forecast.Result predicted; Runnable place; boolean restored = true;
    }
    enum Probe { SHAFT_SIDE, SHAFT_BELOW, SHAFT_ABOVE, SMALL_COG, LARGE_COG, SIDE_COG }

    static ServerLevel level;
    static int nextCell;
    static final List<Cell> cells = new ArrayList<>();
    static final List<String> skipped = new ArrayList<>();
    static final Map<String, Integer> kineticPerMod = new TreeMap<>();

    @GameTest(template = "empty", timeoutTicks = 4000)
    public static void everything(GameTestHelper helper) throws Exception {
        level = helper.getLevel();
        setMotorCapacity(32); // 64 RPM -> 2048 SU
        for (int cx = -1; cx <= ROW * GAP / 16 + 1; cx++)
            for (int cz = 60; cz <= 60 + 20; cz++) { level.setChunkForced(cx, cz, true); level.getChunk(cx, cz); }

        Map<Probe, BlockPos> samples = new EnumMap<>(Probe.class);
        helper.runAtTickTime(5, () -> { for (Probe p : Probe.values()) samples.put(p, rig(p, cell())); });
        helper.runAtTickTime(40, () -> { try { catalogue(samples); scenarios(); } catch (Exception e) { throw new RuntimeException(e); } });
        helper.runAtTickTime(100, () -> {
            for (Cell c : cells) {
                Map<BlockPos, String> before = dump(c.target);
                c.predicted = Forecast.of(level, c.target, c.state);
                c.restored = before.equals(dump(c.target));
            }
            for (Cell c : cells) c.place.run();
        });
        helper.runAtTickTime(140, () -> { report(); helper.succeed(); });
    }

    static void catalogue(Map<Probe, BlockPos> samples) {
        for (Block block : BuiltInRegistries.BLOCK) {
            ResourceLocation id = BuiltInRegistries.BLOCK.getKey(block);
            if (!(block instanceof EntityBlock eb)) continue;
            try {
                if (!(eb.newBlockEntity(BlockPos.ZERO, block.defaultBlockState()) instanceof KineticBlockEntity)) continue;
            } catch (Throwable t) { skipped.add(id + " constructor: " + t); continue; }
            kineticPerMod.merge(id.getNamespace(), 1, Integer::sum);
            int connected = 0;
            for (Probe p : Probe.values()) {
                int taken = 0;
                for (BlockState s : block.getStateDefinition().getPossibleStates()) {
                    if (!placeable(block.defaultBlockState(), s)) continue;
                    Forecast.Result r = Forecast.of(level, samples.get(p), s);
                    if (r.kind() == Forecast.Kind.UNAVAILABLE) { skipped.add(id + " unavailable: " + r.note()); break; }
                    if (r.kind() == Forecast.Kind.NOT_CONNECTED || taken >= 6) continue;
                    taken++; connected++;
                    BlockPos t = rig(p, cell());
                    add(id + " " + p + " " + s.getValues(), t, s, () -> level.setBlock(t, s, 3));
                }
            }
            if (connected == 0) skipped.add(id + " never connects to the probes");
        }
    }

    /** Only orientation may differ from the default state; items never place e.g. a half-charged battery. */
    static boolean placeable(BlockState def, BlockState s) {
        for (var prop : s.getProperties()) {
            boolean orientation = prop.getValueClass() == Direction.class || prop.getValueClass() == Axis.class || prop.getName().contains("axis");
            if (!orientation && !s.getValue(prop).equals(def.getValue(prop))) return false;
        }
        return true;
    }

    static void scenarios() {
        BlockState shaftX = AllBlocks.SHAFT.getDefaultState().setValue(BlockStateProperties.AXIS, Axis.X);
        BlockState pressX = AllBlocks.MECHANICAL_PRESS.getDefaultState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST);
        // 4 presses = exactly 100%, the 5th overloads
        for (int n : new int[]{3, 4}) {
            BlockPos o = cell(); motor(o, Direction.EAST, SPEED);
            for (int i = 1; i <= n; i++) level.setBlock(o.east(i), pressX, 3);
            BlockPos t = o.east(n + 1);
            add("SCENARIO press number " + (n + 1), t, pressX, () -> level.setBlock(t, pressX, 3));
        }
        // a shaft that wakes up a dead line of 3 presses
        { BlockPos o = cell(); motor(o, Direction.EAST, SPEED); level.setBlock(o.east(), shaftX, 3);
          for (int i = 3; i <= 5; i++) level.setBlock(o.east(i), pressX, 3);
          BlockPos t = o.east(2); add("SCENARIO shaft wakes dead line", t, shaftX, () -> level.setBlock(t, shaftX, 3)); }
        // a shaft that joins two powered networks
        for (int other : new int[]{SPEED, -SPEED, 32, -32, 128, -128}) {
            BlockPos o = cell(); motor(o, Direction.EAST, SPEED); level.setBlock(o.east(), pressX, 3);
            level.setBlock(o.east(3), pressX, 3); motor(o.east(4), Direction.WEST, other);
            BlockPos t = o.east(2); add("SCENARIO join two networks, other motor " + other, t, shaftX, () -> level.setBlock(t, shaftX, 3)); }
        // a 16 RPM motor added to slower, equal and faster networks
        for (int other : new int[]{8, -8, 16, -16, 64, -64}) {
            BlockPos o = cell(); motor(o, Direction.EAST, other); level.setBlock(o.east(), pressX, 3); level.setBlock(o.east(2), pressX, 3);
            BlockPos t = o.east(3); BlockState m = AllBlocks.CREATIVE_MOTOR.getDefaultState().setValue(BlockStateProperties.FACING, Direction.WEST);
            add("SCENARIO add 16 RPM motor to " + other + " RPM network", t, m, () -> level.setBlock(t, m, 3)); }
        // a motor on a dead line
        { BlockPos o = cell(); level.setBlock(o.east(), pressX, 3); level.setBlock(o.east(2), pressX, 3); BlockPos t = o.east(3);
          BlockState m = AllBlocks.CREATIVE_MOTOR.getDefaultState().setValue(BlockStateProperties.FACING, Direction.WEST);
          add("SCENARIO add motor to dead line", t, m, () -> level.setBlock(t, m, 3)); }
        // gearbox feeding dead presses on both sides
        { BlockPos o = cell(); motor(o, Direction.EAST, SPEED);
          BlockState pressZ = pressX.setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH);
          BlockPos t = o.east(); level.setBlock(t.north(), pressZ, 3); level.setBlock(t.south(), pressZ, 3);
          BlockState box = AllBlocks.GEARBOX.getDefaultState().setValue(BlockStateProperties.AXIS, Axis.Y);
          add("SCENARIO gearbox wakes two presses", t, box, () -> level.setBlock(t, box, 3)); }
        // small cog closing a triangle-like loop of cogs: 2x2 square is fine, both neighbours turn the same way
        { BlockPos o = cell(); motor(o, Direction.UP, SPEED);
          BlockState cog = AllBlocks.COGWHEEL.getDefaultState().setValue(BlockStateProperties.AXIS, Axis.Y);
          BlockPos a = o.above(); level.setBlock(a, cog, 3); level.setBlock(a.east(), cog, 3); level.setBlock(a.south(), cog, 3);
          BlockPos t = a.east().south(); add("SCENARIO cog closes a 2x2 loop", t, cog, () -> level.setBlock(t, cog, 3)); }
        // real clicks: does the predicted block state match what the item places?
        click("SCENARIO click press on shaft end", AllBlocks.MECHANICAL_PRESS.asStack(), Probe.SHAFT_SIDE, Direction.EAST);
        click("SCENARIO click large cog on small cog", AllBlocks.LARGE_COGWHEEL.asStack(), Probe.SMALL_COG, Direction.EAST);
        click("SCENARIO click small cog on small cog", AllBlocks.COGWHEEL.asStack(), Probe.SMALL_COG, Direction.EAST);
        click("SCENARIO click shaft on shaft end", AllBlocks.SHAFT.asStack(), Probe.SHAFT_SIDE, Direction.EAST);
    }

    static void click(String name, ItemStack stack, Probe probe, Direction face) {
        BlockPos rigTarget = rig(probe, cell());
        BlockPos clicked = rigTarget.west();
        var player = FakePlayerFactory.getMinecraft(level);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        player.setPos(Vec3.atCenterOf(rigTarget).add(3, 0, 0));
        player.setYRot(90);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(clicked).relative(face, .5).add(0, .3, .2), face, clicked, false);
        Block block = Block.byItem(stack.getItem());
        BlockPos pos = null; BlockState state = null;
        BlockState at = level.getBlockState(clicked);
        for (IPlacementHelper h : PlacementHelpers.getHelpersView()) {
            if (!h.matchesItem(stack) || !h.matchesState(at)) continue;
            PlacementOffset off = h.getOffset(player, level, at, clicked, hit);
            if (!off.isSuccessful()) continue;
            pos = off.getBlockPos(); state = off.getTransform().apply(block.defaultBlockState()); break;
        }
        if (pos == null) {
            BlockPlaceContext ctx = new BlockPlaceContext(player, InteractionHand.MAIN_HAND, stack, hit);
            pos = ctx.getClickedPos(); state = block.getStateForPlacement(ctx);
        }
        add(name, pos, state, () -> {
            player.setItemInHand(InteractionHand.MAIN_HAND, stack);
            player.setPos(Vec3.atCenterOf(rigTarget).add(3, 0, 0));
            player.setYRot(90);
            player.gameMode.useItemOn(player, level, stack, InteractionHand.MAIN_HAND, hit);
        });
    }

    static void report() {
        int good = 0; List<String> bad = new ArrayList<>(), lines = new ArrayList<>(), pop = new ArrayList<>();
        Map<String, int[]> perMod = new TreeMap<>(); int notRestored = 0;
        for (Cell c : cells) {
            if (!c.restored) notRestored++;
            Forecast.Result p = c.predicted;
            BlockState now = level.getBlockState(c.target);
            boolean alive = now.getBlock() == c.state.getBlock();
            String actual; boolean ok;
            if (!alive) {
                actual = "GONE"; ok = p.kind() == Forecast.Kind.BREAKS;
                if (!ok && !c.state.canSurvive(level, c.target)) { pop.add(c.name); continue; }
            } else if (level.getBlockEntity(c.target) instanceof KineticBlockEntity be && be.hasNetwork()) {
                KineticNetwork n = be.getOrCreateNetwork();
                float st = n.calculateStress(), cap = n.calculateCapacity();
                actual = String.format(Locale.ROOT, "rpm=%.1f stress=%.1f cap=%.1f over=%s", be.getTheoreticalSpeed(), st, cap, be.isOverStressed());
                ok = p.kind() == Forecast.Kind.OK && near(p.speed(), be.getTheoreticalSpeed()) && near(p.stress(), st)
                    && near(p.capacity(), cap) && p.overstressed() == be.isOverStressed() && now.getValues().equals(c.state.getValues()) | !c.name.contains("click");
            } else { actual = "no network"; ok = p.kind() == Forecast.Kind.NOT_CONNECTED; }
            String line = String.format(Locale.ROOT, "%s | predicted %s rpm=%.1f stress=%.1f->%.1f cap=%.1f->%.1f over=%s %s | actual %s", c.name, p.kind(),
                p.speed(), p.stressBefore(), p.stress(), p.capacityBefore(), p.capacity(), p.overstressed(), p.note(), actual);
            int[] m = perMod.computeIfAbsent(c.name.split("[: ]")[0], k -> new int[2]);
            m[ok ? 0 : 1]++;
            if (ok) good++; else bad.add(line);
            if (c.name.startsWith("SCENARIO")) lines.add((ok ? "OK   " : "BAD  ") + line);
        }
        try (PrintWriter w = new PrintWriter("report.txt")) {
            w.println("cells=" + cells.size() + " good=" + good + " bad=" + bad.size() + " poppedOff=" + pop.size() + " worldChangedByForecast=" + notRestored);
            w.println("kinetic blocks per mod: " + kineticPerMod);
            perMod.forEach((k, v) -> w.println("  " + k + ": good=" + v[0] + " bad=" + v[1]));
            Set<String> loads = new TreeSet<>();
            for (Cell c : cells) if (com.simibubi.create.api.stress.BlockStressValues.getImpact(c.state.getBlock()) > 0) loads.add(BuiltInRegistries.BLOCK.getKey(c.state.getBlock()).toString());
            w.println("blocks with SU impact tested: " + loads.size() + " " + loads);
            w.println("\n== scenarios"); lines.forEach(w::println);
            w.println("\n== mismatches"); bad.forEach(w::println);
            w.println("\n== skipped"); new LinkedHashSet<>(skipped).forEach(w::println);
            w.println("\n== popped off"); pop.forEach(w::println);
        } catch (Exception e) { throw new RuntimeException(e); }
    }

    static boolean near(double a, double b) { return Math.abs(a - b) <= 0.01 + Math.abs(b) * 1e-4; }

    static void add(String name, BlockPos t, BlockState s, Runnable place) {
        Cell c = new Cell(); c.name = name; c.target = t; c.state = s; c.place = place; cells.add(c);
    }
    static BlockPos cell() { int i = nextCell++; return new BlockPos((i % ROW) * GAP, 100, 1000 + (i / ROW) * GAP); }

    static BlockPos rig(Probe p, BlockPos o) {
        switch (p) {
            case SHAFT_SIDE: motor(o, Direction.EAST, SPEED); shaft(o.east(), Axis.X); return o.east(2);
            case SHAFT_BELOW: motor(o, Direction.UP, SPEED); shaft(o.above(), Axis.Y); return o.above(2);
            case SHAFT_ABOVE: motor(o, Direction.DOWN, SPEED); shaft(o.below(), Axis.Y); return o.below(2);
            case SMALL_COG: motor(o, Direction.UP, SPEED);
                level.setBlock(o.above(), AllBlocks.COGWHEEL.getDefaultState().setValue(BlockStateProperties.AXIS, Axis.Y), 3); return o.above().east();
            case SIDE_COG: motor(o, Direction.EAST, SPEED);
                level.setBlock(o.east(), AllBlocks.COGWHEEL.getDefaultState().setValue(BlockStateProperties.AXIS, Axis.X), 3); return o.east().above();
            default: motor(o, Direction.UP, SPEED);
                level.setBlock(o.above(), AllBlocks.LARGE_COGWHEEL.getDefaultState().setValue(BlockStateProperties.AXIS, Axis.Y), 3); return o.above().east().south();
        }
    }
    static void shaft(BlockPos p, Axis a) { level.setBlock(p, AllBlocks.SHAFT.getDefaultState().setValue(BlockStateProperties.AXIS, a), 3); }
    static void motor(BlockPos p, Direction d, int speed) {
        level.setBlock(p, AllBlocks.CREATIVE_MOTOR.getDefaultState().setValue(BlockStateProperties.FACING, d), 3);
        ((SmartBlockEntity) level.getBlockEntity(p)).getBehaviour(ScrollValueBehaviour.TYPE).setValue(speed);
    }
    static Map<BlockPos, String> dump(BlockPos t) {
        Map<BlockPos, String> m = new HashMap<>();
        for (BlockPos p : BlockPos.betweenClosed(t.offset(-3, -3, -3), t.offset(3, 3, 3)))
            if (level.getBlockEntity(p) instanceof KineticBlockEntity be) {
                String net = "";
                if (be.hasNetwork()) { KineticNetwork n = be.getOrCreateNetwork(); net = n.getSize() + "/" + n.calculateStress() + "/" + n.calculateCapacity(); }
                m.put(p.immutable(), be.getTheoreticalSpeed() + " " + be.source + " " + be.network + " " + net + " " + level.getBlockState(p));
            }
        return m;
    }
    @SuppressWarnings("unchecked")
    static void setMotorCapacity(double v) throws Exception {
        var f = CStress.class.getDeclaredField("capacities"); f.setAccessible(true);
        var map = (Map<ResourceLocation, ModConfigSpec.ConfigValue<Double>>) f.get(AllConfigs.server().kinetics.stressValues);
        map.get(AllBlocks.CREATIVE_MOTOR.getId()).set(v);
    }
}
