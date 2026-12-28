package com.zurrtum.create.infrastructure.player;

import io.netty.channel.ChannelFutureListener;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

public final class FakePlayerNetworkHandler extends ServerGamePacketListenerImpl {
    private static final Connection FAKE_CONNECTION = new FakeClientConnection();

    public FakePlayerNetworkHandler(MinecraftServer server, ServerPlayer player) {
        super(server, FAKE_CONNECTION, player, CommonListenerCookie.createInitial(player.getGameProfile(), false));
    }

    @Override
    public void send(Packet<?> packet, @Nullable ChannelFutureListener callbacks) {
    }

    /**
     * Nobody listens. NeoForge asks before it sends a payload, for instance when a mod reads data it keeps
     * on players, and looks for the answer on the channel of the connection: there is none here, and a
     * deployer which breaks a block would take the server down.
     */
    @Override
    public boolean hasChannel(Identifier payloadId) {
        return false;
    }

    private static final class FakeClientConnection extends Connection {
        private FakeClientConnection() {
            super(PacketFlow.CLIENTBOUND);
        }
    }
}
