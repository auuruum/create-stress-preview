package io.github.auuruum.stresspreview.network;

import io.github.auuruum.stresspreview.forecast.Placement;
import net.minecraft.network.FriendlyByteBuf;

public record ForecastRequest(int id, Placement placement) {
    public void write(FriendlyByteBuf buffer) {
        buffer.writeVarInt(id);
        placement.write(buffer);
    }

    public static ForecastRequest read(FriendlyByteBuf buffer) {
        return new ForecastRequest(buffer.readVarInt(), Placement.read(buffer));
    }
}
