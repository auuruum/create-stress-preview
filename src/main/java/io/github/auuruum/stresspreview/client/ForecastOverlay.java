package io.github.auuruum.stresspreview.client;

import com.simibubi.create.Create;
import com.simibubi.create.content.kinetics.base.IRotate.StressImpact;
import com.simibubi.create.foundation.gui.RemovedGuiUtils;
import com.simibubi.create.foundation.item.TooltipHelper;
import com.simibubi.create.foundation.utility.CreateLang;
import com.simibubi.create.infrastructure.config.AllConfigs;
import com.simibubi.create.infrastructure.config.CClient;
import io.github.auuruum.stresspreview.StressPreview;
import io.github.auuruum.stresspreview.forecast.Forecast;
import io.github.auuruum.stresspreview.forecast.NetworkTotals;
import net.createmod.catnip.gui.element.BoxElement;
import net.createmod.catnip.gui.element.GuiGameElement;
import net.createmod.catnip.lang.LangBuilder;
import net.minecraft.ChatFormatting;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;

import java.util.ArrayList;
import java.util.List;

/** Draws the forecast as a Create goggle tooltip. It takes the place of Create's own, so there is only ever one. */
final class ForecastOverlay {
    private static final ResourceLocation CREATE_TOOLTIP = Create.asResource("goggle_info");

    private ForecastOverlay() {}

    static void hideCreateTooltip(RenderGuiLayerEvent.Pre event) {
        if (event.getName().equals(CREATE_TOOLTIP) && !visibleLines().isEmpty())
            event.setCanceled(true);
    }

    static void render(GuiGraphics graphics, DeltaTracker delta) {
        List<Component> lines = visibleLines();
        if (lines.isEmpty())
            return;

        // Same position, colours and config as GoggleOverlayRenderer
        Font font = Minecraft.getInstance().font;
        CClient config = AllConfigs.client();
        int width = graphics.guiWidth(), height = graphics.guiHeight();
        int textWidth = lines.stream().mapToInt(font::width).max().orElse(0);
        int textHeight = 10 + (lines.size() - 1) * 10;
        int x = Math.min(width / 2 + config.overlayOffsetX.get(), width - textWidth - 20);
        int y = Math.min(height / 2 + config.overlayOffsetY.get(), height - textHeight - 20);
        boolean custom = config.overlayCustomColor.get();
        int background = custom ? config.overlayBackgroundColor.get() : BoxElement.COLOR_VANILLA_BACKGROUND.scaleAlpha(.75f).getRGB();
        int borderTop = custom ? config.overlayBorderColorTop.get() : BoxElement.COLOR_VANILLA_BORDER.getFirst().getRGB();
        int borderBottom = custom ? config.overlayBorderColorBot.get() : BoxElement.COLOR_VANILLA_BORDER.getSecond().getRGB();

        GuiGameElement.of(ForecastTracker.shown().stack()).at(x + 10, y - 16, 450).render(graphics);
        RemovedGuiUtils.drawHoveringText(graphics, lines, x, y, width, height, -1, background, borderTop, borderBottom, font);
    }

    /** Empty when there is nothing worth showing. */
    private static List<Component> visibleLines() {
        Minecraft mc = Minecraft.getInstance();
        ForecastTracker.Shown shown = ForecastTracker.shown();
        if (shown == null || !shown.forecast().changesNetwork() || mc.options.hideGui || mc.screen != null)
            return List.of();

        List<Component> lines = new ArrayList<>();
        CreateLang.itemName(shown.stack()).forGoggles(lines);
        switch (shown.forecast().outcome()) {
            case CONNECTED -> addTotals(lines, shown.forecast(), shown.exact() ? "" : "≈");
            case BREAKS_CONFLICT -> addBreak(lines, "breaks", text("conflict"));
            case BREAKS_TOO_FAST -> addBreak(lines, "breaks", text("too_fast", maxSpeed()));
            case BREAKS_OTHER_CONFLICT -> addBreak(lines, "breaks_other", text("conflict"));
            case BREAKS_OTHER_TOO_FAST -> addBreak(lines, "breaks_other", text("too_fast", maxSpeed()));
            case UNAVAILABLE -> text("unavailable").style(ChatFormatting.DARK_GRAY).forGoggles(lines);
            case IDLE -> { }
        }
        // Only the name is left when stress is turned off in Create's config
        return lines.size() > 1 ? lines : List.of();
    }

    private static void addBreak(List<Component> lines, String key, LangBuilder reason) {
        text(key).style(ChatFormatting.RED).forGoggles(lines);
        reason.style(ChatFormatting.GRAY).forGoggles(lines);
    }

    private static void addTotals(List<Component> lines, Forecast forecast, String prefix) {
        if (forecast.joined() > 1)
            text("joins", forecast.joined()).style(ChatFormatting.AQUA).forGoggles(lines);
        if (!StressImpact.isEnabled())
            return;
        if (forecast.variablePower())
            text("depends").style(ChatFormatting.GRAY).forGoggles(lines);
        NetworkTotals before = forecast.before(), after = forecast.after();
        if (before.equals(after))
            return;

        text("now").style(ChatFormatting.GRAY).add(level(before, prefix)).forGoggles(lines);
        text("after").style(ChatFormatting.GRAY).add(level(after, prefix)).forGoggles(lines);
        double left = after.capacity() - after.load();
        if (forecast.overloaded())
            text("short", prefix + stress(Math.ceil(-left))).style(ChatFormatting.RED).forGoggles(lines);
        else
            text("left", prefix + stress(left)).style(impact(after).getRelativeColor())
                .add(CreateLang.text(" / " + prefix + stress(after.capacity())).style(ChatFormatting.DARK_GRAY))
                .forGoggles(lines);
    }

    /** Create's stress bar with the percentage, each in the colour of its own level. */
    private static LangBuilder level(NetworkTotals totals, String prefix) {
        if (totals.capacity() == 0)
            return CreateLang.text(TooltipHelper.makeProgressBar(3, 0)).translate("gui.stressometer.no_rotation").style(ChatFormatting.DARK_GRAY);
        StressImpact impact = impact(totals);
        return CreateLang.text(TooltipHelper.makeProgressBar(3, Math.min(impact.ordinal() + 1, 3)) + prefix + percent(totals) + "%")
            .style(impact.getRelativeColor());
    }

    private static StressImpact impact(NetworkTotals totals) {
        return StressImpact.of(totals.capacity() == 0 ? 0 : (float) totals.load() / (float) totals.capacity());
    }

    /** Rounded so that 100% never hides an overload and an overload never reads as 100%. */
    private static int percent(NetworkTotals totals) {
        float fraction = (float) totals.load() / (float) totals.capacity();
        return (int) (fraction > 1 ? Math.ceil(fraction * 100) : Math.floor(fraction * 100));
    }

    private static int maxSpeed() {
        return AllConfigs.server().kinetics.maxRotationSpeed.get();
    }

    private static String stress(double value) {
        return CreateLang.number(value).translate("generic.unit.stress").string();
    }

    private static LangBuilder text(String key, Object... args) {
        return new LangBuilder(StressPreview.ID).translate("tooltip." + key, args);
    }
}
