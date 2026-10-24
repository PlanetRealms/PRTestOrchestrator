package com.planetrealms.testorchestrator.orchestrator;

import com.planetrealms.bots.MinecraftBot;
import com.planetrealms.testorchestrator.config.AppConfig;
import com.planetrealms.testorchestrator.config.InfraConfig;
import com.planetrealms.testorchestrator.config.InfraConfigLoader;
import com.planetrealms.testorchestrator.config.RuntimeConfig;
import com.planetrealms.testorchestrator.probe.BackendProbeClient;
import com.planetrealms.testorchestrator.probe.ProxyProbeClient;
import com.planetrealms.testorchestrator.test.TestExecution;
import com.planetrealms.testorchestrator.test.TestResult;
import lombok.RequiredArgsConstructor;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

@RequiredArgsConstructor
public class TestRunner {
    private final @NotNull AppConfig appConfig;
    private final @NotNull ProxyProbeClient proxyProbeClient;
    private final @NotNull BackendProbeClient backendProbeClient;

    public @NotNull CompletableFuture<@NotNull TestResult> runTest(
            int index,
            @NotNull TestExecution testExecution
    ) {
        final InfraConfig infraConfig;
        try {
            infraConfig = InfraConfigLoader.loadFromFile(appConfig.paths().infraConfigFile());
        } catch (IOException exception) {
            return CompletableFuture.completedFuture(
                    TestResult.failure("Failed to load infra config from " + appConfig.paths().infraConfigFile() + ": " + exception.getMessage())
            );
        }

        final TestContext testContext = new TestContext(
                appConfig,
                infraConfig,
                proxyProbeClient,
                backendProbeClient
        );

        final int requiredBots = testExecution.getRequirements(testContext).requiredBots();

        return this.prepareConnectedBots(requiredBots, index)
                .thenApply(connectedBots -> {
                    try {
                        if (connectedBots.size() < requiredBots)
                            return TestResult.failure("Not enough connected bots. Required: " + requiredBots
                                    + ", available: " + connectedBots.size());

                        return testExecution.run(testContext, connectedBots);
                    } catch (Exception exception) {
                        return TestResult.failure("Test threw exception: " + exception);
                    } finally {
                        for (MinecraftBot bot : connectedBots) {
                            if (!bot.isLoggedIn()) continue;
                            try {
                                bot.disconnect("Test completed").orTimeout(10, java.util.concurrent.TimeUnit.SECONDS).join();
                            } catch (Exception exception) {
                                System.err.println("Could not disconnect bot " + bot.getUsername() + ": " + exception);
                            }
                        }
                    }
                });
    }

    public @NotNull CompletableFuture<@NotNull List<@NotNull MinecraftBot>> prepareConnectedBots(int amount, int index) {
        final List<MinecraftBot> bots = this.createBots(amount, index);
        final RuntimeConfig runtimeConfig = RuntimeConfig.fromEnvironment();

        return this.connectBotsSequentially(bots, runtimeConfig)
                .thenApply(ignored -> bots.stream().filter(MinecraftBot::isLoggedIn).toList());
    }

    private @NotNull CompletableFuture<Void> connectBotsSequentially(
            @NotNull List<MinecraftBot> bots,
            @NotNull RuntimeConfig runtimeConfig
    ) {
        CompletableFuture<Void> chain = CompletableFuture.completedFuture(null);

        for (MinecraftBot bot : bots) {
            chain = chain
                    .thenCompose(ignored -> bot.connect(runtimeConfig.proxyHost(), runtimeConfig.proxyPort())
                            .orTimeout(30, java.util.concurrent.TimeUnit.SECONDS))
                    .thenCompose(ignored -> this.delay(10000))
                    .exceptionally(exception -> {
                        System.err.println("Failed to connect bot " + bot.getUsername() + ": " + exception.getMessage());
                        return null;
                    });
        }

        return chain;
    }

    private @NotNull CompletableFuture<Void> delay(long millis) {
        return CompletableFuture.runAsync(() -> {
            try {
                Thread.sleep(millis);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                throw new RuntimeException(exception);
            }
        });
    }

    private @NotNull List<MinecraftBot> createBots(int amount, int index) {
        final List<MinecraftBot> bots = new ArrayList<>();
        for (int i = 0; i < amount; i++) {
            bots.add(new MinecraftBot("PR_BOT_" + index + "_" + i));
        }
        return bots;
    }
}