package io.github.auuruum.stresspreview.client;

import com.simibubi.create.Create;
import com.simibubi.create.content.kinetics.base.IRotate.StressImpact;
import com.simibubi.create.foundation.blockEntity.behaviour.ValueSettingsScreen;
import com.simibubi.create.foundation.gui.RemovedGuiUtils;
import com.simibubi.create.foundation.utility.CreateLang;
import com.simibubi.create.infrastructure.config.AllConfigs;
import com.simibubi.create.infrastructure.config.CClient;
import io.github.auuruum.stresspreview.StressPreview;
import io.github.auuruum.stresspreview.forecast.Forecast;
import io.github.auuruum.stresspreview.forecast.NetworkTotals;
import io.github.auuruum.stresspreview.forecast.Placement;
import net.createmod.catnip.gui.element.BoxElement;
import net.createmod.catnip.gui.element.GuiGameElement;
import net.createmod.catnip.lang.LangBuilder;
import net.minecraft.ChatFormatting;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;

import java.util.ArrayList;
import java.util.List;

/** Draws the forecast as a Create goggle tooltip. It takes the place of Create's own, so there is only ever one. */
final class ForecastOverlay {
    private static final ResourceLocation CREATE_TOOLTIP = Create.asResource("goggle_info");

    /** From the middle of the screen to just below Create's speed settings. */
    private static final int SETTINGS_OFFSET = 50;

    private ForecastOverlay() {}

    static void hideCreateTooltip(RenderGuiLayerEvent.Pre event) {
        if (event.getName().equals(CREATE_TOOLTIP) && !visibleLines().isEmpty())
            event.setCanceled(true);
    }

    static void render(GuiGraphics graphics, DeltaTracker delta) {
        List<Component> lines = visibleLines();
        if (lines.isEmpty() || Minecraft.getInstance().screen != null)
            return;
        // Same position as GoggleOverlayRenderer
        CClient config = AllConfigs.client();
        int textHeight = 10 + (lines.size() - 1) * 10;
        draw(graphics, lines,
            Math.min(graphics.guiWidth() / 2 + config.overlayOffsetX.get(), graphics.guiWidth() - width(lines) - 20),
            Math.min(graphics.guiHeight() / 2 + config.overlayOffsetY.get(), graphics.guiHeight() - textHeight - 20));
    }

    static void renderBelowSpeedSettings(ScreenEvent.Render.Post event) {
        List<Component> lines = event.getScreen() instanceof ValueSettingsScreen ? visibleLines() : List.of();
        if (!lines.isEmpty())
            draw(event.getGuiGraphics(), lines, (event.getScreen().width - width(lines)) / 2 - 12, event.getScreen().height / 2 + SETTINGS_OFFSET);
    }

    private static int width(List<Component> lines) {
        return lines.stream().mapToInt(Minecraft.getInstance().font::width).max().orElse(0);
    }

    /** Same look and colour config as GoggleOverlayRenderer. */
    private static void draw(GuiGraphics graphics, List<Component> lines, int x, int y) {
        CClient config = AllConfigs.client();
        boolean custom = config.overlayCustomColor.get();
        int background = custom ? config.overlayBackgroundColor.get() : BoxElement.COLOR_VANILLA_BACKGROUND.scaleAlpha(.75f).getRGB();
        int borderTop = custom ? config.overlayBorderColorTop.get() : BoxElement.COLOR_VANILLA_BORDER.getFirst().getRGB();
        int borderBottom = custom ? config.overlayBorderColorBot.get() : BoxElement.COLOR_VANILLA_BORDER.getSecond().getRGB();

        GuiGameElement.of(ForecastTracker.shown().stack()).at(x + 10, y - 16, 450).render(graphics);
        RemovedGuiUtils.drawHoveringText(graphics, lines, x, y, graphics.guiWidth(), graphics.guiHeight(), -1, background, borderTop, borderBottom,
            Minecraft.getInstance().font);
    }

