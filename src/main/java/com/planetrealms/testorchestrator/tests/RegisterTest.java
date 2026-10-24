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
    public void onBotConnected(@NotNull TestContext testContext, @NotNull MinecraftBot bot) {
        final var isAuthFuture = testContext.proxyProbeClient().awaitPlayerServer(
                bot.getUsername(),
                proxyServer -> proxyServer.serverType() == ProtocolServerType.AUTH,
                Duration.ofSeconds(10)
        );

        if (!isAuthFuture.join()) {
            final ProxyServer currentServer = testContext.proxyProbeClient()
                    .findPlayerServer(bot.getUsername())
                    .join();
            throw new IllegalStateException(
                    "Bot is not on the expected AUTH server. Current server: "
                            + (currentServer != null ? currentServer.serverId() : "null")
            );
        }

        final var isOnDifferentServerFuture = testContext.proxyProbeClient().awaitPlayerServer(
                bot.getUsername(),
                proxyServer -> proxyServer.serverType() != ProtocolServerType.AUTH,
                Duration.ofSeconds(10)
        );
        bot.sendCommand("register 17Oe0SY7Gkid 17Oe0SY7Gkid");

        if (!isOnDifferentServerFuture.join()) {
            final ProxyServer currentServer = testContext.proxyProbeClient()
                    .findPlayerServer(bot.getUsername())
                    .join();
            throw new IllegalStateException(
                    "Bot did not leave the AUTH server after registration. Current server: "
                            + (currentServer != null ? currentServer.serverId() : "null")
            );
        }
    }

    @Override
    public @NotNull TestResult run(@NotNull TestContext testContext, @NotNull List<@NotNull MinecraftBot> connectedBots) {
        for (final MinecraftBot bot : connectedBots) {
            final ProxyServer currentServer = testContext.proxyProbeClient()
                    .findPlayerServer(bot.getUsername())
                    .join();

            if (currentServer == null || currentServer.serverType() == ProtocolServerType.AUTH) {
                return TestResult.failure(
                        "Bot " + bot.getUsername() + " is still on AUTH or disconnected after registration. Current server: "
                                + (currentServer != null ? currentServer.serverId() : "null")
                );
            }
        }

        return TestResult.success(
                "Bots successfully registered and moved to a different server after registration."
        );
    }
}
