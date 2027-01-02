package com.kirill.carworkbench.entity;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.kirill.carworkbench.item.ModItems;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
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
import net.minecraftforge.entity.PartEntity;

/**
 * Эвакуатор: дно, ходовая часть, восемь колёс, руль, два сиденья, двигатель, кузов, капот и стрела. Игра ищет сущности не дальше двух блоков от их центра, а он длиной восемь,
 * поэтому разделён по длине на части TowTruckPart, как дракон Края.
 */
public class TowTruckEntity extends DrivableEntity {
	public static final float WIDTH = 3, LENGTH = 8;
	public static final float BOTTOM_HEIGHT = 0.35F, BODY_HEIGHT = 2.9F;
	/** Места осей по длине: одна спереди и три сзади. */
	private static final float[] AXLES = {3.0F, -0.9F, -2.05F, -3.2F};
	public static final int AXLES_COUNT = AXLES.length, WHEELS_COUNT = AXLES_COUNT * 2;
	private static final int ALL_WHEELS = (1 << WHEELS_COUNT) - 1;
	/** На столько машина поднимается, когда стоят все колёса. */
	public static final float WHEELS_LIFT = 0.2F;
	public static final int SEATS_COUNT = 2;
	/** Сиденья стоят высоко, как в настоящем тягаче: сидящий смотрит поверх капота. Высоты над низом машины без колёс. */
	private static final float SEAT_X = 0.6F, SEAT_Z = 1.25F;
	public static final float CUSHION = 0.965F, RIDER_EYES = 2.0F;
	/** Вдвое медленнее легковой. Колёсная база – от передней оси до середины задних. */
	private static final Shape SHAPE = new Shape(WIDTH, LENGTH, 5.05, 0.5F, 0.4, 0.125, 1.35, -2.6, -1.3, 0, 1.3, 2.6);
	/** Столько же урона выдерживает легковая машина. */
	private static final float STRENGTH = 4;

	/** Часть по длине от середины машины, перед в сторону плюса, и её высота с кузовом. */
	private record Section(double back, double front, double height) {
	}

	/** Отсюда и до самого переда – капот: клик по этой части открывает его. */
	private static final double HOOD_FROM = 2.2;

	private static final int CAB = 2, HOOD = 3;
	/** Две половины платформы, кабина со спальным отсеком, капот. */
	private static final List<Section> SECTIONS = List.of(new Section(-4, -1.8, 1.46), new Section(-1.8, 0.4, 1.46), new Section(0.4, HOOD_FROM, BODY_HEIGHT), new Section(HOOD_FROM, 4, 1.75));

	/** Место сложенной стрелы над платформой: она смотрит назад. */
	private static final double BOOM_BACK = -3.9, BOOM_FRONT = 0, BOOM_HALF_WIDTH = 0.4, BOOM_FROM = 1.47, BOOM_TO = 3.35;

	/** Кнопки крюка на обоих бортах сзади: машина на буксире их не закрывает. Высота и места по длине, «вниз» ближе к заду. */
	public static final float BUTTONS_Y = 1.19F, BUTTON_DOWN_Z = -3.5F, BUTTON_UP_Z = -3.15F;
	/** Положение крюка: 0 – поднят, 1 – внизу. Сначала выдвигается стрела, потом опускается цепь. */
	public static final float HOOK_SLIDE = 0.35F;
	/** С зацепленной машиной крюк поднимается только до этого положения и приподнимает её конец на столько блоков. */
	private static final float HOOK_CARRY = 0.81F, CARRY_HEIGHT = 0.55F;
	private static final float HOOK_SPEED = 1 / 40F;
	/** Место опущенного крюка позади машины. */
	public static final double HOOK_Z = -4.67;
	/** Дальше этого крюк до машины не достаёт, а натянутая цепь отцепляется. */
	private static final double HOOK_REACH = 1.5, CHAIN_LIMIT = 2.5;

