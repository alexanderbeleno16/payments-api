package com.koa.payments.payment.mapper;

import com.koa.payments.payment.dto.CreatePaymentRequest;
import com.koa.payments.payment.dto.PaymentResponse;
import com.koa.payments.payment.entity.PaymentEntity;
import org.springframework.stereotype.Component;

@Component
public class PaymentMapper {

	public PaymentEntity toEntity(CreatePaymentRequest request) {
		return new PaymentEntity(
				request.creditNumber(),
				request.value(),
				request.date());
	}

	public PaymentResponse toResponse(PaymentEntity payment) {
		return new PaymentResponse(
				payment.getId(),
				payment.getCreditNumber(),
				payment.getValue(),
				payment.getDate());
	}

}
