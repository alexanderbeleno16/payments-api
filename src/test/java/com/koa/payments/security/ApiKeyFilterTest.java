package com.koa.payments.security;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.util.matcher.RequestMatcher;

import static org.junit.jupiter.api.Assertions.assertThrows;

class ApiKeyFilterTest {

	@ParameterizedTest
	@NullAndEmptySource
	@ValueSource(strings = { " ", "\t", "\n" })
	void rejectsBlankConfiguredApiKey(String configuredApiKey) {
		HttpStatusEntryPoint unauthorizedEntryPoint =
				new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED);
		RequestMatcher noPublicRequests = request -> false;

		assertThrows(
				IllegalArgumentException.class,
				() -> new ApiKeyFilter(
						configuredApiKey,
						unauthorizedEntryPoint,
						noPublicRequests));
	}

}
