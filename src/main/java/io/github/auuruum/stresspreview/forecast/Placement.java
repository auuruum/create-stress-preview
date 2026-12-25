package io.github.auuruum.stresspreview.forecast;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** Something the player is about to place. */
public sealed interface Placement {
    StreamCodec<RegistryFriendlyByteBuf, Placement> STREAM_CODEC =
        ByteBufCodecs.BOOL.<RegistryFriendlyByteBuf>cast().dispatch(p -> p instanceof Belt, belt -> belt ? Belt.STREAM_CODEC : Single.STREAM_CODEC);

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
}
