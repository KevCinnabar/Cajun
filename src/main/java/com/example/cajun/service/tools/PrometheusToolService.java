package com.example.cajun.service.tools;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class PrometheusToolService {

    private static final String HARD_CODED_QUERY = "up";
    private static final Pattern VALUE_PATTERN = Pattern.compile("\\[\\s*\"[^\"]+\"\\s*,\\s*\"([^\"]+)\"\\s*]\\s*");
    private final RestClient restClient;

    public PrometheusToolService(RestClient.Builder restClientBuilder,
                                 @Value("${app.prometheus.base-url:http://localhost:9090}") String baseUrl) {
        this.restClient = restClientBuilder.baseUrl(baseUrl).build();
    }

    public String queryMetrics() {
        return queryMetrics(HARD_CODED_QUERY);
    }

    public String queryMetrics(String query) {
        try {
            String response = restClient.get()
                    .uri(uriBuilder -> uriBuilder.path("/api/v1/query")
                            .queryParam("query", query)
                            .build())
                    .retrieve()
                    .body(String.class);

            if (response == null || response.isBlank()) {
                return "Prometheus returned an empty response.";
            }

            if (!response.contains("\"status\":\"success\"")) {
                return "Prometheus query failed.";
            }

            List<String> values = extractValues(response);
            if (values.isEmpty()) {
                return response;
            }

            return String.join(System.lineSeparator(), values);
        } catch (Exception e) {
            return "Failed to query Prometheus: " + e.getMessage();
        }
    }

    public Double querySingleValue(String query) {
        try {
            String response = restClient.get()
                    .uri(uriBuilder -> uriBuilder.path("/api/v1/query")
                            .queryParam("query", query)
                            .build())
                    .retrieve()
                    .body(String.class);

            if (response == null || response.isBlank() || !response.contains("\"status\":\"success\"")) {
                return null;
            }

            List<String> values = extractValues(response);
            if (values.isEmpty()) {
                return null;
            }

            return Double.parseDouble(values.get(0));
        } catch (Exception e) {
            return null;
        }
    }

    private List<String> extractValues(String response) {
        List<String> values = new ArrayList<>();
        Matcher matcher = VALUE_PATTERN.matcher(response);
        while (matcher.find()) {
            values.add(matcher.group(1));
        }
        return values;
    }
}

