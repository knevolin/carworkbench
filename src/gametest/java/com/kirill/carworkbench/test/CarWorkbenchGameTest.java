package com.kirill.carworkbench.test;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonSyntaxException;
import com.kirill.carworkbench.CarWorkbenchMod;
import com.kirill.carworkbench.block.ModBlocks;
import com.kirill.carworkbench.entity.CarEntity;
import com.kirill.carworkbench.entity.DrivableEntity;
import com.kirill.carworkbench.entity.ModEntities;
import com.kirill.carworkbench.entity.TowTruckEntity;
import com.kirill.carworkbench.entity.TowTruckPart;
import com.kirill.carworkbench.item.ModItems;
import com.kirill.carworkbench.menu.CarWorkbenchMenu;
import com.kirill.carworkbench.menu.WorkbenchLayout;
import com.kirill.carworkbench.recipe.CarCraftingRecipe;
import com.kirill.carworkbench.recipe.ModRecipes;
import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;

import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;

import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundUpdateRecipesPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** Серверные проверки: ./gradlew runGameTestServer. */
@GameTestHolder(CarWorkbenchMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CarWorkbenchGameTest {
	@GameTest(template = "empty")
	public static void modLoadsOnDedicatedServer(GameTestHelper helper) {
		helper.assertTrue(FMLEnvironment.dist == Dist.DEDICATED_SERVER, "must run on a dedicated server");
		helper.assertTrue(ModList.get().isLoaded(CarWorkbenchMod.MOD_ID), "mod is not loaded");
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void workbenchRecipe(GameTestHelper helper) {
		helper.assertTrue(craft(helper, true).is(ModItems.CAR_WORKBENCH.get()), "8 iron ingots around a crafting table must give the workbench");
		helper.assertTrue(craft(helper, false).isEmpty(), "7 iron ingots must give nothing");
		// Раскладка большого верстака со снимка экрана пользователя.
		Item[] large = {Items.IRON_INGOT, Items.IRON_INGOT, Items.IRON_INGOT, Items.REDSTONE, Items.CRAFTING_TABLE, Items.REDSTONE, Items.IRON_INGOT, Items.BLACK_DYE, Items.IRON_INGOT};
		ItemStack crafted = craft(helper, large);
		helper.assertTrue(crafted.is(ModItems.LARGE_CAR_WORKBENCH.get()) && crafted.getCount() == 1, "must give the large workbench, got " + crafted);
		for (int slot = 0; slot < 9; slot++) {
			Item[] broken = large.clone();
			broken[slot] = Items.AIR;
			helper.assertTrue(craft(helper, broken).isEmpty(), "missing item " + slot + " must give nothing");
		}
		helper.succeed();
	}

	@GameTest(template = "empty")
	public static void workbenchDrops(GameTestHelper helper) {
		workbenchDrops(helper, ModBlocks.CAR_WORKBENCH.get());
		workbenchDrops(helper, ModBlocks.LARGE_CAR_WORKBENCH.get());
		helper.succeed();
	}

	private static void workbenchDrops(GameTestHelper helper, Block block) {
		BlockPos pos = helper.absolutePos(new BlockPos(1, 2, 1));
		BlockState state = block.defaultBlockState();
		Player player = helper.makeMockSurvivalPlayer();
		List<ItemStack> drops = Block.getDrops(state, helper.getLevel(), pos, null, player, new ItemStack(Items.WOODEN_PICKAXE));
		helper.assertTrue(drops.size() == 1 && drops.get(0).is(block.asItem()) && drops.get(0).getCount() == 1, "must drop itself, got " + drops);
		helper.assertFalse(player.hasCorrectToolForDrops(state), "bare hand must not harvest");
		player.getInventory().setItem(player.getInventory().selected, new ItemStack(Items.WOODEN_PICKAXE));
		helper.assertTrue(player.hasCorrectToolForDrops(state), "any pickaxe must harvest");
	}

	@GameTest(template = "empty")
	public static void shiftClickMovesBetweenGridAndInventory(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		CarWorkbenchMenu menu = open(helper, player);
		player.getInventory().setItem(0, new ItemStack(Items.IRON_INGOT, 64));
		player.getInventory().setItem(20, new ItemStack(Items.IRON_SWORD));
		menu.clicked(CarWorkbenchMenu.INVENTORY_END, 0, ClickType.QUICK_MOVE, player);
		menu.clicked(CarWorkbenchMenu.GRID_END + 11, 0, ClickType.QUICK_MOVE, player);
		helper.assertTrue(player.getInventory().isEmpty(), "both stacks must go to the grid");
		helper.assertTrue(count(menu, CarWorkbenchMenu.GRID_START, CarWorkbenchMenu.GRID_END) == 65, "grid must hold 65 items");
		menu.clicked(CarWorkbenchMenu.GRID_START, 0, ClickType.QUICK_MOVE, player);
		menu.clicked(CarWorkbenchMenu.GRID_START + 1, 0, ClickType.QUICK_MOVE, player);
		helper.assertTrue(count(menu, CarWorkbenchMenu.GRID_START, CarWorkbenchMenu.GRID_END) == 0 && total(player) == 65, "everything must return");

		// Сетка полна другими предметами: Shift-клик переносит из хотбара в инвентарь.
		player.getInventory().clearContent();
		fill(menu, CarWorkbenchMenu.GRID_START, CarWorkbenchMenu.GRID_END, new ItemStack(Items.DIRT, 64));
		player.getInventory().setItem(0, new ItemStack(Items.IRON_INGOT, 10));
		menu.clicked(CarWorkbenchMenu.INVENTORY_END, 0, ClickType.QUICK_MOVE, player);
		helper.assertTrue(player.getInventory().getItem(0).isEmpty() && player.getInventory().getItem(9).getCount() == 10, "must move from hotbar to inventory");

		// Места нет нигде: ничего не меняется.
		fill(menu, CarWorkbenchMenu.GRID_END, CarWorkbenchMenu.HOTBAR_END, new ItemStack(Items.STONE, 64));
		menu.clicked(CarWorkbenchMenu.GRID_START, 0, ClickType.QUICK_MOVE, player);
		menu.clicked(CarWorkbenchMenu.GRID_END, 0, ClickType.QUICK_MOVE, player);
		helper.assertTrue(count(menu, CarWorkbenchMenu.GRID_START, CarWorkbenchMenu.HOTBAR_END) == (48 + 36) * 64, "full window must stay unchanged");
		finish(helper, player);
	}

	@GameTest(template = "empty")
	public static void closingReturnsItems(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		CarWorkbenchMenu menu = open(helper, player);
		fill(menu, CarWorkbenchMenu.GRID_START, CarWorkbenchMenu.GRID_START + 5, new ItemStack(Items.IRON_INGOT, 64));
		menu.setCarried(new ItemStack(Items.DIAMOND, 7));
		player.closeContainer();
		helper.assertTrue(total(player) == 5 * 64 + 7 && dropped(player) == 0, "grid and cursor must return to the inventory");
		helper.assertTrue(count(menu, CarWorkbenchMenu.GRID_START, CarWorkbenchMenu.GRID_END) == 0, "grid must be empty");

		// Свободна одна неполная стопка: 14 предметов входят, остальные выпадают.
		menu = open(helper, player);
		fill(menu, CarWorkbenchMenu.GRID_END, CarWorkbenchMenu.HOTBAR_END, new ItemStack(Items.STONE, 64));
		player.getInventory().setItem(5, new ItemStack(Items.IRON_INGOT, 50));
		fill(menu, CarWorkbenchMenu.GRID_START, CarWorkbenchMenu.GRID_END, new ItemStack(Items.IRON_INGOT, 2));
		player.closeContainer();
		helper.assertTrue(total(player) == 36 * 64, "inventory must be topped up");
		helper.assertTrue(dropped(player) == 48 * 2 - 14, "the rest must drop, got " + dropped(player));
		finish(helper, player);
	}

	/** Большой верстак 20x8: все рецепты маленького в углах и в середине сетки, расход, Shift-клик, возврат предметов. */
	@GameTest(template = "empty")
	public static void largeWorkbenchWorks(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		CarWorkbenchMenu menu = open(helper, player, ModBlocks.LARGE_CAR_WORKBENCH.get());
		int end = menu.layout().gridEnd();
		helper.assertTrue(menu.layout() == WorkbenchLayout.LARGE && end == 161 && menu.slots.size() == 197, "grid must be 20x8, got " + menu.slots.size() + " slots");

		int recipes = 0;
		for (CarCraftingRecipe recipe : helper.getLevel().getRecipeManager().getAllRecipesFor(ModRecipes.CAR_CRAFTING.get())) {
			if (recipe.getId().getPath().startsWith("test_")) {
				continue;
			}
			recipes++;
			Item part = recipe.getResultItem(helper.getLevel().registryAccess()).getItem();
			int right = 20 - recipe.getWidth();
			int bottom = 8 - recipe.getHeight();
			for (int[] place : new int[][] {{0, 0}, {right, 0}, {0, bottom}, {right, bottom}, {right / 2, bottom / 2}}) {
				for (int i = 0; i < recipe.getIngredients().size(); i++) {
					Ingredient ingredient = recipe.getIngredients().get(i);
					if (!ingredient.isEmpty()) {
						menu.getSlot(CarWorkbenchMenu.GRID_START + place[0] + i % recipe.getWidth() + (place[1] + i / recipe.getWidth()) * 20).set(ingredient.getItems()[0].copy());
					}
				}
				String where = recipe.getId() + " at " + place[0] + "," + place[1];
				helper.assertTrue(result(menu).is(part), where + " must give " + part + ", got " + result(menu));
				player.getInventory().clearContent();
				menu.clicked(CarWorkbenchMenu.RESULT_SLOT, 0, ClickType.QUICK_MOVE, player);
				helper.assertTrue(gridCount(menu) == 0 && player.getInventory().countItem(part) == 1, where + " must spend everything");
			}
		}
		helper.assertTrue(recipes >= 25, "all recipes must be checked, got " + recipes);

		// Рецепт на всю сетку: 160 ячеек.
		player.getInventory().clearContent();
		fill(menu, CarWorkbenchMenu.GRID_START, end, new ItemStack(Items.GOLD_INGOT, 3));
		helper.assertTrue(result(menu).is(Items.SPONGE), "full grid must craft");
		menu.clicked(CarWorkbenchMenu.RESULT_SLOT, 0, ClickType.PICKUP, player);
		helper.assertTrue(gridCount(menu) == 320 && menu.getCarried().is(Items.SPONGE), "one click must spend one item from each cell");
		menu.setCarried(ItemStack.EMPTY);
		menu.getSlot(end - 1).set(ItemStack.EMPTY);
		helper.assertTrue(result(menu).isEmpty(), "one missing item must cancel the result");
		menu.getSlot(end - 1).set(new ItemStack(Items.GOLD_INGOT, 2));
		menu.clicked(CarWorkbenchMenu.RESULT_SLOT, 0, ClickType.QUICK_MOVE, player);
		helper.assertTrue(gridCount(menu) == 0 && player.getInventory().countItem(Items.SPONGE) == 2, "shift-click must craft all the rest");

		// Shift-клик из хотбара в сетку и обратно, затем закрытие с полной сеткой.
		player.getInventory().clearContent();
		player.getInventory().setItem(8, new ItemStack(Items.IRON_INGOT, 64));
		menu.clicked(menu.layout().hotbarEnd() - 1, 0, ClickType.QUICK_MOVE, player);
		helper.assertTrue(gridCount(menu) == 64 && player.getInventory().isEmpty(), "shift-click must fill the grid");
		menu.clicked(CarWorkbenchMenu.GRID_START, 0, ClickType.QUICK_MOVE, player);
		helper.assertTrue(gridCount(menu) == 0 && total(player) == 64, "shift-click must return the stack");
		player.getInventory().clearContent();
		fill(menu, CarWorkbenchMenu.GRID_START, end, new ItemStack(Items.DIRT, 20));
		helper.assertTrue(menu.stillValid(player), "window must be valid next to the large block");
		player.closeContainer();
		helper.assertTrue(total(player) == 36 * 64 && dropped(player) == 160 * 20 - 36 * 64, "closing must return or drop everything, got " + total(player) + " and " + dropped(player));
		drops(player).forEach(ItemEntity::discard);

		menu = open(helper, player, ModBlocks.LARGE_CAR_WORKBENCH.get());
		helper.setBlock(WORKBENCH, ModBlocks.CAR_WORKBENCH.get());
		helper.assertFalse(menu.stillValid(player), "window must close when the block is replaced");
		finish(helper, player);
	}

	/** Бок, дно, ходовая часть и стрела эвакуатора со снимков экрана пользователя, во всех положениях большой сетки. */
	@GameTest(template = "empty")
	public static void truckPartsFitOnlyLargeWorkbench(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		CarWorkbenchMenu menu = open(helper, player, ModBlocks.LARGE_CAR_WORKBENCH.get());
		largePart(helper, player, menu, "truck_side", ModItems.TRUCK_SIDE.get(), 14, 28, "   CCC        " + "   C C        " + "IIIC CIIIIIIII" + "IIIC CII IIIII" + "I IIIIII I I I");
		String cut = "I  IIIII  II  I";
		largePart(helper, player, menu, "truck_bottom", ModItems.TRUCK_BOTTOM.get(), 15, 18, cut + "I".repeat(60) + cut);
		String axles = "I       I  I  I";
		largePart(helper, player, menu, "truck_chassis", ModItems.TRUCK_CHASSIS.get(), 15, 12, axles.repeat(3) + "I".repeat(15) + axles.repeat(3));
		largePart(helper, player, menu, "truck_boom", ModItems.TRUCK_BOOM.get(), 9, 48, "    IIII " + "   IPIIPI" + "  II    H" + " IPI    H" + "IIIII    ");
		finish(helper, player);
	}

	/** Раскладка собирается в каждом положении, а лишний или недостающий предмет её отменяет. */
	private static void largePart(GameTestHelper helper, ServerPlayer player, CarWorkbenchMenu menu, String id, Item part, int width, int expected, String pattern) {
		CarCraftingRecipe recipe = (CarCraftingRecipe) helper.getLevel().getRecipeManager().byKey(new ResourceLocation(CarWorkbenchMod.MOD_ID, id)).orElseThrow();
		int height = pattern.length() / width;
		helper.assertTrue(recipe.getWidth() == width && recipe.getHeight() == height && !recipe.canCraftInDimensions(12, 4), id + " must be " + width + "x" + height);
		int positions = 0;
		for (int left = 0; left <= 20 - width; left++) {
			for (int top = 0; top <= 8 - height; top++) {
				for (int i = 0; i < pattern.length(); i++) {
					if (pattern.charAt(i) != ' ') {
						menu.getSlot(CarWorkbenchMenu.GRID_START + left + i % width + (top + i / width) * 20).set(new ItemStack(switch (pattern.charAt(i)) {
							case 'I' -> Items.IRON_INGOT;
							case 'C' -> Items.COPPER_INGOT;
							case 'P' -> Items.PISTON;
							case 'H' -> Items.CHAIN;
							default -> throw new IllegalArgumentException(pattern);
						}));
					}
				}
				helper.assertTrue(result(menu).is(part) && result(menu).getCount() == 1, id + " must work at " + left + "," + top);
				for (int slot = CarWorkbenchMenu.GRID_START; slot < menu.layout().gridEnd(); slot++) {
					ItemStack old = menu.getSlot(slot).getItem().copy();
					menu.getSlot(slot).set(old.isEmpty() ? new ItemStack(Items.IRON_INGOT) : ItemStack.EMPTY);
					helper.assertTrue(result(menu).isEmpty(), id + ": changed slot " + slot + " must cancel the result");
					menu.getSlot(slot).set(old);
				}
				player.getInventory().clearContent();
				menu.clicked(CarWorkbenchMenu.RESULT_SLOT, 0, ClickType.QUICK_MOVE, player);
				helper.assertTrue(gridCount(menu) == 0 && player.getInventory().countItem(part) == 1, id + " must spend everything");
				positions++;
			}
		}
		helper.assertTrue(positions == expected, id + " must fit in " + expected + " positions, got " + positions);
	}

	/** Дно эвакуатора занимает 3x8 блоков, твёрдое до самых концов и падает без опоры. */
	@GameTest(template = "empty")
	public static void truckBottomIsPlacedOnGround(GameTestHelper helper) {
		ServerPlayer player = carPlayer(helper, new ItemStack(ModItems.TRUCK_BOTTOM.get(), 3));
		for (BlockPos corner : new BlockPos[] {new BlockPos(0, 2, 3), new BlockPos(7, 2, 5)}) {
			helper.setBlock(corner, Blocks.STONE);
			placeCar(helper, player);
			helper.assertTrue(trucks(helper).isEmpty() && player.getMainHandItem().getCount() == 3, "block at the corner must stop the bottom");
			helper.setBlock(corner, Blocks.AIR);
		}
		placeCar(helper, player);
		helper.assertTrue(trucks(helper).size() == 1 && player.getMainHandItem().getCount() == 2, "must be placed and spend one item, trucks " + trucks(helper) + ", items " + player.getMainHandItem() + ", nearby " + helper.getLevel().getEntities(player, new AABB(helper.absoluteVec(new Vec3(-4, 0, -4)), helper.absoluteVec(new Vec3(12, 8, 12)))));
		placeCar(helper, player);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.CAR_BOTTOM.get()));
		placeCar(helper, player);
		helper.assertTrue(trucks(helper).size() == 1 && cars(helper).isEmpty(), "nothing must be placed inside the truck");

		TowTruckEntity truck = trucks(helper).get(0);
		helper.assertTrue(truck.position().equals(helper.absoluteVec(new Vec3(4, 2, 4.5))) && !truck.hasBody(), "wrong place " + truck.position());
		AABB box = truck.getBoundingBox();
		helper.assertTrue(Math.abs(box.getXsize() - 8) < 1.0E-6 && Math.abs(box.getZsize() - 3) < 1.0E-6 && Math.abs(box.getYsize() - TowTruckEntity.BOTTOM_HEIGHT) < 1.0E-4, "bottom must take 8x3 blocks, got " + box);
		solidEverywhere(helper, player, truck);
		for (int tick = 0; tick < 20; tick++) {
			truck.tick();
		}
		helper.assertTrue(truck.position().equals(helper.absoluteVec(new Vec3(4, 2, 4.5))) && truck.onGround(), "truck must stay in place, got " + truck.position());
		for (int x = 0; x < 8; x++) {
			for (int z = 0; z < 8; z++) {
				helper.setBlock(new BlockPos(x, 1, z), Blocks.AIR);
				helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
			}
		}
		for (int tick = 0; tick < 40; tick++) {
			truck.tick();
		}
		helper.assertTrue(Math.abs(truck.getY() - helper.absoluteVec(new Vec3(0, 1, 0)).y) < 1.0E-4 && truck.onGround(), "truck must fall one block, got " + truck.position());
		solidEverywhere(helper, player, truck);
		truck.discard();
		helper.assertTrue(helper.getLevel().noCollision(player, truck.getBoundingBox().deflate(0.05)), "removed truck must leave nothing behind");
		finish(helper, player);
	}

	/** В каждом из 24 блоков под машиной есть её часть: твёрдая, видимая для клика и известная серверу по номеру. */
	private static void solidEverywhere(GameTestHelper helper, ServerPlayer player, TowTruckEntity truck) {
		for (double x = -3.5; x < 4; x++) {
			for (double z = -1; z < 2; z++) {
				AABB spot = AABB.ofSize(truck.position().add(x, 0.15, z), 0.1, 0.1, 0.1);
				helper.assertTrue(!helper.getLevel().noCollision(player, spot), "truck must be solid at " + x + "," + z);
				List<Entity> found = helper.getLevel().getEntities(player, spot, Entity::isPickable);
				helper.assertTrue(!found.isEmpty() && found.stream().allMatch(part -> part instanceof TowTruckPart && helper.getLevel().getEntityOrPart(part.getId()) == part), "part must be clickable at " + x + "," + z + ", got " + found);
			}
		}
	}

	/** Кузов эвакуатора ставится кликом по любой части, сохраняется и снимается раньше дна. */
	@GameTest(template = "empty")
	public static void truckBodyGoesOnBottom(GameTestHelper helper) {
		ServerPlayer player = carPlayer(helper, new ItemStack(ModItems.TRUCK_BOTTOM.get()));
		placeCar(helper, player);
		TowTruckEntity truck = trucks(helper).get(0);
		for (Item wrong : List.of(Items.AIR, ModItems.CAR_BODY.get(), ModItems.TRUCK_SIDE.get())) {
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(wrong));
			helper.assertTrue(!truck.getParts()[0].interact(player, InteractionHand.MAIN_HAND).consumesAction() && !truck.hasBody(), wrong + " must do nothing");
		}
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.TRUCK_BODY.get(), 2));
		// Машина стоит передом на восток: кабина над x от 4.4 до 6.2.
		helper.setBlock(new BlockPos(5, 4, 4), Blocks.STONE);
		truck.getParts()[0].interact(player, InteractionHand.MAIN_HAND);
		helper.assertTrue(!truck.hasBody() && player.getMainHandItem().getCount() == 2, "low ceiling must stop the cab");
		helper.setBlock(new BlockPos(5, 4, 4), Blocks.AIR);
		helper.setBlock(new BlockPos(1, 4, 4), Blocks.STONE);
		truck.getParts()[0].interact(player, InteractionHand.MAIN_HAND);
		helper.assertTrue(truck.hasBody() && player.getMainHandItem().getCount() == 1, "body must be mounted under a block above the low platform");
		truck.getParts()[3].interact(player, InteractionHand.MAIN_HAND);
		helper.assertTrue(player.getMainHandItem().getCount() == 1, "second body must not be spent");
		solidEverywhere(helper, player, truck);
		helper.setBlock(new BlockPos(1, 4, 4), Blocks.AIR);
		helper.assertTrue(helper.getLevel().noCollision(player, AABB.ofSize(truck.position().add(-3, 2.2, 0), 1, 1, 1)) && !helper.getLevel().noCollision(player, AABB.ofSize(truck.position().add(1.3, 2.2, 0), 1, 1, 1)), "cab must be tall and platform low");

		CompoundTag saved = new CompoundTag();
		helper.assertTrue(truck.save(saved), "truck must be saved");
		TowTruckEntity loaded = new TowTruckEntity(ModEntities.TOW_TRUCK.get(), helper.getLevel());
		loaded.load(saved);
		helper.assertTrue(loaded.hasBody() && loaded.getBoundingBox().equals(truck.getBoundingBox()) && loaded.getParts()[0].getBoundingBox().equals(truck.getParts()[0].getBoundingBox()), "truck must be the same after loading");

		player.getInventory().clearContent();
		truck.getParts()[1].hurt(player.damageSources().playerAttack(player), 3);
		helper.assertTrue(truck.hasBody() && dropsOf(helper).isEmpty(), "weak hit must not break anything");
		truck.getParts()[1].hurt(player.damageSources().playerAttack(player), 3);
		helper.assertTrue(!truck.hasBody() && !truck.isRemoved() && dropsOf(helper).equals(List.of(ModItems.TRUCK_BODY.get())), "body must come off first, got " + dropsOf(helper));
		truck.getParts()[2].hurt(player.damageSources().playerAttack(player), 4);
		helper.assertTrue(truck.isRemoved() && dropsOf(helper).size() == 2 && dropsOf(helper).contains(ModItems.TRUCK_BOTTOM.get()), "bottom must drop too, got " + dropsOf(helper));
		entities(helper, EntityType.ITEM).forEach(ItemEntity::discard);

		player.setGameMode(GameType.CREATIVE);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.TRUCK_BOTTOM.get()));
		placeCar(helper, player);
		truck = trucks(helper).get(0);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.TRUCK_BODY.get()));
		truck.getParts()[3].interact(player, InteractionHand.MAIN_HAND);
		helper.assertTrue(truck.hasBody() && player.getMainHandItem().getCount() == 1, "creative must keep the body item");
		truck.getParts()[3].hurt(player.damageSources().playerAttack(player), 1);
		truck.getParts()[3].hurt(player.damageSources().playerAttack(player), 1);
		helper.assertTrue(truck.isRemoved() && dropsOf(helper).isEmpty(), "two creative hits must remove everything without drops");
		finish(helper, player);
	}

	/** Ходовая часть ставится до кузова или под него, сохраняется и снимается между кузовом и дном. */
	@GameTest(template = "empty")
	public static void truckChassisGoesOnBottom(GameTestHelper helper) {
		for (boolean bodyFirst : new boolean[] {false, true}) {
			ServerPlayer player = carPlayer(helper, new ItemStack(ModItems.TRUCK_BOTTOM.get()));
			placeCar(helper, player);
			TowTruckEntity truck = trucks(helper).get(0);
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.CAR_AXLES.get()));
			helper.assertTrue(!truck.getParts()[1].interact(player, InteractionHand.MAIN_HAND).consumesAction() && !truck.hasChassis(), "car axles must not fit");
			Item body = ModItems.TRUCK_BODY.get();
			Item chassis = ModItems.TRUCK_CHASSIS.get();
			for (Item part : bodyFirst ? List.of(body, chassis) : List.of(chassis, body)) {
				player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(part, 2));
				truck.getParts()[1].interact(player, InteractionHand.MAIN_HAND);
				truck.getParts()[2].interact(player, InteractionHand.MAIN_HAND);
				helper.assertTrue(player.getMainHandItem().getCount() == 1, part + " must be mounted exactly once");
			}
			helper.assertTrue(truck.hasBody() && truck.hasChassis(), "both parts must be mounted");
			CompoundTag saved = new CompoundTag();
			helper.assertTrue(truck.save(saved), "truck must be saved");
			TowTruckEntity loaded = new TowTruckEntity(ModEntities.TOW_TRUCK.get(), helper.getLevel());
			loaded.load(saved);
			helper.assertTrue(loaded.hasBody() && loaded.hasChassis(), "parts must survive saving");

			player.getInventory().clearContent();
			List<Item> order = List.of(body, chassis, ModItems.TRUCK_BOTTOM.get());
			for (int i = 0; i < order.size(); i++) {
				truck.getParts()[i].hurt(player.damageSources().playerAttack(player), 4);
				helper.assertTrue(dropsOf(helper).equals(List.of(order.get(i))), "hit " + i + " must drop " + order.get(i) + ", got " + dropsOf(helper));
				entities(helper, EntityType.ITEM).forEach(ItemEntity::discard);
			}
			helper.assertTrue(truck.isRemoved(), "truck must be gone");
			if (bodyFirst) {
				finish(helper, player);
			} else {
				player.server.getPlayerList().remove(player);
			}
		}
	}

	/** Колёса встают на ближайшие ступицы, на восьмом машина поднимается, удары снимают их по одному после кузова. */
	@GameTest(template = "empty")
	public static void truckWheelsGoOnChassis(GameTestHelper helper) {
		Item wheel = ModItems.TRUCK_WHEEL.get();
		ServerPlayer player = carPlayer(helper, new ItemStack(ModItems.TRUCK_BOTTOM.get()));
		placeCar(helper, player);
		TowTruckEntity truck = trucks(helper).get(0);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(wheel, 10));
		clickHub(truck, player, 0);
		helper.assertTrue(truck.wheelCount() == 0 && player.getMainHandItem().getCount() == 10, "wheel needs the chassis");
		for (Item part : List.of(ModItems.TRUCK_CHASSIS.get(), ModItems.TRUCK_BODY.get())) {
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(part));
			truck.getParts()[1].interact(player, InteractionHand.MAIN_HAND);
		}
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.WHEEL.get()));
		clickHub(truck, player, 0);
		helper.assertTrue(truck.wheelCount() == 0 && player.getMainHandItem().getCount() == 1, "car wheel must not fit");

		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(wheel, 10));
		int[] order = {5, 0, 7, 2, 1, 6, 3, 4};
		for (int i = 0; i < 7; i++) {
			clickHub(truck, player, order[i]);
			helper.assertTrue(truck.hasWheel(order[i]) && truck.wheelCount() == i + 1, "wheel must go on the nearest hub " + order[i]);
		}
		AABB lying = truck.getBoundingBox();
		// Кабина поднимется выше трёх блоков: камень над ней мешает.
		helper.setBlock(new BlockPos(5, 5, 4), Blocks.STONE);
		clickHub(truck, player, 0);
		helper.assertTrue(truck.wheelCount() == 7 && player.getMainHandItem().getCount() == 3, "low ceiling must stop the last wheel");
		helper.setBlock(new BlockPos(5, 5, 4), Blocks.AIR);
		// Клик по занятой ступице ставит колесо на оставшуюся свободную.
		clickHub(truck, player, 0);
		helper.assertTrue(truck.hasWheel(4) && truck.wheelCount() == 8 && player.getMainHandItem().getCount() == 2, "last wheel must take the free hub");
		helper.assertTrue(Math.abs(truck.getBoundingBox().getYsize() - lying.getYsize() - TowTruckEntity.WHEELS_LIFT) < 1.0E-4, "truck must rise on eight wheels");
		solidEverywhere(helper, player, truck);
		clickHub(truck, player, 0);
		helper.assertTrue(player.getMainHandItem().getCount() == 2, "ninth wheel must not be spent");

		CompoundTag saved = new CompoundTag();
		helper.assertTrue(truck.save(saved), "truck must be saved");
		TowTruckEntity loaded = new TowTruckEntity(ModEntities.TOW_TRUCK.get(), helper.getLevel());
		loaded.load(saved);
		helper.assertTrue(loaded.wheelCount() == 8 && loaded.getBoundingBox().equals(truck.getBoundingBox()), "wheels must survive saving");

		player.getInventory().clearContent();
		for (int hit = 0; hit < 11; hit++) {
			Item expected = hit == 0 ? ModItems.TRUCK_BODY.get() : hit <= 8 ? wheel : hit == 9 ? ModItems.TRUCK_CHASSIS.get() : ModItems.TRUCK_BOTTOM.get();
			truck.getParts()[hit % 4].hurt(player.damageSources().playerAttack(player), 4);
			helper.assertTrue(dropsOf(helper).equals(List.of(expected)), "hit " + hit + " must drop " + expected + ", got " + dropsOf(helper));
			entities(helper, EntityType.ITEM).forEach(ItemEntity::discard);
		}
		helper.assertTrue(truck.isRemoved(), "truck must be gone");
		finish(helper, player);
	}

	/** Стрела ставится на платформу кузова, в неё можно попасть прицелом, но не упереться, и снимается она первой. */
	@GameTest(template = "empty")
	public static void truckBoomGoesOnBody(GameTestHelper helper) {
		Item boom = ModItems.TRUCK_BOOM.get();
		ServerPlayer player = carPlayer(helper, new ItemStack(ModItems.TRUCK_BOTTOM.get()));
		placeCar(helper, player);
		TowTruckEntity truck = trucks(helper).get(0);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(boom, 2));
		truck.getParts()[1].interact(player, InteractionHand.MAIN_HAND);
		helper.assertTrue(!truck.hasBoom() && player.getMainHandItem().getCount() == 2, "boom needs the body");
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.TRUCK_BODY.get()));
		truck.getParts()[1].interact(player, InteractionHand.MAIN_HAND);
		AABB inside = AABB.ofSize(truck.position().add(-2, 2.5, 0), 0.2, 0.2, 0.2);
		helper.assertTrue(helper.getLevel().getEntities(player, inside, Entity::isPickable).isEmpty(), "nothing to click before the boom is mounted");

		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(boom, 2));
		helper.setBlock(new BlockPos(1, 5, 4), Blocks.STONE);
		truck.getParts()[1].interact(player, InteractionHand.MAIN_HAND);
		helper.assertTrue(!truck.hasBoom() && player.getMainHandItem().getCount() == 2, "low ceiling must stop the boom");
		helper.setBlock(new BlockPos(1, 5, 4), Blocks.AIR);
		truck.getParts()[1].interact(player, InteractionHand.MAIN_HAND);
		truck.getParts()[1].interact(player, InteractionHand.MAIN_HAND);
		helper.assertTrue(truck.hasBoom() && player.getMainHandItem().getCount() == 1, "boom must be mounted exactly once");
		helper.assertTrue(helper.getLevel().getEntities(player, inside, Entity::isPickable).equals(List.of(truck.getParts()[4])), "boom must be clickable");
		helper.assertTrue(helper.getLevel().noCollision(player, inside), "boom must not be solid");
		solidEverywhere(helper, player, truck);

		CompoundTag saved = new CompoundTag();
		helper.assertTrue(truck.save(saved), "truck must be saved");
		TowTruckEntity loaded = new TowTruckEntity(ModEntities.TOW_TRUCK.get(), helper.getLevel());
		loaded.load(saved);
		helper.assertTrue(loaded.hasBoom() && loaded.hasBody(), "boom must survive saving");

		player.getInventory().clearContent();
		for (Item expected : List.of(boom, ModItems.TRUCK_BODY.get(), ModItems.TRUCK_BOTTOM.get())) {
			truck.getParts()[truck.hasBoom() ? 4 : 0].hurt(player.damageSources().playerAttack(player), 4);
			helper.assertTrue(dropsOf(helper).equals(List.of(expected)), "must drop " + expected + ", got " + dropsOf(helper));
			entities(helper, EntityType.ITEM).forEach(ItemEntity::discard);
		}
		helper.assertTrue(truck.isRemoved(), "truck must be gone");
		finish(helper, player);
	}

	/** Кузов стоит без капота. Капот ставится отдельно, открывается кликом по носу, а не по кабине, сохраняется и снимается раньше кузова. */
	@GameTest(template = "empty")
	public static void truckHoodOpensByClick(GameTestHelper helper) {
		Item hood = ModItems.TRUCK_HOOD.get();
		ServerPlayer player = carPlayer(helper, new ItemStack(ModItems.TRUCK_BOTTOM.get()));
		placeCar(helper, player);
		TowTruckEntity truck = trucks(helper).get(0);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(hood, 2));
		clickTruck(truck, player, new Vec3(0, 0.3, 3));
		helper.assertTrue(!truck.hasHood(), "hood needs the body");
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.TRUCK_BODY.get()));
		clickTruck(truck, player, new Vec3(0, 0.3, 3));
		helper.assertTrue(truck.hasBody() && !truck.hasHood(), "body must come without the hood");
		clickTruck(truck, player, new Vec3(0, 1.7, 3));
		helper.assertTrue(!truck.isHoodOpen(), "missing hood must not open");
		for (Item wrong : List.of(ModItems.CAR_HOOD.get(), hood)) {
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(wrong, 2));
			clickTruck(truck, player, new Vec3(0, 1.7, 3));
			helper.assertTrue(truck.hasHood() == (wrong == hood) && player.getMainHandItem().getCount() == (wrong == hood ? 1 : 2) && !truck.isHoodOpen(), wrong + " is mounted wrongly");
		}

		// Деталь, которой ещё нет, ставится и кликом по капоту, не открывая его.
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.TRUCK_CHASSIS.get()));
		clickTruck(truck, player, new Vec3(0, 1.7, 3));
		helper.assertTrue(truck.hasChassis() && !truck.isHoodOpen(), "mounting must not open the hood");
		player.getInventory().clearContent();
		for (Vec3 cab : List.of(new Vec3(0, 2.5, 2), new Vec3(1.5, 1.5, 1), new Vec3(0, 1.4, -2))) {
			clickTruck(truck, player, cab);
			helper.assertTrue(!truck.isHoodOpen(), "click at " + cab + " must not open the hood");
		}
		// Через капот в лобовое окно: это кабина.
		clickTruck(truck, player, new Vec3(0, 1.6, 5.5), new Vec3(0, 2.6, 2));
		helper.assertTrue(!truck.isHoodOpen(), "click at the windshield must not open the hood");
		clickTruck(truck, player, new Vec3(1.5, 1, 3));
		helper.assertTrue(truck.isHoodOpen(), "click must open the hood");

		CompoundTag saved = new CompoundTag();
		helper.assertTrue(truck.save(saved), "truck must be saved");
		TowTruckEntity loaded = new TowTruckEntity(ModEntities.TOW_TRUCK.get(), helper.getLevel());
		loaded.load(saved);
		helper.assertTrue(loaded.hasHood() && loaded.isHoodOpen(), "open hood must survive saving");
		clickTruck(truck, player, new Vec3(0, 1, 3.99));
		helper.assertTrue(!truck.isHoodOpen() && truck.hasHood(), "second click must close the hood");

		for (Item expected : List.of(hood, ModItems.TRUCK_BODY.get(), ModItems.TRUCK_CHASSIS.get(), ModItems.TRUCK_BOTTOM.get())) {
			truck.getParts()[3].hurt(player.damageSources().playerAttack(player), 4);
			helper.assertTrue(dropsOf(helper).equals(List.of(expected)), "must drop " + expected + ", got " + dropsOf(helper));
			entities(helper, EntityType.ITEM).forEach(ItemEntity::discard);
		}
		finish(helper, player);
	}

	/** Двигатель ставится без капота или под открытый, закрытый сначала открывается. Сохраняется и снимается между капотом и кузовом. */
	@GameTest(template = "empty")
	public static void truckEngineGoesUnderHood(GameTestHelper helper) {
		Item engine = ModItems.TRUCK_ENGINE.get();
		Vec3 nose = new Vec3(0, 1.7, 3);
		for (boolean withHood : new boolean[] {false, true}) {
			ServerPlayer player = carPlayer(helper, new ItemStack(ModItems.TRUCK_BOTTOM.get()));
			placeCar(helper, player);
			TowTruckEntity truck = trucks(helper).get(0);
			for (Item part : withHood ? List.of(ModItems.TRUCK_BODY.get(), ModItems.TRUCK_HOOD.get()) : List.of(ModItems.TRUCK_BODY.get())) {
				player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(part));
				clickTruck(truck, player, new Vec3(0, 0.3, 3));
			}
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.ENGINE.get()));
			clickTruck(truck, player, new Vec3(0, 1.4, -2));
			helper.assertTrue(!truck.hasEngine() && player.getMainHandItem().getCount() == 1, "car engine must not fit");
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(engine, 3));
			if (withHood) {
				clickTruck(truck, player, new Vec3(0, 1.4, -2));
				helper.assertTrue(!truck.hasEngine() && !truck.isHoodOpen(), "closed hood must stop the engine");
				clickTruck(truck, player, nose);
				helper.assertTrue(!truck.hasEngine() && truck.isHoodOpen() && player.getMainHandItem().getCount() == 3, "first click must only open the hood");
			}
			clickTruck(truck, player, nose);
			helper.assertTrue(truck.hasEngine() && truck.isHoodOpen() == withHood && player.getMainHandItem().getCount() == 2, "engine must be mounted");
			clickTruck(truck, player, nose);
			helper.assertTrue(!truck.isHoodOpen() && player.getMainHandItem().getCount() == 2, "second engine must not be spent, the click closes the hood");

			CompoundTag saved = new CompoundTag();
			helper.assertTrue(truck.save(saved), "truck must be saved");
			TowTruckEntity loaded = new TowTruckEntity(ModEntities.TOW_TRUCK.get(), helper.getLevel());
			loaded.load(saved);
			helper.assertTrue(loaded.hasEngine(), "engine must survive saving");
			// Машина из версии без двигателя.
			saved.remove("Engine");
			loaded.load(saved);
			helper.assertTrue(!loaded.hasEngine() && loaded.hasBody() && loaded.hasHood() == withHood, "old trucks must keep their parts");

			player.getInventory().clearContent();
			List<Item> order = new ArrayList<>(List.of(engine, ModItems.TRUCK_BODY.get(), ModItems.TRUCK_BOTTOM.get()));
			if (withHood) {
				order.add(0, ModItems.TRUCK_HOOD.get());
			}
			for (Item expected : order) {
				truck.getParts()[3].hurt(player.damageSources().playerAttack(player), 4);
				helper.assertTrue(dropsOf(helper).equals(List.of(expected)), "must drop " + expected + ", got " + dropsOf(helper));
				entities(helper, EntityType.ITEM).forEach(ItemEntity::discard);
			}
			if (withHood) {
				finish(helper, player);
			} else {
				player.server.getPlayerList().remove(player);
			}
		}
	}

	/** Сиденья и руль от легковой ставятся до кузова и после него. Клик по кабине сажает, водитель слева. Снимаются они после кузова. */
	@GameTest(template = "empty")
	public static void truckSeatsAndSteeringWheel(GameTestHelper helper) {
		Item seat = ModItems.SEAT.get();
		Item wheel = ModItems.STEERING_WHEEL.get();
		Item body = ModItems.TRUCK_BODY.get();
		Vec3 leftDoor = new Vec3(1.4, 1.5, 1.3);
		Vec3 rightDoor = new Vec3(-1.4, 1.5, 1.3);
		for (boolean bodyFirst : new boolean[] {false, true}) {
			ServerPlayer player = carPlayer(helper, new ItemStack(ModItems.TRUCK_BOTTOM.get()));
			placeCar(helper, player);
			TowTruckEntity truck = trucks(helper).get(0);
			for (Item part : bodyFirst ? List.of(body, seat, wheel) : List.of(seat, wheel, body)) {
				player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(part, 4));
				if (part == seat) {
					clickTruck(truck, player, new Vec3(-3.2, 0, 1.3), new Vec3(-1.4, 0.2, 1.3));
					helper.assertTrue(truck.hasSeat(0) && !truck.hasSeat(1), "first seat must go to the clicked side");
				}
				clickTruck(truck, player, new Vec3(1.4, 0.2, 1.3));
				clickTruck(truck, player, new Vec3(1.4, 0.2, 1.3));
				helper.assertTrue(player.getMainHandItem().getCount() == (part == seat ? 2 : 3), part + " must be spent as needed, left " + player.getMainHandItem().getCount());
			}
			helper.assertTrue(truck.seatCount() == 2 && truck.hasSteeringWheel() && truck.hasBody(), "everything must be mounted");
			player.getInventory().clearContent();

			clickTruck(truck, player, new Vec3(1.4, 1.4, -2));
			helper.assertTrue(player.getVehicle() == null, "click at the platform must not seat");
			clickTruck(truck, player, new Vec3(1.4, 1, 3));
			helper.assertTrue(player.getVehicle() == null, "click at the nose must not seat");
			clickTruck(truck, player, leftDoor);
			helper.assertTrue(player.getVehicle() == truck && truck.seatOf(player) == TowTruckEntity.DRIVER_SEAT, "left door must lead to the driver seat");
			truck.positionRider(player);
			Vec3 place = player.getEyePosition().subtract(truck.position()).yRot(truck.getYRot() * Mth.DEG_TO_RAD);
			helper.assertTrue(place.distanceTo(new Vec3(0.6, TowTruckEntity.RIDER_EYES, 1.15)) < 1.0E-4, "driver must look through the windshield, eyes at " + place);
			ServerPlayer second = player(helper);
			clickTruck(truck, second, new Vec3(3.2, 0, 1.3), leftDoor);
			helper.assertTrue(second.getVehicle() == truck && truck.seatOf(second) == 0, "second player must take the other seat");
			ServerPlayer third = player(helper);
			clickTruck(truck, third, new Vec3(-3.2, 0, 1.3), rightDoor);
			helper.assertTrue(third.getVehicle() == null, "there are only two seats");

			CompoundTag saved = new CompoundTag();
			helper.assertTrue(truck.save(saved), "truck must be saved");
			TowTruckEntity loaded = new TowTruckEntity(ModEntities.TOW_TRUCK.get(), helper.getLevel());
			loaded.load(saved);
			helper.assertTrue(loaded.seatCount() == 2 && loaded.hasSteeringWheel() && saved.getUUID("Rider1").equals(player.getUUID()), "seats and riders must survive saving");

			player.stopRiding();
			Vec3 left = player.position().subtract(truck.position()).yRot(truck.getYRot() * Mth.DEG_TO_RAD);
			helper.assertTrue(left.x > 1.5 && left.x < 2.5 && Math.abs(left.z - 1.15) < 0.3 && Math.abs(left.y) < 0.01, "driver must leave at the left door, got " + left);
			for (Item expected : List.of(body, wheel, seat, seat, ModItems.TRUCK_BOTTOM.get())) {
				truck.getParts()[1].hurt(third.damageSources().playerAttack(third), 4);
				helper.assertTrue(dropsOf(helper).equals(List.of(expected)), "must drop " + expected + ", got " + dropsOf(helper));
				entities(helper, EntityType.ITEM).forEach(ItemEntity::discard);
			}
			helper.assertTrue(second.getVehicle() == null, "passenger must leave the removed seat");
			second.server.getPlayerList().remove(second);
			third.server.getPlayerList().remove(third);
			if (bodyFirst) {
				finish(helper, player);
			} else {
				player.server.getPlayerList().remove(player);
			}
		}
	}

	/** Собранный эвакуатор едет под любым углом вдвое медленнее легковой, тормозит, сдаёт назад и поворачивает. Без важной детали стоит. */
	@GameTest(template = "empty")
	public static void truckDrives(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		BlockPos middle = arenaFloor(helper).offset(0, 0, 300);
		arena(helper, middle, Blocks.STONE);
		for (String without : List.of("Engine", "SteeringWheel", "Wheels", "Fuel")) {
			TowTruckEntity truck = truckAt(helper, middle, 0, without);
			player.startRiding(truck, true);
			Vec3 start = truck.position();
			drive(truck, player, 1, 1, 40);
			helper.assertTrue(truck.position().equals(start) && truck.getYRot() == 0, "must not drive without " + without);
			leave(player);
		}
		for (float yaw : new float[] {0, -90, 37, 200}) {
			String where = ", yaw " + yaw;
			TowTruckEntity truck = truckAt(helper, middle, yaw, "");
			player.startRiding(truck, true);
			helper.assertTrue(truck.seatOf(player) == TowTruckEntity.DRIVER_SEAT, "driver must sit" + where);
			Vec3 start = truck.position();
			drive(truck, player, 0, 1, 20);
			helper.assertTrue(truck.position().equals(start) && truck.getYRot() == yaw, "must not turn in place" + where);
			drive(truck, player, 0, 0, 10);
			drive(truck, player, 1, 0, 40);
			Vec3 path = truck.position().subtract(start).yRot(yaw * Mth.DEG_TO_RAD);
			helper.assertTrue(path.z > 11 && Math.abs(path.x) < 0.01 && Math.abs(path.y) < 1.0E-4, "must drive straight ahead, got " + path + where);
			helper.assertTrue(Math.abs(truck.getSpeed() - CAR_SPEED_LIMIT / 2) < 0.001, "must be half as fast as the car, got " + truck.getSpeed() + where);
			helper.assertTrue(Math.abs(truck.getFuel() - DrivableEntity.TANK + path.z) < 0.05, "fuel must be spent by distance, left " + truck.getFuel() + where);
			helper.assertTrue(Math.abs(player.getEyeY() - truck.getY() - TowTruckEntity.RIDER_EYES - TowTruckEntity.WHEELS_LIFT) < 1.0E-4 && player.position().distanceTo(truck.position()) < 2, "driver must move with the truck" + where);
			for (var part : truck.getParts()) {
				helper.assertTrue(part.position().distanceTo(truck.position()) < 5, "parts must move with the truck" + where);
			}
			drive(truck, player, -1, 0, 9);
			helper.assertTrue(Math.abs(truck.getSpeed()) < 0.05, "must brake, got " + truck.getSpeed() + where);
			Vec3 stop = truck.position();
			drive(truck, player, -1, 0, 30);
			helper.assertTrue(truck.position().subtract(stop).yRot(yaw * Mth.DEG_TO_RAD).z < -2 && truck.getSpeed() >= -0.1251, "must drive back slowly, got " + truck.getSpeed() + where);
			leave(player);
			for (int side : new int[] {1, -1}) {
				truck = truckAt(helper, middle, yaw, "");
				player.startRiding(truck, true);
				drive(truck, player, 1, side, 30);
				float turn = Mth.wrapDegrees(truck.getYRot() - yaw);
				helper.assertTrue(turn * side < -15, "A must turn left and D right, got " + turn + where);
				double speed = truck.getSpeed();
				leave(player);
				Vec3 left = truck.position();
				drive(truck, player, 1, 0, 20);
				helper.assertTrue(speed > 0.3 && truck.getSpeed() == 0 && truck.position().distanceTo(left) < 1, "truck without a driver must stop" + where);
			}
		}
		// Ведро топлива, как у легковой: без двигателя не заливается, пятое не помещается.
		TowTruckEntity truck = truckAt(helper, middle, 0, "Engine");
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.FUEL_BUCKET.get()));
		truck.interactAt(player, Vec3.ZERO, InteractionHand.MAIN_HAND);
		helper.assertTrue(player.getMainHandItem().is(ModItems.FUEL_BUCKET.get()), "fuel needs the engine");
		truck = truckAt(helper, middle, 0, "Fuel");
		for (int bucket = 1; bucket <= 5; bucket++) {
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.FUEL_BUCKET.get()));
			truck.interactAt(player, Vec3.ZERO, InteractionHand.MAIN_HAND);
			helper.assertTrue(player.getMainHandItem().is(bucket <= 4 ? Items.BUCKET : ModItems.FUEL_BUCKET.get()) && truck.getFuel() == Math.min(bucket, 4) * DrivableEntity.FUEL_BUCKET, "bucket " + bucket + " is poured wrongly, fuel " + truck.getFuel());
		}
		arena(helper, middle, Blocks.AIR);
		finish(helper, player);
	}

	/** Эвакуатор заезжает на блок, останавливается у стены и перед низкой балкой, отталкивает моба и при случайной езде не попадает в блоки. */
	@GameTest(template = "empty", timeoutTicks = 1200)
	public static void truckMeetsObstacles(GameTestHelper helper) {
		BlockPos middle = arenaFloor(helper).offset(0, 0, 450);
		for (int x = -32; x <= 32; x += 16) {
			for (int z = -32; z <= 32; z += 16) {
				helper.getLevel().setChunkForced(middle.getX() + x >> 4, middle.getZ() + z >> 4, true);
			}
		}
		helper.startSequence()
				.thenWaitUntil(() -> helper.assertTrue(helper.getLevel().isPositionEntityTicking(middle.offset(0, 0, -16)) && helper.getLevel().isPositionEntityTicking(middle), "arena is not loaded"))
				.thenExecute(() -> truckAmongObstacles(helper, middle));
	}

	private static void truckAmongObstacles(GameTestHelper helper, BlockPos middle) {
		ServerPlayer player = player(helper);
		arena(helper, middle, Blocks.STONE);
		var level = helper.getLevel();
		// Ступенька, стена и балка на высоте трёх блоков: под неё не проходит кабина.
		for (String kind : List.of("step", "wall", "beam")) {
			for (int x = -4; x <= 4; x++) {
				for (int y = 1; y <= 3; y++) {
					for (int z = 7; z <= 9; z++) {
						boolean solid = kind.equals("step") ? y == 1 : kind.equals("wall") ? y <= 2 : y == 3;
						level.setBlockAndUpdate(middle.offset(x, y, z), (solid ? Blocks.STONE : Blocks.AIR).defaultBlockState());
					}
				}
			}
			TowTruckEntity truck = truckAt(helper, middle.offset(0, 0, -6), 0, "");
			player.startRiding(truck, true);
			double ground = truck.getY();
			if (kind.equals("step")) {
				drive(truck, player, 1, 0, 45);
				helper.assertTrue(Math.abs(truck.getY() - ground - 1) < 1.0E-4, "must climb one block, got " + (truck.getY() - ground));
			} else {
				drive(truck, player, 1, 0, 60);
				double nose = truck.getZ() + TowTruckEntity.LENGTH / 2 - middle.getZ();
				helper.assertTrue(truck.getY() == ground && nose > 6.8 && nose < 7.1 && truck.getSpeed() == 0, kind + " must stop the truck, nose at " + nose);
				drive(truck, player, -1, 0, 30);
				helper.assertTrue(truck.getZ() + TowTruckEntity.LENGTH / 2 - middle.getZ() < nose - 1, "must back off from the " + kind);
			}
			leave(player);
		}
		for (BlockPos pos : BlockPos.betweenClosed(middle.offset(-4, 1, 7), middle.offset(4, 3, 9))) {
			level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
		}

		TowTruckEntity ram = truckAt(helper, middle, 180, "");
		var pig = EntityType.PIG.create(level);
		pig.setPos(ram.position().add(0, 0, -7));
		level.addFreshEntity(pig);
		player.startRiding(ram, true);
		float health = pig.getHealth();
		boolean pushed = false;
		for (int tick = 0; tick < 30; tick++) {
			drive(ram, player, 1, 0, 1);
			pushed |= pig.getDeltaMovement().z < -0.2;
			pig.tick();
		}
		helper.assertTrue(pushed && pig.getHealth() == health && pig.isAlive(), "pig must be pushed and not hurt");
		pig.discard();
		leave(player);

		RandomSource random = RandomSource.create(11);
		for (int pillar = 0; pillar < 14; pillar++) {
			BlockPos pos = middle.offset(random.nextInt(37) - 18, 1, random.nextInt(37) - 18);
			if (pos.distSqr(middle) > 50) {
				level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
				if (random.nextBoolean()) {
					level.setBlockAndUpdate(pos.above(), Blocks.STONE.defaultBlockState());
				}
			}
		}
		TowTruckEntity truck = truckAt(helper, middle, 0, "");
		player.startRiding(truck, true);
		double way = 0;
		float gas = 1;
		float wheel = 0;
		for (int tick = 0; tick < 4000; tick++) {
			if (tick % 25 == 0) {
				gas = random.nextInt(3) == 0 ? -1 : 1;
				wheel = random.nextInt(3) - 1;
			}
			Vec3 before = truck.position();
			drive(truck, player, gas, wheel, 1);
			way += truck.position().distanceTo(before);
			helper.assertTrue(truck.isClearOfBlocks(), "truck is inside a block on tick " + tick + " at " + truck.position().subtract(Vec3.atLowerCornerOf(middle)) + ", yaw " + truck.getYRot());
			helper.assertTrue(truck.getY() > middle.getY() + 0.99 && Math.abs(truck.getX() - middle.getX()) < 21 && Math.abs(truck.getZ() - middle.getZ()) < 21, "truck must stay in the arena");
		}
		LogUtils.getLogger().info("CW random truck driving: {} blocks", way);
		helper.assertTrue(way > 100, "truck must really drive, got " + way);
		leave(player);
		arena(helper, middle, Blocks.AIR);
		finish(helper, player);
	}

	/** Стёкла от легковой ставятся только на кузов: лобовое и по одному в дверь. Они сохраняются, не мешают садиться и снимаются перед кузовом. */
	@GameTest(template = "empty")
	public static void truckWindows(GameTestHelper helper) {
		Item windshield = ModItems.WINDSHIELD.get();
		Item side = ModItems.FRONT_SIDE_WINDOW.get();
		Vec3 left = new Vec3(3.2, 0, 1.5);
		Vec3 right = new Vec3(-3.2, 0, 1.5);
		ServerPlayer player = carPlayer(helper, new ItemStack(ModItems.TRUCK_BOTTOM.get()));
		placeCar(helper, player);
		TowTruckEntity truck = trucks(helper).get(0);
		for (Item glass : List.of(windshield, side)) {
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(glass));
			clickTruck(truck, player, left, new Vec3(1.4, 0.2, 1.5));
			helper.assertTrue(player.getMainHandItem().getCount() == 1, "glass needs the body");
		}
		for (Item part : List.of(ModItems.TRUCK_BODY.get(), ModItems.SEAT.get())) {
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(part));
			clickTruck(truck, player, left, new Vec3(1.4, 0.2, 1.5));
		}
		for (Item other : List.of(ModItems.REAR_SIDE_WINDOW.get(), ModItems.REAR_WINDOW.get())) {
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(other));
			clickTruck(truck, player, left, new Vec3(1.4, 2, 1.5));
			helper.assertTrue(player.getMainHandItem().getCount() == 1 && player.getVehicle() == null, other + " does not fit the truck");
		}
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(side, 3));
		clickTruck(truck, player, right, new Vec3(-1.4, 2, 1.5));
		helper.assertTrue(truck.hasSideWindow(0) && !truck.hasSideWindow(1), "glass must go to the clicked door");
		clickTruck(truck, player, left, new Vec3(1.4, 2, 1.5));
		clickTruck(truck, player, left, new Vec3(1.4, 2, 1.5));
		helper.assertTrue(truck.sideWindowCount() == 2 && player.getMainHandItem().getCount() == 1, "there are two doors");
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(windshield, 2));
		clickTruck(truck, player, left, new Vec3(1.4, 2, 1.5));
		clickTruck(truck, player, left, new Vec3(1.4, 2, 1.5));
		helper.assertTrue(truck.hasWindshield() && player.getMainHandItem().getCount() == 1 && player.getVehicle() == null, "there is one windshield");

		CompoundTag saved = new CompoundTag();
		helper.assertTrue(truck.save(saved), "truck must be saved");
		TowTruckEntity loaded = new TowTruckEntity(ModEntities.TOW_TRUCK.get(), helper.getLevel());
		loaded.load(saved);
		helper.assertTrue(loaded.hasWindshield() && loaded.sideWindowCount() == 2, "glass must survive saving");

		player.getInventory().clearContent();
		clickTruck(truck, player, left, new Vec3(1.4, 2, 1.5));
		helper.assertTrue(player.getVehicle() == truck, "glass must not stop the driver");
		leave(player);
		for (Item expected : List.of(windshield, side, side, ModItems.TRUCK_BODY.get())) {
			truck.getParts()[1].hurt(player.damageSources().playerAttack(player), 4);
			helper.assertTrue(dropsOf(helper).equals(List.of(expected)), "must drop " + expected + ", got " + dropsOf(helper));
			entities(helper, EntityType.ITEM).forEach(ItemEntity::discard);
		}
		finish(helper, player);
	}

	/** Кнопки двигают крюк, клик по дну цепляет машину любым концом, она едет следом, переживает сохранение и отцепляется. */
	@GameTest(template = "empty", timeoutTicks = 1200)
	public static void truckTowsCar(GameTestHelper helper) {
		BlockPos middle = arenaFloor(helper).offset(0, 0, 600);
		for (int x = -32; x <= 32; x += 16) {
			for (int z = -32; z <= 32; z += 16) {
				helper.getLevel().setChunkForced(middle.getX() + x >> 4, middle.getZ() + z >> 4, true);
			}
		}
		helper.startSequence()
				.thenWaitUntil(() -> helper.assertTrue(List.of(-20, 0, 20).stream().allMatch(x -> List.of(-20, 0, 20).stream().allMatch(z -> helper.getLevel().isPositionEntityTicking(middle.offset(x, 0, z)))), "arena is not loaded"))
				.thenExecute(() -> towInArena(helper, middle));
	}

	private static void towInArena(GameTestHelper helper, BlockPos middle) {
		ServerPlayer player = player(helper);
		var level = helper.getLevel();
		arena(helper, middle, Blocks.STONE);
		for (float yaw : new float[] {0, 37, -90}) {
			for (int end : new int[] {1, -1}) {
				String where = ", yaw " + yaw + ", end " + end;
				// С дальнего края площадки: до стены должно хватить места и на поворот.
				TowTruckEntity truck = truckAt(helper, middle.offset(BlockPos.containing(new Vec3(0, 0, -9).yRot(-yaw * Mth.DEG_TO_RAD))), yaw, "");
				level.addFreshEntity(truck);
				CarEntity car = carBehind(helper, middle, truck, end, end > 0 ? 15 : 0);

				clickCarBottom(car, player);
				helper.assertTrue(!truck.isTowing(car), "raised hook must not reach the car" + where);
				leave(player);
				press(truck, player, false);
				helper.assertTrue(truck.getHook(1) == 0, "hook must move smoothly" + where);
				tow(truck, car, player, 0, 0, 20);
				helper.assertTrue(truck.getHook(1) > 0.4 && truck.getHook(1) < 0.6, "hook must be halfway, got " + truck.getHook(1) + where);
				tow(truck, car, player, 0, 0, 25);
				helper.assertTrue(truck.getHook(1) == 1, "hook must be down" + where);
				clickCarBottom(car, player);
				helper.assertTrue(truck.isTowing(car) && player.getVehicle() == null, "click must hook the car and not seat" + where);
				press(truck, player, true);
				tow(truck, car, player, 0, 0, 25);
				helper.assertTrue(Math.abs(truck.getHook(1) - 0.81) < 0.001, "hook must hold the car, got " + truck.getHook(1) + where);

				player.startRiding(truck, true);
				Vec3 start = car.position();
				tow(truck, car, player, 1, 0, 35);
				Vec3 path = car.position().subtract(start).yRot(yaw * Mth.DEG_TO_RAD);
				helper.assertTrue(path.z > 8 && Math.abs(path.x) < 0.05 && Math.abs(path.y) < 1.0E-4, "car must follow straight, got " + path + where);
				helper.assertTrue(Math.abs(truck.getSpeed() - CAR_SPEED_LIMIT / 2) < 0.001, "car must not slow the truck down" + where);
				helper.assertTrue(hitchGap(truck, car, end) < 0.05, "car must stay on the hook, gap " + hitchGap(truck, car, end) + where);
				float before = car.getYRot();
				tow(truck, car, player, -1, 0, 12);
				tow(truck, car, player, 1, 1, 50);
				helper.assertTrue(truck.isTowing(car) && Math.abs(Mth.wrapDegrees(car.getYRot() - before)) > 15, "car must turn after the truck, turned " + Mth.wrapDegrees(car.getYRot() - before) + ", truck " + Mth.wrapDegrees(truck.getYRot() - yaw) + " at " + truck.position().subtract(Vec3.atLowerCornerOf(middle)) + where);
				helper.assertTrue(hitchGap(truck, car, end) < 0.3, "car must stay on the hook in a turn, gap " + hitchGap(truck, car, end) + where);
				leave(player);

				CompoundTag saved = new CompoundTag();
				helper.assertTrue(truck.save(saved), "truck must be saved");
				truck.discard();
				TowTruckEntity loaded = new TowTruckEntity(ModEntities.TOW_TRUCK.get(), level);
				loaded.load(saved);
				level.addFreshEntity(loaded);
				tow(loaded, car, player, 0, 0, 3);
				helper.assertTrue(loaded.isTowing(car) && hitchGap(loaded, car, end) < 0.3, "car must stay hooked after loading" + where);

				if (end > 0) {
					clickCarBottom(car, player);
				} else {
					// Удар по стреле снимает её, вместе с ней пропадает и крюк.
					loaded.getParts()[1].hurt(player.damageSources().playerAttack(player), 4);
					helper.assertTrue(!loaded.hasBoom(), "boom must come off first" + where);
				}
				helper.assertTrue(!loaded.isTowing(car) && player.getVehicle() == null, "car must be unhooked, towing " + loaded.isTowing(car) + ", rides " + player.getVehicle() + ", truck found " + level.getEntitiesOfClass(TowTruckEntity.class, car.getBoundingBox().inflate(10)) + ", car " + car.position().subtract(Vec3.atLowerCornerOf(middle)) + " turned " + car.getYRot() + where);
				Vec3 parked = car.position();
				player.startRiding(loaded, true);
				tow(loaded, car, player, 1, 0, 10);
				helper.assertTrue(car.position().distanceTo(parked) < 0.01, "unhooked car must stay" + where);
				leave(player);
				loaded.discard();
				car.discard();
			}
		}

		// Между машинами выросла стена: цепь отцепляется, а машина не проходит сквозь блоки.
		TowTruckEntity truck = truckAt(helper, middle, 0, "");
		level.addFreshEntity(truck);
		CarEntity car = carBehind(helper, middle, truck, 1, 15);
		press(truck, player, false);
		tow(truck, car, player, 0, 0, 45);
		clickCarBottom(car, player);
		tow(truck, car, player, 0, 0, 20);
		helper.assertTrue(truck.isTowing(car), "car must be hooked before the wall");
		truck.setPos(truck.position().add(0, 0, 5));
		BlockPos wall = BlockPos.containing(car.position().add(0, 0, 3.6));
		for (BlockPos pos : BlockPos.betweenClosed(wall.offset(-3, 0, 0), wall.offset(3, 2, 0))) {
			level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
		}
		player.startRiding(truck, true);
		tow(truck, car, player, 1, 0, 10);
		helper.assertTrue(!truck.isTowing(car) && car.isClearOfBlocks() && car.getZ() + 1.95 <= wall.getZ() + 0.001, "stuck car must be unhooked before the wall");
		leave(player);
		truck.discard();
		car.discard();
		for (BlockPos pos : BlockPos.betweenClosed(wall.offset(-3, 0, 0), wall.offset(3, 2, 0))) {
			level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
		}

		RandomSource random = RandomSource.create(5);
		for (int pillar = 0; pillar < 10; pillar++) {
			BlockPos pos = middle.offset(random.nextInt(37) - 18, 1, random.nextInt(37) - 18);
			if (Math.abs(pos.getX() - middle.getX()) > 4) {
				level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
				if (random.nextBoolean()) {
					level.setBlockAndUpdate(pos.above(), Blocks.STONE.defaultBlockState());
				}
			}
		}
		double way = 0;
		int lost = 0;
		for (int ride = 0; ride < 6; ride++) {
			truck = truckAt(helper, middle, 0, "");
			level.addFreshEntity(truck);
			car = carBehind(helper, middle, truck, ride % 2 == 0 ? 1 : -1, 15);
			press(truck, player, false);
			tow(truck, car, player, 0, 0, 45);
			clickCarBottom(car, player);
			player.startRiding(truck, true);
			float gas = 1;
			float wheel = 0;
			for (int tick = 0; tick < 500; tick++) {
				if (tick % 25 == 0) {
					gas = random.nextInt(3) == 0 ? -1 : 1;
					wheel = random.nextInt(3) - 1;
				}
				Vec3 before = car.position();
				tow(truck, car, player, gas, wheel, 1);
				way += car.position().distanceTo(before);
				helper.assertTrue(truck.isClearOfBlocks() && car.isClearOfBlocks(), "must not enter blocks, ride " + ride + ", tick " + tick);
				helper.assertTrue(car.getY() > middle.getY() + 0.99 && car.position().distanceTo(before) < 2, "car must not fall or jump, ride " + ride + ", tick " + tick);
			}
			lost += truck.isTowing(car) ? 0 : 1;
			leave(player);
			truck.discard();
			car.discard();
		}
		LogUtils.getLogger().info("CW random towing: {} blocks, chain lost {} of 6", way, lost);
		helper.assertTrue(way > 60, "car must really be towed, got " + way);
		arena(helper, middle, Blocks.AIR);
		finish(helper, player);
	}

	/** Машина позади эвакуатора, к крюку передом (1) или задом (-1). Добавлена в мир: крюк ищет её там. */
	private static CarEntity carBehind(GameTestHelper helper, BlockPos middle, TowTruckEntity truck, int end, int wheels) {
		CarEntity car = carAt(helper, middle, truck.getYRot() + (end > 0 ? 0 : 180), "");
		CompoundTag tag = new CompoundTag();
		car.saveWithoutId(tag);
		tag.putByte("Wheels", (byte) wheels);
		car.load(tag);
		car.setPos(truck.position().add(new Vec3(0, 0, -7.2).yRot(-truck.getYRot() * Mth.DEG_TO_RAD)));
		helper.getLevel().addFreshEntity(car);
		return car;
	}

	/** Расстояние от опущенного крюка до зацепленного конца машины. */
	private static double hitchGap(TowTruckEntity truck, CarEntity car, int end) {
		Vec3 hook = truck.position().add(new Vec3(0, 0, TowTruckEntity.HOOK_Z).yRot(-truck.getYRot() * Mth.DEG_TO_RAD));
		return car.position().add(new Vec3(0, 0, 2 * end).yRot(-car.getYRot() * Mth.DEG_TO_RAD)).subtract(hook).horizontalDistance();
	}

	private static void clickCarBottom(CarEntity car, ServerPlayer player) {
		player.getInventory().clearContent();
		clickCar(car, player, new Vec3(3, 0, 0), new Vec3(0.9, 0.2, 0));
	}

	private static void press(TowTruckEntity truck, ServerPlayer player, boolean up) {
		player.getInventory().clearContent();
		float z = up ? TowTruckEntity.BUTTON_UP_Z : TowTruckEntity.BUTTON_DOWN_Z;
		clickTruck(truck, player, new Vec3(3.2, 0, z), new Vec3(1.5, TowTruckEntity.BUTTONS_Y + TowTruckEntity.WHEELS_LIFT, z));
	}

	private static void tow(TowTruckEntity truck, CarEntity car, ServerPlayer player, float gas, float wheel, int ticks) {
		for (int tick = 0; tick < ticks; tick++) {
			drive(truck, player, gas, wheel, 1);
			car.tick();
		}
	}

	/** Собранный эвакуатор без одной детали. В мир не добавлен: тест сам двигает его. */
	private static TowTruckEntity truckAt(GameTestHelper helper, BlockPos floor, float yaw, String without) {
		TowTruckEntity truck = new TowTruckEntity(ModEntities.TOW_TRUCK.get(), helper.getLevel());
		CompoundTag parts = new CompoundTag();
		for (String part : List.of("Body", "Chassis", "Engine", "SteeringWheel", "Hood", "Boom")) {
			parts.putBoolean(part, !part.equals(without));
		}
		parts.putFloat("Fuel", without.equals("Fuel") ? 0 : DrivableEntity.TANK);
		parts.putInt("Wheels", without.equals("Wheels") ? 127 : 255);
		parts.putByte("Seats", (byte) 3);
		CompoundTag tag = new CompoundTag();
		truck.saveWithoutId(tag);
		truck.load(tag.merge(parts));
		truck.setPos(floor.getX() + 0.5, floor.getY() + 1, floor.getZ() + 0.5);
		truck.setYRot(yaw);
		truck.tick();
		return truck;
	}

	/** Клик в точку машины: вбок, вверх и вдоль от её середины, перед в сторону плюса. Порядок вызовов тот же, что в игре. */
	private static void clickTruck(TowTruckEntity truck, ServerPlayer player, Vec3 point) {
		clickTruck(truck, player, new Vec3(3.2, 0, point.z), point);
	}

	/** То же, но видно, откуда кликает игрок. Взгляд попадает в ближайшую часть, как в игре. */
	private static void clickTruck(TowTruckEntity truck, ServerPlayer player, Vec3 stand, Vec3 point) {
		float back = -truck.getYRot() * Mth.DEG_TO_RAD;
		player.setPos(truck.position().add(stand.yRot(back)));
		Vec3 eye = player.getEyePosition();
		Vec3 end = eye.add(truck.position().add(point.yRot(back)).subtract(eye).normalize().scale(10));
		var part = Arrays.stream(truck.getParts()).filter(Entity::isPickable).filter(candidate -> candidate.getBoundingBox().clip(eye, end).isPresent())
				.min(Comparator.comparingDouble(candidate -> candidate.getBoundingBox().clip(eye, end).orElseThrow().distanceTo(eye))).orElseThrow();
		Vec3 hit = part.getBoundingBox().clip(eye, end).orElseThrow().subtract(part.position());
		if (!part.interactAt(player, hit, InteractionHand.MAIN_HAND).consumesAction()) {
			part.interact(player, InteractionHand.MAIN_HAND);
		}
	}

	/** Клик по машине рядом со ступицей, через часть, которая там находится. */
	private static void clickHub(TowTruckEntity truck, ServerPlayer player, int wheel) {
		Vec3 hub = truck.position().add(new Vec3(TowTruckEntity.wheelX(wheel), 0.2, TowTruckEntity.wheelZ(wheel)).yRot(-truck.getYRot() * Mth.DEG_TO_RAD));
		for (var part : truck.getParts()) {
			if (part.getBoundingBox().contains(hub)) {
				part.interactAt(player, hub.subtract(part.position()), InteractionHand.MAIN_HAND);
				return;
			}
		}
		throw new IllegalStateException("no part at hub " + wheel);
	}

	private static List<TowTruckEntity> trucks(GameTestHelper helper) {
		// Поиск по типу вернул бы и части машины: тип у них тот же.
		return helper.getLevel().getEntitiesOfClass(TowTruckEntity.class, new AABB(helper.absoluteVec(Vec3.ZERO), helper.absoluteVec(new Vec3(8, 8, 8))));
	}

	@GameTest(template = "empty")
	public static void windowClosesWithoutBlock(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		CarWorkbenchMenu menu = open(helper, player);
		helper.assertTrue(menu.stillValid(player), "window must be valid next to the block");
		player.moveTo(player.getX() + 20, player.getY(), player.getZ());
		helper.assertFalse(menu.stillValid(player), "window must close far away");
		player.moveTo(player.getX() - 20, player.getY(), player.getZ());
		helper.setBlock(WORKBENCH, Blocks.AIR);
		helper.assertFalse(menu.stillValid(player), "window must close when the block is gone");
		finish(helper, player);
	}

	/** Случайные клики всех видов не должны менять общее число предметов. */
	@GameTest(template = "empty")
	public static void randomClicksKeepItems(GameTestHelper helper) {
		randomClicksKeepItems(helper, ModBlocks.CAR_WORKBENCH.get());
	}

	@GameTest(template = "empty")
	public static void randomClicksKeepItemsInLargeWorkbench(GameTestHelper helper) {
		randomClicksKeepItems(helper, ModBlocks.LARGE_CAR_WORKBENCH.get());
	}

	private static void randomClicksKeepItems(GameTestHelper helper, Block block) {
		RandomSource random = RandomSource.create(20261228L);
		ItemStack[] samples = {new ItemStack(Items.IRON_INGOT, 64), new ItemStack(Items.DIRT, 33), new ItemStack(Items.ENDER_PEARL, 16),
				new ItemStack(Items.IRON_SWORD), new ItemStack(Items.WATER_BUCKET), new ItemStack(Items.IRON_INGOT, 5)};
		ServerPlayer player = player(helper);

		for (int round = 0; round < 60; round++) {
			player.getInventory().clearContent();
			for (int slot = 0; slot < 36; slot++) {
				// Четверть раундов начинается с полным инвентарём.
				if (round % 4 == 0 || random.nextInt(3) == 0) {
					player.getInventory().setItem(slot, samples[random.nextInt(samples.length)].copy());
				}
			}
			Map<Item, Integer> before = ironPartsAsIron(contents(player, null));
			CarWorkbenchMenu menu = open(helper, player, block);

			for (int click = 0; click < 300; click++) {
				randomClick(menu, player, random);
				Map<Item, Integer> now = ironPartsAsIron(contents(player, menu));
				helper.assertTrue(now.equals(before), "round " + round + " click " + click + ": " + before + " became " + now);
			}
			player.closeContainer();
			Map<Item, Integer> after = ironPartsAsIron(everything(player, null));
			helper.assertTrue(after.equals(before), "round " + round + " after closing: " + before + " became " + after);
			drops(player).forEach(ItemEntity::discard);
		}
		finish(helper, player);
	}

	private static void randomClick(CarWorkbenchMenu menu, ServerPlayer player, RandomSource random) {
		int slots = menu.layout().hotbarEnd();
		int slot = random.nextInt(slots);
		switch (random.nextInt(6)) {
			case 0, 1 -> menu.clicked(slot, random.nextInt(2), ClickType.PICKUP, player);
			case 2 -> menu.clicked(slot, 0, ClickType.QUICK_MOVE, player);
			case 3 -> menu.clicked(slot, random.nextInt(9), ClickType.SWAP, player);
			case 4 -> menu.clicked(slot, 0, ClickType.PICKUP_ALL, player);
			default -> {
				// Протягивание стопки по нескольким ячейкам: начало, ячейки, конец.
				int button = random.nextInt(2);
				menu.clicked(-999, AbstractContainerMenu.getQuickcraftMask(0, button), ClickType.QUICK_CRAFT, player);
				for (int i = 0; i < 5; i++) {
					menu.clicked(random.nextInt(slots), AbstractContainerMenu.getQuickcraftMask(1, button), ClickType.QUICK_CRAFT, player);
				}
				menu.clicked(-999, AbstractContainerMenu.getQuickcraftMask(2, button), ClickType.QUICK_CRAFT, player);
			}
		}
	}

	@GameTest(template = "empty")
	public static void wheelAnywhereInGrid(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		CarWorkbenchMenu menu = open(helper, player);
		int positions = 0;
		for (int left = 0; left <= 9; left++) {
			for (int top = 0; top <= 1; top++) {
				clearGrid(menu);
				placeWheel(menu, left, top, 1);
				helper.assertTrue(result(menu).is(ModItems.WHEEL.get()) && result(menu).getCount() == 1, "wheel must work at " + left + "," + top);
				positions++;
				for (int cell = 0; cell < 48; cell++) {
					Slot slot = menu.getSlot(CarWorkbenchMenu.GRID_START + cell);
					ItemStack old = slot.getItem().copy();
					// Лишний предмет в пустой ячейке или недостающий в занятой.
					slot.set(old.isEmpty() ? new ItemStack(Items.BLACK_WOOL) : ItemStack.EMPTY);
					helper.assertTrue(result(menu).isEmpty(), "changed cell " + cell + " must cancel the result at " + left + "," + top);
					slot.set(old);
					helper.assertTrue(!result(menu).isEmpty(), "result must come back");
				}
			}
		}
		helper.assertTrue(positions == 20, "all 20 positions must be checked");

		// Шерсть другого цвета и прежний рецепт (8 ламинарий вокруг железа) не подходят.
		clearGrid(menu);
		placeWheel(menu, 0, 0, 1);
		menu.getSlot(CarWorkbenchMenu.GRID_START + 1).set(new ItemStack(Items.WHITE_WOOL));
		helper.assertTrue(result(menu).isEmpty(), "white wool must give nothing");
		for (int cell = 0; cell < 9; cell++) {
			menu.getSlot(CarWorkbenchMenu.GRID_START + cell % 3 + cell / 3 * 12).set(new ItemStack(cell == 4 ? Items.IRON_INGOT : Items.DRIED_KELP));
		}
		helper.assertTrue(gridCount(menu) == 9 && result(menu).isEmpty(), "old kelp recipe must give nothing");
		clearGrid(menu);
		finish(helper, player);
	}

	@GameTest(template = "empty")
	public static void takingResultSpendsIngredients(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		CarWorkbenchMenu menu = open(helper, player);
		placeWheel(menu, 9, 1, 3);
		menu.clicked(CarWorkbenchMenu.RESULT_SLOT, 0, ClickType.PICKUP, player);
		helper.assertTrue(menu.getCarried().is(ModItems.WHEEL.get()) && gridCount(menu) == 10, "one click must take one wheel and one item from each cell");
		helper.assertTrue(result(menu).is(ModItems.WHEEL.get()), "next wheel must be offered");
		menu.clicked(CarWorkbenchMenu.RESULT_SLOT, 0, ClickType.QUICK_MOVE, player);
		helper.assertTrue(gridCount(menu) == 0 && result(menu).isEmpty() && player.getInventory().countItem(ModItems.WHEEL.get()) == 2, "shift-click must craft all the rest");
		menu.clicked(CarWorkbenchMenu.RESULT_SLOT, 0, ClickType.PICKUP, player);
		helper.assertTrue(menu.getCarried().getCount() == 1, "empty result must give nothing");

		// Инвентарь полон: Shift-клик ничего не тратит.
		menu.setCarried(ItemStack.EMPTY);
		fill(menu, CarWorkbenchMenu.GRID_END, CarWorkbenchMenu.HOTBAR_END, new ItemStack(Items.DIRT, 64));
		placeWheel(menu, 0, 0, 2);
		menu.clicked(CarWorkbenchMenu.RESULT_SLOT, 0, ClickType.QUICK_MOVE, player);
		helper.assertTrue(gridCount(menu) == 10 && dropped(player) == 0, "full inventory must block shift-click");
		clearGrid(menu);
		finish(helper, player);
	}

	/** Тестовый рецепт: ведро воды + пробел + камень = 4 комка глины. */
	@GameTest(template = "empty")
	public static void bucketComesBack(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		CarWorkbenchMenu menu = open(helper, player);
		menu.getSlot(CarWorkbenchMenu.GRID_START + 5).set(new ItemStack(Items.WATER_BUCKET));
		menu.getSlot(CarWorkbenchMenu.GRID_START + 7).set(new ItemStack(Items.STONE, 2));
		helper.assertTrue(result(menu).is(Items.CLAY_BALL) && result(menu).getCount() == 4, "gap inside the pattern must be allowed");

		// Места только на один комок: три остальных выпадают, тратится один набор.
		fill(menu, CarWorkbenchMenu.GRID_END, CarWorkbenchMenu.HOTBAR_END, new ItemStack(Items.DIRT, 64));
		player.getInventory().setItem(0, new ItemStack(Items.CLAY_BALL, 63));
		menu.clicked(CarWorkbenchMenu.RESULT_SLOT, 0, ClickType.QUICK_MOVE, player);
		helper.assertTrue(player.getInventory().getItem(0).getCount() == 64 && dropped(player) == 3, "leftover result must drop, got " + dropped(player));
		helper.assertTrue(menu.getSlot(CarWorkbenchMenu.GRID_START + 5).getItem().is(Items.BUCKET), "empty bucket must stay in its cell");
		helper.assertTrue(menu.getSlot(CarWorkbenchMenu.GRID_START + 7).getItem().getCount() == 1 && result(menu).isEmpty(), "one stone must be spent");
		clearGrid(menu);
		finish(helper, player);
	}

	/** Обычные рецепты не работают на автомобильном верстаке, а наши – на обычном. */
	@GameTest(template = "empty")
	public static void recipeTypesAreSeparate(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		CarWorkbenchMenu menu = open(helper, player);
		menu.getSlot(CarWorkbenchMenu.GRID_START).set(new ItemStack(Items.OAK_LOG));
		helper.assertTrue(result(menu).isEmpty(), "planks must not be crafted here");
		clearGrid(menu);

		TransientCraftingContainer table = new TransientCraftingContainer(new NoMenu(), 3, 3);
		for (int slot : new int[] {1, 3, 4, 5, 7}) {
			table.setItem(slot, new ItemStack(slot == 4 ? Items.IRON_INGOT : Items.BLACK_WOOL));
		}
		helper.assertTrue(helper.getLevel().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, table, helper.getLevel()).isEmpty(), "wheel must not work on a vanilla table");

		// Общий предел обычных рецептов не увеличен.
		boolean rejected = false;
		try {
			RecipeSerializer.SHAPED_RECIPE.fromJson(new ResourceLocation("test:wide"), recipeJson("minecraft:crafting_shaped", "XXXX"));
		} catch (JsonSyntaxException expected) {
			rejected = true;
		}
		helper.assertTrue(rejected, "vanilla recipes must stay 3x3");
		finish(helper, player);
	}

	@GameTest(template = "empty")
	public static void recipeFormat(GameTestHelper helper) {
		String row = "X".repeat(20);
		CarCraftingRecipe full = parse(row, row, row, row, row, row, row, row);
		helper.assertTrue(full.getWidth() == 20 && full.getHeight() == 8, "20x8 must be allowed");
		TransientCraftingContainer grid = new TransientCraftingContainer(new NoMenu(), 20, 8);
		for (int cell = 0; cell < 160; cell++) {
			helper.assertFalse(full.matches(grid, helper.getLevel()), "incomplete grid must not match");
			grid.setItem(cell, new ItemStack(Items.IRON_INGOT));
		}
		helper.assertTrue(full.matches(grid, helper.getLevel()), "full grid must match");
		TransientCraftingContainer small = new TransientCraftingContainer(new NoMenu(), 12, 4);
		for (int cell = 0; cell < 48; cell++) {
			small.setItem(cell, new ItemStack(Items.IRON_INGOT));
		}
		helper.assertFalse(full.matches(small, helper.getLevel()), "20x8 recipe must not fit the small workbench");
		CarCraftingRecipe trimmed = parse("   ", " X ", "   ");
		helper.assertTrue(trimmed.getWidth() == 1 && trimmed.getHeight() == 1, "empty borders must be trimmed");
		for (String[] bad : new String[][] {{row + "X"}, {"X", "X", "X", "X", "X", "X", "X", "X", "X"}, {"XX", "X"}, {"XY"}, {"  "}, {}}) {
			boolean rejected = false;
			try {
				parse(bad);
			} catch (JsonSyntaxException expected) {
				rejected = true;
			}
			helper.assertTrue(rejected, "must reject " + List.of(bad));
		}

		// Туда и обратно по сети: настоящий рецепт колеса с тегом.
		CarCraftingRecipe wheel = (CarCraftingRecipe) helper.getLevel().getRecipeManager().byKey(new ResourceLocation(CarWorkbenchMod.MOD_ID, "wheel")).orElseThrow();
		FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
		ClientboundUpdateRecipesPacket.toNetwork(buffer, wheel);
		CarCraftingRecipe copy = (CarCraftingRecipe) ClientboundUpdateRecipesPacket.fromNetwork(buffer);
		helper.assertTrue(buffer.readableBytes() == 0 && copy.getId().equals(wheel.getId()) && copy.getWidth() == 3 && copy.getHeight() == 3, "size must survive the network");
		helper.assertTrue(copy.getIngredients().get(4).test(new ItemStack(Items.IRON_INGOT)) && copy.getIngredients().get(1).test(new ItemStack(Items.BLACK_WOOL))
				&& !copy.getIngredients().get(1).test(new ItemStack(Items.IRON_INGOT)) && copy.getIngredients().get(0).isEmpty(), "ingredients must survive the network");
		helper.assertTrue(copy.getResultItem(helper.getLevel().registryAccess()).is(ModItems.WHEEL.get()), "result must survive the network");
		helper.succeed();
	}

	/** Случайные клики с крафтом: сколько сырья ушло, столько изделий и появилось. */
	@GameTest(template = "empty")
	public static void randomCraftingKeepsBalance(GameTestHelper helper) {
		RandomSource random = RandomSource.create(20261229L);
		ServerPlayer player = player(helper);
		int crafted = 0;
		int beams = 0;
		int hoods = 0;
		int trunks = 0;
		for (int round = 0; round < 660; round++) {
			player.getInventory().clearContent();
			CarWorkbenchMenu menu = open(helper, player);
			if (round % 3 == 0) {
				fill(menu, CarWorkbenchMenu.GRID_END, CarWorkbenchMenu.HOTBAR_END - random.nextInt(3), new ItemStack(Items.DIRT, 64));
			}
			int kind = random.nextInt(5);
			if (kind == 0) {
				placeWheel(menu, random.nextInt(10), random.nextInt(2), 1 + random.nextInt(20));
			} else if (kind == 1) {
				int first = CarWorkbenchMenu.GRID_START + random.nextInt(4) * 12 + random.nextInt(10);
				fill(menu, first, first + 3, new ItemStack(Items.IRON_INGOT, 1 + random.nextInt(20)));
			} else if (kind < 4) {
				// Капот: 4 слитка и один под левым краем. Багажник: 3 слитка и один под правым.
				boolean hood = kind == 2;
				int first = CarWorkbenchMenu.GRID_START + random.nextInt(3) * 12 + random.nextInt(hood ? 9 : 10);
				ItemStack iron = new ItemStack(Items.IRON_INGOT, 1 + random.nextInt(20));
				fill(menu, first, first + (hood ? 4 : 3), iron);
				menu.getSlot(first + 12 + (hood ? 0 : 2)).set(iron.copy());
			} else {
				int cell = CarWorkbenchMenu.GRID_START + random.nextInt(4) * 12 + random.nextInt(10);
				menu.getSlot(cell).set(new ItemStack(Items.WATER_BUCKET));
				menu.getSlot(cell + 2).set(new ItemStack(Items.STONE, 1 + random.nextInt(20)));
			}
			Map<String, Integer> before = balance(player, menu);
			for (int click = 0; click < 25; click++) {
				if (random.nextInt(3) > 0) {
					ClickType type = List.of(ClickType.PICKUP, ClickType.QUICK_MOVE, ClickType.SWAP, ClickType.THROW).get(random.nextInt(4));
					menu.clicked(CarWorkbenchMenu.RESULT_SLOT, random.nextInt(2), type, player);
				} else {
					randomClick(menu, player, random);
				}
				Map<String, Integer> now = balance(player, menu);
				helper.assertTrue(now.equals(before), "round " + round + " click " + click + ": " + before + " became " + now);
			}
			player.closeContainer();
			helper.assertTrue(balance(player, null).equals(before), "round " + round + " after closing");
			Map<Item, Integer> end = everything(player, null);
			beams += end.getOrDefault(ModItems.IRON_BEAM.get(), 0);
			hoods += end.getOrDefault(ModItems.CAR_HOOD.get(), 0);
			trunks += end.getOrDefault(ModItems.CAR_TRUNK.get(), 0);
			crafted += end.getOrDefault(ModItems.WHEEL.get(), 0) + end.getOrDefault(Items.CLAY_BALL, 0);
			drops(player).forEach(ItemEntity::discard);
		}
		LogUtils.getLogger().info("CW random crafting made {} items, {} beams, {} hoods and {} trunks", crafted, beams, hoods, trunks);
		helper.assertTrue(crafted > 200 && beams > 200 && hoods > 200 && trunks > 200, "the test must really craft, got " + crafted + ", " + beams + ", " + hoods + ", " + trunks);
		finish(helper, player);
	}

	/** Каждый рецепт мода во всех положениях: собирается, а лишний или недостающий предмет его отменяет. */
	@GameTest(template = "empty")
	public static void everyPartRecipe(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		CarWorkbenchMenu menu = open(helper, player);
		Map<Item, Integer> positions = new HashMap<>();
		for (CarCraftingRecipe recipe : helper.getLevel().getRecipeManager().getAllRecipesFor(ModRecipes.CAR_CRAFTING.get())) {
			if (recipe.getId().getPath().startsWith("test_")) {
				continue;
			}
			Item part = recipe.getResultItem(helper.getLevel().registryAccess()).getItem();
			for (int left = 0; left <= 12 - recipe.getWidth(); left++) {
				for (int top = 0; top <= 4 - recipe.getHeight(); top++) {
					String where = recipe.getId() + " at " + left + "," + top;
					clearGrid(menu);
					for (int i = 0; i < recipe.getIngredients().size(); i++) {
						Ingredient ingredient = recipe.getIngredients().get(i);
						if (!ingredient.isEmpty()) {
							menu.getSlot(CarWorkbenchMenu.GRID_START + left + i % recipe.getWidth() + (top + i / recipe.getWidth()) * 12).set(ingredient.getItems()[0].copy());
						}
					}
					helper.assertTrue(result(menu).is(part) && result(menu).getCount() == 1, where + " must give " + part + ", got " + result(menu));
					for (int slot = CarWorkbenchMenu.GRID_START; slot < CarWorkbenchMenu.GRID_END; slot++) {
						ItemStack old = menu.getSlot(slot).getItem().copy();
						menu.getSlot(slot).set(old.isEmpty() ? new ItemStack(Items.IRON_INGOT) : ItemStack.EMPTY);
						// Багажник без нижнего слитка – это брус, и наоборот. Других таких пар быть не должно.
						boolean neighbour = part == ModItems.CAR_TRUNK.get() && result(menu).is(ModItems.IRON_BEAM.get())
								|| part == ModItems.IRON_BEAM.get() && result(menu).is(ModItems.CAR_TRUNK.get());
						helper.assertTrue(result(menu).isEmpty() || neighbour, where + ": changed slot " + slot + " must cancel the result");
						menu.getSlot(slot).set(old);
					}
					player.getInventory().clearContent();
					menu.clicked(CarWorkbenchMenu.RESULT_SLOT, 0, ClickType.QUICK_MOVE, player);
					helper.assertTrue(gridCount(menu) == 0 && player.getInventory().countItem(part) == 1, where + " must spend everything and give one part");
					positions.merge(part, 1, Integer::sum);
				}
			}
		}
		// Оси занимают 10x4: три положения.
		helper.assertTrue(Integer.valueOf(3).equals(positions.remove(ModItems.CAR_AXLES.get())), "axles must fit in 3 positions");
		// Лобовое стекло занимает 6x4: семь положений.
		helper.assertTrue(Integer.valueOf(7).equals(positions.remove(ModItems.WINDSHIELD.get())), "windshield must fit in 7 positions");
		// Заднее стекло 6x2: 21 положение.
		helper.assertTrue(Integer.valueOf(21).equals(positions.remove(ModItems.REAR_WINDOW.get())), "rear window must fit in 21 positions");
		// Боковые стёкла занимают 4x3: по 18 положений. Раскладки зеркальные, но детали разные.
		for (Item window : List.of(ModItems.FRONT_SIDE_WINDOW.get(), ModItems.REAR_SIDE_WINDOW.get())) {
			helper.assertTrue(Integer.valueOf(18).equals(positions.remove(window)), window + " must fit in 18 positions");
		}
		// У кузова два рецепта: большой из слитков (1 положение) и 3x3 из двух боков и шести брусьев (20 положений).
		// Кузов эвакуатора 3x3, 20 положений. Его бок шире 12 ячеек, здесь не помещается, а дно тем более, см. truckPartsFitOnlyLargeWorkbench.
		helper.assertTrue(Integer.valueOf(20).equals(positions.remove(ModItems.TRUCK_BODY.get())), "truck body must fit in 20 positions");
		// Капот эвакуатора 4x3: 18 положений.
		helper.assertTrue(Integer.valueOf(18).equals(positions.remove(ModItems.TRUCK_HOOD.get())), "truck hood must fit in 18 positions");
		// Двигатель эвакуатора 8x4: пять положений.
		helper.assertTrue(Integer.valueOf(5).equals(positions.remove(ModItems.TRUCK_ENGINE.get())), "truck engine must fit in 5 positions");
		// Колесо эвакуатора 4x4: девять положений.
		helper.assertTrue(Integer.valueOf(9).equals(positions.remove(ModItems.TRUCK_WHEEL.get())), "truck wheel must fit in 9 positions");
		// У сиденья тоже два: 3x3 с шерстью (20 положений) и 2x4 из кожи и самородков (11 положений).
		helper.assertTrue(positions.equals(Map.of(ModItems.WHEEL.get(), 20, ModItems.STEERING_WHEEL.get(), 20, ModItems.SEAT.get(), 31,
				ModItems.ENGINE.get(), 7, ModItems.CAR_BODY.get(), 21, ModItems.CAR_SIDE.get(), 3, ModItems.IRON_BEAM.get(), 40, ModItems.CAR_BOTTOM.get(), 3,
				ModItems.CAR_HOOD.get(), 27, ModItems.CAR_TRUNK.get(), 30)), "every part must fit as designed, got " + positions);
		finish(helper, player);
	}

	/** Дно ставится на землю кликом: занимает 2x4 блока и не лезет в блоки, в игрока и в другую машину. */
	@GameTest(template = "empty")
	public static void carBottomIsPlacedOnGround(GameTestHelper helper) {
		ServerPlayer player = carPlayer(helper, new ItemStack(ModItems.CAR_BOTTOM.get(), 3));
		player.moveTo(helper.absoluteVec(new Vec3(4, 2, 3.5)));
		placeCar(helper, player);
		helper.assertTrue(cars(helper).isEmpty() && player.getMainHandItem().getCount() == 3, "must not be placed on the player");
		player.moveTo(helper.absoluteVec(new Vec3(4, 2, 1)));
		helper.setBlock(new BlockPos(5, 2, 4), Blocks.STONE);
		placeCar(helper, player);
		helper.assertTrue(cars(helper).isEmpty() && player.getMainHandItem().getCount() == 3, "must not be placed inside a block");
		helper.setBlock(new BlockPos(5, 2, 4), Blocks.GRASS);
		placeCar(helper, player);
		helper.assertTrue(cars(helper).size() == 1 && player.getMainHandItem().getCount() == 2, "must be placed through grass and spend one item");
		placeCar(helper, player);
		helper.assertTrue(cars(helper).size() == 1 && player.getMainHandItem().getCount() == 2, "must not be placed on another car");

		CarEntity car = cars(helper).get(0);
		AABB box = car.getBoundingBox();
		helper.assertTrue(box.getXsize() == 4 && box.getZsize() == 2 && Math.abs(box.getYsize() - CarEntity.BOTTOM_HEIGHT) < 1.0E-4, "bottom must take 4x2 blocks, got " + box);
		helper.assertTrue(car.position().equals(helper.absoluteVec(new Vec3(4, 2, 4))) && !car.hasBody(), "must stand on the ground at the block corner, got " + car.position());
		helper.assertTrue(!helper.getLevel().noCollision(player, box.deflate(0.1)), "car must be solid");
		for (int tick = 0; tick < 20; tick++) {
			car.tick();
		}
		helper.assertTrue(car.position().equals(helper.absoluteVec(new Vec3(4, 2, 4))) && car.onGround(), "car must stay in place, got " + car.position());

		// Земля исчезла: машина падает на блок ниже.
		for (int x = 0; x < 8; x++) {
			for (int z = 0; z < 8; z++) {
				helper.setBlock(new BlockPos(x, 1, z), Blocks.AIR);
				helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
			}
		}
		for (int tick = 0; tick < 40; tick++) {
			car.tick();
		}
		helper.assertTrue(Math.abs(car.getY() - helper.absoluteVec(new Vec3(0, 1, 0)).y) < 1.0E-4 && car.onGround(), "car must fall one block, got " + car.position());
		car.discard();
		finish(helper, player);
	}

	/** Кузов ставится на дно, сохраняется вместе с миром и снимается ударами раньше дна. */
	@GameTest(template = "empty")
	public static void carBodyGoesOnBottom(GameTestHelper helper) {
		ServerPlayer player = carPlayer(helper, new ItemStack(ModItems.CAR_BOTTOM.get()));
		placeCar(helper, player);
		CarEntity car = cars(helper).get(0);
		helper.assertTrue(!car.interact(player, InteractionHand.MAIN_HAND).consumesAction() && !car.hasBody(), "empty hand must do nothing");
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.CAR_SIDE.get()));
		helper.assertTrue(!car.interact(player, InteractionHand.MAIN_HAND).consumesAction() && !car.hasBody(), "other parts must do nothing");

		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.CAR_BODY.get(), 2));
		helper.setBlock(new BlockPos(3, 3, 4), Blocks.STONE);
		car.interact(player, InteractionHand.MAIN_HAND);
		helper.assertTrue(!car.hasBody() && player.getMainHandItem().getCount() == 2, "low ceiling must stop the body");
		helper.setBlock(new BlockPos(3, 3, 4), Blocks.AIR);
		car.interact(player, InteractionHand.MAIN_HAND);
		helper.assertTrue(car.hasBody() && player.getMainHandItem().getCount() == 1, "body must be mounted and spent");
		helper.assertTrue(Math.abs(car.getBoundingBox().getYsize() - CarEntity.BODY_HEIGHT) < 1.0E-4, "car must become taller");
		car.interact(player, InteractionHand.MAIN_HAND);
		helper.assertTrue(player.getMainHandItem().getCount() == 1, "second body must not be spent");

		CompoundTag saved = new CompoundTag();
		helper.assertTrue(car.save(saved), "car must be saved");
		CarEntity loaded = new CarEntity(ModEntities.CAR.get(), helper.getLevel());
		loaded.load(saved);
		helper.assertTrue(loaded.hasBody() && loaded.position().equals(car.position()) && loaded.getBoundingBox().equals(car.getBoundingBox()), "car must be the same after loading, got " + loaded.getBoundingBox());

		player.getInventory().clearContent();
		car.hurt(player.damageSources().playerAttack(player), 3);
		helper.assertTrue(car.hasBody() && dropsOf(helper).isEmpty(), "weak hit must not break anything");
		car.hurt(player.damageSources().playerAttack(player), 3);
		helper.assertTrue(!car.hasBody() && !car.isRemoved() && dropsOf(helper).equals(List.of(ModItems.CAR_BODY.get())), "body must come off first, got " + dropsOf(helper));
		car.hurt(player.damageSources().playerAttack(player), 4);
		helper.assertTrue(car.isRemoved() && dropsOf(helper).size() == 2 && dropsOf(helper).contains(ModItems.CAR_BOTTOM.get()), "bottom must drop too, got " + dropsOf(helper));
		entities(helper, EntityType.ITEM).forEach(ItemEntity::discard);

		// В творческом режиме предметы не тратятся и не выпадают.
		player.setGameMode(GameType.CREATIVE);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.CAR_BOTTOM.get()));
		placeCar(helper, player);
		car = cars(helper).get(0);
		helper.assertTrue(player.getMainHandItem().getCount() == 1, "creative must keep the bottom");
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.CAR_BODY.get()));
		car.interact(player, InteractionHand.MAIN_HAND);
		helper.assertTrue(car.hasBody() && player.getMainHandItem().getCount() == 1, "creative must keep the body");
		car.hurt(player.damageSources().playerAttack(player), 1);
		helper.assertTrue(!car.hasBody() && !car.isRemoved(), "one creative hit takes the body off");
		car.hurt(player.damageSources().playerAttack(player), 1);
		helper.assertTrue(car.isRemoved() && dropsOf(helper).isEmpty(), "creative must not drop items");
		finish(helper, player);
	}

	/** Капот и багажник ставятся на кузов в любом порядке, сохраняются и снимаются раньше кузова. */
	@GameTest(template = "empty")
	public static void hoodAndTrunkGoOnBody(GameTestHelper helper) {
		Item hood = ModItems.CAR_HOOD.get();
		Item trunk = ModItems.CAR_TRUNK.get();
		for (boolean hoodFirst : new boolean[] {true, false}) {
			ServerPlayer player = carPlayer(helper, new ItemStack(ModItems.CAR_BOTTOM.get()));
			placeCar(helper, player);
			CarEntity car = cars(helper).get(0);
			for (Item lid : List.of(hood, trunk)) {
				player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(lid));
				helper.assertTrue(!car.interact(player, InteractionHand.MAIN_HAND).consumesAction() && !car.hasHood() && !car.hasTrunk() && player.getMainHandItem().getCount() == 1, lid + " needs the body");
			}
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.CAR_BODY.get()));
			car.interact(player, InteractionHand.MAIN_HAND);
			helper.assertTrue(car.hasBody() && !car.hasHood() && !car.hasTrunk(), "the body must come without lids");
			AABB box = car.getBoundingBox();

			for (Item lid : hoodFirst ? List.of(hood, trunk) : List.of(trunk, hood)) {
				player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(lid, 2));
				car.interact(player, InteractionHand.MAIN_HAND);
				helper.assertTrue((lid == hood ? car.hasHood() : car.hasTrunk()) && player.getMainHandItem().getCount() == 1, lid + " must be mounted and spent");
				car.interact(player, InteractionHand.MAIN_HAND);
				helper.assertTrue(player.getMainHandItem().getCount() == 1, "second " + lid + " must not be spent");
				boolean first = lid == (hoodFirst ? hood : trunk);
				helper.assertTrue(!first || car.hasHood() != car.hasTrunk(), "only one lid must appear");
				checkLoaded(helper, car);
			}
			helper.assertTrue(car.getBoundingBox().equals(box), "lids must not change the box");

			player.getInventory().clearContent();
			List<Item> order = List.of(trunk, hood, ModItems.CAR_BODY.get(), ModItems.CAR_BOTTOM.get());
			for (int hit = 0; hit < order.size(); hit++) {
				helper.assertTrue(!car.isRemoved(), "car must still exist before hit " + hit);
				car.hurt(player.damageSources().playerAttack(player), 4);
				helper.assertTrue(dropsOf(helper).equals(List.of(order.get(hit))), "hit " + hit + " must drop " + order.get(hit) + ", got " + dropsOf(helper));
				helper.assertTrue(!car.hasTrunk() && car.hasHood() == hit < 1 && car.hasBody() == hit < 2, "hit " + hit + " must take one part off");
				entities(helper, EntityType.ITEM).forEach(ItemEntity::discard);
			}
			helper.assertTrue(car.isRemoved(), "the last hit must remove the car");
			player.server.getPlayerList().remove(player);
		}

		// В творческом режиме предметы не тратятся и не выпадают.
		ServerPlayer player = carPlayer(helper, new ItemStack(ModItems.CAR_BOTTOM.get()));
		player.setGameMode(GameType.CREATIVE);
		placeCar(helper, player);
		CarEntity car = cars(helper).get(0);
		for (Item part : List.of(ModItems.CAR_BODY.get(), hood, trunk)) {
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(part));
			car.interact(player, InteractionHand.MAIN_HAND);
			helper.assertTrue(player.getMainHandItem().getCount() == 1, "creative must keep " + part);
		}
		helper.assertTrue(car.hasHood() && car.hasTrunk(), "creative must mount both lids");
		for (int hit = 0; hit < 4; hit++) {
			helper.assertTrue(!car.isRemoved(), "one creative hit must take only one part off");
			car.hurt(player.damageSources().playerAttack(player), 1);
		}
		helper.assertTrue(car.isRemoved() && dropsOf(helper).isEmpty(), "creative must not drop items");
		finish(helper, player);
	}

	/** Клик по капоту или багажнику открывает и закрывает именно его, как бы ни стояла машина. */
	@GameTest(template = "empty")
	public static void lidsOpenByClick(GameTestHelper helper) {
		ServerPlayer player = carPlayer(helper, new ItemStack(ModItems.CAR_BOTTOM.get()));
		placeCar(helper, player);
		CarEntity car = cars(helper).get(0);
		// Точки в осях машины: x – вбок, z – вперёд. Глаза игрока на высоте 1.62.
		Vec3 hoodSide = new Vec3(0.9, 0.5, 1.4);
		Vec3 trunkSide = new Vec3(0.9, 0.5, -1.5);
		Vec3 door = new Vec3(0.9, 0.5, 0);
		for (float yaw : new float[] {-90, 0, 90, 180}) {
			car.setYRot(yaw);
			for (Item part : List.of(ModItems.CAR_BODY.get(), ModItems.CAR_HOOD.get(), ModItems.CAR_TRUNK.get())) {
				player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
				if (!car.hasHood()) {
					clickCar(car, player, new Vec3(3, 0, 1.4), hoodSide);
				}
				clickCar(car, player, new Vec3(3, 0, -1.5), trunkSide);
				helper.assertTrue(!car.isHoodOpen() && !car.isTrunkOpen(), "missing lids must not open");
				// Деталь в руке, которой ещё нет, ставится, а не открывает соседнюю крышку.
				player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(part));
				clickCar(car, player, new Vec3(3, 0, 1.4), hoodSide);
				helper.assertTrue(player.getMainHandItem().isEmpty() && !car.isHoodOpen(), part + " must be mounted closed");
				if (part == ModItems.CAR_HOOD.get()) {
					clickCar(car, player, new Vec3(3, 0, 1.4), hoodSide);
					helper.assertTrue(car.isHoodOpen(), "hood must open without the trunk");
					clickCar(car, player, new Vec3(3, 0, 1.4), hoodSide);
				}
			}
			clickCar(car, player, new Vec3(3, 0, 0), door);
			helper.assertTrue(!car.isHoodOpen() && !car.isTrunkOpen(), "door must not open lids");

			// Спереди сверху: рамка машины выше капота, но взгляд упирается в капот. Поверх капота в салон – ничего.
			Vec3 front = new Vec3(0, 0, 3.5);
			clickCar(car, player, front, new Vec3(0, 1.2, 0));
			helper.assertTrue(!car.isHoodOpen(), "looking over the hood must not open it");
			clickCar(car, player, front, new Vec3(0, 0.72, 1.4));
			helper.assertTrue(car.isHoodOpen() && !car.isTrunkOpen(), "only the hood must open, yaw " + yaw);
			// Открытая крышка стоит на пути взгляда, клик по ней закрывает её. Предмет в руке не мешает и не тратится.
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.CAR_HOOD.get()));
			clickCar(car, player, front, new Vec3(0, 1.2, 0));
			helper.assertTrue(!car.isHoodOpen() && player.getMainHandItem().getCount() == 1, "click on the open hood must close it");
			player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);

			clickCar(car, player, new Vec3(0, 0, -3.5), new Vec3(0, 0.72, -1.5));
			helper.assertTrue(car.isTrunkOpen() && !car.isHoodOpen(), "only the trunk must open, yaw " + yaw);
			CompoundTag saved = new CompoundTag();
			helper.assertTrue(car.save(saved), "car must be saved");
			CarEntity loaded = new CarEntity(ModEntities.CAR.get(), helper.getLevel());
			loaded.load(saved);
			helper.assertTrue(loaded.isTrunkOpen() && !loaded.isHoodOpen(), "open trunk must survive saving");
			clickCar(car, player, new Vec3(3, 0, 1.4), hoodSide);
			helper.assertTrue(car.isTrunkOpen() && car.isHoodOpen(), "both lids can be open");

			// Снятые крышки забывают, что были открыты: цикл ставит их заново закрытыми.
			for (int hit = 0; hit < 3; hit++) {
				car.hurt(player.damageSources().playerAttack(player), 4);
			}
			helper.assertTrue(!car.hasBody() && !car.isHoodOpen() && !car.isTrunkOpen() && !car.isRemoved(), "three hits must leave the bottom");
			entities(helper, EntityType.ITEM).forEach(ItemEntity::discard);
		}
		car.discard();
		finish(helper, player);
	}

	/** Правый клик, как у настоящего игрока: точка на рамке машины и два вызова по очереди. Обе точки в осях машины. */
	private static void clickCar(CarEntity car, ServerPlayer player, Vec3 stand, Vec3 target) {
		float back = -car.getYRot() * Mth.DEG_TO_RAD;
		player.setPos(car.position().add(stand.yRot(back)));
		Vec3 eye = player.getEyePosition();
		Vec3 look = car.position().add(target.yRot(back)).subtract(eye).normalize().scale(10);
		Vec3 hit = car.getBoundingBox().clip(eye, eye.add(look)).orElseThrow();
		if (!car.interactAt(player, hit.subtract(car.position()), InteractionHand.MAIN_HAND).consumesAction()) {
			car.interact(player, InteractionHand.MAIN_HAND);
		}
	}

	/** Оси с валом ставятся на голое дно или под готовую машину, сохраняются и снимаются после кузова, но раньше дна. */
	@GameTest(template = "empty")
	public static void axlesGoOnBottom(GameTestHelper helper) {
		Item axles = ModItems.CAR_AXLES.get();
		ServerPlayer player = carPlayer(helper, ItemStack.EMPTY);
		Vec3 stand = new Vec3(3, 0, 1.4);
		Vec3 side = new Vec3(0.9, 0.2, 1.4);
		for (boolean bodyFirst : new boolean[] {false, true}) {
			player.setPos(helper.absoluteVec(new Vec3(4, 2, 1)));
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.CAR_BOTTOM.get()));
			placeCar(helper, player);
			CarEntity car = cars(helper).get(0);
			List<Item> parts = bodyFirst ? List.of(ModItems.CAR_BODY.get(), ModItems.CAR_HOOD.get(), axles) : List.of(axles, ModItems.CAR_BODY.get(), ModItems.CAR_HOOD.get());
			for (Item part : parts) {
				helper.assertTrue(!car.hasAxles() || !bodyFirst, "axles must not appear on their own");
				AABB box = car.getBoundingBox();
				player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(part, 2));
				clickCar(car, player, stand, side);
				helper.assertTrue(player.getMainHandItem().getCount() == 1, part + " must be spent");
				if (part == axles) {
					helper.assertTrue(car.hasAxles() && !car.isHoodOpen() && car.getBoundingBox().equals(box), "axles must be mounted and keep the box and the hood");
					car.interact(player, InteractionHand.MAIN_HAND);
					helper.assertTrue(player.getMainHandItem().getCount() == 1, "second axles must not be spent");
				}
			}
			helper.assertTrue(car.hasAxles() && car.hasBody() && car.hasHood(), "all parts must be mounted");

			CompoundTag saved = new CompoundTag();
			helper.assertTrue(car.save(saved), "car must be saved");
			CarEntity loaded = new CarEntity(ModEntities.CAR.get(), helper.getLevel());
			loaded.load(saved);
			helper.assertTrue(loaded.hasAxles() && loaded.hasBody() && loaded.hasHood(), "axles must survive saving");
			// Машина из прежней версии мода: метки осей нет, остальное на месте.
			saved.remove("Axles");
			loaded = new CarEntity(ModEntities.CAR.get(), helper.getLevel());
			loaded.load(saved);
			helper.assertTrue(!loaded.hasAxles() && loaded.hasBody() && loaded.hasHood(), "old cars must load without axles");

			player.getInventory().clearContent();
			for (Item part : List.of(ModItems.CAR_HOOD.get(), ModItems.CAR_BODY.get(), axles, ModItems.CAR_BOTTOM.get())) {
				helper.assertTrue(car.hasAxles() == (part != ModItems.CAR_BOTTOM.get()) && !car.isRemoved(), "axles must stay until the body is off");
				car.hurt(player.damageSources().playerAttack(player), 4);
				helper.assertTrue(dropsOf(helper).equals(List.of(part)), "must drop " + part + ", got " + dropsOf(helper));
				entities(helper, EntityType.ITEM).forEach(ItemEntity::discard);
			}
			helper.assertTrue(car.isRemoved(), "the last hit must remove the car");
		}
		finish(helper, player);
	}

	/** Колесо встаёт на ступицу, ближайшую к клику. На четырёх колёсах машина поднимается. */
	@GameTest(template = "empty")
	public static void wheelsGoOnAxles(GameTestHelper helper) {
		Item wheelItem = ModItems.WHEEL.get();
		ServerPlayer player = carPlayer(helper, new ItemStack(ModItems.CAR_BOTTOM.get()));
		placeCar(helper, player);
		CarEntity car = cars(helper).get(0);
		for (float yaw : new float[] {-90, 0, 90, 180}) {
			car.setYRot(yaw);
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(wheelItem, 6));
			clickWheel(car, player, 0);
			helper.assertTrue(car.wheelCount() == 0 && player.getMainHandItem().getCount() == 6, "wheels need axles");
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.CAR_AXLES.get()));
			clickWheel(car, player, 0);

			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(wheelItem, 6));
			int done = 0;
			for (int wheel : new int[] {2, 1, 3}) {
				clickWheel(car, player, wheel);
				done++;
				helper.assertTrue(car.hasWheel(wheel) && car.wheelCount() == done && player.getMainHandItem().getCount() == 6 - done, "wheel " + wheel + " must go to its hub, yaw " + yaw);
			}
			helper.assertTrue(Math.abs(car.getBoundingBox().getYsize() - CarEntity.BOTTOM_HEIGHT) < 1.0E-4, "three wheels must not raise the car");
			// Игрок стоит на машине: поднимать её некуда.
			clickCar(car, player, new Vec3(0, CarEntity.BOTTOM_HEIGHT, 0), new Vec3(-0.76, 0.2, 1.25));
			helper.assertTrue(car.wheelCount() == 3 && player.getMainHandItem().getCount() == 3, "car must not rise into the player");
			// Клик у занятой ступицы отдаёт колесо единственной свободной.
			clickWheel(car, player, 3);
			helper.assertTrue(car.hasWheel(0) && car.wheelCount() == 4 && player.getMainHandItem().getCount() == 2, "last wheel must go to the free hub");
			helper.assertTrue(Math.abs(car.getBoundingBox().getYsize() - CarEntity.BOTTOM_HEIGHT - CarEntity.WHEELS_LIFT) < 1.0E-4, "four wheels must raise the car");
			clickWheel(car, player, 0);
			helper.assertTrue(player.getMainHandItem().getCount() == 2, "fifth wheel must not be spent");

			for (Item part : List.of(ModItems.CAR_BODY.get(), ModItems.CAR_HOOD.get())) {
				player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(part));
				clickWheel(car, player, 1);
			}
			helper.assertTrue(Math.abs(car.getBoundingBox().getYsize() - CarEntity.BODY_HEIGHT - CarEntity.WHEELS_LIFT) < 1.0E-4, "raised car must be taller with the body");
			clickCar(car, player, new Vec3(3, 0, 0), new Vec3(0.9, 0.5, 0));
			helper.assertTrue(!car.isHoodOpen(), "door must not open the hood");
			clickCar(car, player, new Vec3(0, 0, 3.5), new Vec3(0, 0.72 + CarEntity.WHEELS_LIFT, 1.4));
			helper.assertTrue(car.isHoodOpen(), "hood must open on wheels");

			CompoundTag saved = new CompoundTag();
			helper.assertTrue(car.save(saved), "car must be saved");
			CarEntity loaded = new CarEntity(ModEntities.CAR.get(), helper.getLevel());
			loaded.load(saved);
			helper.assertTrue(loaded.wheelCount() == 4 && loaded.getBoundingBox().equals(car.getBoundingBox()), "wheels must survive saving");
			saved.remove("Wheels");
			loaded = new CarEntity(ModEntities.CAR.get(), helper.getLevel());
			loaded.load(saved);
			helper.assertTrue(loaded.wheelCount() == 0 && loaded.hasAxles() && loaded.hasBody(), "old cars must load without wheels");

			player.getInventory().clearContent();
			for (Item part : List.of(ModItems.CAR_HOOD.get(), ModItems.CAR_BODY.get(), wheelItem, wheelItem, wheelItem, wheelItem, ModItems.CAR_AXLES.get())) {
				car.hurt(player.damageSources().playerAttack(player), 4);
				helper.assertTrue(dropsOf(helper).equals(List.of(part)), "must drop " + part + ", got " + dropsOf(helper));
				entities(helper, EntityType.ITEM).forEach(ItemEntity::discard);
			}
			helper.assertTrue(car.wheelCount() == 0 && !car.hasAxles() && !car.isRemoved(), "only the bottom must stay");
		}

		// Творческий режим не тратит колёса.
		player.setGameMode(GameType.CREATIVE);
		for (Item part : List.of(ModItems.CAR_AXLES.get(), wheelItem)) {
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(part));
			clickWheel(car, player, 0);
			helper.assertTrue(player.getMainHandItem().getCount() == 1, "creative must keep " + part);
		}
		helper.assertTrue(car.hasWheel(0) && car.wheelCount() == 1, "creative must mount one wheel");
		car.discard();
		finish(helper, player);
	}

	/** Двигатель ставится, когда капот открыт или снят, сохраняется и снимается после капота, но раньше кузова. */
	@GameTest(template = "empty")
	public static void engineGoesUnderHood(GameTestHelper helper) {
		Item engine = ModItems.ENGINE.get();
		Item hood = ModItems.CAR_HOOD.get();
		ServerPlayer player = carPlayer(helper, new ItemStack(ModItems.CAR_BOTTOM.get()));
		placeCar(helper, player);
		CarEntity car = cars(helper).get(0);
		Vec3 stand = new Vec3(3, 0, 1.4);
		Vec3 hoodSide = new Vec3(0.9, 0.4, 1.4);
		for (int round = 0; round < 3; round++) {
			// 0: голое дно, 1: кузов без капота, 2: кузов с закрытым капотом.
			for (Item part : List.of(ModItems.CAR_BODY.get(), hood).subList(0, round)) {
				player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(part));
				clickCar(car, player, stand, hoodSide);
			}
			helper.assertTrue(car.hasBody() == round > 0 && car.hasHood() == round > 1, "round " + round + " must be prepared");
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(engine, 2));
			if (round == 2) {
				clickCar(car, player, new Vec3(3, 0, 0), new Vec3(0.9, 0.4, 0));
				helper.assertTrue(!car.hasEngine() && !car.isHoodOpen(), "engine must not pass through the closed hood");
				clickCar(car, player, stand, hoodSide);
				helper.assertTrue(!car.hasEngine() && car.isHoodOpen() && player.getMainHandItem().getCount() == 2, "first click must only open the hood");
			}
			AABB box = car.getBoundingBox();
			clickCar(car, player, stand, hoodSide);
			helper.assertTrue(car.hasEngine() && car.isHoodOpen() == (round == 2) && player.getMainHandItem().getCount() == 1 && car.getBoundingBox().equals(box), "engine must be mounted in round " + round);
			clickCar(car, player, stand, hoodSide);
			helper.assertTrue(car.hasEngine() && !car.isHoodOpen() && player.getMainHandItem().getCount() == 1, "second engine must not be spent, the click closes the hood");

			CompoundTag saved = new CompoundTag();
			helper.assertTrue(car.save(saved), "car must be saved");
			CarEntity loaded = new CarEntity(ModEntities.CAR.get(), helper.getLevel());
			loaded.load(saved);
			helper.assertTrue(loaded.hasEngine() && loaded.hasBody() == car.hasBody(), "engine must survive saving");
			saved.remove("Engine");
			loaded = new CarEntity(ModEntities.CAR.get(), helper.getLevel());
			loaded.load(saved);
			helper.assertTrue(!loaded.hasEngine() && loaded.hasBody() == car.hasBody() && loaded.hasHood() == car.hasHood(), "old cars must load without the engine");

			player.getInventory().clearContent();
			for (Item part : List.of(hood, engine, ModItems.CAR_BODY.get()).subList(round == 2 ? 0 : 1, round == 0 ? 2 : 3)) {
				car.hurt(player.damageSources().playerAttack(player), 4);
				helper.assertTrue(dropsOf(helper).equals(List.of(part)), "must drop " + part + ", got " + dropsOf(helper));
				entities(helper, EntityType.ITEM).forEach(ItemEntity::discard);
			}
			helper.assertTrue(!car.hasEngine() && !car.hasBody() && !car.isRemoved(), "only the bottom must stay");
		}
		player.setGameMode(GameType.CREATIVE);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(engine));
		clickCar(car, player, stand, hoodSide);
		helper.assertTrue(car.hasEngine() && player.getMainHandItem().getCount() == 1, "creative must keep the engine");
		car.discard();
		finish(helper, player);
	}

	/** Сиденье встаёт на свободное место, ближайшее к клику, до и после кузова. Сохраняется и снимается после кузова, но раньше колёс. */
	@GameTest(template = "empty")
	public static void seatsGoInCabin(GameTestHelper helper) {
		Item seatItem = ModItems.SEAT.get();
		ServerPlayer player = carPlayer(helper, new ItemStack(ModItems.CAR_BOTTOM.get()));
		placeCar(helper, player);
		CarEntity car = cars(helper).get(0);
		for (float yaw : new float[] {-90, 0, 90, 180}) {
			for (boolean bodyFirst : new boolean[] {false, true}) {
				String where = ", yaw " + yaw + ", body first " + bodyFirst;
				car.setYRot(yaw);
				List<Item> before = bodyFirst ? List.of(ModItems.CAR_AXLES.get(), ModItems.WHEEL.get(), ModItems.CAR_BODY.get(), ModItems.CAR_HOOD.get()) : List.of(ModItems.CAR_AXLES.get(), ModItems.WHEEL.get());
				for (Item part : before) {
					player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(part));
					clickWheel(car, player, 0);
				}
				helper.assertTrue(car.wheelCount() == 1 && car.hasHood() == bodyFirst && car.seatCount() == 0, "car must be prepared" + where);
				AABB box = car.getBoundingBox();

				player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(seatItem, 6));
				int done = 0;
				for (int seat : new int[] {2, 1, 3}) {
					clickSeat(car, player, seat);
					done++;
					helper.assertTrue(car.hasSeat(seat) && car.seatCount() == done && player.getMainHandItem().getCount() == 6 - done, "seat " + seat + " must go to its place" + where);
				}
				// Клик у занятого места отдаёт сиденье единственному свободному.
				clickSeat(car, player, 3);
				helper.assertTrue(car.hasSeat(0) && car.seatCount() == 4 && player.getMainHandItem().getCount() == 2, "last seat must go to the free place" + where);
				clickSeat(car, player, 0);
				helper.assertTrue(car.seatCount() == 4 && player.getMainHandItem().getCount() == 2, "fifth seat must not be spent" + where);
				helper.assertTrue(car.getBoundingBox().equals(box) && car.wheelCount() == 1 && !car.isHoodOpen(), "seats must not change the rest of the car" + where);
				if (bodyFirst) {
					clickCar(car, player, new Vec3(3, 0, 1.4), new Vec3(0.9, 0.4, 1.4));
					helper.assertTrue(car.isHoodOpen() && player.getMainHandItem().getCount() == 2, "with all seats mounted the click must open the hood" + where);
				}

				CompoundTag saved = new CompoundTag();
				helper.assertTrue(car.save(saved), "car must be saved");
				CarEntity loaded = new CarEntity(ModEntities.CAR.get(), helper.getLevel());
				loaded.load(saved);
				helper.assertTrue(loaded.seatCount() == 4 && loaded.wheelCount() == 1, "seats must survive saving" + where);
				saved.remove("Seats");
				loaded = new CarEntity(ModEntities.CAR.get(), helper.getLevel());
				loaded.load(saved);
				helper.assertTrue(loaded.seatCount() == 0 && loaded.wheelCount() == 1 && loaded.hasBody() == bodyFirst, "old cars must load without seats" + where);

				player.getInventory().clearContent();
				List<Item> parts = List.of(ModItems.CAR_HOOD.get(), ModItems.CAR_BODY.get(), seatItem, seatItem, seatItem, seatItem, ModItems.WHEEL.get(), ModItems.CAR_AXLES.get());
				for (Item part : parts.subList(bodyFirst ? 0 : 2, parts.size())) {
					car.hurt(player.damageSources().playerAttack(player), 4);
					helper.assertTrue(dropsOf(helper).equals(List.of(part)), "must drop " + part + ", got " + dropsOf(helper) + where);
					entities(helper, EntityType.ITEM).forEach(ItemEntity::discard);
				}
				helper.assertTrue(car.seatCount() == 0 && !car.hasAxles() && !car.isRemoved(), "only the bottom must stay" + where);
			}
		}

		// Сиденью не нужны ни оси, ни кузов. Творческий режим его не тратит.
		player.setGameMode(GameType.CREATIVE);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(seatItem));
		clickSeat(car, player, 1);
		helper.assertTrue(car.hasSeat(1) && car.seatCount() == 1 && player.getMainHandItem().getCount() == 1, "creative must mount and keep the seat");
		car.discard();
		finish(helper, player);
	}

	/** Руль один, ставится до и после кузова, крышки при этом не трогает. Сохраняется и снимается после кузова, но раньше сидений. */
	@GameTest(template = "empty")
	public static void steeringWheelGoesInCabin(GameTestHelper helper) {
		Item steering = ModItems.STEERING_WHEEL.get();
		ServerPlayer player = carPlayer(helper, new ItemStack(ModItems.CAR_BOTTOM.get()));
		placeCar(helper, player);
		CarEntity car = cars(helper).get(0);
		Vec3 stand = new Vec3(3, 0, 1.4);
		Vec3 hoodSide = new Vec3(0.9, 0.4, 1.4);
		for (boolean bodyFirst : new boolean[] {false, true}) {
			String where = ", body first " + bodyFirst;
			for (Item part : List.of(ModItems.SEAT.get(), ModItems.CAR_BODY.get(), ModItems.CAR_HOOD.get()).subList(0, bodyFirst ? 3 : 1)) {
				player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(part));
				clickSeat(car, player, 1);
			}
			helper.assertTrue(car.seatCount() == 1 && car.hasHood() == bodyFirst && !car.hasSteeringWheel(), "car must be prepared" + where);
			AABB box = car.getBoundingBox();
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(steering, 2));
			clickCar(car, player, stand, hoodSide);
			helper.assertTrue(car.hasSteeringWheel() && !car.isHoodOpen() && player.getMainHandItem().getCount() == 1 && car.getBoundingBox().equals(box), "steering wheel must be mounted" + where);
			clickSeat(car, player, 1);
			helper.assertTrue(player.getMainHandItem().getCount() == 1, "second steering wheel must not be spent" + where);
			if (bodyFirst) {
				clickCar(car, player, stand, hoodSide);
				helper.assertTrue(car.isHoodOpen() && player.getMainHandItem().getCount() == 1, "with the wheel mounted the click must open the hood");
			}

			CompoundTag saved = new CompoundTag();
			helper.assertTrue(car.save(saved), "car must be saved");
			CarEntity loaded = new CarEntity(ModEntities.CAR.get(), helper.getLevel());
			loaded.load(saved);
			helper.assertTrue(loaded.hasSteeringWheel() && loaded.seatCount() == 1, "steering wheel must survive saving" + where);
			saved.remove("SteeringWheel");
			loaded = new CarEntity(ModEntities.CAR.get(), helper.getLevel());
			loaded.load(saved);
			helper.assertTrue(!loaded.hasSteeringWheel() && loaded.seatCount() == 1 && loaded.hasBody() == bodyFirst, "old cars must load without the steering wheel" + where);

			player.getInventory().clearContent();
			for (Item part : List.of(ModItems.CAR_HOOD.get(), ModItems.CAR_BODY.get(), steering, ModItems.SEAT.get()).subList(bodyFirst ? 0 : 2, 4)) {
				car.hurt(player.damageSources().playerAttack(player), 4);
				helper.assertTrue(dropsOf(helper).equals(List.of(part)), "must drop " + part + ", got " + dropsOf(helper) + where);
				entities(helper, EntityType.ITEM).forEach(ItemEntity::discard);
			}
			helper.assertTrue(!car.hasSteeringWheel() && car.seatCount() == 0 && !car.isRemoved(), "only the bottom must stay" + where);
		}
		player.setGameMode(GameType.CREATIVE);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(steering));
		clickSeat(car, player, 1);
		helper.assertTrue(car.hasSteeringWheel() && player.getMainHandItem().getCount() == 1, "creative must mount and keep the steering wheel");
		car.discard();
		finish(helper, player);
	}

	/** Лобовое стекло одно и ставится только в кузов. Сохраняется и снимается после двигателя, но раньше кузова. */
	@GameTest(template = "empty")
	public static void windshieldGoesInBody(GameTestHelper helper) {
		Item glass = ModItems.WINDSHIELD.get();
		ServerPlayer player = carPlayer(helper, new ItemStack(ModItems.CAR_BOTTOM.get()));
		placeCar(helper, player);
		CarEntity car = cars(helper).get(0);
		Vec3 front = new Vec3(0, 0, 3.5);
		Vec3 window = new Vec3(0, 0.5, 0.5);
		for (float yaw : new float[] {-90, 0, 90, 180}) {
			String where = ", yaw " + yaw;
			car.setYRot(yaw);
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.SEAT.get()));
			clickSeat(car, player, 1);
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(glass, 2));
			clickCar(car, player, front, window);
			helper.assertTrue(!car.hasWindshield() && player.getMainHandItem().getCount() == 2 && !player.isPassenger(), "windshield needs the body" + where);
			for (Item part : List.of(ModItems.CAR_BODY.get(), ModItems.ENGINE.get(), ModItems.CAR_HOOD.get())) {
				player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(part));
				clickSeat(car, player, 0);
			}
			helper.assertTrue(car.hasEngine() && car.hasHood(), "car must be prepared" + where);
			AABB box = car.getBoundingBox();
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(glass, 2));
			clickCar(car, player, front, window);
			helper.assertTrue(car.hasWindshield() && player.getMainHandItem().getCount() == 1 && car.getBoundingBox().equals(box) && !car.isHoodOpen(), "windshield must be mounted and keep the hood" + where);
			clickSeat(car, player, 1);
			helper.assertTrue(player.getMainHandItem().getCount() == 1 && !player.isPassenger(), "second windshield must not be spent" + where);

			CompoundTag saved = new CompoundTag();
			helper.assertTrue(car.save(saved), "car must be saved");
			CarEntity loaded = new CarEntity(ModEntities.CAR.get(), helper.getLevel());
			loaded.load(saved);
			helper.assertTrue(loaded.hasWindshield() && loaded.hasBody(), "windshield must survive saving" + where);
			saved.remove("Windshield");
			loaded = new CarEntity(ModEntities.CAR.get(), helper.getLevel());
			loaded.load(saved);
			helper.assertTrue(!loaded.hasWindshield() && loaded.hasBody() && loaded.seatCount() == 1, "old cars must load without the windshield" + where);

			player.getInventory().clearContent();
			clickSeat(car, player, 1);
			helper.assertTrue(car.seatOf(player) == 1, "windshield must not stop the player from sitting" + where);
			leave(player);
			for (Item part : List.of(ModItems.CAR_HOOD.get(), ModItems.ENGINE.get(), glass, ModItems.CAR_BODY.get(), ModItems.SEAT.get())) {
				car.hurt(player.damageSources().playerAttack(player), 4);
				helper.assertTrue(dropsOf(helper).equals(List.of(part)), "must drop " + part + ", got " + dropsOf(helper) + where);
				entities(helper, EntityType.ITEM).forEach(ItemEntity::discard);
			}
			helper.assertTrue(!car.hasWindshield() && !car.hasBody() && !car.isRemoved(), "only the bottom must stay" + where);
		}
		car.discard();
		finish(helper, player);
	}

	/** Заднее стекло одно, ставится только в кузов и не заменяет лобовое. Снимается после лобового, но раньше боковых. */
	@GameTest(template = "empty")
	public static void rearWindowGoesInBody(GameTestHelper helper) {
		Item glass = ModItems.REAR_WINDOW.get();
		ServerPlayer player = carPlayer(helper, new ItemStack(ModItems.CAR_BOTTOM.get()));
		placeCar(helper, player);
		CarEntity car = cars(helper).get(0);
		Vec3 back = new Vec3(0, 0, -3.5);
		Vec3 window = new Vec3(0, 0.5, -0.9);
		for (float yaw : new float[] {-90, 0, 90, 180}) {
			String where = ", yaw " + yaw;
			car.setYRot(yaw);
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.SEAT.get()));
			clickSeat(car, player, 2);
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(glass, 2));
			clickCar(car, player, back, window);
			helper.assertTrue(!car.hasRearWindow() && player.getMainHandItem().getCount() == 2 && !player.isPassenger(), "rear window needs the body" + where);
			for (Item part : List.of(ModItems.CAR_BODY.get(), ModItems.CAR_TRUNK.get(), ModItems.REAR_SIDE_WINDOW.get())) {
				player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(part));
				clickSeat(car, player, 2);
			}
			AABB box = car.getBoundingBox();
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(glass, 2));
			clickCar(car, player, back, window);
			helper.assertTrue(car.hasRearWindow() && !car.hasWindshield() && player.getMainHandItem().getCount() == 1 && car.getBoundingBox().equals(box) && !car.isTrunkOpen(), "rear window must be mounted and keep the trunk" + where);
			clickSeat(car, player, 2);
			helper.assertTrue(player.getMainHandItem().getCount() == 1 && !player.isPassenger(), "second rear window must not be spent" + where);
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.WINDSHIELD.get()));
			clickCar(car, player, back, window);
			helper.assertTrue(car.hasWindshield() && car.hasRearWindow() && player.getMainHandItem().isEmpty(), "both windows must fit together" + where);

			CompoundTag saved = new CompoundTag();
			helper.assertTrue(car.save(saved), "car must be saved");
			CarEntity loaded = new CarEntity(ModEntities.CAR.get(), helper.getLevel());
			loaded.load(saved);
			helper.assertTrue(loaded.hasRearWindow() && loaded.hasWindshield(), "rear window must survive saving" + where);
			saved.remove("RearWindow");
			loaded = new CarEntity(ModEntities.CAR.get(), helper.getLevel());
			loaded.load(saved);
			helper.assertTrue(!loaded.hasRearWindow() && loaded.hasWindshield() && loaded.hasBody(), "old cars must load without the rear window" + where);

			player.getInventory().clearContent();
			clickSeat(car, player, 2);
			helper.assertTrue(car.seatOf(player) == 2, "rear window must not stop the player from sitting" + where);
			leave(player);
			for (Item part : List.of(ModItems.CAR_TRUNK.get(), ModItems.WINDSHIELD.get(), glass, ModItems.REAR_SIDE_WINDOW.get(), ModItems.CAR_BODY.get(), ModItems.SEAT.get())) {
				car.hurt(player.damageSources().playerAttack(player), 4);
				helper.assertTrue(dropsOf(helper).equals(List.of(part)), "must drop " + part + ", got " + dropsOf(helper) + where);
				entities(helper, EntityType.ITEM).forEach(ItemEntity::discard);
			}
			helper.assertTrue(!car.hasRearWindow() && !car.hasBody() && !car.isRemoved(), "only the bottom must stay" + where);
		}
		car.discard();
		finish(helper, player);
	}

	/** Переднее и заднее боковые стёкла подходят обеим сторонам и встают на ту, по которой кликнули. Чужой проём не занимают. */
	@GameTest(template = "empty")
	public static void sideWindowsGoInBody(GameTestHelper helper) {
		Item front = ModItems.FRONT_SIDE_WINDOW.get();
		Item rear = ModItems.REAR_SIDE_WINDOW.get();
		ServerPlayer player = carPlayer(helper, new ItemStack(ModItems.CAR_BOTTOM.get()));
		placeCar(helper, player);
		CarEntity car = cars(helper).get(0);
		for (float yaw : new float[] {-90, 0, 90, 180}) {
			String where = ", yaw " + yaw;
			car.setYRot(yaw);
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.SEAT.get()));
			clickSeat(car, player, 1);
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(front, 3));
			clickSeat(car, player, 1);
			helper.assertTrue(car.sideWindowCount() == 0 && player.getMainHandItem().getCount() == 3 && !player.isPassenger(), "side windows need the body" + where);
			for (Item part : List.of(ModItems.CAR_BODY.get(), ModItems.WINDSHIELD.get(), ModItems.CAR_HOOD.get())) {
				player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(part));
				clickSeat(car, player, 0);
			}
			AABB box = car.getBoundingBox();
			// Клик по задней двери передним стеклом: встаёт спереди, но на этой же стороне.
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(front, 3));
			clickSeat(car, player, 3);
			helper.assertTrue(car.hasSideWindow(1) && car.sideWindowCount() == 1, "front window must go to the clicked side" + where);
			clickSeat(car, player, 0);
			helper.assertTrue(car.hasSideWindow(0) && car.sideWindowCount() == 2 && player.getMainHandItem().getCount() == 1, "the same window must fit the other side" + where);
			clickSeat(car, player, 2);
			helper.assertTrue(car.sideWindowCount() == 2 && player.getMainHandItem().getCount() == 1 && !player.isPassenger(), "front window must not go to the rear" + where);
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(rear, 3));
			clickSeat(car, player, 2);
			helper.assertTrue(car.hasSideWindow(2) && car.sideWindowCount() == 3, "rear window must go to the clicked side" + where);
			// Эта сторона занята: стекло встаёт на другую.
			clickSeat(car, player, 2);
			helper.assertTrue(car.hasSideWindow(3) && car.sideWindowCount() == 4 && player.getMainHandItem().getCount() == 1, "rear window must go to the free side" + where);
			clickSeat(car, player, 3);
			helper.assertTrue(player.getMainHandItem().getCount() == 1 && car.getBoundingBox().equals(box) && !car.isHoodOpen(), "fifth window must not be spent" + where);

			CompoundTag saved = new CompoundTag();
			helper.assertTrue(car.save(saved), "car must be saved");
			CarEntity loaded = new CarEntity(ModEntities.CAR.get(), helper.getLevel());
			loaded.load(saved);
			helper.assertTrue(loaded.sideWindowCount() == 4 && loaded.hasWindshield(), "side windows must survive saving" + where);
			saved.remove("SideWindows");
			loaded = new CarEntity(ModEntities.CAR.get(), helper.getLevel());
			loaded.load(saved);
			helper.assertTrue(loaded.sideWindowCount() == 0 && loaded.hasWindshield() && loaded.hasBody(), "old cars must load without side windows" + where);

			player.getInventory().clearContent();
			clickSeat(car, player, 1);
			helper.assertTrue(car.seatOf(player) == 1, "side windows must not stop the player from sitting" + where);
			leave(player);
			for (Item part : List.of(ModItems.CAR_HOOD.get(), ModItems.WINDSHIELD.get(), rear, rear, front, front, ModItems.CAR_BODY.get(), ModItems.SEAT.get())) {
				car.hurt(player.damageSources().playerAttack(player), 4);
				helper.assertTrue(dropsOf(helper).equals(List.of(part)), "must drop " + part + ", got " + dropsOf(helper) + where);
				entities(helper, EntityType.ITEM).forEach(ItemEntity::discard);
			}
			helper.assertTrue(car.sideWindowCount() == 0 && !car.hasBody() && !car.isRemoved(), "only the bottom must stay" + where);
		}
		car.discard();
		finish(helper, player);
	}

	/** Клик сажает на ближайшее свободное сиденье, глаза внутри салона. Выход – у своей двери. */
	@GameTest(template = "empty")
	public static void playersSitInCar(GameTestHelper helper) {
		ServerPlayer player = carPlayer(helper, new ItemStack(ModItems.CAR_BOTTOM.get()));
		placeCar(helper, player);
		CarEntity car = cars(helper).get(0);
		player.getInventory().clearContent();
		clickSeat(car, player, 1);
		helper.assertTrue(!player.isPassenger(), "without seats nobody can sit");
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.SEAT.get(), 4));
		for (int seat = 0; seat < 4; seat++) {
			clickSeat(car, player, seat);
		}
		helper.assertTrue(car.seatCount() == 4, "seats must be mounted");
		List<ServerPlayer> players = new ArrayList<>(List.of(player));
		while (players.size() < 5) {
			players.add(player(helper));
		}
		boolean body = false;
		for (float yaw : new float[] {-90, 0, 90, 180}) {
			// Повёрнутая машина накрыла бы тех, кто вышел из неё раньше, и кузов не встал бы.
			players.forEach(other -> other.setPos(helper.absoluteVec(new Vec3(0.5, 2, 0.5))));
			car.setYRot(yaw);
			if (yaw == 90) {
				player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.CAR_BODY.get()));
				clickSeat(car, player, 0);
				player.getInventory().clearContent();
				body = true;
			}
			helper.assertTrue(car.hasBody() == body, "body must be mounted for the second half");
			for (int seat : new int[] {2, 1, 3, 0}) {
				String where = "seat " + seat + ", yaw " + yaw;
				ServerPlayer rider = players.get(seat);
				clickSeat(car, rider, seat);
				helper.assertTrue(rider.getVehicle() == car && car.seatOf(rider) == seat, where + ": must sit here, got " + car.seatOf(rider));
				Vec3 place = rider.position().subtract(car.position()).yRot(yaw * Mth.DEG_TO_RAD);
				helper.assertTrue(Math.abs(place.x - CarEntity.seatX(seat)) < 0.01 && Math.abs(place.z - CarEntity.seatZ(seat)) < 0.2, where + ": wrong place " + place);
				double eyes = rider.getEyeY() - car.getY();
				helper.assertTrue(eyes > 0.9 && eyes < 1.15, where + ": eyes must be inside the cabin, got " + eyes);
				helper.assertTrue(Math.abs(Mth.wrapDegrees(rider.getYRot() - yaw)) < 0.01, where + ": must look forward");
			}
			clickSeat(car, players.get(4), 1);
			helper.assertTrue(!players.get(4).isPassenger() && car.getPassengers().size() == 4, "fifth player must not sit");
			for (int seat = 0; seat < 4; seat++) {
				ServerPlayer rider = players.get(seat);
				leave(rider);
				Vec3 place = rider.position().subtract(car.position()).yRot(yaw * Mth.DEG_TO_RAD);
				helper.assertTrue(!rider.isPassenger() && car.seatOf(rider) < 0 && place.x * CarEntity.seatX(seat) > 0 && Math.abs(place.y) < 1.0E-4
						&& !rider.getBoundingBox().intersects(car.getBoundingBox()), "seat " + seat + ", yaw " + yaw + ": must leave at the own door, got " + place);
			}
		}

		// Своя дверь заблокирована – выходит с другой стороны, заблокировано всё – на крышу.
		car.setYRot(0);
		for (int wall = 0; wall < 2; wall++) {
			clickSeat(car, player, 1);
			helper.assertTrue(car.seatOf(player) == 1, "driver must sit before the wall");
			for (int x = 0; x < 8; x++) {
				for (int z = 0; z < 8; z++) {
					boolean near = x >= 3 && x <= 4 && z >= 2 && z <= 5;
					if (!near && (wall == 1 || x > 4)) {
						for (int y = 2; y < 5; y++) {
							helper.setBlock(new BlockPos(x, y, z), Blocks.STONE);
						}
					}
				}
			}
			leave(player);
			Vec3 place = player.position().subtract(car.position());
			helper.assertTrue(wall == 0 ? place.x < -1 && Math.abs(place.y) < 1.0E-4 : Math.abs(place.y - car.getBoundingBox().getYsize()) < 1.0E-4, "wall " + wall + ": wrong exit " + place);
		}
		players.subList(1, 5).forEach(other -> other.server.getPlayerList().remove(other));
		car.discard();
		finish(helper, player);
	}

	/** Сборка и крышки важнее посадки, посадка не мешает сборке, место помнится после сохранения, снятое сиденье высаживает. */
	@GameTest(template = "empty")
	public static void sittingAndBuilding(GameTestHelper helper) {
		ServerPlayer player = carPlayer(helper, new ItemStack(ModItems.CAR_BOTTOM.get()));
		placeCar(helper, player);
		CarEntity car = cars(helper).get(0);
		ServerPlayer builder = player(helper);
		for (int seat : new int[] {0, 1, 2}) {
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.SEAT.get()));
			clickSeat(car, player, seat);
		}
		// Деталь в любой руке: игрок собирает машину, а не садится.
		player.getInventory().clearContent();
		for (InteractionHand hand : InteractionHand.values()) {
			player.setItemInHand(hand, new ItemStack(ModItems.CAR_HOOD.get()));
			clickSeat(car, player, 2);
			helper.assertTrue(!player.isPassenger(), "must not sit with a part in " + hand);
			player.setItemInHand(hand, ItemStack.EMPTY);
		}
		player.setShiftKeyDown(true);
		clickSeat(car, player, 2);
		helper.assertTrue(!player.isPassenger(), "must not sit while sneaking");
		player.setShiftKeyDown(false);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND, 3));
		clickSeat(car, player, 2);
		helper.assertTrue(car.seatOf(player) == 2 && player.getMainHandItem().getCount() == 3, "must sit with an ordinary item and keep it");

		// Второй игрок достраивает машину вокруг сидящего.
		double before = player.getY();
		for (Item part : List.of(ModItems.CAR_AXLES.get(), ModItems.WHEEL.get(), ModItems.CAR_BODY.get(), ModItems.CAR_HOOD.get())) {
			int count = part == ModItems.WHEEL.get() ? 4 : 1;
			builder.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(part, count));
			for (int i = 0; i < count; i++) {
				clickWheel(car, builder, i);
			}
			helper.assertTrue(builder.getMainHandItem().isEmpty(), part + " must be mounted around the rider");
		}
		car.positionRider(player);
		helper.assertTrue(car.hasHood() && Math.abs(player.getY() - before - CarEntity.WHEELS_LIFT) < 1.0E-4, "rider must rise with the car");
		clickCar(car, builder, new Vec3(3, 0, 1.4), new Vec3(0.9, 0.4, 1.4));
		helper.assertTrue(car.isHoodOpen() && !builder.isPassenger(), "click on the hood must open it, not seat the player");

		CompoundTag saved = new CompoundTag();
		helper.assertTrue(car.save(saved), "car must be saved");
		leave(player);
		CarEntity loaded = new CarEntity(ModEntities.CAR.get(), helper.getLevel());
		loaded.load(saved);
		helper.assertTrue(player.startRiding(loaded, true) && loaded.seatOf(player) == 2, "must return to the same seat, got " + loaded.seatOf(player));
		leave(player);
		helper.assertTrue(player.startRiding(loaded) && loaded.seatOf(player) == CarEntity.DRIVER_SEAT, "without a click the driver's seat comes first");
		leave(player);

		clickSeat(car, player, 2);
		clickSeat(car, builder, 1);
		helper.assertTrue(car.seatOf(player) == 2 && car.seatOf(builder) == 1, "both must sit");
		// Бьёт не пассажир: капот, кузов, затем заднее сиденье вместе с сидящим.
		ServerPlayer breaker = player(helper);
		for (int hit = 0; hit < 3; hit++) {
			helper.assertTrue(player.isPassenger(), "must sit until the seat is taken off");
			car.hurt(player.damageSources().playerAttack(breaker), 4);
		}
		helper.assertTrue(!car.hasBody() && car.seatCount() == 2 && !player.isPassenger() && car.seatOf(builder) == 1, "only the rider of the removed seat must leave");
		leave(builder);
		for (ServerPlayer other : List.of(builder, breaker)) {
			other.server.getPlayerList().remove(other);
		}
		entities(helper, EntityType.ITEM).forEach(ItemEntity::discard);
		car.discard();
		finish(helper, player);
	}

	/** Газ, тормоз, задний ход и руль. Едет только водитель и только на собранной машине. */
	@GameTest(template = "empty")
	public static void carDrives(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		arena(helper, Blocks.STONE);
		for (float yaw : new float[] {0, -90, 37, 200}) {
			String where = ", yaw " + yaw;
			CarEntity car = carInArena(helper, yaw, "Engine");
			helper.assertTrue(player.startRiding(car, true) && car.seatOf(player) == CarEntity.DRIVER_SEAT, "driver must sit" + where);
			Vec3 start = car.position();
			drive(car, player, 1, 0, 40);
			helper.assertTrue(car.position().equals(start), "must not drive without the engine" + where);
			leave(player);

			car = carInArena(helper, yaw, "");
			player.startRiding(car, true);
			drive(car, player, 0, 1, 20);
			helper.assertTrue(car.position().equals(start) && car.getYRot() == yaw, "must not turn in place" + where);
			drive(car, player, 0, 0, 10);
			drive(car, player, 1, 0, 25);
			Vec3 path = car.position().subtract(start).yRot(yaw * Mth.DEG_TO_RAD);
			helper.assertTrue(path.z > 4 && Math.abs(path.x) < 0.01 && Math.abs(path.y) < 1.0E-4 && car.getSpeed() > 0.4 && car.getSpeed() <= CAR_SPEED_LIMIT, "must drive straight ahead, got " + path + where);
			player.zza = 0;
			helper.assertTrue(Math.abs(player.getEyeY() - car.getY() - CarEntity.RIDER_EYES - CarEntity.WHEELS_LIFT) < 1.0E-4 && player.position().distanceTo(car.position()) < 2, "driver must move with the car" + where);
			drive(car, player, -1, 0, 12);
			helper.assertTrue(Math.abs(car.getSpeed()) < 0.05, "must brake, got " + car.getSpeed() + where);
			Vec3 stop = car.position();
			drive(car, player, -1, 0, 20);
			helper.assertTrue(car.position().subtract(stop).yRot(yaw * Mth.DEG_TO_RAD).z < -2 && car.getSpeed() >= -0.2501, "must drive back slowly" + where);
			leave(player);

			for (int side : new int[] {1, -1}) {
				car = carInArena(helper, yaw, "");
				player.startRiding(car, true);
				drive(car, player, 1, side, 20);
				float turn = Mth.wrapDegrees(car.getYRot() - yaw);
				helper.assertTrue(turn * side < -15, "A must turn left and D right, got " + turn + where);
				helper.assertTrue(Math.abs(Mth.wrapDegrees(player.getYRot() - car.getYRot())) <= 105.01, "driver must turn with the car" + where);
				double speed = car.getSpeed();
				leave(player);
				Vec3 left = car.position();
				drive(car, player, 1, 0, 20);
				helper.assertTrue(speed > 0.3 && car.getSpeed() == 0 && car.position().distanceTo(left) < 2, "car without a driver must stop" + where);
			}
			car = carInArena(helper, yaw, "");
			ServerPlayer driver = player(helper);
			driver.startRiding(car, true);
			player.startRiding(car, true);
			drive(car, player, 1, 0, 20);
			helper.assertTrue(car.seatOf(player) != CarEntity.DRIVER_SEAT && car.position().equals(start), "passenger must not drive" + where);
			leave(player);
			leave(driver);
			driver.server.getPlayerList().remove(driver);
		}
		arena(helper, Blocks.AIR);
		finish(helper, player);
	}

	/** Четыре древесных угля в источнике 2x2 и пустое ведро дают топливо. Меньше угля, другой уголь или неполный источник – обычная вода. */
	@GameTest(template = "empty")
	public static void fuelIsBrewed(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		Item fuel = ModItems.FUEL_BUCKET.get();
		pool(helper, 4);
		for (int corner = 0; corner < 4; corner++) {
			charcoal(helper, Items.CHARCOAL, 1, 1, 2);
			scoop(helper, player, new ItemStack(Items.BUCKET), corner);
			helper.assertTrue(player.getMainHandItem().is(fuel) && sources(helper) == 4 && dropsOf(helper).isEmpty(), "4 charcoal must give fuel, spend the charcoal and keep the water, corner " + corner + ", got " + player.getMainHandItem());
		}
		// Лишний уголь остаётся, вёдра из стопки тратятся по одному.
		charcoal(helper, Items.CHARCOAL, 9);
		scoop(helper, player, new ItemStack(Items.BUCKET, 16), 0);
		helper.assertTrue(player.getMainHandItem().is(Items.BUCKET) && player.getMainHandItem().getCount() == 15 && player.getInventory().countItem(fuel) == 1, "one bucket of the stack must be filled");
		scoop(helper, player, new ItemStack(Items.BUCKET), 3);
		List<ItemEntity> rest = entities(helper, EntityType.ITEM);
		helper.assertTrue(player.getMainHandItem().is(fuel) && rest.size() == 1 && rest.get(0).getItem().getCount() == 1, "9 charcoal must give 2 buckets and leave 1");
		// Оставшегося угля мало: ведро наполняется водой, как обычно.
		scoop(helper, player, new ItemStack(Items.BUCKET), 0);
		helper.assertTrue(player.getMainHandItem().is(Items.WATER_BUCKET) && sources(helper) == 3 && dropsOf(helper).size() == 1, "1 charcoal must give plain water");
		rest.forEach(ItemEntity::discard);

		pool(helper, 4);
		charcoal(helper, Items.COAL, 4);
		scoop(helper, player, new ItemStack(Items.BUCKET), 0);
		helper.assertTrue(player.getMainHandItem().is(Items.WATER_BUCKET), "plain coal must not give fuel");
		entities(helper, EntityType.ITEM).forEach(ItemEntity::discard);
		pool(helper, 3);
		charcoal(helper, Items.CHARCOAL, 4);
		scoop(helper, player, new ItemStack(Items.BUCKET), 0);
		helper.assertTrue(player.getMainHandItem().is(Items.WATER_BUCKET) && dropsOf(helper).size() == 1, "3 water sources must not give fuel");

		pool(helper, 4);
		player.setGameMode(GameType.CREATIVE);
		player.getInventory().clearContent();
		scoop(helper, player, new ItemStack(Items.BUCKET), 0);
		helper.assertTrue(player.getMainHandItem().is(Items.BUCKET) && player.getInventory().countItem(fuel) == 1 && dropsOf(helper).isEmpty(), "creative player must get fuel too");
		pool(helper, 0);
		finish(helper, player);
	}

	/** Каменная площадка с ямой 2x2, в ней столько источников воды. */
	private static void pool(GameTestHelper helper, int water) {
		for (int x = 0; x < 8; x++) {
			for (int z = 0; z < 8; z++) {
				helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
				helper.setBlock(new BlockPos(x, 2, z), Blocks.STONE);
			}
		}
		for (int i = 0; i < water; i++) {
			helper.setBlock(new BlockPos(3 + i % 2, 2, 3 + i / 2), Blocks.WATER);
		}
	}

	private static int sources(GameTestHelper helper) {
		return (int) IntStream.range(0, 4).filter(i -> helper.getBlockState(new BlockPos(3 + i % 2, 2, 3 + i / 2)).getFluidState().isSource()).count();
	}

	private static void charcoal(GameTestHelper helper, Item coal, int... stacks) {
		for (int i = 0; i < stacks.length; i++) {
			Vec3 place = helper.absoluteVec(new Vec3(3.5 + i % 2, 2.7, 3.5 + i / 2));
			helper.getLevel().addFreshEntity(new ItemEntity(helper.getLevel(), place.x, place.y, place.z, new ItemStack(coal, stacks[i])));
		}
	}

	/** Черпает ведром из угла бассейна, как настоящий правый клик. */
	private static void scoop(GameTestHelper helper, ServerPlayer player, ItemStack bucket, int corner) {
		player.getInventory().clearContent();
		player.setItemInHand(InteractionHand.MAIN_HAND, bucket);
		player.moveTo(helper.absoluteVec(new Vec3(4, 3, 1.5)));
		player.lookAt(EntityAnchorArgument.Anchor.EYES, helper.absoluteVec(new Vec3(3.5 + corner % 2, 2.8, 3.5 + corner / 2)));
		player.gameMode.useItem(player, helper.getLevel(), bucket, InteractionHand.MAIN_HAND);
	}

	/** Ведро заливается в машину с двигателем, топливо тратится только на газу, без него машина докатывается и стоит. */
	@GameTest(template = "empty")
	public static void carNeedsFuel(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		arena(helper, Blocks.STONE);
		Item fuel = ModItems.FUEL_BUCKET.get();
		CarEntity car = carInArena(helper, 0, "Engine");
		float before = car.getFuel();
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(fuel));
		clickSeat(car, player, 1);
		helper.assertTrue(car.getFuel() == before && player.getMainHandItem().is(fuel) && !player.isPassenger(), "no engine: fuel must not be spent");

		for (float yaw : new float[] {0, 130}) {
			String where = ", yaw " + yaw;
			car = carInArena(helper, yaw, "Fuel");
			Vec3 start = car.position();
			player.getInventory().clearContent();
			player.startRiding(car, true);
			drive(car, player, 1, 0, 30);
			drive(car, player, -1, 0, 30);
			helper.assertTrue(car.position().equals(start) && car.getFuel() == 0, "must not drive without fuel" + where);
			leave(player);
			for (int bucket = 1; bucket <= 4; bucket++) {
				player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(fuel));
				clickSeat(car, player, bucket - 1);
				helper.assertTrue(car.getFuel() == bucket * CarEntity.FUEL_BUCKET && player.getMainHandItem().is(Items.BUCKET) && !player.isPassenger(), "bucket " + bucket + " must fill the tank and come back empty" + where);
			}
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(fuel));
			clickSeat(car, player, 1);
			helper.assertTrue(car.getFuel() == CarEntity.TANK && player.getMainHandItem().is(fuel) && !player.isPassenger(), "full tank must not take the bucket" + where);

			player.getInventory().clearContent();
			player.startRiding(car, true);
			drive(car, player, 1, 0, 25);
			double way = car.position().distanceTo(start);
			float left = car.getFuel();
			helper.assertTrue(way > 4 && Math.abs(CarEntity.TANK - left - way) < 0.1, "fuel must be spent by distance: " + way + " blocks, left " + left + where);
			Vec3 rolling = car.position();
			drive(car, player, 0, 0, 5);
			drive(car, player, -1, 0, 5);
			helper.assertTrue(car.getFuel() == left && car.position().distanceTo(rolling) > 1, "rolling and braking must be free" + where);
			leave(player);

			CompoundTag saved = new CompoundTag();
			helper.assertTrue(car.save(saved), "car must be saved");
			CarEntity loaded = new CarEntity(ModEntities.CAR.get(), helper.getLevel());
			loaded.load(saved);
			helper.assertTrue(loaded.getFuel() == left, "fuel must survive saving" + where);
			saved.remove("Fuel");
			loaded = new CarEntity(ModEntities.CAR.get(), helper.getLevel());
			loaded.load(saved);
			helper.assertTrue(loaded.getFuel() == 0 && loaded.hasEngine() && loaded.hasBody(), "old cars must load with an empty tank" + where);

			// Три блока пути: топливо кончается на ходу.
			car = carInArena(helper, yaw, "Fuel");
			car.saveWithoutId(saved = new CompoundTag());
			saved.putFloat("Fuel", 3);
			car.load(saved);
			player.startRiding(car, true);
			drive(car, player, 1, 0, 100);
			way = car.position().distanceTo(start);
			helper.assertTrue(car.getFuel() == 0 && car.getSpeed() == 0 && way > 4 && way < 15, "must roll to a stop without fuel, got " + way + where);
			leave(player);
		}
		arena(helper, Blocks.AIR);
		finish(helper, player);
	}

	/** Стена останавливает, на блок машина заезжает, с края падает, моба отталкивает. Случайная езда между столбами никогда не заводит в блок. */
	@GameTest(template = "empty", timeoutTicks = 1200)
	public static void carMeetsObstacles(GameTestHelper helper) {
		// Площадка далеко: пока участок мира не загружен полностью, игра не находит в нём мобов.
		BlockPos middle = arenaFloor(helper).offset(0, 0, 150);
		for (int x = -32; x <= 32; x += 16) {
			for (int z = -32; z <= 32; z += 16) {
				helper.getLevel().setChunkForced(middle.getX() + x >> 4, middle.getZ() + z >> 4, true);
			}
		}
		helper.startSequence()
				.thenWaitUntil(() -> helper.assertTrue(helper.getLevel().isPositionEntityTicking(middle.offset(0, 0, -16)) && helper.getLevel().isPositionEntityTicking(middle), "arena is not loaded"))
				.thenExecute(() -> meetObstacles(helper));
	}

	private static void meetObstacles(GameTestHelper helper) {
		ServerPlayer player = player(helper);
		BlockPos middle = arenaFloor(helper).offset(0, 0, 150);
		arena(helper, middle, Blocks.STONE);
		var level = helper.getLevel();
		for (int height = 1; height <= 2; height++) {
			for (int x = -4; x <= 4; x++) {
				for (int z = 7; z <= 9; z++) {
					for (int y = 1; y <= height; y++) {
						level.setBlockAndUpdate(middle.offset(x, y, z), Blocks.STONE.defaultBlockState());
					}
				}
			}
			CarEntity car = carAt(helper, middle, 0, "");
			player.startRiding(car, true);
			double ground = car.getY();
			drive(car, player, 1, 0, 24);
			if (height == 1) {
				helper.assertTrue(Math.abs(car.getY() - ground - 1) < 1.0E-4, "must climb one block, got " + (car.getY() - ground));
				drive(car, player, 1, 0, 22);
				helper.assertTrue(Math.abs(car.getY() - ground) < 1.0E-4, "must come down behind the step, got " + (car.getY() - ground));
			} else {
				double nose = car.getZ() + CarEntity.LENGTH / 2 - middle.getZ();
				helper.assertTrue(car.getY() == ground && nose > 6.8 && nose < 7.1 && car.getSpeed() == 0, "wall must stop the car, nose at " + nose);
				drive(car, player, -1, 0, 20);
				helper.assertTrue(car.getZ() + CarEntity.LENGTH / 2 - middle.getZ() < nose - 1, "must back off from the wall");
			}
			leave(player);
		}

		// Моб на пути: отталкивается и остаётся цел.
		CarEntity ram = carAt(helper, middle, 180, "");
		var pig = EntityType.PIG.create(level);
		pig.setPos(ram.position().add(0, 0, -6));
		level.addFreshEntity(pig);
		player.startRiding(ram, true);
		float health = pig.getHealth();
		boolean pushed = false;
		for (int tick = 0; tick < 25; tick++) {
			drive(ram, player, 1, 0, 1);
			pushed |= pig.getDeltaMovement().z < -0.3;
			pig.tick();
		}
		helper.assertTrue(pushed && pig.getHealth() == health && pig.isAlive(), "pig must be pushed and not hurt: pushed " + pushed + ", health " + pig.getHealth() + "/" + health + ", pig " + pig.position().subtract(Vec3.atLowerCornerOf(middle)) + ", car " + ram.position().subtract(Vec3.atLowerCornerOf(middle)) + ", found " + level.getEntities(ram, pig.getBoundingBox().inflate(1)));
		pig.discard();
		leave(player);

		RandomSource random = RandomSource.create(7);
		for (int pillar = 0; pillar < 25; pillar++) {
			BlockPos pos = middle.offset(random.nextInt(37) - 18, 1, random.nextInt(37) - 18);
			if (pos.distSqr(middle) > 30) {
				level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
				if (random.nextBoolean()) {
					level.setBlockAndUpdate(pos.above(), Blocks.STONE.defaultBlockState());
				}
			}
		}
		CarEntity car = carAt(helper, middle, 0, "");
		player.startRiding(car, true);
		double way = 0;
		float gas = 1;
		float wheel = 0;
		for (int tick = 0; tick < 4000; tick++) {
			if (tick % 15 == 0) {
				gas = random.nextInt(4) == 0 ? -1 : 1;
				wheel = random.nextInt(3) - 1;
			}
			Vec3 before = car.position();
			drive(car, player, gas, wheel, 1);
			way += car.position().distanceTo(before);
			helper.assertTrue(car.isClearOfBlocks(), "car is inside a block on tick " + tick + " at " + car.position().subtract(Vec3.atLowerCornerOf(middle)) + ", yaw " + car.getYRot());
			helper.assertTrue(car.getY() > middle.getY() + 0.99 && Math.abs(car.getX() - middle.getX()) < 21 && Math.abs(car.getZ() - middle.getZ()) < 21, "car must stay in the arena");
		}
		LogUtils.getLogger().info("CW random driving: {} blocks", way);
		helper.assertTrue(way > 200, "car must really drive, got " + way);
		leave(player);

		// С края площадки машина падает.
		arena(helper, middle, Blocks.AIR);
		double top = car.getY();
		drive(car, player, 0, 0, 20);
		helper.assertTrue(car.getY() < top - 3, "car must fall without the ground");
		finish(helper, player);
	}

	private static final double CAR_SPEED_LIMIT = 0.8001;
	/** Площадка в небе, выше гор и остальных тестов: машине нужно больше места, чем есть в обычном тесте. */
	private static BlockPos arenaFloor(GameTestHelper helper) {
		return helper.absolutePos(BlockPos.ZERO).atY(200);
	}

	private static void arena(GameTestHelper helper, Block block) {
		arena(helper, arenaFloor(helper), block);
	}

	/** Пол 41x41 и борт высотой три блока. Воздух вместо камня убирает всё, что внутри. */
	private static void arena(GameTestHelper helper, BlockPos middle, Block block) {
		for (int x = -20; x <= 20; x++) {
			for (int z = -20; z <= 20; z++) {
				boolean wall = Math.abs(x) == 20 || Math.abs(z) == 20;
				for (int y = 0; y <= 3; y++) {
					if (y == 0 || wall || block == Blocks.AIR) {
						helper.getLevel().setBlock(middle.offset(x, y, z), block.defaultBlockState(), 2);
					}
				}
			}
		}
	}

	private static CarEntity carInArena(GameTestHelper helper, float yaw, String without) {
		return carAt(helper, arenaFloor(helper), yaw, without);
	}

	/** Собранная машина на полу площадки. Деталь without не поставлена. */
	private static CarEntity carAt(GameTestHelper helper, BlockPos floor, float yaw, String without) {
		CarEntity car = new CarEntity(ModEntities.CAR.get(), helper.getLevel());
		CompoundTag parts = new CompoundTag();
		for (String part : List.of("Body", "Axles", "Engine", "SteeringWheel")) {
			parts.putBoolean(part, !part.equals(without));
		}
		parts.putFloat("Fuel", without.equals("Fuel") ? 0 : CarEntity.TANK);
		parts.putByte("Wheels", (byte) 15);
		parts.putByte("Seats", (byte) 15);
		CompoundTag tag = new CompoundTag();
		car.saveWithoutId(tag);
		car.load(tag.merge(parts));
		car.setPos(floor.getX() + 0.5, floor.getY() + 1, floor.getZ() + 0.5);
		car.setYRot(yaw);
		// Один тик, чтобы машина почувствовала землю.
		car.tick();
		return car;
	}

	/** Держит клавиши столько тиков. Вперёд и влево – больше нуля. */
	private static void drive(DrivableEntity car, ServerPlayer player, float gas, float wheel, int ticks) {
		for (int tick = 0; tick < ticks; tick++) {
			player.zza = gas;
			player.xxa = wheel;
			car.tick();
			if (player.getVehicle() == car) {
				car.positionRider(player);
			}
		}
	}

	/** Выходит из машины и ждёт три секунды: раньше игра не даёт снова сесть. */
	private static void leave(ServerPlayer player) {
		player.stopRiding();
		for (int tick = 0; tick < 60; tick++) {
			player.baseTick();
		}
	}

	/** Клик по борту напротив сиденья. */
	private static void clickSeat(CarEntity car, ServerPlayer player, int seat) {
		float x = Math.signum(CarEntity.seatX(seat));
		float z = CarEntity.seatZ(seat);
		clickCar(car, player, new Vec3(x * 3, 0, z), new Vec3(x * 0.95, 0.2, z));
	}

	/** Клик по колесу или его ступице сбоку машины. */
	private static void clickWheel(CarEntity car, ServerPlayer player, int wheel) {
		float x = Math.signum(CarEntity.wheelX(wheel));
		float z = CarEntity.wheelZ(wheel);
		clickCar(car, player, new Vec3(x * 3, 0, z), new Vec3(x * 0.95, 0.2, z));
	}

	/** Машина после сохранения и загрузки та же. */
	private static void checkLoaded(GameTestHelper helper, CarEntity car) {
		CompoundTag saved = new CompoundTag();
		helper.assertTrue(car.save(saved), "car must be saved");
		CarEntity loaded = new CarEntity(ModEntities.CAR.get(), helper.getLevel());
		loaded.load(saved);
		helper.assertTrue(loaded.hasBody() == car.hasBody() && loaded.hasHood() == car.hasHood() && loaded.hasTrunk() == car.hasTrunk(), "parts must survive saving");
		// Машины из прежней версии мода: меток крышек нет, кузов остаётся.
		saved.remove("Hood");
		saved.remove("Trunk");
		loaded = new CarEntity(ModEntities.CAR.get(), helper.getLevel());
		loaded.load(saved);
		helper.assertTrue(loaded.hasBody() && !loaded.hasHood() && !loaded.hasTrunk(), "old cars must keep the body");
	}

	/** Каменный пол и игрок перед ним лицом на юг. */
	private static ServerPlayer carPlayer(GameTestHelper helper, ItemStack stack) {
		for (int x = 0; x < 8; x++) {
			for (int z = 0; z < 8; z++) {
				helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
			}
		}
		ServerPlayer player = player(helper);
		player.moveTo(helper.absoluteVec(new Vec3(4, 2, 1)));
		player.setYRot(0);
		player.setItemInHand(InteractionHand.MAIN_HAND, stack);
		return player;
	}

	private static void placeCar(GameTestHelper helper, ServerPlayer player) {
		BlockHitResult hit = new BlockHitResult(helper.absoluteVec(new Vec3(4.2, 2, 4.2)), Direction.UP, helper.absolutePos(new BlockPos(4, 1, 4)), false);
		player.getMainHandItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
	}

	private static <T extends Entity> List<T> entities(GameTestHelper helper, EntityType<T> type) {
		AABB area = new AABB(helper.absoluteVec(Vec3.ZERO), helper.absoluteVec(new Vec3(8, 8, 8)));
		return new ArrayList<>(helper.getLevel().getEntities(type, area, entity -> true));
	}

	private static List<CarEntity> cars(GameTestHelper helper) {
		return entities(helper, ModEntities.CAR.get());
	}

	private static List<Item> dropsOf(GameTestHelper helper) {
		return entities(helper, EntityType.ITEM).stream().map(item -> item.getItem().getItem()).toList();
	}

	private static Map<Item, Integer> everything(ServerPlayer player, CarWorkbenchMenu menu) {
		Map<Item, Integer> items = contents(player, menu);
		drops(player).forEach(item -> items.merge(item.getItem().getItem(), item.getItem().getCount(), Integer::sum));
		return items;
	}

	/** Случайные клики могут сами собрать детали из слитков, поэтому считаем их железом: брус 3, багажник 4, капот 5. */
	private static Map<Item, Integer> ironPartsAsIron(Map<Item, Integer> items) {
		Map.of(ModItems.IRON_BEAM.get(), 3, ModItems.CAR_TRUNK.get(), 4, ModItems.CAR_HOOD.get(), 5).forEach((part, iron) -> {
			Integer count = items.remove(part);
			if (count != null) {
				items.merge(Items.IRON_INGOT, count * iron, Integer::sum);
			}
		});
		return items;
	}

	/** Изделия в пересчёте на сырьё: колесо = 4 чёрной шерсти + 1 железо, брус, багажник и капот = 3, 4 и 5 железа, 4 глины = 1 камень. */
	private static Map<String, Integer> balance(ServerPlayer player, CarWorkbenchMenu menu) {
		Map<Item, Integer> items = ironPartsAsIron(everything(player, menu));
		int wheels = items.getOrDefault(ModItems.WHEEL.get(), 0);
		return Map.of("wool", items.getOrDefault(Items.BLACK_WOOL, 0) + wheels * 4,
				"iron", items.getOrDefault(Items.IRON_INGOT, 0) + wheels,
				"stone", items.getOrDefault(Items.STONE, 0) * 4 + items.getOrDefault(Items.CLAY_BALL, 0),
				"buckets", items.getOrDefault(Items.WATER_BUCKET, 0) + items.getOrDefault(Items.BUCKET, 0),
				"dirt", items.getOrDefault(Items.DIRT, 0));
	}

	/** Железо в центре, чёрная шерсть крестом вокруг, углы пустые. */
	private static void placeWheel(CarWorkbenchMenu menu, int left, int top, int count) {
		for (int cell : new int[] {1, 3, 4, 5, 7}) {
			int slot = CarWorkbenchMenu.GRID_START + left + cell % 3 + (top + cell / 3) * 12;
			menu.getSlot(slot).set(new ItemStack(cell == 4 ? Items.IRON_INGOT : Items.BLACK_WOOL, count));
		}
	}

	private static void clearGrid(CarWorkbenchMenu menu) {
		fill(menu, CarWorkbenchMenu.GRID_START, menu.layout().gridEnd(), ItemStack.EMPTY);
	}

	private static int gridCount(CarWorkbenchMenu menu) {
		return count(menu, CarWorkbenchMenu.GRID_START, menu.layout().gridEnd());
	}

	private static ItemStack result(CarWorkbenchMenu menu) {
		return menu.getSlot(CarWorkbenchMenu.RESULT_SLOT).getItem();
	}

	private static CarCraftingRecipe parse(String... pattern) {
		return ModRecipes.CAR_CRAFTING_SERIALIZER.get().fromJson(new ResourceLocation("test:recipe"), recipeJson("carworkbench:car_crafting", pattern));
	}

	private static JsonObject recipeJson(String type, String... pattern) {
		JsonObject json = JsonParser.parseString("{\"key\":{\"X\":{\"item\":\"minecraft:iron_ingot\"}},\"result\":{\"item\":\"minecraft:stone\"}}").getAsJsonObject();
		json.addProperty("type", type);
		JsonArray rows = new JsonArray();
		List.of(pattern).forEach(rows::add);
		json.add("pattern", rows);
		return json;
	}

	private static final BlockPos WORKBENCH = new BlockPos(3, 2, 3);

	/** Настоящий серверный игрок в выживании рядом с верстаком. */
	private static ServerPlayer player(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		UUID id = UUID.randomUUID();
		ServerPlayer player = new ServerPlayer(server, helper.getLevel(), new GameProfile(id, "test-" + id.toString().substring(0, 8)));
		// Канал-заглушка: пакеты игроку уходят в память.
		Connection connection = new Connection(PacketFlow.SERVERBOUND);
		new EmbeddedChannel(connection);
		server.getPlayerList().placeNewPlayer(connection, player);
		player.setGameMode(GameType.SURVIVAL);
		player.getInventory().clearContent();
		return player;
	}

	/** Открывает окно так же, как правый клик по блоку. */
	private static CarWorkbenchMenu open(GameTestHelper helper, ServerPlayer player) {
		return open(helper, player, ModBlocks.CAR_WORKBENCH.get());
	}

	private static CarWorkbenchMenu open(GameTestHelper helper, ServerPlayer player, Block block) {
		helper.setBlock(WORKBENCH, block);
		BlockPos pos = helper.absolutePos(WORKBENCH);
		player.moveTo(pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5);
		helper.getBlockState(WORKBENCH).use(helper.getLevel(), player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false));
		helper.assertTrue(player.containerMenu instanceof CarWorkbenchMenu, "right click must open the window");
		return (CarWorkbenchMenu) player.containerMenu;
	}

	private static void finish(GameTestHelper helper, ServerPlayer player) {
		drops(player).forEach(ItemEntity::discard);
		player.getInventory().clearContent();
		player.closeContainer();
		player.server.getPlayerList().remove(player);
		helper.succeed();
	}

	private static void fill(CarWorkbenchMenu menu, int from, int to, ItemStack stack) {
		for (int slot = from; slot < to; slot++) {
			menu.getSlot(slot).set(stack.copy());
		}
	}

	private static int count(CarWorkbenchMenu menu, int from, int to) {
		return IntStream.range(from, to).map(slot -> menu.getSlot(slot).getItem().getCount()).sum();
	}

	private static int total(ServerPlayer player) {
		return contents(player, null).values().stream().mapToInt(Integer::intValue).sum();
	}

	private static Map<Item, Integer> contents(ServerPlayer player, CarWorkbenchMenu menu) {
		Map<Item, Integer> result = new HashMap<>();
		List<ItemStack> stacks = new ArrayList<>();
		for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
			stacks.add(player.getInventory().getItem(slot));
		}
		if (menu != null) {
			stacks.add(menu.getCarried());
			IntStream.range(CarWorkbenchMenu.GRID_START, menu.layout().gridEnd()).forEach(slot -> stacks.add(menu.getSlot(slot).getItem()));
		}
		stacks.stream().filter(stack -> !stack.isEmpty()).forEach(stack -> result.merge(stack.getItem(), stack.getCount(), Integer::sum));
		return result;
	}

	private static List<ItemEntity> drops(ServerPlayer player) {
		return player.level().getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().inflate(3));
	}

	private static int dropped(ServerPlayer player) {
		return drops(player).stream().mapToInt(item -> item.getItem().getCount()).sum();
	}

	/** Настоящий поиск рецепта обычного верстака. */
	private static ItemStack craft(GameTestHelper helper, boolean full) {
		Item[] items = new Item[9];
		Arrays.fill(items, Items.IRON_INGOT);
		items[4] = Items.CRAFTING_TABLE;
		if (!full) {
			items[8] = Items.AIR;
		}
		return craft(helper, items);
	}

	private static ItemStack craft(GameTestHelper helper, Item... items) {
		TransientCraftingContainer grid = new TransientCraftingContainer(new NoMenu(), 3, 3);
		for (int slot = 0; slot < 9; slot++) {
			grid.setItem(slot, new ItemStack(items[slot]));
		}
		return helper.getLevel().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, grid, helper.getLevel())
				.map(recipe -> recipe.assemble(grid, helper.getLevel().registryAccess())).orElse(ItemStack.EMPTY);
	}

	private static final class NoMenu extends AbstractContainerMenu {
		private NoMenu() {
			super((MenuType<?>) null, -1);
		}

		@Override
		public ItemStack quickMoveStack(Player player, int slot) {
			return ItemStack.EMPTY;
		}

		@Override
		public boolean stillValid(Player player) {
			return true;
		}
	}
}
