package com.koa.payments.payment.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

import com.fasterxml.jackson.annotation.JsonProperty;

public record PaymentResponse(
		Long id,
		@JsonProperty("numeroCredito") String creditNumber,
		@JsonProperty("valor") BigDecimal value,
		@JsonProperty("fecha") LocalDate date) {
}
