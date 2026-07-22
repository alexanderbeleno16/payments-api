package com.koa.payments.payment.exception;

public class DuplicatePaymentException extends RuntimeException {

	public DuplicatePaymentException(Throwable cause) {
		super("Duplicate payment", cause);
	}

}
