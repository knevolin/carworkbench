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

	public static final RegistryObject<MenuType<CarWorkbenchMenu>> CAR_WORKBENCH = MENUS.register("car_workbench",
			() -> new MenuType<>(CarWorkbenchMenu::new, FeatureFlags.VANILLA_SET));

	private ModMenus() {
	}

	public static void initialize(IEventBus modBus) {
		MENUS.register(modBus);
	}
}
