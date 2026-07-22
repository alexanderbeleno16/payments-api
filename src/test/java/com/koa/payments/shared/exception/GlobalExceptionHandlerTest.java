package com.koa.payments.shared.exception;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class GlobalExceptionHandlerTest {

	@Test
	void deduplicatesRepeatedMessagesForTheSamePublicField() throws Exception {
		MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new ValidationController())
				.setControllerAdvice(new GlobalExceptionHandler())
				.build();

		mockMvc.perform(post("/validation")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors[0].field").value("publicField"))
				.andExpect(jsonPath("$.errors[0].messages[0]").value("must be provided"))
				.andExpect(jsonPath("$.errors[0].messages[1]").doesNotExist())
				.andExpect(jsonPath("$.errors[1]").doesNotExist());
	}

	@RestController
	static class ValidationController {

		@PostMapping("/validation")
		void validate(@Valid @RequestBody DuplicateMessageRequest request) {
		}
	}

	private record DuplicateMessageRequest(
			@JsonProperty("publicField")
			@NotNull(message = "must be provided")
			@NotBlank(message = "must be provided")
			String internalField) {
	}
}
