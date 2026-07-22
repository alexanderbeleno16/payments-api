package com.koa.payments.health;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class HealthController {

	@GetMapping(value = "/health", produces = MediaType.TEXT_PLAIN_VALUE)
	@Operation(
			summary = "Check service health",
			description = "Public endpoint; it does not require an API key")
	@ApiResponse(responseCode = "200", description = "Service is available")
	public ResponseEntity<String> health() {
		return ResponseEntity.ok()
				.contentType(MediaType.TEXT_PLAIN)
				.body("OK");
	}

}
