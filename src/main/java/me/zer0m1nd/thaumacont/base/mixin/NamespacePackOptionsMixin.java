package me.zer0m1nd.thaumacont.base.mixin;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Options;
import net.minecraft.server.packs.repository.PackRepository;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import me.zer0m1nd.thaumacont.base.migration.SeriesNamespaces;

@Mixin(value = Options.class, remap = false)
public abstract class NamespacePackOptionsMixin {
    @Inject(method={"loadSelectedResourcePacks","m_92145_"},at=@At("HEAD"),remap=false)
    private void continuum$selectedPacks(PackRepository repository, CallbackInfo ci) {
        Options options = (Options)(Object)this;
        options.resourcePacks = continuum$ids(options.resourcePacks);
        options.incompatibleResourcePacks = continuum$ids(options.incompatibleResourcePacks);
    }
    private static List<String> continuum$ids(List<String> packs) {
        var next = packs.stream().map(SeriesNamespaces::packId).distinct().toList();
        return packs.equals(next) ? packs : new ArrayList<>(next);
    }
}
