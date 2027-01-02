package com.mbeumo.footballdisco;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.resources.Identifier;

/**
 * Renders the giant Brian Mbeumo with an energetic dance animation.
 *
 * <p>The model is the classic 64x64 humanoid player model, skinned with a hand-made
 * 64x64 skin showing a Manchester United shirt. The dance itself lives in
 * {@link GiantDanceModel#setupAnim(GiantRenderState)} and is driven by the synced dance tick.</p>
 *
 * <p>Size: the visual scale comes from the entity's {@code scale} attribute (8.0), which the
 * vanilla {@code LivingEntityRenderer} applies to the pose stack automatically.</p>
 */
public class GiantMbeumoRenderer
        extends HumanoidMobRenderer<GiantMbeumo, GiantRenderState, GiantDanceModel> {
    public static final Identifier SKIN = Identifier.fromNamespaceAndPath(
            FootballDiscoMod.MODID, "textures/entity/giant_mbeumo.png");

    public GiantMbeumoRenderer(EntityRendererProvider.Context context) {
        super(context, new GiantDanceModel(context.bakeLayer(FootballdiscoClient.GIANT_LAYER)), 1.2F);
    }

    @Override
    public GiantRenderState createRenderState() {
        return new GiantRenderState();
    }

    @Override
    public void extractRenderState(GiantMbeumo entity, GiantRenderState state, float partialTicks) {
        super.extractRenderState(entity, state, partialTicks);
        state.danceTick = entity.getDanceTick();
        state.dancing = entity.isDancing();
    }

    @Override
    public Identifier getTextureLocation(GiantRenderState state) {
        return SKIN;
    }
}
