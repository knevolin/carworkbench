package com.kirill.carworkbench.entity;

import java.util.ArrayList;
import java.util.List;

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
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.entity.PartEntity;

/**
 * Эвакуатор: дно, ходовая часть, восемь колёс, двигатель, кузов, капот и стрела. Игра ищет сущности не дальше двух блоков от их центра, а он длиной восемь,
 * поэтому разделён по длине на части TowTruckPart, как дракон Края.
 */
public class TowTruckEntity extends Entity {
	public static final float WIDTH = 3, LENGTH = 8;
	public static final float BOTTOM_HEIGHT = 0.35F, BODY_HEIGHT = 2.9F;
	/** Места осей по длине: одна спереди и три сзади. */
	private static final float[] AXLES = {3.0F, -0.9F, -2.05F, -3.2F};
	public static final int AXLES_COUNT = AXLES.length, WHEELS_COUNT = AXLES_COUNT * 2;
	private static final int ALL_WHEELS = (1 << WHEELS_COUNT) - 1;
	/** На столько машина поднимается, когда стоят все колёса. */
	public static final float WHEELS_LIFT = 0.2F;
	/** Столько же урона выдерживает легковая машина. */
	private static final float STRENGTH = 4;

	/** Часть по длине от середины машины, перед в сторону плюса, и её высота с кузовом. */
	private record Section(double back, double front, double height) {
	}

	/** Отсюда и до самого переда – капот: клик по этой части открывает его. */
	private static final double HOOD_FROM = 2.2;

	/** Две половины платформы, кабина со спальным отсеком, капот. */
	private static final List<Section> SECTIONS = List.of(new Section(-4, -1.8, 1.46), new Section(-1.8, 0.4, 1.46), new Section(0.4, HOOD_FROM, BODY_HEIGHT), new Section(HOOD_FROM, 4, 1.75));

	/** Место сложенной стрелы над платформой: она смотрит назад. */
	private static final double BOOM_BACK = -3.9, BOOM_FRONT = 0, BOOM_HALF_WIDTH = 0.4, BOOM_FROM = 1.47, BOOM_TO = 3.35;

	private static final EntityDataAccessor<Boolean> HAS_BODY = SynchedEntityData.defineId(TowTruckEntity.class, EntityDataSerializers.BOOLEAN);

	private static final EntityDataAccessor<Boolean> HAS_CHASSIS = SynchedEntityData.defineId(TowTruckEntity.class, EntityDataSerializers.BOOLEAN);

