package me.zer0m1nd.thaumacont.base.data;

import java.util.concurrent.CompletableFuture;
import net.minecraft.core.HolderLookup;
import net.minecraft.data.PackOutput;
import net.minecraft.tags.BlockTags;
import net.minecraftforge.common.data.BlockTagsProvider;
import net.minecraftforge.common.data.ExistingFileHelper;
import me.zer0m1nd.thaumacont.base.ThaumaContinuum;
import me.zer0m1nd.thaumacont.base.content.TCTables;

public  class TableBlockTags extends BlockTagsProvider {
    public TableBlockTags(PackOutput output, CompletableFuture<HolderLookup.Provider> lookup, ExistingFileHelper helper) {
        super(output, lookup, ThaumaContinuum.MOD_ID, helper);
    }
    @Override protected void addTags(HolderLookup.Provider lookup) {
        tag(me.zer0m1nd.thaumacont.base.content.WandBookCreation.BOOKSHELVES).add(net.minecraft.world.level.block.Blocks.BOOKSHELF).addTag(net.minecraftforge.common.Tags.Blocks.BOOKSHELVES);
        tag(BlockTags.MINEABLE_WITH_AXE).add(me.zer0m1nd.thaumacont.base.content.TCArcane.MAGIC_BOX.get());
        tag(me.zer0m1nd.thaumacont.base.content.ArcaneEarListening.WOOD).add(me.zer0m1nd.thaumacont.base.content.TCArcane.MAGIC_BOX.get());
        noteMaterials();
        tag(me.zer0m1nd.thaumacont.base.content.ExcavationFocusItem.FAST_MATERIAL).add(ExcavationMaterials.vanilla())
                .addTag(me.zer0m1nd.thaumacont.base.content.ArcaneEarListening.ROCK);
        for(int ore=0;ore<8;ore++)for(var block:java.util.List.of(me.zer0m1nd.thaumacont.base.content.TCArcane.ore(ore),me.zer0m1nd.thaumacont.base.content.TCArcane.deepslateOre(ore))){tag(BlockTags.MINEABLE_WITH_PICKAXE).add(block);if(ore==0||ore==7)tag(BlockTags.NEEDS_IRON_TOOL).add(block);tag(BlockTags.create(net.minecraft.resources.ResourceLocation.parse(me.zer0m1nd.thaumacont.base.content.LegacyOreBlock.tag(ore)))).add(block);tag(BlockTags.create(net.minecraft.resources.ResourceLocation.parse("forge:ores"))).add(block);}
        tag(BlockTags.MINEABLE_WITH_PICKAXE).add(me.zer0m1nd.thaumacont.base.content.TCArcane.OBSIDIAN_TOTEM.get(),me.zer0m1nd.thaumacont.base.content.TCArcane.OBSIDIAN_NODE_TOTEM.get(),me.zer0m1nd.thaumacont.base.content.TCArcane.METAL_GRATE.get(),me.zer0m1nd.thaumacont.base.content.TCArcane.TRAVEL_PAVING.get(),me.zer0m1nd.thaumacont.base.content.TCArcane.WARDING_PAVING.get());
        tag(BlockTags.REPLACEABLE_BY_TREES).add(me.zer0m1nd.thaumacont.base.content.TCArcane.WARDING_BARRIER.get());
        var cosmetic=tag(me.zer0m1nd.thaumacont.base.content.WardingBarrierBlock.LEGACY_COSMETIC);
        for(var rule:TableScanProvider.rules()) if(rule.target().legacyKey()!=null&&rule.target().legacyKey().item().equals("Thaumcraft:blockCosmeticSolid")) cosmetic.add(net.minecraftforge.registries.ForgeRegistries.BLOCKS.getValue(net.minecraft.resources.ResourceLocation.parse(rule.block())));
        for(var entry:EldritchIdentities.all()) if(entry.block()&&entry.legacy().equals("blockCosmeticSolid")) cosmetic.add(net.minecraftforge.registries.ForgeRegistries.BLOCKS.getValue(net.minecraft.resources.ResourceLocation.parse("thaumacontinuum:"+entry.name())));
        cosmetic.add(me.zer0m1nd.thaumacont.base.content.TCCleansing.TALLOW_BLOCK.get());
        tag(BlockTags.MINEABLE_WITH_PICKAXE).add(me.zer0m1nd.thaumacont.base.content.TCArcane.THAUMIUM_BLOCK.get());
        tag(BlockTags.MINEABLE_WITH_PICKAXE).add(me.zer0m1nd.thaumacont.base.content.TCArcane.GOLEM_FETTER.get());
        tag(BlockTags.BEACON_BASE_BLOCKS).add(me.zer0m1nd.thaumacont.base.content.TCArcane.THAUMIUM_BLOCK.get(),me.zer0m1nd.thaumacont.base.content.TCArcane.GOLEM_FETTER.get());
        tag(BlockTags.create(net.minecraft.resources.ResourceLocation.parse("forge:storage_blocks/thaumium"))).add(me.zer0m1nd.thaumacont.base.content.TCArcane.THAUMIUM_BLOCK.get());
        tag(BlockTags.create(net.minecraft.resources.ResourceLocation.parse("forge:storage_blocks"))).add(me.zer0m1nd.thaumacont.base.content.TCArcane.THAUMIUM_BLOCK.get());
        tag(BlockTags.MINEABLE_WITH_PICKAXE).add(me.zer0m1nd.thaumacont.base.content.TCCleansing.TALLOW_BLOCK.get());
        for (var entry:EldritchIdentities.all()) if (entry.block() && !entry.name().startsWith("loot_")) {
            var block=net.minecraftforge.registries.ForgeRegistries.BLOCKS.getValue(net.minecraft.resources.ResourceLocation.parse("thaumacontinuum:"+entry.name()));
            tag(BlockTags.MINEABLE_WITH_PICKAXE).add(block);
            if (entry.legacy().equals("blockEldritch")) tag(me.zer0m1nd.thaumacont.base.content.PortableHoleFocusItem.BLACKLIST).add(block);
        }
        tag(BlockTags.SLABS).add(me.zer0m1nd.thaumacont.base.content.TCEldritch.SLAB.get()); tag(BlockTags.STAIRS).add(me.zer0m1nd.thaumacont.base.content.TCEldritch.STAIRS.get());
        stabilizers().forEach(block->tag(me.zer0m1nd.thaumacont.base.content.InfusionLayout.STABILIZERS).add(block));
        tag(BlockTags.MINEABLE_WITH_PICKAXE).add(me.zer0m1nd.thaumacont.base.content.TCArcane.INFERNAL_FURNACE.get(),me.zer0m1nd.thaumacont.base.content.TCArcane.ADVANCED_ALCHEMY_FURNACE.get(),me.zer0m1nd.thaumacont.base.content.TCArcane.ADVANCED_ALCHEMICAL_CONSTRUCT.get(),me.zer0m1nd.thaumacont.base.content.TCArcane.ALCHEMICAL_CONSTRUCT.get(),me.zer0m1nd.thaumacont.base.content.TCArcane.MNEMONIC_MATRIX.get(),me.zer0m1nd.thaumacont.base.content.TCArcane.CHAOS_MATRIX.get(),me.zer0m1nd.thaumacont.base.content.TCArcane.THAUMIUM_CHEST.get(),me.zer0m1nd.thaumacont.base.content.TCArcane.VOID_CHEST.get(),me.zer0m1nd.thaumacont.base.content.TCArcane.THAUMATORIUM.get());
        tag(me.zer0m1nd.thaumacont.base.content.PortableHoleFocusItem.BLACKLIST).add(me.zer0m1nd.thaumacont.base.content.TCArcane.INFERNAL_FURNACE.get());
        for (String name:me.zer0m1nd.thaumacont.base.content.TCArcane.woodworkNames()) {
            var block=me.zer0m1nd.thaumacont.base.content.TCArcane.woodwork(name); tag(BlockTags.MINEABLE_WITH_AXE).add(block);
            tag(name.endsWith("planks") ? BlockTags.PLANKS : name.endsWith("slab") ? BlockTags.WOODEN_SLABS : BlockTags.WOODEN_STAIRS).add(block);
        }
        for (var wood : me.zer0m1nd.thaumacont.base.content.MagicalWood.ALL) {
            var family = BlockTags.create(wood.logs.location());
            tag(family).add(wood.log.get(), wood.wood.get(), wood.strippedLog.get(), wood.strippedWood.get());
            tag(BlockTags.LOGS_THAT_BURN).addTag(family);
            tag(BlockTags.WOODEN_FENCES).add(wood.fence.get());
            tag(BlockTags.FENCE_GATES).add(wood.gate.get());
            tag(BlockTags.WOODEN_DOORS).add(wood.door.get());
            tag(BlockTags.WOODEN_TRAPDOORS).add(wood.trapdoor.get());
            tag(BlockTags.WOODEN_BUTTONS).add(wood.button.get());
            tag(BlockTags.WOODEN_PRESSURE_PLATES).add(wood.plate.get());
            tag(BlockTags.STANDING_SIGNS).add(wood.sign.get());
            tag(BlockTags.WALL_SIGNS).add(wood.wallSign.get());
            tag(BlockTags.CEILING_HANGING_SIGNS).add(wood.hangingSign.get());
            tag(BlockTags.WALL_HANGING_SIGNS).add(wood.wallHangingSign.get());
            tag(net.minecraft.tags.BlockTags.create(net.minecraft.resources.ResourceLocation.parse("forge:stripped_logs"))).add(wood.strippedLog.get());
            tag(net.minecraft.tags.BlockTags.create(net.minecraft.resources.ResourceLocation.parse("forge:stripped_wood"))).add(wood.strippedWood.get());
            tag(net.minecraft.tags.BlockTags.create(net.minecraft.resources.ResourceLocation.parse("forge:fence_gates/wooden"))).add(wood.gate.get());
            tag(net.minecraft.tags.BlockTags.create(net.minecraft.resources.ResourceLocation.parse("forge:fences/wooden"))).add(wood.fence.get());
            tag(BlockTags.MINEABLE_WITH_AXE).add(wood.wood.get(), wood.strippedLog.get(), wood.strippedWood.get(), wood.fence.get(),
                    wood.gate.get(), wood.door.get(), wood.trapdoor.get(), wood.button.get(), wood.plate.get(),
                    wood.sign.get(), wood.wallSign.get(), wood.hangingSign.get(), wood.wallHangingSign.get());
            tag(me.zer0m1nd.thaumacont.base.content.ArcaneEarListening.WOOD).add(wood.wood.get(), wood.strippedLog.get(), wood.strippedWood.get(), wood.fence.get(),
                    wood.gate.get(), wood.door.get(), wood.trapdoor.get(), wood.button.get(), wood.plate.get(),
                    wood.sign.get(), wood.wallSign.get(), wood.hangingSign.get(), wood.wallHangingSign.get());
        }
        tag(BlockTags.LOGS).add(me.zer0m1nd.thaumacont.base.content.TCArcane.GREATWOOD_LOG.get(),me.zer0m1nd.thaumacont.base.content.TCArcane.SILVERWOOD_LOG.get(),me.zer0m1nd.thaumacont.base.content.TCArcane.SILVERWOOD_NODE_LOG.get());
        tag(BlockTags.LOGS_THAT_BURN).add(me.zer0m1nd.thaumacont.base.content.TCArcane.GREATWOOD_LOG.get(),me.zer0m1nd.thaumacont.base.content.TCArcane.SILVERWOOD_LOG.get(),me.zer0m1nd.thaumacont.base.content.TCArcane.SILVERWOOD_NODE_LOG.get());
        tag(BlockTags.MINEABLE_WITH_AXE).add(me.zer0m1nd.thaumacont.base.content.TCArcane.GREATWOOD_LOG.get(),me.zer0m1nd.thaumacont.base.content.TCArcane.SILVERWOOD_LOG.get(),me.zer0m1nd.thaumacont.base.content.TCArcane.SILVERWOOD_NODE_LOG.get());
        tag(BlockTags.LEAVES).add(me.zer0m1nd.thaumacont.base.content.TCArcane.GREATWOOD_LEAVES.get(),me.zer0m1nd.thaumacont.base.content.TCArcane.SILVERWOOD_LEAVES.get());
        tag(BlockTags.SAPLINGS).add(me.zer0m1nd.thaumacont.base.content.TCArcane.GREATWOOD_SAPLING.get(),me.zer0m1nd.thaumacont.base.content.TCArcane.SILVERWOOD_SAPLING.get());
        tag(me.zer0m1nd.thaumacont.base.content.CrucibleBlock.BELLOWS).add(me.zer0m1nd.thaumacont.base.content.TCArcane.BELLOWS.get());
        tag(BlockTags.MINEABLE_WITH_AXE).add(me.zer0m1nd.thaumacont.base.content.TCArcane.BELLOWS.get());
        tag(BlockTags.MINEABLE_WITH_AXE).add(me.zer0m1nd.thaumacont.base.content.TCArcane.LEVITATOR.get(),me.zer0m1nd.thaumacont.base.content.TCArcane.ARCANE_EAR.get());
        tag(BlockTags.MINEABLE_WITH_AXE).add(me.zer0m1nd.thaumacont.base.content.TCArcane.ARCANE_BORE_BASE.get(),me.zer0m1nd.thaumacont.base.content.TCArcane.ARCANE_BORE.get());
        tag(BlockTags.MINEABLE_WITH_PICKAXE).add(me.zer0m1nd.thaumacont.base.content.TCArcane.ARCANE_LAMP.get(),me.zer0m1nd.thaumacont.base.content.TCArcane.GROWTH_LAMP.get(),me.zer0m1nd.thaumacont.base.content.TCArcane.FERTILITY_LAMP.get(),me.zer0m1nd.thaumacont.base.content.TCArcane.AMBER_BLOCK.get());
        tag(BlockTags.MINEABLE_WITH_PICKAXE).add(me.zer0m1nd.thaumacont.base.content.TCArcane.CRUCIBLE.get());
        tag(BlockTags.MINEABLE_WITH_PICKAXE).add(me.zer0m1nd.thaumacont.base.content.TCArcane.ALEMBIC.get(),me.zer0m1nd.thaumacont.base.content.TCArcane.ALCHEMY_FURNACE.get());
        tag(BlockTags.MINEABLE_WITH_PICKAXE).add(
                me.zer0m1nd.thaumacont.base.content.TCArcane.ALCHEMY_CENTRIFUGE.get(),
                me.zer0m1nd.thaumacont.base.content.TCArcane.ESSENTIA_CRYSTALLIZER.get(),
                me.zer0m1nd.thaumacont.base.content.TCArcane.ESSENTIA_RESERVOIR.get(),
                me.zer0m1nd.thaumacont.base.content.TCArcane.ARCANE_SPA.get(),
                me.zer0m1nd.thaumacont.base.content.TCArcane.FLUX_SCRUBBER.get(),
                me.zer0m1nd.thaumacont.base.content.TCArcane.ARCANE_DOOR.get(),
                me.zer0m1nd.thaumacont.base.content.TCArcane.WARDED_GLASS.get());
        tag(BlockTags.MINEABLE_WITH_AXE).add(
                me.zer0m1nd.thaumacont.base.content.TCArcane.ARCANE_PRESSURE_PLATE.get(),
                me.zer0m1nd.thaumacont.base.content.TCArcane.DECONSTRUCTION_TABLE.get(),
                me.zer0m1nd.thaumacont.base.content.TCArcane.HUNGRY_CHEST.get());
        for (int rarity = 0; rarity < 3; rarity++) {
            tag(BlockTags.MINEABLE_WITH_AXE).add(me.zer0m1nd.thaumacont.base.content.TCEldritch.loot(true, rarity));
        }
        me.zer0m1nd.thaumacont.base.content.TCArcane.essentiaTubes().forEach(block->tag(BlockTags.MINEABLE_WITH_PICKAXE).add(block));
        tag(BlockTags.MINEABLE_WITH_PICKAXE).add(me.zer0m1nd.thaumacont.base.content.TCArcane.ARCANE_PEDESTAL.get());
        tag(BlockTags.MINEABLE_WITH_PICKAXE).add(me.zer0m1nd.thaumacont.base.content.TCArcane.INFUSION_MATRIX.get(),me.zer0m1nd.thaumacont.base.content.TCArcane.INFUSION_PILLAR.get(),me.zer0m1nd.thaumacont.base.content.TCArcane.INFUSION_PILLAR_TOP.get());
        for(var color:net.minecraft.world.item.DyeColor.values())
            tag(me.zer0m1nd.thaumacont.base.content.InfusionLayout.STABILIZERS).addOptional(net.minecraft.resources.ResourceLocation.parse("botania:"+color.getName()+"_shiny_flower"));
        var stabilizers = tag(me.zer0m1nd.thaumacont.base.content.InfusionLayout.STABILIZERS);
        BOTANIA_STABILIZER_TAGS.forEach(stabilizers::addOptionalTag);
        BOTANIA_PYLONS.forEach(stabilizers::addOptional);
        tag(me.zer0m1nd.thaumacont.base.content.PortableHoleFocusItem.BLACKLIST).addTag(BlockTags.BEDS).addTag(BlockTags.DOORS)
                .add(net.minecraft.world.level.block.Blocks.PISTON, net.minecraft.world.level.block.Blocks.STICKY_PISTON,
                        net.minecraft.world.level.block.Blocks.PISTON_HEAD, net.minecraft.world.level.block.Blocks.MOVING_PISTON)
                .addOptional(net.minecraft.resources.ResourceLocation.parse("thaumacontinuum:eldritch"))
                .addOptional(net.minecraft.resources.ResourceLocation.parse("thaumacontinuum:eldritch_portal"))
                .addOptional(net.minecraft.resources.ResourceLocation.parse("thaumacontinuum:flux_goo"))
                .addOptional(net.minecraft.resources.ResourceLocation.parse("thaumacontinuum:flux_gas"))
                .addOptional(net.minecraft.resources.ResourceLocation.parse("thaumacontinuum:arcane_furnace"));
        // Removing one giant-block cell destroys the other 63 cells. A portable
        // hole can restore only its own cell, so these structures cannot be phased.
        for(String giant:java.util.List.of("giant_obsidian","giant_cobblestone","giant_log","giant_leaves"))
            tag(me.zer0m1nd.thaumacont.base.content.PortableHoleFocusItem.BLACKLIST)
                    .addOptional(net.minecraft.resources.ResourceLocation.parse("twilightforest:"+giant));
        tag(BlockTags.MINEABLE_WITH_AXE).add(TCTables.TABLE.get(), me.zer0m1nd.thaumacont.base.content.TCArcane.BLOCK.get());
        tag(BlockTags.MINEABLE_WITH_PICKAXE).add(me.zer0m1nd.thaumacont.base.content.TCArcane.VIS_RELAY.get(), me.zer0m1nd.thaumacont.base.content.TCArcane.WORKBENCH_CHARGER.get(),
                me.zer0m1nd.thaumacont.base.content.TCArcane.WAND_PEDESTAL.get(), me.zer0m1nd.thaumacont.base.content.TCArcane.WAND_PEDESTAL_FOCUS.get(),
                me.zer0m1nd.thaumacont.base.content.TCArcane.NODE_STABILIZER.get(), me.zer0m1nd.thaumacont.base.content.TCArcane.ADVANCED_NODE_STABILIZER.get(), me.zer0m1nd.thaumacont.base.content.TCArcane.NODE_CONVERTER.get(),
                me.zer0m1nd.thaumacont.base.content.TCArcane.FOCAL_BLOCK.get(), me.zer0m1nd.thaumacont.base.content.TCArcane.ARCANE_STONE.get(),
                me.zer0m1nd.thaumacont.base.content.TCArcane.ARCANE_STONE_BRICKS.get(), me.zer0m1nd.thaumacont.base.content.TCArcane.ARCANE_STONE_SLAB.get(), me.zer0m1nd.thaumacont.base.content.TCArcane.ARCANE_STONE_STAIRS.get());
        tag(BlockTags.SLABS).add(me.zer0m1nd.thaumacont.base.content.TCArcane.ARCANE_STONE_SLAB.get());
        tag(BlockTags.STAIRS).add(me.zer0m1nd.thaumacont.base.content.TCArcane.ARCANE_STONE_STAIRS.get());
    }
    static final java.util.List<net.minecraft.resources.ResourceLocation> BOTANIA_STABILIZER_TAGS =
            java.util.stream.Stream.of("botania:floating_flowers", "botania:shimmering_mushrooms").map(net.minecraft.resources.ResourceLocation::parse).toList();
    static final java.util.List<net.minecraft.resources.ResourceLocation> BOTANIA_PYLONS =
            java.util.stream.Stream.of("botania:mana_pylon", "botania:natura_pylon", "botania:gaia_pylon").map(net.minecraft.resources.ResourceLocation::parse).toList();

