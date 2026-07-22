package com.koa.payments.payment;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
		"spring.datasource.url=jdbc:tc:postgresql:17.10-alpine:///payments_test",
		"spring.datasource.username=test",
		"spring.datasource.password=test"
})
@AutoConfigureMockMvc(addFilters = true)
@Transactional
class PaymentQueryIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Test
	void returnsOnlyRequestedCreditPaymentsNewestFirst() throws Exception {
		insertPayment("12345", "100.00", LocalDate.of(2026, 2, 18));
		insertPayment("12345", "200.00", LocalDate.of(2026, 2, 20));
		insertPayment("12345", "300.00", LocalDate.of(2026, 2, 20));
		insertPayment("99999", "999.00", LocalDate.of(2026, 12, 31));

		mockMvc.perform(get("/payments/{numeroCredito}", "12345")
					.with(user("api-client")))
				.andExpect(status().isOk())
				.andExpect(content().contentType(MediaType.APPLICATION_JSON))
				.andExpect(jsonPath("$.length()").value(3))
				.andExpect(jsonPath("$[0].numeroCredito").value("12345"))
				.andExpect(jsonPath("$[0].valor").value(300.00))
				.andExpect(jsonPath("$[0].fecha").value("2026-02-20"))
				.andExpect(jsonPath("$[1].numeroCredito").value("12345"))
				.andExpect(jsonPath("$[1].valor").value(200.00))
				.andExpect(jsonPath("$[1].fecha").value("2026-02-20"))
				.andExpect(jsonPath("$[2].numeroCredito").value("12345"))
				.andExpect(jsonPath("$[2].valor").value(100.00))
				.andExpect(jsonPath("$[2].fecha").value("2026-02-18"));
	}

	@Test
	void returnsNotFoundWhenCreditHasNoPayments() throws Exception {
		mockMvc.perform(get("/payments/{numeroCredito}", "missing-credit")
					.with(user("api-client")))
				.andExpect(status().isNotFound())
				.andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
				.andExpect(jsonPath("$.title").value("Payments not found"))
				.andExpect(jsonPath("$.status").value(404))
				.andExpect(jsonPath("$.detail").value(
						"No payments were found for the requested credit number"));
	}

	private void insertPayment(String creditNumber, String value, LocalDate date) {
		jdbcTemplate.update("""
				INSERT INTO payments (numero_credito, valor, fecha)
				VALUES (?, ?, ?)
				""", creditNumber, new BigDecimal(value), date);
	}

}
