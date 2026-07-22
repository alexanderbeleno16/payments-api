package com.koa.payments.payment.service;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.LocalDate;

import com.koa.payments.payment.dto.CreatePaymentRequest;
import com.koa.payments.payment.entity.PaymentEntity;
import com.koa.payments.payment.exception.DuplicatePaymentException;
import com.koa.payments.payment.mapper.PaymentMapper;
import com.koa.payments.payment.repository.PaymentRepository;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PaymentServiceTest {

	private static final CreatePaymentRequest PAYMENT_REQUEST = new CreatePaymentRequest(
			"12345",
			new BigDecimal("250000.00"),
			LocalDate.of(2026, 2, 18));

	@Mock
	private PaymentRepository paymentRepository;

	private PaymentService paymentService;

	@BeforeEach
	void setUp() {
		paymentService = new PaymentService(paymentRepository, new PaymentMapper());
	}

	@Test
	void translatesOnlyKnownIdempotencyConstraintToDuplicatePayment() {
		DataIntegrityViolationException persistenceException = constraintViolation(
				"uk_payments_credit_date_value");
		when(paymentRepository.saveAndFlush(any(PaymentEntity.class)))
				.thenThrow(persistenceException);

		assertThrows(
				DuplicatePaymentException.class,
				() -> paymentService.createPayment(PAYMENT_REQUEST));

		verify(paymentRepository).saveAndFlush(any(PaymentEntity.class));
	}

	@Test
	void preservesUnrelatedIntegrityViolation() {
		DataIntegrityViolationException persistenceException = constraintViolation(
				"chk_payments_valor_positive");
		when(paymentRepository.saveAndFlush(any(PaymentEntity.class)))
				.thenThrow(persistenceException);

		DataIntegrityViolationException thrown = assertThrows(
				DataIntegrityViolationException.class,
				() -> paymentService.createPayment(PAYMENT_REQUEST));

		assertSame(persistenceException, thrown);
		verify(paymentRepository).saveAndFlush(any(PaymentEntity.class));
	}

	private DataIntegrityViolationException constraintViolation(String constraintName) {
		ConstraintViolationException cause = new ConstraintViolationException(
				"constraint violation",
				new SQLException("constraint violation"),
				"INSERT INTO payments ...",
				constraintName);
		return new DataIntegrityViolationException("could not execute statement", cause);
	}

}
