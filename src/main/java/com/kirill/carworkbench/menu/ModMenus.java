package com.kirill.carworkbench.menu;

import com.kirill.carworkbench.CarWorkbenchMod;

import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModMenus {
	private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(ForgeRegistries.MENU_TYPES, CarWorkbenchMod.MOD_ID);

	public static final RegistryObject<MenuType<CarWorkbenchMenu>> CAR_WORKBENCH = register("car_workbench", WorkbenchLayout.SMALL);
	public static final RegistryObject<MenuType<CarWorkbenchMenu>> LARGE_CAR_WORKBENCH = register("large_car_workbench", WorkbenchLayout.LARGE);

	private ModMenus() {
	}

	private static RegistryObject<MenuType<CarWorkbenchMenu>> register(String name, WorkbenchLayout layout) {
		return MENUS.register(name, () -> new MenuType<>((id, inventory) -> new CarWorkbenchMenu(layout, id, inventory), FeatureFlags.VANILLA_SET));
	}

	public static void initialize(IEventBus modBus) {
		MENUS.register(modBus);
	}
}
