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
import java.util.concurrent.CompletableFuture;

public class RegisterTest implements TestExecution {

    private static final Duration AUTH_TIMEOUT = Duration.ofSeconds(10);
    private static final String TEST_PASSWORD = "17Oe0SY7Gkid";

    @Override
    public @NotNull TestRequirements getRequirements(@NotNull TestContext testContext) {
        return TestRequirements.builder()
                .requiredBots(1)
                .build();
    }

    @Override
    public @NotNull CompletableFuture<Void> onBotConnected(
            @NotNull TestContext testContext,
            @NotNull MinecraftBot bot
    ) {
        final String username = bot.getUsername();

        return testContext.proxyProbeClient()
                .awaitPlayerServer(
                        username,
                        server -> server.serverType() == ProtocolServerType.AUTH,
                        AUTH_TIMEOUT
                )
                .thenCompose(isOnAuth -> {
                    if (!isOnAuth) {
                        return CompletableFuture.failedFuture(
                                new IllegalStateException("Bot '" + username + "' did not reach AUTH before registration.")
                        );
                    }

                    // Start observing the transition before sending /register.
                    final CompletableFuture<Boolean> leftAuth = testContext.proxyProbeClient()
                            .awaitPlayerServer(
                                    username,
                                    server -> server.serverType() != ProtocolServerType.AUTH,
                                    AUTH_TIMEOUT
                            );

                    bot.sendCommand("register " + TEST_PASSWORD + " " + TEST_PASSWORD);

                    return leftAuth.thenCompose(moved -> {
                        if (moved)
                            return CompletableFuture.completedFuture(null);

                        return testContext.proxyProbeClient()
                                .findPlayerServer(username)
                                .thenCompose(server -> CompletableFuture.<Void>failedFuture(
                                        new IllegalStateException(
                                                "Bot '" + username + "' did not leave AUTH after registration. Current server: "
                                                        + (server != null ? server.serverId() : "null")
                                        )
                                ));
                    });
                });
    }

    @Override
    public @NotNull TestResult run(@NotNull TestContext testContext, @NotNull List<@NotNull MinecraftBot> connectedBots) {
        for (final MinecraftBot bot : connectedBots) {
            final ProxyServer server = testContext.proxyProbeClient()
                    .findPlayerServer(bot.getUsername())
                    .join();

            if (server == null || server.serverType() == ProtocolServerType.AUTH) {
                return TestResult.failure(
                        "Bot '" + bot.getUsername() + "' was not authenticated. Current server: "
                                + (server != null ? server.serverId() : "null")
                );
            }
        }

        return TestResult.success(
                "Bots successfully registered and moved to a different server after registration."
        );
    }
}
