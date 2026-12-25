package io.github.auuruum.stresspreview;

import com.simibubi.create.AllDataComponents;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/** What differs between the Minecraft versions. */
public final class Platform {
    private Platform() {}

    /** The first shaft that a belt in the player's hand was connected to. */
    @Nullable
    public static BlockPos getBeltStart(ItemStack belt) {
        return belt.get(AllDataComponents.BELT_FIRST_SHAFT);
    }

    public static boolean canReach(Player player, BlockPos pos, double extraReach) {
        return player.canInteractWithBlock(pos, extraReach);
    }
}
