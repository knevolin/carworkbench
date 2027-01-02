package com.kirill.carworkbench.menu;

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
	private static final int SLOT_SIZE = 18;
	/** Больше изменённых ячеек за один клик сервер не принимает и отключает игрока, см. ServerboundContainerClickPacket. */
	public static final int MAX_CHANGED_SLOTS = 128;

	public static final int RESULT_SLOT = 0;
	public static final int GRID_START = 1;
	/** Границы для верстака 12x4. Для любого верстака их даёт layout(). */
	public static final int GRID_END = WorkbenchLayout.SMALL.gridEnd();
	public static final int INVENTORY_END = WorkbenchLayout.SMALL.inventoryEnd();
	public static final int HOTBAR_END = WorkbenchLayout.SMALL.hotbarEnd();

	private final WorkbenchLayout layout;
	private final CraftingContainer grid;
	private final ResultContainer result = new ResultContainer();
	private final ContainerLevelAccess access;
	private final Player player;
	private boolean changingGrid;

	/** Клиентская копия: содержимое придёт с сервера. */
	CarWorkbenchMenu(WorkbenchLayout layout, int id, Inventory inventory) {
		this(layout, id, inventory, ContainerLevelAccess.NULL);
	}

	public CarWorkbenchMenu(WorkbenchLayout layout, int id, Inventory inventory, ContainerLevelAccess access) {
		super(layout.menuType(), id);
		this.layout = layout;
		this.grid = new TransientCraftingContainer(this, layout.gridWidth, layout.gridHeight);
		this.access = access;
		this.player = inventory.player;

		addSlot(new CarResultSlot(this, player, grid, result, layout.resultX, layout.resultY));
		for (int row = 0; row < layout.gridHeight; row++) {
			for (int column = 0; column < layout.gridWidth; column++) {
				addSlot(new Slot(grid, column + row * layout.gridWidth, WorkbenchLayout.GRID_X + column * SLOT_SIZE, layout.gridY + row * SLOT_SIZE));
			}
		}
		for (int row = 0; row < 3; row++) {
			for (int column = 0; column < 9; column++) {
				addSlot(new Slot(inventory, 9 + column + row * 9, layout.inventoryX + column * SLOT_SIZE, layout.inventoryY + row * SLOT_SIZE));
			}
		}
		for (int column = 0; column < 9; column++) {
			addSlot(new Slot(inventory, column, layout.inventoryX + column * SLOT_SIZE, layout.hotbarY));
		}
	}

	public WorkbenchLayout layout() {
		return layout;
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

		int gridEnd = layout.gridEnd();
		int inventoryEnd = layout.inventoryEnd();
		int hotbarEnd = layout.hotbarEnd();
		boolean moved;
		if (index < gridEnd) {
			moved = moveItemStackTo(stack, gridEnd, hotbarEnd, index == RESULT_SLOT);
		} else if (index < inventoryEnd) {
			moved = moveItemStackTo(stack, GRID_START, gridEnd, false) || moveItemStackTo(stack, inventoryEnd, hotbarEnd, false);
		} else {
			moved = moveItemStackTo(stack, GRID_START, gridEnd, false) || moveItemStackTo(stack, gridEnd, inventoryEnd, false);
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
		return stillValid(access, player, layout.block());
	}
}
