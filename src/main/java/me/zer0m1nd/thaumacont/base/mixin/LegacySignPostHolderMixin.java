package me.zer0m1nd.thaumacont.base.mixin;

import java.util.Map;
import net.minecraft.core.Registry;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import me.zer0m1nd.thaumacont.base.migration.LegacySignPosts;

@Mixin(targets = "net.minecraftforge.registries.NamespacedWrapper", remap = false)
public abstract class LegacySignPostHolderMixin {
    @Redirect(method = {"getHolder(Lnet/minecraft/resources/ResourceLocation;)Ljava/util/Optional;",
            "getHolder(Lnet/minecraft/resources/ResourceKey;)Ljava/util/Optional;",
            "m_203636_(Lnet/minecraft/resources/ResourceKey;)Ljava/util/Optional;"},
            at = @At(value = "INVOKE", target = "Ljava/util/Map;get(Ljava/lang/Object;)Ljava/lang/Object;"))
    private Object continuum$findSignPostHolder(Map<?, ?> holders, Object key) {
        return LegacySignPosts.findReference(((Registry<?>) (Object) this).key().location(), holders, key);
    }
}
