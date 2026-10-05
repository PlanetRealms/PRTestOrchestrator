package com.planetrealms.testorchestrator.tests;

import com.planetrealms.bots.MinecraftBot;
import com.planetrealms.protocol.server.ProtocolServerType;
import com.planetrealms.testevents.proxy.ProxyServer;
import com.planetrealms.testorchestrator.orchestrator.TestContext;
import com.planetrealms.testorchestrator.test.TestExecution;
import com.planetrealms.testorchestrator.test.TestRequirements;
import com.planetrealms.testorchestrator.test.TestResult;
import org.jetbrains.annotations.NotNull;

import java.time.Duration;
import java.util.List;

public class RegisterTest implements TestExecution {

    @Override
    public @NotNull TestRequirements getRequirements(@NotNull TestContext testContext) {
        return TestRequirements.builder()
                .requiredBots(1)
                .build();
    }

    @Override
    public @NotNull TestResult run(@NotNull TestContext testContext, @NotNull List<@NotNull MinecraftBot> connectedBots) {
        for (final MinecraftBot bot : connectedBots) {
            final var isAuthFuture = testContext.proxyProbeClient().awaitPlayerServer(
                    bot.getUsername(),
                    proxyServer -> proxyServer.serverType() == ProtocolServerType.AUTH,
                    Duration.ofSeconds(10)
            );

            final ProxyServer authServer = testContext.proxyProbeClient().findPlayerServer(bot.getUsername()).join();

            if (!isAuthFuture.join()) {
                return TestResult.failure(
                        "Bot is not on the expected AUTH server. Current server: " + (authServer != null ? authServer.serverId() : "null")
                );
            }

            final var isOnDifferentServerFuture = testContext.proxyProbeClient().awaitPlayerServer(
                    bot.getUsername(),
                    proxyServer -> proxyServer.serverType() != ProtocolServerType.AUTH,
                    Duration.ofSeconds(10)
            );
            bot.sendCommand("register 17Oe0SY7Gkid 17Oe0SY7Gkid");

            final boolean isOnDifferentServer = isOnDifferentServerFuture.join();
            final ProxyServer newServer = testContext.proxyProbeClient().findPlayerServer(bot.getUsername()).join();

            if (!isOnDifferentServer) {
                return TestResult.failure(
                        "Bot did not move to a different server after registration. Previous server: " + (authServer != null ? authServer.serverId() : "null") + ", Current server: " + (newServer != null ? newServer.serverId() : "null")
                );
            }
        }

        return TestResult.success(
                "Bots successfully registered and moved to a different server after registration."
        );
    }
}