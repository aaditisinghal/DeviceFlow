package io.aaditi.deviceflow.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfiguration {
    @Bean
    OpenAPI deviceFlowOpenApi() {
        return new OpenAPI().info(new Info()
                .title("DeviceFlow API")
                .version("v1")
                .description("Inventory, procurement, customer-order, and fulfillment operations API."));
    }
}
