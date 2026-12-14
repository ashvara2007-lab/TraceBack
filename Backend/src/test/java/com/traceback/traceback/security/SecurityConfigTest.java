package com.traceback.traceback.security;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.cors.CorsConfiguration;

import static org.assertj.core.api.Assertions.assertThat;

class SecurityConfigTest {

    @Test
    void corsAllowedOriginPatterns_allowsScopedVercelPatterns_andRejectsBareWildcard() {
        SecurityConfig config = new SecurityConfig(
                null,
                null,
                "*, https://*.vercel.app, http://127.0.0.1:5500"
        );

        CorsConfiguration cors = config.corsConfigurationSource()
                .getCorsConfiguration(new MockHttpServletRequest());

        assertThat(cors).isNotNull();
        assertThat(cors.getAllowedOriginPatterns())
                .containsExactly("https://*.vercel.app", "http://127.0.0.1:5500")
                .doesNotContain("*");
        assertThat(cors.checkOrigin("https://traceback-app.vercel.app")).isEqualTo("https://traceback-app.vercel.app");
        assertThat(cors.checkOrigin("http://127.0.0.1:5500")).isEqualTo("http://127.0.0.1:5500");
        assertThat(cors.checkOrigin("https://unauthorized.example.com")).isNull();
    }
}
