package com.kirill.carworkbench.block;

import com.kirill.carworkbench.CarWorkbenchMod;
import com.kirill.carworkbench.menu.WorkbenchLayout;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModBlocks {
	private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, CarWorkbenchMod.MOD_ID);

	/** Твёрдость и взрывоустойчивость между верстаком и железным блоком. Без кирки блок не выпадает. */
	public static final RegistryObject<Block> CAR_WORKBENCH = register("car_workbench", WorkbenchLayout.SMALL);
	/** Такой же, но с сеткой 20x8. */
	public static final RegistryObject<Block> LARGE_CAR_WORKBENCH = register("large_car_workbench", WorkbenchLayout.LARGE);

	private ModBlocks() {
	}

	private static RegistryObject<Block> register(String name, WorkbenchLayout layout) {
		return BLOCKS.register(name, () -> new CarWorkbenchBlock(layout, BlockBehaviour.Properties.of()
					.mapColor(MapColor.METAL)
					.strength(3.5F, 6.0F)
					.sound(SoundType.METAL)
					.requiresCorrectToolForDrops()));
	}

	public static void initialize(IEventBus modBus) {
		BLOCKS.register(modBus);
	}
}
