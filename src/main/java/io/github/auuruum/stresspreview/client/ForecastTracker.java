package io.github.auuruum.stresspreview.client;

import com.simibubi.create.content.equipment.goggles.GogglesItem;
import io.github.auuruum.stresspreview.forecast.Forecast;
import io.github.auuruum.stresspreview.forecast.Forecaster;
import io.github.auuruum.stresspreview.forecast.NetworkTotals;
import io.github.auuruum.stresspreview.network.ForecastNetwork;
import io.github.auuruum.stresspreview.network.ForecastRequest;
import io.github.auuruum.stresspreview.network.ForecastResponse;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

/** Keeps the forecast for the block the player is about to place. */
public final class ForecastTracker {
    /** Networks change while the player aims, so the same placement is asked again this often. */
    private static final int REFRESH_INTERVAL = 10;

    /** While aiming along a line of blocks, the last forecast stays this long so that the tooltip does not blink. */
    private static final int KEEP_WHILE_WAITING = 5;

    /** @param exact false when the numbers come only from what the client can see */
    public record Shown(Forecast forecast, ItemStack stack, boolean exact) {}

    @Nullable
    private static HeldPlacement target;
    @Nullable
    private static Shown shown;
    private static int requestId;
    private static int sinceRequest;
    /** Ticks since the target changed without a new answer, or -1 when the shown forecast is current. */
    private static int waiting = -1;
    private static boolean pending;

    private ForecastTracker() {}

    @Nullable
    public static Shown shown() {
        return shown;
    }

    static void tick() {
        sinceRequest++;
        HeldPlacement current = findTarget(Minecraft.getInstance());
        if (current == null) {
            target = null;
            shown = null;
            pending = false;
            waiting = -1;
            return;
        }
        if (target == null || !target.placement().equals(current.placement())) {
            pending = true;
            if (waiting < 0)
                waiting = 0;
            if (shown != null && !ItemStack.isSameItem(shown.stack(), current.stack()))
                shown = null;
        }
        if (waiting >= 0 && ++waiting > KEEP_WHILE_WAITING)
            shown = null;
        target = current;
        if (sinceRequest >= (pending ? ForecastNetwork.MIN_REQUEST_INTERVAL : REFRESH_INTERVAL))
            request(current);
    }

    private static void request(HeldPlacement placement) {
        sinceRequest = 0;
        pending = false;
        // Answers to older requests are ignored from here on
        requestId++;
        Minecraft mc = Minecraft.getInstance();
        if (mc.getConnection().hasChannel(ForecastRequest.TYPE))
            PacketDistributor.sendToServer(new ForecastRequest(requestId, placement.placement()));
        else
            show(new Shown(Forecaster.forecast(mc.level, placement.placement(), NetworkTotals::walked), placement.stack().copy(), false));
    }

    public static void receive(ForecastResponse response) {
        if (response.id() == requestId && target != null && !pending)
            show(new Shown(response.forecast(), target.stack().copy(), true));
    }

    private static void show(Shown forecast) {
        shown = forecast;
        waiting = -1;
    }

    @Nullable
    private static HeldPlacement findTarget(Minecraft mc) {
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null || player.isSpectator() || !ClientConfig.ENABLED.get())
            return null;
        if (ClientConfig.REQUIRE_GOGGLES.get() && !GogglesItem.isWearingGoggles(player))
            return null;
        if (!(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK)
            return null;
        return HeldPlacement.find(player, hit);
    }
}
