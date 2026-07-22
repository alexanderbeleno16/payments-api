package com.koa.payments.payment.service;

import java.util.List;

import com.koa.payments.payment.dto.CreatePaymentRequest;
import com.koa.payments.payment.dto.PaymentResponse;
import com.koa.payments.payment.entity.PaymentEntity;
import com.koa.payments.payment.exception.DuplicatePaymentException;
import com.koa.payments.payment.exception.PaymentsNotFoundException;
import com.koa.payments.payment.mapper.PaymentMapper;
import com.koa.payments.payment.repository.PaymentRepository;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PaymentService {

	private static final String IDEMPOTENCY_CONSTRAINT = "uk_payments_credit_date_value";

	private final PaymentRepository paymentRepository;
	private final PaymentMapper paymentMapper;

	public PaymentService(PaymentRepository paymentRepository, PaymentMapper paymentMapper) {
		this.paymentRepository = paymentRepository;
		this.paymentMapper = paymentMapper;
	}

	@Transactional
	public PaymentResponse createPayment(CreatePaymentRequest request) {
		PaymentEntity payment = paymentMapper.toEntity(request);

		try {
			PaymentEntity savedPayment = paymentRepository.saveAndFlush(payment);
			return paymentMapper.toResponse(savedPayment);
		}
		catch (DataIntegrityViolationException exception) {
			if (violatesIdempotencyConstraint(exception)) {
				throw new DuplicatePaymentException(exception);
			}
			throw exception;
		}
	}

	@Transactional(readOnly = true)
	public List<PaymentResponse> getPaymentsByCreditNumber(String creditNumber) {
		List<PaymentEntity> payments = paymentRepository
				.findByCreditNumberOrderByDateDescIdDesc(creditNumber);

		if (payments.isEmpty()) {
			throw new PaymentsNotFoundException();
		}

		return payments.stream()
				.map(paymentMapper::toResponse)
				.toList();
	}

	private boolean violatesIdempotencyConstraint(Throwable exception) {
		Throwable current = exception;
		while (current != null) {
			if (current instanceof ConstraintViolationException constraintViolation
					&& IDEMPOTENCY_CONSTRAINT.equals(constraintViolation.getConstraintName())) {
				return true;
			}

			Throwable cause = current.getCause();
			if (cause == current) {
				break;
			}
			current = cause;
		}
		return false;
	}

}
