package com.l3water.mobile.user;

import java.util.List;

public record UserProfile(
        String userId,
        String userName,
        String realName,
        String deptName,
        String postName,
        List<String> roles,
        String mobile,
        String phone,
        String email,
        String status
) {
}
