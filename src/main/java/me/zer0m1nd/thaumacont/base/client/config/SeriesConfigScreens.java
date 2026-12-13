package me.zer0m1nd.thaumacont.base.client.config;

import java.util.Set;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.ConfigScreenHandler.ConfigScreenFactory;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

/** The addons all require Thaumcraft. Register against each owner's Mods entry, including older addon jars. */
@Mod.EventBusSubscriber(modid = "thaumacontinuum", value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class SeriesConfigScreens {
    static final Set<String> OWNERS = Set.of(
            "thaumacontinuum", "thaumacont_advanced", "thaumacont_engineering", "thaumacont_arteries", "thaumacont_automagy", "thaumacont_emt",
            "evernight_origin", "evernight_traces", "thaumacont_forbidden", "thaumacont_relics", "thaumacont_gadomancy",
            "thaumacont_heartwork", "thaumacont_brewing", "thaumacont_nodal", "thaumacont_tainted", "thaumacont_technomancy", "thaumacont_additions",
            "thaumacont_tinkerer", "thaumacont_bases", "thaumacont_concilium", "thaumacont_dyes", "thaumacont_energistics",
            "thaumacont_exploration", "thaumacont_futures", "thaumacont_horizons", "thaumacont_infusion", "thaumacont_omniverse",
            "thaumacont_warp", "thaumacont_gadgets", "thaumacont_balance", "thaumacont_miscellany");

    @SubscribeEvent
    public static void setup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> OWNERS.forEach(id -> ModList.get().getModContainerById(id).ifPresent(owner ->
                owner.registerExtensionPoint(ConfigScreenFactory.class, () -> new ConfigScreenFactory((mc, parent) ->
                        ConfigPages.forMod(parent, id, owner.getModInfo().getDisplayName()))))));
    }

    static Component label(String key, Object... args) {
        return Component.translatable("thaumacont_config." + key, args);
    }

    private SeriesConfigScreens() {}
}
