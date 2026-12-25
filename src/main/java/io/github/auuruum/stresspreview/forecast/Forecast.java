package io.github.auuruum.stresspreview.forecast;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * The expected state of a network after a placement.
 *
 * @param before        totals of the network that takes in the placed block
 * @param after         totals once everything is connected
 * @param joined        how many separate networks end up as one
 * @param variablePower the block generates SU, but how much is only known once it runs
 */
public record Forecast(Outcome outcome, float speed, NetworkTotals before, NetworkTotals after, int joined, boolean variablePower) {
    public enum Outcome {
        CONNECTED,
        /** Nothing nearby would turn it. */
        IDLE,
        BREAKS_CONFLICT,
        BREAKS_TOO_FAST,
        /** Create would destroy another block instead of the placed one. */
        BREAKS_OTHER_CONFLICT,
        BREAKS_OTHER_TOO_FAST,
        /** The block does not follow Create's rules, or the network is too large. */
        UNAVAILABLE
    }

    private static final StreamCodec<ByteBuf, NetworkTotals> TOTALS_CODEC = StreamCodec.composite(
        ByteBufCodecs.DOUBLE, NetworkTotals::load,
        ByteBufCodecs.DOUBLE, NetworkTotals::capacity,
        NetworkTotals::new);

    public static final StreamCodec<ByteBuf, Forecast> STREAM_CODEC = StreamCodec.composite(
        ByteBufCodecs.idMapper(i -> Outcome.values()[i], Outcome::ordinal), Forecast::outcome,
        ByteBufCodecs.FLOAT, Forecast::speed,
        TOTALS_CODEC, Forecast::before,
        TOTALS_CODEC, Forecast::after,
        ByteBufCodecs.VAR_INT, Forecast::joined,
        ByteBufCodecs.BOOL, Forecast::variablePower,
        Forecast::new);

    static Forecast of(Outcome outcome, boolean variablePower) {
        return new Forecast(outcome, 0, NetworkTotals.NONE, NetworkTotals.NONE, 0, variablePower);
    }

    public boolean overloaded() {
        return overloaded(after);
    }

    public boolean overloadedBefore() {
        return overloaded(before);
    }

    /** Exactly 100% still runs, same as in Create. Totals are compared as floats because Create stores floats. */
    private static boolean overloaded(NetworkTotals totals) {
        return (float) totals.capacity() < (float) totals.load();
    }

    /** False for placements that leave the network as it is, such as one more shaft at the end of a line. */
    public boolean changesNetwork() {
        return switch (outcome) {
            case CONNECTED -> joined > 1 || variablePower || !before.equals(after);
            case IDLE -> false;
            default -> true;
        };
    }
}
