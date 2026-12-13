package me.zer0m1nd.thaumacont.base.mixin;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.VillagerRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import me.zer0m1nd.thaumacont.base.client.LegacyVillagerRenderer;

/** Easy Villagers creates a private renderer instead of asking the entity renderer registry. */
@Mixin(targets="de.maxhenkel.easyvillagers.items.render.VillagerItemRenderer",remap=false)
public class EasyVillagersItemRendererMixin {
    @Redirect(method="renderByItem",at=@At(value="NEW",target="net/minecraft/client/renderer/entity/VillagerRenderer"))
    private VillagerRenderer thaumcraft$professionSkin(EntityRendererProvider.Context context){
        return new LegacyVillagerRenderer(context);
    }
}
