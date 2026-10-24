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

public class RegisterReconnectTest extends RegisterTest {

    @Override
    public @NotNull TestResult run(
            @NotNull TestContext testContext,
            @NotNull List<@NotNull MinecraftBot> connectedBots
    ) {
        final var registerResult = super.run(testContext, connectedBots);
        if (!registerResult.success()) {
            return registerResult;
        }

        if (connectedBots.isEmpty()) {
            return TestResult.failure("No connected bots provided to test reconnection.");
        }

        final MinecraftBot originalBot = connectedBots.get(0);
        final String username = originalBot.getUsername();

        // Disconnect the initial bot after registration
        originalBot.disconnect("Disconnecting to test reconnect").join();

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

            final ProxyServer authServer = testContext.proxyProbeClient()
                    .findPlayerServer(username)
                    .join();

            if (!isOnAuth) {
                return TestResult.failure(
                        "Reconnecting bot '"
                                + username
                                + "' was not on expected AUTH server before login. Current server: "
                                + (authServer != null ? authServer.serverId() + " (" + authServer.serverType() + ")" : "null")
                );
            }

            // Set up listener for transition off AUTH after login command
            final var isOnLobbyFuture = testContext.proxyProbeClient()
                    .awaitPlayerServer(
                            username,
                            proxyServer -> proxyServer.serverType() == ProtocolServerType.LOBBY,
                            Duration.ofSeconds(10)
                    );

            // Execute login command for existing registered user
            reconnectBot.sendCommand("login 17Oe0SY7Gkid");

            final boolean isOnLobby = isOnLobbyFuture.join();
            final ProxyServer newServer = testContext.proxyProbeClient()
                    .findPlayerServer(username)
                    .join();

            if (!isOnLobby) {
                return TestResult.failure(
                        "Reconnecting registered bot '"
                                + username
                                + "' failed to transition to LOBBY server after login. Current server: "
                                + (newServer != null ? newServer.serverId() + " (" + newServer.serverType() + ")" : "null")
                );
            }

            return TestResult.success(
                    "Bot '"
                            + username
                            + "' successfully reconnected, logged in via /login, and moved to LOBBY server ("
                            + newServer.serverId()
                            + ")."
            );
        } catch (Exception exception) {
            return TestResult.failure(
                    "Error during bot reconnection for '"
                            + username
                            + "': "
                            + exception.getMessage()
            );
        } finally {
            reconnectBot.disconnect("Reconnect test completed").join();
        }
    }
}
