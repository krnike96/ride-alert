package com.ridealert.common.config;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.Base64;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class AppPropertiesValidationTest {

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    private AppProperties buildProps(String base64Secret, List<String> origins) {
        return new AppProperties(
                new AppProperties.JwtProperties(
                        base64Secret,
                        "ridealert-backend",
                        Duration.ofMinutes(15),
                        Duration.ofHours(1),
                        Duration.ofDays(7),
                        Duration.ofDays(30)
                ),
                new AppProperties.CorsProperties(origins),
                new AppProperties.RetentionProperties(90),
                new AppProperties.CookieProperties(true, "Lax"),
                new AppProperties.RateLimitProperties(30),
                false
        );
    }

    @Test
    void acceptsStrongBase64SecretAndExplicitOrigin() {
        String strongSecret = Base64.getEncoder().encodeToString(new byte[32]);
        assertThat(validator.validate(buildProps(strongSecret, List.of("https://app.ridealert.dev")))).isEmpty();
    }

    @Test
    void rejectsShortSecret() {
        String shortSecret = Base64.getEncoder().encodeToString(new byte[16]);
        assertThat(validator.validate(buildProps(shortSecret, List.of("https://app.ridealert.dev")))).isNotEmpty();
    }

    @Test
    void rejectsWildcardCorsOrigin() {
        String strongSecret = Base64.getEncoder().encodeToString(new byte[32]);
        assertThat(validator.validate(buildProps(strongSecret, List.of("*")))).isNotEmpty();
    }
}
