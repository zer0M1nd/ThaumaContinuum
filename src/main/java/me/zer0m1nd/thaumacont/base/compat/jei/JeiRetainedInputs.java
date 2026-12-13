package me.zer0m1nd.thaumacont.base.compat.jei;

import java.util.List;
import java.util.function.BiPredicate;
import java.util.function.Predicate;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.builder.IRecipeSlotBuilder;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.ingredients.IIngredientRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import me.zer0m1nd.thaumacont.base.client.RetainedIngredientLabel;
import me.zer0m1nd.thaumacont.base.content.ArcaneRecipe;
import me.zer0m1nd.thaumacont.base.research.BrowserRecipe;
import me.zer0m1nd.thaumacont.base.research.LiveBookRecipes;

final class JeiRetainedInputs {
    private JeiRetainedInputs() {}

    private static final IDrawable LABEL = new IDrawable() {
        public int getWidth() { return 16; }
        public int getHeight() { return 16; }
        public void draw(GuiGraphics graphics, int x, int y) { RetainedIngredientLabel.draw(graphics, x, y); }
    };

    static BiPredicate<Integer,ItemStack> forRecipe(BrowserRecipe row) {
        if (JeiRecipeLayout.infusion(row.kind()))
            return (index, stack) -> index > 0 && LiveBookRecipes.infusionReturnsInput(stack);
        var level = Minecraft.getInstance().level;
        var id = row.sourceRecipeId();
        if ("arcane".equals(row.kind()) && level != null && id != null
                && level.getRecipeManager().byKey(id).orElse(null) instanceof ArcaneRecipe recipe)
            return LiveBookRecipes.craftingRetention(recipe, level, row.inputs(), 3, true);
        return null;
    }

    static void decorate(IRecipeSlotBuilder slot, List<ItemStack> choices, Predicate<ItemStack> retained,
            IIngredientRenderer<ItemStack> renderer) {
        if (choices.isEmpty()) return;
        if (choices.size() == 1) {
            if (!retained.test(choices.get(0))) return;
            slot.setOverlay(LABEL, 0, 0);
        } else {
            // JEI may focus one tag alternative or rotate between consumed and reusable items.
            slot.setCustomRenderer(VanillaTypes.ITEM_STACK, new ChoiceRenderer(renderer, retained));
        }
        slot.addRichTooltipCallback((view, tooltip) -> {
            if (view.getDisplayedItemStack().filter(retained).isPresent())
                tooltip.add(RetainedIngredientLabel.tooltip());
        });
    }

    private record ChoiceRenderer(IIngredientRenderer<ItemStack> delegate, Predicate<ItemStack> retained)
            implements IIngredientRenderer<ItemStack> {
        @Override public void render(GuiGraphics graphics, ItemStack stack) {
            delegate.render(graphics, stack);
            if (retained.test(stack)) RetainedIngredientLabel.draw(graphics, 0, 0);
        }
        @Override public List<Component> getTooltip(ItemStack stack, TooltipFlag flag) {
            return delegate.getTooltip(stack, flag);
        }
        @Override public void getTooltip(ITooltipBuilder tooltip, ItemStack stack, TooltipFlag flag) {
            delegate.getTooltip(tooltip, stack, flag);
        }
        @Override public Font getFontRenderer(Minecraft minecraft, ItemStack stack) {
            return delegate.getFontRenderer(minecraft, stack);
        }
    }
}
