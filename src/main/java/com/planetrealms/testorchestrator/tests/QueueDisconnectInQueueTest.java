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

public class QueueDisconnectInQueueTest extends QueueHoldsPlayersTest {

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

        if (queueBots.size() < 2 || lobbyBots.isEmpty()) {
            return TestResult.failure(
                    "Insufficient bots to test queue disconnect. Expected at least 2 queue bots and 1 lobby bot, but found queue="
                            + queueBots.size()
                            + ", lobby="
                            + lobbyBots.size()
            );
        }

        final MinecraftBot queuedBotToDisconnect = queueBots.get(0);
        final MinecraftBot remainingQueuedBot = queueBots.get(1);

        // Disconnect one queued bot while waiting in queue
        queuedBotToDisconnect.disconnect("Disconnecting while in queue").join();

        // Verify remaining queued bot stays in QUEUE
        final ProxyServer queueServer = testContext.proxyProbeClient()
                .findPlayerServer(remainingQueuedBot.getUsername())
                .join();
        if (queueServer == null || queueServer.serverType() != ProtocolServerType.QUEUE) {
            return TestResult.failure(
                    "Remaining queued bot '"
                            + remainingQueuedBot.getUsername()
                            + "' was not on QUEUE server after another queued bot disconnected. Server: "
                            + (queueServer != null ? queueServer.serverId() + " (" + queueServer.serverType() + ")" : "null")
            );
        }

        // Disconnect one lobby bot to free a slot in the lobby
        final MinecraftBot lobbyBotToDisconnect = lobbyBots.remove(0);
        lobbyBotToDisconnect.disconnect("Freeing lobby slot").join();

        // Await remaining queued bot transitioning to LOBBY with a finite timeout
        final boolean transitioned = testContext.proxyProbeClient()
                .awaitPlayerServer(
                        remainingQueuedBot.getUsername(),
                        server -> server.serverType() == ProtocolServerType.LOBBY,
                        Duration.ofSeconds(10)
                )
                .join();

        if (!transitioned) {
            final ProxyServer actualServer = testContext.proxyProbeClient()
                    .findPlayerServer(remainingQueuedBot.getUsername())
                    .join();
            return TestResult.failure(
                    "Remaining queued bot '"
                            + remainingQueuedBot.getUsername()
                            + "' failed to transition to LOBBY after a lobby slot became available. Current server: "
                            + (actualServer != null ? actualServer.serverId() + " (" + actualServer.serverType() + ")" : "null")
            );
        }

        // Final accounting across remaining active bots
        final List<MinecraftBot> activeBots = new ArrayList<>(connectedBots);
        activeBots.remove(queuedBotToDisconnect);
        activeBots.remove(lobbyBotToDisconnect);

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
                    "Expected 0 bots in queue after disconnect and queue advancement, but found "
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
                "Successfully verified queue advancement after a queued player disconnects: remaining queued bot '"
                        + remainingQueuedBot.getUsername()
                        + "' transitioned to LOBBY when a spot opened. Final lobby: "
                        + finalLobbyCount
                        + ", Final queue: "
                        + finalQueueCount
        );
    }
}
