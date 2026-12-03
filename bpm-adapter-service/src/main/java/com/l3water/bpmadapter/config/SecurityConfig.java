package com.l3water.bpmadapter.config;

import com.l3water.security.jwt.JwtVerifier;
import com.l3water.security.jwt.RevocationStore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class SecurityConfig {

    @Bean
    public JwtVerifier jwtVerifier(@Value("${l3.jwt.secret:}") String secret,
                                   org.springframework.beans.factory.ObjectProvider<RevocationStore> store) {
        return new JwtVerifier(secret, store.getIfAvailable());
    }
}
