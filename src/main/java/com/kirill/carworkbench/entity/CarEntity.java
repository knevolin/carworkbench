package com.kirill.carworkbench.entity;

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

/** Машина в мире: дно, на нём оси с валом и кузов, на кузове капот и багажник. Пока не ездит. */
public class CarEntity extends Entity {
	public static final float WIDTH = 2;
	/** Не больше 4: игра ищет сущности не дальше двух блоков от их центра. */
	public static final float LENGTH = 4;
	public static final float BOTTOM_HEIGHT = 0.25F;
	public static final float BODY_HEIGHT = 1.3F;
	/** Столько же урона выдерживает лодка. */
	private static final float STRENGTH = 4;

	/** Сервер сам рассылает это значение всем игрокам рядом. */
	private static final EntityDataAccessor<Boolean> HAS_BODY = SynchedEntityData.defineId(CarEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Boolean> HAS_HOOD = SynchedEntityData.defineId(CarEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Boolean> HAS_TRUNK = SynchedEntityData.defineId(CarEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Boolean> HOOD_OPEN = SynchedEntityData.defineId(CarEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Boolean> TRUNK_OPEN = SynchedEntityData.defineId(CarEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Boolean> HAS_AXLES = SynchedEntityData.defineId(CarEntity.class, EntityDataSerializers.BOOLEAN);

	/** Границы отсеков по длине машины от её центра, перед в сторону плюса. */
	private static final double HOOD_FROM = 0.72, TRUNK_TO = -1.12;
	private static final double LID_HEIGHT = 0.74, OPEN_LID_HEIGHT = 1.75;

	/** Плавное движение крышек. Нужно только для отрисовки, поэтому считается у каждого игрока отдельно. */
	public final Swing hoodSwing = new Swing();
	public final Swing trunkSwing = new Swing();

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

	public boolean isHoodOpen() {
		return entityData.get(HOOD_OPEN);
	}

	public boolean isTrunkOpen() {
		return entityData.get(TRUNK_OPEN);
	}

	@Override
	public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
		super.onSyncedDataUpdated(key);
		if (HAS_BODY.equals(key)) {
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
		return box(hasBody());
	}

	/** Обычная рамка сущности квадратная, а машина длинная, поэтому считаем рамку по направлению. */
	private AABB box(boolean body) {
		boolean alongX = Direction.fromYRot(getYRot()).getAxis() == Direction.Axis.X;
		double x = (alongX ? LENGTH : WIDTH) / 2;
		double z = (alongX ? WIDTH : LENGTH) / 2;
		return new AABB(getX() - x, getY(), getZ() - z, getX() + x, getY() + (body ? BODY_HEIGHT : BOTTOM_HEIGHT), getZ() + z);
	}

	/** Нет ни блоков, ни живых существ, ни другой машины. */
	public boolean hasRoom(boolean body) {
		AABB box = box(body).deflate(1.0E-4);
		return level().noCollision(this, box) && level().getEntities(this, box, entity -> entity instanceof LivingEntity && !entity.isSpectator()).isEmpty();
	}

	/** Игра вызывает этот метод раньше interact и сообщает точку клика. Клик по крышке открывает или закрывает её. */
	@Override
	public InteractionResult interactAt(Player player, Vec3 hit, InteractionHand hand) {
		EntityDataAccessor<Boolean> part = partFor(player.getItemInHand(hand));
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

	/** Рамка машины – один большой ящик, поэтому продолжаем взгляд внутрь неё и смотрим, что на пути первым: капот, багажник или салон. */
	private EntityDataAccessor<Boolean> lidAt(Vec3 eye, Vec3 hit) {
		float yaw = getYRot() * Mth.DEG_TO_RAD;
		Vec3 from = eye.subtract(position()).yRot(yaw);
		Vec3 to = from.add(hit.subtract(eye).normalize().scale(10).yRot(yaw));
		double hood = distance(from, to, HOOD_FROM, LENGTH / 2, isHoodOpen() ? OPEN_LID_HEIGHT : LID_HEIGHT);
		double trunk = distance(from, to, -LENGTH / 2, TRUNK_TO, isTrunkOpen() ? OPEN_LID_HEIGHT : LID_HEIGHT);
		double cabin = distance(from, to, TRUNK_TO, HOOD_FROM, BODY_HEIGHT);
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
		if (hasBody() && stack.is(ModItems.CAR_HOOD.get())) {
			return HAS_HOOD;
		}
		return hasBody() && stack.is(ModItems.CAR_TRUNK.get()) ? HAS_TRUNK : null;
	}

	/** Удары снимают по одной детали: багажник, капот, кузов, оси, потом дно. В творческом режиме хватает одного удара, и ничего не выпадает. */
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
			} else if (hasBody()) {
				setBody(false);
				drop(drop, ModItems.CAR_BODY.get());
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
		entityData.set(HOOD_OPEN, tag.getBoolean("HoodOpen"));
		entityData.set(TRUNK_OPEN, tag.getBoolean("TrunkOpen"));
	}

	@Override
	protected void addAdditionalSaveData(CompoundTag tag) {
		tag.putBoolean("Body", hasBody());
		tag.putBoolean("Hood", hasHood());
		tag.putBoolean("Trunk", hasTrunk());
		tag.putBoolean("Axles", hasAxles());
		tag.putBoolean("HoodOpen", isHoodOpen());
		tag.putBoolean("TrunkOpen", isTrunkOpen());
	}

	/** Положение крышки: 0 закрыта, 1 открыта. Полный ход занимает полсекунды. */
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
