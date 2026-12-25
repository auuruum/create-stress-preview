package io.github.auuruum.stresspreview.forecast;

import com.simibubi.create.api.stress.BlockStressValues;
import com.simibubi.create.content.kinetics.belt.item.BeltConnectorItem;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.content.kinetics.base.GeneratingKineticBlockEntity;
import com.simibubi.create.content.kinetics.simpleRelays.ShaftBlock;
import com.simibubi.create.content.kinetics.speedController.SpeedControllerBlockEntity;
import com.simibubi.create.infrastructure.config.AllConfigs;
import io.github.auuruum.stresspreview.StressPreview;
import io.github.auuruum.stresspreview.forecast.Forecast.Outcome;
import io.github.auuruum.stresspreview.mixin.RotationPropagatorInvoker;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.EntityBlock;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Predicts what Create does after a placement or a speed change, for any kinetic block, without a list of known blocks.
 * <p>
 * It replays {@code RotationPropagator.propagateNewSource} on the real block entities, but only touches their plain
 * {@code speed}, {@code source} and {@code network} fields and puts them back before returning. It must therefore run
 * on the thread that owns the level.
 */
public final class Forecaster {
    static final int MAX_BLOCKS = 4096;
    /** Stands in for the id of the network that a placed generator would create. */
    private static final long NEW_NETWORK = Long.MIN_VALUE + 7;

    static final class TooLargeException extends RuntimeException {
        TooLargeException() {
            super("Network is larger than " + MAX_BLOCKS + " blocks", null, false, false);
        }
    }

    private static final class BreaksException extends RuntimeException {
        final BlockPos pos;
        final boolean tooFast;

        BreaksException(BlockPos pos, boolean tooFast) {
            super(null, null, false, false);
            this.pos = pos;
            this.tooFast = tooFast;
        }
    }

    private record Kinetics(float speed, @Nullable BlockPos source, @Nullable Long network) {
        static Kinetics of(KineticBlockEntity be) {
            return new Kinetics(be.getTheoreticalSpeed(), be.source, be.network);
        }

        void applyTo(KineticBlockEntity be) {
            be.setSpeed(speed);
            be.source = source;
            be.network = network;
        }
    }

    private final NetworkTotals.Source totals;
    private final Map<KineticBlockEntity, Kinetics> original = new LinkedHashMap<>();
    private final Set<KineticBlockEntity> placedNeighbours = new LinkedHashSet<>();
    private final Set<KineticBlockEntity> beltPulleys = new LinkedHashSet<>();
    /** The block entity of the placed block. It is not in the level. Null for belts and speed changes. */
    @Nullable
    private KineticBlockEntity placed;
    /** Where the player makes the change. Null for belts, which have two ends. */
    @Nullable
    private BlockPos changed;
    private int steps;

    private Forecaster(NetworkTotals.Source totals) {
        this.totals = totals;
    }

    public static Forecast forecast(Level level, Placement placement, NetworkTotals.Source totals) {
        return new Forecaster(totals).forecast(level, placement);
    }

    /**
     * The fastest setting, in the same direction, that a Rotation Speed Controller can have without overloading the
     * network or breaking a block. 0 when there is none, when the network is too large to search, and for placements.
     */
    public static int highestSpeed(Level level, Placement placement, NetworkTotals.Source totals) {
        if (!(placement instanceof Placement.Speed change))
            return 0;
        Map<Long, NetworkTotals> known = new HashMap<>();
        NetworkTotals.Source cached = member -> known.computeIfAbsent(member.network, id -> totals.of(member));
        int direction = change.speed() < 0 ? -1 : 1, steps = 0;
        int works = 0, fails = AllConfigs.server().kinetics.maxRotationSpeed.get() + 1;
        // Load only grows with speed. The top speed goes first, because most networks can take it.
        for (int next = fails - 1; fails - works > 1; next = (works + fails) / 2) {
            Forecaster forecaster = new Forecaster(cached);
            Forecast forecast = forecaster.forecast(level, new Placement.Speed(change.pos(), next * direction));
            steps += forecaster.steps;
            if (steps > MAX_BLOCKS || forecast.outcome() == Outcome.UNAVAILABLE || forecast.outcome() == Outcome.IDLE)
                return 0;
            if (forecast.outcome() == Outcome.CONNECTED && !forecast.overloaded())
                works = next;
            else
                fails = next;
        }
        return works;
    }

