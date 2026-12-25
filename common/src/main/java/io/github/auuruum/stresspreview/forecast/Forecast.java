package io.github.auuruum.stresspreview.forecast;

import net.minecraft.network.FriendlyByteBuf;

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

    public void write(FriendlyByteBuf buffer) {
        buffer.writeVarInt(outcome.ordinal());
        buffer.writeFloat(speed);
        before.write(buffer);
        after.write(buffer);
        buffer.writeVarInt(joined);
        buffer.writeBoolean(variablePower);
    }

    public static Forecast read(FriendlyByteBuf buffer) {
        return new Forecast(Outcome.values()[buffer.readVarInt()], buffer.readFloat(), NetworkTotals.read(buffer), NetworkTotals.read(buffer),
            buffer.readVarInt(), buffer.readBoolean());
    }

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
