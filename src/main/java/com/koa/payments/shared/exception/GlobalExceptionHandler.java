package com.koa.payments.shared.exception;

import java.lang.reflect.Field;
import java.util.List;
import java.util.Map;
import java.util.SortedSet;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.koa.payments.payment.exception.DuplicatePaymentException;
import com.koa.payments.payment.exception.PaymentsNotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

	private static final Logger LOGGER = LoggerFactory.getLogger(GlobalExceptionHandler.class);

	@ExceptionHandler(DuplicatePaymentException.class)
	ProblemDetail handleDuplicatePayment() {
		return problemDetail(
				HttpStatus.CONFLICT,
				"Duplicate payment",
				"A payment with the same credit number, date, and value already exists");
	}

	@ExceptionHandler(PaymentsNotFoundException.class)
	ProblemDetail handlePaymentsNotFound() {
		return problemDetail(
				HttpStatus.NOT_FOUND,
				"Payments not found",
				"No payments were found for the requested credit number");
	}

	@ExceptionHandler(Exception.class)
	ProblemDetail handleUnexpectedException(Exception exception) {
		String errorId = UUID.randomUUID().toString();
		StackTraceElement origin = exception.getStackTrace().length == 0
				? null
				: exception.getStackTrace()[0];
		LOGGER.error(
				"Unhandled application error. errorId={}, exceptionType={}, origin={}",
				errorId,
				exception.getClass().getName(),
				origin);

		ProblemDetail problem = problemDetail(
				HttpStatus.INTERNAL_SERVER_ERROR,
				"Internal server error",
				"An unexpected error occurred");
		problem.setProperty("errorId", errorId);
		return problem;
	}

	@Override
	protected ResponseEntity<Object> handleMethodArgumentNotValid(
			MethodArgumentNotValidException exception,
			HttpHeaders headers,
			HttpStatusCode status,
			WebRequest request) {
		ProblemDetail problem = problemDetail(
				HttpStatus.BAD_REQUEST,
				"Invalid request",
				"Request validation failed");
		problem.setProperty("errors", validationErrors(exception));
		return handleExceptionInternal(exception, problem, headers, status, request);
	}

	@Override
	protected ResponseEntity<Object> handleHttpMessageNotReadable(
			HttpMessageNotReadableException exception,
			HttpHeaders headers,
			HttpStatusCode status,
			WebRequest request) {
		ProblemDetail problem = problemDetail(
				HttpStatus.BAD_REQUEST,
				"Malformed request",
				"Request body is malformed");
		return handleExceptionInternal(exception, problem, headers, status, request);
	}

	private ProblemDetail problemDetail(HttpStatus status, String title, String detail) {
		ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
		problem.setTitle(title);
		return problem;
	}

	private List<ValidationError> validationErrors(MethodArgumentNotValidException exception) {
		Map<String, String> jsonPropertyNames = jsonPropertyNames(exception.getBindingResult().getTarget());
		Map<String, SortedSet<String>> messagesByField = new TreeMap<>();

		for (FieldError error : exception.getBindingResult().getFieldErrors()) {
			String field = jsonPropertyNames.getOrDefault(error.getField(), error.getField());
			String message = error.getDefaultMessage() == null ? "is invalid" : error.getDefaultMessage();
			messagesByField.computeIfAbsent(field, ignored -> new TreeSet<>()).add(message);
		}

		return messagesByField.entrySet().stream()
				.map(entry -> new ValidationError(entry.getKey(), List.copyOf(entry.getValue())))
				.toList();
	}

	private Map<String, String> jsonPropertyNames(Object target) {
		if (target == null) {
			return Map.of();
		}

		Map<String, String> propertyNames = new TreeMap<>();
		for (Field field : target.getClass().getDeclaredFields()) {
			JsonProperty jsonProperty = field.getAnnotation(JsonProperty.class);
			if (jsonProperty != null && !jsonProperty.value().isBlank()) {
				propertyNames.put(field.getName(), jsonProperty.value());
			}
		}
		return propertyNames;
	}

	private record ValidationError(String field, List<String> messages) {
	}

}
