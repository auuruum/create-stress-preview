package io.github.auuruum.stresspreview.client;

import com.simibubi.create.content.equipment.goggles.GoggleOverlayRenderer;
import com.simibubi.create.content.kinetics.base.IRotate.StressImpact;
import com.simibubi.create.infrastructure.config.AllConfigs;
import io.github.auuruum.stresspreview.StressPreview;
import io.github.auuruum.stresspreview.forecast.Forecast;
import io.github.auuruum.stresspreview.forecast.NetworkTotals;
import net.minecraft.ChatFormatting;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;

final class ForecastOverlay {
    private static final int PADDING = 5;
    private static final int ICON = 18;
    private static final int CROSSHAIR_GAP = 14;
    private static final int LINE = 10;
    private static final int BACKGROUND = 0xE0100010;

    private ForecastOverlay() {}

    static void render(GuiGraphics graphics, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        ForecastTracker.Shown shown = ForecastTracker.shown();
        if (shown == null || !shown.forecast().changesNetwork() || mc.options.hideGui || mc.screen != null)
            return;

        List<Component> lines = lines(shown);
        Font font = mc.font;
        int textWidth = lines.stream().mapToInt(font::width).max().orElse(0);
        int width = PADDING * 2 + ICON + textWidth;
        int height = PADDING * 2 + lines.size() * LINE - 2;
        int center = graphics.guiWidth() / 2;
        // Create's goggle tooltip is on the right, so move out of its way when it is visible
        int x = GoggleOverlayRenderer.hoverTicks > 0 ? center - CROSSHAIR_GAP - width : center + CROSSHAIR_GAP;
        x = Math.clamp(x, 2, Math.max(2, graphics.guiWidth() - width - 2));
        int y = graphics.guiHeight() / 2 - height / 2;

        graphics.fill(x, y, x + width, y + height, BACKGROUND);
        graphics.renderOutline(x, y, width, height, 0xFF000000 | borderColor(shown.forecast()));
        graphics.renderItem(shown.stack(), x + PADDING - 2, y + PADDING - 3);
        for (int i = 0; i < lines.size(); i++)
            graphics.drawString(font, lines.get(i), x + PADDING + ICON, y + PADDING + i * LINE, 0xFFFFFF);
    }

    private static List<Component> lines(ForecastTracker.Shown shown) {
        Forecast forecast = shown.forecast();
        List<Component> lines = new ArrayList<>();
        Component name = shown.stack().getHoverName();
        lines.add(forecast.outcome() == Forecast.Outcome.CONNECTED ? text("title", name, number(Math.abs(forecast.speed()))) : name);
        switch (forecast.outcome()) {
            case CONNECTED -> addTotals(lines, forecast, shown.exact());
            case BREAKS_CONFLICT -> lines.add(text("breaks.conflict").withStyle(ChatFormatting.RED));
            case BREAKS_TOO_FAST -> lines.add(text("breaks.too_fast", maxSpeed()).withStyle(ChatFormatting.RED));
            case BREAKS_OTHER_CONFLICT -> lines.add(text("breaks_other.conflict").withStyle(ChatFormatting.RED));
            case BREAKS_OTHER_TOO_FAST -> lines.add(text("breaks_other.too_fast", maxSpeed()).withStyle(ChatFormatting.RED));
            case UNAVAILABLE -> lines.add(text("unavailable").withStyle(ChatFormatting.GRAY));
            case IDLE -> { }
        }
        return lines;
    }

    private static void addTotals(List<Component> lines, Forecast forecast, boolean exact) {
        if (forecast.joined() > 1)
            lines.add(text("joins", forecast.joined()).withStyle(ChatFormatting.AQUA));
        if (!StressImpact.isEnabled())
            return;

        if (forecast.variablePower())
            lines.add(text("depends").withStyle(ChatFormatting.GRAY));
        NetworkTotals before = forecast.before(), after = forecast.after();
        if (before.equals(after))
            return;
        String prefix = exact ? "" : "≈";
        lines.add(text("load", prefix + number(before.load()), prefix + number(after.load()), prefix + number(after.capacity()))
            .withStyle(ChatFormatting.GRAY));
        if (before.capacity() != after.capacity())
            lines.add(text("capacity", prefix + number(before.capacity()), prefix + number(after.capacity())).withStyle(ChatFormatting.GRAY));
        if (before.capacity() > 0 && after.capacity() > 0)
            lines.add(text("percent", prefix + percent(before), prefix + percent(after)).withStyle(levelOf(after).getRelativeColor()));

        if (forecast.overloaded())
            lines.add(text(forecast.overloadedBefore() ? "still_overloaded" : "overload", prefix + number(Math.ceil(after.load() - after.capacity())))
                .withStyle(ChatFormatting.RED));
        else if (forecast.overloadedBefore())
            lines.add(text("restarts").withStyle(ChatFormatting.GREEN));
    }

    private static int borderColor(Forecast forecast) {
        ChatFormatting color = switch (forecast.outcome()) {
            case CONNECTED -> forecast.overloaded() ? ChatFormatting.RED : levelOf(forecast.after()).getRelativeColor();
            case UNAVAILABLE, IDLE -> ChatFormatting.GRAY;
            default -> ChatFormatting.RED;
        };
        return color.getColor();
    }

    private static StressImpact levelOf(NetworkTotals totals) {
        return StressImpact.of(totals.capacity() == 0 ? 0 : totals.load() / totals.capacity());
    }

    /** Rounded so that 100% never hides an overload and an overload never reads as 100%. */
    private static String percent(NetworkTotals totals) {
        double percent = totals.load() / totals.capacity() * 100;
        return number(percent > 100 ? Math.ceil(percent) : Math.floor(percent));
    }

    private static int maxSpeed() {
        return AllConfigs.server().kinetics.maxRotationSpeed.get();
    }

    private static String number(double value) {
        NumberFormat format = NumberFormat.getNumberInstance(Minecraft.getInstance().getLocale());
        format.setMaximumFractionDigits(value < 100 ? 1 : 0);
        return format.format(value);
    }

    private static MutableComponent text(String key, Object... args) {
        return Component.translatable(StressPreview.ID + ".tooltip." + key, args);
    }
}
