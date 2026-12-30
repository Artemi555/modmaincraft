package com.mbeumo.footballdisco;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.network.CustomPayloadEvent;
import net.minecraftforge.network.ChannelBuilder;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.SimpleChannel;
import net.minecraftforge.network.Channel.VersionTest;

/**
 * Tiny networking channel: the client asks the server to start the irreversible event
 * (after the player confirmed the warning screen).
 */
public final class DiscoNetwork {
    private DiscoNetwork() {
    }

    public record StartRequest(boolean confirmed) {
        public static final StreamCodec<RegistryFriendlyByteBuf, StartRequest> STREAM_CODEC =
                StreamCodec.ofMember(StartRequest::encode, StartRequest::decode);

        public static void encode(StartRequest msg, RegistryFriendlyByteBuf buf) {
            buf.writeBoolean(msg.confirmed);
        }

        public static StartRequest decode(RegistryFriendlyByteBuf buf) {
            return new StartRequest(buf.readBoolean());
        }

        public static void onMessage(StartRequest msg, CustomPayloadEvent.Context ctx) {
            ServerPlayer sender = ctx.getSender();
            if (sender == null || !msg.confirmed()) {
                return;
            }
            DiscoManager.requestStart(sender);
        }
    }

    private static final Identifier CHANNEL_NAME = Identifier.fromNamespaceAndPath(FootballDiscoMod.MODID, "main");
    private static final int PROTOCOL_VERSION = 1;

    public static final SimpleChannel CHANNEL = ChannelBuilder
            .named(CHANNEL_NAME)
            .clientAcceptedVersions(VersionTest.exact(PROTOCOL_VERSION))
            .serverAcceptedVersions(VersionTest.exact(PROTOCOL_VERSION))
            .networkProtocolVersion(PROTOCOL_VERSION)
            .simpleChannel()
                .play()
                    .serverbound()
                        .addMain(StartRequest.class, StartRequest.STREAM_CODEC, StartRequest::onMessage)
            .build();

    public static void register() {
        // Channel is registered eagerly when the class is loaded (see FootballDiscoMod).
    }

    public static void sendStartRequest(boolean confirmed) {
        CHANNEL.send(new StartRequest(confirmed), PacketDistributor.SERVER.noArg());
    }
}
