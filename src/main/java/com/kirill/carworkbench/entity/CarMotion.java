package com.kirill.carworkbench.entity;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Езда: газ, тормоз, руль, столкновения и падение. Считает только сервер, игроки получают готовое положение. Скорости в блоках за тик, в секунде 20 тиков. */
final class CarMotion {
	static final double MAX_SPEED = 0.8, MAX_REVERSE = 0.25;
	private static final double ACCELERATION = 0.02, BRAKE = 0.05, ROLLING = 0.008, HAND_BRAKE = 0.1;
	/** Угол передних колёс на месте и на полной скорости: на ходу машина поворачивает плавнее. */
	private static final double SLOW_ANGLE = 35, FAST_ANGLE = 10;
	private static final double WHEELBASE = 2.5;
	/** На такую высоту машина заезжает сама. */
	private static final double STEP = 1;
	/**
	 * Рамка сущности не умеет поворачиваться, а машина длинная. Поэтому со стенами сталкиваются четыре квадрата вдоль машины:
	 * половина стороны и места их центров.
	 */
	private static final double HALF = 0.9;
	private static final double[] CENTERS = {-1.05, -0.35, 0.35, 1.05};

	private final CarEntity car;
	private double speed;
	/** От -1 (вправо) до 1 (влево), как у клавиш игрока. */
	private float steer;

	CarMotion(CarEntity car) {
		this.car = car;
	}

	double speed() {
		return speed;
	}

	float steer() {
		return steer;
	}

	/** Возвращает, на сколько градусов машина повернулась. */
	float tick() {
		Player driver = car.getDriver();
		// Нажатия клавиш игра сама присылает серверу от каждого пассажира.
		float gas = driver == null ? 0 : driver.zza;
		float wheel = driver == null ? 0 : Mth.clamp(driver.xxa, -1, 1);
		boolean ready = car.canDrive();
		// Без топлива машина не разгоняется, но катится дальше, слушается руля и тормозит.
		boolean fueled = car.getFuel() > 0;
		if (Math.abs(gas) > 0.01F && car.tickCount % 20 == 0) {
			driver.displayClientMessage(!ready ? Component.translatable("message.carworkbench.cannot_drive")
					: fueled ? Component.translatable("message.carworkbench.fuel", car.fuelPercent()) : Component.translatable("message.carworkbench.no_fuel"), true);
		}
		if (car.onGround()) {
			if (driver == null || !ready) {
				speed = approach(speed, 0, HAND_BRAKE);
			} else if (gas > 0.01F) {
				speed = speed < 0 ? approach(speed, 0, BRAKE) : fueled ? approach(speed, MAX_SPEED, ACCELERATION) : approach(speed, 0, ROLLING);
			} else if (gas < -0.01F) {
				speed = speed > 0 ? approach(speed, 0, BRAKE) : fueled ? approach(speed, -MAX_REVERSE, ACCELERATION) : approach(speed, 0, ROLLING);
			} else {
				speed = approach(speed, 0, ROLLING);
			}
		}
		if (car.isInWater()) {
			speed *= 0.9;
		}
		steer = (float) approach(steer, ready ? wheel : 0, 0.2);

		float turn = turn();
		move();
		// Топливо тратит только газ: накатом, на тормозе и у стены расхода нет.
		if (ready && gas * speed > 0 && Math.abs(gas) > 0.01F) {
			car.burnFuel(Math.abs(speed));
		}
		if (Math.abs(speed) > 0.05) {
			pushAside();
		}
		return turn;
	}

	private static double approach(double value, double target, double step) {
		return value < target ? Math.min(value + step, target) : Math.max(value - step, target);
	}

	/** На месте машина не поворачивает, задним ходом поворачивает в обратную сторону. */
	private float turn() {
		double angle = Mth.lerp(Math.min(1, Math.abs(speed) / MAX_SPEED), SLOW_ANGLE, FAST_ANGLE);
		float turn = (float) Math.toDegrees(-steer * speed * Math.tan(Math.toRadians(angle)) / WHEELBASE);
		if (turn == 0) {
			return 0;
		}
		float yaw = car.getYRot() + turn;
		// У стены корма или нос задели бы её, тогда машина немного отодвигается. Некуда – поворота нет, но отъехать можно.
		for (double shift : new double[] {0, 0.07, 0.15}) {
			for (int x = -1; x <= 1; x++) {
				for (int z = -1; z <= 1; z++) {
					Vec3 offset = new Vec3(x * shift, 0, z * shift);
					if (isFree(offset, yaw) && collide(Vec3.ZERO, offset).equals(offset)) {
						car.setPos(car.position().add(offset));
						car.setYRot(yaw);
						return turn;
					}
				}
			}
		}
		return 0;
	}

