package com.koa.payments.documentation;

import com.koa.payments.payment.service.PaymentService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
		"spring.autoconfigure.exclude=org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration,"
				+ "org.springframework.boot.hibernate.autoconfigure.HibernateJpaAutoConfiguration,"
				+ "org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration",
		"security.api-key=test-api-key"
})
@AutoConfigureMockMvc(addFilters = true)
class OpenApiSecurityIntegrationTest {

	private static final String API_KEY_HEADER = "X-API-KEY";

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private PaymentService paymentService;

	@Test
	void servesSwaggerUiResourcesWithoutApiKey() throws Exception {
		mockMvc.perform(get("/swagger-ui.html"))
				.andExpect(status().is3xxRedirection())
				.andExpect(header().string(HttpHeaders.LOCATION, "/swagger-ui/index.html"));

		mockMvc.perform(get("/swagger-ui/index.html"))
				.andExpect(status().isOk())
				.andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_HTML))
				.andExpect(content().string(containsString("Swagger UI")));

		mockMvc.perform(get("/v3/api-docs/swagger-config"))
				.andExpect(status().isOk())
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON));
	}

	@Test
	void keepsPaymentOperationsProtectedWithoutOrWithInvalidApiKey() throws Exception {
		mockMvc.perform(get("/payments/12345"))
				.andExpect(status().isUnauthorized());

		mockMvc.perform(get("/payments/12345")
					.header(API_KEY_HEADER, "invalid-api-key"))
				.andExpect(status().isUnauthorized());

		mockMvc.perform(post("/payments"))
				.andExpect(status().isUnauthorized());

		mockMvc.perform(post("/payments")
					.header(API_KEY_HEADER, "invalid-api-key"))
				.andExpect(status().isUnauthorized());

		mockMvc.perform(get("/swagger-ui.evil"))
				.andExpect(status().isUnauthorized());

		mockMvc.perform(get("/v3/api-docs-evil"))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void rejectsNonGetDocumentationRequestsWithoutApiKey() throws Exception {
		mockMvc.perform(post("/swagger-ui.html"))
				.andExpect(status().isUnauthorized());

		mockMvc.perform(post("/swagger-ui/index.html"))
				.andExpect(status().isUnauthorized());

		mockMvc.perform(post("/v3/api-docs"))
				.andExpect(status().isUnauthorized());

		mockMvc.perform(post("/v3/api-docs/swagger-config"))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void publishesApiKeySecurityForPaymentsAndKeepsHealthPublic() throws Exception {
		mockMvc.perform(get("/v3/api-docs"))
				.andExpect(status().isOk())
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
				.andExpect(jsonPath("$.components.securitySchemes['X-API-KEY'].type").value("apiKey"))
				.andExpect(jsonPath("$.components.securitySchemes['X-API-KEY'].in").value("header"))
				.andExpect(jsonPath("$.components.securitySchemes['X-API-KEY'].name").value(API_KEY_HEADER))
				.andExpect(jsonPath("$.paths['/payments'].post.security[0]['X-API-KEY']").isArray())
				.andExpect(jsonPath(
						"$.paths['/payments/{numeroCredito}'].get.security[0]['X-API-KEY']")
						.isArray())
				.andExpect(jsonPath("$.paths['/health'].get.security").doesNotExist());
	}

	@Test
	void keepsHealthEndpointPublic() throws Exception {
		mockMvc.perform(get("/health"))
				.andExpect(status().isOk())
				.andExpect(content().string("OK"));

		mockMvc.perform(post("/health"))
				.andExpect(status().isUnauthorized());
	}

}
