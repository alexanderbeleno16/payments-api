package com.koa.payments.persistence;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(properties = {
		"spring.datasource.url=jdbc:tc:postgresql:17.10-alpine:///payments_test",
		"spring.datasource.username=test",
		"spring.datasource.password=test",
		"security.api-key=test-api-key"
})
@Transactional
class PaymentSchemaIntegrationTest {

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private Environment environment;

	@Test
	void startsWithProductionSchemaInitializationAndHibernateValidation() {
		assertEquals("always", environment.getProperty("spring.sql.init.mode"));
		assertEquals("validate", environment.getProperty("spring.jpa.hibernate.ddl-auto"));
	}

	@Test
	void storesPaymentWithFinancialPrecision() {
		jdbcTemplate.update("""
				INSERT INTO payments (numero_credito, valor, fecha)
				VALUES (?, ?, ?)
				""", "12345", new BigDecimal("250000.50"), LocalDate.of(2026, 2, 18));

		BigDecimal storedValue = jdbcTemplate.queryForObject(
				"SELECT valor FROM payments WHERE numero_credito = ?",
				BigDecimal.class,
				"12345");

		assertEquals(new BigDecimal("250000.50"), storedValue);
	}

	@Test
	void rejectsNonPositivePaymentValue() {
		DataIntegrityViolationException exception = assertThrows(
				DataIntegrityViolationException.class,
				() -> insertPayment("12345", BigDecimal.ZERO, LocalDate.of(2026, 2, 18)));

		assertSqlState(exception, "23514");
	}

	@Test
	void rejectsNegativePaymentValue() {
		DataIntegrityViolationException exception = assertThrows(
				DataIntegrityViolationException.class,
				() -> insertPayment("12345", new BigDecimal("-0.01"), LocalDate.of(2026, 2, 18)));

		assertSqlState(exception, "23514");
	}

	@Test
	void rejectsMissingPaymentValue() {
		DataIntegrityViolationException exception = assertThrows(
				DataIntegrityViolationException.class,
				() -> insertPayment("12345", null, LocalDate.of(2026, 2, 18)));

		assertSqlState(exception, "23502");
	}

	@Test
	void rejectsMissingPaymentDate() {
		DataIntegrityViolationException exception = assertThrows(
				DataIntegrityViolationException.class,
				() -> insertPayment("12345", new BigDecimal("250000.00"), null));

		assertSqlState(exception, "23502");
	}

	@Test
	void rejectsMissingCreditNumber() {
		DataIntegrityViolationException exception = assertThrows(
				DataIntegrityViolationException.class,
				() -> insertPayment(null, new BigDecimal("250000.00"), LocalDate.of(2026, 2, 18)));

		assertSqlState(exception, "23502");
	}

	@ParameterizedTest
	@ValueSource(strings = { "", "   ", "\t", "\n", "\r\n", " \t\n " })
	void rejectsWhitespaceOnlyCreditNumber(String whitespaceOnlyCreditNumber) {
		DataIntegrityViolationException exception = assertThrows(
				DataIntegrityViolationException.class,
				() -> insertPayment(
						whitespaceOnlyCreditNumber,
						new BigDecimal("250000.00"),
						LocalDate.of(2026, 2, 18)));

		assertSqlState(exception, "23514");
	}

	@Test
	void rejectsDuplicateIdempotencyKey() {
		insertPayment("12345", new BigDecimal("250000.00"), LocalDate.of(2026, 2, 18));

		DataIntegrityViolationException exception = assertThrows(
				DataIntegrityViolationException.class,
				() -> insertPayment("12345", new BigDecimal("250000.00"), LocalDate.of(2026, 2, 18)));

		assertSqlState(exception, "23505");
	}

	@Test
	void createsIndexesForCreditHistoryAndDateRangeAggregations() {
		List<String> indexDefinitions = jdbcTemplate.queryForList("""
				SELECT indexdef
				FROM pg_indexes
				WHERE schemaname = current_schema()
				  AND tablename = 'payments'
				  AND indexname IN ('uk_payments_credit_date_value', 'idx_payments_fecha_credito')
				ORDER BY indexname
				""", String.class);

		assertEquals(2, indexDefinitions.size());
		assertTrue(indexDefinitions.stream().anyMatch(definition ->
				definition.contains("(fecha, numero_credito) INCLUDE (valor)")));
		assertTrue(indexDefinitions.stream().anyMatch(definition ->
				definition.contains("(numero_credito, fecha, valor)")));
	}

