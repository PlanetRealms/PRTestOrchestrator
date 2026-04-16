package gg.mylittleplanet.testorchestrator.orchestrator;

import gg.mylittleplanet.bots.MinecraftBot;
import gg.mylittleplanet.testorchestrator.config.AppConfig;
import gg.mylittleplanet.testorchestrator.probe.BackendProbeClient;
import gg.mylittleplanet.testorchestrator.probe.ProxyProbeClient;
import gg.mylittleplanet.testorchestrator.test.TestExecution;
import gg.mylittleplanet.testorchestrator.test.TestResult;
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

    public @NotNull CompletableFuture<@NotNull TestResult> runTest(@NotNull final TestExecution testExecution) {
        final TestContext testContext = new TestContext(
                appConfig,
                proxyProbeClient,
                backendProbeClient
        );

        // create data for each required bot
        final List<MinecraftBot> bots = this.createBots(testExecution.getRequirements().getRequiredBots());

        // connect all bots
        final AppConfig.TopologyConfig topology = appConfig.topology();
        //noinspection unchecked
        final CompletableFuture<Void>[] connectionFutures = bots.stream()
                .map(bot -> bot.connect(topology.proxyHost(), topology.proxyPort()))
                .toArray(CompletableFuture[]::new);

        // after they are connected, we can run the tests now
        return CompletableFuture.allOf(connectionFutures)
                .thenApply(voidResult -> {
                    try {
                        return testExecution.run(testContext, bots);
                    } catch (Exception e) {
                        throw new RuntimeException(e);
                    }
                });
    }

    private List<MinecraftBot> createBots(int amount) {
        final List<MinecraftBot> bots = new ArrayList<>();
        for (int i = 0; i < amount; i++) {
            final MinecraftBot bot = new MinecraftBot("MLP_BOT_" + i);
            bots.add(bot);
        }
        return bots;
    }
}