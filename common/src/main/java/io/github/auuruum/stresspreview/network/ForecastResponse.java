package io.github.auuruum.stresspreview.network;

import io.github.auuruum.stresspreview.forecast.Forecast;
import net.minecraft.network.FriendlyByteBuf;

/**
 * @param id           the id of the {@link ForecastRequest} this answers
 * @param highestSpeed see {@link io.github.auuruum.stresspreview.forecast.Forecaster#highestSpeed}
 */
public record ForecastResponse(int id, Forecast forecast, int highestSpeed) {
    public void write(FriendlyByteBuf buffer) {
        buffer.writeVarInt(id);
        forecast.write(buffer);
        buffer.writeVarInt(highestSpeed);
    }

    public static ForecastResponse read(FriendlyByteBuf buffer) {
        return new ForecastResponse(buffer.readVarInt(), Forecast.read(buffer), buffer.readVarInt());
    }
}
