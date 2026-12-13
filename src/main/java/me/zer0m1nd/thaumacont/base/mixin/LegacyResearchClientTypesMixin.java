package me.zer0m1nd.thaumacont.base.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

/** Client-only references used by the third-party research book and solver previews. */
@Pseudo
@Mixin(remap = false, targets = {
        "com.github.tc4auto.client.BoardGeometry",
        "com.github.tc4auto.client.BookPrereqBridge",
        "com.github.tc4auto.client.BookPrereqCreativeTab",
        "com.github.tc4auto.client.BookPrereqInterceptor",
        "com.github.tc4auto.client.BookPrereqReflectionSupport",
        "com.github.tc4auto.client.BookPrereqRenderOverlay",
        "com.github.tc4auto.client.ClientNoteReader",
        "com.github.tc4auto.client.KeyHandler",
        "com.github.tc4auto.client.SolveAdviceOverlay",
        "com.github.tc4auto.client.SolvePreviewOverlay",
        "com.github.tc4auto.client.SolveTraceReplay",
        "com.github.tc4auto.client.VanillaCellPainter",
        "com.github.tc4auto.client.VanillaLayout"
})
public abstract class LegacyResearchClientTypesMixin {}
