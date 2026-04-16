package gg.mylittleplanet.testorchestrator.test;

import gg.mylittleplanet.bots.MinecraftBot;
import gg.mylittleplanet.testorchestrator.orchestrator.TestContext;
import org.jetbrains.annotations.NotNull;

import java.util.List;

public interface TestExecution {
    @NotNull TestRequirements getRequirements();
    @NotNull TestResult run(@NotNull TestContext testContext, @NotNull List<@NotNull MinecraftBot> connectedBots) throws Exception;
}