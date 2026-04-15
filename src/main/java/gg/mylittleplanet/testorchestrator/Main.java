package gg.mylittleplanet.testorchestrator;

import gg.mylittleplanet.testorchestrator.bot.BotManager;
import gg.mylittleplanet.testorchestrator.bot.SimpleBotManager;
import gg.mylittleplanet.testorchestrator.config.AppConfig;
import gg.mylittleplanet.testorchestrator.config.AppConfigLoader;
import gg.mylittleplanet.testorchestrator.orchestrator.TestRunner;
import gg.mylittleplanet.testorchestrator.orchestrator.TestSuite;
import gg.mylittleplanet.testorchestrator.probe.BackendProbeClient;
import gg.mylittleplanet.testorchestrator.probe.ProxyProbeClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class Main {
    private static final Logger LOGGER = LoggerFactory.getLogger(Main.class);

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
            LOGGER.error("Fatal orchestrator startup failure", exception);
            System.exit(1);
        }
    }
}