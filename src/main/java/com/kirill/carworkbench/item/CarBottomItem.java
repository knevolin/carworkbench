package com.kirill.carworkbench.item;

import com.kirill.carworkbench.entity.CarEntity;
import com.kirill.carworkbench.entity.ModEntities;

import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Дно легковой машины, 2x4 блока. */
public class CarBottomItem extends VehicleBottomItem<CarEntity> {
	public CarBottomItem(Properties properties) {
		super("message.carworkbench.no_room_for_bottom", properties);
	}

	@Override
	protected CarEntity create(Level level) {
		return new CarEntity(ModEntities.CAR.get(), level);
	}

	@Override
	protected boolean hasRoom(CarEntity car) {
		return car.hasRoom(false);
	}

	/** Обе стороны чётные: центр на стыке блоков. */
	@Override
	protected Vec3 center(Vec3 click, Direction front) {
		return new Vec3(Math.round(click.x), click.y, Math.round(click.z));
	}
}
