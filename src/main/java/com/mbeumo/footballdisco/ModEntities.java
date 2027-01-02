package com.mbeumo.footballdisco;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraftforge.eventbus.api.bus.BusGroup;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * Registry holder for the giant Brian Mbeumo entity type.
 *
 * <p>All entity-related registrations live in one place so that the rest of the mod
 * (the disco manager, the client renderer) can simply reference {@link #GIANT_MBEUMO}.</p>
 */
public final class ModEntities {
    /** Entity registry id: {@code footballdisco:giant_mbeumo}. */
    public static final String GIANT_ID = "giant_mbeumo";

    /** Registry key used to build the {@link EntityType}. */
    public static final ResourceKey<EntityType<?>> GIANT_KEY =
            ResourceKey.create(Registries.ENTITY_TYPE, Identifier.fromNamespaceAndPath(FootballDiscoMod.MODID, GIANT_ID));

    public static final DeferredRegister<EntityType<?>> ENTITY_TYPES =
            DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, FootballDiscoMod.MODID);

    /**
     * The giant dancer. Vanilla {@code LivingEntity#getDimensions(Pose)} multiplies the
     * base box by the {@code scale} attribute (see {@link #createAttributes()}), so the
     * 0.6 x 1.8 hitbox below grows into a ~4.5 x 14.4 block colossus.
     */
    public static final RegistryObject<EntityType<GiantMbeumo>> GIANT_MBEUMO = ENTITY_TYPES.register(GIANT_ID,
            () -> EntityType.Builder.of(GiantMbeumo::new, MobCategory.CREATURE)
                    .sized(0.6F, 1.8F)
                    .eyeHeight(1.62F)
                    .clientTrackingRange(16)
                    .updateInterval(1)
                    .fireImmune()
                    .noLootTable()
                    .canSpawnFarFromPlayer()
                    .build(GIANT_KEY));

    private ModEntities() {
    }

    /** Registers the deferred entity types. Call once from the mod constructor. */
    public static void register(BusGroup modBus) {
        ENTITY_TYPES.register(modBus);
    }

    /**
     * Attribute supplier for the giant. Invoked by Forge's
     * {@code EntityAttributeCreationEvent} exactly once per entity type.
     */
    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 1024.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.0D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0D)
                .add(Attributes.ATTACK_DAMAGE, 0.0D)
                .add(Attributes.FOLLOW_RANGE, 64.0D)
                .add(Attributes.SCALE, 8.0D);
    }
}
