package io.github.auuruum.stresspreview.client;

import io.github.auuruum.stresspreview.StressPreview;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.common.NeoForge;

@Mod(value = StressPreview.ID, dist = Dist.CLIENT)
public final class StressPreviewClient {
    public StressPreviewClient(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.CLIENT, ClientConfig.SPEC);
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
        modBus.addListener((RegisterGuiLayersEvent event) ->
            event.registerAbove(VanillaGuiLayers.HOTBAR, StressPreview.id("forecast"), ForecastOverlay::render));
        NeoForge.EVENT_BUS.addListener(ForecastOverlay::hideCreateTooltip);
        NeoForge.EVENT_BUS.addListener(ForecastOverlay::renderBelowSpeedSettings);
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> ForecastTracker.tick());
    }
}
