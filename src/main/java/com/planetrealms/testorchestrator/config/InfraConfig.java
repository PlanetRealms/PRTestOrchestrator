package com.planetrealms.testorchestrator.config;

import com.planetrealms.protocol.server.ProtocolServerType;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.Map;

public record InfraConfig(
        @Nullable Map<String, ServerConfig> servers
) {

    public record ServerConfig(
            int instances
    ) {
    }

    public int getInstanceCount(@NotNull ProtocolServerType serverType) {
        return getInstanceCount(serverType.name());
    }

    public int getInstanceCount(@NotNull String serverType) {
        if (servers == null) {
            return 1;
        }

        final ServerConfig serverConfig = servers.get(serverType.toLowerCase());
        if (serverConfig == null || serverConfig.instances() <= 0) {
            return 1;
        }

        return serverConfig.instances();
    }
}
