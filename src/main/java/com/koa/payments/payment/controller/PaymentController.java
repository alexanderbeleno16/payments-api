package com.koa.payments.payment.controller;

import java.util.List;

import com.koa.payments.payment.dto.CreatePaymentRequest;
import com.koa.payments.payment.dto.PaymentResponse;
import com.koa.payments.payment.service.PaymentService;
import com.koa.payments.shared.documentation.OpenApiConfig;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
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
@Tag(name = "Payments", description = "Register and query credit payments")
@SecurityRequirement(name = OpenApiConfig.API_KEY_SECURITY_SCHEME)
public class PaymentController {

	private final PaymentService paymentService;

	public PaymentController(PaymentService paymentService) {
		this.paymentService = paymentService;
	}

	@PostMapping
	@Operation(summary = "Create a payment")
	@ApiResponses({
			@ApiResponse(responseCode = "201", description = "Payment created"),
			@ApiResponse(responseCode = "400", description = "Invalid request"),
			@ApiResponse(responseCode = "401", description = "Missing or invalid API key"),
			@ApiResponse(responseCode = "409", description = "Duplicate payment"),
			@ApiResponse(responseCode = "500", description = "Unexpected server error")
	})
	public ResponseEntity<PaymentResponse> createPayment(
			@Valid @RequestBody CreatePaymentRequest request) {
		PaymentResponse createdPayment = paymentService.createPayment(request);

		return ResponseEntity
				.status(HttpStatus.CREATED)
				.body(createdPayment);
	}

	@GetMapping("/{numeroCredito}")
	@Operation(summary = "List payments by credit number")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "Payments ordered by newest date first"),
			@ApiResponse(responseCode = "401", description = "Missing or invalid API key"),
			@ApiResponse(responseCode = "404", description = "No payments found for the credit number"),
			@ApiResponse(responseCode = "500", description = "Unexpected server error")
	})
	public List<PaymentResponse> getPaymentsByCreditNumber(
			@PathVariable("numeroCredito") String creditNumber) {
		return paymentService.getPaymentsByCreditNumber(creditNumber);
	}

}
