package com.kirill.carworkbench.item;

import com.kirill.carworkbench.CarWorkbenchMod;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

public final class ModCreativeTabs {
	private static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, CarWorkbenchMod.MOD_ID);

	/** Показывает все предметы мода в порядке регистрации, поэтому новые детали попадут сюда сами. */
	public static final RegistryObject<CreativeModeTab> MAIN = TABS.register("main", () -> CreativeModeTab.builder()
			.title(Component.translatable("itemGroup.carworkbench"))
			.icon(() -> ModItems.CAR_WORKBENCH.get().getDefaultInstance())
			.displayItems((parameters, output) -> ModItems.ITEMS.getEntries().forEach(item -> output.accept(item.get())))
			.build());

	private ModCreativeTabs() {
	}

	public static void initialize(IEventBus modBus) {
		TABS.register(modBus);
	}
}
