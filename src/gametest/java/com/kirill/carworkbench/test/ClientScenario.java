package com.kirill.carworkbench.test;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.Callable;
import java.util.function.BooleanSupplier;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import com.kirill.carworkbench.CarWorkbenchMod;
import com.kirill.carworkbench.block.ModBlocks;
import com.kirill.carworkbench.entity.CarEntity;
import com.kirill.carworkbench.entity.TowTruckEntity;
import com.kirill.carworkbench.entity.TowTruckPart;
import com.kirill.carworkbench.client.CarWorkbenchScreen;
import com.kirill.carworkbench.item.ModCreativeTabs;
import com.kirill.carworkbench.item.ModItems;
import com.kirill.carworkbench.menu.CarWorkbenchMenu;
import com.kirill.carworkbench.menu.WorkbenchLayout;
import com.kirill.carworkbench.recipe.ModRecipes;
import com.mojang.logging.LogUtils;

import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.GenericDirtMessageScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CraftingScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;

import org.lwjgl.PointerBuffer;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;

/** Сценарий для настоящего клиента: сам создаёт мир, проверяет мод и закрывает игру. Включается переменной CW_CLIENT_TEST при запуске runClient. */
@Mod.EventBusSubscriber(modid = CarWorkbenchMod.MOD_ID, value = Dist.CLIENT)
public final class ClientScenario {
	private static final Logger LOGGER = LogUtils.getLogger();
	private static final Minecraft MC = Minecraft.getInstance();
	private static boolean started;
	private static Vec3 target;

	private ClientScenario() {
	}

	@SubscribeEvent
	public static void onScreen(ScreenEvent.Opening event) {
		if (System.getProperty("cw.clientTest") != null && !started) {
			started = true;
			Thread thread = new Thread(ClientScenario::runSafely, "cw-client-test");
			thread.setDaemon(true);
			thread.start();
		}
	}

	private static void runSafely() {
		try {
			run();
			LOGGER.info("CW RESULT OK");
		} catch (Throwable error) {
			LOGGER.error("CW RESULT FAILED", error);
		}

		MC.execute(MC::stop);
	}

	/**
	 * Настоящие мышь и клавиатура не должны вмешиваться: сценарий сам вызывает клики. Без рамки окно нельзя растянуть или закрыть случайно.
	 * CW_WINDOW – номер места от 0 до 3 на самом большом мониторе, окна не перекрываются.
	 */
	private static void isolateWindow() {
		long window = MC.getWindow().getWindow();
		GLFW.glfwSetCursorPosCallback(window, null);
		GLFW.glfwSetMouseButtonCallback(window, null);
		GLFW.glfwSetScrollCallback(window, null);
		GLFW.glfwSetKeyCallback(window, null);
		GLFW.glfwSetCharModsCallback(window, null);
		GLFW.glfwRestoreWindow(window);
		GLFW.glfwSetWindowAttrib(window, GLFW.GLFW_RESIZABLE, GLFW.GLFW_FALSE);
		GLFW.glfwSetWindowAttrib(window, GLFW.GLFW_DECORATED, GLFW.GLFW_FALSE);
		GLFW.glfwSetWindowSize(window, 854, 480);
		String place = System.getenv("CW_WINDOW");
		PointerBuffer monitors = GLFW.glfwGetMonitors();
		if (place != null && monitors != null) {
			int cell = Integer.parseInt(place);
			int[] x = new int[1];
			int[] y = new int[1];
			long largest = 0;
			int width = -1;
			for (int i = 0; i < monitors.limit(); i++) {
				// Физическая ширина в миллиметрах: разрешение у экранов бывает одинаковым.
				GLFW.glfwGetMonitorPhysicalSize(monitors.get(i), x, y);
				if (x[0] > width) {
					width = x[0];
					largest = monitors.get(i);
				}
			}
			GLFW.glfwGetMonitorPos(largest, x, y);
			GLFW.glfwSetWindowPos(window, x[0] + 40 + cell % 2 * 940, y[0] + 20 + cell / 2 * 500);
		}
	}

	private static void run() throws Exception {
		waitFor(() -> MC.getOverlay() == null && MC.screen != null, 60);
		onClient(() -> {
			MC.options.pauseOnLostFocus = false;
			isolateWindow();
			return null;
		});
		if (System.getProperty("cw.clientTest").equals("server")) {
			dedicatedServer();
			return;
		}
		String id = "cw-" + System.currentTimeMillis();
		createWorld(id, true);
		command("gamerule doMobSpawning false");
		command("kill @e[type=!player]");
		command("time set noon");
		command("tp @s ~ ~ ~ 0 40");
		// Отставший сервер выполняет команду не сразу: ждём, пока взгляд действительно упрётся в землю.
		waitFor(() -> Math.abs(MC.player.getXRot() - 40) < 1 && MC.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK, 15);
		sleepTicks(10);
		BlockPos pos = onClient(() -> ((BlockHitResult) MC.hitResult).getBlockPos().above());
		target = Vec3.atCenterOf(pos);
		// Части независимы: их можно запускать одновременно в разных папках игры (CW_RUN_DIR).
		// Можно назвать несколько через запятую, "1" – все.
		List<String> parts = List.of(System.getProperty("cw.clientTest").split(","));
		if (parts.contains("1") || parts.contains("block")) {
			block(pos);
			creativeTab();
			vanillaCrafting(pos);
			largeWorkbenchCrafting(pos);
			command("setblock " + at(pos) + " carworkbench:car_workbench");
			// Раскладка со снимка экрана пользователя, один в один.
			bigPart("car-bottom-craft.png", ModItems.CAR_BOTTOM.get(), " I  IIII  I " + " IIIIIIIIII " + " IIIIIIIIII " + " I  IIII  I ");
			car(pos);
		}
		if (parts.contains("1") || parts.contains("block") || parts.contains("truck")) {
			truck(pos);
		}
		if (parts.contains("1") || parts.contains("parts")) {
			command("gamemode survival");
			command("setblock " + at(pos) + " carworkbench:car_workbench");
			bigPart("car-body.png", ModItems.CAR_BODY.get(), "   IIIIII   " + "  IGGIIGGI  " + "IIIIIIIIIIII" + "I  IIIIII  I");
			// Раскладка со снимка экрана пользователя, один в один.
			bigPart("car-side.png", ModItems.CAR_SIDE.get(), "    IIIII   " + "   I  I  I  " + " IIIIIIIIII " + " I  IIII  I ");
			bigPart("car-hood.png", ModItems.CAR_HOOD.get(), " ".repeat(12) + " IIII       " + " I          ");
			// Раскладка со снимка экрана пользователя, один в один.
			bigPart("windshield-craft.png", ModItems.WINDSHIELD.get(), "    NNNN    " + "   NGGGGN   " + "   NGGGGN   " + "    NNNN    ");
			bigPart("rear-window-craft.png", ModItems.REAR_WINDOW.get(), "   NNNN     " + "  NGGGGN    " + " ".repeat(24));
			// Две раскладки со снимка экрана пользователя, на тех же местах. Собираются по одной.
			bigPart("front-side-window-craft.png", ModItems.FRONT_SIDE_WINDOW.get(), "    NN      " + "   NGN      " + "  NGGN      " + " ".repeat(12));
			bigPart("rear-side-window-craft.png", ModItems.REAR_SIDE_WINDOW.get(), "       NN   " + "       NGN  " + "       NGGN " + " ".repeat(12));
			bigPart("car-trunk.png", ModItems.CAR_TRUNK.get(), " ".repeat(12) + "        III " + "          I ");
			bigPart("car-axles-craft.png", ModItems.CAR_AXLES.get(), " I        I " + " IIIIIIIIII " + " I        I " + " I        I ");
			// Раскладка со снимка экрана пользователя, один в один.
			bigPart("engine-craft.png", ModItems.ENGINE.get(), "     IIII   " + "    ICPSCI  " + "    RSCRI   " + "     IIII   ");
			// Раскладка со снимка экрана пользователя, один в один.
			bigPart("seat-craft.png", ModItems.SEAT.get(), "   L        " + "   L        " + "  LL        " + "  NN        ");
			// Раскладка со снимка экрана пользователя, один в один.
			bigPart("steering-wheel-craft.png", ModItems.STEERING_WHEEL.get(), "    NIN     " + "    IRI     " + "    NIN     " + " ".repeat(12));
			// Бок эвакуатора со снимка экрана пользователя, один в один, на большом верстаке.
			command("setblock " + at(pos) + " carworkbench:large_car_workbench");
			bigPart("truck-side-craft.png", ModItems.TRUCK_SIDE.get(), " ".repeat(40) + "      CCC           " + "      C C           " + "   IIIC CIIIIIIII   " + "   IIIC CII IIIII   " + "   I IIIIII I I I   " + " ".repeat(20));
			// Дно эвакуатора с того же верстака, на том же месте.
			String cut = "   I  IIIII  II  I  ";
			String full = "   " + "I".repeat(15) + "  ";
			bigPart("truck-bottom-craft.png", ModItems.TRUCK_BOTTOM.get(), " ".repeat(20) + cut + full.repeat(4) + cut + " ".repeat(20));
			String axles = "   I       I  I  I  ";
			bigPart("truck-chassis-craft.png", ModItems.TRUCK_CHASSIS.get(), axles.repeat(3) + full + axles.repeat(3) + " ".repeat(20));
			String gap = " ".repeat(16);
			bigPart("truck-wheel-craft.png", ModItems.TRUCK_WHEEL.get(), " KK " + gap + "KIIK" + gap + "KIIK" + gap + " KK " + gap + " ".repeat(80));
			String edge = " ".repeat(11);
			bigPart("truck-boom-craft.png", ModItems.TRUCK_BOOM.get(), "    IIII " + edge + "   ITIITI" + edge + "  II    H" + edge + " ITI    H" + edge + "IIIII    " + edge + " ".repeat(60));
			bigPart("truck-hood-craft.png", ModItems.TRUCK_HOOD.get(), "IIII" + gap + "CCCC" + gap + "C   " + gap + " ".repeat(100));
			String rest = " ".repeat(12);
			bigPart("truck-engine-craft.png", ModItems.TRUCK_ENGINE.get(), " ITTTTI " + rest + "IROPEORI" + rest + " IERPOI " + rest + " IIIIII " + rest + " ".repeat(80));
			command("setblock " + at(pos) + " carworkbench:car_workbench");
			bigPart("iron-beam.png", ModItems.IRON_BEAM.get(), " ".repeat(12) + "    III     ");
		}
		if (parts.contains("1") || parts.contains("window")) {
			window(pos);
			largeWindow(pos);
			wheel(pos);
			russian(pos);
			reopenWorld(id, pos);
		}
		leaveWorld();
	}

