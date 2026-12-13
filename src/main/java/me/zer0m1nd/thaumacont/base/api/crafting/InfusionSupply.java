package me.zer0m1nd.thaumacont.base.api.crafting;
import net.minecraft.world.item.ItemStack;
import me.zer0m1nd.thaumacont.base.aspect.Aspect;
import me.zer0m1nd.thaumacont.base.content.InfusionMatrixBlockEntity;
/** Optional supply below the central pedestal. Calls are server-thread only. */
public interface InfusionSupply {
    boolean supplyOne(InfusionMatrixBlockEntity matrix,Aspect aspect);
    default void completed(InfusionMatrixBlockEntity matrix,ItemStack stack){}
}
