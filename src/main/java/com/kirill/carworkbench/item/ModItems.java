package com.kirill.carworkbench.item;

import com.kirill.carworkbench.CarWorkbenchMod;
import com.kirill.carworkbench.block.ModBlocks;

import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModItems {
	static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, CarWorkbenchMod.MOD_ID);

	public static final RegistryObject<Item> CAR_WORKBENCH = ITEMS.register("car_workbench",
			() -> new BlockItem(ModBlocks.CAR_WORKBENCH.get(), new Item.Properties()));
	public static final RegistryObject<Item> LARGE_CAR_WORKBENCH = ITEMS.register("large_car_workbench",
			() -> new BlockItem(ModBlocks.LARGE_CAR_WORKBENCH.get(), new Item.Properties()));

	public static final RegistryObject<Item> WHEEL = part("wheel");
	public static final RegistryObject<Item> ENGINE = part("engine");
	public static final RegistryObject<Item> STEERING_WHEEL = part("steering_wheel");
	public static final RegistryObject<Item> SEAT = part("seat");
	public static final RegistryObject<Item> CAR_BODY = part("car_body");
	public static final RegistryObject<Item> CAR_SIDE = part("car_side");
	public static final RegistryObject<Item> CAR_HOOD = part("car_hood");
	public static final RegistryObject<Item> CAR_TRUNK = part("car_trunk");
	public static final RegistryObject<Item> WINDSHIELD = part("windshield");
	public static final RegistryObject<Item> FRONT_SIDE_WINDOW = part("front_side_window");
	public static final RegistryObject<Item> REAR_SIDE_WINDOW = part("rear_side_window");
	public static final RegistryObject<Item> REAR_WINDOW = part("rear_window");
	public static final RegistryObject<Item> CAR_AXLES = part("car_axles");
	public static final RegistryObject<Item> IRON_BEAM = part("iron_beam");
	public static final RegistryObject<Item> CAR_BOTTOM = ITEMS.register("car_bottom", () -> new CarBottomItem(new Item.Properties()));

	/** Не крафтится: его черпают из воды с углём, см. FuelBrewing. */
	public static final RegistryObject<Item> FUEL_BUCKET = ITEMS.register("fuel_bucket",
			() -> new Item(new Item.Properties().stacksTo(1).craftRemainder(Items.BUCKET)));

	/** Эвакуатор: отдельная машина. Бок собирается только на большом верстаке. */
	public static final RegistryObject<Item> TRUCK_SIDE = part("truck_side");
	public static final RegistryObject<Item> TRUCK_BODY = part("truck_body");
	public static final RegistryObject<Item> TRUCK_CHASSIS = part("truck_chassis");
	public static final RegistryObject<Item> TRUCK_WHEEL = part("truck_wheel");
	public static final RegistryObject<Item> TRUCK_BOOM = part("truck_boom");
	public static final RegistryObject<Item> TRUCK_HOOD = part("truck_hood");
	public static final RegistryObject<Item> TRUCK_ENGINE = part("truck_engine");
	public static final RegistryObject<Item> TRUCK_BOTTOM = ITEMS.register("truck_bottom", () -> new TruckBottomItem(new Item.Properties()));

	private ModItems() {
	}

	private static RegistryObject<Item> part(String name) {
		return ITEMS.register(name, () -> new Item(new Item.Properties()));
	}

	public static void initialize(IEventBus modBus) {
		ITEMS.register(modBus);
	}
}
