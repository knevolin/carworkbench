package com.kirill.carworkbench.entity;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.IntToDoubleFunction;

import com.kirill.carworkbench.CarWorkbenchMod;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.DismountHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.registries.ForgeRegistries;

/** Общее у легковой машины и эвакуатора: сиденья, руль, двигатель, топливо и езда. Движение считает CarMotion. */
public abstract class DrivableEntity extends Entity {
	/** Место водителя: переднее левое. */
	public static final int DRIVER_SEAT = 1;
	/** Топливо считается в блоках пути: полный бак и одно ведро. */
	public static final float TANK = 2000, FUEL_BUCKET = 500;
	/** Больше сидений нет ни у одной машины. */
	private static final int MAX_SEATS = 4;

	/** Сиденья в одном числе: бит с номером сиденья включён, если оно стоит. */
	protected static final EntityDataAccessor<Byte> SEATS = SynchedEntityData.defineId(DrivableEntity.class, EntityDataSerializers.BYTE);
	protected static final EntityDataAccessor<Boolean> HAS_ENGINE = SynchedEntityData.defineId(DrivableEntity.class, EntityDataSerializers.BOOLEAN);
	protected static final EntityDataAccessor<Boolean> HAS_STEERING_WHEEL = SynchedEntityData.defineId(DrivableEntity.class, EntityDataSerializers.BOOLEAN);
	/** Кто сидит на каждом сиденье: номер сущности в мире, 0 – никто. */
	private static final List<EntityDataAccessor<Integer>> RIDERS = defineRiders();
	/** Точный поворот: в обычном пакете движения он округлён до полутора градусов, и машина поворачивала бы рывками. */
	private static final EntityDataAccessor<Float> YAW = SynchedEntityData.defineId(DrivableEntity.class, EntityDataSerializers.FLOAT);
	/** Скорость и поворот руля нужны игрокам только для вида колёс. */
	private static final EntityDataAccessor<Float> SPEED = SynchedEntityData.defineId(DrivableEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> STEER = SynchedEntityData.defineId(DrivableEntity.class, EntityDataSerializers.FLOAT);

	/**
	 * Размеры и скорости машины в блоках и тиках. Рамка сущности не умеет поворачиваться, а машина длинная,
	 * поэтому со стенами сталкиваются квадраты вдоль неё: half – половина их стороны, centers – места их середин.
	 */
	record Shape(double width, double length, double wheelbase, float wheelRadius, double maxSpeed, double maxReverse, double half, double... centers) {
	}

	final CarMotion motion = new CarMotion(this);
	/** На сколько градусов машина повернулась за этот тик: вместе с ней поворачиваются сидящие. */
	private float turned;
	/** Игрок получает положение машины раз в тик и проходит к нему за несколько тиков, чтобы движение было плавным. */
	private int moveSteps, turnSteps;
	private Vec3 moveTarget = Vec3.ZERO;
	private float spin, previousSpin, steer, previousSteer;
	/** Остаток топлива в блоках пути. Знает только сервер, водителю он показывает проценты. */
	private float fuel;
	/** Сиденье, выбранное кликом, пока игрок садится. В остальное время -1. */
	private int chosenSeat = -1;
	/** Кто где сидел при сохранении: после входа в мир игрок возвращается на своё место. */
	private final UUID[] savedRiders = new UUID[MAX_SEATS];

	protected DrivableEntity(EntityType<? extends DrivableEntity> type, Level level) {
		super(type, level);
	}

	abstract int seatsCount();

	/** Место сиденья от середины машины: вбок и вдоль. */
	abstract Vec3 seatPlace(int seat);

	/** Где глаза сидящего, высота от земли. */
	abstract Vec3 riderEyes(int seat);

	abstract Shape shape();

	/** Высота квадрата столкновений с этой серединой. */
	abstract double collisionHeight(double center);

	abstract float height();

	/** Стоит на всех колёсах. */
	protected abstract boolean isRaised();

	/** Задевает ли этот ящик машину. */
	abstract boolean touches(AABB box);

	abstract String cannotDriveMessage();

	private static List<EntityDataAccessor<Integer>> defineRiders() {
		List<EntityDataAccessor<Integer>> riders = new ArrayList<>();
		for (int seat = 0; seat < MAX_SEATS; seat++) {
			riders.add(SynchedEntityData.defineId(DrivableEntity.class, EntityDataSerializers.INT));
		}
		return List.copyOf(riders);
	}

	@Override
	protected void defineSynchedData() {
		RIDERS.forEach(rider -> entityData.define(rider, 0));
		entityData.define(YAW, 0F);
		entityData.define(SPEED, 0F);
		entityData.define(STEER, 0F);
		entityData.define(SEATS, (byte) 0);
		entityData.define(HAS_ENGINE, false);
		entityData.define(HAS_STEERING_WHEEL, false);
	}

	public boolean hasEngine() {
		return entityData.get(HAS_ENGINE);
	}

	public boolean hasSteeringWheel() {
		return entityData.get(HAS_STEERING_WHEEL);
	}

	public boolean hasSeat(int seat) {
		return (entityData.get(SEATS) >> seat & 1) != 0;
	}

	public int seatCount() {
		return Integer.bitCount(entityData.get(SEATS));
	}

	@Override
	public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
		super.onSyncedDataUpdated(key);
		if (YAW.equals(key) && level().isClientSide) {
			turnSteps = 3;
		}
	}