	private static final EntityDataAccessor<Boolean> HAS_BOOM = SynchedEntityData.defineId(TowTruckEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Boolean> HAS_HOOD = SynchedEntityData.defineId(TowTruckEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Boolean> HOOD_OPEN = SynchedEntityData.defineId(TowTruckEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Boolean> HAS_ENGINE = SynchedEntityData.defineId(TowTruckEntity.class, EntityDataSerializers.BOOLEAN);
	/** Восемь колёс в одном числе: бит с номером колеса включён, если оно стоит. */
	private static final EntityDataAccessor<Integer> WHEELS = SynchedEntityData.defineId(TowTruckEntity.class, EntityDataSerializers.INT);

	/** Плавный подъём на колёса и движение капота, только для отрисовки. */
	public final CarEntity.Swing liftSwing = new CarEntity.Swing();
	public final CarEntity.Swing hoodSwing = new CarEntity.Swing();

	private final TowTruckPart[] parts;
	private float damage;
	private int moveSteps;
	private Vec3 moveTarget = Vec3.ZERO;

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
		entityData.define(HAS_BODY, false);
		entityData.define(HAS_CHASSIS, false);
		entityData.define(WHEELS, 0);
		entityData.define(HAS_BOOM, false);
		entityData.define(HAS_HOOD, false);
		entityData.define(HOOD_OPEN, false);
		entityData.define(HAS_ENGINE, false);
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

	public boolean hasEngine() {
		return entityData.get(HAS_ENGINE);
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
	private boolean isRaised() {
		return wheelCount() == WHEELS_COUNT;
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
		// Дно ставят только по сторонам света: там рамки точные, без ошибок округления.
		if (Math.abs(sin) < 1.0E-3 || Math.abs(cos) < 1.0E-3) {
			sin = Math.round(sin);
			cos = Math.round(cos);
		}
		double middle = (front + back) / 2;
		double x = getX() - sin * middle;
		double z = getZ() + cos * middle;
		double halfLength = (front - back) / 2;
		double halfX = halfLength * Math.abs(sin) + halfWidth * Math.abs(cos);
		double halfZ = halfLength * Math.abs(cos) + halfWidth * Math.abs(sin);
		return new AABB(x - halfX, getY() + bottom, z - halfZ, x + halfX, getY() + top, z + halfZ);
	}

	/** Нет ни блоков, ни живых существ, ни другой машины. */
	public boolean hasRoom(boolean body) {
		return hasRoom(body, isRaised());
	}

	private boolean hasRoom(boolean body, boolean raised) {
		return boxes(body, raised).stream().map(box -> box.deflate(1.0E-4)).allMatch(box -> level().noCollision(this, box)
				&& level().getEntities(this, box, entity -> entity instanceof LivingEntity && !entity.isSpectator()).isEmpty());
	}

	/** Стреле мешают только блоки: сквозь неё можно пройти. */
	private boolean hasRoomForBoom(boolean raised) {
		return level().noCollision(this, boomBox(raised).deflate(1.0E-4));
	}

	/** Игра вызывает этот метод раньше interact и сообщает точку клика: она нужна колёсам и капоту. */
	@Override
	public InteractionResult interactAt(Player player, Vec3 hit, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		if (stack.is(ModItems.TRUCK_WHEEL.get()) && hasChassis() && !isRaised()) {
			return mountWheel(player, stack, hit);
		}
		EntityDataAccessor<Boolean> part = partFor(stack);
		boolean mounting = part != null && !entityData.get(part);
		if (mounting || !hasHood() || hit.yRot(getYRot() * Mth.DEG_TO_RAD).z < HOOD_FROM + 0.01) {
			return InteractionResult.PASS;
		}
		if (!level().isClientSide) {
			boolean open = !isHoodOpen();
			entityData.set(HOOD_OPEN, open);
			playSound(open ? SoundEvents.IRON_TRAPDOOR_OPEN : SoundEvents.IRON_TRAPDOOR_CLOSE, 1, 1);
		}
		return InteractionResult.sidedSuccess(level().isClientSide);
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
			entityData.set(WHEELS, entityData.get(WHEELS) | 1 << nearestFreeHub(hit));
			playSound(SoundEvents.NETHERITE_BLOCK_PLACE, 1, 1);
			if (!player.getAbilities().instabuild) {
				stack.shrink(1);
			}
		}
		return InteractionResult.sidedSuccess(level().isClientSide);
	}

	private int nearestFreeHub(Vec3 hit) {
		Vec3 point = hit.yRot(getYRot() * Mth.DEG_TO_RAD);
		int nearest = -1;
		double best = Double.POSITIVE_INFINITY;
		for (int wheel = 0; wheel < WHEELS_COUNT; wheel++) {
			double distance = Mth.square(point.x - wheelX(wheel)) + Mth.square(point.z - wheelZ(wheel));
			if (!hasWheel(wheel) && distance < best) {
				nearest = wheel;
				best = distance;
			}
		}
		return nearest;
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
			playSound(SoundEvents.NETHERITE_BLOCK_PLACE, 1, 1);
			if (!player.getAbilities().instabuild) {
				stack.shrink(1);
			}
		}
		return InteractionResult.sidedSuccess(level().isClientSide);
	}

	/** Какую деталь ставит этот предмет. Стрела и капот держатся на кузове, без него их не поставить. */
	private EntityDataAccessor<Boolean> partFor(ItemStack stack) {
		if (stack.is(ModItems.TRUCK_BODY.get())) {
			return HAS_BODY;
		}
		// Ходовая часть ставится на дно в любой момент, под готовый кузов тоже.
		if (stack.is(ModItems.TRUCK_CHASSIS.get())) {
			return HAS_CHASSIS;
		}
		// Закрытый капот не пускает двигатель: такой клик по капоту сначала откроет его.
		if (stack.is(ModItems.TRUCK_ENGINE.get()) && (!hasHood() || isHoodOpen())) {
			return HAS_ENGINE;
		}
		if (hasBody() && stack.is(ModItems.TRUCK_BOOM.get())) {
			return HAS_BOOM;
		}
		return hasBody() && stack.is(ModItems.TRUCK_HOOD.get()) ? HAS_HOOD : null;
	}

	/** Удары снимают стрелу, капот, двигатель, кузов, колёса по одному, ходовую часть, потом дно. В творческом режиме хватает одного удара, и ничего не выпадает. */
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
				entityData.set(HAS_BOOM, false);
				drop(drop, ModItems.TRUCK_BOOM.get());
			} else if (hasHood()) {
				entityData.set(HAS_HOOD, false);
				entityData.set(HOOD_OPEN, false);
				drop(drop, ModItems.TRUCK_HOOD.get());
			} else if (hasEngine()) {
				entityData.set(HAS_ENGINE, false);
				drop(drop, ModItems.TRUCK_ENGINE.get());
			} else if (hasBody()) {
				entityData.set(HAS_BODY, false);
				drop(drop, ModItems.TRUCK_BODY.get());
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
		super.tick();
		damage = Math.max(0, damage - 0.1F);
		if (level().isClientSide) {
			liftSwing.tick(isRaised(), tickCount <= 1);
			hoodSwing.tick(isHoodOpen(), tickCount <= 1);
			if (moveSteps > 0) {
				setPos(position().add(moveTarget.subtract(position()).scale(1.0 / moveSteps)));
				moveSteps--;
			}
			return;
		}
		// Ездить он пока не умеет, только падает, если под ним пропала земля.
		setDeltaMovement(0, getDeltaMovement().y - 0.04, 0);
		move(MoverType.SELF, getDeltaMovement());
		if (onGround()) {
			setDeltaMovement(Vec3.ZERO);
		}
	}

	@Override
	public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps, boolean teleport) {
		setYRot(yRot);
		moveTarget = new Vec3(x, y, z);
		moveSteps = 3;
	}

