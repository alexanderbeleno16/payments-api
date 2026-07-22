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
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;

@Configuration(proxyBeanMethods = false)
public class SecurityConfig {

	private static final RequestMatcher PUBLIC_HEALTH_AND_API_DOCS_GET_REQUESTS = new OrRequestMatcher(
			PathPatternRequestMatcher.pathPattern(HttpMethod.GET, "/health"),
			PathPatternRequestMatcher.pathPattern(HttpMethod.GET, "/swagger-ui.html"),
			PathPatternRequestMatcher.pathPattern(HttpMethod.GET, "/swagger-ui/**"),
			PathPatternRequestMatcher.pathPattern(HttpMethod.GET, "/v3/api-docs"),
			PathPatternRequestMatcher.pathPattern(HttpMethod.GET, "/v3/api-docs/**"));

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
				PUBLIC_HEALTH_AND_API_DOCS_GET_REQUESTS);

		return http
				.csrf(csrf -> csrf.disable())
				.logout(logout -> logout.disable())
				.requestCache(requestCache -> requestCache.disable())
				.sessionManagement(session -> session
						.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
				.exceptionHandling(exceptions -> exceptions
						.authenticationEntryPoint(unauthorizedEntryPoint))
				.authorizeHttpRequests(authorize -> authorize
						.requestMatchers(PUBLIC_HEALTH_AND_API_DOCS_GET_REQUESTS).permitAll()
						.anyRequest().authenticated())
				.addFilterBefore(apiKeyFilter, UsernamePasswordAuthenticationFilter.class)
				.build();
	}

}
