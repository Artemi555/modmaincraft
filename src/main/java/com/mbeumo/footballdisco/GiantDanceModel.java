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
 * from the server, so every player sees the giant in the same pose.</p>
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
        float a = t * 0.35F; // speed of the dance
        float swing = Mth.sin(a * 1.6F);
        float swing2 = Mth.cos(a * 1.6F);

        // Arms: pumping up and down alternately, like an enthusiastic stadium dance.
        this.rightArm.xRot = -2.2F + swing * 1.4F;
        this.rightArm.zRot = 0.25F * swing2;
        this.leftArm.xRot = -2.2F - swing * 1.4F;
        this.leftArm.zRot = -0.25F * swing2;

        // Body: twisting and bobbing.
        this.body.yRot = swing * 0.45F;
        this.body.xRot = 0.12F * swing2;

        // Head: bobbing to the beat.
        this.head.yRot = swing * 0.5F;
        this.head.xRot = -0.25F + swing2 * 0.2F;

        // Legs: knees lifting left and right.
        this.rightLeg.xRot = swing * 0.8F;
        this.leftLeg.xRot = -swing * 0.8F;
        this.rightLeg.zRot = 0.15F * swing;
        this.leftLeg.zRot = -0.15F * swing;
    }
}