	@Override
	public void setYRot(float yRot) {
		super.setYRot(yRot);
		if (!level().isClientSide) {
			entityData.set(YAW, yRot);
		}
		setBoundingBox(makeBoundingBox());
	}

	/** Квадраты столкновений машины, сдвинутой на offset и повёрнутой на yaw. */
	List<AABB> collisionBoxes(Vec3 offset, float yaw) {
		List<AABB> boxes = new ArrayList<>();
		double half = shape().half;
		for (double center : shape().centers) {
			Vec3 middle = position().add(offset).add(new Vec3(0, 0, center).yRot(-yaw * Mth.DEG_TO_RAD));
			boxes.add(new AABB(middle.x - half, middle.y, middle.z - half, middle.x + half, middle.y + collisionHeight(center), middle.z + half));
		}
		return boxes;
	}

	/** Игрок на месте водителя или null. */
	public Player getDriver() {
		for (Entity rider : getPassengers()) {
			if (rider instanceof Player player && seatOf(rider) == DRIVER_SEAT) {
				return player;
			}
		}
		return null;
	}

	/** Без двигателя, руля и четырёх колёс машина не поедет. Кузов для езды не нужен. */
	public boolean canDrive() {
		return hasEngine() && hasSteeringWheel() && isRaised();
	}

	public float getFuel() {
		return fuel;
	}

	/** Остаток в процентах. Округляется вверх: ноль означает пустой бак. */
	int fuelPercent() {
		return Mth.ceil(fuel / TANK * 100);
	}

	void burnFuel(double blocks) {
		fuel = Math.max(0, fuel - (float) blocks);
	}

	/** Ни один блок не заходит внутрь машины. */
	public boolean isClearOfBlocks() {
		return collisionBoxes(Vec3.ZERO, getYRot()).stream().allMatch(box -> level().noCollision(this, box.deflate(0.03)));
	}

	/** Блоков за тик, назад – меньше нуля. */
	public float getSpeed() {
		return entityData.get(SPEED);
	}

	/** Поворот колёс вперёд в радианах, только для отрисовки. */
	public float getSpin(float partialTick) {
		return Mth.lerp(partialTick, previousSpin, spin);
	}

	/** Поворот руля от -1 (вправо) до 1 (влево), только для отрисовки. */
	public float getSteer(float partialTick) {
		return Mth.lerp(partialTick, previousSteer, steer);
	}

