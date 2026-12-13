package me.zer0m1nd.thaumacont.base.mixin;

import java.util.List;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import me.zer0m1nd.thaumacont.base.migration.LegacyPackView;

@Mixin(value=MultiPackResourceManager.class, remap=false)
public abstract class NamespacePackMixin {
    @ModifyVariable(method="<init>", at=@At("HEAD"), argsOnly=true, ordinal=0, remap=false)
    private static List<PackResources> continuum$mountLegacyPacks(List<PackResources> value, PackType type,
                                                                   List<PackResources> original) {
        return LegacyPackView.wrap(value, type);
    }
}
