package io.github.auuruum.stresspreview;

import io.github.auuruum.stresspreview.network.ForecastNetwork;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;

@Mod(StressPreview.ID)
public final class StressPreviewMod {
    public StressPreviewMod(IEventBus modBus) {
        modBus.addListener(ForecastNetwork::register);
    }
}
