package com.koa.payments.health;

import com.koa.payments.security.SecurityConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(HealthController.class)
@Import(SecurityConfiguration.class)
@AutoConfigureMockMvc(addFilters = true)
class HealthControllerTest {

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
	void rejectsProtectedRequestWithoutCreatingSession() throws Exception {
		mockMvc.perform(get("/payments"))
				.andExpect(result -> assertNull(result.getRequest().getSession(false)))
				.andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE))
				.andExpect(status().isUnauthorized());
	}

}
