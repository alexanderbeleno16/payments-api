package com.koa.payments.health;

import com.koa.payments.security.SecurityConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(HealthController.class)
@Import(SecurityConfig.class)
@AutoConfigureMockMvc(addFilters = true)
@TestPropertySource(properties = "security.api-key=test-api-key")
class HealthControllerTest {

	private static final String API_KEY_HEADER = "X-API-KEY";

	@Autowired
	private MockMvc mockMvc;

	@Test
	void returnsOkAsPlainTextWithoutAuthentication() throws Exception {
		mockMvc.perform(get("/health"))
				.andExpect(status().isOk())
				.andExpect(header().string(HttpHeaders.CONTENT_TYPE, MediaType.TEXT_PLAIN_VALUE))
				.andExpect(content().string("OK"));
	}

	@Test
	void protectsHealthLookalikePathsWithoutAuthentication() throws Exception {
		mockMvc.perform(get("/health/"))
				.andExpect(status().isUnauthorized());

		mockMvc.perform(get("/healthz"))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void rejectsProtectedRequestWithoutCreatingSession() throws Exception {
		mockMvc.perform(get("/payments"))
				.andExpect(result -> assertNull(result.getRequest().getSession(false)))
				.andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void rejectsInvalidApiKeyWithoutCreatingSession() throws Exception {
		mockMvc.perform(get("/payments/12345")
					.header(API_KEY_HEADER, "invalid-test-api-key"))
				.andExpect(result -> assertNull(result.getRequest().getSession(false)))
				.andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void acceptsCorrectApiKeyForProtectedRequest() throws Exception {
		mockMvc.perform(get("/payments/12345")
					.header(API_KEY_HEADER, "test-api-key"))
				.andExpect(result -> assertNull(result.getRequest().getSession(false)))
				.andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE))
				.andExpect(status().isNotFound());
	}

	@Test
	void protectsNonGetHealthRequests() throws Exception {
		mockMvc.perform(post("/health"))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void rejectsInvalidApiKeyForNonGetHealthRequests() throws Exception {
		mockMvc.perform(post("/health")
					.header(API_KEY_HEADER, "invalid-test-api-key"))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void authenticatesValidApiKeyForNonGetHealthRequests() throws Exception {
		mockMvc.perform(post("/health")
					.header(API_KEY_HEADER, "test-api-key"))
				.andExpect(status().isMethodNotAllowed());
	}

	@Test
	void requiresApiKeyEvenWhenTestAuthenticationAlreadyExists() throws Exception {
		mockMvc.perform(get("/payments/12345")
					.with(user("preauthenticated-test-user")))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void protectsLogoutWithoutApiKey() throws Exception {
		mockMvc.perform(get("/logout"))
				.andExpect(status().isUnauthorized());

		mockMvc.perform(post("/logout"))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void rejectsInvalidApiKeyForLogout() throws Exception {
		mockMvc.perform(get("/logout")
					.header(API_KEY_HEADER, "invalid-test-api-key"))
				.andExpect(status().isUnauthorized());

		mockMvc.perform(post("/logout")
					.header(API_KEY_HEADER, "invalid-test-api-key"))
				.andExpect(status().isUnauthorized());
	}

}
