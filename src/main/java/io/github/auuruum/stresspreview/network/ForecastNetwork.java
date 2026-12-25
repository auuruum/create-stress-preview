package io.github.auuruum.stresspreview.network;

import io.github.auuruum.stresspreview.client.ForecastTracker;
import io.github.auuruum.stresspreview.forecast.Forecaster;
import io.github.auuruum.stresspreview.forecast.NetworkTotals;
import io.github.auuruum.stresspreview.forecast.Placement;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.Map;
import java.util.WeakHashMap;

public final class ForecastNetwork {
    /** The client never asks more often than this. */
    public static final int MIN_REQUEST_INTERVAL = 2;
    /** Placement helpers can put a block a few blocks away from the one the player aims at. */
    private static final double EXTRA_REACH = 4;

    private static final Map<ServerPlayer, Integer> LAST_REQUEST = new WeakHashMap<>();

    private ForecastNetwork() {}

    public static void register(RegisterPayloadHandlersEvent event) {
        // Optional: the client also works on servers without this mod, and the server accepts clients without it
        event.registrar("1").optional()
            .playToServer(ForecastRequest.TYPE, ForecastRequest.STREAM_CODEC, ForecastNetwork::answer)
            .playToClient(ForecastResponse.TYPE, ForecastResponse.STREAM_CODEC, (response, context) -> ForecastTracker.receive(response));
    }

    private static void answer(ForecastRequest request, IPayloadContext context) {
        if (!(context.player() instanceof ServerPlayer player))
            return;
        int now = player.server.getTickCount();
        Integer last = LAST_REQUEST.get(player);
        // One tick of slack, because client and server ticks do not line up
        if (last != null && now - last < MIN_REQUEST_INTERVAL - 1)
            return;
        LAST_REQUEST.put(player, now);
        if (isAllowed(player, request.placement()))
            context.reply(new ForecastResponse(request.id(),
                Forecaster.forecast(player.level(), request.placement(), NetworkTotals::exact),
                Forecaster.highestSpeed(player.level(), request.placement(), NetworkTotals::exact)));
    }

    private static boolean isAllowed(ServerPlayer player, Placement placement) {
        return switch (placement) {
            case Placement.Single single -> inReach(player, single.pos())
                && player.level().getBlockState(single.pos()).canBeReplaced();
            // The forecaster checks the first shaft and the belt length
            case Placement.Belt belt -> inReach(player, belt.second());
            case Placement.Speed speed -> inReach(player, speed.pos());
        };
    }

    private static boolean inReach(ServerPlayer player, BlockPos pos) {
        Level level = player.level();
        return level.isLoaded(pos) && player.canInteractWithBlock(pos, EXTRA_REACH);
    }
}
