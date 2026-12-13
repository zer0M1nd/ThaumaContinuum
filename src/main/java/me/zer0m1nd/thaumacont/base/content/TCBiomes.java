package me.zer0m1nd.thaumacont.base.content;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.biome.Biome;

/** Dynamic biome entries are supplied by generated data packs. */
public  class TCBiomes {
    public static final net.minecraft.tags.TagKey<Biome> MAGICAL_FORESTS=net.minecraft.tags.TagKey.create(Registries.BIOME,ResourceLocation.parse("thaumacontinuum:magical_forests"));
    public static final ResourceKey<Biome> MAGICAL_FOREST=ResourceKey.create(Registries.BIOME,ResourceLocation.parse("thaumacontinuum:magical_forest"));
    public static final ResourceKey<Biome> TAINTED_LAND=ResourceKey.create(Registries.BIOME,ResourceLocation.parse("thaumacontinuum:tainted_land"));
    public static final ResourceKey<Biome> OUTER_LANDS=ResourceKey.create(Registries.BIOME,ResourceLocation.parse("thaumacontinuum:outer_lands"));
    public static final ResourceKey<Biome> EERIE=ResourceKey.create(Registries.BIOME,ResourceLocation.parse("thaumacontinuum:eerie"));
    private TCBiomes() {}
    public static boolean isTainted(LevelReader level,BlockPos pos) { var biome=level.getBiome(pos);return biome.is(TAINTED_LAND)||me.zer0m1nd.thaumacont.base.api.worldgen.NaturalGenerationRules.additionallyTainted(biome); }
}
