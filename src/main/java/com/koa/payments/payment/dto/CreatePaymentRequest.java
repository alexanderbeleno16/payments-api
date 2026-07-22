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
		@NotBlank(message = "must not be blank")
		String creditNumber,

		@JsonProperty("valor")
		@NotNull(message = "must not be null")
		@Positive(message = "must be greater than 0")
		@Digits(
				integer = 17,
				fraction = 2,
				message = "must have at most 17 integer digits and 2 fraction digits")
		BigDecimal value,

		@JsonProperty("fecha")
		@NotNull(message = "must not be null")
		LocalDate date) {
}
