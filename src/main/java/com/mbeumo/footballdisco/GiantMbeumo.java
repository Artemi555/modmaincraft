package com.mbeumo.footballdisco;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * The star of the show: a giant, immortal Brian Mbeumo in a Manchester United shirt
 * that appears when the Mbeumo block is clicked with an empty hand.
 *
 * <p>Server side this entity is a harmless invulnerable mob that never despawns.
 * The energetic dance animation lives in the client renderer and is driven by the
 * synced {@link #getDanceTick()} counter.</p>
 */
public class GiantMbeumo extends Monster {
    /** Synced: current animation tick of the giant dancer. */
    private static final EntityDataAccessor<Integer> DATA_DANCE_TICK =
            SynchedEntityData.defineId(GiantMbeumo.class, EntityDataSerializers.INT);
    /** Synced: 1 while the giant is dancing, 0 when it should stand still. */
    private static final EntityDataAccessor<Byte> DATA_DANCING =
            SynchedEntityData.defineId(GiantMbeumo.class, EntityDataSerializers.BYTE);

    private int danceTicker = 0;
    /** How fast the giant turns on the spot while dancing (degrees per tick). */
    private static final float DANCE_SPIN_DEGREES_PER_TICK = 1.5F;

    public GiantMbeumo(EntityType<? extends GiantMbeumo> type, Level level) {
        super(type, level);
        this.setNoGravity(true);
        this.setInvulnerable(true);
        this.setPersistenceRequired();
        this.noPhysics = true;
        this.setNoAi(true);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_DANCE_TICK, 0);
        builder.define(DATA_DANCING, (byte) 1);
    }

    public int getDanceTick() {
        return this.entityData.get(DATA_DANCE_TICK);
    }

    public boolean isDancing() {
        return this.entityData.get(DATA_DANCING) != 0;
    }

    public void setDancing(boolean dancing) {
        this.entityData.set(DATA_DANCING, (byte) (dancing ? 1 : 0));
    }

    @Override
    public void tick() {
        super.tick();
        if (!this.level().isClientSide()) {
            if (this.isDancing()) {
                this.danceTicker++;
                if ((this.danceTicker & 1) == 0) {
                    this.entityData.set(DATA_DANCE_TICK, this.danceTicker);
                }
                // The giant slowly spins on the spot like a stage performer, so the whole
                // dance is visible from every side and the show never looks frozen.
                this.setYRot(this.getYRot() + DANCE_SPIN_DEGREES_PER_TICK);
                this.yBodyRot = this.getYRot();
                this.yHeadRot = this.getYRot();
            }
            // Keep the giant anchored: it never falls and never walks away.
            this.setDeltaMovement(0.0, 0.0, 0.0);
        }
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    protected boolean canRide(net.minecraft.world.entity.Entity vehicle) {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    @Override
    public boolean requiresCustomPersistence() {
        return true;
    }

    @Override
    public void checkDespawn() {
        // Never despawn: the giant stays as long as the event is active.
    }

    @Override
    public boolean hurtServer(net.minecraft.server.level.ServerLevel level, DamageSource source, float damage) {
        return false;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.WARDEN_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.WARDEN_DEATH;
    }

    @Override
    public HumanoidArm getMainArm() {
        return HumanoidArm.RIGHT;
    }

    @Override
    public boolean causeFallDamage(double fallDistance, float multiplier, DamageSource source) {
        return false;
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putBoolean("Dancing", this.isDancing());
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        this.setDancing(input.getBooleanOr("Dancing", true));
    }
}
