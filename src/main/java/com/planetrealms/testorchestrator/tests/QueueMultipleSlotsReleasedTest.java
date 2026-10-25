package com.planetrealms.testorchestrator.tests;

import com.planetrealms.bots.MinecraftBot;
import com.planetrealms.protocol.server.ProtocolServerType;
import com.planetrealms.testevents.proxy.ProxyServer;
import com.planetrealms.testorchestrator.orchestrator.TestContext;
import com.planetrealms.testorchestrator.test.TestRequirements;
import com.planetrealms.testorchestrator.test.TestResult;
import org.jetbrains.annotations.NotNull;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

public class QueueMultipleSlotsReleasedTest extends QueueHoldsPlayersTest {

    @Override
    public @NotNull TestRequirements getRequirements(@NotNull TestContext testContext) {
        final int totalLobbyCapacity = getTotalLobbyCapacity(testContext);
        return TestRequirements.builder()
                .requiredBots(totalLobbyCapacity + 2)
                .build();
    }

    @Override
    public @NotNull TestResult run(
            @NotNull TestContext testContext,
            @NotNull List<@NotNull MinecraftBot> connectedBots
    ) {
        final var superResult = super.run(testContext, connectedBots);
        if (!superResult.success()) {
            return superResult;
        }

        if (lobbyBots.size() < 2 || queueBots.size() < 2) {
            return TestResult.failure(
                    "Insufficient bots to test multiple queue slot releases. Expected at least 2 lobby bots and 2 queue bots, but found lobby="
                            + lobbyBots.size()
                            + ", queue="
                            + queueBots.size()
            );
        }

        final MinecraftBot lobbyBot1 = lobbyBots.remove(0);
        final MinecraftBot lobbyBot2 = lobbyBots.remove(0);

        final MinecraftBot queuedBot1 = queueBots.get(0);
        final MinecraftBot queuedBot2 = queueBots.get(1);

        // Disconnect two lobby bots simultaneously to free up two slots concurrently
        lobbyBot1.disconnect("Freeing first lobby slot").join();
        lobbyBot2.disconnect("Freeing second lobby slot").join();

        // Await both queued bots transitioning to LOBBY with finite timeouts
        final boolean queuedBot1Transitioned = testContext.proxyProbeClient()
                .awaitPlayerServer(
                        queuedBot1.getUsername(),
                        server -> server.serverType() == ProtocolServerType.LOBBY,
                        Duration.ofSeconds(10)
                )
                .join();

        final boolean queuedBot2Transitioned = testContext.proxyProbeClient()
                .awaitPlayerServer(
                        queuedBot2.getUsername(),
                        server -> server.serverType() == ProtocolServerType.LOBBY,
                        Duration.ofSeconds(10)
                )
                .join();

        if (!queuedBot1Transitioned) {
            final ProxyServer server1 = testContext.proxyProbeClient()
                    .findPlayerServer(queuedBot1.getUsername())
                    .join();
            return TestResult.failure(
                    "Queued bot '"
                            + queuedBot1.getUsername()
                            + "' failed to transition to LOBBY after multiple lobby slots opened. Current server: "
                            + (server1 != null ? server1.serverId() + " (" + server1.serverType() + ")" : "null")
            );
        }

        if (!queuedBot2Transitioned) {
            final ProxyServer server2 = testContext.proxyProbeClient()
                    .findPlayerServer(queuedBot2.getUsername())
                    .join();
            return TestResult.failure(
                    "Queued bot '"
                            + queuedBot2.getUsername()
                            + "' failed to transition to LOBBY after multiple lobby slots opened. Current server: "
                            + (server2 != null ? server2.serverId() + " (" + server2.serverType() + ")" : "null")
            );
        }

        // Verify state across all remaining active bots
        final List<MinecraftBot> activeBots = new ArrayList<>(connectedBots);
        activeBots.remove(lobbyBot1);
        activeBots.remove(lobbyBot2);

        int finalLobbyCount = 0;
        int finalQueueCount = 0;

        for (MinecraftBot bot : activeBots) {
            final ProxyServer server = testContext.proxyProbeClient()
                    .findPlayerServer(bot.getUsername())
                    .join();
            final ProtocolServerType type = server != null ? server.serverType() : null;
            if (type == ProtocolServerType.LOBBY) {
                finalLobbyCount++;
            } else if (type == ProtocolServerType.QUEUE) {
                finalQueueCount++;
            } else {
                return TestResult.failure(
                        "Bot '"
                                + bot.getUsername()
                                + "' is on unexpected server type after queue transition: "
                                + type
                );
            }
        }

        final int totalLobbyCapacity = getTotalLobbyCapacity(testContext);

        if (finalQueueCount != 0) {
            return TestResult.failure(
                    "Expected 0 bots in queue after releasing multiple lobby slots, but found "
                            + finalQueueCount
            );
        }

        if (finalLobbyCount != totalLobbyCapacity) {
            return TestResult.failure(
                    "Expected "
                            + totalLobbyCapacity
                            + " bots in lobby after transition, but found "
                            + finalLobbyCount
            );
        }

        return TestResult.success(
                "Successfully verified multi-slot concurrent queue advancement: queued bots '"
                        + queuedBot1.getUsername()
                        + "' and '"
                        + queuedBot2.getUsername()
                        + "' transitioned to LOBBY when two lobby slots opened. Final lobby: "
                        + finalLobbyCount
                        + ", Final queue: "
                        + finalQueueCount
        );
    }
}