    private Forecast forecast(Level level, Placement placement) {
        try {
            if (placement instanceof Placement.Single single)
                return single(level, single);
            if (placement instanceof Placement.Belt belt)
                return belt(level, belt);
            return speed(level, (Placement.Speed) placement);
        } catch (RuntimeException | LinkageError | StackOverflowError e) {
            // Addon blocks can do anything in their overrides, and like Create's own code this recurses from block to
            // block, which can use up the stack in a huge network. No forecast is better than a crash or a wrong number.
            StressPreview.LOGGER.debug("No forecast for {}", placement, e);
            return Forecast.of(Outcome.UNAVAILABLE, false);
        }
    }

    private Forecast single(Level level, Placement.Single placement) {
        BlockPos pos = placement.pos();
        if (!(placement.state().getBlock() instanceof EntityBlock block)
            || !(block.newBlockEntity(pos, placement.state()) instanceof KineticBlockEntity be))
            return Forecast.of(Outcome.IDLE, false);

        placed = be;
        changed = pos;
        be.setLevel(level);
        placedNeighbours.addAll(neighbours(be));
        boolean variablePower = !placedNeighbours.isEmpty() && be.getGeneratedSpeed() == 0
            && BlockStressValues.getCapacity(placement.state().getBlock()) > 0;
        return simulate(be, variablePower, () -> {
            // Create attaches every new block as a passive one. A generator starts driving afterwards.
            propagate(be);
            float generated = be.getGeneratedSpeed(), received = be.getTheoreticalSpeed();
            if (generated == 0 || be.source != null && generated <= received)
                return;
            if (be.source != null && Math.abs(received) >= Math.abs(generated)) {
                if (Math.signum(received) != Math.signum(generated))
                    throw new BreaksException(pos, false);
                return;
            }
            restore();
            new Kinetics(generated, null, NEW_NETWORK).applyTo(be);
            propagate(be);
        });
    }

    private Forecast belt(Level level, Placement.Belt placement) {
        BlockPos first = placement.first(), second = placement.second();
        if (first.equals(second) || !BeltConnectorItem.validateAxis(level, first) || !BeltConnectorItem.validateAxis(level, second)
            || !BeltConnectorItem.canConnect(level, first, second))
            return Forecast.of(Outcome.IDLE, false);

        BlockPos diff = second.subtract(first);
        BlockPos step = new BlockPos(Integer.signum(diff.getX()), Integer.signum(diff.getY()), Integer.signum(diff.getZ()));
        KineticBlockEntity fastest = null;
        for (BlockPos pos = first; ; pos = pos.offset(step)) {
            if (ShaftBlock.isShaft(level.getBlockState(pos)) && level.getBlockEntity(pos) instanceof KineticBlockEntity shaft) {
                beltPulleys.add(shaft);
                if (fastest == null || Math.abs(shaft.getTheoreticalSpeed()) > Math.abs(fastest.getTheoreticalSpeed()))
                    fastest = shaft;
            }
            if (pos.equals(second))
                break;
        }
        KineticBlockEntity driver = fastest;
        save(driver);
        return simulate(driver, false, () -> propagate(driver));
    }

    /** Same steps as SpeedControllerBlockEntity.updateTargetRotation. */
    private Forecast speed(Level level, Placement.Speed change) {
        if (!(level.getBlockEntity(change.pos()) instanceof SpeedControllerBlockEntity controller) || controller.getTheoreticalSpeed() == 0)
            return Forecast.of(Outcome.IDLE, false);
        changed = change.pos();
        save(controller);
        int current = controller.targetSpeed.value;
        try {
            controller.targetSpeed.value = change.speed();
            return simulate(controller, false, () -> {
                List<GeneratingKineticBlockEntity> generators = new ArrayList<>();
                detach(controller, generators);
                new Kinetics(0, null, null).applyTo(controller);
                propagate(controller);
                generators.forEach(this::reactivate);
            });
        } finally {
            controller.targetSpeed.value = current;
        }
    }

