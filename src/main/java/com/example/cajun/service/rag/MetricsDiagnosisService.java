package com.example.cajun.service.rag;

import com.example.cajun.service.llm.TerminalLLMService;
import com.example.cajun.service.tools.PrometheusToolService;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@Order(1)
public class MetricsDiagnosisService implements RAGService {

    private final TerminalLLMService terminalLLMService;
    private final PrometheusToolService prometheusToolService;

    public MetricsDiagnosisService(TerminalLLMService terminalLLMService,
                                   PrometheusToolService prometheusToolService) {
        this.terminalLLMService = terminalLLMService;
        this.prometheusToolService = prometheusToolService;
    }

    @Override
    public boolean supports(String message) {
        if (message == null || message.isBlank()) {
            return false;
        }

        String prompt = "Is the following user message asking about a specific metric having a spike or anomaly? "
                + "Answer with ONLY 'yes' or 'no', nothing else.\n\n" + message;

        String llmResponse = terminalLLMService.call(prompt);
        return llmResponse != null && llmResponse.toLowerCase().trim().startsWith("yes");
    }

    @Override
    public Map<String, Object> retrieve(String message) {
        String metricPrompt = "Extract the metric name from this question. "
                + "Reply with ONLY the metric name (single letter like A, B, C or short name like 'cpu', 'memory'). "
                + "Nothing else.\n\n" + message;

        String metricName = terminalLLMService.call(metricPrompt);
        if (metricName == null || metricName.isBlank()) {
            return null;
        }

        metricName = metricName.trim().toLowerCase();

        Map<String, Object> retrievedData = new HashMap<>();
        retrievedData.put("metricName", metricName);
        retrievedData.put("metricRatio", loadSpikeRatio(metricName));
        retrievedData.put("dependencyInfo", buildDependencyInfo());

        return retrievedData;
    }

    @Override
    public String augment(String message, Map<String, Object> retrievedData) {
        if (retrievedData == null || retrievedData.isEmpty()) {
            return null;
        }

        String metricName = (String) retrievedData.get("metricName");
        Double metricRatio = (Double) retrievedData.get("metricRatio");
        String dependencyInfo = (String) retrievedData.get("dependencyInfo");

        if (metricRatio == null) {
            return null;
        }

        return String.format(
                "User's question: %s\n\n"
                + "Prometheus metrics data:\n"
                + "- Metric %s spike ratio (max_5m / avg_1h): %.2f\n"
                + "%s\n\n"
                + "Based on the spike ratios above, determine the likely root cause of the spike in metric %s. "
                + "Provide a brief, clear diagnostic reason explaining which upstream metric likely caused it.",
                message,
                metricName.toUpperCase(),
                metricRatio,
                dependencyInfo,
                metricName.toUpperCase()
        );
    }

    @Override
    public String generate(String augmentedPrompt) {
        if (augmentedPrompt == null || augmentedPrompt.isBlank()) {
            return "Unable to analyze metrics at this time.";
        }

        String diagnosis = terminalLLMService.call(augmentedPrompt);
        return diagnosis != null ? diagnosis : "Unable to analyze metrics at this time.";
    }

    @Override
    public String process(String message) {
        Map<String, Object> retrievedData = retrieve(message);
        if (retrievedData == null) {
            return "I could not identify which metric to diagnose from your question.";
        }

        String augmentedPrompt = augment(message, retrievedData);
        if (augmentedPrompt == null) {
            String metricName = (String) retrievedData.get("metricName");
            return String.format("Could not retrieve metric %s spike data from Prometheus.", metricName);
        }

        return generate(augmentedPrompt);
    }

    public String diagnose(String message) {
        return process(message);
    }

    private String buildDependencyInfo() {
        StringBuilder sb = new StringBuilder();
        List<String> upstreamMetrics = List.of("b", "c");
        for (String upstream : upstreamMetrics) {
            Double ratio = loadSpikeRatio(upstream);
            String ratioStr = ratio != null ? String.format("%.2f", ratio) : "N/A";
            sb.append(String.format("- Upstream metric %s spike ratio: %s\n", upstream.toUpperCase(), ratioStr));
        }
        return sb.toString();
    }

    private Double loadSpikeRatio(String metricKey) {
        String currentQuery = "max_over_time(metric_" + metricKey + "[5m])";
        String baselineQuery = "avg_over_time(metric_" + metricKey + "[1h])";

        Double current = prometheusToolService.querySingleValue(currentQuery);
        Double baseline = prometheusToolService.querySingleValue(baselineQuery);
        if (current == null || baseline == null) {
            return null;
        }
        if (baseline <= 0.0d) {
            return current > 0.0d ? Double.POSITIVE_INFINITY : 1.0d;
        }
        return current / baseline;
    }
}
