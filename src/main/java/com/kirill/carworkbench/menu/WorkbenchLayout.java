package com.kirill.carworkbench.menu;

import java.util.function.Supplier;

import com.kirill.carworkbench.block.ModBlocks;
import com.kirill.carworkbench.recipe.CarCraftingRecipe;

import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.level.block.Block;

/** Виды верстаков: размер сетки и координаты ячеек в окне. Те же числа записаны в tools/make_textures.py. */
public enum WorkbenchLayout {
	SMALL("car_workbench", 12, 4, 290, 184, 18, 261, 45, 65, 102, 160, () -> ModBlocks.CAR_WORKBENCH.get(), () -> ModMenus.CAR_WORKBENCH.get()),
	LARGE("large_car_workbench", CarCraftingRecipe.MAX_WIDTH, CarCraftingRecipe.MAX_HEIGHT, 376, 240, 15, 315, 194, 108, 163, 220,
			() -> ModBlocks.LARGE_CAR_WORKBENCH.get(), () -> ModMenus.LARGE_CAR_WORKBENCH.get());

	static final int GRID_X = 8;

	/** Имя картинки окна. */
	public final String texture;
	public final int gridWidth;
	public final int gridHeight;
	public final int imageWidth;
	public final int imageHeight;
	final int gridY;
	final int resultX;
	final int resultY;
	public final int inventoryX;
	public final int inventoryY;
	final int hotbarY;
	private final Supplier<Block> block;
	private final Supplier<MenuType<CarWorkbenchMenu>> menuType;

	WorkbenchLayout(String texture, int gridWidth, int gridHeight, int imageWidth, int imageHeight, int gridY, int resultX, int resultY,
			int inventoryX, int inventoryY, int hotbarY, Supplier<Block> block, Supplier<MenuType<CarWorkbenchMenu>> menuType) {
		this.texture = texture;
		this.gridWidth = gridWidth;
		this.gridHeight = gridHeight;
		this.imageWidth = imageWidth;
		this.imageHeight = imageHeight;
		this.gridY = gridY;
		this.resultX = resultX;
		this.resultY = resultY;
		this.inventoryX = inventoryX;
		this.inventoryY = inventoryY;
		this.hotbarY = hotbarY;
		this.block = block;
		this.menuType = menuType;
	}

	/** Номера ячеек: результат, сетка, инвентарь, хотбар. Каждая граница – первый номер следующей части. */
	public int gridEnd() {
		return CarWorkbenchMenu.GRID_START + gridWidth * gridHeight;
	}

	public int inventoryEnd() {
		return gridEnd() + 27;
	}

	public int hotbarEnd() {
		return inventoryEnd() + 9;
	}

	Block block() {
		return block.get();
	}

	MenuType<CarWorkbenchMenu> menuType() {
		return menuType.get();
	}
}
