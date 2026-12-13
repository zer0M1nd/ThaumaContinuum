package me.zer0m1nd.thaumacont.base.content;

import java.time.MonthDay;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.biome.*;
import net.minecraftforge.event.level.LevelEvent;
import me.zer0m1nd.thaumacont.base.config.TCConfig;

/** Native biome tags admit all current Nether and seasonal forest families. */
public  class FireBatSpawning {
    private FireBatSpawning() {}
    public static void potentialSpawns(LevelEvent.PotentialSpawns event) { potentialSpawns(event,MonthDay.now()); }
    static void potentialSpawns(LevelEvent.PotentialSpawns event,MonthDay date) {
        if(event.getMobCategory()!=MobCategory.MONSTER || !TCConfig.SERVER.spawns(TCConfig.SpawnKind.FIRE_BATS))return;
        var biome = event.getLevel().getBiome(event.getPos());
        int weight = weight(biome, date);
        if (weight <= 0 || event.getSpawnerDataList().stream().anyMatch(row -> row.type == TCEntities.FIRE_BAT.get())) return;
        boolean nether = biome.is(net.minecraft.tags.BiomeTags.IS_NETHER);
        // Warped forests have a single native monster entry of weight one. A full wastes pack overwhelms it.
        int min = nether && !biome.is(Biomes.WARPED_FOREST) ? 4 : 1;
        int max = nether ? min : 2;
        event.addSpawnerData(NaturalSpawnEntries.get(TCEntities.FIRE_BAT.get(), weight, min, max));
    }
    static int weight(Holder<Biome> biome,MonthDay date) {
        // Modern native spawn attempts, range and competing pools differ from 1.7.10.
        // Calibrated against original-client/dedicated-server counts, not the old raw weight.
        if (biome.is(Biomes.WARPED_FOREST)) return 1;
        if(biome.is(net.minecraft.tags.BiomeTags.IS_NETHER))return 41;
        if(date.equals(MonthDay.of(10,31)) && (biome.is(net.minecraft.tags.BiomeTags.IS_FOREST)||biome.is(Biomes.PLAINS)
                ||biome.is(net.minecraft.tags.BiomeTags.IS_TAIGA)||biome.is(net.minecraft.tags.BiomeTags.IS_JUNGLE)))return 5;
        return 0;
    }
    public static boolean maySpawn(EntityType<FireBatEntity> type,ServerLevelAccessor level,MobSpawnType reason,BlockPos pos,RandomSource random) {
        return TCConfig.SERVER.spawns(TCConfig.SpawnKind.FIRE_BATS) && level.getDifficulty()!=Difficulty.PEACEFUL
                && level.getMaxLocalRawBrightness(pos)<=random.nextInt(7)
                && Mob.checkMobSpawnRules(type,level,reason,pos,random);
    }
}
