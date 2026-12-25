package io.github.auuruum.stresspreview.mixin;

import com.simibubi.create.foundation.blockEntity.behaviour.ValueSettingsScreen;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = ValueSettingsScreen.class, remap = false)
public interface ValueSettingsScreenAccessor {
    @Accessor("pos")
    BlockPos stressPreview$getPos();
}