	/** Ставит блок правой кнопкой, как игрок, затем добывает его в выживании, удерживая левую. */
	private static void block(BlockPos pos) throws Exception {
		command("item replace entity @s weapon.mainhand with carworkbench:car_workbench");
		waitFor(() -> MC.player.getMainHandItem().is(ModItems.CAR_WORKBENCH.get()), 15);
		sleepTicks(20);
		// Блока ещё нет: целимся в верх земли под ним.
		target = Vec3.atBottomCenterOf(pos);
		press(MC.options.keyUse);
		target = Vec3.atCenterOf(pos);
		sleepTicks(20);
		check(onServer(s -> s.overworld().getBlockState(pos).is(ModBlocks.CAR_WORKBENCH.get())), "right click must place the block");
		screenshot("block.png");

		command("gamemode survival");
		check(mine(pos, "iron_pickaxe") == 1, "iron pickaxe must give the block back once");
		command("setblock " + at(pos) + " carworkbench:car_workbench");
		check(mine(pos, "air") == 0, "bare hand must give nothing");
	}

	/** Держит левую кнопку, пока блок не сломается, и возвращает число выпавших верстаков. */
	private static int mine(BlockPos pos, String tool) throws Exception {
		command("clear @s");
		command("item replace entity @s weapon.mainhand with " + tool);
		sleepTicks(20);
		long start = System.currentTimeMillis();
		try {
			// Клиент показывает поломку чуть раньше сервера, поэтому отпускаем кнопку, только когда блока нет у обоих.
			while (true) {
				if (System.currentTimeMillis() - start > 30_000) {
					throw new AssertionError("block must break within 30 seconds: " + onClient(() -> "screen " + MC.screen + ", window active " + MC.isWindowActive()
							+ ", destroying " + MC.gameMode.isDestroying() + ", hit " + (MC.hitResult instanceof BlockHitResult hit ? hit.getBlockPos() + " " + hit.getType() : MC.hitResult)
							+ ", client " + MC.level.getBlockState(pos)) + ", server " + onServer(s -> s.overworld().getBlockState(pos)));
				}
				boolean goneOnClient = onClient(() -> {
					// Настоящая мышь над окном может повернуть игрока или отпустить кнопку, поэтому держим взгляд и кнопку постоянно.
					// Игра добывает блок, только когда мышь захвачена окном.
					ObfuscationReflectionHelper.setPrivateValue(MouseHandler.class, MC.mouseHandler, true, "f_91520_");
					KeyMapping.set(MC.options.keyAttack.getKey(), true);
					aim();
					return MC.level.getBlockState(pos).isAir();
				});
				if (goneOnClient && onServer(s -> s.overworld().getBlockState(pos).isAir())) {
					break;
				}
				Thread.sleep(10);
			}
		} finally {
			onClient(() -> {
				KeyMapping.set(MC.options.keyAttack.getKey(), false);
				return null;
			});
		}
		LOGGER.info("CW mined with {} in {} ms", tool, System.currentTimeMillis() - start);
		sleepTicks(20);
		check(onServer(s -> s.overworld().getBlockState(pos).isAir()), "block must be gone on the server");
		int onGround = onServer(s -> s.overworld().getEntities(EntityType.ITEM, item -> item.getItem().is(ModItems.CAR_WORKBENCH.get())).size());
		int picked = onServer(s -> player(s).getInventory().countItem(ModItems.CAR_WORKBENCH.get()));
		command("kill @e[type=item]");
		return onGround + picked;
	}

	/** Ставит дно, затем кузов настоящими кликами, снимает машину со всех сторон и разбирает её. */
	private static void car(BlockPos pos) throws Exception {
		command("setblock " + at(pos) + " air");
		command("clear @s");
		command("item replace entity @s weapon.mainhand with carworkbench:car_bottom");
		waitFor(() -> MC.player.getMainHandItem().is(ModItems.CAR_BOTTOM.get()), 15);
		sleepTicks(10);
		Vec3 stand = onClient(() -> MC.player.position());
		// Игрок смотрит на юг (+Z), дно встаёт в трёх блоках перед ним.
		target = stand.add(0, 0, 3.2);
		press(MC.options.keyUse);
		waitFor(() -> clientCar() != null && MC.player.getMainHandItem().isEmpty(), 10);
		sleepTicks(20);
		Vec3 center = onClient(() -> clientCar().position());
		check(onClient(() -> !clientCar().hasBody() && clientCar().getBoundingBox().getXsize() == 4 && clientCar().getBoundingBox().getZsize() == 2), "client must see a 4x2 bottom");
		// Чат и рука закрывают машину на снимках.
		onClient(() -> MC.options.hideGui = true);
		sleepTicks(5);
		screenshot("car-bottom.png");

		command("item replace entity @s weapon.mainhand with carworkbench:car_axles");
		waitFor(() -> MC.player.getMainHandItem().is(ModItems.CAR_AXLES.get()), 15);
		target = center.add(0, 0.2, -0.9);
		sleepTicks(5);
		press(MC.options.keyUse);
		waitFor(() -> clientCar().hasAxles() && MC.player.getMainHandItem().isEmpty(), 10);
		sleepTicks(20);
		screenshot("car-axles.png");

		// Четыре колеса четырьмя кликами с одного места: каждое встаёт на свободную ступицу.
		command("item replace entity @s weapon.mainhand with carworkbench:wheel 4");
		waitFor(() -> MC.player.getMainHandItem().is(ModItems.WHEEL.get()), 15);
		for (int count = 1; count <= 4; count++) {
			int wheels = count;
			sleepTicks(5);
			press(MC.options.keyUse);
			waitFor(() -> clientCar().wheelCount() == wheels && MC.player.getMainHandItem().getCount() == 4 - wheels, 10);
		}
		sleepTicks(20);
		check(onClient(() -> clientCar().liftSwing.get(1) == 1), "car must rise on four wheels");
		screenshot("car-wheels.png");

		// Три сиденья до кузова, четвёртое после него, через дверь.
		mountSeats(1, 3);
		command("item replace entity @s weapon.mainhand with carworkbench:steering_wheel");
		waitFor(() -> MC.player.getMainHandItem().is(ModItems.STEERING_WHEEL.get()), 15);
		sleepTicks(5);
		press(MC.options.keyUse);
		waitFor(() -> clientCar().hasSteeringWheel() && MC.player.getMainHandItem().isEmpty(), 10);
		command("gamemode spectator");
		command(String.format(Locale.ROOT, "tp @s %.2f %.2f %.2f facing %.2f %.2f %.2f", center.x + 1.9, center.y + 0.5, center.z - 1.9, center.x - 0.2, center.y - 1.0, center.z));
		sleepTicks(20);
		screenshot("car-seats.png");
		// Руль глазами водителя: машина стоит передом на восток, левая сторона на севере.
		command(String.format(Locale.ROOT, "tp @s %.2f %.2f %.2f facing %.2f %.2f %.2f", center.x - 0.35, center.y - 0.35, center.z - 0.4, center.x + 0.5, center.y - 0.85, center.z - 0.4));
		sleepTicks(20);
		screenshot("car-steering-wheel.png");
		command("gamemode survival");
		command(String.format(Locale.ROOT, "tp @s %.2f %.2f %.2f", stand.x, stand.y, stand.z));
		sleepTicks(20);

		command("item replace entity @s weapon.mainhand with carworkbench:car_body");
		waitFor(() -> MC.player.getMainHandItem().is(ModItems.CAR_BODY.get()), 15);
		target = center.add(0, 0.2, -0.9);
		sleepTicks(5);
		press(MC.options.keyUse);
		waitFor(() -> clientCar().hasBody() && MC.player.getMainHandItem().isEmpty(), 10);
		sleepTicks(20);
		mountSeats(4, 4);
		command("item replace entity @s weapon.mainhand with carworkbench:windshield");
		waitFor(() -> MC.player.getMainHandItem().is(ModItems.WINDSHIELD.get()), 15);
		sleepTicks(5);
		press(MC.options.keyUse);
		waitFor(() -> clientCar().hasWindshield() && MC.player.getMainHandItem().isEmpty(), 10);
		command("item replace entity @s weapon.mainhand with carworkbench:rear_window");
		waitFor(() -> MC.player.getMainHandItem().is(ModItems.REAR_WINDOW.get()), 15);
		sleepTicks(5);
		press(MC.options.keyUse);
		waitFor(() -> clientCar().hasRearWindow() && MC.player.getMainHandItem().isEmpty(), 10);
		for (boolean front : new boolean[] {true, false}) {
			Item window = (front ? ModItems.FRONT_SIDE_WINDOW : ModItems.REAR_SIDE_WINDOW).get();
			command("item replace entity @s weapon.mainhand with carworkbench:" + (front ? "front" : "rear") + "_side_window 2");
			waitFor(() -> MC.player.getMainHandItem().is(window), 15);
			for (int count = 1; count <= 2; count++) {
				int windows = (front ? 0 : 2) + count;
				int left = 2 - count;
				sleepTicks(5);
				press(MC.options.keyUse);
				waitFor(() -> clientCar().sideWindowCount() == windows && MC.player.getMainHandItem().getCount() == left, 10);
			}
		}
		sleepTicks(20);
		screenshot("car-side-view.png");
		sitInCar(center, stand);
		command("gamemode creative");
		for (int side : new int[] {1, -1}) {
			command(String.format(Locale.ROOT, "tp @s %.2f %.2f %.2f facing %.2f %.2f %.2f", center.x + side * 3.6, center.y + 0.6, center.z - 2.6, center.x, center.y - 1, center.z));
			sleepTicks(20);
			screenshot(side > 0 ? "car-front.png" : "car-back.png");
		}
		// Сверху видно, что отсеки без капота и багажника открыты.
		command("gamemode spectator");
		for (int end : new int[] {1, -1}) {
			command(String.format(Locale.ROOT, "tp @s %.2f %.2f %.2f facing %.2f %.2f %.2f", center.x + end * 3.2, center.y + 1.4, center.z, center.x + end * 1.2, center.y - 1.1, center.z));
			sleepTicks(20);
			screenshot(end > 0 ? "car-open-east.png" : "car-open-west.png");
		}
		// Капот и багажник ставятся на кузов настоящими кликами.
		command("gamemode survival");
		command(String.format(Locale.ROOT, "tp @s %.2f %.2f %.2f", stand.x, stand.y, stand.z));
		for (Item lid : new Item[] {ModItems.CAR_HOOD.get(), ModItems.CAR_TRUNK.get()}) {
			boolean hood = lid == ModItems.CAR_HOOD.get();
			command("item replace entity @s weapon.mainhand with carworkbench:" + (hood ? "car_hood" : "car_trunk"));
			waitFor(() -> MC.player.getMainHandItem().is(lid), 15);
			sleepTicks(10);
			press(MC.options.keyUse);
			waitFor(() -> (hood ? clientCar().hasHood() : clientCar().hasTrunk()) && MC.player.getMainHandItem().isEmpty(), 10);
			check(onClient(() -> clientCar().hasTrunk() != hood), "client must see only the mounted lid");
		}
		command("gamemode creative");
		for (int side : new int[] {1, -1}) {
			command(String.format(Locale.ROOT, "tp @s %.2f %.2f %.2f facing %.2f %.2f %.2f", center.x + side * 3.6, center.y + 0.6, center.z - 2.6, center.x, center.y - 1, center.z));
			sleepTicks(20);
			screenshot(side > 0 ? "car-front-closed.png" : "car-back-closed.png");
		}
		// Крышки открываются кликом пустой рукой, каждая своя, и так же закрываются.
		command("gamemode survival");
		clickLid(center, true);
		waitFor(() -> clientCar().isHoodOpen() && !clientCar().isTrunkOpen(), 10);
		clickLid(center, false);
		waitFor(() -> clientCar().isHoodOpen() && clientCar().isTrunkOpen(), 10);
		sleepTicks(20);
		check(onClient(() -> clientCar().hoodSwing.get(1) == 1 && clientCar().trunkSwing.get(1) == 1), "lids must be fully raised");
		// Двигатель в руке: клик по открытому капоту ставит двигатель, а капот не закрывает.
		command("item replace entity @s weapon.mainhand with carworkbench:engine");
		waitFor(() -> MC.player.getMainHandItem().is(ModItems.ENGINE.get()), 15);
		clickLid(center, true);
		waitFor(() -> clientCar().hasEngine() && clientCar().isHoodOpen() && MC.player.getMainHandItem().isEmpty(), 10);
		command("gamemode spectator");
		command(String.format(Locale.ROOT, "tp @s %.2f %.2f %.2f facing %.2f %.2f %.2f", center.x + 3.0, center.y + 0.6, center.z - 0.8, center.x + 1.2, center.y - 0.9, center.z));
		sleepTicks(20);
		screenshot("car-engine.png");
		command("gamemode creative");
		for (int side : new int[] {1, -1}) {
			command(String.format(Locale.ROOT, "tp @s %.2f %.2f %.2f facing %.2f %.2f %.2f", center.x + side * 3.6, center.y + 0.6, center.z - 2.6, center.x, center.y - 1, center.z));
			sleepTicks(20);
			screenshot(side > 0 ? "car-hood-raised.png" : "car-trunk-raised.png");
		}
		clickLid(center, true);
		waitFor(() -> !clientCar().isHoodOpen() && clientCar().isTrunkOpen(), 10);
		sleepTicks(20);
		check(onClient(() -> clientCar().hoodSwing.get(1) == 0), "hood must be fully lowered");
		refuel(center, stand);
		driveCar(center, stand);
		target = center.add(0, 0.2, -0.9);
		onClient(() -> MC.options.hideGui = false);
		command(String.format(Locale.ROOT, "tp @s %.2f %.2f %.2f", stand.x, stand.y, stand.z));
		sleepTicks(20);
		// Багажник, капот, двигатель, лобовое и заднее стёкла, четыре боковых, кузов, руль, четыре сиденья, четыре колеса, оси, дно.
		for (int hit = 0; hit < 21; hit++) {
			int done = hit;
			press(MC.options.keyAttack);
			sleepTicks(10);
			waitFor(() -> done == 20 ? clientCar() == null : clientCar() != null && !clientCar().hasTrunk() && clientCar().hasHood() == done < 1 && clientCar().hasEngine() == done < 2 && clientCar().hasWindshield() == done < 3 && clientCar().hasRearWindow() == done < 4 && clientCar().sideWindowCount() == Math.max(0, Math.min(4, 8 - done)) && clientCar().hasBody() == done < 9
					&& clientCar().hasSteeringWheel() == done < 10 && clientCar().seatCount() == Math.max(0, Math.min(4, 14 - done)) && clientCar().wheelCount() == Math.max(0, Math.min(4, 18 - done)) && clientCar().hasAxles() == done < 19, 5);
		}
	}

