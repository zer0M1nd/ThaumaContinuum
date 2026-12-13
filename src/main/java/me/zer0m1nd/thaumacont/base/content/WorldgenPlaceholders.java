package me.zer0m1nd.thaumacont.base.content;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ProtoChunk;

/** WorldGenRegion queues a DUMMY even for decorative variants of entity blocks. */
final class WorldgenPlaceholders {
    private WorldgenPlaceholders() {}

    static void place(WorldGenLevel level, BlockPos pos, BlockState state) {
        if (level.setBlock(pos, state, 3) && level instanceof WorldGenRegion)
            discardDecorative(level.getChunk(pos), pos);
    }

    static void discardDecorative(ChunkAccess chunk, BlockPos pos) {
        if (!(chunk instanceof ProtoChunk)) return;
        var state = chunk.getBlockState(pos);
        if (!state.is(TCArcane.OBSIDIAN_TOTEM.get()) && !state.is(TCEldritch.OBELISK_SEGMENT.get())) return;
        var pending = chunk.getBlockEntityNbt(pos);
        if (pending != null && "DUMMY".equals(pending.getString("id")) && chunk.getBlockEntity(pos) == null)
            chunk.removeBlockEntity(pos);
    }
}