	@Test
	void retrievesCreditHistoryFromNewestToOldest() {
		insertPayment("12345", new BigDecimal("100.00"), LocalDate.of(2026, 1, 10));
		insertPayment("12345", new BigDecimal("200.00"), LocalDate.of(2026, 3, 10));
		insertPayment("12345", new BigDecimal("300.00"), LocalDate.of(2026, 2, 10));

		List<LocalDate> paymentDates = jdbcTemplate.queryForList("""
				SELECT fecha
				FROM payments
				WHERE numero_credito = ?
				ORDER BY fecha DESC
				""", LocalDate.class, "12345");

		assertEquals(List.of(
				LocalDate.of(2026, 3, 10),
				LocalDate.of(2026, 2, 10),
				LocalDate.of(2026, 1, 10)), paymentDates);
	}

	@Test
	void executesDeliveredReportingQueries() throws IOException {
		insertPayment("A-CREDIT", new BigDecimal("100.00"), LocalDate.of(2026, 1, 1));
		insertPayment("A-CREDIT", new BigDecimal("500.00"), LocalDate.of(2026, 6, 15));
		insertPayment("B-CREDIT", new BigDecimal("600.00"), LocalDate.of(2026, 12, 31));
		insertPayment("C-CREDIT", new BigDecimal("500.00"), LocalDate.of(2026, 6, 15));
		insertPayment("D-CREDIT", new BigDecimal("400.00"), LocalDate.of(2026, 6, 15));
		insertPayment("E-CREDIT", new BigDecimal("300.00"), LocalDate.of(2026, 6, 15));
		insertPayment("F-CREDIT", new BigDecimal("200.00"), LocalDate.of(2026, 6, 15));
		insertPayment("OUTSIDE-BEFORE", new BigDecimal("10000.00"), LocalDate.of(2025, 12, 31));
		insertPayment("OUTSIDE-AFTER", new BigDecimal("11000.00"), LocalDate.of(2027, 1, 1));

		List<String> reportingQueries = loadReportingQueries();
		List<ReportingTotal> totalsByCredit = executeReportingQuery(reportingQueries.get(0));
		List<ReportingTotal> topFiveWithinDateRange = executeReportingQuery(reportingQueries.get(1));

		assertEquals(List.of(
				new ReportingTotal("A-CREDIT", new BigDecimal("600.00")),
				new ReportingTotal("B-CREDIT", new BigDecimal("600.00")),
				new ReportingTotal("C-CREDIT", new BigDecimal("500.00")),
				new ReportingTotal("D-CREDIT", new BigDecimal("400.00")),
				new ReportingTotal("E-CREDIT", new BigDecimal("300.00")),
				new ReportingTotal("F-CREDIT", new BigDecimal("200.00")),
				new ReportingTotal("OUTSIDE-AFTER", new BigDecimal("11000.00")),
				new ReportingTotal("OUTSIDE-BEFORE", new BigDecimal("10000.00"))), totalsByCredit);
		assertEquals(List.of(
				new ReportingTotal("A-CREDIT", new BigDecimal("600.00")),
				new ReportingTotal("B-CREDIT", new BigDecimal("600.00")),
				new ReportingTotal("C-CREDIT", new BigDecimal("500.00")),
				new ReportingTotal("D-CREDIT", new BigDecimal("400.00")),
				new ReportingTotal("E-CREDIT", new BigDecimal("300.00"))), topFiveWithinDateRange);
	}

	private List<String> loadReportingQueries() throws IOException {
		Path queryFile = Path.of(System.getProperty("user.dir"), "sql", "queries.sql")
				.toAbsolutePath()
				.normalize();
		assertTrue(
				Files.isRegularFile(queryFile),
				() -> "Required reporting query artifact is missing: " + queryFile);

		List<String> queries = Arrays.stream(Files.readString(queryFile).split(";"))
				.map(String::trim)
				.filter(query -> !query.isBlank())
				.toList();
		assertEquals(
				2,
				queries.size(),
				"sql/queries.sql must contain exactly the two required reporting statements");
		return queries;
	}

	private List<ReportingTotal> executeReportingQuery(String query) {
		return jdbcTemplate.query(
				query,
				(resultSet, rowNumber) -> new ReportingTotal(
						resultSet.getString("numero_credito"),
						resultSet.getBigDecimal("total_pagado")));
	}

	private void insertPayment(String numeroCredito, BigDecimal valor, LocalDate fecha) {
		jdbcTemplate.update("""
				INSERT INTO payments (numero_credito, valor, fecha)
				VALUES (?, ?, ?)
				""", numeroCredito, valor, fecha);
	}

	private void assertSqlState(DataIntegrityViolationException exception, String expectedSqlState) {
		Throwable cause = exception.getMostSpecificCause();
		assertTrue(cause instanceof SQLException);
		assertEquals(expectedSqlState, ((SQLException) cause).getSQLState());
	}

	private record ReportingTotal(String creditNumber, BigDecimal totalPaid) {
	}

}