	/** Эвакуатор: дно и кузов настоящими кликами, причём кузов – кликом по самому концу. Снимки со всех сторон, потом разборка. */
	private static void truck(BlockPos pos) throws Exception {
		command("gamemode creative");
		command("clear @s");
		Vec3 stand = Vec3.atBottomCenterOf(pos).add(0, 0, 40);
		command(String.format(Locale.ROOT, "tp @s %.2f %.2f %.2f 0 30", stand.x, stand.y, stand.z));
		command("gamemode survival");
		command("item replace entity @s weapon.mainhand with carworkbench:truck_bottom");
		waitFor(() -> MC.player.getMainHandItem().is(ModItems.TRUCK_BOTTOM.get()) && MC.player.position().distanceTo(stand) < 0.1, 15);
		sleepTicks(20);
		target = stand.add(0, 0, 3.4);
		press(MC.options.keyUse);
		waitFor(() -> clientTruck() != null && MC.player.getMainHandItem().isEmpty(), 10);
		sleepTicks(20);
		Vec3 center = onClient(() -> clientTruck().position());
		check(onClient(() -> !clientTruck().hasBody() && Math.abs(clientTruck().getBoundingBox().getXsize() - 8) < 1.0E-6 && Math.abs(clientTruck().getBoundingBox().getZsize() - 3) < 1.0E-6), "client must see an 8x3 bottom");
		onClient(() -> MC.options.hideGui = true);
		truckShot("truck-bottom.png", center, 3.5, 3.6, -5);

		command("item replace entity @s weapon.mainhand with carworkbench:truck_chassis");
		command(String.format(Locale.ROOT, "tp @s %.2f %.2f %.2f", center.x, center.y, center.z - 3.2));
		waitFor(() -> MC.player.getMainHandItem().is(ModItems.TRUCK_CHASSIS.get()) && MC.player.position().distanceTo(center.add(0, 0, -3.2)) < 0.1, 15);
		look(center.add(0.2, 0.2, -1.45));
		press(MC.options.keyUse);
		waitFor(() -> clientTruck().hasChassis() && MC.player.getMainHandItem().isEmpty(), 10);
		truckShot("truck-chassis.png", center, 3.5, 3.6, -5);

		// Восемь колёс восемью кликами с одного места.
		command("item replace entity @s weapon.mainhand with carworkbench:truck_wheel 8");
		command(String.format(Locale.ROOT, "tp @s %.2f %.2f %.2f", center.x, center.y, center.z - 3.2));
		waitFor(() -> MC.player.getMainHandItem().is(ModItems.TRUCK_WHEEL.get()) && MC.player.position().distanceTo(center.add(0, 0, -3.2)) < 0.1, 15);
		look(center.add(0.2, 0.2, -1.45));
		for (int count = 1; count <= 8; count++) {
			int wheels = count;
			press(MC.options.keyUse);
			waitFor(() -> clientTruck().wheelCount() == wheels && MC.player.getMainHandItem().getCount() == 8 - wheels, 10);
			sleepTicks(5);
		}
		sleepTicks(20);
		check(onClient(() -> clientTruck().liftSwing.get(1) == 1), "truck must rise on eight wheels");
		truckShot("truck-wheels.png", center, 3.5, 3.6, -5);

		// Сиденья и руль от легковой, с того же места.
		for (Item part : List.of(ModItems.SEAT.get(), ModItems.STEERING_WHEEL.get())) {
			int count = part == ModItems.SEAT.get() ? 2 : 1;
			command("item replace entity @s weapon.mainhand with " + ForgeRegistries.ITEMS.getKey(part) + " " + count);
			command(String.format(Locale.ROOT, "tp @s %.2f %.2f %.2f", center.x, center.y, center.z - 3.2));
			waitFor(() -> MC.player.getMainHandItem().is(part) && MC.player.position().distanceTo(center.add(0, 0, -3.2)) < 0.1, 15);
			look(center.add(0.2, 0.3, -1.45));
			for (int left = count - 1; left >= 0; left--) {
				int rest = left;
				press(MC.options.keyUse);
				waitFor(() -> MC.player.getMainHandItem().getCount() == rest, 10);
				sleepTicks(5);
			}
		}
		check(onClient(() -> clientTruck().seatCount() == 2 && clientTruck().hasSteeringWheel()), "seats and the steering wheel must be mounted");
		truckShot("truck-seats.png", center, 4.5, 3, -3);

		// Задний конец в четырёх блоках от середины: без частей игра не заметила бы клик.
		command("item replace entity @s weapon.mainhand with carworkbench:truck_body");
		command(String.format(Locale.ROOT, "tp @s %.2f %.2f %.2f", center.x - 3.6, center.y, center.z - 3.2));
		waitFor(() -> MC.player.getMainHandItem().is(ModItems.TRUCK_BODY.get()) && MC.player.position().distanceTo(center.add(-3.6, 0, -3.2)) < 0.1, 15);
		look(center.add(-3.7, 0.2, -1.45));
		check(onClient(() -> MC.hitResult instanceof EntityHitResult hit && hit.getEntity() instanceof TowTruckPart), "the tail must be clickable");
		press(MC.options.keyUse);
		waitFor(() -> clientTruck().hasBody() && MC.player.getMainHandItem().isEmpty(), 10);
		sleepTicks(5);
		command("item replace entity @s weapon.mainhand with carworkbench:truck_boom");
		waitFor(() -> MC.player.getMainHandItem().is(ModItems.TRUCK_BOOM.get()), 15);
		press(MC.options.keyUse);
		waitFor(() -> clientTruck().hasBoom() && MC.player.getMainHandItem().isEmpty(), 10);
		sleepTicks(5);
		command("item replace entity @s weapon.mainhand with carworkbench:truck_hood");
		waitFor(() -> MC.player.getMainHandItem().is(ModItems.TRUCK_HOOD.get()), 15);
		check(onClient(() -> !clientTruck().hasHood()), "body must come without the hood");
		truckShot("truck-no-hood.png", center, 6, 3.6, -4);
		command(String.format(Locale.ROOT, "tp @s %.2f %.2f %.2f", center.x + 3, center.y, center.z - 3.2));
		waitFor(() -> MC.player.position().distanceTo(center.add(3, 0, -3.2)) < 0.1, 15);
		look(center.add(3, 1.2, -1.45));
		press(MC.options.keyUse);
		waitFor(() -> clientTruck().hasHood() && MC.player.getMainHandItem().isEmpty(), 10);
		sleepTicks(5);
		press(MC.options.keyUse);
		waitFor(() -> clientTruck().isHoodOpen() && clientTruck().hoodSwing.get(1) == 1, 10);
		command("item replace entity @s weapon.mainhand with carworkbench:truck_engine");
		waitFor(() -> MC.player.getMainHandItem().is(ModItems.TRUCK_ENGINE.get()), 15);
		press(MC.options.keyUse);
		waitFor(() -> clientTruck().hasEngine() && MC.player.getMainHandItem().isEmpty(), 10);
		check(onClient(() -> clientTruck().isHoodOpen()), "mounting the engine must not close the hood");
		truckShot("truck-engine.png", center, 5, 4, -1.5);
		truckShot("truck-hood-open.png", center, 6, 3.6, -4);
		command(String.format(Locale.ROOT, "tp @s %.2f %.2f %.2f", center.x + 3, center.y, center.z - 3.2));
		waitFor(() -> MC.player.position().distanceTo(center.add(3, 0, -3.2)) < 0.1, 15);
		look(center.add(3, 1.2, -1.45));
		press(MC.options.keyUse);
		waitFor(() -> !clientTruck().isHoodOpen() && clientTruck().hoodSwing.get(1) == 0, 10);
		for (Item glass : List.of(ModItems.WINDSHIELD.get(), ModItems.FRONT_SIDE_WINDOW.get())) {
			int count = glass == ModItems.WINDSHIELD.get() ? 1 : 2;
			command("item replace entity @s weapon.mainhand with " + ForgeRegistries.ITEMS.getKey(glass) + " " + count);
			command(String.format(Locale.ROOT, "tp @s %.2f %.2f %.2f", center.x + 1.6, center.y, center.z - 3.2));
			waitFor(() -> MC.player.getMainHandItem().is(glass) && MC.player.position().distanceTo(center.add(1.6, 0, -3.2)) < 0.1, 15);
			look(center.add(1.6, 2, -1.4));
			for (int left = count - 1; left >= 0; left--) {
				int rest = left;
				press(MC.options.keyUse);
				waitFor(() -> MC.player.getMainHandItem().getCount() == rest, 10);
				sleepTicks(5);
			}
		}
		check(onClient(() -> clientTruck().hasWindshield() && clientTruck().sideWindowCount() == 2), "glass must be mounted");
		truckShot("truck-glass.png", center, 4.5, 2.4, -3);
		truckShot("truck-front.png", center, 7, 2.6, -5);
		truckShot("truck-side.png", center, 0, 1.0, -7.5);
		truckShot("truck-back.png", center, -7, 2.6, -5);
		truckShot("truck-top.png", center, -2, 6, -4);

		Vec3 parked = towCar(driveTruck(center, "truck"));

		// Удары в творческом режиме по заднему концу: стрела, капот, двигатель, стёкла, кузов, руль, сиденья, колёса, ходовая часть, дно.
		command("gamemode creative");
		command(String.format(Locale.ROOT, "tp @s %.2f %.2f %.2f", parked.x - 3.6, parked.y, parked.z - 3.2));
		waitFor(() -> MC.player.position().distanceTo(parked.add(-3.6, 0, -3.2)) < 0.1, 15);
		look(parked.add(-3.7, 0.2, -1.45));
		press(MC.options.keyAttack);
		waitFor(() -> clientTruck() != null && !clientTruck().hasBoom(), 10);
		sleepTicks(10);
		press(MC.options.keyAttack);
		waitFor(() -> clientTruck() != null && !clientTruck().hasHood(), 10);
		sleepTicks(10);
		press(MC.options.keyAttack);
		waitFor(() -> clientTruck() != null && !clientTruck().hasEngine(), 10);
		sleepTicks(10);
		press(MC.options.keyAttack);
		waitFor(() -> clientTruck() != null && !clientTruck().hasWindshield(), 10);
		for (int left = 1; left >= 0; left--) {
			int windows = left;
			sleepTicks(10);
			press(MC.options.keyAttack);
			waitFor(() -> clientTruck() != null && clientTruck().sideWindowCount() == windows, 10);
		}
		sleepTicks(10);
		press(MC.options.keyAttack);
		waitFor(() -> clientTruck() != null && !clientTruck().hasBody(), 10);
		sleepTicks(10);
		press(MC.options.keyAttack);
		waitFor(() -> clientTruck() != null && !clientTruck().hasSteeringWheel(), 10);
		for (int left = 1; left >= 0; left--) {
			int seats = left;
			sleepTicks(10);
			press(MC.options.keyAttack);
			waitFor(() -> clientTruck() != null && clientTruck().seatCount() == seats, 10);
		}
		for (int left = 7; left >= 0; left--) {
			int wheels = left;
			sleepTicks(10);
			press(MC.options.keyAttack);
			waitFor(() -> clientTruck() != null && clientTruck().wheelCount() == wheels, 10);
		}
		sleepTicks(10);
		press(MC.options.keyAttack);
		waitFor(() -> clientTruck() != null && !clientTruck().hasChassis(), 10);
		sleepTicks(10);
		press(MC.options.keyAttack);
		waitFor(() -> clientTruck() == null, 10);
		onClient(() -> MC.options.hideGui = false);
	}

