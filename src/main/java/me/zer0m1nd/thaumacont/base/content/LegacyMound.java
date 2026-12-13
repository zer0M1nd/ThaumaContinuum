package me.zer0m1nd.thaumacont.base.content;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

public class LegacyMound {
    public record Write(BlockPos offset, BlockState state, int flags) {}
    public record Voxel(BlockPos offset, Material material) {}

    public enum Material {
        AIR, BARS, CHISELED_BRICK, COBBLE, DIRT, GRASS_BLOCK, LADDER_EAST, MOSSY,
        STAIR_EAST_BOTTOM, STAIR_EAST_TOP, STAIR_NORTH_BOTTOM, STAIR_NORTH_TOP,
        STAIR_SOUTH_BOTTOM, STAIR_SOUTH_TOP, STAIR_WEST_BOTTOM, STAIR_WEST_TOP, TALL_GRASS;

        BlockState toBlockState() {
            return switch (this) {
                case AIR -> Blocks.AIR.defaultBlockState();
                case BARS -> Blocks.IRON_BARS.defaultBlockState();
                case CHISELED_BRICK -> Blocks.CHISELED_STONE_BRICKS.defaultBlockState();
                case COBBLE -> Blocks.COBBLESTONE.defaultBlockState();
                case DIRT -> Blocks.DIRT.defaultBlockState();
                case GRASS_BLOCK -> Blocks.GRASS_BLOCK.defaultBlockState();
                case LADDER_EAST -> Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.EAST);
                case MOSSY -> Blocks.MOSSY_COBBLESTONE.defaultBlockState();
                case STAIR_EAST_BOTTOM -> stair(Direction.EAST, Half.BOTTOM);
                case STAIR_EAST_TOP -> stair(Direction.EAST, Half.TOP);
                case STAIR_NORTH_BOTTOM -> stair(Direction.NORTH, Half.BOTTOM);
                case STAIR_NORTH_TOP -> stair(Direction.NORTH, Half.TOP);
                case STAIR_SOUTH_BOTTOM -> stair(Direction.SOUTH, Half.BOTTOM);
                case STAIR_SOUTH_TOP -> stair(Direction.SOUTH, Half.TOP);
                case STAIR_WEST_BOTTOM -> stair(Direction.WEST, Half.BOTTOM);
                case STAIR_WEST_TOP -> stair(Direction.WEST, Half.TOP);
                case TALL_GRASS -> Blocks.GRASS.defaultBlockState();
            };
        }
    }

    private static final Material AIR = Material.AIR;
    private static final Material BARS = Material.BARS;
    private static final Material CHISELED_BRICK = Material.CHISELED_BRICK;
    private static final Material COBBLE = Material.COBBLE;
    private static final Material DIRT = Material.DIRT;
    private static final Material GRASS_BLOCK = Material.GRASS_BLOCK;
    private static final Material LADDER_EAST = Material.LADDER_EAST;
    private static final Material MOSSY = Material.MOSSY;
    private static final Material STAIR_EAST_BOTTOM = Material.STAIR_EAST_BOTTOM;
    private static final Material STAIR_EAST_TOP = Material.STAIR_EAST_TOP;
    private static final Material STAIR_NORTH_BOTTOM = Material.STAIR_NORTH_BOTTOM;
    private static final Material STAIR_NORTH_TOP = Material.STAIR_NORTH_TOP;
    private static final Material STAIR_SOUTH_BOTTOM = Material.STAIR_SOUTH_BOTTOM;
    private static final Material STAIR_SOUTH_TOP = Material.STAIR_SOUTH_TOP;
    private static final Material STAIR_WEST_BOTTOM = Material.STAIR_WEST_BOTTOM;
    private static final Material STAIR_WEST_TOP = Material.STAIR_WEST_TOP;
    private static final Material TALL_GRASS = Material.TALL_GRASS;

    private static final List<Voxel> VOXELS = buildVoxels();
    private static volatile List<Write> plan;

    private LegacyMound() {}

    public static List<Voxel> voxels() {
        return VOXELS;
    }

    public static List<Write> plan() {
        var resolved = plan;
        if (resolved == null) {
            var states = new EnumMap<Material, BlockState>(Material.class);
            for (var m : Material.values()) states.put(m, m.toBlockState());
            var writes = new ArrayList<Write>(VOXELS.size());
            for (var v : VOXELS) writes.add(new Write(v.offset(), states.get(v.material()), 3));
            plan = resolved = List.copyOf(writes);
        }
        return resolved;
    }

    private static BlockState stair(Direction facing, Half half) {
        return Blocks.COBBLESTONE_STAIRS.defaultBlockState()
                .setValue(StairBlock.FACING, facing)
                .setValue(StairBlock.HALF, half);
    }

    private static final class Builder {
        private final Map<BlockPos, Material> cells = new LinkedHashMap<>(2560);

        void set(int x, int y, int z, Material state) {
            cells.put(new BlockPos(x, y, z), state);
        }

        void layer(int y, int x0, int z0, int x1, int z1, Material state) {
            box(x0, y, z0, x1, y, z1, state);
        }

        void box(int x0, int y0, int z0, int x1, int y1, int z1, Material state) {
            for (int y = y0; y <= y1; y++) {
                for (int x = x0; x <= x1; x++) {
                    for (int z = z0; z <= z1; z++) {
                        cells.put(new BlockPos(x, y, z), state);
                    }
                }
            }
        }

        List<Voxel> build() {
            var out = new ArrayList<Voxel>(cells.size());
            for (var entry : cells.entrySet()) {
                out.add(new Voxel(entry.getKey(), entry.getValue()));
            }
            return List.copyOf(out);
        }
    }

    private static List<Voxel> buildVoxels() {
        var b = new Builder();
        buildLowerCrypt(b);
        buildUpperChambers(b);
        buildMoundSlope(b);
        buildMoundCrown(b);
        return b.build();
    }

    private static void buildLowerCrypt(Builder b) {
        b.layer(0, 6, 6, 6, 12, COBBLE);
        b.set(7, 0, 6, COBBLE);
        b.set(7, 0, 7, MOSSY);
        b.layer(0, 7, 8, 7, 9, COBBLE);
        b.layer(0, 7, 10, 7, 11, MOSSY);
        b.layer(0, 8, 6, 8, 12, COBBLE);
        b.layer(0, 9, 6, 9, 7, COBBLE);
        b.layer(0, 9, 8, 10, 8, MOSSY);
        b.layer(0, 9, 9, 10, 9, COBBLE);
        b.layer(0, 9, 10, 9, 11, MOSSY);
        b.layer(0, 9, 12, 12, 12, COBBLE);
        b.set(10, 0, 7, MOSSY);
        b.set(10, 0, 10, COBBLE);
        b.set(10, 0, 11, MOSSY);
        b.layer(0, 11, 6, 12, 9, COBBLE);
        b.set(11, 0, 10, MOSSY);
        b.layer(0, 11, 11, 12, 11, COBBLE);
        b.box(7, 0, 12, 7, 1, 12, COBBLE);
        b.box(10, 0, 6, 10, 1, 6, COBBLE);
        b.box(12, 0, 10, 12, 2, 10, COBBLE);
        b.layer(1, 6, 6, 7, 6, MOSSY);
        b.layer(1, 6, 7, 6, 8, COBBLE);
        b.layer(1, 6, 9, 6, 10, MOSSY);
        b.layer(1, 6, 11, 6, 12, COBBLE);
        b.set(8, 1, 6, COBBLE);
        b.set(8, 1, 7, AIR);
        b.layer(1, 8, 8, 9, 10, AIR);
        b.set(8, 1, 11, AIR);
        b.layer(1, 8, 12, 9, 12, MOSSY);
        b.set(9, 1, 6, MOSSY);
        b.layer(1, 10, 7, 10, 8, AIR);
        b.layer(1, 10, 10, 10, 11, AIR);
        b.set(10, 1, 12, COBBLE);
        b.layer(1, 11, 6, 11, 12, COBBLE);
        b.set(12, 1, 6, MOSSY);
        b.layer(1, 12, 7, 12, 8, COBBLE);
        b.set(12, 1, 9, MOSSY);
        b.layer(1, 12, 11, 12, 12, MOSSY);
        b.box(7, 1, 7, 7, 4, 8, AIR);
        b.box(7, 1, 9, 7, 4, 9, LADDER_EAST);
        b.box(7, 1, 10, 7, 4, 11, AIR);
        b.layer(2, 6, 6, 6, 12, COBBLE);
        b.layer(2, 7, 6, 10, 6, COBBLE);
        b.layer(2, 7, 12, 12, 12, COBBLE);
        b.layer(2, 11, 6, 12, 9, COBBLE);
        b.set(11, 2, 10, MOSSY);
        b.layer(2, 11, 11, 12, 11, COBBLE);
        b.box(8, 2, 7, 10, 4, 11, AIR);
        b.layer(3, 6, 6, 12, 6, COBBLE);
        b.set(6, 3, 7, COBBLE);
        b.set(6, 3, 8, MOSSY);
        b.layer(3, 6, 9, 6, 12, COBBLE);
        b.layer(3, 7, 12, 8, 12, COBBLE);
        b.set(9, 3, 12, MOSSY);
        b.set(10, 3, 12, COBBLE);
        b.layer(3, 11, 7, 12, 8, COBBLE);
        b.set(11, 3, 9, MOSSY);
        b.layer(3, 11, 10, 12, 12, COBBLE);
        b.set(12, 3, 9, COBBLE);
        b.layer(4, 3, 3, 4, 15, COBBLE);
        b.layer(4, 5, 3, 9, 4, COBBLE);
        b.layer(4, 5, 5, 5, 9, COBBLE);
        b.set(5, 4, 10, MOSSY);
        b.layer(4, 5, 11, 5, 12, COBBLE);
        b.set(5, 4, 13, MOSSY);
        b.layer(4, 5, 14, 13, 15, COBBLE);
        b.layer(4, 6, 5, 6, 6, COBBLE);
        b.layer(4, 6, 7, 6, 8, STAIR_WEST_BOTTOM);
        b.set(6, 4, 9, COBBLE);
        b.layer(4, 6, 10, 6, 11, STAIR_WEST_BOTTOM);
        b.layer(4, 6, 13, 11, 13, COBBLE);
        b.set(7, 4, 5, COBBLE);
        b.layer(4, 7, 6, 10, 6, STAIR_NORTH_BOTTOM);
        b.layer(4, 7, 12, 10, 12, STAIR_SOUTH_BOTTOM);
        b.set(8, 4, 5, MOSSY);
        b.layer(4, 9, 5, 10, 5, COBBLE);
        b.set(10, 4, 3, COBBLE);
        b.set(10, 4, 4, MOSSY);
        b.layer(4, 11, 3, 13, 6, COBBLE);
        b.layer(4, 11, 7, 11, 11, STAIR_EAST_BOTTOM);
        b.layer(4, 12, 7, 13, 7, COBBLE);
        b.layer(4, 12, 8, 13, 8, MOSSY);
        b.layer(4, 12, 9, 13, 12, COBBLE);
        b.set(12, 4, 13, MOSSY);
        b.set(13, 4, 13, COBBLE);
        b.layer(4, 14, 3, 15, 13, COBBLE);
        b.set(14, 4, 14, MOSSY);
        b.layer(4, 14, 15, 15, 15, COBBLE);
        b.set(15, 4, 14, COBBLE);
        b.box(11, 4, 12, 11, 6, 12, COBBLE);
        b.box(6, 4, 12, 6, 7, 12, COBBLE);
    }

    private static void buildUpperChambers(Builder b) {
        b.layer(5, 3, 3, 15, 3, COBBLE);
        b.layer(5, 3, 4, 3, 6, COBBLE);
        b.layer(5, 3, 7, 3, 8, MOSSY);
        b.layer(5, 3, 9, 3, 15, COBBLE);
        b.layer(5, 4, 5, 4, 6, AIR);
        b.layer(5, 4, 12, 4, 13, AIR);
        b.layer(5, 4, 15, 5, 15, COBBLE);
        b.layer(5, 5, 4, 13, 5, AIR);
        b.set(5, 5, 6, AIR);
        b.set(5, 5, 12, AIR);
        b.layer(5, 5, 13, 14, 14, AIR);
        b.set(6, 5, 15, MOSSY);
        b.layer(5, 7, 15, 14, 15, COBBLE);
        b.set(11, 5, 6, COBBLE);
        b.layer(5, 14, 4, 14, 7, COBBLE);
        b.set(14, 5, 8, STAIR_NORTH_BOTTOM);
        b.layer(5, 14, 9, 14, 12, AIR);
        b.layer(5, 15, 4, 15, 15, COBBLE);
        b.box(4, 5, 7, 13, 6, 11, AIR);
        b.box(6, 5, 6, 6, 6, 6, MOSSY);
        b.box(12, 5, 12, 13, 6, 12, AIR);
        b.box(7, 5, 6, 10, 7, 6, AIR);
        b.box(7, 5, 12, 10, 7, 12, AIR);
        b.box(12, 5, 6, 13, 7, 6, AIR);
        b.layer(6, 3, 3, 3, 12, COBBLE);
        b.set(3, 6, 13, MOSSY);
        b.set(3, 6, 14, COBBLE);
        b.layer(6, 3, 15, 6, 15, COBBLE);
        b.set(4, 6, 3, COBBLE);
        b.set(5, 6, 3, MOSSY);
        b.layer(6, 6, 3, 7, 3, COBBLE);
        b.set(7, 6, 15, MOSSY);
        b.set(8, 6, 3, MOSSY);
        b.layer(6, 8, 15, 9, 15, COBBLE);
        b.layer(6, 9, 3, 10, 3, COBBLE);
        b.set(10, 6, 15, MOSSY);
        b.set(11, 6, 3, MOSSY);
        b.set(11, 6, 6, MOSSY);
        b.layer(6, 11, 15, 13, 15, COBBLE);
        b.layer(6, 12, 3, 14, 3, COBBLE);
        b.set(14, 6, 4, COBBLE);
        b.set(14, 6, 5, MOSSY);
        b.set(14, 6, 6, COBBLE);
        b.set(14, 6, 7, STAIR_NORTH_BOTTOM);
        b.layer(6, 14, 8, 14, 12, AIR);
        b.set(14, 6, 15, MOSSY);
        b.layer(6, 15, 3, 15, 9, COBBLE);
        b.set(15, 6, 10, MOSSY);
        b.layer(6, 15, 11, 15, 15, COBBLE);
        b.box(4, 6, 4, 13, 7, 5, AIR);
        b.box(4, 6, 6, 5, 7, 6, AIR);
        b.box(4, 6, 12, 5, 7, 12, AIR);
        b.box(4, 6, 13, 14, 7, 14, AIR);
        b.layer(7, 3, 3, 3, 10, COBBLE);
        b.set(3, 7, 11, MOSSY);
        b.layer(7, 3, 12, 3, 14, COBBLE);
        b.set(4, 7, 3, MOSSY);
        b.layer(7, 4, 7, 14, 11, AIR);
        b.layer(7, 5, 3, 15, 3, COBBLE);
        b.set(11, 7, 6, COBBLE);
        b.set(11, 7, 12, MOSSY);
        b.layer(7, 12, 12, 14, 12, AIR);
        b.layer(7, 14, 4, 14, 5, COBBLE);
        b.set(14, 7, 6, STAIR_NORTH_BOTTOM);
        b.layer(7, 15, 4, 15, 10, COBBLE);
        b.set(15, 7, 11, MOSSY);
        b.layer(7, 15, 12, 15, 14, COBBLE);
        b.box(3, 7, 15, 15, 8, 15, COBBLE);
        b.box(6, 7, 6, 6, 8, 6, COBBLE);
        b.layer(8, 0, 4, 2, 6, DIRT);
        b.layer(8, 0, 7, 1, 7, DIRT);
        b.layer(8, 0, 8, 1, 10, COBBLE);
        b.layer(8, 0, 11, 1, 11, DIRT);
        b.layer(8, 0, 12, 2, 14, DIRT);
        b.layer(8, 1, 3, 2, 3, DIRT);
        b.layer(8, 1, 15, 2, 15, DIRT);
        b.layer(8, 2, 2, 3, 2, DIRT);
        b.set(2, 8, 7, COBBLE);
        b.layer(8, 2, 8, 4, 8, COBBLE);
        b.set(2, 8, 9, MOSSY);
        b.layer(8, 2, 10, 2, 11, COBBLE);
        b.layer(8, 2, 16, 3, 16, DIRT);
        b.set(3, 8, 1, DIRT);
        b.layer(8, 3, 4, 3, 6, COBBLE);
        b.set(3, 8, 7, MOSSY);
        b.layer(8, 3, 9, 3, 10, COBBLE);
        b.layer(8, 3, 11, 4, 14, COBBLE);
        b.set(3, 8, 17, DIRT);
        b.layer(8, 4, 0, 14, 2, DIRT);
        b.layer(8, 4, 4, 4, 5, MOSSY);
        b.layer(8, 4, 6, 4, 7, COBBLE);
        b.layer(8, 4, 9, 4, 10, MOSSY);
        b.layer(8, 4, 16, 14, 18, DIRT);
        b.set(5, 8, 4, MOSSY);
        b.layer(8, 5, 5, 5, 12, COBBLE);
        b.set(5, 8, 13, MOSSY);
        b.layer(8, 5, 14, 6, 14, COBBLE);
        b.layer(8, 6, 4, 7, 5, COBBLE);
        b.layer(8, 6, 7, 6, 11, STAIR_WEST_TOP);
        b.set(6, 8, 12, MOSSY);
        b.layer(8, 6, 13, 8, 13, COBBLE);
        b.layer(8, 7, 6, 10, 6, STAIR_NORTH_TOP);
        b.layer(8, 7, 7, 10, 11, AIR);
        b.layer(8, 7, 12, 10, 12, STAIR_SOUTH_TOP);
        b.set(7, 8, 14, MOSSY);
        b.layer(8, 8, 4, 9, 4, COBBLE);
        b.set(8, 8, 5, MOSSY);
        b.layer(8, 8, 14, 11, 14, COBBLE);
        b.layer(8, 9, 5, 12, 5, COBBLE);
        b.set(9, 8, 13, MOSSY);
        b.set(10, 8, 4, MOSSY);
        b.set(10, 8, 13, COBBLE);
        b.set(11, 8, 4, COBBLE);
        b.layer(8, 11, 6, 12, 6, COBBLE);
        b.layer(8, 11, 7, 11, 11, STAIR_EAST_TOP);
        b.layer(8, 11, 12, 13, 13, COBBLE);
        b.set(12, 8, 4, MOSSY);
        b.layer(8, 12, 7, 12, 8, MOSSY);
        b.layer(8, 12, 9, 12, 11, COBBLE);
        b.layer(8, 12, 14, 13, 14, MOSSY);
        b.layer(8, 13, 4, 13, 10, COBBLE);
        b.layer(8, 13, 11, 14, 11, MOSSY);
        b.set(14, 8, 4, COBBLE);
        b.set(14, 8, 5, STAIR_NORTH_BOTTOM);
        b.layer(8, 14, 6, 14, 9, AIR);
        b.set(14, 8, 10, COBBLE);
        b.set(14, 8, 12, MOSSY);
        b.layer(8, 14, 13, 14, 14, COBBLE);
        b.layer(8, 15, 1, 15, 2, DIRT);
        b.layer(8, 15, 4, 15, 14, COBBLE);
        b.layer(8, 15, 16, 15, 17, DIRT);
        b.layer(8, 16, 2, 16, 3, DIRT);
        b.layer(8, 16, 4, 18, 14, DIRT);
        b.layer(8, 16, 15, 16, 16, DIRT);
        b.set(17, 8, 3, DIRT);
        b.set(17, 8, 15, DIRT);
        b.box(3, 8, 3, 15, 9, 3, COBBLE);
    }

    private static void buildMoundSlope(Builder b) {
        b.layer(9, 0, 4, 0, 7, GRASS_BLOCK);
        b.set(0, 9, 8, STAIR_EAST_BOTTOM);
        b.layer(9, 0, 9, 2, 9, AIR);
        b.set(0, 9, 10, STAIR_EAST_BOTTOM);
        b.layer(9, 0, 11, 0, 14, GRASS_BLOCK);
        b.set(1, 9, 3, GRASS_BLOCK);
        b.layer(9, 1, 4, 2, 7, DIRT);
        b.layer(9, 1, 8, 2, 8, COBBLE);
        b.layer(9, 1, 10, 3, 10, COBBLE);
        b.layer(9, 1, 11, 2, 14, DIRT);
        b.set(1, 9, 15, GRASS_BLOCK);
        b.set(2, 9, 2, GRASS_BLOCK);
        b.set(2, 9, 3, DIRT);
        b.set(2, 9, 15, DIRT);
        b.set(2, 9, 16, GRASS_BLOCK);
        b.set(3, 9, 1, GRASS_BLOCK);
        b.set(3, 9, 2, DIRT);
        b.layer(9, 3, 4, 3, 8, COBBLE);
        b.set(3, 9, 11, COBBLE);
        b.set(3, 9, 12, MOSSY);
        b.layer(9, 3, 13, 3, 14, COBBLE);
        b.layer(9, 3, 15, 8, 15, COBBLE);
        b.set(3, 9, 16, DIRT);
        b.set(3, 9, 17, GRASS_BLOCK);
        b.layer(9, 4, 0, 8, 0, GRASS_BLOCK);
        b.layer(9, 4, 1, 14, 2, DIRT);
        b.layer(9, 4, 13, 14, 14, AIR);
        b.layer(9, 4, 16, 15, 17, DIRT);
        b.layer(9, 4, 18, 14, 18, GRASS_BLOCK);
        b.set(6, 9, 6, MOSSY);
        b.set(6, 9, 12, COBBLE);
        b.layer(9, 9, 0, 10, 0, DIRT);
        b.set(9, 9, 15, MOSSY);
        b.layer(9, 10, 15, 14, 15, COBBLE);
        b.layer(9, 11, 0, 14, 0, GRASS_BLOCK);
        b.set(15, 9, 1, GRASS_BLOCK);
        b.set(15, 9, 2, DIRT);
        b.layer(9, 15, 4, 15, 6, COBBLE);
        b.set(15, 9, 7, MOSSY);
        b.layer(9, 15, 8, 15, 15, COBBLE);
        b.set(16, 9, 2, GRASS_BLOCK);
        b.set(16, 9, 3, DIRT);
        b.layer(9, 16, 4, 17, 14, DIRT);
        b.set(16, 9, 15, DIRT);
        b.set(16, 9, 16, GRASS_BLOCK);
        b.set(17, 9, 3, GRASS_BLOCK);
        b.set(17, 9, 15, GRASS_BLOCK);
        b.layer(9, 18, 4, 18, 6, GRASS_BLOCK);
        b.layer(9, 18, 7, 18, 8, DIRT);
        b.layer(9, 18, 9, 18, 14, GRASS_BLOCK);
        b.box(3, 9, 9, 3, 10, 9, BARS);
        b.box(4, 9, 4, 14, 10, 5, AIR);
        b.box(4, 9, 6, 5, 10, 6, AIR);
        b.box(4, 9, 7, 14, 10, 11, AIR);
        b.box(4, 9, 12, 5, 10, 12, AIR);
        b.box(7, 9, 6, 10, 10, 6, AIR);
        b.box(7, 9, 12, 10, 10, 12, AIR);
        b.box(11, 9, 12, 11, 10, 12, MOSSY);
        b.box(12, 9, 6, 14, 10, 6, AIR);
        b.box(12, 9, 12, 14, 10, 12, AIR);
        b.box(11, 9, 6, 11, 11, 6, COBBLE);
        b.layer(10, 0, 4, 0, 5, TALL_GRASS);
        b.layer(10, 0, 8, 0, 10, AIR);
        b.set(1, 10, 3, TALL_GRASS);
        b.layer(10, 1, 4, 1, 5, GRASS_BLOCK);
        b.layer(10, 1, 6, 2, 7, DIRT);
        b.set(1, 10, 8, STAIR_EAST_BOTTOM);
        b.layer(10, 1, 9, 2, 9, AIR);
        b.set(1, 10, 10, STAIR_EAST_BOTTOM);
        b.layer(10, 1, 11, 1, 14, GRASS_BLOCK);
        b.set(1, 10, 15, TALL_GRASS);
        b.set(2, 10, 3, GRASS_BLOCK);
        b.layer(10, 2, 4, 2, 5, DIRT);
        b.layer(10, 2, 8, 3, 8, COBBLE);
        b.layer(10, 2, 11, 2, 14, DIRT);
        b.set(2, 10, 15, GRASS_BLOCK);
        b.set(3, 10, 2, GRASS_BLOCK);
        b.layer(10, 3, 3, 7, 3, COBBLE);
        b.layer(10, 3, 4, 3, 5, MOSSY);
        b.set(3, 10, 6, COBBLE);
        b.set(3, 10, 7, MOSSY);
        b.layer(10, 3, 10, 3, 15, COBBLE);
        b.set(3, 10, 16, GRASS_BLOCK);
        b.layer(10, 4, 1, 6, 1, GRASS_BLOCK);
        b.layer(10, 4, 2, 15, 2, DIRT);
        b.layer(10, 4, 13, 13, 14, AIR);
        b.set(4, 10, 15, MOSSY);
        b.layer(10, 4, 16, 15, 16, DIRT);
        b.layer(10, 4, 17, 6, 17, GRASS_BLOCK);
        b.layer(10, 5, 15, 7, 15, COBBLE);
        b.set(6, 10, 12, MOSSY);
        b.set(7, 10, 1, DIRT);
        b.layer(10, 7, 17, 8, 17, DIRT);
        b.set(8, 10, 1, GRASS_BLOCK);
        b.layer(10, 8, 3, 9, 3, MOSSY);
        b.layer(10, 8, 15, 9, 15, MOSSY);
        b.layer(10, 9, 0, 10, 0, GRASS_BLOCK);
        b.layer(10, 9, 1, 11, 1, DIRT);
        b.layer(10, 9, 17, 10, 17, GRASS_BLOCK);
        b.layer(10, 9, 18, 10, 18, TALL_GRASS);
        b.layer(10, 10, 3, 12, 3, COBBLE);
        b.set(10, 10, 15, COBBLE);
        b.set(11, 10, 15, MOSSY);
        b.layer(10, 11, 17, 13, 17, DIRT);
        b.layer(10, 12, 1, 14, 1, GRASS_BLOCK);
        b.layer(10, 12, 15, 15, 15, COBBLE);
        b.set(13, 10, 0, TALL_GRASS);
        b.set(13, 10, 3, MOSSY);
        b.layer(10, 14, 3, 15, 3, COBBLE);
        b.set(14, 10, 13, AIR);
        b.layer(10, 14, 17, 15, 17, GRASS_BLOCK);
        b.set(15, 10, 4, COBBLE);
        b.layer(10, 15, 6, 15, 7, COBBLE);
        b.set(15, 10, 8, MOSSY);
        b.set(15, 10, 9, COBBLE);
        b.layer(10, 15, 10, 15, 11, MOSSY);
        b.layer(10, 15, 12, 15, 13, COBBLE);
        b.set(15, 10, 14, MOSSY);
        b.layer(10, 16, 3, 16, 14, DIRT);
        b.set(16, 10, 15, GRASS_BLOCK);
        b.layer(10, 17, 4, 17, 10, GRASS_BLOCK);
        b.set(17, 10, 11, DIRT);
        b.layer(10, 17, 12, 17, 14, GRASS_BLOCK);
        b.set(18, 10, 5, TALL_GRASS);
        b.layer(10, 18, 7, 18, 8, GRASS_BLOCK);
        b.layer(10, 18, 12, 18, 14, TALL_GRASS);
        b.box(2, 10, 10, 2, 11, 10, MOSSY);
        b.box(6, 10, 6, 6, 11, 6, COBBLE);
        b.box(15, 10, 5, 15, 11, 5, MOSSY);
        b.layer(11, 1, 4, 1, 5, TALL_GRASS);
        b.layer(11, 1, 6, 1, 7, GRASS_BLOCK);
        b.layer(11, 1, 8, 1, 10, AIR);
        b.layer(11, 1, 12, 1, 14, TALL_GRASS);
        b.set(2, 11, 3, TALL_GRASS);
        b.layer(11, 2, 4, 2, 5, GRASS_BLOCK);
        b.layer(11, 2, 6, 2, 7, DIRT);
        b.set(2, 11, 8, COBBLE);
        b.set(2, 11, 9, CHISELED_BRICK);
        b.set(2, 11, 11, DIRT);
        b.layer(11, 2, 12, 2, 14, GRASS_BLOCK);
        b.set(3, 11, 3, GRASS_BLOCK);
        b.set(3, 11, 4, DIRT);
        b.layer(11, 3, 5, 3, 8, COBBLE);
        b.set(3, 11, 9, MOSSY);
        b.layer(11, 3, 10, 3, 13, COBBLE);
        b.set(3, 11, 14, DIRT);
        b.set(3, 11, 15, GRASS_BLOCK);
        b.set(4, 11, 2, GRASS_BLOCK);
        b.set(4, 11, 3, DIRT);
        b.set(4, 11, 4, COBBLE);
        b.layer(11, 4, 5, 4, 7, AIR);
        b.layer(11, 4, 8, 14, 10, AIR);
        b.layer(11, 4, 11, 4, 13, AIR);
        b.set(4, 11, 14, MOSSY);
        b.set(4, 11, 15, DIRT);
        b.layer(11, 4, 16, 8, 16, GRASS_BLOCK);
        b.set(5, 11, 2, DIRT);
        b.layer(11, 5, 3, 6, 3, COBBLE);
        b.layer(11, 5, 4, 13, 4, AIR);
        b.set(5, 11, 5, AIR);
        b.set(5, 11, 6, STAIR_EAST_TOP);
        b.set(5, 11, 7, AIR);
        b.set(5, 11, 11, AIR);
        b.set(5, 11, 12, STAIR_EAST_TOP);
        b.set(5, 11, 13, AIR);
        b.layer(11, 5, 14, 13, 14, AIR);
        b.set(5, 11, 15, COBBLE);
        b.layer(11, 6, 2, 8, 2, GRASS_BLOCK);
        b.set(6, 11, 5, STAIR_SOUTH_TOP);
        b.set(6, 11, 7, STAIR_NORTH_TOP);
        b.set(6, 11, 11, STAIR_SOUTH_TOP);
        b.set(6, 11, 12, COBBLE);
        b.set(6, 11, 13, STAIR_NORTH_TOP);
        b.set(6, 11, 15, MOSSY);
        b.set(6, 11, 17, TALL_GRASS);
        b.set(7, 11, 1, GRASS_BLOCK);
        b.set(7, 11, 3, MOSSY);
        b.set(7, 11, 5, AIR);
        b.set(7, 11, 6, STAIR_WEST_TOP);
        b.set(7, 11, 7, AIR);
        b.set(7, 11, 11, AIR);
        b.set(7, 11, 12, STAIR_WEST_TOP);
        b.set(7, 11, 13, AIR);
        b.layer(11, 7, 15, 13, 15, COBBLE);
        b.layer(11, 7, 17, 8, 17, GRASS_BLOCK);
        b.layer(11, 8, 3, 10, 3, COBBLE);
        b.layer(11, 8, 5, 9, 7, AIR);
        b.layer(11, 8, 11, 9, 13, AIR);
        b.set(9, 11, 1, GRASS_BLOCK);
        b.set(9, 11, 2, DIRT);
        b.layer(11, 9, 16, 10, 16, DIRT);
        b.layer(11, 10, 1, 11, 2, GRASS_BLOCK);
        b.set(10, 11, 5, AIR);
        b.set(10, 11, 6, STAIR_EAST_TOP);
        b.set(10, 11, 11, AIR);
        b.set(10, 11, 12, STAIR_EAST_TOP);
        b.set(10, 11, 13, AIR);
        b.set(10, 11, 17, TALL_GRASS);
        b.set(11, 11, 3, MOSSY);
        b.set(11, 11, 5, STAIR_SOUTH_TOP);
        b.set(11, 11, 7, STAIR_NORTH_TOP);
        b.set(11, 11, 11, STAIR_SOUTH_TOP);
        b.set(11, 11, 12, COBBLE);
        b.set(11, 11, 13, STAIR_NORTH_TOP);
        b.layer(11, 11, 16, 13, 17, GRASS_BLOCK);
        b.layer(11, 12, 2, 13, 2, DIRT);
        b.layer(11, 12, 3, 13, 3, COBBLE);
        b.set(12, 11, 5, AIR);
        b.set(12, 11, 6, STAIR_WEST_TOP);
        b.set(12, 11, 7, AIR);
        b.set(12, 11, 11, AIR);
        b.set(12, 11, 12, STAIR_WEST_TOP);
        b.set(12, 11, 13, AIR);
        b.layer(11, 13, 1, 14, 1, TALL_GRASS);
        b.layer(11, 13, 5, 14, 7, AIR);
        b.layer(11, 13, 11, 14, 13, AIR);
        b.layer(11, 14, 2, 15, 2, GRASS_BLOCK);
        b.layer(11, 14, 3, 15, 3, DIRT);
        b.set(14, 11, 4, COBBLE);
        b.set(14, 11, 14, COBBLE);
        b.layer(11, 14, 15, 15, 16, GRASS_BLOCK);
        b.layer(11, 15, 4, 16, 4, DIRT);
        b.layer(11, 15, 6, 15, 9, COBBLE);
        b.set(15, 11, 10, MOSSY);
        b.layer(11, 15, 11, 15, 13, COBBLE);
        b.set(15, 11, 14, DIRT);
        b.set(16, 11, 3, GRASS_BLOCK);
        b.set(16, 11, 5, DIRT);
        b.layer(11, 16, 6, 16, 10, GRASS_BLOCK);
        b.layer(11, 16, 11, 16, 12, DIRT);
        b.layer(11, 16, 13, 16, 14, GRASS_BLOCK);
        b.set(17, 11, 7, TALL_GRASS);
        b.set(17, 11, 11, GRASS_BLOCK);
    }

    private static void buildMoundCrown(Builder b) {
        b.layer(12, 2, 6, 3, 11, GRASS_BLOCK);
        b.set(2, 12, 14, TALL_GRASS);
        b.layer(12, 3, 4, 3, 5, GRASS_BLOCK);
        b.layer(12, 3, 12, 3, 14, GRASS_BLOCK);
        b.layer(12, 4, 3, 15, 3, GRASS_BLOCK);
        b.set(4, 12, 4, GRASS_BLOCK);
        b.set(4, 12, 5, COBBLE);
        b.layer(12, 4, 6, 5, 11, COBBLE);
        b.layer(12, 4, 12, 4, 13, COBBLE);
        b.set(4, 12, 14, DIRT);
        b.set(4, 12, 15, GRASS_BLOCK);
        b.set(5, 12, 2, GRASS_BLOCK);
        b.layer(12, 5, 4, 13, 5, COBBLE);
        b.set(5, 12, 12, MOSSY);
        b.layer(12, 5, 13, 5, 14, COBBLE);
        b.set(5, 12, 15, DIRT);
        b.set(6, 12, 6, MOSSY);
        b.layer(12, 6, 7, 7, 7, COBBLE);
        b.layer(12, 6, 8, 10, 8, COBBLE);
        b.layer(12, 6, 9, 7, 9, MOSSY);
        b.layer(12, 6, 10, 9, 14, COBBLE);
        b.layer(12, 6, 15, 13, 15, GRASS_BLOCK);
        b.set(7, 12, 2, TALL_GRASS);
        b.layer(12, 7, 6, 11, 6, COBBLE);
        b.layer(12, 8, 7, 9, 7, MOSSY);
        b.layer(12, 8, 9, 9, 9, COBBLE);
        b.set(9, 12, 2, GRASS_BLOCK);
        b.layer(12, 9, 16, 10, 16, GRASS_BLOCK);
        b.set(10, 12, 2, TALL_GRASS);
        b.set(10, 12, 7, COBBLE);
        b.set(10, 12, 9, MOSSY);
        b.layer(12, 10, 10, 10, 11, COBBLE);
        b.set(10, 12, 12, MOSSY);
        b.layer(12, 10, 13, 10, 14, COBBLE);
        b.layer(12, 11, 7, 14, 10, COBBLE);
        b.set(11, 12, 11, COBBLE);
        b.layer(12, 11, 12, 13, 14, COBBLE);
        b.layer(12, 12, 2, 13, 2, GRASS_BLOCK);
        b.set(12, 12, 6, MOSSY);
        b.set(12, 12, 11, MOSSY);
        b.layer(12, 13, 6, 14, 6, COBBLE);
        b.set(13, 12, 11, COBBLE);
        b.set(13, 12, 17, TALL_GRASS);
        b.set(14, 12, 4, GRASS_BLOCK);
        b.set(14, 12, 5, COBBLE);
        b.layer(12, 14, 11, 14, 13, COBBLE);
        b.set(14, 12, 14, GRASS_BLOCK);
        b.layer(12, 14, 15, 15, 16, TALL_GRASS);
        b.set(15, 12, 2, TALL_GRASS);
        b.layer(12, 15, 4, 15, 8, GRASS_BLOCK);
        b.layer(12, 15, 9, 15, 10, DIRT);
        b.layer(12, 15, 11, 15, 14, GRASS_BLOCK);
        b.set(16, 12, 3, TALL_GRASS);
        b.layer(12, 16, 4, 16, 5, GRASS_BLOCK);
        b.layer(12, 16, 6, 16, 8, TALL_GRASS);
        b.set(16, 12, 10, TALL_GRASS);
        b.layer(12, 16, 11, 16, 12, GRASS_BLOCK);
        b.layer(13, 3, 7, 3, 8, TALL_GRASS);
        b.layer(13, 4, 3, 4, 4, TALL_GRASS);
        b.layer(13, 4, 5, 6, 14, GRASS_BLOCK);
        b.layer(13, 5, 2, 5, 3, TALL_GRASS);
        b.layer(13, 5, 4, 13, 4, GRASS_BLOCK);
        b.set(5, 13, 15, GRASS_BLOCK);
        b.layer(13, 7, 5, 9, 5, GRASS_BLOCK);
        b.set(7, 13, 6, GRASS_BLOCK);
        b.layer(13, 7, 7, 7, 9, DIRT);
        b.layer(13, 7, 10, 7, 11, GRASS_BLOCK);
        b.layer(13, 7, 12, 13, 14, GRASS_BLOCK);
        b.layer(13, 8, 6, 9, 7, DIRT);
        b.layer(13, 8, 8, 11, 10, DIRT);
        b.set(8, 13, 11, GRASS_BLOCK);
        b.set(9, 13, 2, TALL_GRASS);
        b.layer(13, 9, 3, 11, 3, TALL_GRASS);
        b.layer(13, 9, 11, 10, 11, DIRT);
        b.layer(13, 10, 5, 10, 6, DIRT);
        b.set(10, 13, 7, GRASS_BLOCK);
        b.layer(13, 11, 5, 12, 5, GRASS_BLOCK);
        b.layer(13, 11, 6, 11, 7, DIRT);
        b.layer(13, 11, 11, 12, 11, GRASS_BLOCK);
        b.set(12, 13, 6, GRASS_BLOCK);
        b.layer(13, 12, 7, 12, 8, DIRT);
        b.set(12, 13, 9, GRASS_BLOCK);
        b.set(12, 13, 10, DIRT);
        b.layer(13, 13, 5, 14, 11, GRASS_BLOCK);
        b.layer(13, 14, 12, 14, 13, GRASS_BLOCK);
        b.layer(13, 15, 3, 15, 4, TALL_GRASS);
        b.set(15, 13, 7, TALL_GRASS);
        b.layer(13, 15, 9, 15, 10, GRASS_BLOCK);
        b.layer(13, 15, 12, 15, 14, TALL_GRASS);
        b.layer(14, 4, 6, 4, 7, TALL_GRASS);
        b.layer(14, 4, 9, 4, 10, TALL_GRASS);
        b.layer(14, 4, 12, 6, 14, TALL_GRASS);
        b.set(5, 14, 11, TALL_GRASS);
        b.set(5, 14, 15, TALL_GRASS);
        b.layer(14, 7, 7, 7, 9, GRASS_BLOCK);
        b.set(7, 14, 12, TALL_GRASS);
        b.set(7, 14, 14, TALL_GRASS);
        b.layer(14, 8, 6, 9, 7, GRASS_BLOCK);
        b.layer(14, 8, 8, 11, 10, GRASS_BLOCK);
        b.layer(14, 8, 12, 8, 14, TALL_GRASS);
        b.set(9, 14, 4, TALL_GRASS);
        b.layer(14, 9, 11, 10, 11, GRASS_BLOCK);
        b.set(9, 14, 13, TALL_GRASS);
        b.layer(14, 10, 5, 10, 6, GRASS_BLOCK);
        b.layer(14, 10, 12, 11, 12, TALL_GRASS);
        b.layer(14, 11, 6, 11, 7, GRASS_BLOCK);
        b.set(11, 14, 13, TALL_GRASS);
        b.layer(14, 12, 7, 12, 8, GRASS_BLOCK);
        b.set(12, 14, 10, GRASS_BLOCK);
        b.layer(14, 12, 11, 14, 13, TALL_GRASS);
        b.set(12, 14, 14, TALL_GRASS);
        b.layer(15, 8, 8, 8, 9, TALL_GRASS);
        b.layer(15, 9, 8, 11, 10, TALL_GRASS);
        b.set(10, 15, 6, TALL_GRASS);
        b.set(12, 15, 10, TALL_GRASS);
    }

    public static boolean generate(ServerLevel level, BlockPos origin, RandomSource random) {
        if (origin.getY() - 1 < level.getMinBuildHeight() || origin.getY() + 18 >= level.getMaxBuildHeight()) return false;
        for (int[] p : new int[][]{{9, 9}, {0, 0}, {18, 0}, {18, 18}, {0, 18}})
            if (!LegacySurfaceRuins.valid(level, origin.offset(p[0], 9, p[1]))) return false;
        generateStructure(level, origin, random, new BoundingBox(origin.getX(), level.getMinBuildHeight(), origin.getZ(), origin.getX() + 18, level.getMaxBuildHeight() - 1, origin.getZ() + 18));
        return true;
    }

    public static void generateStructure(WorldGenLevel level, BlockPos origin, RandomSource random, BoundingBox clip) {
        var writes = plan();
        for (var write : writes) {
            var target = origin.offset(write.offset());
            if (clip.isInside(target)) level.setBlock(target, write.state(), write.flags());
        }
        // Legacy metadata did not store pane connections. Resolve them after all
        // room walls exist, and let worldgen finish edges spanning chunk clips.
        for (var write : writes) {
            var target = origin.offset(write.offset());
            if (!clip.isInside(target) || !write.state().is(Blocks.IRON_BARS)) continue;
            var state = level.getBlockState(target);
            if (!state.is(Blocks.IRON_BARS)) continue;
            level.setBlock(target, Block.updateFromNeighbourShapes(state, level, target), 2);
            level.getChunk(target).markPosForPostprocessing(target);
        }
        for (int z : new int[]{7, 11}) {
            float roll = random.nextFloat();
            int rarity = roll < .1f ? 2 : roll < .33f ? 1 : 0;
            boolean crate = random.nextFloat() < .3f;
            var target = origin.offset(9, 1, z);
            if (clip.isInside(target)) level.setBlock(target, TCEldritch.loot(crate, rarity).defaultBlockState(), 3);
        }
        var chest = origin.offset(10, 1, 9);
        boolean trapped = random.nextInt(3) == 0;
        long chestSeed = random.nextLong();
        boolean extra = random.nextInt(5) == 0;
        if (clip.isInside(chest)) {
            level.setBlock(chest, (trapped ? Blocks.TRAPPED_CHEST : Blocks.CHEST).defaultBlockState(), 3);
            if (level.getBlockEntity(chest) instanceof ChestBlockEntity inventory)
                inventory.setLootTable(ResourceLocation.parse("thaumacontinuum:chests/" + (extra ? "dungeon_double" : "dungeon")), chestSeed);
        }
        var trap = origin.offset(10, -1, 9);
        if (trapped && clip.isInside(trap)) level.setBlock(trap, Blocks.TNT.defaultBlockState(), 3);
        for (int z : new int[]{4, 14}) {
            var pos = origin.offset(4, 5, z);
            if (clip.isInside(pos)) LegacySurfaceRuins.spawner(level, pos, z == 4 ? EntityType.SKELETON : EntityType.ZOMBIE, random);
        }
    }
}
