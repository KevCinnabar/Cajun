package com.example.cajun.service;

import com.example.cajun.config.TerminalChatProperties;
import com.example.cajun.service.llm.TerminalClientChatService;
import com.example.cajun.service.llm.TerminalCommandResult;
import com.example.cajun.service.rag.MetricsDiagnosisService;
import com.example.cajun.service.rag.RAGService;
import com.example.cajun.service.tools.PrometheusToolService;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class TerminalClientChatServiceTests {

    @Test
    void returnsValidationMessageForBlankInput() {
        TerminalChatProperties properties = createDefaultProperties();
        RAGService ragService = mock(RAGService.class);
        PrometheusToolService prometheusToolService = mock(PrometheusToolService.class);
        TerminalClientChatService service = new TerminalClientChatService(
                properties,
                (command, stdinText, timeout) -> new TerminalCommandResult(0, "ignored", false),
                List.of(ragService),
                prometheusToolService
        );

        assertEquals("Please provide a non-empty message.", service.chat("   "));
        verifyNoInteractions(ragService);
        verifyNoInteractions(prometheusToolService);
    }

    @Test
    void appendsPromptAsArgumentWhenConfigured() {
        TerminalChatProperties properties = createDefaultProperties();
        RAGService ragService = mock(RAGService.class);
        PrometheusToolService prometheusToolService = mock(PrometheusToolService.class);
        TerminalClientChatService service = new TerminalClientChatService(
                properties,
                (command, stdinText, timeout) -> {
                    assertEquals(List.of("my-llm-cli", "chat", "--model", "demo", "hello"), command);
                    assertNull(stdinText);
                    assertEquals(Duration.ofSeconds(60), timeout);
                    return new TerminalCommandResult(0, "terminal-output", false);
                },
                List.of(ragService),
                prometheusToolService
        );

        assertEquals("terminal-output", service.chat("hello"));
        verify(ragService).supports("hello");
        verifyNoInteractions(prometheusToolService);
    }

    @Test
    void writesPromptToStdinWhenArgumentModeDisabled() {
        TerminalChatProperties properties = createDefaultProperties();
        properties.setAppendMessageAsArgument(false);
        RAGService ragService = mock(RAGService.class);
        PrometheusToolService prometheusToolService = mock(PrometheusToolService.class);

        TerminalClientChatService service = new TerminalClientChatService(
                properties,
                (command, stdinText, timeout) -> {
                    assertEquals(List.of("my-llm-cli", "chat", "--model", "demo"), command);
                    assertEquals("hi" + System.lineSeparator(), stdinText);
                    return new TerminalCommandResult(0, "response-from-stdin", false);
                },
                List.of(ragService),
                prometheusToolService
        );

        assertEquals("response-from-stdin", service.chat("hi"));
        verify(ragService).supports("hi");
        verifyNoInteractions(prometheusToolService);
    }

    @Test
    void returnsFriendlyTimeoutMessage() {
        TerminalChatProperties properties = createDefaultProperties();
        RAGService ragService = mock(RAGService.class);
        PrometheusToolService prometheusToolService = mock(PrometheusToolService.class);
        TerminalClientChatService service = new TerminalClientChatService(
                properties,
                (command, stdinText, timeout) -> new TerminalCommandResult(124, "", true),
                List.of(ragService),
                prometheusToolService
        );

        assertEquals("The terminal LLM command timed out.", service.chat("hello"));
        verify(ragService).supports("hello");
        verifyNoInteractions(prometheusToolService);
    }

    @Test
    void returnsConfigMessageWhenCommandMissing() {
        TerminalChatProperties properties = createDefaultProperties();
        properties.setCommand(" ");
        RAGService ragService = mock(RAGService.class);
        PrometheusToolService prometheusToolService = mock(PrometheusToolService.class);

        TerminalClientChatService service = new TerminalClientChatService(
                properties,
                (command, stdinText, timeout) -> new TerminalCommandResult(0, "should-not-run", false),
                List.of(ragService),
                prometheusToolService
        );

        assertEquals("Terminal LLM command is not configured.", service.chat("hello"));
        verify(ragService).supports("hello");
        verifyNoInteractions(prometheusToolService);
    }

    @Test
    void routesPrometheusToolCallWithoutRunningTerminalCommand() {
        TerminalChatProperties properties = createDefaultProperties();
        RAGService ragService = mock(RAGService.class);
        PrometheusToolService prometheusToolService = mock(PrometheusToolService.class);
        when(prometheusToolService.queryMetrics()).thenReturn("node-a=1");

        TerminalClientChatService service = new TerminalClientChatService(
                properties,
                (command, stdinText, timeout) -> {
                    throw new AssertionError("Terminal command runner must not be called for tool call.");
                },
                List.of(ragService),
                prometheusToolService
        );

        assertEquals("node-a=1", service.chat("get_prometheus_metrics"));
        verify(ragService).supports("get_prometheus_metrics");
    }

    @Test
    void routesToFirstMatchingRAGAndSkipsRest() {
        TerminalChatProperties properties = createDefaultProperties();
        RAGService firstRAG = mock(RAGService.class);
        RAGService secondRAG = mock(RAGService.class);
        PrometheusToolService prometheusToolService = mock(PrometheusToolService.class);

        when(firstRAG.supports("Metrics A has a spike")).thenReturn(true);
        when(firstRAG.process("Metrics A has a spike")).thenReturn("A is spiking due to B.");

        TerminalClientChatService service = new TerminalClientChatService(
                properties,
                (command, stdinText, timeout) -> {
                    throw new AssertionError("Terminal runner must not be called.");
                },
                List.of(firstRAG, secondRAG),
                prometheusToolService
        );

        assertEquals("A is spiking due to B.", service.chat("Metrics A has a spike"));
        verifyNoInteractions(secondRAG);
        verifyNoInteractions(prometheusToolService);
    }

    private static TerminalChatProperties createDefaultProperties() {
        TerminalChatProperties properties = new TerminalChatProperties();
        properties.setCommand("my-llm-cli");
        properties.setArgs(List.of("chat", "--model", "demo"));
        properties.setTimeoutSeconds(60);
        properties.setAppendMessageAsArgument(true);
        return properties;
    }
}