	/** Опускает крюк кнопкой, цепляет машину сзади, приподнимает, везёт и отцепляет. */
	private static Vec3 towCar(Vec3 center) throws Exception {
		command(String.format(Locale.ROOT, "summon carworkbench:car %.3f %.3f %.3f {Rotation:[-90f,0f],Body:1b,Axles:1b,Wheels:15b,Seats:15b,Engine:1b,SteeringWheel:1b,Hood:1b,Trunk:1b,Windshield:1b,RearWindow:1b,SideWindows:15b}", center.x - 7.2, center.y, center.z));
		waitFor(() -> towedCar() != null, 15);
		standAndLook(center, TowTruckEntity.BUTTON_DOWN_Z, 1.39);
		onClient(() -> MC.options.hideGui = false);
		screenshot("tow-buttons.png");
		onClient(() -> MC.options.hideGui = true);
		press(MC.options.keyUse);
		waitFor(() -> clientTruck().getHook(1) == 1, 10);
		truckShot("tow-hook-down.png", center.add(-5, 0, 0), 0, 1.2, -5);
		standAndLook(center, -7.2, 0.2);
		press(MC.options.keyUse);
		waitFor(() -> clientTruck().isTowing(towedCar()), 10);
		check(onClient(() -> MC.player.getVehicle() == null), "hooking must not seat the player");
		standAndLook(center, TowTruckEntity.BUTTON_UP_Z, 1.39);
		press(MC.options.keyUse);
		waitFor(() -> clientTruck().getHook(1) < 0.811 && towedCar().getTowLift(1) > 0.54, 10);
		truckShot("tow-lifted.png", center.add(-5, 0, 0), 0, 1.2, -5);
		truckShot("tow-lifted-back.png", center.add(-5, 0, 0), -6, 2.5, -4);
		Vec3 before = onClient(() -> towedCar().position());
		Vec3 parked = driveTruck(center, "tow");
		Vec3 after = onClient(() -> towedCar().position());
		check(after.x - before.x > 5 && Math.abs(after.z - center.z) < 0.05 && Math.abs(parked.x - after.x - 6.67) < 0.1, "car must follow the truck, got " + after.subtract(before));
		check(onServer(s -> player(s).serverLevel().getEntity(towedCar().getId()).position()).distanceTo(after) < 0.05, "client and server must agree about the towed car");
		truckShot("tow-side.png", parked.add(-3, 0, 0), 0, 1.5, -9);
		standAndLook(parked, -6.67, 0.25);
		press(MC.options.keyUse);
		waitFor(() -> !clientTruck().isTowing(towedCar()) && towedCar().getTowLift(1) == 0, 10);
		command("kill @e[type=carworkbench:car]");
		waitFor(() -> towedCar() == null, 10);
		return parked;
	}

	/** Встаёт слева от машины, стоящей передом на восток, и смотрит на её борт. */
	private static void standAndLook(Vec3 center, double along, double height) throws Exception {
		Vec3 stand = center.add(along, 0, -3);
		command(String.format(Locale.ROOT, "tp @s %.2f %.2f %.2f", stand.x, stand.y, stand.z));
		waitFor(() -> MC.player.position().distanceTo(stand) < 0.1, 15);
		look(center.add(along, height, -0.9));
		sleepTicks(5);
	}

	private static CarEntity towedCar() {
		for (Entity entity : MC.level.entitiesForRendering()) {
			if (entity instanceof CarEntity car && clientTruck() != null && car.distanceTo(clientTruck()) < 20) {
				return car;
			}
		}
		return null;
	}

	/** Заправляет, садится за руль кликом по двери, едет вперёд и выходит. Возвращает новое место машины. */
	private static Vec3 driveTruck(Vec3 center, String shots) throws Exception {
		Vec3 stand = center.add(1.3, 0, -3);
		command("item replace entity @s weapon.mainhand with carworkbench:fuel_bucket");
		command(String.format(Locale.ROOT, "tp @s %.2f %.2f %.2f", stand.x, stand.y, stand.z));
		waitFor(() -> MC.player.getMainHandItem().is(ModItems.FUEL_BUCKET.get()) && MC.player.position().distanceTo(stand) < 0.1, 15);
		look(center.add(1.3, 1.6, -1.4));
		press(MC.options.keyUse);
		waitFor(() -> MC.player.getMainHandItem().is(Items.BUCKET), 10);
		command("clear @s");
		waitFor(() -> MC.player.getMainHandItem().isEmpty(), 10);
		sleepTicks(5);
		press(MC.options.keyUse);
		waitFor(() -> MC.player.getVehicle() == clientTruck() && clientTruck().seatOf(MC.player) == TowTruckEntity.DRIVER_SEAT, 10);
		sleepTicks(20);
		// Машина стоит передом на восток.
		look(center.add(20, 1.2, -0.6));
		screenshot(shots + "-inside.png");
		onClient(() -> {
			MC.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
			return null;
		});
		look(center.add(10, 3.6, -3.5));
		screenshot(shots + "-driver.png");
		look(center.add(20, 1.2, -0.6));
		onClient(() -> {
			MC.options.setCameraType(CameraType.THIRD_PERSON_BACK);
			return null;
		});
		hold(MC.options.keyUp, true);
		try {
			waitFor(() -> clientTruck().position().x > center.x + 6, 15);
			double speed = onClient(() -> (double) clientTruck().getSpeed());
			check(speed > 0.3 && speed < 0.401, "truck must drive at half speed, got " + speed);
			screenshot(shots + "-driving.png");
		} finally {
			hold(MC.options.keyUp, false);
		}
		hold(MC.options.keyDown, true);
		waitFor(() -> clientTruck().getSpeed() <= 0, 10);
		hold(MC.options.keyDown, false);
		waitFor(() -> clientTruck().getSpeed() == 0, 10);
		sleepTicks(20);
		Vec3 parked = onClient(() -> clientTruck().position());
		check(onServer(s -> player(s).getVehicle().position()).distanceTo(parked) < 0.05 && Math.abs(parked.z - center.z) < 0.01 && parked.y == center.y, "client and server must agree, got " + parked.subtract(center));
		onClient(() -> {
			MC.options.setCameraType(CameraType.FIRST_PERSON);
			return null;
		});
		hold(MC.options.keyShift, true);
		try {
			waitFor(() -> !MC.player.isPassenger(), 10);
		} finally {
			hold(MC.options.keyShift, false);
		}
		sleepTicks(10);
		Vec3 left = onClient(() -> MC.player.position()).subtract(parked);
		check(left.z < -1.5 && left.z > -3 && Math.abs(left.y) < 0.01, "must leave at the left door, got " + left);
		return parked;
	}

