package com.kirill.carworkbench.item;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraftforge.event.entity.player.FillBucketEvent;
import net.minecraftforge.eventbus.api.Event;

/** Топливо: в бесконечный источник 2x2 бросают четыре древесных угля и черпают пустым ведром. Уголь тратится, вода остаётся. */
public final class FuelBrewing {
	public static final int CHARCOAL = 4;

	private FuelBrewing() {
	}

	/** Игра сообщает о каждом клике ведром до того, как наполнить его. Выполняется и у игрока, и на сервере, чтобы вода у игрока не мигала. */
	public static void onFillBucket(FillBucketEvent event) {
		Player player = event.getEntity();
		ItemStack bucket = event.getEmptyBucket();
		if (!bucket.is(Items.BUCKET) || !(event.getTarget() instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) {
			return;
		}
		Level level = event.getLevel();
		BlockPos pos = hit.getBlockPos();
		if (!level.mayInteract(player, pos) || !player.mayUseItemAt(pos.relative(hit.getDirection()), hit.getDirection(), bucket)) {
			return;
		}
		List<ItemEntity> charcoal = findCharcoal(level, pos);
		if (charcoal.isEmpty()) {
			return;
		}
		ItemStack fuel = new ItemStack(ModItems.FUEL_BUCKET.get());
		if (!level.isClientSide) {
			spend(charcoal);
			// В творческом режиме пустое ведро остаётся в руке, поэтому топливо кладём в инвентарь сами, как игра кладёт воду.
			if (player.getAbilities().instabuild && !player.getInventory().contains(fuel)) {
				player.getInventory().add(fuel.copy());
			}
		}
		player.playSound(SoundEvents.BUCKET_FILL, 1, 1);
		event.setFilledBucket(fuel);
		event.setResult(Event.Result.ALLOW);
	}

	/** Уголь в одном из четырёх квадратов 2x2, куда входит этот блок. Пустой список, если воды или угля не хватает. */
	private static List<ItemEntity> findCharcoal(Level level, BlockPos pos) {
		for (int x = -1; x <= 0; x++) {
			for (int z = -1; z <= 0; z++) {
				BlockPos corner = pos.offset(x, 0, z);
				if (!isPool(level, corner)) {
					continue;
				}
				// Уголь плавает у поверхности, поэтому смотрим и немного выше воды.
				AABB pool = new AABB(corner, corner.offset(2, 1, 2)).expandTowards(0, 0.5, 0);
				List<ItemEntity> charcoal = level.getEntitiesOfClass(ItemEntity.class, pool, item -> item.isAlive() && item.getItem().is(Items.CHARCOAL));
				if (charcoal.stream().mapToInt(item -> item.getItem().getCount()).sum() >= CHARCOAL) {
					return charcoal;
				}
			}
		}
		return List.of();
	}

	private static boolean isPool(Level level, BlockPos corner) {
		for (BlockPos pos : BlockPos.betweenClosed(corner, corner.offset(1, 0, 1))) {
			if (!level.getBlockState(pos).is(Blocks.WATER) || !level.getFluidState(pos).isSource()) {
				return false;
			}
		}
		return true;
	}

	private static void spend(List<ItemEntity> charcoal) {
		int left = CHARCOAL;
		for (ItemEntity item : charcoal) {
			ItemStack rest = item.getItem().copy();
			int taken = Math.min(left, rest.getCount());
			rest.shrink(taken);
			left -= taken;
			if (rest.isEmpty()) {
				item.discard();
			} else {
				item.setItem(rest);
			}
			if (left == 0) {
				return;
			}
		}
	}
}