	/** Собственные части не мешают падать. */
	@Override
	public boolean canCollideWith(Entity entity) {
		return !(entity instanceof TowTruckPart part && part.getParent() == this) && super.canCollideWith(entity);
	}

	@Override
	protected MovementEmission getMovementEmission() {
		return MovementEmission.NONE;
	}

	/** Трубы, маячки и стрела выше рамки. */
	@Override
	public AABB getBoundingBoxForCulling() {
		return getBoundingBox().inflate(0.2).expandTowards(0, 2, 0);
	}

	@Override
	public ItemStack getPickResult() {
		return new ItemStack(ModItems.TRUCK_BOTTOM.get());
	}

	@Override
	protected void readAdditionalSaveData(CompoundTag tag) {
		entityData.set(HAS_BODY, tag.getBoolean("Body"));
		entityData.set(HAS_CHASSIS, tag.getBoolean("Chassis"));
		entityData.set(WHEELS, tag.getInt("Wheels") & ALL_WHEELS);
		entityData.set(HAS_BOOM, tag.getBoolean("Boom"));
		entityData.set(HAS_HOOD, tag.getBoolean("Hood"));
		entityData.set(HOOD_OPEN, tag.getBoolean("HoodOpen"));
		entityData.set(HAS_ENGINE, tag.getBoolean("Engine"));
	}

	@Override
	protected void addAdditionalSaveData(CompoundTag tag) {
		tag.putBoolean("Body", hasBody());
		tag.putBoolean("Chassis", hasChassis());
		tag.putInt("Wheels", entityData.get(WHEELS));
		tag.putBoolean("Boom", hasBoom());
		tag.putBoolean("Hood", hasHood());
		tag.putBoolean("HoodOpen", isHoodOpen());
		tag.putBoolean("Engine", hasEngine());
	}
}