    /** Empty when there is nothing worth showing. */
    private static List<Component> visibleLines() {
        Minecraft mc = Minecraft.getInstance();
        ForecastTracker.Shown shown = ForecastTracker.shown();
        if (shown == null || mc.options.hideGui)
            return List.of();
        boolean speedChange = shown.placement() instanceof Placement.Speed;
        if (speedChange ? !(mc.screen instanceof ValueSettingsScreen) || shown.forecast().outcome() == Forecast.Outcome.IDLE
            : mc.screen != null || !shown.forecast().changesNetwork())
            return List.of();

        List<Component> lines = new ArrayList<>();
        if (shown.placement() instanceof Placement.Speed(BlockPos pos, int speed))
            rpm(Math.abs(speed)).forGoggles(lines);
        else
            title(shown).forGoggles(lines);
        switch (shown.forecast().outcome()) {
            case CONNECTED -> addTotals(lines, shown.forecast(), shown.exact() ? "" : "≈", speedChange);
            case BREAKS_CONFLICT -> addBreak(lines, "breaks", text("conflict"));
            case BREAKS_TOO_FAST -> addBreak(lines, "breaks", text("too_fast", maxSpeed()));
            case BREAKS_OTHER_CONFLICT -> addBreak(lines, "breaks_other", text("conflict"));
            case BREAKS_OTHER_TOO_FAST -> addBreak(lines, "breaks_other", text("too_fast", maxSpeed()));
            case UNAVAILABLE -> text("unavailable").style(ChatFormatting.DARK_GRAY).forGoggles(lines);
            case IDLE -> { }
        }
        if (shown.highestSpeed() > 0 && StressImpact.isEnabled())
            text("highest_speed", (shown.exact() ? "" : "≈") + rpm(shown.highestSpeed()).string()).style(ChatFormatting.AQUA).forGoggles(lines);
        // Only the name is left when stress is turned off in Create's config
        return lines.size() > 1 ? lines : List.of();
    }

    private static void addBreak(List<Component> lines, String key, LangBuilder reason) {
        text(key).style(ChatFormatting.RED).forGoggles(lines);
        reason.style(ChatFormatting.GRAY).forGoggles(lines);
    }

    private static void addTotals(List<Component> lines, Forecast forecast, String prefix, boolean always) {
        if (forecast.joined() > 1)
            text("joins", forecast.joined()).style(ChatFormatting.AQUA).forGoggles(lines);
        if (!StressImpact.isEnabled())
            return;
        if (forecast.variablePower())
            text("depends").style(ChatFormatting.GRAY).forGoggles(lines);
        NetworkTotals before = forecast.before(), after = forecast.after();
        if (before.equals(after) && !always)
            return;

        text("now").style(ChatFormatting.GRAY).add(level(before, prefix)).forGoggles(lines);
        text("after").style(ChatFormatting.GRAY).add(level(after, prefix)).forGoggles(lines);
        if (forecast.overloaded())
            text("short", prefix + stress(Math.ceil(after.load() - after.capacity()))).style(ChatFormatting.RED).forGoggles(lines);
    }

    /** The name and how much load the placement adds, unless other changes to the network would blur that number. */
    private static LangBuilder title(ForecastTracker.Shown shown) {
        LangBuilder title = CreateLang.itemName(shown.stack());
        Forecast forecast = shown.forecast();
        double added = forecast.after().load() - forecast.before().load();
        if (StressImpact.isEnabled() && added > 0 && forecast.joined() == 1 && forecast.before().capacity() == forecast.after().capacity())
            title.add(CreateLang.text(" " + (shown.exact() ? "" : "≈") + "+" + stress(added)).style(ChatFormatting.AQUA));
        return title;
    }

    /** SU in use, capacity and percentage, in the colour of the stress level. */
    private static LangBuilder level(NetworkTotals totals, String prefix) {
        if (totals.capacity() == 0)
            return CreateLang.text(" ").translate("gui.stressometer.no_rotation").style(ChatFormatting.DARK_GRAY);
        ChatFormatting color = impact(totals).getRelativeColor();
        return CreateLang.builder()
            .add(CreateLang.text(" " + prefix).add(CreateLang.number(totals.load())).style(color))
            .add(CreateLang.text(" / " + stress(totals.capacity())).style(ChatFormatting.GRAY))
            .add(CreateLang.text(" (" + percent(totals) + "%)").style(color));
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

    private static LangBuilder rpm(int speed) {
        return CreateLang.number(speed).space().translate("generic.unit.rpm");
    }

    private static String stress(double value) {
        return CreateLang.number(value).translate("generic.unit.stress").string();
    }

    private static LangBuilder text(String key, Object... args) {
        return new LangBuilder(StressPreview.ID).translate("tooltip." + key, args);
    }
}
