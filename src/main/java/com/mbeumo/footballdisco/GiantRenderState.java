package com.mbeumo.footballdisco;

import net.minecraft.client.renderer.entity.state.HumanoidRenderState;

/**
 * Client-side render state for the giant Brian Mbeumo.
 *
 * <p>Extends the vanilla {@link HumanoidRenderState} so that the vanilla humanoid
 * model can be reused unchanged; we only add the fields the dance animation needs.</p>
 */
public class GiantRenderState extends HumanoidRenderState {
    /** Current animation tick of the giant (synced from the server). */
    public int danceTick;
    /** Whether the giant is currently dancing. */
    public boolean dancing = true;
}
