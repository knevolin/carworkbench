package com.kirill.carworkbench.item;

import com.kirill.carworkbench.entity.CarEntity;
import com.kirill.carworkbench.entity.ModEntities;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Дно машины: правый клик по земле ставит его боком к игроку, передом влево. */
public class CarBottomItem extends Item {
	public CarBottomItem(Properties properties) {
		super(properties);
	}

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
		Vec3 click = context.getClickLocation();
		CarEntity car = new CarEntity(ModEntities.CAR.get(), level);
		// Центр на стыке блоков: дно занимает ровно 2x4 блока.
		car.moveTo(Math.round(click.x), replaceable ? pos.getY() : click.y, Math.round(click.z), context.getHorizontalDirection().getCounterClockWise().toYRot(), 0);
		if (!car.hasRoom(false)) {
			if (player != null && !level.isClientSide) {
				player.displayClientMessage(Component.translatable("message.carworkbench.no_room_for_bottom"), true);
			}
			return InteractionResult.FAIL;
		}
		if (!level.isClientSide) {
			level.addFreshEntity(car);
			car.playSound(SoundEvents.METAL_PLACE, 1, 1);
			if (player == null || !player.getAbilities().instabuild) {
				context.getItemInHand().shrink(1);
			}
		}
		return InteractionResult.sidedSuccess(level.isClientSide);
	}
}
