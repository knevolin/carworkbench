package com.kirill.carworkbench.entity;

import java.util.function.IntToDoubleFunction;

import com.kirill.carworkbench.item.ModItems;

import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Машина в мире: дно, на нём оси с колёсами, сиденья, руль и кузов, на кузове капот и багажник. Пока не ездит. */
public class CarEntity extends Entity {
	public static final float WIDTH = 2;
	/** Не больше 4: игра ищет сущности не дальше двух блоков от их центра. */
	public static final float LENGTH = 4;
	public static final float BOTTOM_HEIGHT = 0.25F;
	public static final float BODY_HEIGHT = 1.3F;
	public static final int WHEELS_COUNT = 4;
	public static final int SEATS_COUNT = 4;
	/** На столько машина поднимается, когда стоят все колёса. */
	public static final float WHEELS_LIFT = 0.11F;
	/** Ступицы: расстояние от середины машины вбок и вдоль. */
	private static final float HUB_X = 0.76F, HUB_Z = 1.25F;
	/** Места в салоне: расстояние от середины машины вбок и вдоль. */
	private static final float SEAT_X = 0.4F, FRONT_SEAT_Z = 0.2F, REAR_SEAT_Z = -0.64F;
	/** Столько же урона выдерживает лодка. */
	private static final float STRENGTH = 4;

