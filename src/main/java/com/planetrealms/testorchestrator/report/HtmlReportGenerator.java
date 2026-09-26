package com.planetrealms.testorchestrator.report;

import com.planetrealms.testorchestrator.test.LoggedTestResult;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

public final class HtmlReportGenerator {

    private static final String TEMPLATE_RESOURCE = "/report-template.html";

    private static final Path REPORT_DIRECTORY = Path.of(
            System.getenv().getOrDefault(
                    "REPORT_DIR",
                    "build/reports/tests"
            )
    );

    private static final String REPORT_FILE_NAME = "test-report.html";

    private static final DateTimeFormatter TIMESTAMP_FORMATTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss z", Locale.ENGLISH);

    private HtmlReportGenerator() {
    }

    public static @NotNull Path generateReport(
            @NotNull List<LoggedTestResult> results
    ) throws IOException {
        final String templateContent = readTemplateResource();

        final int totalTests = results.size();
        final long passedTests = results.stream()
                .filter(r -> r.result().success())
                .count();

        final long failedTests = totalTests - passedTests;

        final double passRate = totalTests > 0
                ? ((double) passedTests / totalTests) * 100.0
                : 0.0;

        final long minStartNanos = results.stream()
                .mapToLong(LoggedTestResult::startedAt)
                .min()
                .orElse(0L);

        final long maxEndNanos = results.stream()
                .mapToLong(LoggedTestResult::endedAt)
                .max()
                .orElse(0L);

        final long totalDurationNanos =
                maxEndNanos > minStartNanos
                        ? maxEndNanos - minStartNanos
                        : 0L;

        final String formattedTotalDuration =
                formatDuration(totalDurationNanos);

        final String timestampStr = ZonedDateTime.now(
                ZoneId.systemDefault()
        ).format(TIMESTAMP_FORMATTER);

        final StringBuilder rowsBuilder = new StringBuilder();

        for (LoggedTestResult testResult : results) {
            final boolean success = testResult.result().success();

            final String badgeClass =
                    success ? "badge-passed" : "badge-failed";

            final String badgeText =
                    success ? "PASSED" : "FAILED";

            final String durationStr =
                    formatDuration(testResult.getDurationNanos());

            final String messageText =
                    escapeHtml(testResult.result().message());

            rowsBuilder.append("                    <tr>\n")
                    .append("                        <td><span class=\"badge ")
                    .append(badgeClass)
                    .append("\">")
                    .append(badgeText)
                    .append("</span></td>\n")

                    .append("                        <td class=\"test-id\">")
                    .append(escapeHtml(testResult.testId()))
                    .append("</td>\n")

                    .append("                        <td>")
                    .append(testResult.priority())
                    .append("</td>\n")

                    .append("                        <td>")
                    .append(durationStr)
                    .append("</td>\n")

                    .append("                        <td><div class=\"message")
                    .append(success ? "" : " message-error")
                    .append("\">")
                    .append(messageText)
                    .append("</div></td>\n")

                    .append("                    </tr>\n");
        }

        if (results.isEmpty()) {
            rowsBuilder.append("                    <tr>\n")
                    .append("                        <td colspan=\"5\" ")
                    .append("style=\"text-align: center; color: var(--text-secondary);\">")
                    .append("No tests were executed.")
                    .append("</td>\n")
                    .append("                    </tr>\n");
        }

        final String reportHtml = templateContent
                .replace(
                        "{{GENERATION_TIMESTAMP}}",
                        escapeHtml(timestampStr)
                )
                .replace(
                        "{{TOTAL_TESTS}}",
                        String.valueOf(totalTests)
                )
                .replace(
                        "{{PASSED_TESTS}}",
                        String.valueOf(passedTests)
                )
                .replace(
                        "{{FAILED_TESTS}}",
                        String.valueOf(failedTests)
                )
                .replace(
                        "{{PASS_RATE}}",
                        String.format(Locale.ENGLISH, "%.1f", passRate)
                )
                .replace(
                        "{{TOTAL_DURATION}}",
                        formattedTotalDuration
                )
                .replace(
                        "{{TEST_TABLE_ROWS}}",
                        rowsBuilder.toString()
                );

        final Path outputPath = REPORT_DIRECTORY
                .resolve(REPORT_FILE_NAME)
                .toAbsolutePath()
                .normalize();

        Files.createDirectories(outputPath.getParent());

        Files.writeString(
                outputPath,
                reportHtml,
                StandardCharsets.UTF_8
        );

        return outputPath;
    }

    private static String readTemplateResource() throws IOException {
        try (InputStream inputStream =
                     HtmlReportGenerator.class.getResourceAsStream(
                             TEMPLATE_RESOURCE
                     )) {

            if (inputStream == null) {
                throw new IOException(
                        "Report template resource not found: "
                                + TEMPLATE_RESOURCE
                );
            }

            return new String(
                    inputStream.readAllBytes(),
                    StandardCharsets.UTF_8
            );
        }
    }

    private static String formatDuration(long nanos) {
        final double ms =
                (double) nanos / 1_000_000.0;

        if (ms < 1000) {
            return String.format(
                    Locale.ENGLISH,
                    "%.2f ms",
                    ms
            );
        }

        final double seconds = ms / 1000.0;

        return String.format(
                Locale.ENGLISH,
                "%.2f s",
                seconds
        );
    }

    private static String escapeHtml(String text) {
        if (text == null) 
            return "";

        return text
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#39;");
    }
}