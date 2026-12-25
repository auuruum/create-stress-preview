package io.github.auuruum.stresspreview.network;

import io.github.auuruum.stresspreview.StressPreview;
import io.github.auuruum.stresspreview.forecast.Placement;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record ForecastRequest(int id, Placement placement) implements CustomPacketPayload {
    public static final Type<ForecastRequest> TYPE = new Type<>(StressPreview.id("forecast_request"));
    static final StreamCodec<RegistryFriendlyByteBuf, ForecastRequest> STREAM_CODEC = StreamCodec.composite(
        ByteBufCodecs.VAR_INT, ForecastRequest::id,
        Placement.STREAM_CODEC, ForecastRequest::placement,
        ForecastRequest::new);

    @Override
    public Type<ForecastRequest> type() {
        return TYPE;
    }
}
