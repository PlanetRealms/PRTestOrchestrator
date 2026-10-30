package com.planetrealms.testorchestrator.tests;

import com.planetrealms.bots.MinecraftBot;
import com.planetrealms.protocol.server.ProtocolServerType;
import com.planetrealms.testevents.proxy.ProxyServer;
import com.planetrealms.testorchestrator.config.RuntimeConfig;
import com.planetrealms.testorchestrator.orchestrator.TestContext;
import com.planetrealms.testorchestrator.test.TestResult;
import org.jetbrains.annotations.NotNull;

import java.time.Duration;
import java.util.List;

public class QueueReconnectWhenFullTest extends QueueHoldsPlayersTest {

    @Override
    public @NotNull TestResult run(
            @NotNull TestContext testContext,
            @NotNull List<@NotNull MinecraftBot> connectedBots
    ) {
        final var superResult = super.run(testContext, connectedBots);
        if (!superResult.success()) {
            return superResult;
        }

        if (queueBots.isEmpty() || lobbyBots.isEmpty()) {
            return TestResult.failure(
                    "Insufficient bots to test reconnect when full. Expected at least 1 queue bot and 1 lobby bot, but found queue="
                            + queueBots.size()
                            + ", lobby="
                            + lobbyBots.size()
            );
        }

        final MinecraftBot targetBot = queueBots.get(0);
        final String username = targetBot.getUsername();

        // Disconnect the queued bot
        targetBot.disconnect("Disconnecting queued bot to test reconnect when full").join();

        // Instantiate a new bot with the same username to simulate reconnecting
        final MinecraftBot reconnectBot = new MinecraftBot(username);
        final RuntimeConfig runtimeConfig = RuntimeConfig.fromEnvironment();

        try {
            reconnectBot.connect(runtimeConfig.proxyHost(), runtimeConfig.proxyPort()).join();

            // Await the reconnecting bot reaching the AUTH server
            final boolean isOnAuth = testContext.proxyProbeClient()
                    .awaitPlayerServer(
                            username,
                            proxyServer -> proxyServer.serverType() == ProtocolServerType.AUTH,
                            Duration.ofSeconds(10)
                    )
                    .join();

            if (!isOnAuth) {
                final ProxyServer authServer = testContext.proxyProbeClient()
                        .findPlayerServer(username)
                        .join();
                return TestResult.failure(
                        "Reconnecting bot '"
                                + username
                                + "' was not on expected AUTH server before login. Current server: "
                                + (authServer != null ? authServer.serverId() + " (" + authServer.serverType() + ")" : "null")
                );
            }

            // Set up listener for transition to QUEUE server after login command
            final var isOnQueueFuture = testContext.proxyProbeClient()
                    .awaitPlayerServer(
                            username,
                            proxyServer -> proxyServer.serverType() == ProtocolServerType.QUEUE,
                            Duration.ofSeconds(10)
                    );

            // Execute login command for existing registered user
            reconnectBot.sendCommand("login 17Oe0SY7Gkid");

            final boolean isOnQueue = isOnQueueFuture.join();
            final ProxyServer newServer = testContext.proxyProbeClient()
                    .findPlayerServer(username)
                    .join();

            if (!isOnQueue) {
                return TestResult.failure(
                        "Reconnecting registered bot '"
                                + username
                                + "' failed to transition to QUEUE server when lobby is full. Current server: "
                                + (newServer != null ? newServer.serverId() + " (" + newServer.serverType() + ")" : "null")
                );
            }

            final int totalLobbyCapacity = getTotalLobbyCapacity(testContext);

            return TestResult.success(
                    "Bot '"
                            + username
                            + "' successfully reconnected, logged in via /login, and was correctly re-queued on QUEUE server ("
                            + newServer.serverId()
                            + ") because all "
                            + totalLobbyCapacity
                            + " lobby slots were occupied."
            );
        } catch (Exception exception) {
            return TestResult.failure(
                    "Error during bot reconnection when full for '"
                            + username
                            + "': "
                            + exception.getMessage()
            );
        } finally {
            reconnectBot.disconnect("Reconnect test completed").join();
        }
    }
}
