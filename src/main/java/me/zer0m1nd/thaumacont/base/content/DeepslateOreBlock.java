package me.zer0m1nd.thaumacont.base.content;

import net.minecraft.world.level.block.SoundType;

/** Optional block variants; registration stays stable across world configuration changes. */
public class DeepslateOreBlock extends LegacyOreBlock {
    public DeepslateOreBlock(int metadata) {
        super(metadata,Properties.of().strength(2.25f,5).sound(SoundType.DEEPSLATE).requiresCorrectToolForDrops());
    }
    public static String name(int metadata){return "deepslate_"+LegacyOreNames.path(metadata);}
    public static boolean enabled(){return !me.zer0m1nd.thaumacont.base.config.TCConfig.SERVER_SPEC.isLoaded() || me.zer0m1nd.thaumacont.base.config.TCConfig.SERVER.revival.expandedOres.get();}
}
