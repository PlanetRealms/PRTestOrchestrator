package gg.mylittleplanet.testorchestrator.config;

import org.jetbrains.annotations.NotNull;

import java.util.List;

public record AppConfig(@NotNull TopologyConfig topology) {

    public record TopologyConfig(@NotNull String proxyHost, int proxyPort, @NotNull List<@NotNull String> servers) {
    }
}