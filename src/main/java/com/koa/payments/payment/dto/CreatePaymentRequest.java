package com.koa.payments.payment.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record CreatePaymentRequest(
		@JsonProperty("numeroCredito")
		@NotBlank
		String creditNumber,

		@JsonProperty("valor")
		@NotNull
		@Positive
		BigDecimal value,

		@JsonProperty("fecha")
		@NotNull
		LocalDate date) {
}
