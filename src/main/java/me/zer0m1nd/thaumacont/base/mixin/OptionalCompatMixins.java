package me.zer0m1nd.thaumacont.base.mixin;

import java.util.List;
import java.util.Set;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.*;

public final class OptionalCompatMixins implements IMixinConfigPlugin {
    // These releases share the legacy note reader and the batch service ABI.
    private static final Set<String> LEGACY_BATCH_VERSIONS = Set.of("1.0.6", "1.0.10");
    private static boolean relinksAutoResearch(String mixin) {
        return mixin.endsWith(".LegacyResearchTypesMixin") || mixin.endsWith(".LegacyResearchClientTypesMixin");
    }

    @Override public boolean shouldApplyMixin(String target,String mixin) {
        if (relinksAutoResearch(mixin)) {
            var file = net.minecraftforge.fml.loading.FMLLoader.getLoadingModList().getModFileById("tc4auto");
            return file != null && java.nio.file.Files.isRegularFile(file.getFile().findResource(target.replace('.', '/') + ".class"));
        }
        if (target.startsWith("dev.latvian.mods.kubejs."))
            return net.minecraftforge.fml.loading.FMLLoader.getLoadingModList().getMods().stream()
                    .anyMatch(mod -> mod.getModId().equals("kubejs"));
        if (target.startsWith("com.hollingsworth.arsnouveau."))
            return net.minecraftforge.fml.loading.FMLLoader.getLoadingModList().getMods().stream()
                    .anyMatch(mod -> mod.getModId().equals("ars_nouveau"));
        if (target.startsWith("com.buuz135.functionalstorage."))
            return net.minecraftforge.fml.loading.FMLLoader.getLoadingModList().getMods().stream()
                    .anyMatch(mod -> mod.getModId().equals("functionalstorage") &&
                            me.zer0m1nd.thaumacont.base.compat.functionalstorage.DrawerWoodSupport.supports(mod.getVersion().toString()));
        if (target.startsWith("appeng.") || target.startsWith("mezz.jei.")) {
            String id = target.startsWith("appeng.") ? "ae2" : "jei";
            return net.minecraftforge.fml.loading.FMLLoader.getLoadingModList().getMods().stream()
                    .anyMatch(mod -> mod.getModId().equals(id));
        }
        if(mixin.substring(mixin.lastIndexOf('.')+1).startsWith("EasyVillagers"))
            return net.minecraftforge.fml.loading.FMLLoader.getLoadingModList().getMods().stream().anyMatch(mod->mod.getModId().equals("easy_villagers"));
        if(!mixin.substring(mixin.lastIndexOf('.')+1).startsWith("AutoResearch"))return true;
        return net.minecraftforge.fml.loading.FMLLoader.getLoadingModList().getMods().stream()
                .anyMatch(mod -> mod.getModId().equals("tc4auto")
                        && LEGACY_BATCH_VERSIONS.contains(mod.getVersion().toString()));
    }
    @Override public void onLoad(String pkg) {}
    @Override public String getRefMapperConfig(){return null;}
    @Override public void acceptTargets(Set<String> mine,Set<String> others) {}
    @Override public List<String> getMixins(){return null;}
    @Override public void preApply(String target,ClassNode node,String mixin,IMixinInfo info) {}
    @Override public void postApply(String target,ClassNode node,String mixin,IMixinInfo info) {
        if (relinksAutoResearch(mixin)) {
            me.zer0m1nd.thaumacont.base.compat.autoresearch.LegacyResearchTypes.relink(node);
        }
    }
}
