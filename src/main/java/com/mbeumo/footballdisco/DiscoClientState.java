package com.mbeumo.footballdisco;

/**
 * Plain, side-agnostic holder for the "disco is active" flag on the client.
 *
 * <p>Deliberately free of any client-only Minecraft types so that it can be safely
 * referenced from the network handler (which is loaded on dedicated servers too).</p>
 */
public final class DiscoClientState {
    private static volatile boolean active = false;

    private DiscoClientState() {
    }

    public static boolean isActive() {
        return active;
    }

    public static void setActive(boolean value) {
        active = value;
    }
}
