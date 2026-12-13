package me.zer0m1nd.thaumacont.base.api.nodes;

import net.minecraft.core.BlockPos;
import me.zer0m1nd.thaumacont.base.aspect.Aspect;
import me.zer0m1nd.thaumacont.base.aspect.AspectAmounts;

/** A node whose stored, whole points of vis can be exchanged with nearby devices. */
public interface VisStorageNode extends INode {
    BlockPos getBlockPos();
    AspectAmounts base();
    boolean take(Aspect aspect, int amount);
    void addCharge(Aspect aspect, int amount);
    void sync();
}
