package io.github.auuruum.stresspreview.forecast;

import io.netty.handler.codec.DecoderException;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** Something the player is about to place or change. */
public sealed interface Placement {
    void write(FriendlyByteBuf buffer);

    static Placement read(FriendlyByteBuf buffer) {
        byte type = buffer.readByte();
        return switch (type) {
            case 0 -> new Single(buffer.readBlockPos(), readState(buffer));
            case 1 -> new Belt(buffer.readBlockPos(), buffer.readBlockPos());
            case 2 -> new Speed(buffer.readBlockPos(), buffer.readVarInt());
            default -> throw new DecoderException("Unknown placement type " + type);
        };
    }

    private static BlockState readState(FriendlyByteBuf buffer) {
        int id = buffer.readVarInt();
        BlockState state = Block.BLOCK_STATE_REGISTRY.byId(id);
        if (state == null)
            throw new DecoderException("Unknown block state " + id);
        return state;
    }

    record Single(BlockPos pos, BlockState state) implements Placement {
        @Override
        public void write(FriendlyByteBuf buffer) {
            buffer.writeByte(0);
            buffer.writeBlockPos(pos);
            buffer.writeVarInt(Block.BLOCK_STATE_REGISTRY.getId(state));
        }
    }

    /** A belt between two shafts that already exist. */
    record Belt(BlockPos first, BlockPos second) implements Placement {
        @Override
        public void write(FriendlyByteBuf buffer) {
            buffer.writeByte(1);
            buffer.writeBlockPos(first);
            buffer.writeBlockPos(second);
        }
    }

    /** A new target speed for an existing Rotation Speed Controller. Negative turns the other way. */
    record Speed(BlockPos pos, int speed) implements Placement {
        @Override
        public void write(FriendlyByteBuf buffer) {
            buffer.writeByte(2);
            buffer.writeBlockPos(pos);
            buffer.writeVarInt(speed);
        }
    }
}
