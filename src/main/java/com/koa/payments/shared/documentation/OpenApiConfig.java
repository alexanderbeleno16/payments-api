package com.koa.payments.shared.documentation;

import com.koa.payments.security.ApiKeyFilter;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class OpenApiConfig {

	public static final String API_KEY_SECURITY_SCHEME = ApiKeyFilter.API_KEY_HEADER;

	@Bean
	OpenAPI paymentsOpenApi() {
		return new OpenAPI()
				.info(new Info()
						.title("Payments API")
						.description("API for registering and querying credit payments")
						.version("1.0.0"))
				.components(new Components()
						.addSecuritySchemes(
								API_KEY_SECURITY_SCHEME,
								new SecurityScheme()
										.type(SecurityScheme.Type.APIKEY)
										.in(SecurityScheme.In.HEADER)
										.name(ApiKeyFilter.API_KEY_HEADER)));
	}

}
