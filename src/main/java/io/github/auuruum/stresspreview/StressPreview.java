package io.github.auuruum.stresspreview;

import com.mojang.logging.LogUtils;
import io.github.auuruum.stresspreview.network.ForecastNetwork;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import org.slf4j.Logger;

@Mod(StressPreview.ID)
public final class StressPreview {
    public static final String ID = "create_stress_preview";
    public static final Logger LOGGER = LogUtils.getLogger();

    public StressPreview(IEventBus modBus) {
        modBus.addListener(ForecastNetwork::register);
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(ID, path);
    }
}
