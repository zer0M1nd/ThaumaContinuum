package me.zer0m1nd.thaumacont.base.mixin;

import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.*;
import net.minecraft.util.FormattedCharSequence;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import me.zer0m1nd.thaumacont.base.client.BookLineWrapping;
import me.zer0m1nd.thaumacont.base.client.BookTypography;

/**
 * Book-scoped typography hooks:
 * - Only external legacy Chinese translations are normalized via BookTypography.
 * - CJK-aware BookLineWrapping prevents unexpected breaks next to English/numbers in all book pages.
 */
@Mixin(value = Font.class, remap = false)
public abstract class BookFontTypographyMixin {
    @ModifyVariable(method = {"width(Lnet/minecraft/network/chat/FormattedText;)I", "m_92852_"}, at = @At("HEAD"), argsOnly = true, require = 1)
    private FormattedText thaumacont$bookWidthText(FormattedText text) {
        return BookTypography.active() ? BookTypography.normalizeForBook(text) : text;
    }

    @Inject(method = {"split(Lnet/minecraft/network/chat/FormattedText;I)Ljava/util/List;", "m_92923_"}, at = @At("HEAD"), cancellable = true, require = 1)
    private void thaumacont$bookSplit(FormattedText text, int maxWidth, CallbackInfoReturnable<List<FormattedCharSequence>> cir) {
        if (text != null && BookTypography.active()) {
            var normalized = BookTypography.normalizeForBook(text);
            var lines = BookLineWrapping.split(((Font) (Object) this).getSplitter(), normalized, maxWidth);
            cir.setReturnValue(Language.getInstance().getVisualOrder(lines));
        }
    }

    @Inject(method = {"width(Ljava/lang/String;)I", "m_92895_"}, at = @At("HEAD"), cancellable = true)
    private void thaumacont$bookWidth(String text, CallbackInfoReturnable<Integer> result) {
        if (text != null && BookTypography.active()) {
            var normalized = BookTypography.normalizeResolvedString(text, BookTypography.locale());
            if (!normalized.getString().equals(text)) result.setReturnValue(((Font) (Object) this).width(normalized));
        }
    }

    @ModifyVariable(method = {"drawInBatch(Lnet/minecraft/network/chat/Component;FFIZLorg/joml/Matrix4f;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/client/gui/Font$DisplayMode;II)I", "m_272077_"}, at = @At("HEAD"), argsOnly = true)
    private Component thaumacont$bookComponent(Component text) {
        return BookTypography.active() ? BookTypography.normalizeForBook(text) : text;
    }

    @Inject(method = {"drawInBatch(Ljava/lang/String;FFIZLorg/joml/Matrix4f;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/client/gui/Font$DisplayMode;IIZ)I", "m_272078_"}, at = @At("HEAD"), cancellable = true)
    private void thaumacont$bookString(String text, float x, float y, int color, boolean shadow, Matrix4f pose,
            MultiBufferSource buffers, Font.DisplayMode mode, int background, int light, boolean bidi,
            CallbackInfoReturnable<Integer> result) {
        if (text != null && BookTypography.active()) {
            var normalized = BookTypography.normalizeResolvedString(text, BookTypography.locale());
            if (!normalized.getString().equals(text))
                result.setReturnValue(((Font) (Object) this).drawInBatch(normalized.getVisualOrderText(), x, y, color, shadow, pose, buffers, mode, background, light));
        }
    }
}
