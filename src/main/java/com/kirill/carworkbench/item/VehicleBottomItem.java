package com.kirill.carworkbench.item;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Дно машины: правый клик по земле ставит его боком к игроку, передом влево. */
abstract class VehicleBottomItem<T extends Entity> extends Item {
	private final String noRoomMessage;

	VehicleBottomItem(String noRoomMessage, Properties properties) {
		super(properties);
		this.noRoomMessage = noRoomMessage;
	}

	protected abstract T create(Level level);

	protected abstract boolean hasRoom(T vehicle);

	/** Середина машины рядом с точкой клика, чтобы дно занимало целые блоки. front – куда смотрит перед. */
	protected abstract Vec3 center(Vec3 click, Direction front);

	@Override
	public InteractionResult useOn(UseOnContext context) {
		Level level = context.getLevel();
		Player player = context.getPlayer();
		BlockPos pos = context.getClickedPos();
		// Высокая трава и снег не мешают, как и при установке обычных блоков.
		boolean replaceable = level.getBlockState(pos).canBeReplaced();
		if (!replaceable && context.getClickedFace() != Direction.UP) {
			return InteractionResult.PASS;
		}
		Direction front = context.getHorizontalDirection().getCounterClockWise();
		Vec3 click = context.getClickLocation();
		Vec3 center = center(click, front);
		T vehicle = create(level);
		vehicle.moveTo(center.x, replaceable ? pos.getY() : click.y, center.z, front.toYRot(), 0);
		if (!hasRoom(vehicle)) {
			if (player != null && !level.isClientSide) {
				player.displayClientMessage(Component.translatable(noRoomMessage), true);
			}
			return InteractionResult.FAIL;
		}
		if (!level.isClientSide) {
			level.addFreshEntity(vehicle);
			vehicle.playSound(SoundEvents.METAL_PLACE, 1, 1);
			if (player == null || !player.getAbilities().instabuild) {
				context.getItemInHand().shrink(1);
			}
		}
		return InteractionResult.sidedSuccess(level.isClientSide);
	}
}