class TerminalClientChatServiceTests {

    @Test
    void returnsValidationMessageForBlankInput() {
        TerminalChatProperties properties = createDefaultProperties();
        MetricsDiagnosisService metricsDiagnosisService = mock(MetricsDiagnosisService.class);
        PrometheusToolService prometheusToolService = mock(PrometheusToolService.class);
        TerminalClientChatService service = new TerminalClientChatService(
                properties,
                (command, stdinText, timeout) -> new TerminalCommandResult(0, "ignored", false),
                metricsDiagnosisService,
                prometheusToolService
        );

        assertEquals("Please provide a non-empty message.", service.chat("   "));
        verifyNoInteractions(metricsDiagnosisService);
        verifyNoInteractions(prometheusToolService);
    }

    @Test
    void appendsPromptAsArgumentWhenConfigured() {
        TerminalChatProperties properties = createDefaultProperties();
        MetricsDiagnosisService metricsDiagnosisService = mock(MetricsDiagnosisService.class);
        PrometheusToolService prometheusToolService = mock(PrometheusToolService.class);
        TerminalClientChatService service = new TerminalClientChatService(
                properties,
                (command, stdinText, timeout) -> {
                    assertEquals(List.of("my-llm-cli", "chat", "--model", "demo", "hello"), command);
                    assertNull(stdinText);
                    assertEquals(Duration.ofSeconds(60), timeout);
                    return new TerminalCommandResult(0, "terminal-output", false);
                },
                metricsDiagnosisService,
                prometheusToolService
        );

        assertEquals("terminal-output", service.chat("hello"));
        verify(metricsDiagnosisService).supports("hello");
        verifyNoInteractions(prometheusToolService);
    }