    /** Same as Create's handleRemoved: everything that was driven through this block stops and looks for a new source. */
    private void detach(KineticBlockEntity removed, List<GeneratingKineticBlockEntity> generators) {
        if (removed.getTheoreticalSpeed() == 0)
            return;
        for (KineticBlockEntity neighbour : neighbours(removed))
            if (removed.getBlockPos().equals(neighbour.source))
                clear(neighbour, generators);
    }

    /** Same as Create's propagateMissingSource. */
    private void clear(KineticBlockEntity start, List<GeneratingKineticBlockEntity> generators) {
        BlockPos missing = start.source;
        List<KineticBlockEntity> newSources = new ArrayList<>();
        ArrayDeque<KineticBlockEntity> queue = new ArrayDeque<>(List.of(start));
        while (!queue.isEmpty()) {
            if (++steps > MAX_BLOCKS)
                throw new TooLargeException();
            KineticBlockEntity be = queue.remove();
            save(be);
            if (be.source != null && be.isSource() && be instanceof GeneratingKineticBlockEntity generator)
                generators.add(generator);
            new Kinetics(0, null, null).applyTo(be);
            for (KineticBlockEntity neighbour : neighbours(be)) {
                if (neighbour.getBlockPos().equals(missing) || neighbour.source == null)
                    continue;
                boolean driven = neighbour.source.equals(be.getBlockPos());
                if (!driven || neighbour.isSource())
                    newSources.add(neighbour);
                if (driven)
                    queue.add(neighbour);
            }
        }
        for (KineticBlockEntity source : newSources)
            if (source.source != null || source.isSource()) {
                save(source);
                propagate(source);
                return;
            }
    }

    /** A generator that lost the faster source it followed starts driving again if nothing faster took over. */
    private void reactivate(GeneratingKineticBlockEntity generator) {
        float generated = generator.getGeneratedSpeed();
        if (Math.abs(generator.getTheoreticalSpeed()) >= Math.abs(generated))
            return;
        detach(generator, new ArrayList<>());
        new Kinetics(generated, null, generator.createNetworkId()).applyTo(generator);
        propagate(generator);
    }

    private Forecast simulate(KineticBlockEntity anchor, boolean variablePower, Runnable simulation) {
        Map<KineticBlockEntity, Kinetics> simulated = new LinkedHashMap<>();
        try {
            simulation.run();
            simulated.put(anchor, Kinetics.of(anchor));
            for (KineticBlockEntity be : original.keySet())
                simulated.put(be, Kinetics.of(be));
        } catch (BreaksException e) {
            boolean other = changed != null && !e.pos.equals(changed);
            return Forecast.of(e.tooFast ? other ? Outcome.BREAKS_OTHER_TOO_FAST : Outcome.BREAKS_TOO_FAST
                : other ? Outcome.BREAKS_OTHER_CONFLICT : Outcome.BREAKS_CONFLICT, variablePower);
        } finally {
            restore();
        }

        Kinetics result = simulated.get(anchor);
        if (result.network == null)
            return Forecast.of(Outcome.IDLE, variablePower);

        Set<Long> joined = new HashSet<>();
        KineticBlockEntity host = null;
        boolean hostStays = false;
        double load = 0, capacity = 0;
        for (Map.Entry<KineticBlockEntity, Kinetics> entry : simulated.entrySet()) {
            KineticBlockEntity be = entry.getKey();
            Kinetics was = original.get(be), now = entry.getValue();
            if (!Objects.equals(now.network, result.network)) {
                if (was != null && Objects.equals(was.network, result.network)) {
                    load -= be.calculateStressApplied() * Math.abs(was.speed);
                    if (be.isSource())
                        capacity -= be.calculateAddedStressCapacity() * Math.abs(be.getGeneratedSpeed());
                }
                continue;
            }
            boolean stayed = was != null && Objects.equals(was.network, now.network);
            if (was != null && was.network != null) {
                joined.add(was.network);
                if (host == null || stayed)
                    host = be;
                hostStays |= stayed;
            }
            load += be.calculateStressApplied() * (Math.abs(now.speed) - (stayed ? Math.abs(was.speed) : 0));
            if (!stayed && be.isSource())
                capacity += be.calculateAddedStressCapacity() * Math.abs(be.getGeneratedSpeed());
        }

        NetworkTotals before = host == null ? NetworkTotals.NONE : totals.of(host);
        if (hostStays) {
            load += before.load();
            capacity += before.capacity();
        }
        return new Forecast(Outcome.CONNECTED, result.speed, before, new NetworkTotals(load, capacity), joined.size(), variablePower);
    }

