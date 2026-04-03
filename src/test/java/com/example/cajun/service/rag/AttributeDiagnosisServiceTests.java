package com.example.cajun.service.rag;

import com.example.cajun.config.AttributeDiagnosisProperties;
import com.example.cajun.service.llm.TerminalLLMService;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AttributeDiagnosisServiceTests {

    @Test
    void supportsReturnsFalseForIrrelevantMessage() {
        AttributeDiagnosisService service = buildService(
                mock(TerminalLLMService.class),
                mock(AttributeMappingRepository.class)
        );

        assertFalse(service.supports("What is the weather today?"));
    }

    @Test
    void supportsReturnsTrueWhenLLMConfirmsAttributeQuestion() {
        TerminalLLMService llm = mock(TerminalLLMService.class);
        when(llm.call(contains("missing from a response"))).thenReturn("yes");

        AttributeDiagnosisService service = buildService(llm, mock(AttributeMappingRepository.class));

        assertTrue(service.supports("Why is userId missing from the response?"));
    }

    @Test
    void supportsReturnsFalseWhenLLMSaysNo() {
        TerminalLLMService llm = mock(TerminalLLMService.class);
        when(llm.call(anyString())).thenReturn("no");

        AttributeDiagnosisService service = buildService(llm, mock(AttributeMappingRepository.class));

        assertFalse(service.supports("Why is the field missing?"));
    }

    @Test
    void retrieveReturnsNullWhenLLMCannotExtractAttributeName() {
        TerminalLLMService llm = mock(TerminalLLMService.class);
        when(llm.call(contains("extract the exact attribute"))).thenReturn("  ");

        AttributeDiagnosisService service = buildService(llm, mock(AttributeMappingRepository.class));

        Map<String, Object> result = service.retrieve("something vague");
        assertTrue(result == null || result.isEmpty());
    }

    @Test
    void retrievePopulatesContextFromMappingAndTestRequest() {
        TerminalLLMService llm = mock(TerminalLLMService.class);
        when(llm.call(contains("extract the exact attribute"))).thenReturn("userId");

        AttributeMappingRepository repository = mock(AttributeMappingRepository.class);
        when(repository.findByAttribute("userId"))
                .thenReturn(Optional.of(new AttributeMapping("user.id", "User identifier")));
        when(repository.getAllMappings()).thenReturn(Map.of(
                "userId", new AttributeMapping("user.id", "User identifier")));

        AttributeDiagnosisService service = buildService(llm, repository);

        Map<String, Object> context = service.retrieve("Why is userId missing?");

        assertNotNull(context);
        assertTrue(context.containsKey("attributeName"));
        assertTrue(context.containsKey("mapping"));
        assertTrue(context.containsKey("thirdPartyResponse"));
        assertTrue(context.containsKey("actualResponse"));
    }

    @Test
    void augmentBuildsPromptContainingKeyInfo() {
        AttributeDiagnosisService service = buildService(
                mock(TerminalLLMService.class),
                mock(AttributeMappingRepository.class)
        );

        Map<String, Object> context = Map.of(
                "attributeName", "userId",
                "mapping", "thirdPartyPath=user.id; description=User identifier",
                "allMappings", "  - userId → user.id\n",
                "thirdPartyResponse", "{\"user\":{\"id\":\"123\"}}",
                "actualResponse", "{\"orderId\":\"ORD-001\"}"
        );

        String prompt = service.augment("Why is userId missing?", context);

        assertNotNull(prompt);
        assertTrue(prompt.contains("userId"));
        assertTrue(prompt.contains("user.id"));
        assertTrue(prompt.contains("{\"user\":{\"id\":\"123\"}}"));
        assertTrue(prompt.contains("{\"orderId\":\"ORD-001\"}"));
    }

    @Test
    void extractsInlineJsonFromUserMessage() {
        TerminalLLMService llm = mock(TerminalLLMService.class);
        when(llm.call(contains("extract the exact attribute"))).thenReturn("orderId");

        AttributeMappingRepository repository = mock(AttributeMappingRepository.class);
        when(repository.findByAttribute("orderId")).thenReturn(Optional.empty());
        when(repository.getAllMappings()).thenReturn(Map.of());

        AttributeDiagnosisService service = buildService(llm, repository);

        String messageWithJson = "Why is orderId missing? {\"order\":{\"reference\":\"REF-99\"}}";
        Map<String, Object> context = service.retrieve(messageWithJson);

        assertNotNull(context);
        assertTrue(context.get("thirdPartyResponse").toString().contains("REF-99"));
    }

    // ─── helpers ──────────────────────────────────────────────────────────────

    private static AttributeDiagnosisService buildService(TerminalLLMService llm,
                                                          AttributeMappingRepository repository) {
        AttributeDiagnosisProperties props = new AttributeDiagnosisProperties();
        props.setTestEndpointUrl("http://localhost:9999/no-op");
        props.setDefaultThirdPartyResponse("{\"user\":{\"id\":\"test-123\"}}");
        props.setTestRequestBodyTemplate("{\"thirdPartyData\": ${thirdPartyResponse}}");

        RestClient.Builder builder = mock(RestClient.Builder.class);
        RestClient restClient = mock(RestClient.class);
        when(builder.build()).thenReturn(restClient);

        return new AttributeDiagnosisService(llm, repository, props, builder);
    }
}

