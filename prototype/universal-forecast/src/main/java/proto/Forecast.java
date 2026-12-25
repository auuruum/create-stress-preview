package proto;

import com.simibubi.create.content.kinetics.KineticNetwork;
import com.simibubi.create.content.kinetics.RotationPropagator;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.infrastructure.config.AllConfigs;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.*;

/**
 * PROTOTYPE. Predicts what Create would do if `state` appeared at `pos`, without a list of known blocks.
 * Port of RotationPropagator.propagateNewSource. It runs on the real block entities but only touches the
 * plain `speed` / `source` / `network` fields, and puts them back before returning.
 */
public final class Forecast {
    public enum Kind { OK, NOT_CONNECTED, BREAKS, UNAVAILABLE }

    public record Result(Kind kind, float speed, double stressBefore, double capacityBefore,
                         double stress, double capacity, String note) {
        boolean overstressed() { return capacity < stress; }
    }

    private static final Method NEIGHBOURS = method("getConnectedNeighbours", KineticBlockEntity.class);
    private static final Method CONVEYED = method("getConveyedSpeed", KineticBlockEntity.class, KineticBlockEntity.class);
    private static final long GHOST = Long.MIN_VALUE + 7;

    private static final class Broken extends RuntimeException {
        final BlockPos pos;
        Broken(BlockPos pos) { super(null, null, false, false); this.pos = pos; }
    }
    private record Saved(float speed, BlockPos source, Long network) {}

    private final Map<KineticBlockEntity, Saved> saved = new LinkedHashMap<>();
    private int steps;
    private KineticBlockEntity ghost;
    private final Set<KineticBlockEntity> ghostNeighbours = new LinkedHashSet<>();

    public static Result of(Level level, BlockPos pos, BlockState state) {
        try {
            return new Forecast().run(level, pos, state);
        } catch (Throwable t) {
            return new Result(Kind.UNAVAILABLE, 0, 0, 0, 0, 0, t.toString());
        }
    }

    private Result run(Level level, BlockPos pos, BlockState state) throws Exception {
        BlockEntity be = state.getBlock() instanceof EntityBlock eb ? eb.newBlockEntity(pos, state) : null;
        if (!(be instanceof KineticBlockEntity g))
            return new Result(Kind.UNAVAILABLE, 0, 0, 0, 0, 0, "no kinetic block entity");
        ghost = g;
        ghost.setLevel(level);

        List<KineticBlockEntity> neighbours = neighbours(ghost);
        ghostNeighbours.addAll(neighbours);
        try {
            for (KineticBlockEntity n : neighbours) save(n);
            // Create attaches every new block as a passive one first; a generator starts driving afterwards
            propagate(ghost);
            float generated = ghost.getGeneratedSpeed(), given = ghost.getTheoreticalSpeed();
            if (generated != 0 && (ghost.source == null || generated > given)) {
                if (ghost.source != null && Math.abs(given) >= Math.abs(generated)) {
                    if (Math.signum(given) != Math.signum(generated)) throw new Broken(pos);
                } else {
                    restore();
                    ghost.source = null;
                    ghost.setSpeed(generated);
                    ghost.network = GHOST;
                    propagate(ghost);
                }
            }
        } catch (Broken b) {
            restore();
            return new Result(Kind.BREAKS, 0, 0, 0, 0, 0, b.pos.equals(pos) ? "itself" : "other " + b.pos);
        } finally {
            // Totals need the simulated speeds, so they are computed below from a snapshot
            snapshot(ghost);
            restore();
        }
        if (ghost.network == null)
            return new Result(Kind.NOT_CONNECTED, 0, 0, 0, 0, 0, neighbours.isEmpty() ? "no neighbours" : "nothing spins");

        double stress = 0, capacity = 0, stressBefore = 0, capacityBefore = 0;
        if (ghost.network != GHOST) {
            KineticNetwork net = networkOf(ghost.network);
            stress = stressBefore = net.calculateStress();
            capacity = capacityBefore = net.calculateCapacity();
        }
        for (Map.Entry<KineticBlockEntity, Saved> e : after.entrySet()) {
            KineticBlockEntity member = e.getKey();
            Saved now = e.getValue(), was = saved.get(member);
            boolean isGhost = member == ghost;
            if (!Objects.equals(now.network, ghost.network)) continue;
            float impact = member.calculateStressApplied();
            boolean stayed = !isGhost && Objects.equals(was.network, now.network);
            stress += impact * (Math.abs(now.speed) - (stayed ? Math.abs(was.speed) : 0));
            if (!stayed && member.isSource())
                capacity += member.calculateAddedStressCapacity() * Math.abs(member.getGeneratedSpeed());
        }
        return new Result(Kind.OK, ghost.getTheoreticalSpeed(), stressBefore, capacityBefore, stress, capacity, "moved=" + (after.size() - 1));
    }

