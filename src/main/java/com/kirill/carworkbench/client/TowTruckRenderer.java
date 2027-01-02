package com.kirill.carworkbench.client;

import com.kirill.carworkbench.CarWorkbenchMod;
import com.kirill.carworkbench.entity.CarEntity;
import com.kirill.carworkbench.entity.TowTruckEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Vector3f;

/** Рисует дно эвакуатора и установленные на него детали. */
public class TowTruckRenderer extends EntityRenderer<TowTruckEntity> {
	private static final ResourceLocation TEXTURE = new ResourceLocation(CarWorkbenchMod.MOD_ID, "textures/entity/tow_truck.png");

	public TowTruckRenderer(EntityRendererProvider.Context context) {
		super(context);
		shadowRadius = 1.5F;
	}

	@Override
	public void render(TowTruckEntity truck, float yaw, float partialTick, PoseStack poseStack, MultiBufferSource buffers, int light) {
		poseStack.pushPose();
		poseStack.mulPose(Axis.YP.rotationDegrees(-yaw));
		poseStack.translate(0, TowTruckEntity.WHEELS_LIFT * truck.liftSwing.get(partialTick), 0);
		VertexConsumer buffer = buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
		TowTruckModel.BOTTOM.render(poseStack.last(), buffer, light);
		if (truck.hasChassis()) {
			TowTruckModel.CHASSIS.render(poseStack.last(), buffer, light);
		}
		for (int wheel = 0; wheel < TowTruckEntity.WHEELS_COUNT; wheel++) {
			if (truck.hasWheel(wheel)) {
				wheel(wheel, truck.getSpin(partialTick), truck.getSteer(partialTick), poseStack, buffer, light);
			}
		}
		if (truck.hasBody()) {
			TowTruckModel.BODY.render(poseStack.last(), buffer, light);
		}
		if (truck.hasEngine()) {
			TowTruckModel.ENGINE.render(poseStack.last(), buffer, light);
		}
		if (truck.hasHood()) {
			// Капот поворачивается вокруг петли у кабины.
			poseStack.pushPose();
			poseStack.translate(0, TowTruckModel.HOOD_HINGE_Y, TowTruckModel.HOOD_HINGE_Z);
			poseStack.mulPose(Axis.XP.rotationDegrees(-60 * truck.hoodSwing.get(partialTick)));
			poseStack.translate(0, -TowTruckModel.HOOD_HINGE_Y, -TowTruckModel.HOOD_HINGE_Z);
			TowTruckModel.HOOD.render(poseStack.last(), buffer, light);
			poseStack.popPose();
		}
		if (truck.hasBoom()) {
			TowTruckModel.BOOM.render(poseStack.last(), buffer, light);
			hook(truck.getHook(partialTick), poseStack, buffer, light);
		}
		for (int seat = 0; seat < TowTruckEntity.SEATS_COUNT; seat++) {
			if (truck.hasSeat(seat)) {
				TowTruckModel.SEAT_BASES[seat].render(poseStack.last(), buffer, light);
			}
		}
		if (truck.hasSteeringWheel()) {
			TowTruckModel.STEERING_COLUMN.render(poseStack.last(), buffer, light);
		}
		carParts(truck, partialTick, poseStack, buffers, light);
		// Стёкла прозрачные, поэтому последними: сквозь них видно остальное.
		VertexConsumer glass = buffers.getBuffer(RenderType.entityNoOutline(CarRenderer.TEXTURE));
		if (truck.hasWindshield()) {
			TowTruckModel.WINDSHIELD.render(poseStack.last(), glass, light);
		}
		for (int window = 0; window < TowTruckEntity.SIDE_WINDOWS_COUNT; window++) {
			if (truck.hasSideWindow(window)) {
				TowTruckModel.SIDE_WINDOWS[window].render(poseStack.last(), glass, light);
			}
		}
		poseStack.popPose();
		super.render(truck, yaw, partialTick, poseStack, buffers, light);
	}

