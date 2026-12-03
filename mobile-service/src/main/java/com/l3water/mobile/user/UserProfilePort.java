package com.l3water.mobile.user;

import java.util.Optional;

public interface UserProfilePort {

    Optional<UserProfile> find(String userId);

    boolean available();
}
