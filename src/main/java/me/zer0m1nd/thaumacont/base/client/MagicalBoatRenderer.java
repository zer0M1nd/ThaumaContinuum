package me.zer0m1nd.thaumacont.base.client;

import com.mojang.datafixers.util.Pair;
import net.minecraft.client.model.ListModel;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.entity.BoatRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import me.zer0m1nd.thaumacont.base.content.MagicalWood;

@Mod.EventBusSubscriber(modid = "thaumacontinuum", bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public class MagicalBoatRenderer extends BoatRenderer {
    private final ResourceLocation skin;
    public MagicalBoatRenderer(EntityRendererProvider.Context context, MagicalWood wood, boolean chest) {
        super(context, chest);
        skin = MagicalWood.id("textures/entity/" + (chest ? "chest_boat/" : "boat/") + wood.name + ".png");
    }
    @Override public Pair<ResourceLocation, ListModel<Boat>> getModelWithLocation(Boat boat) {
        return Pair.of(skin, super.getModelWithLocation(boat).getSecond());
    }
    @SubscribeEvent public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        for (var wood : MagicalWood.ALL) {
            event.registerEntityRenderer(wood.boatEntity.get(), context -> new MagicalBoatRenderer(context, wood, false));
            event.registerEntityRenderer(wood.chestBoatEntity.get(), context -> new MagicalBoatRenderer(context, wood, true));
        }
    }
    @SubscribeEvent public static void setup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> MagicalWood.ALL.forEach(wood -> Sheets.addWoodType(wood.type)));
    }
}