	/** Выливает ведро в бак и возвращает пустое. Ведро, которое не поместится целиком, не тратится. */
	protected final InteractionResult refuel(Player player, ItemStack stack, InteractionHand hand) {
		if (level().isClientSide) {
			return InteractionResult.SUCCESS;
		}
		if (!hasEngine()) {
			player.displayClientMessage(Component.translatable("message.carworkbench.no_engine_for_fuel"), true);
			return InteractionResult.FAIL;
		}
		if (fuel + FUEL_BUCKET > TANK) {
			player.displayClientMessage(Component.translatable("message.carworkbench.tank_full", fuelPercent()), true);
			return InteractionResult.FAIL;
		}
		fuel += FUEL_BUCKET;
		playSound(SoundEvents.BUCKET_EMPTY, 1, 1);
		if (!player.getAbilities().instabuild) {
			player.setItemInHand(hand, new ItemStack(Items.BUCKET));
		}
		player.displayClientMessage(Component.translatable("message.carworkbench.fuel", fuelPercent()), true);
		return InteractionResult.CONSUME;
	}

	/** Сажает игрока на свободное сиденье, ближайшее к точке клика. С деталью машины в руке не сажает: такой клик нужен для сборки. */
	protected final InteractionResult sit(Player player, InteractionHand hand, Vec3 hit) {
		if (hand != InteractionHand.MAIN_HAND || player.isSecondaryUseActive() || isPart(player.getMainHandItem()) || isPart(player.getOffhandItem())) {
			return InteractionResult.PASS;
		}
		int seat = nearest(hit, freeSeats(), place -> seatPlace(place).x, place -> seatPlace(place).z);
		if (seat < 0) {
			if (!level().isClientSide) {
				player.displayClientMessage(Component.translatable("message.carworkbench.no_free_seat"), true);
			}
			return InteractionResult.FAIL;
		}
		if (level().isClientSide) {
			return InteractionResult.SUCCESS;
		}
		chosenSeat = seat;
		boolean seated = player.startRiding(this);
		chosenSeat = -1;
		return seated ? InteractionResult.CONSUME : InteractionResult.PASS;
	}

	protected static boolean isPart(ItemStack stack) {
		return !stack.isEmpty() && ForgeRegistries.ITEMS.getKey(stack.getItem()).getNamespace().equals(CarWorkbenchMod.MOD_ID);
	}

	/** Поставленные сиденья, на которых никто не сидит: по биту на каждое. */
	private int freeSeats() {
		int free = entityData.get(SEATS);
		for (int seat = 0; seat < seatsCount(); seat++) {
			if (entityData.get(RIDERS.get(seat)) != 0) {
				free &= ~(1 << seat);
			}
		}
		return free;
	}

	/** Номер сиденья этого пассажира или -1. */
	public int seatOf(Entity rider) {
		for (int seat = 0; seat < seatsCount(); seat++) {
			if (entityData.get(RIDERS.get(seat)) == rider.getId()) {
				return seat;
			}
		}
		return -1;
	}

	@Override
	protected boolean canAddPassenger(Entity rider) {
		return freeSeats() != 0;
	}

	@Override
	protected void addPassenger(Entity rider) {
		super.addPassenger(rider);
		if (level().isClientSide) {
			return;
		}
		int free = freeSeats();
		int seat = chosenSeat;
		for (int saved = 0; saved < seatsCount(); saved++) {
			if (rider.getUUID().equals(savedRiders[saved])) {
				savedRiders[saved] = null;
				if (seat < 0 && (free >> saved & 1) != 0) {
					seat = saved;
				}
			}
		}
		if (seat < 0 && free != 0) {
			// Посадили не кликом, например командой: сначала место водителя.
			seat = (free >> DRIVER_SEAT & 1) != 0 ? DRIVER_SEAT : Integer.numberOfTrailingZeros(free);
		}
		if (seat >= 0) {
			entityData.set(RIDERS.get(seat), rider.getId());
		}
		if (chosenSeat >= 0) {
			// Сел – смотрит вперёд по ходу машины.
			rider.setYRot(getYRot());
			rider.setXRot(0);
		}
	}

	@Override
	protected void removePassenger(Entity rider) {
		super.removePassenger(rider);
		int seat = seatOf(rider);
		if (!level().isClientSide && seat >= 0) {
			entityData.set(RIDERS.get(seat), 0);
		}
	}

