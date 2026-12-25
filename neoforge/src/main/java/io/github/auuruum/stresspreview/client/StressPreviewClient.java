package io.github.auuruum.stresspreview.client;

import com.simibubi.create.Create;
import io.github.auuruum.stresspreview.StressPreview;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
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
            event.registerAbove(VanillaGuiLayers.HOTBAR, ResourceLocation.fromNamespaceAndPath(StressPreview.ID, "forecast"),
                (graphics, delta) -> ForecastOverlay.render(graphics)));
        NeoForge.EVENT_BUS.addListener((RenderGuiLayerEvent.Pre event) -> {
            if (event.getName().equals(Create.asResource("goggle_info")) && ForecastOverlay.isVisible())
                event.setCanceled(true);
        });
        NeoForge.EVENT_BUS.addListener((ScreenEvent.Render.Post event) ->
            ForecastOverlay.renderBelowSpeedSettings(event.getScreen(), event.getGuiGraphics()));
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> ForecastTracker.tick());
    }
}
