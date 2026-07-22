package com.koa.payments.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.util.matcher.RequestMatcher;

@Configuration(proxyBeanMethods = false)
public class SecurityConfig {

	private static final RequestMatcher PUBLIC_HEALTH_REQUEST = request ->
			HttpMethod.GET.matches(request.getMethod())
					&& (request.getContextPath() + "/health").equals(request.getRequestURI());

	private final String apiKey;

	public SecurityConfig(@Value("${security.api-key}") String apiKey) {
		this.apiKey = apiKey;
	}

	@Bean
	SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
		AuthenticationEntryPoint unauthorizedEntryPoint =
				new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED);
		ApiKeyFilter apiKeyFilter = new ApiKeyFilter(
				apiKey,
				unauthorizedEntryPoint,
				PUBLIC_HEALTH_REQUEST);

		return http
				.csrf(csrf -> csrf.disable())
				.logout(logout -> logout.disable())
				.requestCache(requestCache -> requestCache.disable())
				.sessionManagement(session -> session
						.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
				.exceptionHandling(exceptions -> exceptions
						.authenticationEntryPoint(unauthorizedEntryPoint))
				.authorizeHttpRequests(authorize -> authorize
						.requestMatchers(PUBLIC_HEALTH_REQUEST).permitAll()
						.anyRequest().authenticated())
				.addFilterBefore(apiKeyFilter, UsernamePasswordAuthenticationFilter.class)
				.build();
	}

}
