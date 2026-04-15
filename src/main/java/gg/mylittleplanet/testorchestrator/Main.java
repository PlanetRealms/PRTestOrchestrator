package gg.mylittleplanet.testorchestrator;

import gg.mylittleplanet.testorchestrator.bot.BotManager;
import gg.mylittleplanet.testorchestrator.bot.SimpleBotManager;
import gg.mylittleplanet.testorchestrator.config.AppConfig;
import gg.mylittleplanet.testorchestrator.config.AppConfigLoader;
import gg.mylittleplanet.testorchestrator.orchestrator.TestRunner;
import gg.mylittleplanet.testorchestrator.orchestrator.TestSuite;
import gg.mylittleplanet.testorchestrator.probe.BackendProbeClient;
import gg.mylittleplanet.testorchestrator.probe.ProxyProbeClient;

public final class Main {

    public static void main(String[] args) {
        try {
            final AppConfig config = AppConfigLoader.load(Main.class.getClassLoader().getResource("app-config.json").getPath());

            final BotManager botManager = new SimpleBotManager();
            final ProxyProbeClient proxyProbeClient = new ProxyProbeClient();
            final BackendProbeClient backendProbeClient = new BackendProbeClient();
            
            final TestRunner testRunner = new TestRunner(
                    config,
                    botManager,
                    proxyProbeClient,
                    backendProbeClient
            );
            final TestSuite testSuite = new TestSuite(testRunner);
            testSuite.registerAllAnnotated(Main.class.getPackageName() + ".tests");
            
            testSuite.runAllEnabled();

            System.exit(0);
        } catch (Exception exception) {
            System.err.println(exception.getMessage());
            System.exit(1);
        }
    }
}