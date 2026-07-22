package com.koa.payments.payment;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
		"spring.datasource.url=jdbc:tc:postgresql:17.10-alpine:///payments_test",
		"spring.datasource.username=test",
		"spring.datasource.password=test",
		"security.api-key=test-api-key"
})
@AutoConfigureMockMvc(addFilters = true)
@Transactional
@ExtendWith(OutputCaptureExtension.class)
class PaymentCreationIntegrationTest {

	private static final Pattern DATABASE_DETAIL = Pattern.compile(
			"(?m)(?:^|\\s)(?:DETAIL|STATEMENT):(?=\\s|$)");
	private static final Pattern HIBERNATE_JDBC_ERROR = Pattern.compile(
			"(?m)(?:^|\\s)(?:(?:org\\.hibernate|o\\.h)\\.engine\\.jdbc\\.spi\\.SqlExceptionHelper"
					+ "|o\\.h\\.e\\.j\\.s\\.SqlExceptionHelper|JDBC exception executing SQL)(?=\\s|:)");
	private static final Pattern PAYMENT_DML = Pattern.compile(
			"(?i)\\b(?:insert\\s+into|update|delete\\s+from)\\s+"
					+ "(?:(?:\"[^\"]+\"|[a-z_][\\w$]*)\\s*\\.\\s*)?(?:\"payments\"|payments)"
					+ "(?=\\s|\\(|;|$)");
	private static final Pattern STACK_FRAME = Pattern.compile("(?m)^\\s*at\\s+\\S");
	private static final Pattern CAUSED_BY = Pattern.compile("(?m)^\\s*Caused by:");
	private static final Pattern EXCEPTION_DUMP = Pattern.compile(
			"(?m)^\\s*(?:Suppressed:\\s*)?[\\w.$]+(?:Exception|Error)(?::[^\\r\\n]*)?\\s*$");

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

	@ParameterizedTest
	@MethodSource("missingRequiredCreditNumberRequests")
	void rejectsMissingRequiredCreditNumberWithoutPersistence(String requestBody) throws Exception {
		Integer paymentsBefore = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM payments", Integer.class);

		postPayment(requestBody)
				.andExpect(status().isBadRequest())
				.andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
				.andExpect(jsonPath("$.title").value("Invalid request"))
				.andExpect(jsonPath("$.status").value(400))
				.andExpect(jsonPath("$.detail").value("Request validation failed"))
				.andExpect(jsonPath("$.instance").value("/payments"))
				.andExpect(jsonPath("$.errors.length()").value(1))
				.andExpect(jsonPath("$.errors[0].field").value("numeroCredito"))
				.andExpect(jsonPath("$.errors[0].messages.length()").value(1))
				.andExpect(jsonPath("$.errors[0].messages[0]").value("must not be blank"))
				.andExpect(jsonPath("$.errors[0].messages[1]").doesNotExist())
				.andExpect(jsonPath("$.errors[1]").doesNotExist())
				.andExpect(jsonPath("$.errors[0].rejectedValue").doesNotExist())
				.andExpect(jsonPath("$.errors[0].objectName").doesNotExist())
				.andExpect(jsonPath("$.errors[0].codes").doesNotExist())
				.andExpect(jsonPath("$.exception").doesNotExist())
				.andExpect(jsonPath("$.trace").doesNotExist())
				.andExpect(jsonPath("$.stackTrace").doesNotExist());

		Integer paymentsAfter = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM payments", Integer.class);
		assertEquals(paymentsBefore, paymentsAfter);
	}

	@Test
	void reportsThePublicFieldErrorForZeroValue() throws Exception {
		postPayment(paymentJson("12345", "0", "2026-02-18"))
				.andExpect(status().isBadRequest())
				.andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
				.andExpect(jsonPath("$.title").value("Invalid request"))
				.andExpect(jsonPath("$.status").value(400))
				.andExpect(jsonPath("$.detail").value("Request validation failed"))
				.andExpect(jsonPath("$.instance").value("/payments"))
				.andExpect(jsonPath("$.errors[0].field").value("valor"))
				.andExpect(jsonPath("$.errors[0].messages[0]").value("must be greater than 0"))
				.andExpect(jsonPath("$.errors[0].messages[1]").doesNotExist())
				.andExpect(jsonPath("$.errors[1]").doesNotExist());
	}

	@Test
	void reportsMultipleInvalidFieldsInDeterministicPublicFieldOrder() throws Exception {
		postPayment("{}")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors[0].field").value("fecha"))
				.andExpect(jsonPath("$.errors[0].messages[0]").value("must not be null"))
				.andExpect(jsonPath("$.errors[1].field").value("numeroCredito"))
				.andExpect(jsonPath("$.errors[1].messages[0]").value("must not be blank"))
				.andExpect(jsonPath("$.errors[2].field").value("valor"))
				.andExpect(jsonPath("$.errors[2].messages[0]").value("must not be null"))
				.andExpect(jsonPath("$.errors[3]").doesNotExist());
	}

