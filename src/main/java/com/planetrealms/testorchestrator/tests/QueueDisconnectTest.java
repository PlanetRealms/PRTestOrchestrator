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

public class QueueDisconnectTest extends QueueHoldsPlayersTest {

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
        final var result = super.run(testContext, connectedBots);
        if (!result.success()) {
            return result;
        }

        if (queueBots.size() < 2) {
            return TestResult.failure(
                    "Expected at least 2 bots in queue for disconnect test, but found " + queueBots.size()
            );
        }

        final var remainingBots = new ArrayList<>(connectedBots);
        final MinecraftBot disconnectedQueuedBot = queueBots.remove(0);

        disconnectedQueuedBot.disconnect().join();
        remainingBots.remove(disconnectedQueuedBot);

        // Allow network state to settle and verify remaining bots status
        final Duration timeout = Duration.ofSeconds(5);
        final long deadline = System.currentTimeMillis() + timeout.toMillis();

        boolean remainingQueueCorrect = false;
        int currentLobbyCount = 0;
        int currentQueueCount = 0;

        while (System.currentTimeMillis() < deadline) {
            currentLobbyCount = 0;
            currentQueueCount = 0;

            for (MinecraftBot bot : remainingBots) {
                final ProxyServer server = testContext.proxyProbeClient()
                        .findPlayerServer(bot.getUsername())
                        .join();

                final ProtocolServerType serverType = server != null ? server.serverType() : null;

                if (serverType == ProtocolServerType.LOBBY) {
                    currentLobbyCount++;
                } else if (serverType == ProtocolServerType.QUEUE) {
                    currentQueueCount++;
                }
            }

            final int totalLobbyCapacity = getTotalLobbyCapacity(testContext);
            if (currentLobbyCount == totalLobbyCapacity && currentQueueCount == queueBots.size()) {
                remainingQueueCorrect = true;
                break;
            }

            try {
                Thread.sleep(300);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return TestResult.failure("Test interrupted while verifying queue state after disconnect.");
            }
        }

        final int totalLobbyCapacity = getTotalLobbyCapacity(testContext);
        if (!remainingQueueCorrect) {
            return TestResult.failure(
                    "After queued bot " + disconnectedQueuedBot.getUsername()
                            + " disconnected, expected " + totalLobbyCapacity + " in lobby and "
                            + queueBots.size() + " in queue, but found " + currentLobbyCount
                            + " in lobby and " + currentQueueCount + " in queue."
            );
        }

        // Now disconnect 1 lobby bot to ensure the remaining queued bot still advances correctly
        if (lobbyBots.isEmpty()) {
            return TestResult.failure("No lobby bots remaining to test queue advancement.");
        }

        final MinecraftBot lobbyBotToDisconnect = lobbyBots.remove(0);
        lobbyBotToDisconnect.disconnect().join();
        remainingBots.remove(lobbyBotToDisconnect);

        final long transitionDeadline = System.currentTimeMillis() + Duration.ofSeconds(10).toMillis();
        boolean finalTransitionSuccess = false;

        while (System.currentTimeMillis() < transitionDeadline) {
            currentLobbyCount = 0;
            currentQueueCount = 0;

            for (MinecraftBot bot : remainingBots) {
                final ProxyServer server = testContext.proxyProbeClient()
                        .findPlayerServer(bot.getUsername())
                        .join();

                final ProtocolServerType serverType = server != null ? server.serverType() : null;

                if (serverType == ProtocolServerType.LOBBY) {
                    currentLobbyCount++;
                } else if (serverType == ProtocolServerType.QUEUE) {
                    currentQueueCount++;
                }
            }

            if (currentLobbyCount == totalLobbyCapacity && currentQueueCount == 0) {
                finalTransitionSuccess = true;
                break;
            }

            try {
                Thread.sleep(300);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return TestResult.failure("Test interrupted while waiting for queued player advancement.");
            }
        }

        if (!finalTransitionSuccess) {
            return TestResult.failure(
                    "Timed out waiting for remaining queued bot to advance to lobby after lobby bot "
                            + lobbyBotToDisconnect.getUsername() + " disconnected. Found "
                            + currentLobbyCount + " in lobby and " + currentQueueCount + " in queue."
            );
        }

        return TestResult.success(
                "Successfully verified queued bot disconnect handling and subsequent queue advancement for remaining player."
        );
    }
}
