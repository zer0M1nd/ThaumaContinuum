package me.zer0m1nd.thaumacont.base.content;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.level.block.*;
import net.minecraft.util.RandomSource;
import net.minecraftforge.gametest.*;
@GameTestHolder("thaumacontinuum") @PrefixGameTestTemplate(false)
public  class ObsidianTotemServerTests {
    @GameTest(template="wand_test_empty")
    public static void totemAdjacencyAndNodeStorage(GameTestHelper test) {
        var level=test.getLevel();var pos=test.absolutePos(new BlockPos(4,3,4));var normal=TCArcane.OBSIDIAN_TOTEM.get();var embedded=TCArcane.OBSIDIAN_NODE_TOTEM.get();
        level.setBlockAndUpdate(pos,normal.defaultBlockState());test.assertTrue(level.getBlockState(pos).getValue(ObsidianTotemBlock.FORM)==0,"Isolated totem shows base faces");
        level.setBlockAndUpdate(pos.above(),embedded.defaultBlockState());test.assertTrue(level.getBlockState(pos).getValue(ObsidianTotemBlock.FORM)==1&&level.getBlockState(pos.above()).getValue(ObsidianTotemBlock.FORM)==2,"Mixed node and plain totem form shaded column and glyph head");
        var node=(AuraNodeBlockEntity)level.getBlockEntity(pos.above());var aspects=new me.zer0m1nd.thaumacont.base.aspect.AspectAmounts().add(me.zer0m1nd.thaumacont.base.aspect.TCAspects.catalog().require("aer"),20);
        node.configure(aspects,AuraNodeType.DARK,AuraNodeModifier.BRIGHT,"totem-test",false);var saved=node.saveWithoutMetadata();var restored=new AuraNodeBlockEntity(pos.above(),level.getBlockState(pos.above()));restored.load(saved);
        test.assertTrue(restored.nodeType()==AuraNodeType.DARK&&restored.aspects().total()==20&&restored.nodeId().equals("totem-test"),"Embedded node uses complete persistent node storage");
        level.removeBlock(pos,false);test.assertTrue(level.getBlockState(pos.above()).getValue(ObsidianTotemBlock.FORM)==0&&level.getBlockEntity(pos.above())==node&&node.aspects().total()==20,"Neighbor texture refresh preserves existing node");
        for(int x=-3;x<=3;x++)for(int y=-3;y<=3;y++)for(int z=-3;z<=3;z++)for(var side:Direction.Plane.HORIZONTAL) test.assertTrue(ObsidianTotemBlock.faceIndex(x%4+y%4+z%4+9,side.get3DDataValue())==Math.abs((side.get3DDataValue()+x%4+y%4+z%4)%4),"Signed coordinate glyph selection follows old remainder arithmetic");
        var drops=Block.getDrops(level.getBlockState(pos.above()),level,pos.above(),node);test.assertTrue(drops.size()==1&&drops.get(0).is(TCEldritch.OBSIDIAN_TILE.get().asItem()),"Embedded node drops obsidian tile instead of node item");pass(test,"adjacency-storage-loot");
    }
    @GameTest(template="wand_test_empty")
    public static void totemColumnGenerationBranches(GameTestHelper test) {
        var level=test.getLevel();var base=test.absolutePos(new BlockPos(4,2,4));
        for(int run=0;run<3;run++) {
            for(int y=0;y<=6;y++)level.setBlockAndUpdate(base.above(y),Blocks.AIR.defaultBlockState());level.setBlockAndUpdate(base,Blocks.STONE.defaultBlockState());
            if(run==0)level.setBlockAndUpdate(base.above(),Blocks.FERN.defaultBlockState());
            if(run==1)level.setBlockAndUpdate(base.above(2),Blocks.BEDROCK.defaultBlockState());
            if(run==2)level.setBlockAndUpdate(base.above(5),Blocks.STONE.defaultBlockState());
            var random=new net.minecraft.world.level.levelgen.LegacyRandomSource(7){@Override public int nextInt(int bound){return bound==4?0:super.nextInt(bound);}};
            RandomSource chosen=run==0?random:new net.minecraft.world.level.levelgen.LegacyRandomSource(9){@Override public int nextInt(int bound){return bound==4?3:super.nextInt(bound);}};
            test.assertTrue(ObsidianTotemFeature.generate(level,base,chosen)&&level.getBlockState(base).is(TCEldritch.OBSIDIAN_TILE.get()),"Valid ground becomes obsidian base");
            if(run==1)test.assertTrue(level.getBlockState(base.above()).is(TCArcane.OBSIDIAN_TOTEM.get())&&level.getBlockState(base.above(2)).is(Blocks.BEDROCK),"Early obstruction preserves short nodeless column");
            else if(run==2)test.assertTrue(level.getBlockState(base.above(5)).is(Blocks.STONE),"Fifth-block obstruction is preserved");
            else {var pos=base.above(2);test.assertTrue(level.getBlockState(pos).is(TCArcane.OBSIDIAN_NODE_TOTEM.get())&&level.getBlockEntity(pos) instanceof AuraNodeBlockEntity node&&node.nodeType()==AuraNodeType.DARK&&node.aspects().total()>0,"Early or forced fifth segment carries real dark node");}
        }
        level.setBlockAndUpdate(base,Blocks.GLASS.defaultBlockState());test.assertTrue(!ObsidianTotemFeature.generate(level,base,RandomSource.create(1)),"Unsupported ground rejects generation");pass(test,"generation-branches");
    }
    @GameTest(template="wand_test_empty")
    public static void plainTotemSkipsOnlyItsOwnWorldgenPlaceholder(GameTestHelper test) {
        var level = test.getLevel();
        var pos = test.absolutePos(new BlockPos(4,3,4));
        var chunk = new net.minecraft.world.level.chunk.ProtoChunk(new net.minecraft.world.level.ChunkPos(pos),
                net.minecraft.world.level.chunk.UpgradeData.EMPTY, level,
                level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.BIOME), null);
        for (var block : java.util.List.of(TCArcane.OBSIDIAN_TOTEM.get(), TCArcane.OBSIDIAN_NODE_TOTEM.get(),
                TCEldritch.OBELISK_SEGMENT.get(), TCEldritch.OBELISK.get(), TCEldritch.ALTAR.get(), TCEldritch.CAP.get())) {
            chunk.setBlockState(pos, block.defaultBlockState(), false);
            for (String id : java.util.List.of("DUMMY", "thaumacontinuum:aura_node")) {
                var pending = new net.minecraft.nbt.CompoundTag();
                pending.putInt("x",pos.getX()); pending.putInt("y",pos.getY()); pending.putInt("z",pos.getZ());
                pending.putString("id", id);
                chunk.setBlockEntityNbt(pending);
                WorldgenPlaceholders.discardDecorative(chunk, pos);
                boolean discard = (block == TCArcane.OBSIDIAN_TOTEM.get() || block == TCEldritch.OBELISK_SEGMENT.get()) && id.equals("DUMMY");
                test.assertTrue(discard ? chunk.getBlockEntityNbt(pos) == null : pending.equals(chunk.getBlockEntityNbt(pos)),
                        "Only a decorative DUMMY should be discarded, got " + block + " / " + id);
            }
        }
        test.succeed();
    }
    private static void pass(GameTestHelper test,String name){com.mojang.logging.LogUtils.getLogger().info("Obsidian totem test passed: {}",name);test.succeed();}
}