    static java.util.List<net.minecraft.world.level.block.Block> stabilizers() {
        var blocks=new java.util.ArrayList<net.minecraft.world.level.block.Block>();
        blocks.add(me.zer0m1nd.thaumacont.base.content.TCEldritch.CRYSTAL.get());
        for(int i=0;i<16;i++)blocks.add(me.zer0m1nd.thaumacont.base.content.TCArcane.candle(i));
        for(var type:me.zer0m1nd.thaumacont.base.content.ShardType.values())blocks.add(me.zer0m1nd.thaumacont.base.content.TCArcane.crystal(type));
        blocks.addAll(java.util.List.of(net.minecraft.world.level.block.Blocks.SKELETON_SKULL,net.minecraft.world.level.block.Blocks.SKELETON_WALL_SKULL,
                net.minecraft.world.level.block.Blocks.WITHER_SKELETON_SKULL,net.minecraft.world.level.block.Blocks.WITHER_SKELETON_WALL_SKULL,
                net.minecraft.world.level.block.Blocks.ZOMBIE_HEAD,net.minecraft.world.level.block.Blocks.ZOMBIE_WALL_HEAD,
                net.minecraft.world.level.block.Blocks.PLAYER_HEAD,net.minecraft.world.level.block.Blocks.PLAYER_WALL_HEAD,
                net.minecraft.world.level.block.Blocks.CREEPER_HEAD,net.minecraft.world.level.block.Blocks.CREEPER_WALL_HEAD));
        return java.util.List.copyOf(blocks);
    }
    /** Old block constructors, not step sounds or mining tags, determine note instruments. */
    private void noteMaterials() {
        var rock=tag(me.zer0m1nd.thaumacont.base.content.ArcaneEarListening.ROCK);
        var glass=tag(me.zer0m1nd.thaumacont.base.content.ArcaneEarListening.GLASS);
        var wood=tag(me.zer0m1nd.thaumacont.base.content.ArcaneEarListening.WOOD);
        var seen=new java.util.HashSet<String>();
        for (var rule:TableScanProvider.rules()) {
            var key=rule.target().legacyKey();
            if (key==null || !seen.add(rule.block())) continue;
            var destination=switch (key.item()) {
                case "Thaumcraft:blockArcaneFurnace", "Thaumcraft:blockCosmeticSolid", "Thaumcraft:blockCosmeticOpaque",
                     "Thaumcraft:blockCosmeticSlabStone", "Thaumcraft:blockCustomOre", "Thaumcraft:blockEldritch",
                     "Thaumcraft:blockStoneDevice", "Thaumcraft:blockStairsArcaneStone", "Thaumcraft:blockStairsEldritch" -> rock;
                case "Thaumcraft:blockCrystal", "Thaumcraft:blockJar", "Thaumcraft:blockMirror" -> glass;
                case "Thaumcraft:blockTable", "Thaumcraft:blockWoodenDevice", "Thaumcraft:blockChestHungry",
                     "Thaumcraft:blockLootCrate" -> wood;
                default -> null;
            };
            if (destination!=null) destination.add(net.minecraftforge.registries.ForgeRegistries.BLOCKS.getValue(
                    net.minecraft.resources.ResourceLocation.parse(rule.block())));
        }
        // Internal blocks and wood/crystals whose scan mappings live outside TableScanProvider.
        rock.add(me.zer0m1nd.thaumacont.base.content.TCArcane.AMBER_BLOCK.get(),me.zer0m1nd.thaumacont.base.content.TCArcane.INFUSION_PILLAR.get(),
                me.zer0m1nd.thaumacont.base.content.TCArcane.INFUSION_PILLAR_TOP.get(),me.zer0m1nd.thaumacont.base.content.TCArcane.WARDED.get(),
                me.zer0m1nd.thaumacont.base.content.TCArcane.PORTABLE_HOLE.get(),me.zer0m1nd.thaumacont.base.content.TCEldritch.VOID.get());
        glass.add(me.zer0m1nd.thaumacont.base.content.TCArcane.NODE_JAR.get());
        for (var shard:me.zer0m1nd.thaumacont.base.content.ShardType.values()) glass.add(me.zer0m1nd.thaumacont.base.content.TCArcane.crystal(shard));
        wood.add(me.zer0m1nd.thaumacont.base.content.TCArcane.LEVITATOR.get(),me.zer0m1nd.thaumacont.base.content.TCArcane.ARCANE_EAR.get(),
                me.zer0m1nd.thaumacont.base.content.TCArcane.ARCANE_BORE.get(),me.zer0m1nd.thaumacont.base.content.TCArcane.ARCANE_BORE_BASE.get(),
                me.zer0m1nd.thaumacont.base.content.TCArcane.GREATWOOD_LOG.get(),me.zer0m1nd.thaumacont.base.content.TCArcane.SILVERWOOD_LOG.get(),
                me.zer0m1nd.thaumacont.base.content.TCArcane.SILVERWOOD_NODE_LOG.get());
        for (String name:me.zer0m1nd.thaumacont.base.content.TCArcane.woodworkNames()) wood.add(me.zer0m1nd.thaumacont.base.content.TCArcane.woodwork(name));
    }

}