	/** Сиденья и руль от легковой, крупнее в полтора раза. Картинка другая, поэтому рисуются последними: после смены картинки прежний буфер уже закрыт. */
	private static void carParts(TowTruckEntity truck, float partialTick, PoseStack poseStack, MultiBufferSource buffers, int light) {
		if (truck.seatCount() == 0 && !truck.hasSteeringWheel()) {
			return;
		}
		VertexConsumer buffer = buffers.getBuffer(RenderType.entityCutoutNoCull(CarRenderer.TEXTURE));
		for (int seat = 0; seat < TowTruckEntity.SEATS_COUNT; seat++) {
			if (truck.hasSeat(seat)) {
				poseStack.pushPose();
				poseStack.translate(TowTruckEntity.seatX(seat), TowTruckModel.SEAT_BASE, TowTruckEntity.seatZ(seat));
				poseStack.scale(1.3F, 1.3F, 1.3F);
				// Ножки сиденья в модели легковой начинаются на высоте 0.36.
				poseStack.translate(-CarEntity.seatX(seat), -0.36F, -CarEntity.seatZ(seat));
				CarModel.SEATS[seat].render(poseStack.last(), buffer, light);
				poseStack.popPose();
			}
		}
		if (truck.hasSteeringWheel()) {
			Vector3f center = TowTruckModel.STEERING_CENTER;
			Vector3f carCenter = CarModel.STEERING_CENTER;
			poseStack.pushPose();
			poseStack.translate(center.x, center.y, center.z);
			poseStack.mulPose(Axis.of(CarModel.STEERING_AXIS).rotationDegrees(100 * truck.getSteer(partialTick)));
			poseStack.scale(1.5F, 1.5F, 1.5F);
			poseStack.translate(-carCenter.x, -carCenter.y, -carCenter.z);
			CarModel.STEERING_WHEEL.render(poseStack.last(), buffer, light);
			poseStack.popPose();
		}
	}

	/** Сначала выдвигается конец стрелы, потом опускается цепь с крюком. */
	private static void hook(float hook, PoseStack poseStack, VertexConsumer buffer, int light) {
		float slide = Math.min(1, hook / TowTruckEntity.HOOK_SLIDE);
		float down = Math.max(0, (hook - TowTruckEntity.HOOK_SLIDE) / (1 - TowTruckEntity.HOOK_SLIDE));
		float length = Mth.lerp(down, TowTruckModel.CHAIN_SHORT, TowTruckModel.CHAIN_LONG);
		poseStack.pushPose();
		poseStack.translate(0, slide * TowTruckModel.TIP_SLIDE_Y, slide * TowTruckModel.TIP_SLIDE_Z);
		TowTruckModel.BOOM_TIP.render(poseStack.last(), buffer, light);
		poseStack.translate(0, TowTruckModel.CHAIN_Y - length, TowTruckModel.CHAIN_Z);
		TowTruckModel.HOOK.render(poseStack.last(), buffer, light);
		// Звенья считаются от крюка: цепь разматывается сверху. Верхнее звено прячется в блоке на конце стрелы.
		for (int link = 0; link * TowTruckModel.LINK < length; link++) {
			poseStack.translate(0, TowTruckModel.LINK, 0);
			TowTruckModel.CHAIN_LINKS[link % 2].render(poseStack.last(), buffer, light);
		}
		poseStack.popPose();
	}

	/** Колесо катится вокруг ступицы, переднее ещё и поворачивается вслед за рулём. */
	private static void wheel(int wheel, float spin, float steer, PoseStack poseStack, VertexConsumer buffer, int light) {
		float x = TowTruckEntity.wheelX(wheel);
		float z = TowTruckEntity.wheelZ(wheel);
		poseStack.pushPose();
		poseStack.translate(x, TowTruckModel.HUB_Y, z);
		if (z > 0) {
			poseStack.mulPose(Axis.YP.rotationDegrees(20 * steer));
		}
		poseStack.mulPose(Axis.XP.rotation(spin));
		poseStack.translate(-x, -TowTruckModel.HUB_Y, -z);
		TowTruckModel.WHEELS[wheel].render(poseStack.last(), buffer, light);
		poseStack.popPose();
	}

	@Override
	public ResourceLocation getTextureLocation(TowTruckEntity truck) {
		return TEXTURE;
	}
}
