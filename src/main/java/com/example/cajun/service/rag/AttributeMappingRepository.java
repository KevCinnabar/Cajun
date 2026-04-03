package com.example.cajun.service.rag;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.InputStream;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

@Component
public class AttributeMappingRepository {

    private final Map<String, AttributeMapping> mappings;

    public AttributeMappingRepository(
            @Value("${app.attribute.diagnosis.mapping-file-path:attribute-mapping.json}") String mappingFilePath) {
        this.mappings = loadMappings(mappingFilePath);
    }

    public Optional<AttributeMapping> findByAttribute(String attributeName) {
        return Optional.ofNullable(mappings.get(attributeName));
    }

    public Map<String, AttributeMapping> getAllMappings() {
        return mappings;
    }

    private Map<String, AttributeMapping> loadMappings(String path) {
        try {
            InputStream stream = getClass().getClassLoader().getResourceAsStream(path);
            if (stream == null) {
                return Collections.emptyMap();
            }

            ObjectMapper mapper = new ObjectMapper();
            JsonNode root = mapper.readTree(stream);
            Map<String, AttributeMapping> result = new LinkedHashMap<>();

            root.fields().forEachRemaining(entry -> {
                JsonNode node = entry.getValue();
                result.put(entry.getKey(), new AttributeMapping(
                        node.path("thirdPartyPath").asText(""),
                        node.path("description").asText("")
                ));
            });

            return Collections.unmodifiableMap(result);
        } catch (Exception e) {
            return Collections.emptyMap();
        }
    }
}

