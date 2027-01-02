package com.kirill.carworkbench.test;

import com.kirill.carworkbench.CarWorkbenchMod;
import com.kirill.carworkbench.block.ModBlocks;
import com.kirill.carworkbench.item.ModItems;
import com.kirill.carworkbench.menu.CarWorkbenchMenu;
import com.kirill.carworkbench.menu.WorkbenchLayout;
import com.mojang.logging.LogUtils;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.entity.player.PlayerContainerEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Проверка выделенного сервера. Включается переменной CW_SERVER_TEST при запуске runServer:
 * 1 – остановить сразу после запуска, client – подготовить общий верстак вошедшим игрокам
 * и остановить после выхода всех (CW_PLAYERS, по умолчанию один).
 */
@Mod.EventBusSubscriber(modid = CarWorkbenchMod.MOD_ID, value = Dist.DEDICATED_SERVER)
public final class ServerSmokeTest {
	private static BlockPos workbench;
	private static int joined;
	private static int left;

	private ServerSmokeTest() {
	}

	@SubscribeEvent
	public static void onStarted(ServerStartedEvent event) {
		if (System.getProperty("cw.serverTest") != null) {
			boolean recipe = event.getServer().getRecipeManager().byKey(new ResourceLocation(CarWorkbenchMod.MOD_ID, "car_workbench")).isPresent();
			LogUtils.getLogger().info("CW SERVER RESULT {}", recipe && ModItems.CAR_WORKBENCH.isPresent() ? "OK" : "FAILED");
			if (!waitsForClient()) {
				event.getServer().halt(false);
			}
		}
	}

	private static boolean waitsForClient() {
		return "client".equals(System.getProperty("cw.serverTest"));
	}

	@SubscribeEvent
	public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
		if (waitsForClient() && event.getEntity() instanceof ServerPlayer player) {
			// Ровная площадка с верстаком в центре, игроки по разные стороны, чтобы не загораживать его друг другу.
			if (workbench == null) {
				workbench = player.blockPosition().above(3);
				BlockPos.betweenClosed(workbench.offset(-3, -1, -3), workbench.offset(3, 3, 3))
						.forEach(pos -> player.level().setBlockAndUpdate(pos, (pos.getY() < workbench.getY() ? Blocks.STONE : Blocks.AIR).defaultBlockState()));
				player.level().setBlockAndUpdate(workbench, ModBlocks.CAR_WORKBENCH.get().defaultBlockState());
				player.level().setBlockAndUpdate(workbench.east(), ModBlocks.LARGE_CAR_WORKBENCH.get().defaultBlockState());
			}
			int side = joined++ % 2 == 0 ? 2 : -2;
			player.teleportTo(workbench.getX() + 0.5, workbench.getY(), workbench.getZ() + 0.5 + side);
			player.getInventory().clearContent();
			player.getInventory().setItem(0, new ItemStack(Items.BLACK_WOOL, 12));
			player.getInventory().setItem(1, new ItemStack(Items.IRON_INGOT, 3));
		}
	}

	/** Полная сетка большого верстака: рецепт test_full_grid на два изделия. */
	@SubscribeEvent
	public static void onOpen(PlayerContainerEvent.Open event) {
		if (waitsForClient() && event.getContainer() instanceof CarWorkbenchMenu menu && menu.layout() == WorkbenchLayout.LARGE) {
			for (int slot = CarWorkbenchMenu.GRID_START; slot < menu.layout().gridEnd(); slot++) {
				menu.getSlot(slot).set(new ItemStack(Items.GOLD_INGOT, 2));
			}
		}
	}

	@SubscribeEvent
	public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
		if (waitsForClient() && event.getEntity() instanceof ServerPlayer player) {
			int wheels = player.getInventory().countItem(ModItems.WHEEL.get());
			LogUtils.getLogger().info("CW SERVER CLIENT RESULT {} {} wheels {}", wheels == 3 && player.getInventory().countItem(Items.SPONGE) == 2 ? "OK" : "FAILED", player.getGameProfile().getName(), wheels);
			if (++left == Integer.getInteger("cw.players", 1)) {
				player.server.halt(false);
			}
		}
	}
}
