package com.l3water.mobile.user;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcUserProfileQuery implements UserProfilePort {

    private static final String SQL = """
            SELECT u.ID, u.USERNAME, u.REALNAME, u.MOBILE, u.PHONE, u.EMAIL, u.STATUS,
                   (SELECT d.DEPTNAME FROM dept_user_v d WHERE d.ID = u.ID LIMIT 1) AS deptName,
                   (SELECT d.POSTNAME FROM dept_user_v d WHERE d.ID = u.ID LIMIT 1) AS postName,
                   (SELECT GROUP_CONCAT(DISTINCT r.ROLENAME ORDER BY r.SEQ SEPARATOR ',')
                      FROM sys_role r
                      JOIN sys_role_member m ON m.ROLEID = r.ID
                     WHERE m.USERID = u.ID) AS roles
              FROM sys_user u
             WHERE u.ID = ?
             LIMIT 1
            """;

    private final JdbcTemplate jdbc;

    public JdbcUserProfileQuery(ObjectProvider<JdbcTemplate> jdbcProvider) {
        this.jdbc = jdbcProvider.getIfAvailable();
    }

    @Override
    public boolean available() {
        return jdbc != null;
    }

    @Override
    public Optional<UserProfile> find(String userId) {
        if (jdbc == null || userId == null || userId.isBlank()) {
            return Optional.empty();
        }
        List<UserProfile> rows = jdbc.query(SQL, (rs, n) -> new UserProfile(
                rs.getString("ID"),
                rs.getString("USERNAME"),
                rs.getString("REALNAME"),
                rs.getString("deptName"),
                rs.getString("postName"),
                splitRoles(rs.getString("roles")),
                rs.getString("MOBILE"),
                rs.getString("PHONE"),
                rs.getString("EMAIL"),
                rs.getString("STATUS")
        ), userId);
        return rows.stream().findFirst();
    }

    private static List<String> splitRoles(String raw) {
        if (raw == null || raw.isBlank()) {
            return List.of();
        }
        List<String> roles = new ArrayList<>();
        for (String s : raw.split(",")) {
            String name = s.trim();
            if (!name.isEmpty()) {
                roles.add(name);
            }
        }
        return roles;
    }
}
