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
        final List<MinecraftBot> bots = this.createBots(requiredBots, index);
        final RuntimeConfig runtimeConfig = RuntimeConfig.fromEnvironment();

        return this.connectBotsSequentially(bots, runtimeConfig, testContext, testExecution)
                .handle((ignored, exception) -> {
                    try {
                        if (exception != null) {
                            Throwable cause = exception;
                            while (cause instanceof CompletionException && cause.getCause() != null) {
                                cause = cause.getCause();
                            }
                            return TestResult.failure("Failed to prepare test bots: " + cause.getMessage());
                        }

                        return testExecution.run(testContext, bots);
                    } catch (Exception testException) {
                        return TestResult.failure("Test threw exception: " + testException.getMessage());
                    } finally {
                        for (MinecraftBot bot : bots) {
                            if (!bot.isLoggedIn())
                                continue;

                            try {
                                bot.disconnect("Test completed").join();
                            } catch (Exception disconnectException) {
                                System.err.println(
                                        "Failed to disconnect bot " + bot.getUsername() + ": " + disconnectException.getMessage()
                                );
                            }
                        }
                    }
                });
    }

    @NotNull CompletableFuture<Void> connectBotsSequentially(
            @NotNull List<MinecraftBot> bots,
            @NotNull RuntimeConfig runtimeConfig,
            @NotNull TestContext testContext,
            @NotNull TestExecution testExecution
    ) {
        CompletableFuture<Void> chain = CompletableFuture.completedFuture(null);

        for (int i = 0; i < bots.size(); i++) {
            final MinecraftBot bot = bots.get(i);

            // Space out connection attempts, but don't delay after the final bot.
            if (i > 0) {
                chain = chain.thenCompose(ignored -> this.delay(runtimeConfig.botConnectDelayMillis()));
            }

            chain = chain
                    .thenCompose(ignored -> bot.connect(runtimeConfig.proxyHost(), runtimeConfig.proxyPort()))
                    // Never block the Minecraft networking thread while waiting for authentication.
                    .thenRunAsync(() -> {
                        try {
                            testExecution.onBotConnected(testContext, bot);
                        } catch (Exception exception) {
                            throw new IllegalStateException(
                                    "Failed to prepare bot " + bot.getUsername() + ": " + exception.getMessage(),
                                    exception
                            );
                        }
                    });
        }

        return chain;
    }

    private @NotNull CompletableFuture<Void> delay(long millis) {
        return CompletableFuture.runAsync(
                () -> {},
                CompletableFuture.delayedExecutor(millis, TimeUnit.MILLISECONDS)
        );
    }

    private @NotNull List<MinecraftBot> createBots(int amount, int index) {
        final List<MinecraftBot> bots = new ArrayList<>();
        for (int i = 0; i < amount; i++) {
            bots.add(new MinecraftBot("PR_BOT_" + index + "_" + i));
        }
        return bots;
    }
}
