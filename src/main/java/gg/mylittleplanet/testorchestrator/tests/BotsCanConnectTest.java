package gg.mylittleplanet.testorchestrator.tests;

import gg.mylittleplanet.testorchestrator.bot.BotHandle;
import gg.mylittleplanet.testorchestrator.orchestrator.TestContext;
import gg.mylittleplanet.testorchestrator.test.OrchestratedTest;
import gg.mylittleplanet.testorchestrator.test.TestExecution;
import gg.mylittleplanet.testorchestrator.test.TestRequirements;
import gg.mylittleplanet.testorchestrator.test.TestResult;
import org.jetbrains.annotations.NotNull;

import java.util.List;

@OrchestratedTest(id = "bots-can-connect")
public class BotsCanConnectTest implements TestExecution {

    @Override
    public @NotNull TestRequirements getRequirements() {
        return TestRequirements.builder()
                .requiredBots(3)
                .build();
    }

    @Override
    public @NotNull TestResult run(@NotNull TestContext testContext, @NotNull List<@NotNull BotHandle> allocatedBots) {
        for (final BotHandle botHandle : allocatedBots) {
            final String currentServer = testContext.proxyProbeClient().findPlayerServer(botHandle.getUsername());

            if (currentServer == null || currentServer.isBlank()) {
                return TestResult.failure(
                        "Bot '" + botHandle.getUsername() + "' was not found on any server."
                );
            }
        }

        return TestResult.success(
                "All bots connected and were found."
        );
    }
}