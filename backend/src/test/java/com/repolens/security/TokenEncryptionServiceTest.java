package com.repolens.security;

import com.repolens.config.AppProperties;
import com.repolens.exception.ApiException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TokenEncryptionServiceTest {

    private TokenEncryptionService service;

    @BeforeEach
    void setUp() {
        AppProperties props = new AppProperties();
        props.setTokenEncryptionKey("super-secure-test-key-32-bytes-long");
        service = new TokenEncryptionService(props);
    }

    @Test
    void encryptAndDecryptRoundTripUsesDistinctIvs() {
        String rawToken = "gho_16C7e42F292c6912E7710c838347Ae178B4a";
        String enc1 = service.encrypt(rawToken);
        String enc2 = service.encrypt(rawToken);

        assertThat(enc1).isNotEqualTo(rawToken);
        assertThat(enc1).isNotEqualTo(enc2);
        assertThat(service.decrypt(enc1)).isEqualTo(rawToken);
        assertThat(service.decrypt(enc2)).isEqualTo(rawToken);
    }

    @Test
    void tamperedCiphertextThrowsApiException() {
        String enc = service.encrypt("gho_secret_token");
        String tampered = enc.substring(0, enc.length() - 4) + "AAAA";

        assertThatThrownBy(() -> service.decrypt(tampered))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("decrypt");
    }
}
