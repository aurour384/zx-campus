package com.zxcampus.common.api;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.web.bind.MissingServletRequestParameterException;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void missingRequiredItemsReturns400WithCodes() {
        var response = handler.handleMissingItems(new MissingItemsException(List.of("REQ_DOC", "BRANCH")));

        assertThat(response.getStatusCode().value()).isEqualTo(400);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().code()).isEqualTo("MISSING_REQUIRED_ITEMS");
        assertThat(response.getBody().missingItemCodes()).containsExactly("REQ_DOC", "BRANCH");
    }

    @Test
    void missingRequiredRequestParameterReturns400() {
        var response = handler.handleMissingParameter(
                new MissingServletRequestParameterException("studentId", "String"));

        assertThat(response.getStatusCode().value()).isEqualTo(400);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().code()).isEqualTo("VALIDATION_ERROR");
        assertThat(response.getBody().message()).contains("studentId");
    }
}
