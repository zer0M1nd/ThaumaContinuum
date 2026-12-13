package me.zer0m1nd.thaumacont.base.mixin;

import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import me.zer0m1nd.thaumacont.base.migration.LegacyLocations;

@Mixin(value = ResourceLocation.class, remap = false)
public abstract class NamespaceLocationMixin {
    @ModifyVariable(method="<init>(Ljava/lang/String;Ljava/lang/String;Lnet/minecraft/resources/ResourceLocation$Dummy;)V",
            at=@At("HEAD"), argsOnly=true, ordinal=0, remap=false)
    private static String continuum$canonicalNamespace(String namespace) {
        return LegacyLocations.namespace(namespace);
    }
}