	/** Сервер сам рассылает это значение всем игрокам рядом. */
	private static final EntityDataAccessor<Boolean> HAS_BODY = SynchedEntityData.defineId(CarEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Boolean> HAS_HOOD = SynchedEntityData.defineId(CarEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Boolean> HAS_TRUNK = SynchedEntityData.defineId(CarEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Boolean> HOOD_OPEN = SynchedEntityData.defineId(CarEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Boolean> TRUNK_OPEN = SynchedEntityData.defineId(CarEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Boolean> HAS_AXLES = SynchedEntityData.defineId(CarEntity.class, EntityDataSerializers.BOOLEAN);
	/** Четыре колеса в одном числе: бит с номером колеса включён, если оно стоит. */
	private static final EntityDataAccessor<Byte> WHEELS = SynchedEntityData.defineId(CarEntity.class, EntityDataSerializers.BYTE);
	/** Сиденья записаны так же, как колёса. */
	private static final EntityDataAccessor<Byte> SEATS = SynchedEntityData.defineId(CarEntity.class, EntityDataSerializers.BYTE);
	private static final EntityDataAccessor<Boolean> HAS_ENGINE = SynchedEntityData.defineId(CarEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Boolean> HAS_STEERING_WHEEL = SynchedEntityData.defineId(CarEntity.class, EntityDataSerializers.BOOLEAN);

	/** Границы отсеков по длине машины от её центра, перед в сторону плюса. */
	private static final double HOOD_FROM = 0.72, TRUNK_TO = -1.12;
	private static final double LID_HEIGHT = 0.74, OPEN_LID_HEIGHT = 1.75;

	/** Плавное движение крышек и подъём на колёса. Нужно только для отрисовки, поэтому считается у каждого игрока отдельно. */
	public final Swing hoodSwing = new Swing();
	public final Swing trunkSwing = new Swing();
	public final Swing liftSwing = new Swing();

	private float damage;

	public CarEntity(EntityType<? extends CarEntity> type, Level level) {
		super(type, level);
	}

	@Override
	protected void defineSynchedData() {
		entityData.define(HAS_BODY, false);
		entityData.define(HAS_HOOD, false);
		entityData.define(HAS_TRUNK, false);
		entityData.define(HOOD_OPEN, false);
		entityData.define(TRUNK_OPEN, false);
		entityData.define(HAS_AXLES, false);
		entityData.define(WHEELS, (byte) 0);
		entityData.define(SEATS, (byte) 0);
		entityData.define(HAS_ENGINE, false);
		entityData.define(HAS_STEERING_WHEEL, false);
	}

	public boolean hasBody() {
		return entityData.get(HAS_BODY);
	}

	public void setBody(boolean body) {
		entityData.set(HAS_BODY, body);
	}

	public boolean hasHood() {
		return entityData.get(HAS_HOOD);
	}

	public boolean hasTrunk() {
		return entityData.get(HAS_TRUNK);
	}

	public boolean hasAxles() {
		return entityData.get(HAS_AXLES);
	}

	public boolean hasEngine() {
		return entityData.get(HAS_ENGINE);
	}

	public boolean hasSteeringWheel() {
		return entityData.get(HAS_STEERING_WHEEL);
	}

	public boolean hasWheel(int wheel) {
		return (entityData.get(WHEELS) >> wheel & 1) != 0;
	}

	public boolean hasSeat(int seat) {
		return (entityData.get(SEATS) >> seat & 1) != 0;
	}

	public int wheelCount() {
		return Integer.bitCount(entityData.get(WHEELS));
	}

	public int seatCount() {
		return Integer.bitCount(entityData.get(SEATS));
	}

	/** Колёса 0 и 1 передние, 2 и 3 задние. */
	public static float wheelX(int wheel) {
		return wheel % 2 == 0 ? -HUB_X : HUB_X;
	}

	public static float wheelZ(int wheel) {
		return wheel < 2 ? HUB_Z : -HUB_Z;
	}

	/** Сиденья 0 и 1 передние, 2 и 3 задние. */
	public static float seatX(int seat) {
		return seat % 2 == 0 ? -SEAT_X : SEAT_X;
	}

	public static float seatZ(int seat) {
		return seat < 2 ? FRONT_SEAT_Z : REAR_SEAT_Z;
	}

	/** На трёх колёсах машина ещё лежит, на четырёх стоит. */
	private boolean isRaised() {
		return wheelCount() == WHEELS_COUNT;
	}

	public boolean isHoodOpen() {
		return entityData.get(HOOD_OPEN);
	}

	public boolean isTrunkOpen() {
		return entityData.get(TRUNK_OPEN);
	}

	@Override
	public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
		super.onSyncedDataUpdated(key);
		if (HAS_BODY.equals(key) || WHEELS.equals(key)) {
			setBoundingBox(makeBoundingBox());
		}
	}

	@Override
	public void setYRot(float yRot) {
		super.setYRot(yRot);
		setBoundingBox(makeBoundingBox());
	}

	@Override
	protected AABB makeBoundingBox() {
		return box(hasBody(), isRaised());
	}

	/** Обычная рамка сущности квадратная, а машина длинная, поэтому считаем рамку по направлению. */
	private AABB box(boolean body, boolean raised) {
		boolean alongX = Direction.fromYRot(getYRot()).getAxis() == Direction.Axis.X;
		double x = (alongX ? LENGTH : WIDTH) / 2;
		double z = (alongX ? WIDTH : LENGTH) / 2;
		double height = (body ? BODY_HEIGHT : BOTTOM_HEIGHT) + (raised ? WHEELS_LIFT : 0);
		return new AABB(getX() - x, getY(), getZ() - z, getX() + x, getY() + height, getZ() + z);
	}

	/** Нет ни блоков, ни живых существ, ни другой машины. */
	public boolean hasRoom(boolean body) {
		return hasRoom(body, isRaised());
	}

	private boolean hasRoom(boolean body, boolean raised) {
		AABB box = box(body, raised).deflate(1.0E-4);
		return level().noCollision(this, box) && level().getEntities(this, box, entity -> entity instanceof LivingEntity && !entity.isSpectator()).isEmpty();
	}

	/** Игра вызывает этот метод раньше interact и сообщает точку клика. Клик по крышке открывает или закрывает её. */
	@Override
	public InteractionResult interactAt(Player player, Vec3 hit, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		if (stack.is(ModItems.WHEEL.get()) && hasAxles() && !isRaised()) {
			return mountWheel(player, stack, hit);
		}
		// Сиденья ставятся на дно в любой момент, под готовый кузов тоже: через двери.
		if (stack.is(ModItems.SEAT.get()) && seatCount() < SEATS_COUNT) {
			return mountNearest(player, stack, hit, SEATS, SEATS_COUNT, CarEntity::seatX, CarEntity::seatZ);
		}
		EntityDataAccessor<Boolean> part = partFor(stack);
		if (part != null && !entityData.get(part)) {
			// В руке деталь, которой ещё нет: её поставит interact.
			return InteractionResult.PASS;
		}
		EntityDataAccessor<Boolean> lid = lidAt(player.getEyePosition(), position().add(hit));
		if (lid == null) {
			return InteractionResult.PASS;
		}
		if (!level().isClientSide) {
			boolean open = !entityData.get(lid);
			entityData.set(lid, open);
			playSound(open ? SoundEvents.IRON_TRAPDOOR_OPEN : SoundEvents.IRON_TRAPDOOR_CLOSE, 1, 1);
		}
		return InteractionResult.sidedSuccess(level().isClientSide);
	}

	/** Ставит колесо на свободную ступицу, ближайшую к точке клика. */
	private InteractionResult mountWheel(Player player, ItemStack stack, Vec3 hit) {
		if (wheelCount() == WHEELS_COUNT - 1 && !hasRoom(hasBody(), true)) {
			if (!level().isClientSide) {
				player.displayClientMessage(Component.translatable("message.carworkbench.no_room_to_rise"), true);
			}
			return InteractionResult.FAIL;
		}
		return mountNearest(player, stack, hit, WHEELS, WHEELS_COUNT, CarEntity::wheelX, CarEntity::wheelZ);
	}

	/** Ставит деталь на свободное место, ближайшее к точке клика. Хотя бы одно место должно быть свободно. */
	private InteractionResult mountNearest(Player player, ItemStack stack, Vec3 hit, EntityDataAccessor<Byte> places, int count, IntToDoubleFunction x, IntToDoubleFunction z) {
		if (!level().isClientSide) {
			Vec3 point = hit.yRot(getYRot() * Mth.DEG_TO_RAD);
			byte taken = entityData.get(places);
			int nearest = -1;
			double best = Double.POSITIVE_INFINITY;
			for (int place = 0; place < count; place++) {
				double distance = Mth.square(point.x - x.applyAsDouble(place)) + Mth.square(point.z - z.applyAsDouble(place));
				if ((taken >> place & 1) == 0 && distance < best) {
					nearest = place;
					best = distance;
				}
			}
			entityData.set(places, (byte) (taken | 1 << nearest));
			playSound(SoundEvents.NETHERITE_BLOCK_PLACE, 1, 1);
			if (!player.getAbilities().instabuild) {
				stack.shrink(1);
			}
		}
		return InteractionResult.sidedSuccess(level().isClientSide);
	}

	/** Рамка машины – один большой ящик, поэтому продолжаем взгляд внутрь неё и смотрим, что на пути первым: капот, багажник или салон. */
	private EntityDataAccessor<Boolean> lidAt(Vec3 eye, Vec3 hit) {
		float yaw = getYRot() * Mth.DEG_TO_RAD;
		Vec3 from = eye.subtract(position()).yRot(yaw);
		Vec3 to = from.add(hit.subtract(eye).normalize().scale(10).yRot(yaw));
		double lift = isRaised() ? WHEELS_LIFT : 0;
		double hood = distance(from, to, HOOD_FROM, LENGTH / 2, lift + (isHoodOpen() ? OPEN_LID_HEIGHT : LID_HEIGHT));
		double trunk = distance(from, to, -LENGTH / 2, TRUNK_TO, lift + (isTrunkOpen() ? OPEN_LID_HEIGHT : LID_HEIGHT));
		double cabin = distance(from, to, TRUNK_TO, HOOD_FROM, lift + BODY_HEIGHT);
		if (hasHood() && hood < cabin && hood < trunk) {
			return HOOD_OPEN;
		}
		return hasTrunk() && trunk < cabin && trunk < hood ? TRUNK_OPEN : null;
	}

	/** Расстояние до части машины вдоль взгляда или бесконечность, если взгляд проходит мимо. */
	private static double distance(Vec3 from, Vec3 to, double back, double front, double height) {
		return new AABB(-WIDTH / 2, 0, back, WIDTH / 2, height, front).clip(from, to).map(from::distanceTo).orElse(Double.POSITIVE_INFINITY);
	}

	@Override
	public InteractionResult interact(Player player, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		EntityDataAccessor<Boolean> part = partFor(stack);
		if (part == null || entityData.get(part)) {
			return InteractionResult.PASS;
		}
		// Остальные детали не занимают новых блоков, место нужно только самому кузову.
		if (part == HAS_BODY && !hasRoom(true)) {
			if (!level().isClientSide) {
				player.displayClientMessage(Component.translatable("message.carworkbench.no_room_for_body"), true);
			}
			return InteractionResult.FAIL;
		}
		if (!level().isClientSide) {
			entityData.set(part, true);
			playSound(SoundEvents.NETHERITE_BLOCK_PLACE, 1, 1);
			if (!player.getAbilities().instabuild) {
				stack.shrink(1);
			}
		}
		return InteractionResult.sidedSuccess(level().isClientSide);
	}

	/** Какую деталь ставит этот предмет. Капот и багажник держатся на кузове, без него их не поставить. */
	private EntityDataAccessor<Boolean> partFor(ItemStack stack) {
		if (stack.is(ModItems.CAR_BODY.get())) {
			return HAS_BODY;
		}
		// Оси ставятся на дно в любой момент, даже под готовый кузов.
		if (stack.is(ModItems.CAR_AXLES.get())) {
			return HAS_AXLES;
		}
		// Руль, как и сиденья, ставится до кузова или после него: через дверь.
		if (stack.is(ModItems.STEERING_WHEEL.get())) {
			return HAS_STEERING_WHEEL;
		}
		// Закрытый капот не пускает двигатель: такой клик по капоту сначала откроет его.
		if (stack.is(ModItems.ENGINE.get()) && (!hasHood() || isHoodOpen())) {
			return HAS_ENGINE;
		}
		if (hasBody() && stack.is(ModItems.CAR_HOOD.get())) {
			return HAS_HOOD;
		}
		return hasBody() && stack.is(ModItems.CAR_TRUNK.get()) ? HAS_TRUNK : null;
	}

	/** Удары снимают по одной детали: багажник, капот, двигатель, кузов, руль, сиденья, колёса, оси, потом дно. В творческом режиме хватает одного удара, и ничего не выпадает. */
	@Override
	public boolean hurt(DamageSource source, float amount) {
		if (isInvulnerableTo(source)) {
			return false;
		}
		if (level().isClientSide || isRemoved()) {
			return true;
		}
		boolean creative = source.getEntity() instanceof Player player && player.getAbilities().instabuild;
		damage += amount;
		playSound(SoundEvents.METAL_HIT, 1, 1);
		if (creative || damage >= STRENGTH) {
			damage = 0;
			boolean drop = !creative && level().getGameRules().getBoolean(GameRules.RULE_DOENTITYDROPS);
			playSound(SoundEvents.METAL_BREAK, 1, 1);
			if (hasTrunk()) {
				entityData.set(HAS_TRUNK, false);
				entityData.set(TRUNK_OPEN, false);
				drop(drop, ModItems.CAR_TRUNK.get());
			} else if (hasHood()) {
				entityData.set(HAS_HOOD, false);
				entityData.set(HOOD_OPEN, false);
				drop(drop, ModItems.CAR_HOOD.get());
			} else if (hasEngine()) {
				entityData.set(HAS_ENGINE, false);
				drop(drop, ModItems.ENGINE.get());
			} else if (hasBody()) {
				setBody(false);
				drop(drop, ModItems.CAR_BODY.get());
			} else if (hasSteeringWheel()) {
				entityData.set(HAS_STEERING_WHEEL, false);
				drop(drop, ModItems.STEERING_WHEEL.get());
			} else if (seatCount() > 0) {
				removeLast(SEATS);
				drop(drop, ModItems.SEAT.get());
			} else if (wheelCount() > 0) {
				removeLast(WHEELS);
				drop(drop, ModItems.WHEEL.get());
			} else if (hasAxles()) {
				entityData.set(HAS_AXLES, false);
				drop(drop, ModItems.CAR_AXLES.get());
			} else {
				drop(drop, ModItems.CAR_BOTTOM.get());
				discard();
			}
		}
		return true;
	}

	/** Снимает деталь с последнего занятого места: выключает старший включённый бит. */
	private void removeLast(EntityDataAccessor<Byte> places) {
		int taken = entityData.get(places);
		entityData.set(places, (byte) (taken & ~Integer.highestOneBit(taken)));
	}

	/** Предмет появляется над дном, чтобы не застрять внутри. */
	private void drop(boolean drop, Item item) {
		if (drop) {
			spawnAtLocation(new ItemStack(item), BOTTOM_HEIGHT);
		}
	}

	@Override
	public void tick() {
		super.tick();
		damage = Math.max(0, damage - 0.1F);
		if (level().isClientSide) {
			hoodSwing.tick(isHoodOpen(), tickCount <= 1);
			trunkSwing.tick(isTrunkOpen(), tickCount <= 1);
			liftSwing.tick(isRaised(), tickCount <= 1);
		}
		// Только падение: вбок машина пока не движется.
		setDeltaMovement(0, getDeltaMovement().y - 0.04, 0);
		move(MoverType.SELF, getDeltaMovement());
		setDeltaMovement(onGround() ? Vec3.ZERO : getDeltaMovement().scale(0.98));
	}

	@Override
	protected MovementEmission getMovementEmission() {
		return MovementEmission.NONE;
	}

	/** Открытая крышка выше рамки: без запаса машина пропадала бы у края экрана. */
	@Override
	public AABB getBoundingBoxForCulling() {
		return getBoundingBox().expandTowards(0, 0.6, 0);
	}

	/** Можно навести прицел. */
	@Override
	public boolean isPickable() {
		return !isRemoved();
	}

	/** Твёрдая, как лодка: сквозь машину нельзя пройти, на ней можно стоять. */
	@Override
	public boolean canBeCollidedWith() {
		return true;
	}

	@Override
	public ItemStack getPickResult() {
		return new ItemStack(ModItems.CAR_BOTTOM.get());
	}

	@Override
	protected void readAdditionalSaveData(CompoundTag tag) {
		setBody(tag.getBoolean("Body"));
		entityData.set(HAS_HOOD, tag.getBoolean("Hood"));
		entityData.set(HAS_TRUNK, tag.getBoolean("Trunk"));
		entityData.set(HAS_AXLES, tag.getBoolean("Axles"));
		entityData.set(WHEELS, (byte) (tag.getByte("Wheels") & 15));
		entityData.set(SEATS, (byte) (tag.getByte("Seats") & 15));
		entityData.set(HAS_ENGINE, tag.getBoolean("Engine"));
		entityData.set(HAS_STEERING_WHEEL, tag.getBoolean("SteeringWheel"));
		entityData.set(HOOD_OPEN, tag.getBoolean("HoodOpen"));
		entityData.set(TRUNK_OPEN, tag.getBoolean("TrunkOpen"));
	}

	@Override
	protected void addAdditionalSaveData(CompoundTag tag) {
		tag.putBoolean("Body", hasBody());
		tag.putBoolean("Hood", hasHood());
		tag.putBoolean("Trunk", hasTrunk());
		tag.putBoolean("Axles", hasAxles());
		tag.putByte("Wheels", entityData.get(WHEELS));
		tag.putByte("Seats", entityData.get(SEATS));
		tag.putBoolean("Engine", hasEngine());
		tag.putBoolean("SteeringWheel", hasSteeringWheel());
		tag.putBoolean("HoodOpen", isHoodOpen());
		tag.putBoolean("TrunkOpen", isTrunkOpen());
	}

	/** Плавное значение от 0 до 1: крышка закрыта или открыта, машина лежит или поднята. Полный ход занимает полсекунды. */
	public static final class Swing {
		private float previous;
		private float current;

		private void tick(boolean open, boolean instantly) {
			previous = current;
			current = Mth.clamp(current + (open ? 0.1F : -0.1F), 0, 1);
			if (instantly) {
				// Машина только появилась на экране: открытая крышка не должна открываться заново.
				previous = current = open ? 1 : 0;
			}
		}

		/** Между тиками положение сглаживается, чтобы движение не было рывками. */
		public float get(float partialTick) {
			return Mth.lerp(partialTick, previous, current);
		}
	}
}
