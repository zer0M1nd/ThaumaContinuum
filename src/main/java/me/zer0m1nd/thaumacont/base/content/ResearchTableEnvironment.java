package me.zer0m1nd.thaumacont.base.content;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraftforge.registries.ForgeRegistries;
import me.zer0m1nd.thaumacont.base.research.ResearchTableBonuses;

/** Research bonuses follow current block tags, fluids and enchanting support. */
public class ResearchTableEnvironment implements ResearchTableBonuses.Environment {
    private record SectionKey(int cx,int sy,int cz) {}
    private final Level level;
    private final BlockPos pos;
    public ResearchTableEnvironment(Level level, BlockPos pos) { this.level = level; this.pos = pos; }
    @Override public int tableY() { return pos.getY(); }
    @Override public int height() { return level.getHeight(); }
    @Override public int minimumHeight() { return level.getMinBuildHeight(); }
    @Override public boolean darkCoveredNight() {
        return !level.isDay() && level.getMaxLocalRawBrightness(pos.above()) < 4 && !level.canSeeSky(pos.above());
    }
    @Override public ResearchTableBonuses.Source at(int x, int y, int z) {
        var target = pos.offset(x, y, z);
        // A table must not keep neighboring chunks loaded merely to collect a bonus.
        if (!level.hasChunkAt(target)) return ResearchTableBonuses.Source.NONE;
        var state = level.getBlockState(target);
        return classifyState(level, target, state);
    }

    /** Thread-safe immutable snapshot of [-8..8]^3 for off-thread bonus recalculation. */
    public static ResearchTableBonuses.Environment snapshot(ServerLevel level, BlockPos pos) {
        int tableY = pos.getY(), height = level.getHeight(), minHeight = level.getMinBuildHeight(), maxHeight = minHeight + height;
        boolean darkNight = !level.isDay() && level.getMaxLocalRawBrightness(pos.above()) < 4 && !level.canSeeSky(pos.above());
        int minCx = (pos.getX() - 8) >> 4, maxCx = (pos.getX() + 8) >> 4;
        int minCz = (pos.getZ() - 8) >> 4, maxCz = (pos.getZ() + 8) >> 4;
        int minY = Math.max(minHeight, tableY - 8), maxY = Math.min(maxHeight - 1, tableY + 8);
        int minSy = minY >> 4, maxSy = maxY >> 4;
        var loadedChunks = new HashSet<Long>();
        var sections = new HashMap<SectionKey, PalettedContainer<BlockState>>();
        var beEnchantProviders = new HashSet<Long>();
        for (int cx = minCx; cx <= maxCx; cx++) for (int cz = minCz; cz <= maxCz; cz++) {
            var chunk = level.getChunkSource().getChunkNow(cx, cz);
            if (chunk == null) continue;
            loadedChunks.add(net.minecraft.world.level.ChunkPos.asLong(cx, cz));
            for (int sy = minSy; sy <= maxSy; sy++) {
                int idx = chunk.getSectionIndexFromSectionY(sy);
                if (idx < 0 || idx >= chunk.getSectionsCount()) continue;
                var sec = chunk.getSection(idx);
                if (!sec.hasOnlyAir()) sections.put(new SectionKey(cx, sy, cz), sec.getStates().copy());
            }
            for (var beEntry : chunk.getBlockEntities().entrySet()) {
                var p = beEntry.getKey();
                if (Math.abs(p.getX() - pos.getX()) > 8 || Math.abs(p.getZ() - pos.getZ()) > 8 || p.getY() < minY || p.getY() > maxY) continue;
                if (chunk.getBlockState(p).getEnchantPowerBonus(level, p) > 0) beEnchantProviders.add(p.asLong());
            }
        }
        return new ResearchTableBonuses.Environment() {
            @Override public int tableY() { return tableY; }
            @Override public int height() { return height; }
            @Override public int minimumHeight() { return minHeight; }
            @Override public boolean darkCoveredNight() { return darkNight; }
            @Override public ResearchTableBonuses.Source at(int rx, int ry, int rz) {
                int wx = pos.getX() + rx, wy = pos.getY() + ry, wz = pos.getZ() + rz;
                if (wy < minHeight || wy >= maxHeight) return ResearchTableBonuses.Source.NONE;
                if (!loadedChunks.contains(net.minecraft.world.level.ChunkPos.asLong(wx >> 4, wz >> 4))) return ResearchTableBonuses.Source.NONE;
                var sec = sections.get(new SectionKey(wx >> 4, wy >> 4, wz >> 4));
                var state = sec == null ? Blocks.AIR.defaultBlockState() : sec.get(wx & 15, wy & 15, wz & 15);
                if (state.isAir()) return ResearchTableBonuses.Source.NONE;
                return classifyPure(state, BlockPos.asLong(wx, wy, wz), beEnchantProviders);
            }
        };
    }

