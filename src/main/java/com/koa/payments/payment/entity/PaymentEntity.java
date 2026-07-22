package com.koa.payments.payment.entity;

import java.math.BigDecimal;
import java.time.LocalDate;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

@Entity
@Table(
		name = "payments",
		uniqueConstraints = @UniqueConstraint(
				name = "uk_payments_credit_date_value",
				columnNames = { "numero_credito", "fecha", "valor" }))
public class PaymentEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "numero_credito", nullable = false)
	private String creditNumber;

	@Column(name = "valor", nullable = false, precision = 19, scale = 2)
	private BigDecimal value;

	@Column(name = "fecha", nullable = false)
	private LocalDate date;

	protected PaymentEntity() {
	}

	public PaymentEntity(String creditNumber, BigDecimal value, LocalDate date) {
		this.creditNumber = creditNumber;
		this.value = value;
		this.date = date;
	}

	public Long getId() {
		return id;
	}

	public String getCreditNumber() {
		return creditNumber;
	}

	public BigDecimal getValue() {
		return value;
	}

	public LocalDate getDate() {
		return date;
	}

}
