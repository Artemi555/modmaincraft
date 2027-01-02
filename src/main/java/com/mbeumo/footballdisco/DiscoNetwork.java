package com.mbeumo.footballdisco;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.network.CustomPayloadEvent;
import net.minecraftforge.network.ChannelBuilder;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.SimpleChannel;

/**
 * Server -&gt; client notification that the hellish disco is (or is not) active.
 *
 * <p>The client needs this flag to blacken the sky and the fog
 * ({@code ViewportEvent.ComputeFogColor} / {@code RenderFog}). The flag is
 * pushed when the event starts and re-sent to every player that logs in.</p>
 */
public final class DiscoNetwork {
    private DiscoNetwork() {
    }

    /** Payload: {@code active == true} while the irreversible event runs. */
    public record DiscoState(boolean active) {
        public static final StreamCodec<RegistryFriendlyByteBuf, DiscoState> STREAM_CODEC =
                StreamCodec.ofMember(DiscoState::encode, DiscoState::decode);

        public static void encode(DiscoState msg, RegistryFriendlyByteBuf buf) {
            buf.writeBoolean(msg.active);
        }

        public static DiscoState decode(RegistryFriendlyByteBuf buf) {
            return new DiscoState(buf.readBoolean());
        }

        public static void onMessage(DiscoState msg, CustomPayloadEvent.Context ctx) {
            // Runs on the client main thread (addMain).
            DiscoClientState.setActive(msg.active());
        }
    }

    private static final Identifier CHANNEL_NAME = Identifier.fromNamespaceAndPath(FootballDiscoMod.MODID, "main");
    private static final int PROTOCOL_VERSION = 1;

    public static final SimpleChannel CHANNEL = ChannelBuilder
            .named(CHANNEL_NAME)
            .networkProtocolVersion(PROTOCOL_VERSION)
            .optional()
            .simpleChannel()
                .play()
                    .clientbound()
                        .addMain(DiscoState.class, DiscoState.STREAM_CODEC, DiscoState::onMessage)
            .build();

    /** Touching this method forces class loading and therefore channel registration. */
    public static void register() {
    }

    public static void sendTo(ServerPlayer player, boolean active) {
        CHANNEL.send(new DiscoState(active), PacketDistributor.PLAYER.with(player));
    }

    public static void broadcast(boolean active) {
        CHANNEL.send(new DiscoState(active), PacketDistributor.ALL.noArg());
    }
}
