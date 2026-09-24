package com.planetrealms.testorchestrator.orchestrator;

import com.planetrealms.bots.MinecraftBot;
import com.planetrealms.testorchestrator.config.AppConfig;
import com.planetrealms.testorchestrator.config.RuntimeConfig;
import com.planetrealms.testorchestrator.probe.BackendProbeClient;
import com.planetrealms.testorchestrator.probe.ProxyProbeClient;
import com.planetrealms.testorchestrator.test.TestExecution;
import com.planetrealms.testorchestrator.test.TestResult;
import lombok.RequiredArgsConstructor;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

@RequiredArgsConstructor
public class TestRunner {
    private final @NotNull AppConfig appConfig;
    private final @NotNull ProxyProbeClient proxyProbeClient;
    private final @NotNull BackendProbeClient backendProbeClient;

    public @NotNull CompletableFuture<@NotNull List<@NotNull MinecraftBot>> prepareConnectedBots(int amount) {
        final List<MinecraftBot> bots = this.createBots(amount);
        final RuntimeConfig runtimeConfig = RuntimeConfig.fromEnvironment();

        return this.connectBotsSequentially(bots, runtimeConfig)
                .thenApply(unused -> bots);
    }

    public @NotNull CompletableFuture<@NotNull TestResult> runTest(
            @NotNull TestExecution testExecution,
            @NotNull List<@NotNull MinecraftBot> connectedBots
    ) {
        final TestContext testContext = new TestContext(
                appConfig,
                proxyProbeClient,
                backendProbeClient
        );

        final int requiredBots = testExecution.getRequirements().requiredBots();

        if (connectedBots.size() < requiredBots) {
            return CompletableFuture.completedFuture(
                    TestResult.failure(
                            "Not enough connected bots. Required: " + requiredBots + ", available: " + connectedBots.size()
                    )
            );
        }

        final List<MinecraftBot> botsForTest = connectedBots.subList(0, requiredBots);

        return CompletableFuture.supplyAsync(() -> {
            try {
                return testExecution.run(testContext, botsForTest);
            } catch (Exception exception) {
                return TestResult.failure("Test threw exception: " + exception.getMessage());
            }
        }).exceptionally(throwable ->
                TestResult.failure("Failed before test execution: " + throwable.getMessage())
        );
    }

    private @NotNull CompletableFuture<Void> connectBotsSequentially(
            @NotNull List<MinecraftBot> bots,
            @NotNull RuntimeConfig runtimeConfig
            ) {
        CompletableFuture<Void> chain = CompletableFuture.completedFuture(null);

        for (MinecraftBot bot : bots) {
            chain = chain
                    .thenCompose(unused -> bot.connect(runtimeConfig.proxyHost(), runtimeConfig.proxyPort()))
                    .thenCompose(unused -> this.delay(3000));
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

    private @NotNull List<MinecraftBot> createBots(int amount) {
        final List<MinecraftBot> bots = new ArrayList<>();
        for (int i = 0; i < amount; i++) {
            bots.add(new MinecraftBot("PR_BOT_" + i));
        }
        return bots;
    }
}