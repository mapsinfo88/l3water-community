package com.l3water.authportal.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

class JwtServiceTest {

    @Test
    void menuLookupTokenIsShortLivedAndCanBeRevoked() {
        ObjectProvider<DbTokenRevocationStore> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(null);
        JwtService jwt = new JwtService("test-secret-0123456789abcdef", 43200, provider);

        String token = jwt.issueForMenuLookup("user-1", "alice");
        Map<String, Object> claims = jwt.parse(token);
        assertThat(claims).isNotNull();
        assertThat(((Number) claims.get("exp")).longValue()
                - ((Number) claims.get("iat")).longValue()).isEqualTo(30);

        jwt.revoke(token);
        assertThat(jwt.parse(token)).isNull();
    }
}
