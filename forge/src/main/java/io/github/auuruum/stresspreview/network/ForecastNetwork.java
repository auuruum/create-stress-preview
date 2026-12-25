package io.github.auuruum.stresspreview.network;

import io.github.auuruum.stresspreview.StressPreview;
import io.github.auuruum.stresspreview.client.ForecastTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

public final class ForecastNetwork {
    private static final String VERSION = "1";
    // Optional: the client also works on servers without this mod, and the server accepts clients without it
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(new ResourceLocation(StressPreview.ID, "main"),
        () -> VERSION, NetworkRegistry.acceptMissingOr(VERSION), NetworkRegistry.acceptMissingOr(VERSION));

    private ForecastNetwork() {}

    public static void register() {
        CHANNEL.messageBuilder(ForecastRequest.class, 0, NetworkDirection.PLAY_TO_SERVER)
            .encoder(ForecastRequest::write).decoder(ForecastRequest::read)
            .consumerMainThread((request, context) -> {
                ServerPlayer player = context.get().getSender();
                ForecastResponse response = player == null ? null : ForecastServer.answer(player, request);
                if (response != null)
                    CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), response);
            }).add();
        CHANNEL.messageBuilder(ForecastResponse.class, 1, NetworkDirection.PLAY_TO_CLIENT)
            .encoder(ForecastResponse::write).decoder(ForecastResponse::read)
            .consumerMainThread((response, context) -> ForecastTracker.receive(response)).add();
    }

    /** Only for the client. */
    public static boolean serverHasMod() {
        return CHANNEL.isRemotePresent(Minecraft.getInstance().getConnection().getConnection());
    }

    public static void send(ForecastRequest request) {
        CHANNEL.sendToServer(request);
    }
}
