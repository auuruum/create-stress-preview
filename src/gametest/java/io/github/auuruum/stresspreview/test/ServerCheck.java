package io.github.auuruum.stresspreview.test;

import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import io.github.auuruum.stresspreview.StressPreview;
import io.github.auuruum.stresspreview.client.ForecastTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Joins a dedicated server as an operator and checks one placement and one speed change that both overload the network.
 * Create sends its real totals to the client when that happens, so they can be compared. Run with
 * {@code scripts/server-check.sh}.
 */
@EventBusSubscriber(modid = StressPreview.ID, value = Dist.CLIENT)
public final class ServerCheck {
    private static final String MODE = System.getProperty("create_stress_preview.serverCheck");
    private static final int TIMEOUT = 20 * 90, SETTLE = 60;
    private static final int PRESSES = 10, CAPACITY = 16384;

    private static final List<String> REPORT = new ArrayList<>();
    private static int waited, ticks, failures;
    private static boolean done;

    private ServerCheck() {}

    @SubscribeEvent
    static void tick(ClientTickEvent.Post event) {
        if (MODE == null || done)
            return;
        Minecraft mc = Minecraft.getInstance();
        try {
            if (mc.player != null)
                step(mc, ticks++);
            else if (++waited > TIMEOUT) {
                fail("could not join, screen: " + mc.screen);
                finish(mc);
            }
        } catch (Exception e) {
            StressPreview.LOGGER.error("Server check crashed", e);
            fail("crashed: " + e);
            finish(mc);
        }
    }

    private static void step(Minecraft mc, int tick) {
        BlockPos placing = new BlockPos(0, -50, 0), changing = new BlockPos(20, -50, 0);
        BlockPos last = placing.offset(2, 1, PRESSES), controller = changing.east(2);
        switch (tick) {
            case SETTLE -> {
                mc.options.pauseOnLostFocus = false;
                command(mc, "gamemode creative");
                command(mc, "item replace entity @s armor.head with create:goggles");
                command(mc, "item replace entity @s weapon.mainhand with create:mechanical_press");
                command(mc, "tp @s 2.5 -45 14.5");
            }
            case SETTLE + 40 -> {
                build(mc, placing, 200);
                build(mc, changing, 16);
                mc.player.getAbilities().flying = true;
                mc.player.onUpdateAbilities();
                look(mc, last, "south");
            }
            case SETTLE + 80 -> look(mc, last, "south");
            // Ten presses use 16000 of 16384 SU at 200 RPM
            case SETTLE + 110 -> check(mc, "press overloads", (PRESSES + 1) * 8 * 200, 0);
            case SETTLE + 112 -> mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, (BlockHitResult) mc.hitResult);
            case SETTLE + 140 -> {
                compare(mc, last, (PRESSES + 1) * 8 * 200);
                look(mc, controller, "north");
            }
            case SETTLE + 170 -> ClientCheck.openSpeedSettings(mc, controller);
            case SETTLE + 175 -> ClientCheck.pointAt(mc, 205);
            case SETTLE + 200 -> check(mc, "speed controller", PRESSES * 8 * 205, 204);
            case SETTLE + 202 -> ClientCheck.confirmSpeed(mc);
            case SETTLE + 230 -> {
                compare(mc, controller, PRESSES * 8 * 205);
                finish(mc);
            }
            default -> { }
        }
    }

    /** A 1 RPM creative motor gives 16384 SU. The controller speeds it up for a line of presses. */
    private static void build(Minecraft mc, BlockPos o, int speed) {
        set(mc, o, "create:creative_motor[facing=east]{ScrollValue:1}");
        set(mc, o.east(), "create:shaft[axis=x]");
        set(mc, o.east(2), "create:rotation_speed_controller[axis=x]{ScrollValue:" + speed + "}");
        set(mc, o.east(2).above(), "create:large_cogwheel[axis=z]");
        for (int i = 1; i <= PRESSES; i++)
            set(mc, o.east(2).above().south(i), "create:mechanical_press[facing=south]");
    }

    private static void set(Minecraft mc, BlockPos pos, String block) {
        command(mc, "setblock " + pos.getX() + " " + pos.getY() + " " + pos.getZ() + " " + block);
    }

    private static void look(Minecraft mc, BlockPos pos, String side) {
        boolean south = side.equals("south");
        // Eyes level with the middle of the block, looking straight at it
        command(mc, "tp @s " + (pos.getX() + 0.5) + " " + (pos.getY() + 0.5 - mc.player.getEyeHeight()) + " " + (pos.getZ() + 0.5 + (south ? 3 : -3))
            + " " + (south ? 180 : 0) + " 0");
    }

    private static void command(Minecraft mc, String command) {
        mc.player.connection.sendCommand(command);
    }

    private static void check(Minecraft mc, String name, int load, int highestSpeed) {
        ForecastTracker.Shown shown = ForecastTracker.shown();
        boolean ok = shown != null && shown.exact() == Boolean.parseBoolean(MODE) && shown.highestSpeed() == highestSpeed
            && shown.forecast().after().load() == load && shown.forecast().after().capacity() == CAPACITY && shown.forecast().overloaded();
        Screenshot.grab(mc.gameDirectory, name.replace(' ', '-') + ".png", mc.getMainRenderTarget(), message -> { });
        if (ok)
            REPORT.add("ok   " + name + " | " + shown);
        else
            fail(name + " | " + shown);
    }

    private static void compare(Minecraft mc, BlockPos pos, int load) {
        String expected = (float) load + "/" + (float) CAPACITY, actual = ClientCheck.storedTotals(mc, pos);
        boolean stopped = mc.level.getBlockEntity(pos) instanceof KineticBlockEntity be && be.isOverStressed();
        if (stopped && actual.equals(expected))
            REPORT.add("ok   server has " + actual + " and stopped");
        else
            fail("server has " + actual + ", expected " + expected + ", stopped=" + stopped);
    }

    private static void fail(String line) {
        failures++;
        REPORT.add("FAIL " + line);
    }

    private static void finish(Minecraft mc) {
        done = true;
        REPORT.addFirst("server has the mod: " + MODE + ", failures: " + failures);
        try {
            Files.write(Path.of("report.txt"), REPORT);
        } catch (java.io.IOException e) {
            StressPreview.LOGGER.error("Could not write the report", e);
        }
        mc.stop();
    }
}
