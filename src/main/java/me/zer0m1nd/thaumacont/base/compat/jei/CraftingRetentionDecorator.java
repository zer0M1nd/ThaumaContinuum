package me.zer0m1nd.thaumacont.base.compat.jei;

import java.util.BitSet;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import mezz.jei.api.gui.ingredient.IRecipeSlotDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotView;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.recipe.category.extensions.IRecipeCategoryDecorator;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.level.Level;
import me.zer0m1nd.thaumacont.base.client.RetainedIngredientLabel;
import me.zer0m1nd.thaumacont.base.research.LiveBookRecipes;

/** Decorates JEI's existing crafting table, including its focused and cycling ingredient choices. */
final class CraftingRetentionDecorator implements IRecipeCategoryDecorator<CraftingRecipe> {
    private final Map<IRecipeSlotView, Display> displays = new WeakHashMap<>();

    @Override public void draw(CraftingRecipe recipe, IRecipeCategory<CraftingRecipe> category, IRecipeSlotsView slots,
            GuiGraphics graphics, double mouseX, double mouseY) {
        var inputs = slots.getSlotViews(RecipeIngredientRole.INPUT);
        Level level = Minecraft.getInstance().level;
        if (level == null || inputs.size() != 9) return;
        Display display = displays.computeIfAbsent(inputs.get(0), ignored -> new Display(inputs));
        display.update(recipe, level, inputs);
        for (int i = display.retained.nextSetBit(0); i >= 0; i = display.retained.nextSetBit(i + 1)) {
            if (inputs.get(i) instanceof IRecipeSlotDrawable slot) {
                var bounds = slot.getRect();
                RetainedIngredientLabel.draw(graphics, bounds.getX(), bounds.getY());
            }
        }
    }

    private static final class Display {
        private final CraftingContainer grid = LiveBookRecipes.grid();
        private BitSet retained = new BitSet(9);
        private boolean warned;

        Display(List<IRecipeSlotView> inputs) {
            for (int i = 0; i < inputs.size(); i++) {
                int index = i;
                if (inputs.get(i) instanceof IRecipeSlotDrawable slot) {
                    // On an ingredient JEI renders the slot tooltip, bypassing category tooltips.
                    slot.addTooltipCallback((view, lines) -> {
                        if (retained.get(index)) lines.add(RetainedIngredientLabel.tooltip());
                    });
                }
            }
        }

        void update(CraftingRecipe recipe, Level level, List<IRecipeSlotView> inputs) {
            boolean changed = false;
            for (int i = 0; i < inputs.size(); i++) {
                ItemStack stack = inputs.get(i).getDisplayedItemStack().orElse(ItemStack.EMPTY);
                if (!ItemStack.matches(stack, grid.getItem(i))) {
                    grid.setItem(i, stack.copy());
                    changed = true;
                }
            }
            if (!changed) return;
            try {
                retained = LiveBookRecipes.retainedSlots(recipe, level, grid, false);
            } catch (RuntimeException failure) {
                // Third-party crafting implementations can require a real player or a server world.
                retained.clear();
                if (!warned) {
                    com.mojang.logging.LogUtils.getLogger().debug("Cannot preview crafting remainders for {}", recipe.getId(), failure);
                    warned = true;
                }
            }
        }
    }
}
