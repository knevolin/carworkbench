package com.kirill.carworkbench.client;

import com.kirill.carworkbench.CarWorkbenchMod;
import com.kirill.carworkbench.entity.TowTruckEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;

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
				TowTruckModel.WHEELS[wheel].render(poseStack.last(), buffer, light);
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
		}
		poseStack.popPose();
		super.render(truck, yaw, partialTick, poseStack, buffers, light);
	}

	@Override
	public ResourceLocation getTextureLocation(TowTruckEntity truck) {
		return TEXTURE;
	}
}
