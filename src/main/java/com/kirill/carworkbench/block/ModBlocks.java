package com.kirill.carworkbench.block;

import com.kirill.carworkbench.CarWorkbenchMod;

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
	public static final RegistryObject<Block> CAR_WORKBENCH = BLOCKS.register("car_workbench",
			() -> new CarWorkbenchBlock(BlockBehaviour.Properties.of()
					.mapColor(MapColor.METAL)
					.strength(3.5F, 6.0F)
					.sound(SoundType.METAL)
					.requiresCorrectToolForDrops()));

	private ModBlocks() {
	}

	public static void initialize(IEventBus modBus) {
		BLOCKS.register(modBus);
	}
}
