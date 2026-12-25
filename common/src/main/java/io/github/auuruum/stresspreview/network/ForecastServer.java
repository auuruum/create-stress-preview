package io.github.auuruum.stresspreview.network;

import io.github.auuruum.stresspreview.Platform;
import io.github.auuruum.stresspreview.forecast.Forecaster;
import io.github.auuruum.stresspreview.forecast.NetworkTotals;
import io.github.auuruum.stresspreview.forecast.Placement;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.WeakHashMap;

/** Answers forecast requests. Each loader has its own {@code ForecastNetwork} that carries the packets. */
public final class ForecastServer {
    /** The client never asks more often than this. */
    public static final int MIN_REQUEST_INTERVAL = 2;
    /** Placement helpers can put a block a few blocks away from the one the player aims at. */
    private static final double EXTRA_REACH = 4;

    private static final Map<ServerPlayer, Integer> LAST_REQUEST = new WeakHashMap<>();

    private ForecastServer() {}

    /** Null when the request comes too soon or is out of reach. Must run on the server thread. */
    @Nullable
    static ForecastResponse answer(ServerPlayer player, ForecastRequest request) {
        int now = player.server.getTickCount();
        Integer last = LAST_REQUEST.get(player);
        // One tick of slack, because client and server ticks do not line up
        if (last != null && now - last < MIN_REQUEST_INTERVAL - 1)
            return null;
        LAST_REQUEST.put(player, now);
        if (!isAllowed(player, request.placement()))
            return null;
        return new ForecastResponse(request.id(),
            Forecaster.forecast(player.level(), request.placement(), NetworkTotals::exact),
            Forecaster.highestSpeed(player.level(), request.placement(), NetworkTotals::exact));
    }

    private static boolean isAllowed(ServerPlayer player, Placement placement) {
        if (placement instanceof Placement.Single single)
            return inReach(player, single.pos()) && player.level().getBlockState(single.pos()).canBeReplaced();
        // The forecaster checks the first shaft and the belt length
        if (placement instanceof Placement.Belt belt)
            return inReach(player, belt.second());
        return inReach(player, ((Placement.Speed) placement).pos());
    }

    private static boolean inReach(ServerPlayer player, BlockPos pos) {
        Level level = player.level();
        return level.isLoaded(pos) && Platform.canReach(player, pos, EXTRA_REACH);
    }
}
