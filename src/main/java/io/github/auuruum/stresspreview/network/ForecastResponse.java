package io.github.auuruum.stresspreview.network;

import io.github.auuruum.stresspreview.StressPreview;
import io.github.auuruum.stresspreview.forecast.Forecast;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * @param id           the id of the {@link ForecastRequest} this answers
 * @param highestSpeed see {@link io.github.auuruum.stresspreview.forecast.Forecaster#highestSpeed}
 */
public record ForecastResponse(int id, Forecast forecast, int highestSpeed) implements CustomPacketPayload {
    public static final Type<ForecastResponse> TYPE = new Type<>(StressPreview.id("forecast_response"));
    static final StreamCodec<RegistryFriendlyByteBuf, ForecastResponse> STREAM_CODEC = StreamCodec.composite(
        ByteBufCodecs.VAR_INT, ForecastResponse::id,
        Forecast.STREAM_CODEC, ForecastResponse::forecast,
        ByteBufCodecs.VAR_INT, ForecastResponse::highestSpeed,
        ForecastResponse::new);

    @Override
    public Type<ForecastResponse> type() {
        return TYPE;
    }
}
