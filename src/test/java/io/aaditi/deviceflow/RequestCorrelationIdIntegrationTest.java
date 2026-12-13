package io.aaditi.deviceflow;

import io.aaditi.deviceflow.common.RequestCorrelationIdFilter;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class RequestCorrelationIdIntegrationTest {
    @Autowired MockMvc mockMvc;

    @Test
    void preservesSafeClientRequestIdInResponse() throws Exception {
        mockMvc.perform(get("/api/v1/inventory").header(RequestCorrelationIdFilter.HEADER_NAME, "trace-123_abc"))
                .andExpect(status().isOk())
                .andExpect(header().string(RequestCorrelationIdFilter.HEADER_NAME, "trace-123_abc"));
    }

    @Test
    void generatesRequestIdWhenHeaderIsMissing() throws Exception {
        mockMvc.perform(get("/api/v1/inventory"))
                .andExpect(status().isOk())
                .andExpect(header().string(RequestCorrelationIdFilter.HEADER_NAME,
                        matchesPattern("[0-9a-fA-F-]{36}")));
    }

    @Test
    void replacesUnsafeRequestIdInsteadOfReflectingIt() throws Exception {
        mockMvc.perform(get("/api/v1/inventory").header(RequestCorrelationIdFilter.HEADER_NAME, "bad\r\nheader"))
                .andExpect(status().isOk())
                .andExpect(header().string(RequestCorrelationIdFilter.HEADER_NAME,
                        matchesPattern("[0-9a-fA-F-]{36}")));
    }
}
