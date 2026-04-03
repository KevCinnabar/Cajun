package com.example.cajun.service;

import com.example.cajun.config.TerminalChatProperties;
import com.example.cajun.service.llm.TerminalCommandResult;
import com.example.cajun.service.llm.TerminalCommandRunner;
import com.example.cajun.service.rag.MetricsDiagnosisService;
import com.example.cajun.service.tools.PrometheusToolService;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class MetricsDiagnosisServiceTests {

    @Test
    void supportsReturnsTrueWhenLLMSaysYes() {
        TerminalChatProperties terminalChatProperties = mock(TerminalChatProperties.class);
        TerminalCommandRunner terminalCommandRunner = mock(TerminalCommandRunner.class);
        PrometheusToolService prometheusToolService = mock(PrometheusToolService.class);

        when(terminalChatProperties.getCommand()).thenReturn("test-llm");
        when(terminalChatProperties.getArgs()).thenReturn(java.util.List.of());
        when(terminalChatProperties.isAppendMessageAsArgument()).thenReturn(true);
        when(terminalChatProperties.getTimeoutSeconds()).thenReturn(60L);

        when(terminalCommandRunner.run(anyString(), anyString(), anyString()))
                .thenReturn(new TerminalCommandResult(0, "yes", false));

        MetricsDiagnosisService service = new MetricsDiagnosisService(
                terminalChatProperties,
                terminalCommandRunner,
                prometheusToolService
        );

        assertTrue(service.supports("Metric A has a spike"));
    }

    @Test
    void supportsReturnsFalseWhenLLMSaysNo() {
        TerminalChatProperties terminalChatProperties = mock(TerminalChatProperties.class);
        TerminalCommandRunner terminalCommandRunner = mock(TerminalCommandRunner.class);
        PrometheusToolService prometheusToolService = mock(PrometheusToolService.class);

        when(terminalChatProperties.getCommand()).thenReturn("test-llm");
        when(terminalChatProperties.getArgs()).thenReturn(java.util.List.of());
        when(terminalChatProperties.isAppendMessageAsArgument()).thenReturn(true);
        when(terminalChatProperties.getTimeoutSeconds()).thenReturn(60L);

        when(terminalCommandRunner.run(anyString(), anyString(), anyString()))
                .thenReturn(new TerminalCommandResult(0, "no", false));

        MetricsDiagnosisService service = new MetricsDiagnosisService(
                terminalChatProperties,
                terminalCommandRunner,
                prometheusToolService
        );

        assertFalse(service.supports("Tell me a joke"));
    }

    @Test
    void diagnoseUsesLLMToExtractMetricAndAnalyze() {
        TerminalChatProperties terminalChatProperties = mock(TerminalChatProperties.class);
        TerminalCommandRunner terminalCommandRunner = mock(TerminalCommandRunner.class);
        PrometheusToolService prometheusToolService = mock(PrometheusToolService.class);

        when(terminalChatProperties.getCommand()).thenReturn("test-llm");
        when(terminalChatProperties.getArgs()).thenReturn(java.util.List.of());
        when(terminalChatProperties.isAppendMessageAsArgument()).thenReturn(true);
        when(terminalChatProperties.getTimeoutSeconds()).thenReturn(60L);

        when(prometheusToolService.querySingleValue(contains("metric_a"))).thenReturn(2.0);
        when(prometheusToolService.querySingleValue(contains("metric_b"))).thenReturn(1.8);
        when(prometheusToolService.querySingleValue(contains("metric_c"))).thenReturn(1.1);

        when(terminalCommandRunner.run(anyString(), anyString(), anyString()))
                .thenReturn(new TerminalCommandResult(0, "A", false))
                .thenReturn(new TerminalCommandResult(0, "Metric B is causing the spike due to high CPU usage.", false));

        MetricsDiagnosisService service = new MetricsDiagnosisService(
                terminalChatProperties,
                terminalCommandRunner,
                prometheusToolService
        );

        String result = service.diagnose("Metrics A has a spike");
        assertTrue(result.contains("Metric B") || result.contains("CPU"));
    }
}
