package com.koa.payments.payment.controller;

import java.util.List;

import com.koa.payments.payment.dto.CreatePaymentRequest;
import com.koa.payments.payment.dto.PaymentResponse;
import com.koa.payments.payment.service.PaymentService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/payments")
public class PaymentController {

	private final PaymentService paymentService;

	public PaymentController(PaymentService paymentService) {
		this.paymentService = paymentService;
	}

	@PostMapping
	public ResponseEntity<PaymentResponse> createPayment(
			@Valid @RequestBody CreatePaymentRequest request) {
		PaymentResponse createdPayment = paymentService.createPayment(request);

		return ResponseEntity
				.status(HttpStatus.CREATED)
				.body(createdPayment);
	}

	@GetMapping("/{numeroCredito}")
	public List<PaymentResponse> getPaymentsByCreditNumber(
			@PathVariable("numeroCredito") String creditNumber) {
		return paymentService.getPaymentsByCreditNumber(creditNumber);
	}

}
