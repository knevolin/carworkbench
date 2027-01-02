package com.kirill.carworkbench.item;

import com.kirill.carworkbench.entity.ModEntities;
import com.kirill.carworkbench.entity.TowTruckEntity;

import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Дно эвакуатора, 3x8 блоков. */
public class TruckBottomItem extends VehicleBottomItem<TowTruckEntity> {
	public TruckBottomItem(Properties properties) {
		super("message.carworkbench.no_room_for_truck_bottom", properties);
	}

	@Override
	protected TowTruckEntity create(Level level) {
		return new TowTruckEntity(ModEntities.TOW_TRUCK.get(), level);
	}

	@Override
	protected boolean hasRoom(TowTruckEntity truck) {
		return truck.hasRoom(false);
	}

	/** По длине центр на стыке блоков, а по ширине, она нечётная, посередине блока. */
	@Override
	protected Vec3 center(Vec3 click, Direction front) {
		boolean alongX = front.getAxis() == Direction.Axis.X;
		return new Vec3(alongX ? Math.round(click.x) : Math.floor(click.x) + 0.5, click.y, alongX ? Math.floor(click.z) + 0.5 : Math.round(click.z));
	}
}