    /** Same order and conditions as Create's propagateNewSource. */
    private void propagate(KineticBlockEntity current) {
        if (++steps > MAX_BLOCKS)
            throw new TooLargeException();
        float maxSpeed = AllConfigs.server().kinetics.maxRotationSpeed.get();
        for (KineticBlockEntity neighbour : neighbours(current)) {
            save(neighbour);
            float currentSpeed = current.getTheoreticalSpeed(), neighbourSpeed = neighbour.getTheoreticalSpeed();
            float outgoing = conveyedSpeed(current, neighbour), incoming = conveyedSpeed(neighbour, current);
            if (outgoing == 0 && incoming == 0)
                continue;
            if (Math.abs(outgoing) > maxSpeed || Math.abs(incoming) > maxSpeed)
                throw new BreaksException(current.getBlockPos(), true);
            if (outgoing != 0 && neighbourSpeed != 0 && Math.signum(outgoing) != Math.signum(neighbourSpeed))
                throw new BreaksException(current.getBlockPos(), false);

            if (Math.abs(incoming) > Math.abs(currentSpeed)) {
                attach(current, neighbour);
                current.setSpeed(conveyedSpeed(neighbour, current));
                propagate(current);
                return;
            }
            if (Math.abs(outgoing) >= Math.abs(neighbourSpeed)) {
                if (current.network == null || current.network.equals(neighbour.network)) {
                    float tolerance = Math.abs(neighbourSpeed) / 256f / 256f;
                    if (Math.abs(outgoing) > Math.abs(neighbourSpeed) + tolerance)
                        throw new BreaksException(current.getBlockPos(), false);
                    continue;
                }
                attach(neighbour, current);
                neighbour.setSpeed(conveyedSpeed(current, neighbour));
                propagate(neighbour);
                continue;
            }
            if (Math.abs(neighbourSpeed - outgoing) <= 1e-4f)
                continue;
            neighbour.setSpeed(outgoing);
            attach(neighbour, current);
            propagate(neighbour);
        }
    }

    private static void attach(KineticBlockEntity be, KineticBlockEntity source) {
        be.source = source.getBlockPos();
        be.network = source.network;
    }

    private List<KineticBlockEntity> neighbours(KineticBlockEntity be) {
        List<KineticBlockEntity> neighbours = RotationPropagatorInvoker.stressPreview$getConnectedNeighbours(be);
        // The level does not know about the placed block or belt yet
        if (placedNeighbours.contains(be))
            neighbours.add(placed);
        if (beltPulleys.contains(be))
            for (KineticBlockEntity pulley : beltPulleys)
                if (pulley != be)
                    neighbours.add(pulley);
        return neighbours;
    }

    private float conveyedSpeed(KineticBlockEntity from, KineticBlockEntity to) {
        if (beltPulleys.contains(from) && beltPulleys.contains(to))
            return from.getTheoreticalSpeed();
        return RotationPropagatorInvoker.stressPreview$getConveyedSpeed(from, to);
    }

    private void save(KineticBlockEntity be) {
        if (be != placed)
            original.computeIfAbsent(be, Kinetics::of);
    }

    private void restore() {
        original.forEach((be, kinetics) -> kinetics.applyTo(be));
    }
}
