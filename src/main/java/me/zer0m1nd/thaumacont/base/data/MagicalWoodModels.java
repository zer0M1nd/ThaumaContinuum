package me.zer0m1nd.thaumacont.base.data;

import net.minecraft.data.PackOutput;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.client.model.generators.BlockStateProvider;
import net.minecraftforge.client.model.generators.ModelFile;
import net.minecraftforge.common.data.ExistingFileHelper;
import me.zer0m1nd.thaumacont.base.content.MagicalWood;

/** Vanilla wooden geometry, with the palettes supplied by the external resource pack. */
public class MagicalWoodModels extends BlockStateProvider {
    public MagicalWoodModels(PackOutput output, ExistingFileHelper helper) { super(output, "thaumacontinuum", helper); }
    @Override public String getName() { return "Thauma Continuum magical wood models"; }

    @Override protected void registerStatesAndModels() {
        for (var wood : MagicalWood.ALL) {
            String name = wood.name;
            ResourceLocation boards = modLoc("block/planks_" + name);
            var bark = modLoc("block/" + name + "side");
            var stripped = modLoc("block/stripped_" + name + "_log");
            axisBlock(wood.wood.get(), bark, bark);
            axisBlock(wood.strippedLog.get(), stripped, modLoc("block/stripped_" + name + "_log_top"));
            axisBlock(wood.strippedWood.get(), stripped, stripped);
            fenceBlock(wood.fence.get(), boards);
            fenceGateBlock(wood.gate.get(), boards);
            doorBlockWithRenderType(wood.door.get(), modLoc("block/" + name + "_door_bottom"), modLoc("block/" + name + "_door_top"), "minecraft:cutout");
            trapdoorBlockWithRenderType(wood.trapdoor.get(), modLoc("block/" + name + "_trapdoor"), true, "minecraft:cutout");
            buttonBlock(wood.button.get(), boards);
            pressurePlateBlock(wood.plate.get(), boards);
            signBlock(wood.sign.get(), wood.wallSign.get(), boards);
            ModelFile hanging = models().getBuilder(name + "_hanging_sign").texture("particle", stripped);
            simpleBlock(wood.hangingSign.get(), hanging);
            simpleBlock(wood.wallHangingSign.get(), hanging);

            for (var block : java.util.List.of(wood.wood, wood.strippedLog, wood.strippedWood, wood.plate, wood.gate)) {
                String path = block.getId().getPath();
                itemModels().withExistingParent(path, modLoc("block/" + path));
            }
            itemModels().fenceInventory(name + "_fence", boards);
            itemModels().buttonInventory(name + "_button", boards);
            itemModels().withExistingParent(name + "_trapdoor", modLoc("block/" + name + "_trapdoor_bottom"));
            for (var suffix : java.util.List.of("door", "sign", "hanging_sign", "boat", "chest_boat")) {
                String path = name + "_" + suffix;
                itemModels().withExistingParent(path, mcLoc("item/generated")).texture("layer0", modLoc("item/" + path));
            }
        }
    }

    public static void declareTextures(ExistingFileHelper helper) {
        for (var wood : MagicalWood.ALL) {
            String name = wood.name;
            for (var path : java.util.List.of("block/stripped_" + name + "_log", "block/stripped_" + name + "_log_top",
                    "block/" + name + "_door_top", "block/" + name + "_door_bottom", "block/" + name + "_trapdoor",
                    "item/" + name + "_door", "item/" + name + "_sign", "item/" + name + "_hanging_sign",
                    "item/" + name + "_boat", "item/" + name + "_chest_boat"))
                helper.trackGenerated(MagicalWood.id(path), net.minecraft.server.packs.PackType.CLIENT_RESOURCES, ".png", "textures");
        }
    }
}
