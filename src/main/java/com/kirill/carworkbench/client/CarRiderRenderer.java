package com.kirill.carworkbench.client;

import com.kirill.carworkbench.CarWorkbenchMod;
import com.kirill.carworkbench.entity.CarEntity;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Машина ниже игрока в полный рост, поэтому сидящего рисуем меньше: голова помещается под крышу, а сам он сидит на подушке. */
@Mod.EventBusSubscriber(modid = CarWorkbenchMod.MOD_ID, value = Dist.CLIENT)
public final class CarRiderRenderer {
	private static final float SCALE = 0.6F;
	/** Высота от ступней до низа сидящей фигуры в полном размере. */
	private static final float SITTING_HEIGHT = 0.585F;

	private CarRiderRenderer() {
	}

	/** Последними в очереди: если другой мод отменит отрисовку, менять ничего не нужно. */
	@SubscribeEvent(priority = EventPriority.LOWEST)
	public static void beforeRider(RenderLivingEvent.Pre<?, ?> event) {
		LivingEntity rider = event.getEntity();
		if (rider.getVehicle() instanceof CarEntity) {
			PoseStack poseStack = event.getPoseStack();
			poseStack.pushPose();
			poseStack.translate(0, rider.getEyeHeight() - CarEntity.RIDER_EYES + CarEntity.CUSHION - SITTING_HEIGHT * SCALE, 0);
			poseStack.scale(SCALE, SCALE, SCALE);
		}
	}

	@SubscribeEvent(priority = EventPriority.HIGHEST)
	public static void afterRider(RenderLivingEvent.Post<?, ?> event) {
		if (event.getEntity().getVehicle() instanceof CarEntity) {
			event.getPoseStack().popPose();
		}
	}
}