	/** Перекрытие не прощается даже маленькое: стену, в которую уже зашли, игра при движении не замечает. */
	private boolean isFree(Vec3 offset, float yaw) {
		for (AABB box : boxes(offset, yaw)) {
			if (!car.level().noCollision(car, box.deflate(1.0E-7))) {
				return false;
			}
		}
		return true;
	}

	private void move() {
		Vec3 forward = new Vec3(0, 0, 1).yRot(-car.getYRot() * Mth.DEG_TO_RAD);
		Vec3 ahead = forward.scale(speed);
		double fall = car.getDeltaMovement().y - 0.04;
		Vec3 wanted = new Vec3(ahead.x, fall, ahead.z);
		Vec3 moved = collide(Vec3.ZERO, wanted);
		boolean ground = moved.y > fall;
		if (car.onGround() && moved.subtract(wanted).horizontalDistanceSqr() > 1.0E-10) {
			// Впереди препятствие: пробуем подняться на блок, проехать и опуститься.
			Vec3 up = collide(Vec3.ZERO, new Vec3(0, STEP, 0));
			Vec3 over = collide(up, ahead);
			if (over.horizontalDistanceSqr() > moved.horizontalDistanceSqr() + 1.0E-7) {
				Vec3 top = up.add(over);
				Vec3 down = collide(top, new Vec3(0, -up.y - 0.04, 0));
				moved = top.add(down);
				ground = down.y > -up.y - 0.04;
			}
		}
		if (moved.subtract(wanted).horizontalDistanceSqr() > 1.0E-10) {
			// Вдоль стены машина скользит, в стену – останавливается.
			speed = moved.x * forward.x + moved.z * forward.z;
			if (Math.abs(speed) < 0.01) {
				speed = 0;
			}
		}
		car.setPos(car.position().add(moved));
		car.setOnGround(ground);
		car.landed(moved.y, ground);
		car.setDeltaMovement(0, ground ? 0 : fall * 0.98, 0);
	}

	/** Какую часть пути могут пройти все четыре квадрата сразу. */
	private Vec3 collide(Vec3 from, Vec3 path) {
		List<AABB> boxes = boxes(from, car.getYRot());
		AABB area = boxes.get(0);
		for (AABB box : boxes) {
			area = area.minmax(box);
		}
		List<VoxelShape> solid = car.level().getEntityCollisions(car, area.expandTowards(path));
		Vec3 allowed = path;
		for (int pass = 0; pass < 4; pass++) {
			Vec3 before = allowed;
			for (AABB box : boxes) {
				allowed = Entity.collideBoundingBox(car, allowed, box, car.level(), solid);
			}
			if (allowed.equals(before)) {
				return allowed;
			}
		}
		return new Vec3(0, allowed.y, 0);
	}

	/** Квадраты столкновений машины, сдвинутой на offset и повёрнутой на yaw. */
	List<AABB> boxes(Vec3 offset, float yaw) {
		List<AABB> boxes = new ArrayList<>();
		for (double center : CENTERS) {
			Vec3 middle = car.position().add(offset).add(new Vec3(0, 0, center).yRot(-yaw * Mth.DEG_TO_RAD));
			boxes.add(new AABB(middle.x - HALF, middle.y, middle.z - HALF, middle.x + HALF, middle.y + car.height(), middle.z + HALF));
		}
		return boxes;
	}

	/** Мобов и игроков на пути машина отталкивает, но не ранит. */
	private void pushAside() {
		float yaw = car.getYRot() * Mth.DEG_TO_RAD;
		for (Entity entity : car.level().getEntities(car, car.getBoundingBox().inflate(0.5), other -> other instanceof LivingEntity && other.isPushable() && !car.hasPassenger(other) && !other.isPassenger())) {
			Vec3 place = entity.position().subtract(car.position()).yRot(yaw);
			double reach = entity.getBbWidth() / 2 + 0.1;
			if (Math.abs(place.x) > CarEntity.WIDTH / 2 + reach || Math.abs(place.z) > CarEntity.LENGTH / 2 + reach || place.y > car.height() - 0.1) {
				continue;
			}
			Vec3 push = new Vec3(Math.copySign(0.2, place.x), 0, speed * 1.2).yRot(-yaw);
			entity.setDeltaMovement(push.x, Math.max(entity.getDeltaMovement().y, 0.1), push.z);
			// Без этой отметки игрок не узнает, что его толкнули.
			entity.hurtMarked = true;
		}
	}
}
