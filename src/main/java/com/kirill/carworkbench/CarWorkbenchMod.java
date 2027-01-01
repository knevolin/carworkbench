package com.kirill.carworkbench;

import com.kirill.carworkbench.block.ModBlocks;
import com.kirill.carworkbench.entity.ModEntities;
import com.kirill.carworkbench.item.FuelBrewing;
import com.kirill.carworkbench.item.ModCreativeTabs;
import com.kirill.carworkbench.item.ModItems;
import com.kirill.carworkbench.menu.ModMenus;
import com.kirill.carworkbench.recipe.ModRecipes;

import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

/** Точка входа: выполняется и на клиенте, и на выделенном сервере. */
@Mod(CarWorkbenchMod.MOD_ID)
public class CarWorkbenchMod {
	public static final String MOD_ID = "carworkbench";

	// get() вместо параметра конструктора: так мод запускается и на более ранних сборках Forge 47.
	@SuppressWarnings("removal")
	public CarWorkbenchMod() {
		IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
		ModBlocks.initialize(modBus);
		ModItems.initialize(modBus);
		ModEntities.initialize(modBus);
		ModMenus.initialize(modBus);
		ModRecipes.initialize(modBus);
		ModCreativeTabs.initialize(modBus);
		MinecraftForge.EVENT_BUS.addListener(FuelBrewing::onFillBucket);
	}
}