	private static TowTruckEntity clientTruck() {
		return MC.level.getEntitiesOfClass(TowTruckEntity.class, MC.player.getBoundingBox().inflate(16)).stream().findFirst().orElse(null);
	}

	/** Снимок с места относительно середины машины. */
	private static void truckShot(String name, Vec3 center, double x, double y, double z) throws Exception {
		command("gamemode spectator");
		command(String.format(Locale.ROOT, "tp @s %.2f %.2f %.2f facing %.2f %.2f %.2f", center.x + x, center.y + y, center.z + z, center.x, center.y + 0.8, center.z));
		sleepTicks(20);
		screenshot(name);
		command("gamemode survival");
	}

	/** Садится за руль кликом пустой рукой, осматривается и выходит по Shift. */
	private static void sitInCar(Vec3 center, Vec3 stand) throws Exception {
		press(MC.options.keyUse);
		waitFor(() -> MC.player.getVehicle() == clientCar() && clientCar().seatOf(MC.player) == CarEntity.DRIVER_SEAT, 10);
		sleepTicks(20);
		double eyes = onClient(() -> MC.player.getEyeY()) - center.y;
		check(eyes > 0.9 && eyes < 1.2, "eyes must be inside the cabin, got " + eyes);
		// Машина стоит передом на восток: смотрим вперёд, потом себе в лицо и сбоку через дверь.
		look(center.add(10, 0, -0.4));
		screenshot("car-inside.png");
		onClient(() -> {
			MC.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
			return null;
		});
		look(center.add(10, 4, -0.4));
		screenshot("car-driver-front.png");
		look(center.add(0.1, 2, -10));
		screenshot("car-driver-side.png");
		onClient(() -> {
			MC.options.setCameraType(CameraType.FIRST_PERSON);
			KeyMapping.set(MC.options.keyShift.getKey(), true);
			return null;
		});
		try {
			waitFor(() -> !MC.player.isPassenger(), 10);
		} finally {
			onClient(() -> {
				KeyMapping.set(MC.options.keyShift.getKey(), false);
				return null;
			});
		}
		sleepTicks(10);
		Vec3 left = onClient(() -> MC.player.position());
		check(left.z < center.z - 1.2 && Math.abs(left.y - center.y) < 0.01, "must leave at the left door, got " + left.subtract(center));
		command(String.format(Locale.ROOT, "tp @s %.2f %.2f %.2f", stand.x, stand.y, stand.z));
		target = center.add(0, 0.2, -0.9);
		sleepTicks(20);
	}

	/** Делает топливо, как игрок в выживании: бросает уголь в источник 2x2, черпает ведром и заливает в машину. */
	private static void refuel(Vec3 center, Vec3 stand) throws Exception {
		BlockPos pool = BlockPos.containing(center).offset(-9, -1, 0);
		command("gamemode survival");
		command("fill " + at(pool) + " " + at(pool.offset(1, 0, 1)) + " water");
		command("item replace entity @s weapon.mainhand with charcoal 4");
		command(String.format(Locale.ROOT, "tp @s %.2f %.2f %.2f", pool.getX() + 1.0, center.y, pool.getZ() - 1.3));
		// Прицеливаться можно только на месте: иначе сервер бросит первый уголь по старому направлению, мимо воды.
		waitFor(() -> MC.player.getMainHandItem().is(Items.CHARCOAL) && MC.player.position().distanceTo(new Vec3(pool.getX() + 1.0, center.y, pool.getZ() - 1.3)) < 0.1, 15);
		look(new Vec3(pool.getX() + 1, pool.getY() + 0.8, pool.getZ() + 1));
		for (int thrown = 1; thrown <= 4; thrown++) {
			int left = 4 - thrown;
			press(MC.options.keyDrop);
			waitFor(() -> MC.player.getMainHandItem().getCount() == left, 10);
			sleepTicks(5);
		}
		command("item replace entity @s weapon.mainhand with bucket");
		waitFor(() -> MC.player.getMainHandItem().is(Items.BUCKET), 15);
		sleepTicks(40);
		screenshot("fuel-pool.png");
		press(MC.options.keyUse);
		waitFor(() -> MC.player.getMainHandItem().is(ModItems.FUEL_BUCKET.get()), 10);
		sleepTicks(10);
		check(onClient(() -> BlockPos.betweenClosedStream(pool, pool.offset(1, 0, 1)).allMatch(pos -> MC.level.getFluidState(pos).isSource())), "client must still see the water");
		check(onServer(s -> player(s).getMainHandItem().is(ModItems.FUEL_BUCKET.get()) && player(s).getInventory().countItem(Items.CHARCOAL) == 0), "server must give the fuel and spend the charcoal");
		command(String.format(Locale.ROOT, "tp @s %.2f %.2f %.2f", stand.x, stand.y, stand.z));
		target = center.add(0, 0.2, -0.9);
		sleepTicks(20);
		onClient(() -> MC.options.hideGui = false);
		press(MC.options.keyUse);
		waitFor(() -> MC.player.getMainHandItem().is(Items.BUCKET) && !MC.player.isPassenger(), 10);
		screenshot("fuel-poured.png");
		check(onServer(s -> player(s).serverLevel().getEntitiesOfClass(CarEntity.class, player(s).getBoundingBox().inflate(12)).get(0).getFuel()) == CarEntity.FUEL_BUCKET, "one bucket must be in the tank");
		command("fill " + at(pool) + " " + at(pool.offset(1, 0, 1)) + " grass_block");
		command("clear @s");
		command("gamemode creative");
		onClient(() -> MC.options.hideGui = true);
		sleepTicks(10);
	}

	/** Едет настоящими клавишами: вперёд, с поворотом, тормозит. Потом машина возвращается на место. */
	private static void driveCar(Vec3 center, Vec3 stand) throws Exception {
		command(String.format(Locale.ROOT, "tp @s %.2f %.2f %.2f", stand.x, stand.y, stand.z));
		target = center.add(0, 0.2, -0.9);
		sleepTicks(20);
		press(MC.options.keyUse);
		waitFor(() -> MC.player.getVehicle() == clientCar() && clientCar().seatOf(MC.player) == CarEntity.DRIVER_SEAT, 10);
		look(center.add(30, 0, -0.4));
		hold(MC.options.keyUp, true);
		sleepTicks(25);
		screenshot("drive-forward.png");
		onClient(() -> MC.options.hideGui = false);
		sleepTicks(2);
		screenshot("drive-fuel.png");
		onClient(() -> MC.options.hideGui = true);
		hold(MC.options.keyLeft, true);
		sleepTicks(12);
		String turning = onClient(() -> {
			MC.options.setCameraType(CameraType.THIRD_PERSON_BACK);
			CarEntity car = clientCar();
			return String.format(Locale.ROOT, "%.3f %.3f %.3f %.3f", car.getX() - center.x, car.getSpeed(), Mth.wrapDegrees(car.getYRot() + 90), car.getSteer(1));
		});
		LOGGER.info("CW driving: x, speed, turn, steer = {}", turning);
		sleepTicks(3);
		screenshot("drive-turn.png");
		hold(MC.options.keyLeft, false);
		hold(MC.options.keyUp, false);
		hold(MC.options.keyDown, true);
		waitFor(() -> clientCar().getSpeed() <= 0, 10);
		hold(MC.options.keyDown, false);
		String[] values = turning.split(" ");
		check(Double.parseDouble(values[0]) > 5 && Double.parseDouble(values[1]) > 0.3 && Double.parseDouble(values[2]) < -5 && Double.parseDouble(values[3]) > 0.9, "car must drive east and turn left: " + turning);
		sleepTicks(20);
		// Клиент и сервер видят машину в одном месте.
		Vec3 here = onClient(() -> clientCar().position());
		Vec3 there = onServer(s -> player(s).getVehicle().position());
		float yawHere = onClient(() -> clientCar().getYRot());
		float yawThere = onServer(s -> player(s).getVehicle().getYRot());
		check(here.distanceTo(there) < 0.05 && Math.abs(Mth.wrapDegrees(yawHere - yawThere)) < 0.1, "client and server must agree: " + here + " " + there + ", " + yawHere + " " + yawThere);
		onClient(() -> {
			MC.options.setCameraType(CameraType.FIRST_PERSON);
			return null;
		});
		hold(MC.options.keyShift, true);
		try {
			waitFor(() -> !MC.player.isPassenger(), 10);
		} finally {
			hold(MC.options.keyShift, false);
		}
		command(String.format(Locale.ROOT, "tp @e[type=carworkbench:car] %.2f %.2f %.2f -90 0", center.x, center.y, center.z));
		command(String.format(Locale.ROOT, "tp @s %.2f %.2f %.2f", stand.x, stand.y, stand.z));
		sleepTicks(20);
		waitFor(() -> clientCar() != null && clientCar().position().distanceTo(center) < 0.05, 10);
	}

	private static void hold(KeyMapping key, boolean down) throws Exception {
		onClient(() -> {
			KeyMapping.set(key.getKey(), down);
			return null;
		});
	}

	private static void look(Vec3 point) throws Exception {
		target = point;
		onClient(() -> {
			aim();
			return null;
		});
		sleepTicks(10);
	}

