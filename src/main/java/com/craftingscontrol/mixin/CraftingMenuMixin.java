package com.craftingscontrol.mixin;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;

import com.craftingscontrol.recipe.RecipeScaling;

/** Mesa de trabalho e grade 2x2 do inventario: aplica o Min./Max. de crafts ao resultado mostrado. */
@Mixin(CraftingMenu.class)
public abstract class CraftingMenuMixin {
	/**
	 * {@code recipeResult} e o item montado pela receita (segundo ItemStack local do metodo). Opcional: se o jogo mudar
	 * e isto nao encaixar, so o log avisa e o Min./Max. fica sem efeito na mesa.
	 */
	@ModifyVariable(method = "slotChangedCraftingGrid", at = @At("STORE"), ordinal = 1, require = 0)
	private static ItemStack craftingscontrol$scale(ItemStack recipeResult, AbstractContainerMenu menu, ServerLevel level, Player player,
			CraftingContainer container, ResultContainer resultSlots, @Nullable RecipeHolder<CraftingRecipe> hint) {
		CraftingInput input = container.asCraftInput();
		Optional<RecipeHolder<CraftingRecipe>> recipe = level.recipeAccess().getRecipeFor(RecipeType.CRAFTING, input, level);
		if (recipe.isEmpty() || !RecipeScaling.isScaled(recipe.get().value())) {
			return recipeResult;
		}
		List<ItemStack> items = new ArrayList<>();
		for (int i = 0; i < input.size(); i++) {
			items.add(input.getItem(i));
		}
		int n = RecipeScaling.crafts(recipe.get().value(), items, recipeResult);
		if (n == 0) {
			return ItemStack.EMPTY;
		}
		if (n > 1) {
			recipeResult.setCount(Math.min(recipeResult.getCount() * n, recipeResult.getMaxStackSize()));
		}
		return recipeResult;
	}
}
