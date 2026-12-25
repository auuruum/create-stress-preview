package io.github.auuruum.stresspreview.test;

import io.github.auuruum.stresspreview.StressPreview;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.levelgen.WorldDimensions;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.event.RegisterGameTestsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.function.Function;

/** What the tests need that differs between the Minecraft versions, and the events that start them. */
final class TestPlatform {
    private TestPlatform() {}

    @SuppressWarnings("unchecked")
    static void setConfig(Object value, double number) {
        ((ForgeConfigSpec.ConfigValue<Double>) value).set(number);
    }

    static void setBeltStart(ItemStack belt, BlockPos pos) {
        belt.getOrCreateTag().put("FirstPulley", NbtUtils.writeBlockPos(pos));
    }

    static CompoundTag save(BlockEntity be) {
        return be.saveWithoutMetadata();
    }

    static void createWorld(Minecraft mc, String name, LevelSettings settings, WorldOptions options, Function<RegistryAccess, WorldDimensions> dimensions) {
        mc.createWorldOpenFlows().createFreshLevel(name, settings, options, dimensions);
    }

    @Mod.EventBusSubscriber(modid = StressPreview.ID, bus = Mod.EventBusSubscriber.Bus.MOD)
    static final class Tests {
        @SubscribeEvent
        static void register(RegisterGameTestsEvent event) {
            event.register(ForecastGameTest.class);
        }
    }

    @Mod.EventBusSubscriber(modid = StressPreview.ID, value = Dist.CLIENT)
    static final class Ticks {
        @SubscribeEvent
        static void tick(TickEvent.ClientTickEvent event) {
            if (event.phase != TickEvent.Phase.END)
                return;
            ClientCheck.tick();
            ServerCheck.tick();
        }
    }
}