	/** Ставит сиденья кликами с одного места: после каждого клика на машине на одно больше. */
	private static void mountSeats(int from, int to) throws Exception {
		int given = to - from + 1;
		command("item replace entity @s weapon.mainhand with carworkbench:seat " + given);
		waitFor(() -> MC.player.getMainHandItem().is(ModItems.SEAT.get()) && MC.player.getMainHandItem().getCount() == given, 15);
		for (int count = from; count <= to; count++) {
			int seats = count;
			sleepTicks(5);
			press(MC.options.keyUse);
			waitFor(() -> clientCar().seatCount() == seats && MC.player.getMainHandItem().getCount() == to - seats, 10);
		}
	}

	/** Подходит к капоту или багажнику сбоку и кликает правой кнопкой. Машина стоит передом на восток. */
	private static void clickLid(Vec3 center, boolean hood) throws Exception {
		double x = center.x + (hood ? 1.4 : -1.5);
		command(String.format(Locale.ROOT, "tp @s %.2f %.2f %.2f", x, center.y, center.z - 2.6));
		sleepTicks(10);
		target = new Vec3(x, center.y + 0.5, center.z - 0.9);
		press(MC.options.keyUse);
	}

	private static CarEntity clientCar() {
		return MC.level.getEntitiesOfClass(CarEntity.class, MC.player.getBoundingBox().inflate(12)).stream().findFirst().orElse(null);
	}

	/** Крафт верстака кликами на обычном верстаке. */
	private static void vanillaCrafting(BlockPos pos) throws Exception {
		command("gamemode survival");
		command("clear @s");
		command("setblock " + at(pos) + " crafting_table");
		command("item replace entity @s hotbar.0 with iron_ingot 8");
		command("item replace entity @s hotbar.1 with crafting_table");
		sleepTicks(20);
		press(MC.options.keyUse);
		waitFor(() -> MC.screen instanceof CraftingScreen, 5);
		click(37, 0);
		for (int slot : new int[] {1, 2, 3, 4, 6, 7, 8, 9}) {
			click(slot, 1);
		}
		click(38, 0);
		click(5, 0);
		sleepTicks(10);
		shiftClick(0);
		sleepTicks(10);
		check(onServer(s -> player(s).getInventory().countItem(ModItems.CAR_WORKBENCH.get())) == 1, "vanilla table must craft the workbench");
		check(onServer(s -> player(s).getInventory().countItem(Items.IRON_INGOT)) == 0, "iron must be spent");
		closeScreen();
	}

	/** Крафт большого верстака по раскладке со снимка экрана пользователя. */
	private static void largeWorkbenchCrafting(BlockPos pos) throws Exception {
		command("clear @s");
		command("setblock " + at(pos) + " crafting_table");
		List<String> items = List.of("iron_ingot 5", "redstone 2", "crafting_table 1", "black_dye 1");
		for (int i = 0; i < items.size(); i++) {
			command("item replace entity @s hotbar." + i + " with " + items.get(i));
		}
		sleepTicks(20);
		press(MC.options.keyUse);
		waitFor(() -> MC.screen instanceof CraftingScreen, 5);
		int[][] cells = {{1, 2, 3, 7, 9}, {4, 6}, {5}, {8}};
		for (int i = 0; i < cells.length; i++) {
			click(37 + i, 0);
			for (int cell : cells[i]) {
				click(cell, 1);
			}
		}
		waitFor(() -> MC.player.containerMenu.getSlot(0).getItem().is(ModItems.LARGE_CAR_WORKBENCH.get()), 5);
		screenshot("large-workbench-craft.png");
		shiftClick(0);
		sleepTicks(10);
		check(onServer(s -> player(s).getInventory().countItem(ModItems.LARGE_CAR_WORKBENCH.get())) == 1 && has(0, 0), "large workbench must cost everything");
		closeScreen();
		command("clear @s");
	}

	/** Большой верстак на экране 320x240: масштаб уменьшается, клики попадают в ячейки, после закрытия масштаб прежний. */
	private static void largeWindow(BlockPos pos) throws Exception {
		command("clear @s");
		command("setblock " + at(pos) + " carworkbench:large_car_workbench");
		command("item replace entity @s hotbar.0 with iron_ingot 64");
		command("item replace entity @s inventory.0 with redstone 5");
		sleepTicks(20);
		press(MC.options.keyUse);
		waitFor(() -> MC.screen instanceof CarWorkbenchScreen, 5);
		checkFits();
		// Изменение размера окна игры при открытом верстаке.
		onClient(() -> {
			MC.resizeDisplay();
			return null;
		});
		checkFits();
		WorkbenchLayout layout = WorkbenchLayout.LARGE;
		int hotbar = layout.inventoryEnd();
		click(hotbar, 0);
		for (int cell : new int[] {1, 20, 141}) {
			click(cell, 1);
		}
		click(160, 0);
		shiftClick(layout.gridEnd());
		sleepTicks(10);
		String grid = onServer(s -> IntStream.range(1, layout.gridEnd()).filter(slot -> player(s).containerMenu.getSlot(slot).hasItem())
				.mapToObj(slot -> slot + "=" + player(s).containerMenu.getSlot(slot).getItem()).collect(Collectors.joining(" ")));
		check(grid.equals("1=1 iron_ingot 2=5 redstone 20=1 iron_ingot 141=1 iron_ingot 160=61 iron_ingot"), "clicks must hit the right cells, got " + grid);
		screenshot("large-window.png");
		closeScreen();
		sleepTicks(10);
		check(has(64, 5), "closing must return everything");
		check(onClient(() -> MC.getWindow().getGuiScale() == 2 && MC.getWindow().getGuiScaledWidth() == 320), "gui scale must be restored");

		// Творческий режим: стопку протягивают по всей сетке, заполняется не больше 128 ячеек.
		command("gamemode creative");
		command("clear @s");
		sleepTicks(10);
		press(MC.options.keyUse);
		waitFor(() -> MC.screen instanceof CarWorkbenchScreen, 5);
		onServer(s -> {
			player(s).containerMenu.setCarried(new ItemStack(Items.DIRT));
			return null;
		});
		waitFor(() -> MC.player.containerMenu.getCarried().is(Items.DIRT), 5);
		onClient(() -> {
			CarWorkbenchScreen screen = (CarWorkbenchScreen) MC.screen;
			for (int i = 1; i < layout.gridEnd(); i++) {
				Slot slot = screen.getMenu().getSlot(i);
				double x = screen.getGuiLeft() + slot.x + 8;
				double y = screen.getGuiTop() + slot.y + 8;
				if (i == 1) {
					screen.mouseClicked(x, y, 2);
				}
				screen.mouseDragged(x, y, 2, 1, 0);
				if (i == layout.gridEnd() - 1) {
					screen.mouseReleased(x, y, 2);
				}
			}
			return null;
		});
		sleepTicks(10);
		long filled = onServer(s -> IntStream.range(1, layout.gridEnd()).filter(slot -> player(s).containerMenu.getSlot(slot).hasItem()).count());
		check(filled == CarWorkbenchMenu.MAX_CHANGED_SLOTS, "dragging must fill 128 cells, got " + filled);
		closeScreen();
		command("clear @s");
		command("kill @e[type=item]");
		command("gamemode survival");
		command("item replace entity @s hotbar.0 with iron_ingot 64");
		command("item replace entity @s hotbar.1 with redstone 5");
		sleepTicks(10);
	}

	private static void checkFits() throws Exception {
		onClient(() -> {
			CarWorkbenchScreen screen = (CarWorkbenchScreen) MC.screen;
			LOGGER.info("CW large screen {}x{}, scale {}, window at {},{}", screen.width, screen.height, MC.getWindow().getGuiScale(), screen.getGuiLeft(), screen.getGuiTop());
			check(screen.getGuiLeft() >= 0 && screen.getGuiTop() >= 0 && screen.width >= screen.getXSize() && screen.height >= screen.getYSize(), "large window must fit the screen");
			return null;
		});
	}

	/** Окно на самом маленьком экране 320x240 и настоящие клики мышью по координатам. */
	private static void window(BlockPos pos) throws Exception {
		command("gamemode survival");
		onClient(() -> {
			MC.getWindow().setWindowed(640, 480);
			MC.options.guiScale().set(2);
			return null;
		});
		// Windows меняет размер окна не сразу.
		waitFor(() -> {
			MC.resizeDisplay();
			return MC.getWindow().getGuiScaledWidth() == 320 && MC.getWindow().getGuiScaledHeight() == 240;
		}, 10);
		command("clear @s");
		command("setblock " + at(pos) + " carworkbench:car_workbench");
		command("item replace entity @s hotbar.0 with iron_ingot 64");
		command("item replace entity @s inventory.0 with redstone 5");
		sleepTicks(20);
		press(MC.options.keyUse);
		waitFor(() -> MC.screen instanceof CarWorkbenchScreen, 5);
		String size = onClient(() -> {
			CarWorkbenchScreen screen = (CarWorkbenchScreen) MC.screen;
			LOGGER.info("CW screen {}x{}, window {}x{} at {},{}", screen.width, screen.height, screen.getXSize(), screen.getYSize(), screen.getGuiLeft(), screen.getGuiTop());
			check(screen.getGuiLeft() >= 0 && screen.getGuiTop() >= 0 && screen.getGuiLeft() + screen.getXSize() <= screen.width
					&& screen.getGuiTop() + screen.getYSize() <= screen.height, "window must fit the screen");
			return screen.width + "x" + screen.height;
		});
		check(size.equals("320x240"), "expected a 320x240 screen, got " + size);

		int hotbar = CarWorkbenchMenu.INVENTORY_END;
		click(hotbar, 0);
		click(CarWorkbenchMenu.GRID_START, 1);
		click(CarWorkbenchMenu.GRID_START + 11, 1);
		click(CarWorkbenchMenu.GRID_START + 36, 1);
		click(CarWorkbenchMenu.GRID_END - 1, 0);
		shiftClick(CarWorkbenchMenu.GRID_END);
		sleepTicks(10);
		String grid = onServer(s -> {
			AbstractContainerMenu menu = player(s).containerMenu;
			StringBuilder text = new StringBuilder();
			for (int slot = CarWorkbenchMenu.GRID_START; slot < CarWorkbenchMenu.GRID_END; slot++) {
				if (menu.getSlot(slot).hasItem()) {
					text.append(slot).append('=').append(menu.getSlot(slot).getItem()).append(' ');
				}
			}
			return text.toString().trim();
		});
		check(grid.equals("1=1 iron_ingot 2=5 redstone 12=1 iron_ingot 37=1 iron_ingot 48=61 iron_ingot"), "clicks must hit the right cells, got " + grid);
		screenshot("window.png");
		closeScreen();
		sleepTicks(10);
		check(has(64, 5), "closing must return everything");

		// Блок исчез при открытом окне: окно закрывается, предметы возвращаются.
		press(MC.options.keyUse);
		waitFor(() -> MC.screen instanceof CarWorkbenchScreen, 5);
		int from = onServer(s -> IntStream.range(CarWorkbenchMenu.GRID_END, CarWorkbenchMenu.HOTBAR_END).filter(i -> player(s).containerMenu.getSlot(i).getItem().is(Items.IRON_INGOT)).findFirst().orElseThrow());
		shiftClick(from);
		sleepTicks(5);
		onServer(s -> s.overworld().removeBlock(pos, false));
		waitFor(() -> MC.screen == null, 5);
		sleepTicks(10);
		check(has(64, 5), "losing the block must return everything");
	}

