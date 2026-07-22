package com.koa.payments.payment;

import java.util.UUID;

import com.jayway.jsonpath.JsonPath;
import com.koa.payments.payment.service.PaymentService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
		"spring.autoconfigure.exclude=org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration,"
				+ "org.springframework.boot.hibernate.autoconfigure.HibernateJpaAutoConfiguration,"
				+ "org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration",
		"security.api-key=test-api-key"
})
@AutoConfigureMockMvc(addFilters = true)
@ExtendWith(OutputCaptureExtension.class)
class PaymentControllerErrorHandlingTest {

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private PaymentService paymentService;

	@Test
	void returnsNonLeakingProblemDetailForUnexpectedError(CapturedOutput output) throws Exception {
		when(paymentService.createPayment(any()))
				.thenThrow(new IllegalStateException("sensitive database password=super-secret"));

		String responseBody = mockMvc.perform(post("/payments")
					.header("X-API-KEY", "test-api-key")
					.contentType(MediaType.APPLICATION_JSON)
					.content("""
							{
							  "numeroCredito": "12345",
							  "valor": 250000,
							  "fecha": "2026-02-18"
							}
							"""))
				.andExpect(status().isInternalServerError())
				.andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
				.andExpect(jsonPath("$.title").value("Internal server error"))
				.andExpect(jsonPath("$.status").value(500))
				.andExpect(jsonPath("$.detail").value("An unexpected error occurred"))
				.andExpect(content().string(not(containsString("super-secret"))))
				.andExpect(content().string(not(containsString("IllegalStateException"))))
				.andReturn()
				.getResponse()
				.getContentAsString();

		String errorId = JsonPath.read(responseBody, "$.errorId");
		assertDoesNotThrow(() -> UUID.fromString(errorId));
		assertTrue(output.getAll().contains("errorId=" + errorId));
		assertFalse(output.getAll().contains("super-secret"));
	}

}
