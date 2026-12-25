package io.github.auuruum.stresspreview.test;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.scrollValue.ScrollValueBehaviour;
import com.simibubi.create.infrastructure.config.AllConfigs;
import com.simibubi.create.infrastructure.config.CStress;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Direction.Axis;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.Map;

/** Small kinetic builds shared by the tests. */
final class Rigs {
    static final int SPEED = 64;
    static final BlockState PRESS_X = AllBlocks.MECHANICAL_PRESS.getDefaultState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST);

    static final BlockState PRESS_Z = PRESS_X.setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH);

    private Rigs() {}

    static BlockState shaft(Axis axis) {
        return AllBlocks.SHAFT.getDefaultState().setValue(BlockStateProperties.AXIS, axis);
    }

    static BlockState cog(Axis axis) {
        return AllBlocks.COGWHEEL.getDefaultState().setValue(BlockStateProperties.AXIS, axis);
    }

    static BlockState largeCog(Axis axis) {
        return AllBlocks.LARGE_COGWHEEL.getDefaultState().setValue(BlockStateProperties.AXIS, axis);
    }

    static BlockState motor(Direction facing) {
        return AllBlocks.CREATIVE_MOTOR.getDefaultState().setValue(BlockStateProperties.FACING, facing);
    }

    /** A speed controller for shafts along X with its large cogwheel on top, driving a line along Z. */
    static void controller(Level level, BlockPos pos) {
        set(level, pos, AllBlocks.ROTATION_SPEED_CONTROLLER.getDefaultState().setValue(BlockStateProperties.HORIZONTAL_AXIS, Axis.X));
        set(level, pos.above(), largeCog(Axis.Z));
    }

    static void setTargetSpeed(Level level, BlockPos controller, int speed) {
        ((SmartBlockEntity) level.getBlockEntity(controller)).getBehaviour(ScrollValueBehaviour.TYPE).setValue(speed);
    }

    static void set(Level level, BlockPos pos, BlockState state) {
        level.setBlock(pos, state, 3);
    }

    static void motor(Level level, BlockPos pos, Direction facing, int speed) {
        set(level, pos, motor(facing));
        ((SmartBlockEntity) level.getBlockEntity(pos)).getBehaviour(ScrollValueBehaviour.TYPE).setValue(speed);
    }

    /** Creative motors normally give far too much SU to overload. 32 means 2048 SU at 64 RPM, or four presses. */
    @SuppressWarnings("unchecked")
    static void weakenCreativeMotors() {
        try {
            var field = CStress.class.getDeclaredField("capacities");
            field.setAccessible(true);
            ((Map<ResourceLocation, ModConfigSpec.ConfigValue<Double>>) field.get(AllConfigs.server().kinetics.stressValues))
                .get(AllBlocks.CREATIVE_MOTOR.getId()).set(32d);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }
}