	@Test
	void groupsAndSortsMultipleMessagesForTheSamePublicField() throws Exception {
		postPayment(paymentJson("12345", "-0.001", "2026-02-18"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors[0].field").value("valor"))
				.andExpect(jsonPath("$.errors[0].messages[0]").value("must be greater than 0"))
				.andExpect(jsonPath("$.errors[0].messages[1]").value(
						"must have at most 17 integer digits and 2 fraction digits"))
				.andExpect(jsonPath("$.errors[0].messages[2]").doesNotExist())
				.andExpect(jsonPath("$.errors[1]").doesNotExist())
				.andExpect(jsonPath("$.errors[0].rejectedValue").doesNotExist())
				.andExpect(jsonPath("$.errors[0].objectName").doesNotExist())
				.andExpect(jsonPath("$.errors[0].codes").doesNotExist())
				.andExpect(jsonPath("$.stackTrace").doesNotExist());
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
	void rejectsHandledValidationWithoutLoggingFinancialData(CapturedOutput output) throws Exception {
		String creditNumber = "LOG-VALIDATION-CREDIT-7841";
		String value = "784123.456";
		String date = "2042-11-23";

		postPayment(paymentJson(creditNumber, value, date))
				.andExpect(status().isBadRequest())
				.andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
				.andExpect(jsonPath("$.title").value("Invalid request"))
				.andExpect(jsonPath("$.status").value(400))
				.andExpect(jsonPath("$.detail").value("Request validation failed"));

		assertFinancialTupleAndPersistenceDiagnosticsAreAbsent(output.getAll(), creditNumber, value, date);
	}

	@Test
	void returnsConflictForExactDuplicateWithoutLoggingFinancialData(CapturedOutput output) throws Exception {
		String creditNumber = "LOG-DUPLICATE-CREDIT-9157";
		String value = "915724.68";
		String date = "2041-08-26";
		String payment = paymentJson(creditNumber, value, date);

		postPayment(payment).andExpect(status().isCreated());

		postPayment(payment)
				.andExpect(status().isConflict())
				.andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
				.andExpect(jsonPath("$.title").value("Duplicate payment"))
				.andExpect(jsonPath("$.status").value(409))
				.andExpect(jsonPath("$.detail").value(
						"A payment with the same credit number, date, and value already exists"));

		assertFinancialTupleAndPersistenceDiagnosticsAreAbsent(output.getAll(), creditNumber, value, date);
	}

	@Test
	void roundTripsMaximumValidFinancialValueExactly() throws Exception {
		String exactValue = "12345678901234567.89";

		String responseBody = postPayment(paymentJson("MAX-VALUE", exactValue, "2026-02-18"))
				.andExpect(status().isCreated())
				.andReturn()
				.getResponse()
				.getContentAsString();

		assertTrue(responseBody.contains("\"valor\":" + exactValue));
		BigDecimal storedValue = jdbcTemplate.queryForObject(
				"SELECT valor FROM payments WHERE numero_credito = ?",
				BigDecimal.class,
				"MAX-VALUE");
		assertEquals(new BigDecimal(exactValue), storedValue);
	}

	@Test
	void acceptsDistinctTwoDecimalValuesForTheSameCreditAndDate() throws Exception {
		postPayment(paymentJson("DISTINCT-VALUES", "1.00", "2026-02-18"))
				.andExpect(status().isCreated());
		postPayment(paymentJson("DISTINCT-VALUES", "1.01", "2026-02-18"))
				.andExpect(status().isCreated());

		Integer storedPayments = jdbcTemplate.queryForObject(
				"SELECT COUNT(*) FROM payments WHERE numero_credito = ?",
				Integer.class,
				"DISTINCT-VALUES");
		assertEquals(2, storedPayments);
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
				.header("X-API-KEY", "test-api-key")
				.contentType(MediaType.APPLICATION_JSON)
				.content(requestBody));
	}

	private static void assertFinancialTupleAndPersistenceDiagnosticsAreAbsent(
			String logs, String creditNumber, String value, String date) {
		assertFalse(logs.contains(creditNumber));
		assertFalse(logs.contains(value));
		assertFalse(logs.contains(date));
		assertFalse(DATABASE_DETAIL.matcher(logs).find());
		assertFalse(HIBERNATE_JDBC_ERROR.matcher(logs).find());
		assertFalse(PAYMENT_DML.matcher(logs).find());
		assertFalse(STACK_FRAME.matcher(logs).find());
		assertFalse(CAUSED_BY.matcher(logs).find());
		assertFalse(EXCEPTION_DUMP.matcher(logs).find());
	}

	private static Stream<Arguments> invalidValidatedRequests() {
		return Stream.of(
				Arguments.of(paymentJson("", "250000", "2026-02-18")),
				Arguments.of(paymentJson("   ", "250000", "2026-02-18")),
				Arguments.of(paymentJson("12345", "0", "2026-02-18")),
				Arguments.of(paymentJson("12345", "-0.01", "2026-02-18")),
				Arguments.of(paymentJson("12345", "0.001", "2026-02-18")),
				Arguments.of(paymentJson("12345", "1.001", "2026-02-18")),
				Arguments.of(paymentJson("12345", "100000000000000000.00", "2026-02-18")),
				Arguments.of("{\"valor\":250000,\"fecha\":\"2026-02-18\"}"),
				Arguments.of("{\"numeroCredito\":\"12345\",\"fecha\":\"2026-02-18\"}"),
				Arguments.of("{\"numeroCredito\":\"12345\",\"valor\":250000}"));
	}

	private static Stream<Arguments> missingRequiredCreditNumberRequests() {
		return Stream.of(
				Arguments.of("{\"valor\":250000,\"fecha\":\"2026-02-18\"}"),
				Arguments.of("{\"numeroCredito\":null,\"valor\":250000,\"fecha\":\"2026-02-18\"}"),
				Arguments.of(paymentJson("", "250000", "2026-02-18")),
				Arguments.of(paymentJson("   ", "250000", "2026-02-18")));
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
