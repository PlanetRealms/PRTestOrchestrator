package com.planetrealms.testorchestrator;

import com.planetrealms.testorchestrator.config.AppConfig;
import com.planetrealms.testorchestrator.config.AppConfigLoader;
import com.planetrealms.testorchestrator.orchestrator.TestRunner;
import com.planetrealms.testorchestrator.orchestrator.TestSuite;
import com.planetrealms.testorchestrator.probe.BackendProbeClient;
import com.planetrealms.testorchestrator.probe.ProxyProbeClient;

public final class Main {

    public static void main(String[] args) {
        try {
            final AppConfig config = AppConfigLoader.load(Main.class.getClassLoader().getResource("app-config.json").getPath());

            final ProxyProbeClient proxyProbeClient = new ProxyProbeClient();
            final BackendProbeClient backendProbeClient = new BackendProbeClient();
            
            final TestRunner testRunner = new TestRunner(
                    config,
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