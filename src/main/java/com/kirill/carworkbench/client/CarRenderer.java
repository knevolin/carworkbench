package com.kirill.carworkbench.client;

import com.kirill.carworkbench.CarWorkbenchMod;
import com.kirill.carworkbench.entity.CarEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;

/** Рисует дно и установленные на него детали. */
public class CarRenderer extends EntityRenderer<CarEntity> {
	private static final ResourceLocation TEXTURE = new ResourceLocation(CarWorkbenchMod.MOD_ID, "textures/entity/car.png");

	public CarRenderer(EntityRendererProvider.Context context) {
		super(context);
		shadowRadius = 1;
	}

	@Override
	public void render(CarEntity car, float yaw, float partialTick, PoseStack poseStack, MultiBufferSource buffers, int light) {
		poseStack.pushPose();
		poseStack.mulPose(Axis.YP.rotationDegrees(-yaw));
		poseStack.translate(0, -CarModel.GROUND + CarEntity.WHEELS_LIFT * car.liftSwing.get(partialTick), 0);
		VertexConsumer buffer = buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
		CarModel.BOTTOM.render(poseStack.last(), buffer, light);
		if (car.hasAxles()) {
			CarModel.AXLES.render(poseStack.last(), buffer, light);
		}
		if (car.hasEngine()) {
			CarModel.ENGINE.render(poseStack.last(), buffer, light);
		}
		for (int wheel = 0; wheel < CarEntity.WHEELS_COUNT; wheel++) {
			if (car.hasWheel(wheel)) {
				CarModel.WHEELS[wheel].render(poseStack.last(), buffer, light);
			}
		}
		if (car.hasSteeringWheel()) {
			CarModel.STEERING_WHEEL.render(poseStack.last(), buffer, light);
		}
		for (int seat = 0; seat < CarEntity.SEATS_COUNT; seat++) {
			if (car.hasSeat(seat)) {
				CarModel.SEATS[seat].render(poseStack.last(), buffer, light);
			}
		}
		if (car.hasBody()) {
			CarModel.BODY.render(poseStack.last(), buffer, light);
		}
		if (car.hasHood()) {
			lid(CarModel.HOOD, CarModel.HOOD_HINGE_Z, -60 * car.hoodSwing.get(partialTick), poseStack, buffer, light);
		}
		if (car.hasTrunk()) {
			lid(CarModel.TRUNK, CarModel.TRUNK_HINGE_Z, 70 * car.trunkSwing.get(partialTick), poseStack, buffer, light);
		}
		poseStack.popPose();
		super.render(car, yaw, partialTick, poseStack, buffers, light);
	}

	/** Крышка, повёрнутая вокруг петли на столько градусов. */
	private static void lid(CarModel model, float hingeZ, float angle, PoseStack poseStack, VertexConsumer buffer, int light) {
		poseStack.pushPose();
		poseStack.translate(0, CarModel.HINGE_Y, hingeZ);
		poseStack.mulPose(Axis.XP.rotationDegrees(angle));
		poseStack.translate(0, -CarModel.HINGE_Y, -hingeZ);
		model.render(poseStack.last(), buffer, light);
		poseStack.popPose();
	}

	@Override
	public ResourceLocation getTextureLocation(CarEntity car) {
		return TEXTURE;
	}
}
