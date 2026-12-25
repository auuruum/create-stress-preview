package io.github.auuruum.stresspreview.forecast;

import com.simibubi.create.content.kinetics.KineticNetwork;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import io.github.auuruum.stresspreview.mixin.RotationPropagatorInvoker;
import net.minecraft.network.FriendlyByteBuf;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;

/** Load and capacity of an existing network. */
public record NetworkTotals(double load, double capacity) {
    static final NetworkTotals NONE = new NetworkTotals(0, 0);

    @FunctionalInterface
    public interface Source {
        NetworkTotals of(KineticBlockEntity member);
    }

    void write(FriendlyByteBuf buffer) {
        buffer.writeDouble(load);
        buffer.writeDouble(capacity);
    }

    static NetworkTotals read(FriendlyByteBuf buffer) {
        return new NetworkTotals(buffer.readDouble(), buffer.readDouble());
    }

    /** Create's own totals, including unloaded parts. Only the server has them. */
    public static NetworkTotals exact(KineticBlockEntity member) {
        KineticNetwork network = member.getOrCreateNetwork();
        return new NetworkTotals(network.calculateStress(), network.calculateCapacity());
    }

    /**
     * Adds up every loaded member. Create only syncs totals to the client when a network becomes overstressed or
     * recovers, so the totals stored in client block entities cannot be trusted.
     */
    public static NetworkTotals walked(KineticBlockEntity member) {
        double load = 0, capacity = 0;
        Set<KineticBlockEntity> seen = new HashSet<>();
        ArrayDeque<KineticBlockEntity> queue = new ArrayDeque<>();
        seen.add(member);
        queue.add(member);
        while (!queue.isEmpty()) {
            KineticBlockEntity be = queue.remove();
            load += be.calculateStressApplied() * Math.abs(be.getTheoreticalSpeed());
            if (be.isSource())
                capacity += be.calculateAddedStressCapacity() * Math.abs(be.getGeneratedSpeed());
            for (KineticBlockEntity neighbour : RotationPropagatorInvoker.stressPreview$getConnectedNeighbours(be))
                if (member.network != null && member.network.equals(neighbour.network) && seen.add(neighbour))
                    queue.add(neighbour);
            if (seen.size() > Forecaster.MAX_BLOCKS)
                throw new Forecaster.TooLargeException();
        }
        return new NetworkTotals(load, capacity);
    }
}