	/** Держит пассажира на его сиденье. Высота считается от глаз, чтобы из машины смотрели через окна, а не поверх крыши. */
	@Override
	protected void positionRider(Entity rider, MoveFunction move) {
		if (!hasPassenger(rider)) {
			return;
		}
		int seat = seatOf(rider);
		if (seat < 0) {
			seat = DRIVER_SEAT;
		}
		Vec3 eyes = riderEyes(seat).yRot(-getYRot() * Mth.DEG_TO_RAD);
		move.accept(rider, getX() + eyes.x, getY() + eyes.y - rider.getEyeHeight(), getZ() + eyes.z);
		// Взгляд поворачивается вместе с машиной.
		rider.setYRot(rider.getYRot() + turned);
		onPassengerTurned(rider);
	}

	/** Тело сидит прямо, а голова поворачивается не дальше, чем в лодке. */
	@Override
	public void onPassengerTurned(Entity rider) {
		rider.setYBodyRot(getYRot());
		float turn = Mth.wrapDegrees(rider.getYRot() - getYRot());
		float excess = Mth.clamp(turn, -105, 105) - turn;
		rider.yRotO += excess;
		rider.setYRot(rider.getYRot() + excess);
		rider.setYHeadRot(rider.getYRot());
	}

	/** Выход у своей двери, а если там занято, с другой стороны, спереди или сзади. Иначе на крышу. */
	@Override
	public Vec3 getDismountLocationForPassenger(LivingEntity rider) {
		float yaw = getYRot() * Mth.DEG_TO_RAD;
		// Место уже освобождено, но сам пассажир ещё там же.
		Vec3 inside = rider.position().subtract(position()).yRot(yaw);
		double side = Math.copySign(1, inside.x);
		for (Vec3 way : List.of(new Vec3(side, 0, 0), new Vec3(-side, 0, 0), new Vec3(0, 0, 1), new Vec3(0, 0, -1))) {
			double distance = (way.x != 0 ? shape().width : shape().length) / 2 + rider.getBbWidth() / 2 + 0.05;
			Vec3 start = position().add(new Vec3(0, 0, way.x != 0 ? inside.z : 0).yRot(-yaw));
			Vec3 direction = way.yRot(-yaw);
			Vec3 point = start.add(direction.scale(distance));
			// Рамка машины, стоящей наискосок, шире её самой: отходим, пока не окажемся снаружи.
			while (touches(rider.getDimensions(Pose.STANDING).makeBoundingBox(point))) {
				distance += 0.1;
				point = start.add(direction.scale(distance));
			}
			for (int step : new int[] {0, 1, -1}) {
				BlockPos pos = BlockPos.containing(point.x, point.y + 0.01 + step, point.z);
				double floor = level().getBlockFloorHeight(pos);
				if (!DismountHelper.isBlockFloorValid(floor)) {
					continue;
				}
				Vec3 place = new Vec3(point.x, pos.getY() + floor, point.z);
				for (Pose pose : rider.getDismountPoses()) {
					if (DismountHelper.canDismountTo(level(), place, rider, pose)) {
						rider.setPose(pose);
						return place;
					}
				}
			}
		}
		return super.getDismountLocationForPassenger(rider);
	}

	/** Ставит деталь на свободное из подходящих мест, ближайшее к точке клика. Хотя бы одно такое место должно быть свободно. */
	protected final InteractionResult mountNearest(Player player, ItemStack stack, Vec3 hit, EntityDataAccessor<Byte> places, int suitable, IntToDoubleFunction x, IntToDoubleFunction z, SoundEvent sound) {
		if (!level().isClientSide) {
			byte taken = entityData.get(places);
			entityData.set(places, (byte) (taken | 1 << nearest(hit, suitable & ~taken, x, z)));
			playSound(sound, 1, 1);
			if (!player.getAbilities().instabuild) {
				stack.shrink(1);
			}
		}
		return InteractionResult.sidedSuccess(level().isClientSide);
	}