    private static ResearchTableBonuses.Source classifyPure(BlockState state, long packedPos, Set<Long> beEnchantProviders) {
        var block = state.getBlock();
        if (block instanceof LegacyOreBlock ore && ore.metadata() >= 1 && ore.metadata() <= 6)
            return ResearchTableBonuses.Source.primal(primal(ore.metadata() - 1), 20);
        if (block instanceof CrystalClusterBlock crystal && crystal.type() != ShardType.BALANCED)
            return ResearchTableBonuses.Source.primal(primal(crystal.type().metadata()), 10);
        if (block instanceof BrainJarBlock) return ResearchTableBonuses.Source.brainJar();
        if (block instanceof LiquidDeathBlock || block instanceof PureWaterBlock)
            return ResearchTableBonuses.Source.primal("aqua", 15);
        if (block instanceof TallowCandleBlock) return ResearchTableBonuses.Source.primal("ordo", 20);
        if (beEnchantProviders.contains(packedPos)) return ResearchTableBonuses.Source.bookshelf();
        if (!state.hasBlockEntity() && state.is(Blocks.BOOKSHELF)) return ResearchTableBonuses.Source.bookshelf();
        return nativeSource(state);
    }

    private static ResearchTableBonuses.Source classifyState(Level level, BlockPos target, BlockState state) {
        if (state.isAir()) return ResearchTableBonuses.Source.NONE;
        // TC4 checks specific ore/crystal metadata before generic legacy materials.
        var block=state.getBlock();
        if (block instanceof LegacyOreBlock ore && ore.metadata()>=1 && ore.metadata()<=6)
            return ResearchTableBonuses.Source.primal(primal(ore.metadata()-1),20);
        if (block instanceof CrystalClusterBlock crystal && crystal.type()!=ShardType.BALANCED)
            return ResearchTableBonuses.Source.primal(primal(crystal.type().metadata()),10);
        if (block instanceof BrainJarBlock) return ResearchTableBonuses.Source.brainJar();
        if (block instanceof LiquidDeathBlock || block instanceof PureWaterBlock)
            return ResearchTableBonuses.Source.primal("aqua",15);
        if (block instanceof TallowCandleBlock) return ResearchTableBonuses.Source.primal("ordo",20);
        if (state.getEnchantPowerBonus(level,target)>0) return ResearchTableBonuses.Source.bookshelf();
        return nativeSource(state);
    }

    private static String primal(int metadata) {
        return switch(metadata) { case 0 -> "aer"; case 1 -> "ignis"; case 2 -> "aqua"; case 3 -> "terra"; case 4 -> "ordo"; case 5 -> "perditio"; default -> throw new IllegalArgumentException("Invalid legacy primal metadata"); };
    }
    static ResearchTableBonuses.Source vanilla(String id) {
        var block=ForgeRegistries.BLOCKS.getValue(net.minecraft.resources.ResourceLocation.parse(id));
        return block==null?ResearchTableBonuses.Source.NONE:nativeSource(block.defaultBlockState());
    }
    private static ResearchTableBonuses.Source nativeSource(net.minecraft.world.level.block.state.BlockState state) {
        var block=state.getBlock();
        if(state.is(net.minecraft.tags.BlockTags.ENCHANTMENT_POWER_PROVIDER))return ResearchTableBonuses.Source.bookshelf();
        if(state.is(net.minecraft.tags.BlockTags.DIRT) || block instanceof net.minecraft.world.level.block.FarmBlock)return ResearchTableBonuses.Source.primal("terra",20);
        if(state.is(net.minecraft.tags.BlockTags.FIRE) || state.getFluidState().is(net.minecraft.tags.FluidTags.LAVA))return ResearchTableBonuses.Source.primal("ignis",20);
        if(state.getFluidState().is(net.minecraft.tags.FluidTags.WATER))return ResearchTableBonuses.Source.primal("aqua",15);
        if(state.is(net.minecraft.tags.BlockTags.RAILS) || state.is(net.minecraft.tags.BlockTags.BUTTONS)
                || state.is(net.minecraft.tags.BlockTags.CLIMBABLE) || block instanceof net.minecraft.world.level.block.FlowerPotBlock
                || block instanceof net.minecraft.world.level.block.AbstractSkullBlock || block instanceof net.minecraft.world.level.block.TorchBlock
                || block instanceof net.minecraft.world.level.block.LeverBlock || block instanceof net.minecraft.world.level.block.RedStoneWireBlock
                || block instanceof net.minecraft.world.level.block.DiodeBlock || block instanceof net.minecraft.world.level.block.piston.PistonBaseBlock
                || block instanceof net.minecraft.world.level.block.piston.PistonHeadBlock || block instanceof net.minecraft.world.level.block.piston.MovingPistonBlock
                || block instanceof net.minecraft.world.level.block.TripWireBlock || block instanceof net.minecraft.world.level.block.TripWireHookBlock)
            return ResearchTableBonuses.Source.primal("ordo",20);
        return ResearchTableBonuses.Source.NONE;
    }
}
