package com.bookstore.shared.infrastructure;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import java.util.List;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Tài liệu API tại /swagger-ui.html, có nút Authorize để dán access token. */
@Configuration
class OpenApiConfig {

    @Bean
    OpenAPI bookstoreOpenApi() {
        return new OpenAPI()
                .info(new Info().title("Bookstore Online API").version("v1"))
                .components(new Components().addSecuritySchemes("bearer",
                        new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT")))
                .addSecurityItem(new SecurityRequirement().addList("bearer"));
    }

    /** API công khai (đăng ký, đăng nhập, refresh, logout) không cần token nên không hiện ổ khóa trong Swagger. */
    @Bean
    OpenApiCustomizer publicEndpoints() {
        var open = List.of("/api/auth/register", "/api/auth/login", "/api/auth/refresh", "/api/auth/logout");
        return api -> open.forEach(path -> {
            var item = api.getPaths() == null ? null : api.getPaths().get(path);
            if (item != null) {
                item.readOperations().forEach(op -> op.setSecurity(List.of()));
            }
        });
    }
}