	/** Куда движется крюк. Само движение сервер и игроки считают одинаково. */
	private static final EntityDataAccessor<Float> HOOK_TARGET = SynchedEntityData.defineId(TowTruckEntity.class, EntityDataSerializers.FLOAT);
	/** Номер машины на буксире, 0 – никого. */
	private static final EntityDataAccessor<Integer> TOWED = SynchedEntityData.defineId(TowTruckEntity.class, EntityDataSerializers.INT);
	/** Стёкла от легковой: лобовое и по одному переднему боковому в каждой двери, по биту на дверь. */
	public static final int SIDE_WINDOWS_COUNT = 2;
	private static final EntityDataAccessor<Boolean> HAS_WINDSHIELD = SynchedEntityData.defineId(TowTruckEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Byte> SIDE_WINDOWS = SynchedEntityData.defineId(TowTruckEntity.class, EntityDataSerializers.BYTE);
	private static final EntityDataAccessor<Boolean> HAS_BODY = SynchedEntityData.defineId(TowTruckEntity.class, EntityDataSerializers.BOOLEAN);

	private static final EntityDataAccessor<Boolean> HAS_CHASSIS = SynchedEntityData.defineId(TowTruckEntity.class, EntityDataSerializers.BOOLEAN);

	private static final EntityDataAccessor<Boolean> HAS_BOOM = SynchedEntityData.defineId(TowTruckEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Boolean> HAS_HOOD = SynchedEntityData.defineId(TowTruckEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Boolean> HOOD_OPEN = SynchedEntityData.defineId(TowTruckEntity.class, EntityDataSerializers.BOOLEAN);
	/** Восемь колёс в одном числе: бит с номером колеса включён, если оно стоит. */
	private static final EntityDataAccessor<Integer> WHEELS = SynchedEntityData.defineId(TowTruckEntity.class, EntityDataSerializers.INT);

	/** Плавный подъём на колёса и движение капота, только для отрисовки. */
	public final CarEntity.Swing liftSwing = new CarEntity.Swing();
	public final CarEntity.Swing hoodSwing = new CarEntity.Swing();

	private final TowTruckPart[] parts;
	private float hook, previousHook;
	private CarEntity towed;
	/** За какой конец зацеплена машина: 1 – перед, -1 – зад. */
	private int towedEnd = 1;
	/** Машина из сохранения: она появляется в мире отдельно и может чуть позже. */
	private UUID savedTowed;
	private Vec3 lastHook = Vec3.ZERO;
	private float damage;

	public TowTruckEntity(EntityType<? extends TowTruckEntity> type, Level level) {
		super(type, level);
		// Последняя часть – стрела.
		parts = new TowTruckPart[SECTIONS.size() + 1];
		for (int i = 0; i < parts.length; i++) {
			parts[i] = new TowTruckPart(this, i == SECTIONS.size());
		}
		// Номера частей идут сразу за номером машины: так их одинаково знают и сервер, и игроки.
		setId(ENTITY_COUNTER.getAndAdd(parts.length + 1) + 1);
		placeParts();
	}

	@Override
	public void setId(int id) {
		super.setId(id);
		if (parts != null) {
			for (int i = 0; i < parts.length; i++) {
				parts[i].setId(id + i + 1);
			}
		}
	}

	@Override
	public boolean isMultipartEntity() {
		return true;
	}

	@Override
	public PartEntity<?>[] getParts() {
		return parts;
	}

	@Override
	protected void defineSynchedData() {
		super.defineSynchedData();
		entityData.define(HOOK_TARGET, 0F);
		entityData.define(TOWED, 0);
		entityData.define(HAS_BODY, false);
		entityData.define(HAS_WINDSHIELD, false);
		entityData.define(SIDE_WINDOWS, (byte) 0);
		entityData.define(HAS_CHASSIS, false);
		entityData.define(WHEELS, 0);
		entityData.define(HAS_BOOM, false);
		entityData.define(HAS_HOOD, false);
		entityData.define(HOOD_OPEN, false);
	}

	public boolean hasBody() {
		return entityData.get(HAS_BODY);
	}

	/** Четыре оси с валом. */
	public boolean hasChassis() {
		return entityData.get(HAS_CHASSIS);
	}

	public boolean hasBoom() {
		return entityData.get(HAS_BOOM);
	}

	public boolean hasHood() {
		return entityData.get(HAS_HOOD);
	}

	public boolean isHoodOpen() {
		return entityData.get(HOOD_OPEN);
	}

	public boolean hasWheel(int wheel) {
		return (entityData.get(WHEELS) >> wheel & 1) != 0;
	}

	public int wheelCount() {
		return Integer.bitCount(entityData.get(WHEELS));
	}

	/** Колёса идут парами от передней оси к задней. */
	public static float wheelX(int wheel) {
		return wheel % 2 == 0 ? -1.23F : 1.23F;
	}

	public static float wheelZ(int wheel) {
		return axleZ(wheel / 2);
	}

	public static float axleZ(int axle) {
		return AXLES[axle];
	}

	/** На семи колёсах машина ещё лежит, на восьми стоит. */
	@Override
	protected boolean isRaised() {
		return wheelCount() == WHEELS_COUNT;
	}

	public boolean hasWindshield() {
		return entityData.get(HAS_WINDSHIELD);
	}

	/** Стороны те же, что у сидений: 0 справа, 1 слева. */
	public boolean hasSideWindow(int window) {
		return (entityData.get(SIDE_WINDOWS) >> window & 1) != 0;
	}

	public int sideWindowCount() {
		return Integer.bitCount(entityData.get(SIDE_WINDOWS));
	}

	/** Сиденье 0 справа, 1 слева: там же водитель и в легковой. */
	public static float seatX(int seat) {
		return seat == 0 ? -SEAT_X : SEAT_X;
	}

	public static float seatZ(int seat) {
		return SEAT_Z;
	}

	@Override
	int seatsCount() {
		return SEATS_COUNT;
	}

	@Override
	Vec3 seatPlace(int seat) {
		return new Vec3(seatX(seat), 0, seatZ(seat));
	}

	@Override
	Vec3 riderEyes(int seat) {
		return new Vec3(seatX(seat), RIDER_EYES + (isRaised() ? WHEELS_LIFT : 0), seatZ(seat) - 0.1);
	}

	@Override
	Shape shape() {
		return SHAPE;
	}

	@Override
	float height() {
		return (hasBody() ? BODY_HEIGHT : BOTTOM_HEIGHT) + (isRaised() ? WHEELS_LIFT : 0);
	}

	/** Платформа ниже кабины, но стрела над ней выше всего. */
	@Override
	double collisionHeight(double center) {
		if (!hasBody() || center > 0) {
			return height();
		}
		double lift = isRaised() ? WHEELS_LIFT : 0;
		return lift + (hasBoom() ? BOOM_TO : center < 0 ? SECTIONS.get(0).height : BODY_HEIGHT);
	}

	@Override
	boolean touches(AABB box) {
		return boxes(hasBody(), isRaised()).stream().anyMatch(box::intersects);
	}

	@Override
	String cannotDriveMessage() {
		return "message.carworkbench.truck_cannot_drive";
	}

	@Override
	public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
		super.onSyncedDataUpdated(key);
		if (HAS_BODY.equals(key) || WHEELS.equals(key)) {
			placeParts();
		}
	}

	@Override
	public void setPos(double x, double y, double z) {
		super.setPos(x, y, z);
		placeParts();
	}

	@Override
	public void setYRot(float yRot) {
		super.setYRot(yRot);
		placeParts();
	}

	/** Игра создаёт сущность раньше, чем её поля, поэтому частей ещё может не быть. */
	private void placeParts() {
		setBoundingBox(makeBoundingBox());
		if (parts != null) {
			List<AABB> boxes = boxes(hasBody(), isRaised());
			for (int i = 0; i < boxes.size(); i++) {
				parts[i].place(boxes.get(i));
			}
			parts[boxes.size()].place(boomBox(isRaised()));
		}
	}

	/** Рамка вокруг всей машины: нужна для падения и отрисовки. Упираются и кликают в части. */
	@Override
	protected AABB makeBoundingBox() {
		return boxes(hasBody(), isRaised()).stream().reduce(AABB::minmax).orElseThrow();
	}

	private List<AABB> boxes(boolean body, boolean raised) {
		float lift = raised ? WHEELS_LIFT : 0;
		List<AABB> boxes = new ArrayList<>();
		for (Section section : SECTIONS) {
			boxes.add(box(section.back, section.front, WIDTH / 2, 0, lift + (body ? section.height : BOTTOM_HEIGHT)));
		}
		return boxes;
	}

	private AABB boomBox(boolean raised) {
		float lift = raised ? WHEELS_LIFT : 0;
		return box(BOOM_BACK, BOOM_FRONT, BOOM_HALF_WIDTH, lift + BOOM_FROM, lift + BOOM_TO);
	}

	/** Рамка куска машины: границы по длине от середины, половина ширины и высоты над землёй. */
	private AABB box(double back, double front, double halfWidth, double bottom, double top) {
		float yaw = getYRot() * Mth.DEG_TO_RAD;
		double sin = Math.sin(yaw);
		double cos = Math.cos(yaw);
		// Вдоль сторон света рамки точные, без ошибок округления.
		if (Math.abs(sin) < 1.0E-3 || Math.abs(cos) < 1.0E-3) {
			sin = Math.round(sin);
			cos = Math.round(cos);
		}
		double middle = (front + back) / 2;
		double x = getX() - sin * middle;
		double z = getZ() + cos * middle;
		double halfLength = (front - back) / 2;
		// Повёрнутую часть рамка охватывает без самых углов, как у легковой.
		double corners = 0.7 * Math.abs(sin * cos);
		double halfX = halfLength * Math.abs(sin) + halfWidth * Math.abs(cos) - corners;
		double halfZ = halfLength * Math.abs(cos) + halfWidth * Math.abs(sin) - corners;
		return new AABB(x - halfX, getY() + bottom, z - halfZ, x + halfX, getY() + top, z + halfZ);
	}

	/** Нет ни блоков, ни живых существ, ни другой машины. */
	public boolean hasRoom(boolean body) {
		return hasRoom(body, isRaised());
	}

	private boolean hasRoom(boolean body, boolean raised) {
		return boxes(body, raised).stream().map(box -> box.deflate(1.0E-4)).allMatch(box -> level().noCollision(this, box)
				&& level().getEntities(this, box, entity -> entity instanceof LivingEntity && !entity.isSpectator() && !hasPassenger(entity)).isEmpty());
	}

	/** Стреле мешают только блоки: сквозь неё можно пройти. */
	private boolean hasRoomForBoom(boolean raised) {
		return level().noCollision(this, boomBox(raised).deflate(1.0E-4));
	}

	/** Игра вызывает этот метод раньше interact и сообщает точку клика: она нужна колёсам, сиденьям и капоту. */
	@Override
	public InteractionResult interactAt(Player player, Vec3 hit, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		if (stack.is(ModItems.FUEL_BUCKET.get())) {
			return refuel(player, stack, hand);
		}
		if (stack.is(ModItems.TRUCK_WHEEL.get()) && hasChassis() && !isRaised()) {
			return mountWheel(player, stack, hit);
		}
		if (stack.is(ModItems.SEAT.get()) && seatCount() < SEATS_COUNT) {
			return mountNearest(player, stack, hit, SEATS, (1 << SEATS_COUNT) - 1, TowTruckEntity::seatX, TowTruckEntity::seatZ, SoundEvents.NETHERITE_BLOCK_PLACE);
		}
		if (hasBody() && stack.is(ModItems.FRONT_SIDE_WINDOW.get()) && sideWindowCount() < SIDE_WINDOWS_COUNT) {
			return mountNearest(player, stack, hit, SIDE_WINDOWS, (1 << SIDE_WINDOWS_COUNT) - 1, TowTruckEntity::seatX, TowTruckEntity::seatZ, SoundEvents.GLASS_PLACE);
		}
		EntityDataAccessor<Boolean> part = partFor(stack);
		if (part != null && !entityData.get(part)) {
			// В руке деталь, которой ещё нет: её поставит interact.
			return InteractionResult.PASS;
		}
		int section = hasBody() ? sectionAt(player.getEyePosition(), position().add(hit)) : CAB;
		if (section == CAB) {
			return sit(player, hand, hit);
		}
		int button = section == 0 && hasBoom() ? buttonAt(player.getEyePosition(), position().add(hit)) : 0;
		if (button != 0) {
			if (!level().isClientSide) {
				press(player, button > 0);
			}
			return InteractionResult.sidedSuccess(level().isClientSide);
		}
		if (section != HOOD || !hasHood()) {
			return InteractionResult.PASS;
		}
		if (!level().isClientSide) {
			boolean open = !isHoodOpen();
			entityData.set(HOOD_OPEN, open);
			playSound(open ? SoundEvents.IRON_TRAPDOOR_OPEN : SoundEvents.IRON_TRAPDOOR_CLOSE, 1, 1);
		}
		return InteractionResult.sidedSuccess(level().isClientSide);
	}

	/** Рамки повёрнутой машины шире её самой, поэтому продолжаем взгляд внутрь и смотрим, какая часть на пути первая. Мимо всех – -1. */
	private int sectionAt(Vec3 eye, Vec3 hit) {
		float yaw = getYRot() * Mth.DEG_TO_RAD;
		Vec3 from = eye.subtract(position()).yRot(yaw);
		Vec3 to = from.add(hit.subtract(eye).normalize().scale(12).yRot(yaw));
		double lift = isRaised() ? WHEELS_LIFT : 0;
		int nearest = -1;
		double best = Double.POSITIVE_INFINITY;
		for (int i = 0; i < SECTIONS.size(); i++) {
			Section section = SECTIONS.get(i);
			AABB box = new AABB(-WIDTH / 2, 0, section.back, WIDTH / 2, lift + section.height, section.front);
			double distance = box.contains(from) ? 0 : box.clip(from, to).map(from::distanceTo).orElse(Double.POSITIVE_INFINITY);
			if (distance < best) {
				nearest = i;
				best = distance;
			}
		}
		return nearest;
	}

	/** Какая кнопка под прицелом: 1 – вверх, -1 – вниз, 0 – никакая. */
	private int buttonAt(Vec3 eye, Vec3 hit) {
		float yaw = getYRot() * Mth.DEG_TO_RAD;
		Vec3 from = eye.subtract(position()).yRot(yaw);
		Vec3 to = from.add(hit.subtract(eye).normalize().scale(12).yRot(yaw));
		double y = BUTTONS_Y + (isRaised() ? WHEELS_LIFT : 0);
		double middle = (BUTTON_DOWN_Z + BUTTON_UP_Z) / 2;
		double half = (BUTTON_UP_Z - BUTTON_DOWN_Z) / 2;
		for (int button : new int[] {-1, 1}) {
			double z = middle + button * half;
			// Чуть больше самой кнопки, чтобы легче попасть.
			if (new AABB(-1.5, y - 0.2, z - half, 1.5, y + 0.2, z + half).clip(from, to).filter(point -> Math.abs(point.x) > 1.49).isPresent()) {
				return button;
			}
		}
		return 0;
	}

	private void press(Player player, boolean up) {
		playSound(SoundEvents.STONE_BUTTON_CLICK_ON, 1, 1);
		float target = !up ? 1 : towed != null ? HOOK_CARRY : 0;
		if (target != entityData.get(HOOK_TARGET)) {
			entityData.set(HOOK_TARGET, target);
			playSound(up ? SoundEvents.PISTON_CONTRACT : SoundEvents.PISTON_EXTEND, 0.7F, 0.8F);
		}
		if (!up && towed == null) {
			player.displayClientMessage(Component.translatable("message.carworkbench.hook_down"), true);
		}
	}

	/** Положение крюка: 0 – поднят, 1 – внизу. */
	public float getHook(float partialTick) {
		return Mth.lerp(partialTick, previousHook, hook);
	}

	private Vec3 hookPosition() {
		return position().add(new Vec3(0, 0, HOOK_Z).yRot(-getYRot() * Mth.DEG_TO_RAD));
	}

	public boolean isTowing(CarEntity car) {
		return level().isClientSide ? entityData.get(TOWED) == car.getId() : towed == car;
	}

	/** Свободный крюк внизу и достаёт до машины. */
	boolean canHook(CarEntity car) {
		if (!hasBoom() || hook < 0.95F || entityData.get(TOWED) != 0 || car.tower() != null) {
			return false;
		}
		Vec3 point = hookPosition().subtract(car.position()).yRot(car.getYRot() * Mth.DEG_TO_RAD);
		double x = Math.max(0, Math.abs(point.x) - CarEntity.WIDTH / 2);
		double z = Math.max(0, Math.abs(point.z) - CarEntity.LENGTH / 2);
		return Math.hypot(x, z) <= HOOK_REACH && Math.abs(car.getY() - getY()) <= 1.01;
	}

	void hook(CarEntity car) {
		hook(car, hookPosition().subtract(car.position()).yRot(car.getYRot() * Mth.DEG_TO_RAD).z >= 0 ? 1 : -1);
	}

	private void hook(CarEntity car, int end) {
		towed = car;
		towedEnd = end;
		lastHook = hookPosition();
		car.setTower(this);
		entityData.set(TOWED, car.getId());
	}

	void release() {
		if (towed != null) {
			towed.setTower(null);
		}
		towed = null;
		savedTowed = null;
		entityData.set(TOWED, 0);
	}

	/** Тянет зацепленную машину. Если она застряла, цепь отцепляется. */
	private void tow() {
		if (towed == null && savedTowed != null && level() instanceof ServerLevel server && server.getEntity(savedTowed) instanceof CarEntity car) {
			savedTowed = null;
			hook(car, towedEnd);
		}
		if (towed == null) {
			return;
		}
		if (towed.isRemoved() || towed.level() != level() || !hasBoom()) {
			release();
			return;
		}
		Vec3 point = hookPosition();
		// Подъехав к крюку, машина движется вместе с ним, а до этого плавно подтягивается.
		double limit = point.subtract(lastHook).horizontalDistance() + 0.12;
		lastHook = point;
		float lift = CARRY_HEIGHT * Mth.clamp((1 - hook) / (1 - HOOK_CARRY), 0, 1);
		towed.pulled(point, towedEnd, limit, lift);
		Vec3 end = towed.position().add(new Vec3(0, 0, towedEnd * CarEntity.HITCH).yRot(-towed.getYRot() * Mth.DEG_TO_RAD));
		if (end.subtract(point).horizontalDistance() > CHAIN_LIMIT || Math.abs(towed.getY() - getY()) > 4) {
			playSound(SoundEvents.CHAIN_BREAK, 1, 1);
			if (getDriver() != null) {
				getDriver().displayClientMessage(Component.translatable("message.carworkbench.tow_lost"), true);
			}
			release();
		}
	}

	@Override
	float drive() {
		float turn = super.drive();
		tow();
		return turn;
	}

	/** Колесо встаёт на свободную ступицу, ближайшую к точке клика. Без ходовой части его не поставить. */
	private InteractionResult mountWheel(Player player, ItemStack stack, Vec3 hit) {
		if (wheelCount() == WHEELS_COUNT - 1 && !(hasRoom(hasBody(), true) && (!hasBoom() || hasRoomForBoom(true)))) {
			if (!level().isClientSide) {
				player.displayClientMessage(Component.translatable("message.carworkbench.no_room_to_rise"), true);
			}
			return InteractionResult.FAIL;
		}
		if (!level().isClientSide) {
			entityData.set(WHEELS, entityData.get(WHEELS) | 1 << nearest(hit, ALL_WHEELS & ~entityData.get(WHEELS), TowTruckEntity::wheelX, TowTruckEntity::wheelZ));
			playSound(SoundEvents.NETHERITE_BLOCK_PLACE, 1, 1);
			if (!player.getAbilities().instabuild) {
				stack.shrink(1);
			}
		}
		return InteractionResult.sidedSuccess(level().isClientSide);
	}

	@Override
	public InteractionResult interact(Player player, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		EntityDataAccessor<Boolean> part = partFor(stack);
		if (part == null || entityData.get(part)) {
			return InteractionResult.PASS;
		}
		if (part == HAS_BODY && !hasRoom(true)) {
			if (!level().isClientSide) {
				player.displayClientMessage(Component.translatable("message.carworkbench.no_room_for_body"), true);
			}
			return InteractionResult.FAIL;
		}
		if (part == HAS_BOOM && !hasRoomForBoom(isRaised())) {
			if (!level().isClientSide) {
				player.displayClientMessage(Component.translatable("message.carworkbench.no_room_for_boom"), true);
			}
			return InteractionResult.FAIL;
		}
		if (!level().isClientSide) {
			entityData.set(part, true);
			playSound(part == HAS_WINDSHIELD ? SoundEvents.GLASS_PLACE : SoundEvents.NETHERITE_BLOCK_PLACE, 1, 1);
			if (!player.getAbilities().instabuild) {
				stack.shrink(1);
			}
		}
		return InteractionResult.sidedSuccess(level().isClientSide);
	}

	/** Какую деталь ставит этот предмет. Стрела, капот и стёкла держатся на кузове, без него их не поставить. */
	private EntityDataAccessor<Boolean> partFor(ItemStack stack) {
		if (stack.is(ModItems.TRUCK_BODY.get())) {
			return HAS_BODY;
		}
		// Ходовая часть ставится на дно в любой момент, под готовый кузов тоже.
		if (stack.is(ModItems.TRUCK_CHASSIS.get())) {
			return HAS_CHASSIS;
		}
		// Руль, как и сиденья, ставится до кузова или после него: через дверь.
		if (stack.is(ModItems.STEERING_WHEEL.get())) {
			return HAS_STEERING_WHEEL;
		}
		// Закрытый капот не пускает двигатель: такой клик по капоту сначала откроет его.
		if (stack.is(ModItems.TRUCK_ENGINE.get()) && (!hasHood() || isHoodOpen())) {
			return HAS_ENGINE;
		}
		if (hasBody() && stack.is(ModItems.WINDSHIELD.get())) {
			return HAS_WINDSHIELD;
		}
		if (hasBody() && stack.is(ModItems.TRUCK_BOOM.get())) {
			return HAS_BOOM;
		}
		return hasBody() && stack.is(ModItems.TRUCK_HOOD.get()) ? HAS_HOOD : null;
	}

	/** Удары снимают стрелу, капот, двигатель, стёкла, кузов, руль, сиденья и колёса по одному, ходовую часть, потом дно. В творческом режиме хватает одного удара, и ничего не выпадает. */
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
			if (hasBoom()) {
				release();
				hook = 0;
				entityData.set(HOOK_TARGET, 0F);
				entityData.set(HAS_BOOM, false);
				drop(drop, ModItems.TRUCK_BOOM.get());
			} else if (hasHood()) {
				entityData.set(HAS_HOOD, false);
				entityData.set(HOOD_OPEN, false);
				drop(drop, ModItems.TRUCK_HOOD.get());
			} else if (hasEngine()) {
				entityData.set(HAS_ENGINE, false);
				drop(drop, ModItems.TRUCK_ENGINE.get());
			} else if (hasWindshield()) {
				entityData.set(HAS_WINDSHIELD, false);
				playSound(SoundEvents.GLASS_BREAK, 1, 1);
				drop(drop, ModItems.WINDSHIELD.get());
			} else if (sideWindowCount() > 0) {
				removeLast(SIDE_WINDOWS);
				playSound(SoundEvents.GLASS_BREAK, 1, 1);
				drop(drop, ModItems.FRONT_SIDE_WINDOW.get());
			} else if (hasBody()) {
				entityData.set(HAS_BODY, false);
				drop(drop, ModItems.TRUCK_BODY.get());
			} else if (hasSteeringWheel()) {
				entityData.set(HAS_STEERING_WHEEL, false);
				drop(drop, ModItems.STEERING_WHEEL.get());
			} else if (seatCount() > 0) {
				removeLastSeat();
				drop(drop, ModItems.SEAT.get());
			} else if (wheelCount() > 0) {
				entityData.set(WHEELS, entityData.get(WHEELS) & ~Integer.highestOneBit(entityData.get(WHEELS)));
				drop(drop, ModItems.TRUCK_WHEEL.get());
			} else if (hasChassis()) {
				entityData.set(HAS_CHASSIS, false);
				drop(drop, ModItems.TRUCK_CHASSIS.get());
			} else {
				drop(drop, ModItems.TRUCK_BOTTOM.get());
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
		previousHook = hook;
		float target = entityData.get(HOOK_TARGET);
		hook = tickCount == 0 && level().isClientSide ? target : Mth.clamp(target, hook - HOOK_SPEED, hook + HOOK_SPEED);
		super.tick();
		damage = Math.max(0, damage - 0.1F);
		if (level().isClientSide) {
			liftSwing.tick(isRaised(), tickCount <= 1);
			hoodSwing.tick(isHoodOpen(), tickCount <= 1);
		}
	}

	/** Собственные части не мешают двигаться. */
	@Override
	public boolean canCollideWith(Entity entity) {
		return !(entity instanceof TowTruckPart part && part.getParent() == this) && (towed == null || entity != towed) && super.canCollideWith(entity);
	}

	/** Трубы, маячки и стрела выше рамки. */
	@Override
	public AABB getBoundingBoxForCulling() {
		return getBoundingBox().inflate(1).expandTowards(0, 1, 0);
	}

	@Override
	public ItemStack getPickResult() {
		return new ItemStack(ModItems.TRUCK_BOTTOM.get());
	}

	@Override
	protected void readAdditionalSaveData(CompoundTag tag) {
		super.readAdditionalSaveData(tag);
		entityData.set(HAS_BODY, tag.getBoolean("Body"));
		entityData.set(HAS_WINDSHIELD, tag.getBoolean("Windshield"));
		entityData.set(SIDE_WINDOWS, (byte) (tag.getByte("SideWindows") & 3));
		hook = previousHook = Mth.clamp(tag.getFloat("Hook"), 0, 1);
		entityData.set(HOOK_TARGET, Mth.clamp(tag.getFloat("HookTarget"), 0, 1));
		savedTowed = tag.hasUUID("Towed") ? tag.getUUID("Towed") : null;
		towedEnd = tag.getInt("TowedEnd") < 0 ? -1 : 1;
		entityData.set(HAS_CHASSIS, tag.getBoolean("Chassis"));
		entityData.set(WHEELS, tag.getInt("Wheels") & ALL_WHEELS);
		entityData.set(HAS_BOOM, tag.getBoolean("Boom"));
		entityData.set(HAS_HOOD, tag.getBoolean("Hood"));
		entityData.set(HOOD_OPEN, tag.getBoolean("HoodOpen"));
	}

	@Override
	protected void addAdditionalSaveData(CompoundTag tag) {
		super.addAdditionalSaveData(tag);
		tag.putBoolean("Body", hasBody());
		tag.putBoolean("Windshield", hasWindshield());
		tag.putByte("SideWindows", entityData.get(SIDE_WINDOWS));
		tag.putFloat("Hook", hook);
		tag.putFloat("HookTarget", entityData.get(HOOK_TARGET));
		UUID car = towed != null ? towed.getUUID() : savedTowed;
		if (car != null) {
			tag.putUUID("Towed", car);
			tag.putInt("TowedEnd", towedEnd);
		}
		tag.putBoolean("Chassis", hasChassis());
		tag.putInt("Wheels", entityData.get(WHEELS));
		tag.putBoolean("Boom", hasBoom());
		tag.putBoolean("Hood", hasHood());
		tag.putBoolean("HoodOpen", isHoodOpen());
	}
}
