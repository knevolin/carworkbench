package com.kirill.carworkbench.entity;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.entity.PartEntity;

/** Кусок эвакуатора: в него упираются и по нему кликают, а решает всё сама машина. Не сохраняется и по сети не отправляется. */
public class TowTruckPart extends PartEntity<TowTruckEntity> {
	/** Стрела – единственная часть, сквозь которую можно пройти: её рамка намного больше её самой. */
	private final boolean boom;

	TowTruckPart(TowTruckEntity truck, boolean boom) {
		super(truck);
		this.boom = boom;
	}

	void place(AABB box) {
		setPosRaw((box.minX + box.maxX) / 2, box.minY, (box.minZ + box.maxZ) / 2);
		setOldPosAndRot();
		setBoundingBox(box);
	}

	@Override
	public InteractionResult interactAt(Player player, Vec3 hit, InteractionHand hand) {
		return getParent().interactAt(player, hit.add(position()).subtract(getParent().position()), hand);
	}

	@Override
	public InteractionResult interact(Player player, InteractionHand hand) {
		return getParent().interact(player, hand);
	}

	@Override
	public boolean hurt(DamageSource source, float amount) {
		return getParent().hurt(source, amount);
	}

	@Override
	public boolean isPickable() {
		return !getParent().isRemoved() && (!boom || getParent().hasBoom());
	}

	@Override
	public boolean canBeCollidedWith() {
		return !boom && !getParent().isRemoved();
	}

	@Override
	public ItemStack getPickResult() {
		return getParent().getPickResult();
	}

	@Override
	public boolean is(Entity entity) {
		return this == entity || getParent() == entity;
	}

	@Override
	public boolean shouldBeSaved() {
		return false;
	}

	@Override
	protected void defineSynchedData() {
	}

	@Override
	protected void readAdditionalSaveData(CompoundTag tag) {
	}

	@Override
	protected void addAdditionalSaveData(CompoundTag tag) {
	}
}
