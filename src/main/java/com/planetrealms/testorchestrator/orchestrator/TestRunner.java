package com.planetrealms.testorchestrator.orchestrator;

import com.planetrealms.bots.MinecraftBot;
import com.planetrealms.testorchestrator.config.AppConfig;
import com.planetrealms.testorchestrator.probe.BackendProbeClient;
import com.planetrealms.testorchestrator.probe.ProxyProbeClient;
import com.planetrealms.testorchestrator.test.TestExecution;
import com.planetrealms.testorchestrator.test.TestResult;
import lombok.RequiredArgsConstructor;
import org.jetbrains.annotations.NotNull;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

@RequiredArgsConstructor
public class TestRunner {
    private final @NotNull AppConfig appConfig;
    private final @NotNull ProxyProbeClient proxyProbeClient;
    private final @NotNull BackendProbeClient backendProbeClient;

    public @NotNull CompletableFuture<@NotNull TestResult> runTest(@NotNull final TestExecution testExecution) {
        final TestContext testContext = new TestContext(
                appConfig,
                proxyProbeClient,
                backendProbeClient
        );

        final List<MinecraftBot> bots = this.createBots(testExecution.getRequirements().requiredBots());
        final AppConfig.TopologyConfig topology = appConfig.topology();

        return this.connectBotsSequentially(bots, topology)
                .thenApply(unused -> {
                    try {
                        return testExecution.run(testContext, bots);
                    } catch (Exception exception) {
                        return TestResult.failure("Test threw exception: " + exception.getMessage());
                    }
                })
                .exceptionally(throwable ->
                        TestResult.failure("Failed before test execution: " + throwable.getMessage())
                )
                .whenComplete((result, throwable) -> disconnectBotsQuietly(bots));
    }

    private @NotNull CompletableFuture<Void> connectBotsSequentially(
            @NotNull List<MinecraftBot> bots,
            @NotNull AppConfig.TopologyConfig topology
    ) {
        CompletableFuture<Void> chain = CompletableFuture.completedFuture(null);

        for (MinecraftBot bot : bots) {
            chain = chain
                    .thenCompose(unused -> bot.connect(topology.proxyHost(), topology.proxyPort()))
                    .thenCompose(unused -> delay(3000));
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

    private void disconnectBotsQuietly(@NotNull List<MinecraftBot> bots) {
        for (final MinecraftBot bot : bots) {
            try {
                final Method disconnectMethod = bot.getClass().getMethod("disconnect");
                disconnectMethod.invoke(bot);
            } catch (NoSuchMethodException ignored) {
                // Bot library has no public disconnect method
            } catch (Exception ignored) {
                // Best-effort cleanup only
            }
        }
    }
}