    @Test
    void writesPromptToStdinWhenArgumentModeDisabled() {
        TerminalChatProperties properties = createDefaultProperties();
        properties.setAppendMessageAsArgument(false);
        MetricsDiagnosisService metricsDiagnosisService = mock(MetricsDiagnosisService.class);
        PrometheusToolService prometheusToolService = mock(PrometheusToolService.class);

        TerminalClientChatService service = new TerminalClientChatService(
                properties,
                (command, stdinText, timeout) -> {
                    assertEquals(List.of("my-llm-cli", "chat", "--model", "demo"), command);
                    assertEquals("hi" + System.lineSeparator(), stdinText);
                    return new TerminalCommandResult(0, "response-from-stdin", false);
                },
                metricsDiagnosisService,
                prometheusToolService
        );

        assertEquals("response-from-stdin", service.chat("hi"));
        verify(metricsDiagnosisService).supports("hi");
        verifyNoInteractions(prometheusToolService);
    }

    @Test
    void returnsFriendlyTimeoutMessage() {
        TerminalChatProperties properties = createDefaultProperties();
        MetricsDiagnosisService metricsDiagnosisService = mock(MetricsDiagnosisService.class);
        PrometheusToolService prometheusToolService = mock(PrometheusToolService.class);
        TerminalClientChatService service = new TerminalClientChatService(
                properties,
                (command, stdinText, timeout) -> new TerminalCommandResult(124, "", true),
                metricsDiagnosisService,
                prometheusToolService
        );

        assertEquals("The terminal LLM command timed out.", service.chat("hello"));
        verify(metricsDiagnosisService).supports("hello");
        verifyNoInteractions(prometheusToolService);
    }

    @Test
    void returnsConfigMessageWhenCommandMissing() {
        TerminalChatProperties properties = createDefaultProperties();
        properties.setCommand(" ");
        MetricsDiagnosisService metricsDiagnosisService = mock(MetricsDiagnosisService.class);
        PrometheusToolService prometheusToolService = mock(PrometheusToolService.class);

        TerminalClientChatService service = new TerminalClientChatService(
                properties,
                (command, stdinText, timeout) -> new TerminalCommandResult(0, "should-not-run", false),
                metricsDiagnosisService,
                prometheusToolService
        );

        assertEquals("Terminal LLM command is not configured.", service.chat("hello"));
        verify(metricsDiagnosisService).supports("hello");
        verifyNoInteractions(prometheusToolService);
    }

    @Test
    void routesPrometheusToolCallWithoutRunningTerminalCommand() {
        TerminalChatProperties properties = createDefaultProperties();
        MetricsDiagnosisService metricsDiagnosisService = mock(MetricsDiagnosisService.class);
        PrometheusToolService prometheusToolService = mock(PrometheusToolService.class);
        when(prometheusToolService.queryMetrics()).thenReturn("node-a=1");

        TerminalClientChatService service = new TerminalClientChatService(
                properties,
                (command, stdinText, timeout) -> {
                    throw new AssertionError("Terminal command runner must not be called for tool call.");
                },
                metricsDiagnosisService,
                prometheusToolService
        );

        assertEquals("node-a=1", service.chat("get_prometheus_metrics"));
        verify(metricsDiagnosisService).supports("get_prometheus_metrics");
    }

    @Test
    void routesSpikeDiagnosisWithoutRunningTerminalCommand() {
        TerminalChatProperties properties = createDefaultProperties();
        MetricsDiagnosisService metricsDiagnosisService = mock(MetricsDiagnosisService.class);
        PrometheusToolService prometheusToolService = mock(PrometheusToolService.class);
        when(metricsDiagnosisService.supports("Metrics A has a spike"))
                .thenReturn(true);
        when(metricsDiagnosisService.diagnose("Metrics A has a spike"))
                .thenReturn("Metric A is spiking due to metric B.");

        TerminalClientChatService service = new TerminalClientChatService(
                properties,
                (command, stdinText, timeout) -> {
                    throw new AssertionError("Terminal command runner must not be called for diagnosis route.");
                },
                metricsDiagnosisService,
                prometheusToolService
        );

        assertEquals("Metric A is spiking due to metric B.", service.chat("Metrics A has a spike"));
        verifyNoInteractions(prometheusToolService);
    }

    private static TerminalChatProperties createDefaultProperties() {
        TerminalChatProperties properties = new TerminalChatProperties();
        properties.setCommand("my-llm-cli");
        properties.setArgs(List.of("chat", "--model", "demo"));
        properties.setTimeoutSeconds(60);
        properties.setAppendMessageAsArgument(true);
        return properties;
    }
}




