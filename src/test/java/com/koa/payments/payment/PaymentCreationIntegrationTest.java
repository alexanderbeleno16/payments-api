package com.koa.payments.payment;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
		"spring.datasource.url=jdbc:tc:postgresql:17.10-alpine:///payments_test",
		"spring.datasource.username=test",
		"spring.datasource.password=test"
})
@AutoConfigureMockMvc(addFilters = true)
@Transactional
class PaymentCreationIntegrationTest {

	private static final String VALID_PAYMENT = """
			{
			  "numeroCredito": "12345",
			  "valor": 250000,
			  "fecha": "2026-02-18"
			}
			""";

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Test
	void createsPaymentAndReturnsCreatedResponse() throws Exception {
		postPayment(VALID_PAYMENT)
				.andExpect(status().isCreated())
				.andExpect(header().doesNotExist("Set-Cookie"))
				.andExpect(content().contentType(MediaType.APPLICATION_JSON))
				.andExpect(jsonPath("$.id").isNumber())
				.andExpect(jsonPath("$.numeroCredito").value("12345"))
				.andExpect(jsonPath("$.valor").value(250000))
				.andExpect(jsonPath("$.fecha").value("2026-02-18"));

		PaymentRow storedPayment = jdbcTemplate.queryForObject("""
				SELECT numero_credito, valor, fecha
				FROM payments
				WHERE numero_credito = ?
				""", (resultSet, rowNumber) -> new PaymentRow(
				resultSet.getString("numero_credito"),
				resultSet.getBigDecimal("valor"),
				resultSet.getObject("fecha", LocalDate.class)), "12345");

		org.junit.jupiter.api.Assertions.assertEquals(
				new PaymentRow("12345", new BigDecimal("250000.00"), LocalDate.of(2026, 2, 18)),
				storedPayment);
	}

	@ParameterizedTest
	@MethodSource("invalidValidatedRequests")
	void rejectsInvalidRequestWithBadRequest(String requestBody) throws Exception {
		postPayment(requestBody)
				.andExpect(status().isBadRequest())
				.andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
				.andExpect(jsonPath("$.title").value("Invalid request"))
				.andExpect(jsonPath("$.status").value(400))
				.andExpect(jsonPath("$.detail").value("Request validation failed"));
	}

	@Test
	void rejectsInvalidIsoDateWithBadRequest() throws Exception {
		postPayment("""
				{
				  "numeroCredito": "12345",
				  "valor": 250000,
				  "fecha": "18/02/2026"
				}
				""")
				.andExpect(status().isBadRequest())
				.andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
				.andExpect(jsonPath("$.title").value("Malformed request"))
				.andExpect(jsonPath("$.status").value(400))
				.andExpect(jsonPath("$.detail").value("Request body is malformed"));
	}

	@Test
	void returnsConflictForExactDuplicate() throws Exception {
		postPayment(VALID_PAYMENT).andExpect(status().isCreated());

		postPayment(VALID_PAYMENT)
				.andExpect(status().isConflict())
				.andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
				.andExpect(jsonPath("$.title").value("Duplicate payment"))
				.andExpect(jsonPath("$.status").value(409))
				.andExpect(jsonPath("$.detail").value(
						"A payment with the same credit number, date, and value already exists"));
	}

	@Test
	void allowsPaymentsWhenAnyIdempotencyFieldDiffers() throws Exception {
		postPayment(VALID_PAYMENT).andExpect(status().isCreated());
		postPayment(paymentJson("12345", "250001", "2026-02-18"))
				.andExpect(status().isCreated());
		postPayment(paymentJson("12345", "250000", "2026-02-19"))
				.andExpect(status().isCreated());
		postPayment(paymentJson("67890", "250000", "2026-02-18"))
				.andExpect(status().isCreated());

		Integer storedPayments = jdbcTemplate.queryForObject(
				"SELECT COUNT(*) FROM payments",
				Integer.class);

		org.junit.jupiter.api.Assertions.assertEquals(4, storedPayments);
	}

	private ResultActions postPayment(String requestBody) throws Exception {
		return mockMvc.perform(post("/payments")
				.with(user("api-client"))
				.with(csrf())
				.contentType(MediaType.APPLICATION_JSON)
				.content(requestBody));
	}

	private static Stream<Arguments> invalidValidatedRequests() {
		return Stream.of(
				Arguments.of(paymentJson("", "250000", "2026-02-18")),
				Arguments.of(paymentJson("   ", "250000", "2026-02-18")),
				Arguments.of(paymentJson("12345", "0", "2026-02-18")),
				Arguments.of(paymentJson("12345", "-0.01", "2026-02-18")),
				Arguments.of("{\"valor\":250000,\"fecha\":\"2026-02-18\"}"),
				Arguments.of("{\"numeroCredito\":\"12345\",\"fecha\":\"2026-02-18\"}"),
				Arguments.of("{\"numeroCredito\":\"12345\",\"valor\":250000}"));
	}

	private static String paymentJson(String creditNumber, String value, String date) {
		return """
				{
				  "numeroCredito": "%s",
				  "valor": %s,
				  "fecha": "%s"
				}
				""".formatted(creditNumber, value, date);
	}

	private record PaymentRow(String creditNumber, BigDecimal value, LocalDate date) {
	}

}
