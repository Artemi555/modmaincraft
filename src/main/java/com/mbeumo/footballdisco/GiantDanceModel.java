package com.mbeumo.footballdisco;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.util.Mth;

/**
 * Model of the giant Brian Mbeumo: a standard 64x64 humanoid model whose pose is
 * overwritten every frame with an energetic, looping dance animation.
 *
 * <p>The dance is driven by {@link GiantRenderState#danceTick}, which is synced
 * from the server, so every player sees the giant in the same pose. On top of the
 * limb motion the whole model bobs up and down and the giant keeps turning on the
 * spot (see {@link GiantMbeumo#tick()}), which makes the show read as a real
 * dance rather than a static pose.</p>
 */
public class GiantDanceModel extends HumanoidModel<GiantRenderState> {
    public GiantDanceModel(ModelPart root) {
        super(root);
    }

    /** Builds the vanilla-style 64x64 humanoid mesh (head + hat, body, arms, legs). */
    public static MeshDefinition createBodyMesh() {
        return HumanoidModel.createMesh(CubeDeformation.NONE, 0.0F);
    }

    @Override
    public void setupAnim(GiantRenderState state) {
        // Make sure every part starts from its rest pose.
        this.resetPose();

        if (!state.dancing) {
            return;
        }

        float t = (float) state.danceTick;
        // Beat: ~2.4 beats per second, so the dance is fast and energetic.
        float a = t * 0.45F;
        float swing = Mth.sin(a * 1.6F);
        float swing2 = Mth.cos(a * 1.6F);
        float swing3 = Mth.sin(a * 3.2F);
        float bounce = Mth.abs(Mth.sin(a * 1.6F));

        // Whole-body bounce: the giant jumps up and down with every beat.
        this.root().y = -bounce * 2.0F;

        // Arms: pumping up and down alternately above the head, like a stadium dance.
        this.rightArm.xRot = -2.4F + swing * 1.6F;
        this.rightArm.zRot = 0.35F * swing2;
        this.rightArm.yRot = 0.20F * swing;
        this.leftArm.xRot = -2.4F - swing * 1.6F;
        this.leftArm.zRot = -0.35F * swing2;
        this.leftArm.yRot = -0.20F * swing;

        // Body: twisting and bobbing.
        this.body.yRot = swing * 0.55F;
        this.body.xRot = 0.18F * swing2;

        // Head: bobbing to the beat, looking around.
        this.head.yRot = swing * 0.6F;
        this.head.xRot = -0.30F + swing2 * 0.25F;
        this.head.zRot = 0.12F * swing3;

        // Legs: knees lifting left and right, with a little sideways kick.
        this.rightLeg.xRot = swing * 0.95F;
        this.leftLeg.xRot = -swing * 0.95F;
        this.rightLeg.zRot = 0.20F * swing;
        this.leftLeg.zRot = -0.20F * swing;
    }
}
