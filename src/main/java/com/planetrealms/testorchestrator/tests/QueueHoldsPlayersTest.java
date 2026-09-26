package com.planetrealms.testorchestrator.tests;

import com.planetrealms.bots.MinecraftBot;
import com.planetrealms.protocol.server.ProtocolServerType;
import com.planetrealms.testevents.proxy.ProxyServer;
import com.planetrealms.testorchestrator.orchestrator.TestContext;
import com.planetrealms.testorchestrator.test.OrchestratedTest;
import com.planetrealms.testorchestrator.test.TestRequirements;
import com.planetrealms.testorchestrator.test.TestResult;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

@OrchestratedTest(id = "queue-holds-players")
public class QueueHoldsPlayersTest extends RegisterTest {

    @Override
    public @NotNull TestRequirements getRequirements(@NotNull TestContext testContext) {
        final int softCap = testContext.appConfig().balancing().social().softCap();
        if (softCap > 10 || softCap < 1)
            throw new IllegalStateException("Soft cap must be between 1 and 10, but was: " + softCap);

        return TestRequirements.builder()
                .requiredBots(softCap + 3)
                .build();
    }

    @Override
    public @NotNull TestResult run(@NotNull TestContext testContext, @NotNull List<@NotNull MinecraftBot> connectedBots) {
        final var result = super.run(testContext, connectedBots);
        if (!result.success())
            return result;

        final var softCap = testContext.appConfig().balancing().social().softCap();

        // check that soft cap players are on lobby servers and the rest are in queue
        final List<MinecraftBot> lobbyBots = new ArrayList<>();
        final List<MinecraftBot> queueBots = new ArrayList<>();
        for (var bot : connectedBots) {
            final ProxyServer server = testContext.proxyProbeClient().findPlayerServer(bot.getUsername()).join();
            final ProtocolServerType serverType = server.serverType();
            if (serverType == ProtocolServerType.LOBBY) {
                lobbyBots.add(bot);
            } else if (serverType == ProtocolServerType.QUEUE) {
                queueBots.add(bot);
            } else {
                return TestResult.failure("Bot " + bot.getUsername() + " is on unexpected server type: " + serverType);
            }
        }
        
        if (lobbyBots.size() != softCap) 
            return TestResult.failure("Expected " + softCap + " bots on lobby servers, but found " + lobbyBots.size());
        
        if (queueBots.size() != connectedBots.size() - softCap) 
            return TestResult.failure("Expected " + (connectedBots.size() - softCap) + " bots in queue, but found " + queueBots.size());
        
        return TestResult.success("All bots are in expected servers: " + lobbyBots.size() + " in lobby, " + queueBots.size() + " in queue.");
    }
}