    private void propagate(KineticBlockEntity cur) throws Exception {
        if (++steps > 4096) throw new IllegalStateException("network too large");
        float max = AllConfigs.server().kinetics.maxRotationSpeed.get();
        for (KineticBlockEntity n : neighbours(cur)) {
            save(n);
            float curSpeed = cur.getTheoreticalSpeed(), nSpeed = n.getTheoreticalSpeed();
            float out = conveyed(cur, n), in = conveyed(n, cur);
            if (out == 0 && in == 0) continue;
            boolean incompatible = Math.signum(out) != Math.signum(nSpeed) && out != 0 && nSpeed != 0;
            if (Math.abs(out) > max || Math.abs(in) > max || incompatible) throw new Broken(cur.getBlockPos());

            if (Math.abs(in) > Math.abs(curSpeed)) {
                attach(cur, n);
                cur.setSpeed(conveyed(n, cur));
                propagate(cur);
                return;
            }
            if (Math.abs(out) >= Math.abs(nSpeed)) {
                if (cur.network == null || cur.network.equals(n.network)) {
                    if (Math.abs(out) > Math.abs(nSpeed) + Math.abs(nSpeed) / 256f / 256f) throw new Broken(cur.getBlockPos());
                    continue;
                }
                if (cur.source != null && cur.source.equals(n.getBlockPos())) throw new IllegalStateException("source flip");
                attach(n, cur);
                n.setSpeed(conveyed(cur, n));
                propagate(n);
                continue;
            }
            if (Math.abs(n.getTheoreticalSpeed() - out) <= 1e-4f) continue;
            n.setSpeed(out);
            attach(n, cur);
            propagate(n);
        }
    }

    private static void attach(KineticBlockEntity be, KineticBlockEntity source) {
        be.source = source.getBlockPos();
        be.network = source.network;
    }

    private final Map<KineticBlockEntity, Saved> after = new LinkedHashMap<>();
    private void snapshot(KineticBlockEntity ghost) {
        after.put(ghost, new Saved(ghost.getTheoreticalSpeed(), ghost.source, ghost.network));
        for (KineticBlockEntity be : saved.keySet())
            if (be != ghost) after.put(be, new Saved(be.getTheoreticalSpeed(), be.source, be.network));
    }
    private void save(KineticBlockEntity be) {
        saved.computeIfAbsent(be, b -> new Saved(b.getTheoreticalSpeed(), b.source, b.network));
    }
    private void restore() {
        saved.forEach((be, s) -> { be.setSpeed(s.speed); be.source = s.source; be.network = s.network; });
    }

    private KineticNetwork networkOf(Long id) {
        for (KineticBlockEntity be : saved.keySet())
            if (be != ghost && id.equals(be.network)) return be.getOrCreateNetwork();
        throw new IllegalStateException("network " + id + " not found");
    }

    @SuppressWarnings("unchecked")
    private List<KineticBlockEntity> neighbours(KineticBlockEntity be) throws Exception {
        List<KineticBlockEntity> list = (List<KineticBlockEntity>) call(NEIGHBOURS, be);
        // The level does not contain the ghost, so its neighbours cannot see it on their own
        if (ghostNeighbours.contains(be)) list.add(ghost);
        return list;
    }
    private static float conveyed(KineticBlockEntity a, KineticBlockEntity b) throws Exception {
        return (float) call(CONVEYED, a, b);
    }
    private static Object call(Method m, Object... args) throws Exception {
        try { return m.invoke(null, args); }
        catch (InvocationTargetException e) { throw e.getCause() instanceof Exception x ? x : e; }
    }
    private static Method method(String name, Class<?>... args) {
        try {
            Method m = RotationPropagator.class.getDeclaredMethod(name, args);
            m.setAccessible(true);
            return m;
        } catch (NoSuchMethodException e) { throw new ExceptionInInitializerError(e); }
    }
}
