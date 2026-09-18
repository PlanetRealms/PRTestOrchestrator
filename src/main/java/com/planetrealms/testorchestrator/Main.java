package com.planetrealms.testorchestrator;

import com.planetrealms.testorchestrator.config.AppConfig;
import com.planetrealms.testorchestrator.config.AppConfigLoader;
import com.planetrealms.testorchestrator.orchestrator.TestRunner;
import com.planetrealms.testorchestrator.orchestrator.TestSuite;
import com.planetrealms.testorchestrator.probe.BackendProbeClient;
import com.planetrealms.testorchestrator.probe.ProbeInfrastructure;
import com.planetrealms.testorchestrator.probe.ProxyProbeClient;

public final class Main {

    static void main(String[] args) {
        ProbeInfrastructure probeInfrastructure = null;

        try {
            final AppConfig config = AppConfigLoader.loadFromClasspath("app-config.json");
            // FIXME export it??
           // TestEnvironmentExporter.export(config, Path.of("test-environment.json"));

            probeInfrastructure = new ProbeInfrastructure(config);
            probeInfrastructure.initialize();

            final ProxyProbeClient proxyProbeClient = new ProxyProbeClient(config, probeInfrastructure);
            final BackendProbeClient backendProbeClient = new BackendProbeClient(config, probeInfrastructure);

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
            exception.printStackTrace(System.err);
            System.exit(1);
        } finally {
            if (probeInfrastructure != null) {
                try {
                    probeInfrastructure.close();
                } catch (Exception ignored) {
                }
            }
        }
    }
}
