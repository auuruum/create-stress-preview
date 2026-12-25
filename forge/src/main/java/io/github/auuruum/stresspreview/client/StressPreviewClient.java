package io.github.auuruum.stresspreview.client;

import com.simibubi.create.Create;
import io.github.auuruum.stresspreview.StressPreview;
import net.createmod.catnip.config.ui.BaseConfigScreen;
import net.minecraftforge.client.ConfigScreenHandler;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.config.ModConfig;

public final class StressPreviewClient {
    private StressPreviewClient() {}

    public static void init(IEventBus modBus) {
        ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT, ClientConfig.SPEC);
        // Forge has no config screen of its own here, so use the one that comes with Create
        ModLoadingContext.get().registerExtensionPoint(ConfigScreenHandler.ConfigScreenFactory.class, () -> new ConfigScreenHandler.ConfigScreenFactory(
            (mc, parent) -> new BaseConfigScreen(parent, StressPreview.ID).withSpecs(ClientConfig.SPEC, null, null)));
        modBus.addListener((RegisterGuiOverlaysEvent event) ->
            event.registerAbove(VanillaGuiOverlay.HOTBAR.id(), "forecast", (gui, graphics, partialTick, width, height) -> ForecastOverlay.render(graphics)));
        MinecraftForge.EVENT_BUS.addListener((RenderGuiOverlayEvent.Pre event) -> {
            if (event.getOverlay().id().equals(Create.asResource("goggle_info")) && ForecastOverlay.isVisible())
                event.setCanceled(true);
        });
        MinecraftForge.EVENT_BUS.addListener((ScreenEvent.Render.Post event) ->
            ForecastOverlay.renderBelowSpeedSettings(event.getScreen(), event.getGuiGraphics()));
        MinecraftForge.EVENT_BUS.addListener((TickEvent.ClientTickEvent event) -> {
            if (event.phase == TickEvent.Phase.END)
                ForecastTracker.tick();
        });
    }
}
