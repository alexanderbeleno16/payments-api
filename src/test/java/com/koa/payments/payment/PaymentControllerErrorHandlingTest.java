package com.koa.payments.payment;

import java.util.UUID;
import java.util.regex.Pattern;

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
import static org.junit.jupiter.api.Assertions.assertEquals;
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

	private static final Pattern STACK_FRAME = Pattern.compile("(?m)^\\s*at\\s+\\S");
	private static final Pattern CAUSED_BY = Pattern.compile("(?m)^\\s*Caused by:");
	private static final Pattern EXCEPTION_DUMP = Pattern.compile(
			"(?m)^\\s*(?:Suppressed:\\s*)?[\\w.$]+(?:Exception|Error)(?::[^\\r\\n]*)?\\s*$");

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private PaymentService paymentService;

	@Test
	void returnsNonLeakingProblemDetailForUnexpectedError(CapturedOutput output) throws Exception {
		IllegalStateException exception = new IllegalStateException("sensitive database password=super-secret");
		exception.setStackTrace(new StackTraceElement[] {
				new StackTraceElement("ControlledPaymentGateway", "create", "ControlledPaymentGateway.java", 41)
		});
		when(paymentService.createPayment(any()))
				.thenAnswer(invocation -> {
					throw exception;
				});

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

		String logs = output.getAll();
		String expectedMetadata = "Unhandled application error. errorId=" + errorId
				+ ", exceptionType=java.lang.IllegalStateException, "
				+ "origin=ControlledPaymentGateway.create(ControlledPaymentGateway.java:41)";
		assertEquals(1, logs.lines().filter(line -> line.contains("errorId=" + errorId)).count());
		assertTrue(logs.lines().anyMatch(line -> line.endsWith(expectedMetadata)));
		assertFalse(logs.contains("super-secret"));
		assertFalse(STACK_FRAME.matcher(logs).find());
		assertFalse(CAUSED_BY.matcher(logs).find());
		assertFalse(EXCEPTION_DUMP.matcher(logs).find());
	}

}
