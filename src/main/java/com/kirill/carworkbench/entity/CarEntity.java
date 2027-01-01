package com.kirill.carworkbench.entity;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.IntToDoubleFunction;

import com.kirill.carworkbench.CarWorkbenchMod;
import com.kirill.carworkbench.item.ModItems;

import net.minecraft.core.BlockPos;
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
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.DismountHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.registries.ForgeRegistries;

/** Машина в мире: дно, на нём оси с колёсами, сиденья, руль и кузов, на кузове капот и багажник. В неё можно сесть и поехать, движение считает CarMotion. */
public class CarEntity extends Entity {
	public static final float WIDTH = 2;
	/** Не больше 4: игра ищет сущности не дальше двух блоков от их центра. */
	public static final float LENGTH = 4;
	public static final float BOTTOM_HEIGHT = 0.25F;
	public static final float BODY_HEIGHT = 1.3F;
	public static final int WHEELS_COUNT = 4;
	public static final int SEATS_COUNT = 4;
	public static final int SIDE_WINDOWS_COUNT = 4;
	/** На столько машина поднимается, когда стоят все колёса. */
	public static final float WHEELS_LIFT = 0.11F;
	/** Ступицы: расстояние от середины машины вбок и вдоль. */
	private static final float HUB_X = 0.76F, HUB_Z = 1.25F;
	/** Места в салоне: расстояние от середины машины вбок и вдоль. */
	private static final float SEAT_X = 0.4F, FRONT_SEAT_Z = 0.2F, REAR_SEAT_Z = -0.64F;
	/** Высота подушки сиденья и глаз сидящего над низом машины без колёс. Глаза ниже крыши. */
	public static final float CUSHION = 0.4F, RIDER_EYES = 1.02F;
	/** Место водителя: переднее левое. */
	public static final int DRIVER_SEAT = 1;
	/** Топливо считается в блоках пути: полный бак и одно ведро. */
	public static final float TANK = 2000, FUEL_BUCKET = 500;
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
	/** Кто сидит на каждом сиденье: номер сущности в мире, 0 – никто. */
	private static final List<EntityDataAccessor<Integer>> RIDERS = defineRiders();
	/** Боковые стёкла записаны так же, как колёса. Без кузова их не бывает. */
	private static final EntityDataAccessor<Byte> SIDE_WINDOWS = SynchedEntityData.defineId(CarEntity.class, EntityDataSerializers.BYTE);
	/** Какие места подходят детали, по биту на каждое: все четыре, только передние или только задние. */
	private static final int ALL_PLACES = 0b1111, FRONT_PLACES = 0b0011, REAR_PLACES = 0b1100;
	/** Точный поворот: в обычном пакете движения он округлён до полутора градусов, и машина поворачивала бы рывками. */
	private static final EntityDataAccessor<Float> YAW = SynchedEntityData.defineId(CarEntity.class, EntityDataSerializers.FLOAT);
	/** Скорость и поворот руля нужны игрокам только для вида колёс. */
	private static final EntityDataAccessor<Float> SPEED = SynchedEntityData.defineId(CarEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> STEER = SynchedEntityData.defineId(CarEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Boolean> HAS_ENGINE = SynchedEntityData.defineId(CarEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Boolean> HAS_STEERING_WHEEL = SynchedEntityData.defineId(CarEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Boolean> HAS_WINDSHIELD = SynchedEntityData.defineId(CarEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Boolean> HAS_REAR_WINDOW = SynchedEntityData.defineId(CarEntity.class, EntityDataSerializers.BOOLEAN);

	/** Границы отсеков по длине машины от её центра, перед в сторону плюса. */
	private static final double HOOD_FROM = 0.72, TRUNK_TO = -1.12;
	private static final double LID_HEIGHT = 0.74, OPEN_LID_HEIGHT = 1.75;

	/** Плавное движение крышек и подъём на колёса. Нужно только для отрисовки, поэтому считается у каждого игрока отдельно. */
	public final Swing hoodSwing = new Swing();
	public final Swing trunkSwing = new Swing();
	public final Swing liftSwing = new Swing();

	/** Радиус колеса, по нему считается его вращение. */
	private static final float WHEEL_RADIUS = 0.38F;

	private final CarMotion motion = new CarMotion(this);
	/** На сколько градусов машина повернулась за этот тик: вместе с ней поворачиваются сидящие. */
	private float turned;
	/** Игрок получает положение машины раз в тик и проходит к нему за несколько тиков, чтобы движение было плавным. */
	private int moveSteps, turnSteps;
	private Vec3 moveTarget = Vec3.ZERO;
	private float spin, previousSpin, steer, previousSteer;
	private float damage;
	/** Остаток топлива в блоках пути. Знает только сервер, водителю он показывает проценты. */
	private float fuel;
	/** Сиденье, выбранное кликом, пока игрок садится. В остальное время -1. */
	private int chosenSeat = -1;
	/** Кто где сидел при сохранении: после входа в мир игрок возвращается на своё место. */
	private final UUID[] savedRiders = new UUID[SEATS_COUNT];

	public CarEntity(EntityType<? extends CarEntity> type, Level level) {
		super(type, level);
	}

	private static List<EntityDataAccessor<Integer>> defineRiders() {
		List<EntityDataAccessor<Integer>> riders = new ArrayList<>();
		for (int seat = 0; seat < SEATS_COUNT; seat++) {
			riders.add(SynchedEntityData.defineId(CarEntity.class, EntityDataSerializers.INT));
		}
		return List.copyOf(riders);
	}

	@Override
	protected void defineSynchedData() {
		RIDERS.forEach(rider -> entityData.define(rider, 0));
		entityData.define(YAW, 0F);
		entityData.define(SPEED, 0F);
		entityData.define(STEER, 0F);
		entityData.define(HAS_BODY, false);
		entityData.define(HAS_HOOD, false);
		entityData.define(HAS_TRUNK, false);
		entityData.define(HOOD_OPEN, false);
		entityData.define(TRUNK_OPEN, false);
		entityData.define(HAS_AXLES, false);
		entityData.define(WHEELS, (byte) 0);
		entityData.define(SEATS, (byte) 0);
		entityData.define(SIDE_WINDOWS, (byte) 0);
		entityData.define(HAS_ENGINE, false);
		entityData.define(HAS_STEERING_WHEEL, false);
		entityData.define(HAS_WINDSHIELD, false);
		entityData.define(HAS_REAR_WINDOW, false);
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

	public boolean hasWindshield() {
		return entityData.get(HAS_WINDSHIELD);
	}

	public boolean hasRearWindow() {
		return entityData.get(HAS_REAR_WINDOW);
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

	public boolean hasSideWindow(int window) {
		return (entityData.get(SIDE_WINDOWS) >> window & 1) != 0;
	}

	public int sideWindowCount() {
		return Integer.bitCount(entityData.get(SIDE_WINDOWS));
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

	/** Боковые стёкла 0 и 1 передние, 2 и 3 задние. */
	public static float sideWindowX(int window) {
		return window % 2 == 0 ? -0.77F : 0.77F;
	}

	public static float sideWindowZ(int window) {
		return window < 2 ? 0.2F : -0.5F;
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
		if (YAW.equals(key) && level().isClientSide) {
			turnSteps = 3;
		}
		if (HAS_BODY.equals(key) || WHEELS.equals(key)) {
			setBoundingBox(makeBoundingBox());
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

	@Override
	protected AABB makeBoundingBox() {
		return box(hasBody(), isRaised());
	}

	/** Обычная рамка сущности квадратная, а машина длинная, поэтому считаем рамку по направлению. Повёрнутую машину она охватывает без самых углов. */
	private AABB box(boolean body, boolean raised) {
		double sin = Math.abs(Math.sin(getYRot() * Mth.DEG_TO_RAD));
		double cos = Math.abs(Math.cos(getYRot() * Mth.DEG_TO_RAD));
		if (sin < 1.0E-3 || cos < 1.0E-3) {
			sin = Math.round(sin);
			cos = Math.round(cos);
		}
		double corners = 0.7 * sin * cos;
		double x = Math.min(LENGTH / 2, LENGTH / 2 * sin + WIDTH / 2 * cos - corners);
		double z = Math.min(LENGTH / 2, LENGTH / 2 * cos + WIDTH / 2 * sin - corners);
		double height = height(body, raised);
		return new AABB(getX() - x, getY(), getZ() - z, getX() + x, getY() + height, getZ() + z);
	}

	private static float height(boolean body, boolean raised) {
		return (body ? BODY_HEIGHT : BOTTOM_HEIGHT) + (raised ? WHEELS_LIFT : 0);
	}

	float height() {
		return height(hasBody(), isRaised());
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
		return motion.boxes(Vec3.ZERO, getYRot()).stream().allMatch(box -> level().noCollision(this, box.deflate(0.03)));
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

	/** Нет ни блоков, ни живых существ, ни другой машины. */
	public boolean hasRoom(boolean body) {
		return hasRoom(body, isRaised());
	}

	private boolean hasRoom(boolean body, boolean raised) {
		AABB box = box(body, raised).deflate(1.0E-4);
		return level().noCollision(this, box) && level().getEntities(this, box, entity -> entity instanceof LivingEntity && !entity.isSpectator() && !hasPassenger(entity)).isEmpty();
	}

	/** Игра вызывает этот метод раньше interact и сообщает точку клика. Клик по крышке открывает или закрывает её. */
	@Override
	public InteractionResult interactAt(Player player, Vec3 hit, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		if (stack.is(ModItems.FUEL_BUCKET.get())) {
			return refuel(player, stack, hand);
		}
		if (stack.is(ModItems.WHEEL.get()) && hasAxles() && !isRaised()) {
			return mountWheel(player, stack, hit);
		}
		// Сиденья ставятся на дно в любой момент, под готовый кузов тоже: через двери.
		if (stack.is(ModItems.SEAT.get()) && seatCount() < SEATS_COUNT) {
			return mountNearest(player, stack, hit, SEATS, ALL_PLACES, CarEntity::seatX, CarEntity::seatZ);
		}
		// Каждое боковое стекло подходит и левой, и правой стороне: встаёт на ту, по которой кликнули.
		int windows = stack.is(ModItems.FRONT_SIDE_WINDOW.get()) ? FRONT_PLACES : stack.is(ModItems.REAR_SIDE_WINDOW.get()) ? REAR_PLACES : 0;
		if (hasBody() && (windows & ~entityData.get(SIDE_WINDOWS)) != 0) {
			return mountNearest(player, stack, hit, SIDE_WINDOWS, windows, CarEntity::sideWindowX, CarEntity::sideWindowZ);
		}
		EntityDataAccessor<Boolean> part = partFor(stack);
		if (part != null && !entityData.get(part)) {
			// В руке деталь, которой ещё нет: её поставит interact.
			return InteractionResult.PASS;
		}
		EntityDataAccessor<Boolean> lid = lidAt(player.getEyePosition(), position().add(hit));
		if (lid == null) {
			return sit(player, hand, hit);
		}
		if (!level().isClientSide) {
			boolean open = !entityData.get(lid);
			entityData.set(lid, open);
			playSound(open ? SoundEvents.IRON_TRAPDOOR_OPEN : SoundEvents.IRON_TRAPDOOR_CLOSE, 1, 1);
		}
		return InteractionResult.sidedSuccess(level().isClientSide);
	}

	/** Выливает ведро в бак и возвращает пустое. Ведро, которое не поместится целиком, не тратится. */
	private InteractionResult refuel(Player player, ItemStack stack, InteractionHand hand) {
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
	private InteractionResult sit(Player player, InteractionHand hand, Vec3 hit) {
		if (hand != InteractionHand.MAIN_HAND || player.isSecondaryUseActive() || isPart(player.getMainHandItem()) || isPart(player.getOffhandItem())) {
			return InteractionResult.PASS;
		}
		int seat = nearest(hit, freeSeats(), CarEntity::seatX, CarEntity::seatZ);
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

	private static boolean isPart(ItemStack stack) {
		return !stack.isEmpty() && ForgeRegistries.ITEMS.getKey(stack.getItem()).getNamespace().equals(CarWorkbenchMod.MOD_ID);
	}

	/** Поставленные сиденья, на которых никто не сидит: по биту на каждое. */
	private int freeSeats() {
		int free = entityData.get(SEATS);
		for (int seat = 0; seat < SEATS_COUNT; seat++) {
			if (entityData.get(RIDERS.get(seat)) != 0) {
				free &= ~(1 << seat);
			}
		}
		return free;
	}

	/** Номер сиденья этого пассажира или -1. */
	public int seatOf(Entity rider) {
		for (int seat = 0; seat < SEATS_COUNT; seat++) {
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
		for (int saved = 0; saved < SEATS_COUNT; saved++) {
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
		// Задние сидят чуть дальше от спинки, чтобы голова не задевала заднее стекло.
		Vec3 place = new Vec3(seatX(seat), 0, seatZ(seat) - (seat < 2 ? 0.1 : 0.03)).yRot(-getYRot() * Mth.DEG_TO_RAD);
		double eyes = RIDER_EYES + (isRaised() ? WHEELS_LIFT : 0);
		move.accept(rider, getX() + place.x, getY() + eyes - rider.getEyeHeight(), getZ() + place.z);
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
			double distance = (way.x != 0 ? WIDTH : LENGTH) / 2 + rider.getBbWidth() / 2 + 0.05;
			Vec3 start = position().add(new Vec3(0, 0, way.x != 0 ? inside.z : 0).yRot(-yaw));
			Vec3 direction = way.yRot(-yaw);
			Vec3 point = start.add(direction.scale(distance));
			// Рамка машины, стоящей наискосок, шире её самой: отходим, пока не окажемся снаружи.
			while (rider.getDimensions(Pose.STANDING).makeBoundingBox(point).intersects(getBoundingBox())) {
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

	/** Ставит колесо на свободную ступицу, ближайшую к точке клика. */
	private InteractionResult mountWheel(Player player, ItemStack stack, Vec3 hit) {
		if (wheelCount() == WHEELS_COUNT - 1 && !hasRoom(hasBody(), true)) {
			if (!level().isClientSide) {
				player.displayClientMessage(Component.translatable("message.carworkbench.no_room_to_rise"), true);
			}
			return InteractionResult.FAIL;
		}
		return mountNearest(player, stack, hit, WHEELS, ALL_PLACES, CarEntity::wheelX, CarEntity::wheelZ);
	}

	/** Ставит деталь на свободное из подходящих мест, ближайшее к точке клика. Хотя бы одно такое место должно быть свободно. */
	private InteractionResult mountNearest(Player player, ItemStack stack, Vec3 hit, EntityDataAccessor<Byte> places, int suitable, IntToDoubleFunction x, IntToDoubleFunction z) {
		if (!level().isClientSide) {
			byte taken = entityData.get(places);
			entityData.set(places, (byte) (taken | 1 << nearest(hit, suitable & ~taken, x, z)));
			playSound(places == SIDE_WINDOWS ? SoundEvents.GLASS_PLACE : SoundEvents.NETHERITE_BLOCK_PLACE, 1, 1);
			if (!player.getAbilities().instabuild) {
				stack.shrink(1);
			}
		}
		return InteractionResult.sidedSuccess(level().isClientSide);
	}

	/** Ближайшее к точке клика место из разрешённых, по биту на каждое, или -1, если таких нет. */
	private int nearest(Vec3 hit, int allowed, IntToDoubleFunction x, IntToDoubleFunction z) {
		Vec3 point = hit.yRot(getYRot() * Mth.DEG_TO_RAD);
		int nearest = -1;
		double best = Double.POSITIVE_INFINITY;
		for (int place = 0; ALL_PLACES >> place != 0; place++) {
			double distance = Mth.square(point.x - x.applyAsDouble(place)) + Mth.square(point.z - z.applyAsDouble(place));
			if ((allowed >> place & 1) != 0 && distance < best) {
				nearest = place;
				best = distance;
			}
		}
		return nearest;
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
			playSound(part == HAS_WINDSHIELD || part == HAS_REAR_WINDOW ? SoundEvents.GLASS_PLACE : SoundEvents.NETHERITE_BLOCK_PLACE, 1, 1);
			if (!player.getAbilities().instabuild) {
				stack.shrink(1);
			}
		}
		return InteractionResult.sidedSuccess(level().isClientSide);
	}

	/** Какую деталь ставит этот предмет. Капот, багажник, лобовое и заднее стёкла держатся на кузове, без него их не поставить. */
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
		if (hasBody() && stack.is(ModItems.WINDSHIELD.get())) {
			return HAS_WINDSHIELD;
		}
		if (hasBody() && stack.is(ModItems.REAR_WINDOW.get())) {
			return HAS_REAR_WINDOW;
		}
		if (hasBody() && stack.is(ModItems.CAR_HOOD.get())) {
			return HAS_HOOD;
		}
		return hasBody() && stack.is(ModItems.CAR_TRUNK.get()) ? HAS_TRUNK : null;
	}

	/** Удары снимают по одной детали: багажник, капот, двигатель, лобовое, заднее и боковые стёкла, кузов, руль, сиденья, колёса, оси, потом дно. В творческом режиме хватает одного удара, и ничего не выпадает. */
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
			} else if (hasWindshield()) {
				entityData.set(HAS_WINDSHIELD, false);
				playSound(SoundEvents.GLASS_BREAK, 1, 1);
				drop(drop, ModItems.WINDSHIELD.get());
			} else if (hasRearWindow()) {
				entityData.set(HAS_REAR_WINDOW, false);
				playSound(SoundEvents.GLASS_BREAK, 1, 1);
				drop(drop, ModItems.REAR_WINDOW.get());
			} else if (sideWindowCount() > 0) {
				boolean rear = entityData.get(SIDE_WINDOWS) > FRONT_PLACES;
				removeLast(SIDE_WINDOWS);
				playSound(SoundEvents.GLASS_BREAK, 1, 1);
				drop(drop, (rear ? ModItems.REAR_SIDE_WINDOW : ModItems.FRONT_SIDE_WINDOW).get());
			} else if (hasBody()) {
				setBody(false);
				drop(drop, ModItems.CAR_BODY.get());
			} else if (hasSteeringWheel()) {
				entityData.set(HAS_STEERING_WHEEL, false);
				drop(drop, ModItems.STEERING_WHEEL.get());
			} else if (seatCount() > 0) {
				int last = 31 - Integer.numberOfLeadingZeros(entityData.get(SEATS));
				for (Entity rider : getPassengers()) {
					if (seatOf(rider) == last) {
						rider.stopRiding();
					}
				}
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
		if (level().isClientSide) {
			follow();
		} else {
			turned = motion.tick();
			entityData.set(SPEED, (float) motion.speed());
			entityData.set(STEER, motion.steer());
		}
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
		spin += getSpeed() / WHEEL_RADIUS;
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
		entityData.set(SIDE_WINDOWS, (byte) (tag.getByte("SideWindows") & 15));
		for (int seat = 0; seat < SEATS_COUNT; seat++) {
			savedRiders[seat] = tag.hasUUID("Rider" + seat) ? tag.getUUID("Rider" + seat) : null;
		}
		entityData.set(HAS_ENGINE, tag.getBoolean("Engine"));
		entityData.set(HAS_STEERING_WHEEL, tag.getBoolean("SteeringWheel"));
		entityData.set(HAS_WINDSHIELD, tag.getBoolean("Windshield"));
		entityData.set(HAS_REAR_WINDOW, tag.getBoolean("RearWindow"));
		fuel = Mth.clamp(tag.getFloat("Fuel"), 0, TANK);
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
		tag.putByte("SideWindows", entityData.get(SIDE_WINDOWS));
		for (Entity rider : getPassengers()) {
			int seat = seatOf(rider);
			if (seat >= 0) {
				tag.putUUID("Rider" + seat, rider.getUUID());
			}
		}
		tag.putBoolean("Engine", hasEngine());
		tag.putBoolean("SteeringWheel", hasSteeringWheel());
		tag.putBoolean("Windshield", hasWindshield());
		tag.putBoolean("RearWindow", hasRearWindow());
		tag.putFloat("Fuel", fuel);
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
