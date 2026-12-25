package io.github.auuruum.stresspreview.client;

import com.mojang.blaze3d.platform.Window;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllDataComponents;
import com.simibubi.create.content.kinetics.belt.item.BeltConnectorItem;
import com.simibubi.create.content.kinetics.speedController.SpeedControllerBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.ValueSettingsBehaviour.ValueSettings;
import com.simibubi.create.foundation.blockEntity.behaviour.ValueSettingsScreen;
import io.github.auuruum.stresspreview.forecast.Placement;
import io.github.auuruum.stresspreview.mixin.BlockItemInvoker;
import io.github.auuruum.stresspreview.mixin.ValueSettingsScreenAccessor;
import net.createmod.catnip.placement.IPlacementHelper;
import net.createmod.catnip.placement.PlacementHelpers;
import net.createmod.catnip.placement.PlacementOffset;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

/** What a right click would place or change right now, and the item to show for it. */
record HeldPlacement(Placement placement, ItemStack stack) {
    /** The speed under the cursor in the settings of a Rotation Speed Controller. */
    @Nullable
    static HeldPlacement findSpeed(Minecraft mc, ValueSettingsScreen screen) {
        BlockPos pos = ((ValueSettingsScreenAccessor) screen).stressPreview$getPos();
        if (!(mc.level.getBlockEntity(pos) instanceof SpeedControllerBlockEntity))
            return null;
        Window window = mc.getWindow();
        ValueSettings hovered = screen.getClosestCoordinate(
            (int) (mc.mouseHandler.xpos() * window.getGuiScaledWidth() / window.getScreenWidth()),
            (int) (mc.mouseHandler.ypos() * window.getGuiScaledHeight() / window.getScreenHeight()));
        // Same as KineticScrollValueBehaviour.setValueSettings
        int speed = Math.max(1, hovered.value());
        return new HeldPlacement(new Placement.Speed(pos, hovered.row() == 0 ? -speed : speed), AllBlocks.ROTATION_SPEED_CONTROLLER.asStack());
    }

    @Nullable
    static HeldPlacement find(LocalPlayer player, BlockHitResult hit) {
        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack stack = player.getItemInHand(hand);
            Placement placement = stack.getItem() instanceof BlockItem item ? find(player, hand, stack, item, hit) : null;
            if (placement != null)
                return new HeldPlacement(placement, stack);
        }
        return null;
    }

    @Nullable
    private static Placement find(LocalPlayer player, InteractionHand hand, ItemStack stack, BlockItem item, BlockHitResult hit) {
        if (item instanceof BeltConnectorItem) {
            BlockPos first = stack.get(AllDataComponents.BELT_FIRST_SHAFT);
            return first == null || player.isShiftKeyDown() ? null : new Placement.Belt(first, hit.getBlockPos());
        }
        Placement assisted = player.isShiftKeyDown() ? null : findAssisted(player, stack, item, hit);
        if (assisted != null)
            return assisted;

        BlockPlaceContext context = item.updatePlacementContext(new BlockPlaceContext(player, hand, stack, hit));
        if (context == null || !context.canPlace())
            return null;
        BlockState state = ((BlockItemInvoker) item).stressPreview$getPlacementState(context);
        return state == null ? null : new Placement.Single(context.getClickedPos(), state);
    }

    /** Create's placement helpers, e.g. a cogwheel that snaps next to another one. */
    @Nullable
    private static Placement findAssisted(LocalPlayer player, ItemStack stack, BlockItem item, BlockHitResult hit) {
        Level level = player.level();
        BlockPos clicked = hit.getBlockPos();
        BlockState clickedState = level.getBlockState(clicked);
        for (IPlacementHelper helper : PlacementHelpers.getHelpersView()) {
            if (!helper.matchesItem(stack) || !helper.matchesState(clickedState))
                continue;
            PlacementOffset offset = helper.getOffset(player, level, clickedState, clicked, hit, stack);
            if (offset.isSuccessful() && offset.isReplaceable(level))
                return new Placement.Single(offset.getBlockPos(), offset.getTransform().apply(item.getBlock().defaultBlockState()));
        }
        return null;
    }
}