	/** Ближайшее к точке клика место из разрешённых, по биту на каждое, или -1, если таких нет. */
	protected final int nearest(Vec3 hit, int allowed, IntToDoubleFunction x, IntToDoubleFunction z) {
		Vec3 point = hit.yRot(getYRot() * Mth.DEG_TO_RAD);
		int nearest = -1;
		double best = Double.POSITIVE_INFINITY;
		for (int place = 0; allowed >> place != 0; place++) {
			double distance = Mth.square(point.x - x.applyAsDouble(place)) + Mth.square(point.z - z.applyAsDouble(place));
			if ((allowed >> place & 1) != 0 && distance < best) {
				nearest = place;
				best = distance;
			}
		}
		return nearest;
	}

	/** Снимает деталь с последнего занятого места: выключает старший включённый бит. */
	protected final void removeLast(EntityDataAccessor<Byte> places) {
		int taken = entityData.get(places);
		entityData.set(places, (byte) (taken & ~Integer.highestOneBit(taken)));
	}

	/** Снимает последнее сиденье, сидящий на нём встаёт. */
	protected final void removeLastSeat() {
		int last = 31 - Integer.numberOfLeadingZeros(entityData.get(SEATS));
		for (Entity rider : getPassengers()) {
			if (seatOf(rider) == last) {
				rider.stopRiding();
			}
		}
		removeLast(SEATS);
	}

	@Override
	public void tick() {
		super.tick();
		if (level().isClientSide) {
			follow();
		} else {
			turned = drive();
			entityData.set(SPEED, (float) motion.speed());
			entityData.set(STEER, motion.steer());
		}
	}

	/** Один тик езды. Возвращает, на сколько градусов машина повернулась. */
	float drive() {
		return motion.tick();
	}

	/** Игрок не считает движение сам, а плавно идёт за сервером. */
	private void follow() {
		turned = 0;
		if (tickCount <= 1) {
			setYRot(entityData.get(YAW));
			turnSteps = 0;
		}
		if (moveSteps > 0) {
			setPos(position().add(moveTarget.subtract(position()).scale(1.0 / moveSteps)));
			moveSteps--;
		}
		if (turnSteps > 0) {
			turned = Mth.wrapDegrees(entityData.get(YAW) - getYRot()) / turnSteps;
			setYRot(getYRot() + turned);
			turnSteps--;
		}
		previousSpin = spin;
		spin += getSpeed() / shape().wheelRadius;
		previousSteer = steer;
		steer = entityData.get(STEER);
	}

	@Override
	public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps, boolean teleport) {
		moveTarget = new Vec3(x, y, z);
		moveSteps = 3;
	}

	/** Высокое падение ранит сидящих, как в обычной вагонетке или лодке. */
	void landed(double fall, boolean ground) {
		BlockPos below = getOnPos();
		checkFallDamage(fall, ground, level().getBlockState(below), below);
	}

	@Override
	protected MovementEmission getMovementEmission() {
		return MovementEmission.NONE;
	}

	@Override
	protected void readAdditionalSaveData(CompoundTag tag) {
		entityData.set(SEATS, (byte) (tag.getByte("Seats") & (1 << seatsCount()) - 1));
		for (int seat = 0; seat < seatsCount(); seat++) {
			savedRiders[seat] = tag.hasUUID("Rider" + seat) ? tag.getUUID("Rider" + seat) : null;
		}
		entityData.set(HAS_ENGINE, tag.getBoolean("Engine"));
		entityData.set(HAS_STEERING_WHEEL, tag.getBoolean("SteeringWheel"));
		fuel = Mth.clamp(tag.getFloat("Fuel"), 0, TANK);
	}

	@Override
	protected void addAdditionalSaveData(CompoundTag tag) {
		tag.putByte("Seats", entityData.get(SEATS));
		for (Entity rider : getPassengers()) {
			int seat = seatOf(rider);
			if (seat >= 0) {
				tag.putUUID("Rider" + seat, rider.getUUID());
			}
		}
		tag.putBoolean("Engine", hasEngine());
		tag.putBoolean("SteeringWheel", hasSteeringWheel());
		tag.putFloat("Fuel", fuel);
	}
}
