package com.kirill.carworkbench.entity;


import com.kirill.carworkbench.item.ModItems;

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
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Машина в мире: дно, на нём оси с колёсами, сиденья, руль и кузов, на кузове капот и багажник. В неё можно сесть и поехать, движение считает CarMotion. */
public class CarEntity extends DrivableEntity {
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
	private static final Shape SHAPE = new Shape(WIDTH, LENGTH, 2.5, 0.38F, 0.8, 0.25, 0.9, -1.05, -0.35, 0.35, 1.05);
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
	/** Боковые стёкла записаны так же, как колёса. Без кузова их не бывает. */
	private static final EntityDataAccessor<Byte> SIDE_WINDOWS = SynchedEntityData.defineId(CarEntity.class, EntityDataSerializers.BYTE);
	/** Какие места подходят детали, по биту на каждое: все четыре, только передние или только задние. */
	private static final int ALL_PLACES = 0b1111, FRONT_PLACES = 0b0011, REAR_PLACES = 0b1100;
	private static final EntityDataAccessor<Boolean> HAS_WINDSHIELD = SynchedEntityData.defineId(CarEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Boolean> HAS_REAR_WINDOW = SynchedEntityData.defineId(CarEntity.class, EntityDataSerializers.BOOLEAN);

	/** Границы отсеков по длине машины от её центра, перед в сторону плюса. */
	private static final double HOOD_FROM = 0.72, TRUNK_TO = -1.12;
	private static final double LID_HEIGHT = 0.74, OPEN_LID_HEIGHT = 1.75;

	/** Плавное движение крышек и подъём на колёса. Нужно только для отрисовки, поэтому считается у каждого игрока отдельно. */
	public final Swing hoodSwing = new Swing();
	public final Swing trunkSwing = new Swing();
	public final Swing liftSwing = new Swing();

	/** Насколько поднят зацепленный конец, в блоках: больше нуля – перед, меньше – зад. */
	private static final EntityDataAccessor<Float> TOW_LIFT = SynchedEntityData.defineId(CarEntity.class, EntityDataSerializers.FLOAT);
	/** От середины машины до места, за которое цепляют, и до оси, на которой она катится. */
	static final double HITCH = 2, TOW_AXLE = HUB_Z;
	/** Клик не выше этого – по дну: туда цепляется крюк. */
	private static final double HITCH_HEIGHT = 0.4;
	/** Эвакуатор, который её тянет. Знает только сервер. */
	private TowTruckEntity tower;
	private float towTurn;
	private float towLift, previousTowLift;
	private float damage;
	public CarEntity(EntityType<? extends CarEntity> type, Level level) {
		super(type, level);
	}

	@Override
	protected void defineSynchedData() {
		super.defineSynchedData();
		entityData.define(TOW_LIFT, 0F);
		entityData.define(HAS_BODY, false);
		entityData.define(HAS_HOOD, false);
		entityData.define(HAS_TRUNK, false);
		entityData.define(HOOD_OPEN, false);
		entityData.define(TRUNK_OPEN, false);
		entityData.define(HAS_AXLES, false);
		entityData.define(WHEELS, (byte) 0);
		entityData.define(SIDE_WINDOWS, (byte) 0);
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

	public boolean hasWindshield() {
		return entityData.get(HAS_WINDSHIELD);
	}

	public boolean hasRearWindow() {
		return entityData.get(HAS_REAR_WINDOW);
	}

	public boolean hasWheel(int wheel) {
		return (entityData.get(WHEELS) >> wheel & 1) != 0;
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
	@Override
	protected boolean isRaised() {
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

	@Override
	float height() {
		return height(hasBody(), isRaised());
	}

	@Override
	int seatsCount() {
		return SEATS_COUNT;
	}

	@Override
	Vec3 seatPlace(int seat) {
		return new Vec3(seatX(seat), 0, seatZ(seat));
	}

	/** Задние сидят чуть дальше от спинки, чтобы голова не задевала заднее стекло. */
	@Override
	Vec3 riderEyes(int seat) {
		double z = seatZ(seat) - (seat < 2 ? 0.1 : 0.03);
		// На буксире салон наклонён вместе с машиной.
		float lift = entityData.get(TOW_LIFT);
		double tilt = Math.abs(lift) * (z * Math.signum(lift) + TOW_AXLE) / (HITCH + TOW_AXLE);
		return new Vec3(seatX(seat), RIDER_EYES + (isRaised() ? WHEELS_LIFT : 0) + tilt, z);
	}

	@Override
	Shape shape() {
		return SHAPE;
	}

	@Override
	double collisionHeight(double center) {
		return height();
	}

	@Override
	boolean touches(AABB box) {
		return box.intersects(getBoundingBox());
	}

	@Override
	String cannotDriveMessage() {
		return "message.carworkbench.cannot_drive";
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
			return mountNearest(player, stack, hit, SEATS, ALL_PLACES, CarEntity::seatX, CarEntity::seatZ, SoundEvents.NETHERITE_BLOCK_PLACE);
		}
		// Каждое боковое стекло подходит и левой, и правой стороне: встаёт на ту, по которой кликнули.
		int windows = stack.is(ModItems.FRONT_SIDE_WINDOW.get()) ? FRONT_PLACES : stack.is(ModItems.REAR_SIDE_WINDOW.get()) ? REAR_PLACES : 0;
		if (hasBody() && (windows & ~entityData.get(SIDE_WINDOWS)) != 0) {
			return mountNearest(player, stack, hit, SIDE_WINDOWS, windows, CarEntity::sideWindowX, CarEntity::sideWindowZ, SoundEvents.GLASS_PLACE);
		}
		EntityDataAccessor<Boolean> part = partFor(stack);
		if (part != null && !entityData.get(part)) {
			// В руке деталь, которой ещё нет: её поставит interact.
			return InteractionResult.PASS;
		}
		InteractionResult hook = useHook(player, hand, hit);
		if (hook != null) {
			return hook;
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

	/** Клик по дну, когда рядом опущен крюк эвакуатора, цепляет машину, а следующий отцепляет. Если крюка рядом нет – null. */
	private InteractionResult useHook(Player player, InteractionHand hand, Vec3 hit) {
		if (hand != InteractionHand.MAIN_HAND || player.isSecondaryUseActive() || isPart(player.getMainHandItem()) || !isBottom(player.getEyePosition(), position().add(hit))) {
			return null;
		}
		for (TowTruckEntity truck : level().getEntitiesOfClass(TowTruckEntity.class, getBoundingBox().inflate(10))) {
			boolean towing = truck.isTowing(this);
			if (!towing && !truck.canHook(this)) {
				continue;
			}
			if (!level().isClientSide) {
				if (towing) {
					truck.release();
				} else {
					truck.hook(this);
				}
				playSound(towing ? SoundEvents.CHAIN_BREAK : SoundEvents.CHAIN_PLACE, 1, 1);
				player.displayClientMessage(Component.translatable(towing ? "message.carworkbench.unhooked" : "message.carworkbench.hooked"), true);
			}
			return InteractionResult.sidedSuccess(level().isClientSide);
		}
		return null;
	}

	/** Рамка повёрнутой машины шире её самой, поэтому продолжаем взгляд до настоящего борта и смотрим, на какой он высоте. */
	private boolean isBottom(Vec3 eye, Vec3 hit) {
		float yaw = getYRot() * Mth.DEG_TO_RAD;
		Vec3 from = eye.subtract(position()).yRot(yaw);
		Vec3 to = from.add(hit.subtract(eye).normalize().scale(12).yRot(yaw));
		double top = HITCH_HEIGHT + (isRaised() ? WHEELS_LIFT : 0);
		return new AABB(-WIDTH / 2, 0, -LENGTH / 2, WIDTH / 2, height(), LENGTH / 2).clip(from, to).filter(point -> point.y <= top).isPresent();
	}

	TowTruckEntity tower() {
		return tower;
	}

	void setTower(TowTruckEntity truck) {
		tower = truck;
		if (truck == null) {
			entityData.set(TOW_LIFT, 0F);
		}
	}

	/** Эвакуатор вызывает это после своего движения, поэтому машина не отстаёт от него. */
	void pulled(Vec3 hook, int end, double limit, float lift) {
		towTurn += motion.pull(hook, end, HITCH, TOW_AXLE, limit, tower.getYRot());
		entityData.set(TOW_LIFT, lift * end);
	}

	/** На буксире машина сама не едет, даже если в ней сидит водитель. */
	@Override
	float drive() {
		if (tower != null && (tower.isRemoved() || !tower.isTowing(this))) {
			setTower(null);
		}
		if (tower == null) {
			return super.drive();
		}
		float turn = towTurn;
		towTurn = 0;
		return turn;
	}

	/** Высота поднятого конца, только для отрисовки. Знак – какой конец поднят. */
	public float getTowLift(float partialTick) {
		return Mth.lerp(partialTick, previousTowLift, towLift);
	}

	/** Наклон на буксире в градусах. */
	public static float towAngle(float lift) {
		return (float) Math.toDegrees(Math.asin(lift / (HITCH + TOW_AXLE)));
	}

	/** Сквозь свой эвакуатор машина проходит: при повороте и развороте углы сближаются. */
	@Override
	public boolean canCollideWith(Entity entity) {
		return !(tower != null && (entity == tower || entity instanceof TowTruckPart part && part.getParent() == tower)) && super.canCollideWith(entity);
	}

	/** Ставит колесо на свободную ступицу, ближайшую к точке клика. */
	private InteractionResult mountWheel(Player player, ItemStack stack, Vec3 hit) {
		if (wheelCount() == WHEELS_COUNT - 1 && !hasRoom(hasBody(), true)) {
			if (!level().isClientSide) {
				player.displayClientMessage(Component.translatable("message.carworkbench.no_room_to_rise"), true);
			}
			return InteractionResult.FAIL;
		}
		return mountNearest(player, stack, hit, WHEELS, ALL_PLACES, CarEntity::wheelX, CarEntity::wheelZ, SoundEvents.NETHERITE_BLOCK_PLACE);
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
				removeLastSeat();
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
			previousTowLift = towLift;
			float target = entityData.get(TOW_LIFT);
			towLift = tickCount <= 1 ? target : Mth.clamp(target, towLift - 0.05F, towLift + 0.05F);
		}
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
		super.readAdditionalSaveData(tag);
		setBody(tag.getBoolean("Body"));
		entityData.set(HAS_HOOD, tag.getBoolean("Hood"));
		entityData.set(HAS_TRUNK, tag.getBoolean("Trunk"));
		entityData.set(HAS_AXLES, tag.getBoolean("Axles"));
		entityData.set(WHEELS, (byte) (tag.getByte("Wheels") & 15));
		entityData.set(SIDE_WINDOWS, (byte) (tag.getByte("SideWindows") & 15));
		entityData.set(HAS_WINDSHIELD, tag.getBoolean("Windshield"));
		entityData.set(HAS_REAR_WINDOW, tag.getBoolean("RearWindow"));
		entityData.set(HOOD_OPEN, tag.getBoolean("HoodOpen"));
		entityData.set(TRUNK_OPEN, tag.getBoolean("TrunkOpen"));
	}

	@Override
	protected void addAdditionalSaveData(CompoundTag tag) {
		super.addAdditionalSaveData(tag);
		tag.putBoolean("Body", hasBody());
		tag.putBoolean("Hood", hasHood());
		tag.putBoolean("Trunk", hasTrunk());
		tag.putBoolean("Axles", hasAxles());
		tag.putByte("Wheels", entityData.get(WHEELS));
		tag.putByte("SideWindows", entityData.get(SIDE_WINDOWS));
		tag.putBoolean("Windshield", hasWindshield());
		tag.putBoolean("RearWindow", hasRearWindow());
		tag.putBoolean("HoodOpen", isHoodOpen());
		tag.putBoolean("TrunkOpen", isTrunkOpen());
	}

	/** Плавное значение от 0 до 1: крышка закрыта или открыта, машина лежит или поднята. Полный ход занимает полсекунды. */
	public static final class Swing {
		private float previous;
		private float current;

		void tick(boolean open, boolean instantly) {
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
