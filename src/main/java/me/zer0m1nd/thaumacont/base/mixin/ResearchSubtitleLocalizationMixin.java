package me.zer0m1nd.thaumacont.base.mixin;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Map;
import net.minecraft.client.resources.language.ClientLanguage;
import net.minecraft.locale.Language;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import me.zer0m1nd.thaumacont.base.ThaumaContinuum;
import me.zer0m1nd.thaumacont.base.migration.SeriesNamespaces;
import me.zer0m1nd.thaumacont.base.resources.ExternalChineseLocalization;
import me.zer0m1nd.thaumacont.base.resources.ResearchSubtitleLocalization;

/** Track external legacy Chinese packs per key and restrict legacy cleanup to them. */
@Mixin(value = ClientLanguage.class, remap = false)
public abstract class ResearchSubtitleLocalizationMixin {
    @Shadow public abstract Map<String, String> getLanguageData();

    @Inject(method = {"getOrDefault", "m_118919_"}, at = @At("RETURN"), cancellable = true)
    private void thaumacont$resolveMigratedKey(String key, String fallback, CallbackInfoReturnable<String> cir) {
        if (cir.getReturnValue() == fallback && !getLanguageData().containsKey(key)) {
            String value = getLanguageData().get(SeriesNamespaces.languageKey(key));
            if (value != null) cir.setReturnValue(value);
        }
    }

    @Inject(method = {"has", "m_6722_"}, at = @At("RETURN"), cancellable = true)
    private void thaumacont$hasMigratedKey(String key, CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValue() && getLanguageData().containsKey(SeriesNamespaces.languageKey(key))) {
            cir.setReturnValue(true);
        }
    }

    @Inject(method = {"loadFrom", "m_264420_"}, at = @At("HEAD"), require = 1)
    private static void thaumacont$beginLanguageLoad(ResourceManager manager, List<String> languages, boolean defaultRightToLeft,
            CallbackInfoReturnable<ClientLanguage> cir) {
        ExternalChineseLocalization.beginLoad();
    }

    @Inject(method = {"loadFrom", "m_264420_"}, at = @At("RETURN"), require = 1)
    private static void thaumacont$commitLanguageLoad(ResourceManager manager, List<String> languages, boolean defaultRightToLeft,
            CallbackInfoReturnable<ClientLanguage> cir) {
        ExternalChineseLocalization.commit(cir.getReturnValue());
    }

    @Inject(method = {"appendFrom", "m_235035_"}, at = @At("HEAD"), cancellable = true, require = 1)
    private static void thaumacont$appendTracked(String language, List<Resource> resources, Map<String, String> translations,
            CallbackInfo ci) {
        for (Resource resource : resources) {
            boolean external = ExternalChineseLocalization.isExternalPack(resource.sourcePackId());
            try (InputStream stream = resource.open()) {
                Language.loadFromJson(stream, (key, value) -> {
                    if (external) {
                        ExternalChineseLocalization.markExternal(language, key);
                        translations.put(key, ResearchSubtitleLocalization.normalizeExternal(language, key, value));
                    } else {
                        ExternalChineseLocalization.markNative(language, key);
                        translations.put(key, ResearchSubtitleLocalization.normalizeNative(language, key, value));
                    }
                });
            } catch (IOException error) {
                ThaumaContinuum.LOGGER.warn("Failed to load translations for {} from pack {}", language, resource.sourcePackId(), error);
            }
        }
        ci.cancel();
    }
}
