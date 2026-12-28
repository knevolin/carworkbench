package com.kirill.carworkbench.menu;

import com.kirill.carworkbench.block.ModBlocks;
import com.kirill.carworkbench.recipe.CarCraftingRecipe;
import com.kirill.carworkbench.recipe.ModRecipes;

import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** Содержимое окна верстака. Есть и на сервере, и на клиенте; решает всегда сервер. */
public class CarWorkbenchMenu extends AbstractContainerMenu {
	public static final int GRID_WIDTH = CarCraftingRecipe.MAX_WIDTH;
	public static final int GRID_HEIGHT = CarCraftingRecipe.MAX_HEIGHT;

	/** Размер окна и координаты ячеек. Те же числа записаны в tools/make_textures.py. */
	public static final int IMAGE_WIDTH = 290;
	public static final int IMAGE_HEIGHT = 184;
	private static final int SLOT_SIZE = 18;
	private static final int GRID_X = 8;
	private static final int GRID_Y = 18;
	private static final int RESULT_X = 261;
	private static final int RESULT_Y = 45;
	public static final int INVENTORY_X = 65;
	public static final int INVENTORY_Y = 102;
	private static final int HOTBAR_Y = 160;

	public static final int RESULT_SLOT = 0;
	public static final int GRID_START = 1;
	public static final int GRID_END = GRID_START + GRID_WIDTH * GRID_HEIGHT;
	public static final int INVENTORY_END = GRID_END + 27;
	public static final int HOTBAR_END = INVENTORY_END + 9;

	private final CraftingContainer grid = new TransientCraftingContainer(this, GRID_WIDTH, GRID_HEIGHT);
	private final ResultContainer result = new ResultContainer();
	private final ContainerLevelAccess access;
	private final Player player;
	private boolean changingGrid;

	/** Клиентская копия: содержимое придёт с сервера. */
	public CarWorkbenchMenu(int id, Inventory inventory) {
		this(id, inventory, ContainerLevelAccess.NULL);
	}

	public CarWorkbenchMenu(int id, Inventory inventory, ContainerLevelAccess access) {
		super(ModMenus.CAR_WORKBENCH.get(), id);
		this.access = access;
		this.player = inventory.player;

		addSlot(new CarResultSlot(this, player, grid, result, RESULT_X, RESULT_Y));
		for (int row = 0; row < GRID_HEIGHT; row++) {
			for (int column = 0; column < GRID_WIDTH; column++) {
				addSlot(new Slot(grid, column + row * GRID_WIDTH, GRID_X + column * SLOT_SIZE, GRID_Y + row * SLOT_SIZE));
			}
		}
		for (int row = 0; row < 3; row++) {
			for (int column = 0; column < 9; column++) {
				addSlot(new Slot(inventory, 9 + column + row * 9, INVENTORY_X + column * SLOT_SIZE, INVENTORY_Y + row * SLOT_SIZE));
			}
		}
		for (int column = 0; column < 9; column++) {
			addSlot(new Slot(inventory, column, INVENTORY_X + column * SLOT_SIZE, HOTBAR_Y));
		}
	}

	/** Вызывается при каждом изменении сетки. На клиенте access пустой, там результат приходит с сервера. */
	@Override
	public void slotsChanged(Container container) {
		if (!changingGrid) {
			access.execute((level, pos) -> updateResult(level));
		}
	}

	private void updateResult(Level level) {
		ItemStack crafted = level.getRecipeManager().getRecipeFor(ModRecipes.CAR_CRAFTING.get(), grid, level)
				.map(recipe -> recipe.assemble(grid, level.registryAccess()))
				.filter(stack -> stack.isItemEnabled(level.enabledFeatures()))
				.orElse(ItemStack.EMPTY);
		result.setItem(0, crafted);
		// Отправляем сразу: клиент мог сам убрать результат, и обычное сравнение не заметит разницы.
		if (player instanceof ServerPlayer serverPlayer) {
			setRemoteSlot(RESULT_SLOT, crafted);
			serverPlayer.connection.send(new ClientboundContainerSetSlotPacket(containerId, incrementStateId(), RESULT_SLOT, crafted));
		}
	}

	/** Меняет много ячеек сетки, а результат пересчитывает один раз в конце. */
	void changeGrid(Runnable change) {
		changingGrid = true;
		try {
			change.run();
		} finally {
			changingGrid = false;
		}
		slotsChanged(grid);
	}

	/** Shift-клик: результат в инвентарь, из сетки в инвентарь, из инвентаря в сетку, а если она полна – между инвентарём и хотбаром. */
	@Override
	public ItemStack quickMoveStack(Player player, int index) {
		Slot slot = slots.get(index);
		if (!slot.hasItem()) {
			return ItemStack.EMPTY;
		}
		ItemStack stack = slot.getItem();
		ItemStack before = stack.copy();

		boolean moved;
		if (index < GRID_END) {
			moved = moveItemStackTo(stack, GRID_END, HOTBAR_END, index == RESULT_SLOT);
		} else if (index < INVENTORY_END) {
			moved = moveItemStackTo(stack, GRID_START, GRID_END, false) || moveItemStackTo(stack, INVENTORY_END, HOTBAR_END, false);
		} else {
			moved = moveItemStackTo(stack, GRID_START, GRID_END, false) || moveItemStackTo(stack, GRID_END, INVENTORY_END, false);
		}
		if (!moved) {
			return ItemStack.EMPTY;
		}

		if (index == RESULT_SLOT) {
			slot.onQuickCraft(stack, before);
		}
		if (stack.isEmpty()) {
			slot.setByPlayer(ItemStack.EMPTY);
		} else {
			slot.setChanged();
		}
		if (stack.getCount() == before.getCount()) {
			return ItemStack.EMPTY;
		}
		slot.onTake(player, stack);
		if (index == RESULT_SLOT) {
			// Место нашлось только для части результата: остальное выпадает.
			player.drop(stack, false);
		}
		return before;
	}

	/** Двойной клик собирает одинаковые предметы, но не из ячейки результата. */
	@Override
	public boolean canTakeItemForPickAll(ItemStack stack, Slot slot) {
		return slot.container != result && super.canTakeItemForPickAll(stack, slot);
	}

	/** Возвращает предметы из сетки игроку; что не поместилось, выпадает рядом. */
	@Override
	public void removed(Player player) {
		super.removed(player);
		access.execute((level, pos) -> clearContainer(player, grid));
	}

	@Override
	public boolean stillValid(Player player) {
		return stillValid(access, player, ModBlocks.CAR_WORKBENCH.get());
	}
}
