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

            // Await the reconnecting bot reaching a LOBBY server
            final boolean reachedTargetServer = testContext.proxyProbeClient()
                    .awaitPlayerServer(
                            username,
                            proxyServer -> proxyServer.serverType() == ProtocolServerType.LOBBY,
                            Duration.ofSeconds(10)
                    )
                    .join();

            final ProxyServer currentServer = testContext.proxyProbeClient()
                    .findPlayerServer(username)
                    .join();

            if (!reachedTargetServer) {
                if (currentServer != null && currentServer.serverType() == ProtocolServerType.AUTH) {
                    return TestResult.failure(
                            "Reconnecting registered bot '"
                                    + username
                                    + "' was incorrectly routed back to AUTH server instead of LOBBY."
                    );
                }
                return TestResult.failure(
                        "Reconnecting registered bot '"
                                + username
                                + "' failed to reach LOBBY server. Current server: "
                                + (currentServer != null
                                ? currentServer.serverId() + " (" + currentServer.serverType() + ")"
                                : "null")
                );
            }

            return TestResult.success(
                    "Bot '"
                            + username
                            + "' successfully reconnected after registration and was routed directly to LOBBY server ("
                            + currentServer.serverId()
                            + ") bypassing AUTH."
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
