package com.mbeumo.footballdisco;

import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.material.FogType;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.eventbus.api.listener.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Client-only wiring.
 *
 * <p>Two independent jobs:</p>
 * <ul>
 *   <li>{@link EntityRenderersEvent}: bakes and registers the giant Brian Mbeumo model/renderer.</li>
 *   <li>{@code ViewportEvent} listeners: while the hellish disco is running (flag pushed by
 *       {@link DiscoNetwork}) the fog turns pitch black, the horizon fog collapses and the
 *       clouds become invisible, so the sky reads as a solid black void.</li>
 * </ul>
 *
 * <p>The sun, moon and stars are hidden on the server side: the permanent boss bar uses
 * {@code createWorldFog = true}, which makes vanilla skip the entire sky pass
 * ({@code shouldRenderSky = false}).</p>
 */
@Mod.EventBusSubscriber(modid = FootballDiscoMod.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class FootballdiscoClient {
    /** Layer location of the giant's baked model. */
    public static final ModelLayerLocation GIANT_LAYER =
            new ModelLayerLocation(Identifier.fromNamespaceAndPath(FootballDiscoMod.MODID, "giant_mbeumo"), "main");

    private FootballdiscoClient() {
    }

    @SubscribeEvent
    public static void onRegisterLayerDefinitions(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(GIANT_LAYER,
                () -> LayerDefinition.create(GiantDanceModel.createBodyMesh(), 64, 64));
    }

    @SubscribeEvent
    public static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        if (ModEntities.GIANT_MBEUMO.get() != null) {
            event.registerEntityRenderer(ModEntities.GIANT_MBEUMO.get(), GiantMbeumoRenderer::new);
        }
    }

    /** Blacken the fog colour while the disco is active. */
    @SubscribeEvent
    public static void onComputeFogColor(ViewportEvent.ComputeFogColor event) {
        if (!DiscoClientState.isActive()) {
            return;
        }
        event.setRed(0.0F);
        event.setGreen(0.0F);
        event.setBlue(0.0F);
    }

    /**
     * Collapse the fog planes so distance fades to black and the clouds vanish
     * (returning {@code true} cancels the event, which is required for custom planes
     * to be applied by Forge).
     */
    @SubscribeEvent
    public static boolean onRenderFog(ViewportEvent.RenderFog event) {
        if (!DiscoClientState.isActive()) {
            return false;
        }
        if (event.getType() != FogType.ATMOSPHERIC) {
            return false;
        }
        FogData data = event.getData();
        data.environmentalStart = Math.min(data.environmentalStart, 10.0F);
        data.environmentalEnd = Math.min(data.environmentalEnd, 96.0F);
        data.skyEnd = 0.0F;
        data.cloudEnd = 0.0F;
        return true;
    }

    /** Reset the flag when leaving a world so it never leaks into another session. */
    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        DiscoClientState.setActive(false);
    }
}
