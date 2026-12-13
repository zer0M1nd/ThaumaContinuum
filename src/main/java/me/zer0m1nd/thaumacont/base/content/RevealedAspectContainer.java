package me.zer0m1nd.thaumacont.base.content;

import me.zer0m1nd.thaumacont.base.aspect.AspectAmounts;

/** Read-only contents exposed by revealing goggles; does not grant discovery or allow extraction. */
public interface RevealedAspectContainer {
    AspectAmounts revealedAspects();
    default float popupHeight() { return 0; }
}
