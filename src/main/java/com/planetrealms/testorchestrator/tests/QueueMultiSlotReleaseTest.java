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

public class QueueMultiSlotReleaseTest extends QueueHoldsPlayersTest {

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

        if (queueBots.size() < 2 || lobbyBots.size() < 2) {
            return TestResult.failure(
                    "Insufficient bots to test multi-slot queue release. Expected at least 2 queue bots and 2 lobby bots, but found queue="
                            + queueBots.size()
                            + ", lobby="
                            + lobbyBots.size()
            );
        }

        final MinecraftBot queuedBot1 = queueBots.get(0);
        final MinecraftBot queuedBot2 = queueBots.get(1);

        final MinecraftBot lobbyBot1 = lobbyBots.remove(0);
        final MinecraftBot lobbyBot2 = lobbyBots.remove(0);

        // Disconnect 2 lobby bots to free 2 spots in lobby
        lobbyBot1.disconnect("Freeing lobby slot 1").join();
        lobbyBot2.disconnect("Freeing lobby slot 2").join();

        // Await both queued bots transitioning to LOBBY
        final var bot1TransitionFuture = testContext.proxyProbeClient()
                .awaitPlayerServer(
                        queuedBot1.getUsername(),
                        server -> server.serverType() == ProtocolServerType.LOBBY,
                        Duration.ofSeconds(15)
                );

        final var bot2TransitionFuture = testContext.proxyProbeClient()
                .awaitPlayerServer(
                        queuedBot2.getUsername(),
                        server -> server.serverType() == ProtocolServerType.LOBBY,
                        Duration.ofSeconds(15)
                );

        final boolean bot1Transitioned = bot1TransitionFuture.join();
        final boolean bot2Transitioned = bot2TransitionFuture.join();

        if (!bot1Transitioned) {
            final ProxyServer actualServer = testContext.proxyProbeClient()
                    .findPlayerServer(queuedBot1.getUsername())
                    .join();
            return TestResult.failure(
                    "Queued bot '"
                            + queuedBot1.getUsername()
                            + "' failed to transition to LOBBY after 2 lobby slots became available. Current server: "
                            + (actualServer != null ? actualServer.serverId() + " (" + actualServer.serverType() + ")" : "null")
            );
        }

        if (!bot2Transitioned) {
            final ProxyServer actualServer = testContext.proxyProbeClient()
                    .findPlayerServer(queuedBot2.getUsername())
                    .join();
            return TestResult.failure(
                    "Queued bot '"
                            + queuedBot2.getUsername()
                            + "' failed to transition to LOBBY after 2 lobby slots became available. Current server: "
                            + (actualServer != null ? actualServer.serverId() + " (" + actualServer.serverType() + ")" : "null")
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
                                + "' is on unexpected server type after queue transitions: "
                                + type
                );
            }
        }

        final int totalLobbyCapacity = getTotalLobbyCapacity(testContext);

        if (finalQueueCount != 0) {
            return TestResult.failure(
                    "Expected 0 bots in queue after 2 lobby slots opened and 2 queued bots transitioned, but found "
                            + finalQueueCount
            );
        }

        if (finalLobbyCount != totalLobbyCapacity) {
            return TestResult.failure(
                    "Expected "
                            + totalLobbyCapacity
                            + " bots in lobby after 2 queued bots moved to lobby, but found "
                            + finalLobbyCount
            );
        }

        return TestResult.success(
                "Successfully verified multi-slot queue advancement: 2 queued bots ('"
                        + queuedBot1.getUsername()
                        + "' and '"
                        + queuedBot2.getUsername()
                        + "') moved to LOBBY when 2 lobby slots were freed. Final lobby: "
                        + finalLobbyCount
                        + ", Final queue: "
                        + finalQueueCount
        );
    }
}
