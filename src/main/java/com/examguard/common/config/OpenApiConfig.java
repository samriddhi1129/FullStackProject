package com.examguard.common.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI examGuardOpenApi() {
        return new OpenAPI()
            .info(new Info()
                .title("Browser Overlay Detection Dashboard API")
                .description("First-party page-integrity monitoring and advisory review cue API")
                .version("v1"));
    }
}
