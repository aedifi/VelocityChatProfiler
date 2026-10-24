package aedifi.chatprofiler.platform;

import aedifi.chatprofiler.config.APConfig;
import com.velocitypowered.api.proxy.ProxyServer;
import net.kyori.adventure.text.Component;

import java.util.Optional;
import java.util.UUID;

public final class VelocityPlatform extends Platform {

    private final ProxyServer server;

    public VelocityPlatform(ProxyServer server, APConfig config) {
        super(config);
        this.server = server;
    }

    @Override
    public Optional<String> getPlayerName(UUID playerUUID) {
        return server.getPlayer(playerUUID).map(player -> player.getUsername());
    }

    @Override
    public void sendSystemMessage(UUID playerUUID, Component message) {
        server.getPlayer(playerUUID).ifPresent(player -> player.sendMessage(message));
    }
}
