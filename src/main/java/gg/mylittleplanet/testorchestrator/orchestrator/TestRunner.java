package gg.mylittleplanet.testorchestrator.orchestrator;

import gg.mylittleplanet.testorchestrator.bot.BotHandle;
import gg.mylittleplanet.testorchestrator.bot.BotManager;
import gg.mylittleplanet.testorchestrator.config.AppConfig;
import gg.mylittleplanet.testorchestrator.probe.BackendProbeClient;
import gg.mylittleplanet.testorchestrator.probe.ProxyProbeClient;
import gg.mylittleplanet.testorchestrator.test.TestExecution;
import gg.mylittleplanet.testorchestrator.test.TestResult;
import lombok.RequiredArgsConstructor;
import org.jetbrains.annotations.NotNull;

import java.util.List;

@RequiredArgsConstructor
public class TestRunner {
    private final @NotNull AppConfig appConfig;
    private final @NotNull BotManager botManager;
    private final @NotNull ProxyProbeClient proxyProbeClient;
    private final @NotNull BackendProbeClient backendProbeClient;

    public @NotNull TestResult runTest( @NotNull TestExecution testExecution) {
        final TestContext testContext = new TestContext(
                appConfig,
                proxyProbeClient,
                backendProbeClient
        );

        // create data for each required bot
        final List<BotHandle> allocatedBots = botManager.allocateBots(
                testExecution.getRequirements().getRequiredBots()
        );
        // connect all bots
        allocatedBots.forEach(botHandle -> botManager.connectBot(botHandle, appConfig.topology().proxyHost(), appConfig.topology().proxyPort()));

        // after they are connected, we can run the tests now
        try {
            return testExecution.run(testContext, allocatedBots);
        } catch (Exception exception) {
            return TestResult.failure(
                    "Test execution failed: " + exception.getMessage()
            );
        } finally {
            botManager.releaseBots(allocatedBots);
        }
    }
}