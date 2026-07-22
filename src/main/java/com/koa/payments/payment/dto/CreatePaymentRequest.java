package com.koa.payments.payment.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.Digits;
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
		@Digits(integer = 17, fraction = 2)
		BigDecimal value,

		@JsonProperty("fecha")
		@NotNull
		LocalDate date) {
}
