package io.github.auuruum.stresspreview.forecast;

import io.netty.handler.codec.DecoderException;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** Something the player is about to place or change. */
public sealed interface Placement {
    StreamCodec<RegistryFriendlyByteBuf, Placement> STREAM_CODEC =
        ByteBufCodecs.BYTE.<RegistryFriendlyByteBuf>cast().dispatch(
            placement -> switch (placement) {
                case Single single -> (byte) 0;
                case Belt belt -> (byte) 1;
                case Speed speed -> (byte) 2;
            },
            type -> switch (type) {
                case 0 -> Single.STREAM_CODEC;
                case 1 -> Belt.STREAM_CODEC;
                case 2 -> Speed.STREAM_CODEC;
                default -> throw new DecoderException("Unknown placement type " + type);
            });

    record Single(BlockPos pos, BlockState state) implements Placement {
        static final StreamCodec<RegistryFriendlyByteBuf, Single> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, Single::pos,
            ByteBufCodecs.idMapper(Block.BLOCK_STATE_REGISTRY), Single::state,
            Single::new);
    }

    /** A belt between two shafts that already exist. */
    record Belt(BlockPos first, BlockPos second) implements Placement {
        static final StreamCodec<RegistryFriendlyByteBuf, Belt> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, Belt::first,
            BlockPos.STREAM_CODEC, Belt::second,
            Belt::new);
    }

    /** A new target speed for an existing Rotation Speed Controller. Negative turns the other way. */
    record Speed(BlockPos pos, int speed) implements Placement {
        static final StreamCodec<RegistryFriendlyByteBuf, Speed> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, Speed::pos,
            ByteBufCodecs.VAR_INT, Speed::speed,
            Speed::new);
    }
}