	/** Колесо в правом нижнем углу кликами мыши, затем Shift-клик по результату. */
	private static void wheel(BlockPos pos) throws Exception {
		command("clear @s");
		command("setblock " + at(pos) + " carworkbench:car_workbench");
		command("item replace entity @s hotbar.0 with black_wool 12");
		command("item replace entity @s hotbar.1 with iron_ingot 3");
		sleepTicks(20);
		press(MC.options.keyUse);
		waitFor(() -> MC.screen instanceof CarWorkbenchScreen, 5);
		craftThreeWheels("wheel.png");
		check(onServer(s -> player(s).getInventory().countItem(ModItems.WHEEL.get())) == 3, "server must have 3 wheels");
		closeScreen();
		command("clear @s");
		command("item replace entity @s hotbar.0 with iron_ingot 64");
		command("item replace entity @s hotbar.1 with redstone 5");
		sleepTicks(10);
	}

	/** Большая деталь: каждый предмет положен кликом мыши. I – железо, G – стеклянная панель, C – медь, P – порох, S – нить, R – красная пыль, L – кожа, N – железный самородок, K – чёрный ковёр, T – поршень, H – цепь, O – красный факел, E – повторитель. */
	private static void bigPart(String screenshot, Item part, String pattern) throws Exception {
		int iron = (int) pattern.chars().filter(symbol -> symbol == 'I').count();
		command("clear @s");
		command("item replace entity @s hotbar.0 with iron_ingot 64");
		// Дну эвакуатора нужно больше стопки: остаток лежит в последней ячейке хотбара.
		if (iron > 64) {
			command("item replace entity @s hotbar.8 with iron_ingot " + (iron - 64));
		}
		command("item replace entity @s hotbar.1 with glass_pane " + Math.max(1, pattern.chars().filter(cell -> cell == 'G').count()));
		// Остального выдаём ровно столько, сколько нужно.
		String symbols = "IGCPSRLNKTHOE";
		// Ячейки хотбара занимают только нужные предметы, по порядку.
		StringBuilder slots = new StringBuilder("IG");
		List<String> extra = List.of("copper_ingot", "gunpowder", "string", "redstone", "leather", "iron_nugget", "black_carpet", "piston", "chain", "redstone_torch", "repeater");
		for (int i = 0; i < extra.size(); i++) {
			char symbol = symbols.charAt(i + 2);
			long count = pattern.chars().filter(cell -> cell == symbol).count();
			if (count > 0) {
				command("item replace entity @s hotbar." + slots.length() + " with " + extra.get(i) + " " + count);
				slots.append(symbol);
			}
		}
		sleepTicks(20);
		press(MC.options.keyUse);
		waitFor(() -> MC.screen instanceof CarWorkbenchScreen, 5);
		int hotbar = onClient(() -> ((CarWorkbenchScreen) MC.screen).getMenu().layout().inventoryEnd());
		for (char symbol : symbols.toCharArray()) {
			if (pattern.indexOf(symbol) < 0) {
				continue;
			}
			int from = hotbar + slots.indexOf(String.valueOf(symbol));
			click(from, 0);
			int placed = 0;
			for (int cell = 0; cell < pattern.length(); cell++) {
				if (pattern.charAt(cell) == symbol) {
					if (placed++ == 64) {
						click(hotbar + 8, 0);
					}
					click(CarWorkbenchMenu.GRID_START + cell, 1);
				}
			}
			if (symbol == 'I') {
				click(from, 0);
			}
		}
		waitFor(() -> MC.player.containerMenu.getSlot(0).getItem().is(part), 5);
		screenshot(screenshot);
		shiftClick(CarWorkbenchMenu.RESULT_SLOT);
		sleepTicks(10);
		closeScreen();
		check(onServer(s -> player(s).getInventory().countItem(part)) == 1 && has(Math.max(0, 64 - iron), 0), part + " must cost " + iron + " iron");
		command("clear @s");
		command("item replace entity @s hotbar.0 with iron_ingot 64");
		command("item replace entity @s hotbar.1 with redstone 5");
		sleepTicks(10);
	}

	/** 12 чёрной шерсти и 3 железа лежат в первых ячейках хотбара. Состояние проверяется глазами клиента. */
	private static void craftThreeWheels(String screenshot) throws Exception {
		int hotbar = CarWorkbenchMenu.INVENTORY_END;
		int corner = CarWorkbenchMenu.GRID_START + 9 + 12;
		click(hotbar, 0);
		for (int i = 0; i < 3; i++) {
			for (int cell : new int[] {1, 3, 5, 7}) {
				click(corner + cell % 3 + cell / 3 * 12, 1);
			}
		}
		click(hotbar + 1, 0);
		click(corner + 13, 0);
		waitFor(() -> MC.player.containerMenu.getSlot(0).getItem().is(ModItems.WHEEL.get()), 5);
		screenshot(screenshot);
		click(CarWorkbenchMenu.RESULT_SLOT, 0);
		click(hotbar, 0);
		sleepTicks(10);
		String after = onClient(() -> MC.player.containerMenu.getSlot(corner + 1).getItem() + ", " + MC.player.containerMenu.getSlot(0).getItem() + ", " + MC.player.containerMenu.getSlot(hotbar).getItem());
		check(after.equals("2 black_wool, 1 wheel, 1 wheel"), "one wheel must be taken, got " + after);
		shiftClick(CarWorkbenchMenu.RESULT_SLOT);
		sleepTicks(20);
		boolean empty = onClient(() -> IntStream.range(0, CarWorkbenchMenu.GRID_END).noneMatch(slot -> MC.player.containerMenu.getSlot(slot).hasItem()));
		check(empty && onClient(() -> MC.player.getInventory().countItem(ModItems.WHEEL.get())) == 3, "client must see 3 wheels and an empty grid");
	}

	/** Вход на настоящий выделенный сервер. Блок и предметы готовит ServerSmokeTest. */
	private static void dedicatedServer() throws Exception {
		String address = "127.0.0.1:25599";
		// Сервер запускается одновременно с клиентом и до полной готовности отвечает отказом, поэтому пробуем несколько раз.
		for (int attempt = 0; attempt < 45 && MC.level == null; attempt++) {
			Thread.sleep(2000);
			onClient(() -> {
				ConnectScreen.startConnecting(new TitleScreen(), MC, ServerAddress.parseString(address), new ServerData("test", address, false), false);
				return null;
			});
			waitFor(() -> MC.level != null || MC.screen instanceof DisconnectedScreen, 40);
		}
		check(MC.level != null, "server must accept the connection");
		waitInWorld();
		long recipes = onClient(() -> (long) MC.level.getRecipeManager().getAllRecipesFor(ModRecipes.CAR_CRAFTING.get()).size());
		check(!MC.hasSingleplayerServer() && recipes >= 2, "recipes must arrive from the server, got " + recipes);
		int players = Integer.getInteger("cw.players", 1);
		waitFor(() -> MC.player.connection.getOnlinePlayers().size() >= players, 120);
		sleepTicks(20);
		onClient(() -> {
			target = Vec3.atCenterOf(BlockPos.findClosestMatch(MC.player.blockPosition(), 3, 3, at -> MC.level.getBlockState(at).is(ModBlocks.CAR_WORKBENCH.get())).orElseThrow());
			return null;
		});
		sleepTicks(10);
		press(MC.options.keyUse);
		waitFor(() -> MC.screen instanceof CarWorkbenchScreen, 10);
		sleepTicks(5);
		craftThreeWheels("server-wheel.png");
		closeScreen();

		// Большой верстак: ServerSmokeTest при открытии кладёт по 2 слитка золота во все 160 ячеек. Лишние изменения за один клик сервер не простил бы.
		onClient(() -> {
			target = Vec3.atCenterOf(BlockPos.findClosestMatch(MC.player.blockPosition(), 3, 3, at -> MC.level.getBlockState(at).is(ModBlocks.LARGE_CAR_WORKBENCH.get())).orElseThrow());
			return null;
		});
		sleepTicks(10);
		press(MC.options.keyUse);
		waitFor(() -> MC.screen instanceof CarWorkbenchScreen screen && screen.getMenu().layout() == WorkbenchLayout.LARGE, 10);
		waitFor(() -> MC.player.containerMenu.getSlot(0).getItem().is(Items.SPONGE), 10);
		screenshot("server-large.png");
		click(CarWorkbenchMenu.RESULT_SLOT, 0);
		waitFor(() -> MC.player.containerMenu.getSlot(160).getItem().getCount() == 1 && MC.player.containerMenu.getSlot(0).getItem().is(Items.SPONGE), 10);
		click(WorkbenchLayout.LARGE.inventoryEnd() + 8, 0);
		shiftClick(CarWorkbenchMenu.RESULT_SLOT);
		waitFor(() -> MC.level != null && MC.player.getInventory().countItem(Items.SPONGE) == 2
				&& IntStream.range(0, WorkbenchLayout.LARGE.gridEnd()).noneMatch(slot -> MC.player.containerMenu.getSlot(slot).hasItem()), 10);
		closeScreen();
		sleepTicks(10);
		leaveWorld();
	}

