package com.l3water.security.jwt;

public interface RevocationStore {

    boolean isRevoked(String jti);
}
