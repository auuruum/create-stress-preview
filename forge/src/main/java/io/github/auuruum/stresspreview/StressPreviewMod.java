package io.github.auuruum.stresspreview;

import io.github.auuruum.stresspreview.client.StressPreviewClient;
import io.github.auuruum.stresspreview.network.ForecastNetwork;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;

@Mod(StressPreview.ID)
public final class StressPreviewMod {
    public StressPreviewMod() {
        ForecastNetwork.register();
        if (FMLEnvironment.dist.isClient())
            StressPreviewClient.init(FMLJavaModLoadingContext.get().getModEventBus());
    }
}