	private static void russian(BlockPos pos) throws Exception {
		onClient(() -> {
			MC.getLanguageManager().setSelected("ru_ru");
			return MC.reloadResourcePacks();
		});
		Thread.sleep(1000);
		waitFor(() -> MC.getOverlay() == null, 60);
		String parts = onClient(() -> Stream.of(ModItems.WHEEL, ModItems.ENGINE, ModItems.STEERING_WHEEL, ModItems.SEAT, ModItems.CAR_BODY, ModItems.CAR_SIDE, ModItems.CAR_HOOD, ModItems.CAR_TRUNK, ModItems.WINDSHIELD, ModItems.REAR_WINDOW, ModItems.FRONT_SIDE_WINDOW, ModItems.REAR_SIDE_WINDOW, ModItems.CAR_AXLES, ModItems.IRON_BEAM, ModItems.CAR_BOTTOM, ModItems.FUEL_BUCKET, ModItems.TRUCK_SIDE, ModItems.TRUCK_BODY, ModItems.TRUCK_BOTTOM, ModItems.TRUCK_CHASSIS, ModItems.TRUCK_WHEEL, ModItems.TRUCK_BOOM, ModItems.TRUCK_HOOD, ModItems.TRUCK_ENGINE)
				.map(part -> part.get().getDescription().getString()).collect(Collectors.joining(", ")));
		check(parts.equals("Колесо, Двигатель, Руль, Сиденье, Кузов, Бок автомобиля, Капот, Багажник, Лобовое стекло, Заднее стекло, Переднее боковое стекло, Заднее боковое стекло, Оси с валом, Железный брус, Дно машины, Ведро топлива, Бок эвакуатора, Кузов эвакуатора, Дно эвакуатора, Ходовая часть эвакуатора, Колесо эвакуатора, Стрела эвакуатора, Капот эвакуатора, Двигатель эвакуатора"), "russian part names, got " + parts);
		String name = onClient(() -> ModItems.CAR_WORKBENCH.get().getDescription().getString() + "/" + ModCreativeTabs.MAIN.get().getDisplayName().getString());
		check(name.equals("Автомобильный верстак/Автомобильный верстак"), "russian names, got " + name);
		check(onClient(() -> ModItems.LARGE_CAR_WORKBENCH.get().getDescription().getString()).equals("Большой автомобильный верстак"), "russian large workbench name");
		command("setblock " + at(pos) + " carworkbench:large_car_workbench");
		sleepTicks(20);
		press(MC.options.keyUse);
		waitFor(() -> MC.screen instanceof CarWorkbenchScreen, 5);
		sleepTicks(5);
		screenshot("large-window-ru.png");
		closeScreen();
		command("setblock " + at(pos) + " carworkbench:car_workbench");
		sleepTicks(20);
		press(MC.options.keyUse);
		waitFor(() -> MC.screen instanceof CarWorkbenchScreen, 5);
		sleepTicks(5);
		screenshot("window-ru.png");
	}

	/** Выход из мира с предметами в открытом окне: после входа они у игрока или лежат рядом. */
	private static void reopenWorld(String id, BlockPos pos) throws Exception {
		int from = onServer(s -> IntStream.range(CarWorkbenchMenu.GRID_END, CarWorkbenchMenu.HOTBAR_END).filter(i -> player(s).containerMenu.getSlot(i).getItem().is(Items.IRON_INGOT)).findFirst().orElseThrow());
		shiftClick(from);
		sleepTicks(10);
		check(!has(64, 5), "iron must be in the grid before leaving");
		LOGGER.info("CW iron before: {}", ironPlaces());
		leaveWorld();
		onClient(() -> {
			MC.getLanguageManager().setSelected("en_us");
			MC.createWorldOpenFlows().loadLevel(new TitleScreen(), id);
			return null;
		});
		waitInWorld();
		sleepTicks(40);
		LOGGER.info("CW iron after: {}", ironPlaces());
		// Только рядом с игроком: дальше может лежать железо с голема из деревни.
		int iron = onServer(s -> player(s).getInventory().countItem(Items.IRON_INGOT)
				+ s.overworld().getEntities(EntityType.ITEM, item -> item.getItem().is(Items.IRON_INGOT) && item.distanceTo(player(s)) < 16).stream().mapToInt(item -> item.getItem().getCount()).sum());
		check(iron == 64, "leaving the world must keep 64 iron, got " + iron);
	}

	private static String ironPlaces() {
		return onServer(s -> "inventory " + player(s).getInventory().countItem(Items.IRON_INGOT) + ", player at " + player(s).blockPosition().toShortString() + ", ground "
				+ s.overworld().getEntities(EntityType.ITEM, item -> item.getItem().is(Items.IRON_INGOT)).stream()
						.map(item -> item.getItem().getCount() + " at " + item.blockPosition().toShortString() + " age " + item.getAge()).toList());
	}

	private static boolean has(int iron, int redstone) {
		return onServer(s -> player(s).getInventory().countItem(Items.IRON_INGOT) == iron && player(s).getInventory().countItem(Items.REDSTONE) == redstone);
	}

	private static String at(BlockPos pos) {
		return pos.getX() + " " + pos.getY() + " " + pos.getZ();
	}

	/** Клик мышью по центру ячейки: заодно проверяет, что координаты ячеек верны. */
	private static void click(int slot, int button) throws Exception {
		onClient(() -> {
			AbstractContainerScreen<?> screen = (AbstractContainerScreen<?>) MC.screen;
			Slot target = screen.getMenu().getSlot(slot);
			double x = screen.getGuiLeft() + target.x + 8;
			double y = screen.getGuiTop() + target.y + 8;
			screen.mouseClicked(x, y, button);
			screen.mouseReleased(x, y, button);
			return null;
		});
		// Пауза, чтобы игра не приняла клики за двойной.
		sleepTicks(6);
	}

	/** Клавишу Shift окно без фокуса не видит, поэтому отправляем сам Shift-клик. */
	private static void shiftClick(int slot) throws Exception {
		onClient(() -> {
			MC.gameMode.handleInventoryMouseClick(MC.player.containerMenu.containerId, slot, 0, ClickType.QUICK_MOVE, MC.player);
			return null;
		});
	}

	private static void closeScreen() throws Exception {
		onClient(() -> {
			MC.screen.onClose();
			return null;
		});
		sleepTicks(5);
	}

	private static void creativeTab() throws Exception {
		command("gamemode creative");
		sleepTicks(20);
		CreativeModeInventoryScreen screen = onClient(() -> {
			CreativeModeInventoryScreen created = new CreativeModeInventoryScreen(MC.player, MC.level.enabledFeatures(), false);
			MC.setScreen(created);
			return created;
		});
		sleepTicks(5);
		onClient(() -> {
			ObfuscationReflectionHelper.findMethod(CreativeModeInventoryScreen.class, "m_98560_", CreativeModeTab.class).invoke(screen, ModCreativeTabs.MAIN.get());
			return null;
		});
		sleepTicks(5);
		int items = onClient(() -> ModCreativeTabs.MAIN.get().getDisplayItems().size());
		check(items == ForgeRegistries.ITEMS.getKeys().stream().filter(key -> key.getNamespace().equals(CarWorkbenchMod.MOD_ID)).count(), "tab must list every mod item, got " + items);
		screenshot("tab.png");
		onClient(() -> {
			MC.setScreen(null);
			return null;
		});
	}

	/** Настоящая мышь и другие игроки могут сбить взгляд, поэтому целимся прямо перед каждым действием. */
	private static void aim() {
		MC.player.lookAt(EntityAnchorArgument.Anchor.EYES, target);
	}

	private static void press(KeyMapping key) throws Exception {
		onClient(() -> {
			aim();
			KeyMapping.click(key.getKey());
			return null;
		});
	}

	private static void createWorld(String id, boolean flat) throws Exception {
		MC.execute(() -> MC.createWorldOpenFlows().createFreshLevel(id,
				// Мирная сложность: иначе слизни плоского мира встают перед машиной и принимают удар на себя.
				new LevelSettings(id, GameType.CREATIVE, false, Difficulty.PEACEFUL, true, new GameRules(), WorldDataConfiguration.DEFAULT),
				new WorldOptions(42L, true, false),
				access -> access.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(flat ? WorldPresets.FLAT : WorldPresets.NORMAL).value().createWorldDimensions()));
		waitInWorld();
	}

	private static void waitInWorld() throws Exception {
		waitFor(() -> {
			// С некоторыми модами игра предупреждает об экспериментальных настройках мира: соглашаемся первой кнопкой.
			if (MC.level == null && MC.screen instanceof ConfirmScreen confirm) {
				LOGGER.info("CW confirm screen: {}", confirm.getTitle().getString());
				confirm.children().stream().filter(Button.class::isInstance).map(Button.class::cast).findFirst().orElseThrow().onPress();
			}
			return MC.level != null && MC.player != null && MC.screen == null;
		}, 60);
		sleepTicks(60);
	}

	private static void leaveWorld() throws Exception {
		onClient(() -> {
			MC.level.disconnect();
			MC.clearLevel(new GenericDirtMessageScreen(Component.literal("saving")));
			MC.setScreen(new TitleScreen());
			return null;
		});
		sleepTicks(20);
	}

	private static ServerPlayer player(MinecraftServer server) {
		return server.getPlayerList().getPlayers().get(0);
	}

	private static void command(String command) throws Exception {
		onClient(() -> {
			MC.player.connection.sendCommand(command);
			return null;
		});
	}

	private static void screenshot(String name) throws Exception {
		onClient(() -> {
			Screenshot.grab(MC.gameDirectory, name, MC.getMainRenderTarget(), message -> LOGGER.info("CW screenshot {}", message.getString()));
			return null;
		});
		sleepTicks(10);
	}

	private static void sleepTicks(int ticks) throws InterruptedException {
		Thread.sleep(ticks * 50L);
	}

	private interface ServerCall<T> {
		T apply(MinecraftServer server);
	}

	private static <T> T onServer(ServerCall<T> call) {
		MinecraftServer server = MC.getSingleplayerServer();
		return server.submit(() -> call.apply(server)).join();
	}

	private static <T> T onClient(Callable<T> call) throws Exception {
		return MC.submit(() -> {
			try {
				return call.call();
			} catch (Exception e) {
				throw new RuntimeException(e);
			}
		}).join();
	}

	private static void waitFor(BooleanSupplier condition, int seconds) throws Exception {
		for (int i = 0; i < seconds * 10; i++) {
			if (MC.submit(condition::getAsBoolean).join()) {
				return;
			}

			Thread.sleep(100);
		}

		String state = onClient(() -> "screen " + MC.screen + ", overlay " + MC.getOverlay() + ", player " + (MC.player == null ? null : MC.player.position() + " rot " + MC.player.getXRot() + "/" + MC.player.getYRot()
				+ " using " + MC.player.isUsingItem()) + ", hit " + (MC.hitResult instanceof BlockHitResult hit ? MC.level.getBlockState(hit.getBlockPos()) + " " + hit.getBlockPos() + " " + hit.getType() : MC.hitResult));
		onClient(() -> {
			Screenshot.grab(MC.gameDirectory, "timeout.png", MC.getMainRenderTarget(), message -> { });
			return null;
		});
		throw new AssertionError("timeout: " + state);
	}

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new AssertionError(message);
		}
	}
}
