package com.kirill.carworkbench.entity;

import com.kirill.carworkbench.CarWorkbenchMod;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModEntities {
	private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, CarWorkbenchMod.MOD_ID);

	/** Настоящие размеры зависят от поворота и кузова, их считает CarEntity. */
	public static final RegistryObject<EntityType<CarEntity>> CAR = ENTITIES.register("car",
			() -> EntityType.Builder.<CarEntity>of(CarEntity::new, MobCategory.MISC)
					.sized(CarEntity.WIDTH, CarEntity.BODY_HEIGHT)
					.clientTrackingRange(10)
					// Положение каждый тик: машина быстрая.
					.updateInterval(1)
					.fireImmune()
					.build("car"));

	public static final RegistryObject<EntityType<TowTruckEntity>> TOW_TRUCK = ENTITIES.register("tow_truck",
			() -> EntityType.Builder.<TowTruckEntity>of(TowTruckEntity::new, MobCategory.MISC)
					.sized(TowTruckEntity.WIDTH, TowTruckEntity.BODY_HEIGHT)
					.clientTrackingRange(10)
					.updateInterval(1)
					.fireImmune()
					.build("tow_truck"));

	private ModEntities() {
	}

	public static void initialize(IEventBus modBus) {
		ENTITIES.register(modBus);
	}
}
