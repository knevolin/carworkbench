package com.kirill.carworkbench.menu;

import com.kirill.carworkbench.recipe.ModRecipes;

import net.minecraft.core.NonNullList;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.ForgeHooks;

/** Ячейка результата. Ванильная тратит предметы по рецептам обычного верстака, поэтому расход здесь свой. */
class CarResultSlot extends ResultSlot {
	private final CarWorkbenchMenu menu;
	private final CraftingContainer grid;

	CarResultSlot(CarWorkbenchMenu menu, Player player, CraftingContainer grid, Container result, int x, int y) {
		super(player, grid, result, 0, x, y);
		this.menu = menu;
		this.grid = grid;
	}

	@Override
	public void onTake(Player player, ItemStack stack) {
		checkTakeAchievements(stack);
		menu.changeGrid(() -> spendIngredients(player));
	}

	/** Тратит по одному предмету из каждой занятой ячейки и возвращает остатки, например пустое ведро. */
	private void spendIngredients(Player player) {
		Level level = player.level();
		// Обычно клиент сам угадывает расход, но в большой сетке он изменил бы слишком много ячеек за клик: там ждём ответа сервера.
		if (level.isClientSide && grid.getContainerSize() >= CarWorkbenchMenu.MAX_CHANGED_SLOTS) {
			return;
		}
		ForgeHooks.setCraftingPlayer(player);
		NonNullList<ItemStack> remainders = level.getRecipeManager().getRecipeFor(ModRecipes.CAR_CRAFTING.get(), grid, level)
				.map(recipe -> recipe.getRemainingItems(grid))
				.orElseGet(() -> NonNullList.withSize(grid.getContainerSize(), ItemStack.EMPTY));
		ForgeHooks.setCraftingPlayer(null);

		for (int cell = 0; cell < remainders.size(); cell++) {
			grid.removeItem(cell, 1);
			ItemStack remainder = remainders.get(cell);
			if (remainder.isEmpty()) {
				continue;
			}
			ItemStack left = grid.getItem(cell);
			if (left.isEmpty()) {
				grid.setItem(cell, remainder);
			} else if (ItemStack.isSameItemSameTags(left, remainder)) {
				remainder.grow(left.getCount());
				grid.setItem(cell, remainder);
			} else if (!player.getInventory().add(remainder)) {
				player.drop(remainder, false);
			}
		}
	}
}
