package com.l3water.security.authz;

import java.util.Set;

public interface ModuleAccessStore {

    Set<String> authorizedTopNames(String userId) throws Exception;

    static ModuleAccessStore unavailable(String reason) {
        return userId -> {
            throw new IllegalStateException(reason);
        };
    }
}
