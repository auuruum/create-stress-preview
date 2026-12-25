package io.github.auuruum.stresspreview.network;

import io.github.auuruum.stresspreview.StressPreview;
import io.github.auuruum.stresspreview.client.ForecastTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public final class ForecastNetwork {
    private record Request(ForecastRequest content) implements CustomPacketPayload {
        static final Type<Request> TYPE = newType("forecast_request");
        static final StreamCodec<FriendlyByteBuf, Request> CODEC = StreamCodec.of(
            (buffer, packet) -> packet.content.write(buffer), buffer -> new Request(ForecastRequest.read(buffer)));

        @Override
        public Type<Request> type() {
            return TYPE;
        }
    }

    private record Response(ForecastResponse content) implements CustomPacketPayload {
        static final Type<Response> TYPE = newType("forecast_response");
        static final StreamCodec<FriendlyByteBuf, Response> CODEC = StreamCodec.of(
            (buffer, packet) -> packet.content.write(buffer), buffer -> new Response(ForecastResponse.read(buffer)));

        @Override
        public Type<Response> type() {
            return TYPE;
        }
    }

    private ForecastNetwork() {}

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> newType(String name) {
        return new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(StressPreview.ID, name));
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        // Optional: the client also works on servers without this mod, and the server accepts clients without it
        event.registrar("1").optional()
            .playToServer(Request.TYPE, Request.CODEC, (packet, context) -> {
                ForecastResponse response = context.player() instanceof ServerPlayer player ? ForecastServer.answer(player, packet.content) : null;
                if (response != null)
                    context.reply(new Response(response));
            })
            .playToClient(Response.TYPE, Response.CODEC, (packet, context) -> ForecastTracker.receive(packet.content));
    }

    /** Only for the client. */
    public static boolean serverHasMod() {
        return Minecraft.getInstance().getConnection().hasChannel(Request.TYPE);
    }

    public static void send(ForecastRequest request) {
        PacketDistributor.sendToServer(new Request(request));
    }
}
