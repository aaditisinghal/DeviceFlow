package io.aaditi.deviceflow;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.actuate.observability.AutoConfigureObservability;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "deviceflow.security.enabled=true",
        "deviceflow.security.issuer-uri=https://issuer.example.test/realms/deviceflow",
        "deviceflow.security.audience=deviceflow-api",
        "management.endpoints.web.exposure.include=health,info,prometheus",
        "PROMETHEUS_USERNAME=metrics-test",
        "PROMETHEUS_PASSWORD=metrics-test-password"
})
@AutoConfigureMockMvc
@AutoConfigureObservability
class ApiSecurityIntegrationTest {
    @Autowired MockMvc mockMvc;

    @MockBean JwtDecoder jwtDecoder;
    @Autowired JwtAuthenticationConverter jwtAuthenticationConverter;

    @Test
    void mapsKeycloakRealmRolesToSpringAuthorities() {
        Jwt token = Jwt.withTokenValue("test-token")
                .header("alg", "none")
                .claim("realm_access", Map.of("roles", List.of("viewer", "operator")))
                .build();

        var authentication = jwtAuthenticationConverter.convert(token);
        assertNotNull(authentication);
        assertTrue(authentication.getAuthorities().contains(new SimpleGrantedAuthority("ROLE_VIEWER")));
        assertTrue(authentication.getAuthorities().contains(new SimpleGrantedAuthority("ROLE_OPERATOR")));
    }

    @Test
    void rejectsRequestsWithoutBearerAuthentication() throws Exception {
        mockMvc.perform(get("/api/v1/inventory"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void viewerCanReadButCannotWriteInventory() throws Exception {
        mockMvc.perform(get("/api/v1/inventory")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_VIEWER"))))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/inventory/receipts")
                        .contentType("application/json")
                        .content("""
                                {"sku":"SECURITY-VIEWER","warehouseCode":"ATL-01","quantity":1}
                                """)
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_VIEWER"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void operatorCanAccessOperationalWriteEndpoints() throws Exception {
        mockMvc.perform(post("/api/v1/inventory/receipts")
                        .contentType("application/json")
                        .content("""
                                {"sku":"SECURITY-OPERATOR","warehouseCode":"ATL-01","quantity":2}
                                """)
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_OPERATOR"))))
                .andExpect(status().isCreated());
    }

    @Test
    void adminCanReadOperationalData() throws Exception {
        mockMvc.perform(get("/api/v1/inventory")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isOk());
    }

    @Test
    void prometheusRequiresDedicatedMetricsCredentials() throws Exception {
        mockMvc.perform(get("/actuator/prometheus"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/actuator/prometheus").with(httpBasic("metrics-test", "metrics-test-password")))
                .andExpect(status().isOk());
    }

    @Test
    void healthAndOpenApiRemainPublic() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk());
    }
}
