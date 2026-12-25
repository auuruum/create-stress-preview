package io.github.auuruum.stresspreview;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/** What differs between the Minecraft versions. */
public final class Platform {
    private Platform() {}

    /** The first shaft that a belt in the player's hand was connected to. */
    @Nullable
    public static BlockPos getBeltStart(ItemStack belt) {
        CompoundTag tag = belt.getTag();
        return tag == null || !tag.contains("FirstPulley") ? null : NbtUtils.readBlockPos(tag.getCompound("FirstPulley"));
    }

    public static boolean canReach(Player player, BlockPos pos, double extraReach) {
        return player.canReach(pos, extraReach);
    }
}
