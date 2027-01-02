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
import org.joml.Vector3f;

/** Рисует дно и установленные на него детали. */
public class CarRenderer extends EntityRenderer<CarEntity> {
	/** Сиденья и руль у эвакуатора те же, поэтому картинка нужна и ему. */
	static final ResourceLocation TEXTURE = new ResourceLocation(CarWorkbenchMod.MOD_ID, "textures/entity/car.png");

	public CarRenderer(EntityRendererProvider.Context context) {
		super(context);
		shadowRadius = 1;
	}

	@Override
	public void render(CarEntity car, float yaw, float partialTick, PoseStack poseStack, MultiBufferSource buffers, int light) {
		poseStack.pushPose();
		poseStack.mulPose(Axis.YP.rotationDegrees(-yaw));
		poseStack.translate(0, -CarModel.GROUND + CarEntity.WHEELS_LIFT * car.liftSwing.get(partialTick), 0);
		float tow = car.getTowLift(partialTick);
		if (tow != 0) {
			// На буксире один конец поднят: машина наклоняется вокруг дальней оси.
			float axle = Math.signum(tow) * CarEntity.wheelZ(2);
			poseStack.translate(0, CarModel.GROUND, axle);
			poseStack.mulPose(Axis.XP.rotationDegrees(-CarEntity.towAngle(tow)));
			poseStack.translate(0, -CarModel.GROUND, -axle);
		}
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
				wheel(wheel, car.getSpin(partialTick), car.getSteer(partialTick), poseStack, buffer, light);
			}
		}
		if (car.hasSteeringWheel()) {
			CarModel.STEERING_COLUMN.render(poseStack.last(), buffer, light);
			Vector3f center = CarModel.STEERING_CENTER;
			poseStack.pushPose();
			poseStack.translate(center.x, center.y, center.z);
			poseStack.mulPose(Axis.of(CarModel.STEERING_AXIS).rotationDegrees(100 * car.getSteer(partialTick)));
			poseStack.translate(-center.x, -center.y, -center.z);
			CarModel.STEERING_WHEEL.render(poseStack.last(), buffer, light);
			poseStack.popPose();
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
		// Стёкла последними: сквозь них видно уже нарисованный салон. Глубину этот способ не записывает, поэтому за стеклом видно и сидящих, и воду.
		VertexConsumer glass = buffers.getBuffer(RenderType.entityNoOutline(TEXTURE));
		if (car.hasWindshield()) {
			CarModel.WINDSHIELD.render(poseStack.last(), glass, light);
		}
		if (car.hasRearWindow()) {
			CarModel.REAR_WINDOW.render(poseStack.last(), glass, light);
		}
		for (int window = 0; window < CarEntity.SIDE_WINDOWS_COUNT; window++) {
			if (car.hasSideWindow(window)) {
				CarModel.SIDE_WINDOWS[window].render(poseStack.last(), glass, light);
			}
		}
		poseStack.popPose();
		super.render(car, yaw, partialTick, poseStack, buffers, light);
	}

	/** Колесо катится вокруг ступицы, переднее ещё и поворачивается вслед за рулём. */
	private static void wheel(int wheel, float spin, float steer, PoseStack poseStack, VertexConsumer buffer, int light) {
		float x = CarEntity.wheelX(wheel);
		float z = CarEntity.wheelZ(wheel);
		poseStack.pushPose();
		poseStack.translate(x, CarModel.HUB_Y, z);
		if (z > 0) {
			poseStack.mulPose(Axis.YP.rotationDegrees(20 * steer));
		}
		poseStack.mulPose(Axis.XP.rotation(spin));
		poseStack.translate(-x, -CarModel.HUB_Y, -z);
		CarModel.WHEELS[wheel].render(poseStack.last(), buffer, light);
		poseStack.popPose();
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
