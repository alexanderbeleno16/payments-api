package com.koa.payments.security;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Collections;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.web.filter.OncePerRequestFilter;

public final class ApiKeyFilter extends OncePerRequestFilter {

	static final String API_KEY_HEADER = "X-API-KEY";
	private static final String PUBLIC_HEALTH_PATH = "/health";

	private final byte[] expectedApiKey;
	private final AuthenticationEntryPoint authenticationEntryPoint;

	public ApiKeyFilter(String expectedApiKey, AuthenticationEntryPoint authenticationEntryPoint) {
		if (expectedApiKey == null || expectedApiKey.isBlank()) {
			throw new IllegalArgumentException("The configured API key must not be blank");
		}

		this.expectedApiKey = expectedApiKey.getBytes(StandardCharsets.UTF_8);
		this.authenticationEntryPoint = authenticationEntryPoint;
	}

	@Override
	protected boolean shouldNotFilter(HttpServletRequest request) {
		String healthPath = request.getContextPath() + PUBLIC_HEALTH_PATH;
		return HttpMethod.GET.matches(request.getMethod())
				&& healthPath.equals(request.getRequestURI());
	}

	@Override
	protected void doFilterInternal(
			HttpServletRequest request,
			HttpServletResponse response,
			FilterChain filterChain) throws ServletException, IOException {
		String suppliedApiKey = request.getHeader(API_KEY_HEADER);

		if (!matchesExpectedKey(suppliedApiKey)) {
			SecurityContextHolder.clearContext();
			authenticationEntryPoint.commence(
					request,
					response,
					new BadCredentialsException("Invalid API key"));
			return;
		}

		SecurityContext context = SecurityContextHolder.createEmptyContext();
		context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
				"api-key-client",
				null,
				Collections.emptyList()));
		SecurityContextHolder.setContext(context);

		filterChain.doFilter(request, response);
	}

	private boolean matchesExpectedKey(String suppliedApiKey) {
		return suppliedApiKey != null
				&& MessageDigest.isEqual(
					expectedApiKey,
					suppliedApiKey.getBytes(StandardCharsets.UTF_8));
	}

}
