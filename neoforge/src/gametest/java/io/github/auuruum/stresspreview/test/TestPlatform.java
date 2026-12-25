package io.github.auuruum.stresspreview.test;

import com.simibubi.create.AllDataComponents;
import io.github.auuruum.stresspreview.StressPreview;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.levelgen.WorldDimensions;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;

import java.util.function.Function;

/** What the tests need that differs between the Minecraft versions, and the events that start them. */
final class TestPlatform {
    private TestPlatform() {}

    @SuppressWarnings("unchecked")
    static void setConfig(Object value, double number) {
        ((ModConfigSpec.ConfigValue<Double>) value).set(number);
    }

    static void setBeltStart(ItemStack belt, BlockPos pos) {
        belt.set(AllDataComponents.BELT_FIRST_SHAFT, pos);
    }

    static CompoundTag save(BlockEntity be) {
        return be.saveWithoutMetadata(be.getLevel().registryAccess());
    }

    static void createWorld(Minecraft mc, String name, LevelSettings settings, WorldOptions options, Function<RegistryAccess, WorldDimensions> dimensions) {
        mc.createWorldOpenFlows().createFreshLevel(name, settings, options, dimensions, mc.screen);
    }

    @EventBusSubscriber(modid = StressPreview.ID, bus = EventBusSubscriber.Bus.MOD)
    static final class Tests {
        @SubscribeEvent
        static void register(RegisterGameTestsEvent event) {
            event.register(ForecastGameTest.class);
        }
    }

    @EventBusSubscriber(modid = StressPreview.ID, value = Dist.CLIENT)
    static final class Ticks {
        @SubscribeEvent
        static void tick(ClientTickEvent.Post event) {
            ClientCheck.tick();
            ServerCheck.tick();
        }
    }
}
