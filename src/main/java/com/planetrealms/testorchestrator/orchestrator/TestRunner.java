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
import java.util.concurrent.CompletionException;
import java.util.concurrent.TimeUnit;

@RequiredArgsConstructor
public class TestRunner {
    private static final long CONNECTION_DELAY_MILLIS = 10000;
    private static final long CONNECTION_TIMEOUT_SECONDS = 30;

    private final @NotNull AppConfig appConfig;
    private final @NotNull ProxyProbeClient proxyProbeClient;
    private final @NotNull BackendProbeClient backendProbeClient;

    private record PreparedBots(List<MinecraftBot> bots, List<String> failures) {
    }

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

        return this.prepareConnectedBots(requiredBots, index, testContext, testExecution)
                .thenApply(prepared -> {
                    try {
                        final List<MinecraftBot> connectedBots = prepared.bots().stream()
                                .filter(MinecraftBot::isLoggedIn)
                                .toList();

                        if (connectedBots.size() < requiredBots) {
                            final List<String> failures = new ArrayList<>(prepared.failures());
                            prepared.bots().stream()
                                    .filter(bot -> !bot.isLoggedIn())
                                    .forEach(bot -> failures.add("Bot " + bot.getUsername() + " disconnected after preparation"));

                            return TestResult.failure(
                                    "Not enough connected and prepared bots. Required: " + requiredBots
                                            + ", available: " + connectedBots.size()
                                            + (failures.isEmpty() ? "" : ". Errors: " + String.join("; ", failures))
                            );
                        }

                        return testExecution.run(testContext, connectedBots);
                    } catch (Exception exception) {
                        return TestResult.failure("Test threw exception: " + exception.getMessage());
                    } finally {
                        for (MinecraftBot bot : prepared.bots()) {
                            try {
                                bot.disconnect("Test completed").join();
                            } catch (Exception exception) {
                                System.err.println("Failed to disconnect bot " + bot.getUsername() + ": " + exception.getMessage());
                            }
                        }
                    }
                });
    }

    private @NotNull CompletableFuture<PreparedBots> prepareConnectedBots(
            int amount,
            int index,
            @NotNull TestContext testContext,
            @NotNull TestExecution testExecution
    ) {
        final List<MinecraftBot> bots = this.createBots(amount, index);
        final List<MinecraftBot> preparedBots = new ArrayList<>();
        final List<String> failures = new ArrayList<>();
        final RuntimeConfig runtimeConfig = RuntimeConfig.fromEnvironment();

        return this.connectBotsSequentially(bots, runtimeConfig, testContext, testExecution, preparedBots, failures)
                .thenApply(ignored -> new PreparedBots(List.copyOf(preparedBots), List.copyOf(failures)));
    }

    private @NotNull CompletableFuture<Void> connectBotsSequentially(
            @NotNull List<MinecraftBot> bots,
            @NotNull RuntimeConfig runtimeConfig,
            @NotNull TestContext testContext,
            @NotNull TestExecution testExecution,
            @NotNull List<MinecraftBot> preparedBots,
            @NotNull List<String> failures
    ) {
        CompletableFuture<Void> chain = CompletableFuture.completedFuture(null);

        for (int i = 0; i < bots.size(); i++) {
            final MinecraftBot bot = bots.get(i);

            chain = chain.thenCompose(ignored -> bot.connect(runtimeConfig.proxyHost(), runtimeConfig.proxyPort())
                    .orTimeout(CONNECTION_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                    .thenCompose(connected -> testExecution.onBotConnected(testContext, bot))
                    .thenAccept(prepared -> {
                        if (!bot.isLoggedIn())
                            throw new IllegalStateException("Bot disconnected during preparation.");

                        preparedBots.add(bot);
                    })
                    .exceptionallyCompose(exception -> {
                        final String failure = "Bot " + bot.getUsername() + ": " + errorMessage(exception);
                        failures.add(failure);
                        System.err.println("Failed to prepare " + failure);

                        return bot.disconnect("Bot preparation failed")
                                .exceptionally(disconnectException -> {
                                    System.err.println("Failed to disconnect " + bot.getUsername() + ": " + errorMessage(disconnectException));
                                    return null;
                                });
                    })
            );

            // Keep the existing join throttle, but never delay the current bot's authentication.
            if (i < bots.size() - 1)
                chain = chain.thenCompose(ignored -> this.delay(CONNECTION_DELAY_MILLIS));
        }

        return chain;
    }

    private @NotNull CompletableFuture<Void> delay(long millis) {
        return CompletableFuture.runAsync(
                () -> {
                },
                CompletableFuture.delayedExecutor(millis, TimeUnit.MILLISECONDS)
        );
    }

    private static @NotNull String errorMessage(@NotNull Throwable exception) {
        Throwable cause = exception;
        while (cause instanceof CompletionException && cause.getCause() != null)
            cause = cause.getCause();

        return cause.getMessage() != null ? cause.getMessage() : cause.toString();
    }

    private @NotNull List<MinecraftBot> createBots(int amount, int index) {
        final List<MinecraftBot> bots = new ArrayList<>();
        for (int i = 0; i < amount; i++) {
            bots.add(new MinecraftBot("PR_BOT_" + index + "_" + i));
        }
        return bots;
    }
}
