package me.zer0m1nd.thaumacont.base.compat.functionalstorage;

import com.buuz135.functionalstorage.util.IWoodType;
import net.minecraft.world.level.block.Block;
import me.zer0m1nd.thaumacont.base.content.TCArcane;

/** Block lookups stay lazy until both mods' registration callbacks run. */
public record DrawerWood(String name) implements IWoodType {
    @Override public String getName() { return name; }
    @Override public Block getWood() { return name.equals("greatwood") ? TCArcane.GREATWOOD_LOG.get() : TCArcane.SILVERWOOD_LOG.get(); }
    @Override public Block getPlanks() { return TCArcane.woodwork(name + "_planks"); }
}
