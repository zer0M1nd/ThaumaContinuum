package me.zer0m1nd.thaumacont.base.content;

import me.zer0m1nd.thaumacont.base.aspect.AspectAmounts;

/** Node identity survives conversion, transport and release. */
public interface ScannableNode {
    AspectAmounts aspects();
    AuraNodeType nodeType();
    default AuraNodeModifier nodeModifier() { return null; }
    String nodeId();
}
