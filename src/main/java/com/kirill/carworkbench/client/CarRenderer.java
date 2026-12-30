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
		poseStack.translate(0, -CarModel.GROUND, 0);
		VertexConsumer buffer = buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
		CarModel.BOTTOM.render(poseStack.last(), buffer, light);
		if (car.hasBody()) {
			CarModel.BODY.render(poseStack.last(), buffer, light);
		}
		if (car.hasHood()) {
			CarModel.HOOD.render(poseStack.last(), buffer, light);
		}
		if (car.hasTrunk()) {
			CarModel.TRUNK.render(poseStack.last(), buffer, light);
		}
		poseStack.popPose();
		super.render(car, yaw, partialTick, poseStack, buffers, light);
	}

	@Override
	public ResourceLocation getTextureLocation(CarEntity car) {
		return TEXTURE;
	}
}
