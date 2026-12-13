package me.zer0m1nd.thaumacont.base.mixin;

import com.google.common.collect.BiMap;
import java.util.Map;
import net.minecraftforge.registries.ForgeRegistry;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import me.zer0m1nd.thaumacont.base.migration.LegacySignPosts;

@Mixin(value = ForgeRegistry.class, remap = false)
public abstract class LegacySignPostRegistryMixin {
    @Inject(method = "freeze()V", at = @At("HEAD"))
    private void continuum$addSignPostAliases(CallbackInfo ci) {
        LegacySignPosts.addItemAliases((ForgeRegistry<?>) (Object) this);
    }

    @Redirect(method = {"getDelegate(Lnet/minecraft/resources/ResourceLocation;)Ljava/util/Optional;",
            "getDelegate(Lnet/minecraft/resources/ResourceKey;)Ljava/util/Optional;"},
            at = @At(value = "INVOKE", target = "Ljava/util/Map;get(Ljava/lang/Object;)Ljava/lang/Object;"))
    private Object continuum$findSignPostDelegate(Map<?, ?> delegates, Object key) {
        return LegacySignPosts.findReference(((ForgeRegistry<?>) (Object) this).getRegistryName(), delegates, key);
    }

    @Redirect(method = "getID(Lnet/minecraft/resources/ResourceLocation;)I",
            at = @At(value = "INVOKE", target = "Lcom/google/common/collect/BiMap;get(Ljava/lang/Object;)Ljava/lang/Object;"))
    private Object continuum$findSignPostNumericId(BiMap<?, ?> entries, Object key) {
        return LegacySignPosts.findReference(((ForgeRegistry<?>) (Object) this).getRegistryName(), entries, key);
    }
}
