package com.example.cajun.service.rag;

import com.example.cajun.config.AttributeDiagnosisProperties;
import com.example.cajun.service.llm.TerminalLLMService;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * RAG implementation that diagnoses why a specific attribute is missing from a response
 * or why it holds an unexpected value.
 *
 * Pipeline:
 * 1. Retrieval  – LLM extracts the attribute name from the question; reads the mapping
 *                 from attribute-mapping.json; fires a customizable test request whose
 *                 body contains the third-party response; collects the actual response.
 * 2. Augmentation – Builds an analytical prompt from mapping rule + third-party payload
 *                   + actual response.
 * 3. Generation  – LLM explains the root cause.
 */
@Service
@Order(2)
public class AttributeDiagnosisService implements RAGService {

    private final TerminalLLMService terminalLLMService;
    private final AttributeMappingRepository mappingRepository;
    private final AttributeDiagnosisProperties properties;
    private final RestClient restClient;

    public AttributeDiagnosisService(TerminalLLMService terminalLLMService,
                                     AttributeMappingRepository mappingRepository,
                                     AttributeDiagnosisProperties properties,
                                     RestClient.Builder restClientBuilder) {
        this.terminalLLMService = terminalLLMService;
        this.mappingRepository = mappingRepository;
        this.properties = properties;
        this.restClient = restClientBuilder.build();
    }

    // ─── RAGService ────────────────────────────��──────────────────────────────

    @Override
    public boolean supports(String message) {
        if (message == null || message.isBlank()) {
            return false;
        }

        // Cheap keyword pre-check to avoid unnecessary LLM calls
        String lower = message.toLowerCase();
        boolean hasCandidateKeyword = lower.contains("attribute") || lower.contains("field")
                || lower.contains("missing") || lower.contains("why is")
                || lower.contains("why does") || lower.contains("not present")
                || lower.contains("not in response") || lower.contains("not appearing");

        if (!hasCandidateKeyword) {
            return false;
        }

        String prompt = "Is the following user message asking about why a specific attribute or field "
                + "is missing from a response, or why it holds a certain value? "
                + "Answer with ONLY 'yes' or 'no', nothing else.\n\n" + message;

        String llmResponse = terminalLLMService.call(prompt);
        return llmResponse != null && llmResponse.toLowerCase().trim().startsWith("yes");
    }

    /**
     * Retrieval phase:
     * 1. LLM extracts the attribute name the user is asking about.
     * 2. The mapping file is consulted for the attribute's third-party source path.
     * 3. A configurable test request is sent to the test endpoint, with the third-party
     *    response embedded in the body.
     * 4. The actual response from the endpoint is captured.
     */
    @Override
    public Map<String, Object> retrieve(String message) {
        // Step 1: extract attribute name via LLM
        String attributePrompt = "From the following question, extract the exact attribute or field name "
                + "the user is asking about. Reply with ONLY the attribute name, nothing else.\n\n" + message;

        String attributeName = terminalLLMService.call(attributePrompt);
        if (attributeName == null || attributeName.isBlank()) {
            return null;
        }
        attributeName = attributeName.trim();

        // Step 2: look up the mapping
        Optional<AttributeMapping> mappingOpt = mappingRepository.findByAttribute(attributeName);
        String allMappings = formatAllMappings();

        // Step 3: extract third-party JSON from user message if provided, else use default
        String thirdPartyResponse = extractJsonFromMessage(message);
        if (thirdPartyResponse == null) {
            thirdPartyResponse = properties.getDefaultThirdPartyResponse();
        }

        // Step 4: fire the customizable test request
        String actualResponse = executeTestRequest(thirdPartyResponse);

        Map<String, Object> context = new HashMap<>();
        context.put("attributeName", attributeName);
        context.put("mapping", mappingOpt.map(m -> "thirdPartyPath=" + m.thirdPartyPath()
                + "; description=" + m.description()).orElse("No mapping found for this attribute."));
        context.put("allMappings", allMappings);
        context.put("thirdPartyResponse", thirdPartyResponse);
        context.put("actualResponse", actualResponse != null ? actualResponse : "Test request failed or returned no response.");
        return context;
    }

    /**
     * Augmentation phase: assembles the LLM prompt from the retrieved context.
     */
    @Override
    public String augment(String message, Map<String, Object> retrievedData) {
        if (retrievedData == null || retrievedData.isEmpty()) {
            return null;
        }

        return String.format(
                "User's question: %s\n\n"
                + "Attribute mapping (from attribute-mapping.json):\n"
                + "- Attribute asked about: %s\n"
                + "- Mapping rule: %s\n\n"
                + "All known attribute mappings for reference:\n%s\n"
                + "Third-party response used in the test request:\n%s\n\n"
                + "Actual response returned by the system for that test request:\n%s\n\n"
                + "Based on the mapping rule, the third-party response, and the actual response above, "
                + "explain why the attribute '%s' is missing or has an unexpected value. "
                + "Be specific about which third-party field should have populated it and what went wrong.",
                message,
                retrievedData.get("attributeName"),
                retrievedData.get("mapping"),
                retrievedData.get("allMappings"),
                retrievedData.get("thirdPartyResponse"),
                retrievedData.get("actualResponse"),
                retrievedData.get("attributeName")
        );
    }

    /**
     * Generation phase: LLM produces the final diagnostic explanation.
     */
    @Override
    public String generate(String augmentedPrompt) {
        if (augmentedPrompt == null || augmentedPrompt.isBlank()) {
            return "Unable to diagnose the attribute issue at this time.";
        }

        String result = terminalLLMService.call(augmentedPrompt);
        return result != null ? result : "Unable to diagnose the attribute issue at this time.";
    }

    /**
     * Full RAG pipeline entry point.
     */
    @Override
    public String process(String message) {
        Map<String, Object> retrievedData = retrieve(message);
        if (retrievedData == null) {
            return "I could not identify which attribute you are asking about.";
        }

        String augmentedPrompt = augment(message, retrievedData);
        if (augmentedPrompt == null) {
            return "I could not build a diagnostic context for this question.";
        }

        return generate(augmentedPrompt);
    }

    // ─── Helpers ──────────────────────────────────────────────────────────────

    private String executeTestRequest(String thirdPartyResponse) {
        try {
            String body = properties.getTestRequestBodyTemplate()
                    .replace("${thirdPartyResponse}", thirdPartyResponse);

            return restClient.post()
                    .uri(properties.getTestEndpointUrl())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(String.class);
        } catch (Exception e) {
            return "Test request error: " + e.getMessage();
        }
    }

    private String formatAllMappings() {
        Map<String, AttributeMapping> all = mappingRepository.getAllMappings();
        if (all.isEmpty()) {
            return "(no mappings loaded)\n";
        }

        StringBuilder sb = new StringBuilder();
        all.forEach((attr, mapping) ->
                sb.append(String.format("  - %s → %s (%s)\n",
                        attr, mapping.thirdPartyPath(), mapping.description())));
        return sb.toString();
    }

    /**
     * Attempts to extract a JSON object or array from the user's message.
     * Returns null if none is found.
     */
    private String extractJsonFromMessage(String message) {
        int start = message.indexOf('{');
        if (start == -1) {
            start = message.indexOf('[');
        }
        if (start == -1) {
            return null;
        }

        int depth = 0;
        char open = message.charAt(start);
        char close = open == '{' ? '}' : ']';

        for (int i = start; i < message.length(); i++) {
            char c = message.charAt(i);
            if (c == open) depth++;
            else if (c == close) depth--;
            if (depth == 0) {
                return message.substring(start, i + 1);
            }
        }

        return null;
    }
}

