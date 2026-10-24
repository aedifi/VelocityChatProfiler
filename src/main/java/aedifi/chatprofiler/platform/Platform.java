package aedifi.chatprofiler.platform;

import aedifi.chatprofiler.config.APConfig;
import net.kyori.adventure.text.Component;

import java.util.Optional;
import java.util.UUID;

public abstract class Platform {

    private final APConfig config;

    protected Platform(APConfig config) {
        this.config = config;
    }

    public APConfig getConfig() {
        return config;
    }

    public abstract Optional<String> getPlayerName(UUID playerUUID);

    public abstract void sendSystemMessage(UUID playerUUID, Component message);
}
