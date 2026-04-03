package com.example.cajun.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.attribute.diagnosis")
public class AttributeDiagnosisProperties {

    private String mappingFilePath = "attribute-mapping.json";

    /**
     * URL of the endpoint that accepts a test request containing the third-party response.
     */
    private String testEndpointUrl = "http://localhost:8080/api/test-transform";

    private String testRequestMethod = "POST";

    /**
     * JSON body template sent to the test endpoint.
     * Use ${thirdPartyResponse} as a placeholder - it will be replaced with the actual third-party JSON.
     */
    private String testRequestBodyTemplate = "{\"thirdPartyData\": ${thirdPartyResponse}}";

    /**
     * Default third-party response payload used when no payload is supplied by the user.
     */
    private String defaultThirdPartyResponse = "{\"user\":{\"id\":\"test-user-123\"},\"order\":{\"reference\":\"ORD-001\"},\"pricing\":{\"total\":99.99}}";

    private long timeoutSeconds = 30;

    public String getMappingFilePath() { return mappingFilePath; }
    public void setMappingFilePath(String mappingFilePath) { this.mappingFilePath = mappingFilePath; }

    public String getTestEndpointUrl() { return testEndpointUrl; }
    public void setTestEndpointUrl(String testEndpointUrl) { this.testEndpointUrl = testEndpointUrl; }

    public String getTestRequestMethod() { return testRequestMethod; }
    public void setTestRequestMethod(String testRequestMethod) { this.testRequestMethod = testRequestMethod; }

    public String getTestRequestBodyTemplate() { return testRequestBodyTemplate; }
    public void setTestRequestBodyTemplate(String testRequestBodyTemplate) { this.testRequestBodyTemplate = testRequestBodyTemplate; }

    public String getDefaultThirdPartyResponse() { return defaultThirdPartyResponse; }
    public void setDefaultThirdPartyResponse(String defaultThirdPartyResponse) { this.defaultThirdPartyResponse = defaultThirdPartyResponse; }

    public long getTimeoutSeconds() { return timeoutSeconds; }
    public void setTimeoutSeconds(long timeoutSeconds) { this.timeoutSeconds = timeoutSeconds; }
}

