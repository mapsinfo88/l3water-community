package com.l3water.security.authz;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import javax.sql.DataSource;

public final class JdbcModuleAccessStore implements ModuleAccessStore {

    private static final String ROOT_COND = "(m.PID IS NULL OR m.PID = '' OR m.PID = '-1')";

    private final DataSource dataSource;
    private final long ttlMillis;
    private final ConcurrentHashMap<String, Entry> cache = new ConcurrentHashMap<>();

    public JdbcModuleAccessStore(DataSource dataSource) {
        this(dataSource, 60_000L);
    }

    public JdbcModuleAccessStore(DataSource dataSource, long ttlMillis) {
        if (dataSource == null) {
            throw new IllegalArgumentException("dataSource 为空：鉴权无法 fail-open，也不许静默放行");
        }
        this.dataSource = dataSource;
        this.ttlMillis = ttlMillis;
    }

    @Override
    public Set<String> authorizedTopNames(String userId) throws Exception {
        if (userId == null || userId.isBlank()) {
            throw new SQLException("userId 为空");
        }
        Entry cached = cache.get(userId);
        long now = System.currentTimeMillis();
        if (cached != null && cached.expiresAt > now) {
            return cached.names;
        }
        Set<String> names = load(userId);
        cache.put(userId, new Entry(names, now + ttlMillis));
        return names;
    }

    private Set<String> load(String userId) throws Exception {
        List<String> groups = resolveGroupIds(userId);
        if (groups.isEmpty()) {

            return Collections.emptySet();
        }
        StringBuilder sql = new StringBuilder(256);
        sql.append("SELECT DISTINCT m.MENUNAME FROM sys_menu m ")
           .append("JOIN sys_privs_menu p ON p.MENUID = m.ID ")
           .append("WHERE p.TYPE = 'G' AND p.PRIVSID IN (")
           .append(placeholders(groups.size()))
           .append(") AND ").append(ROOT_COND)
           .append(" AND COALESCE(m.STATE, '1') <> '0'");
        Set<String> out = new LinkedHashSet<>();
        try (Connection c = dataSource.getConnection();
             PreparedStatement ps = c.prepareStatement(sql.toString())) {
            for (int i = 0; i < groups.size(); i++) {
                ps.setString(i + 1, groups.get(i));
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String n = AuthzRules.normalizeName(rs.getString(1));
                    if (!n.isEmpty()) {
                        out.add(n);
                    }
                }
            }
        }
        return Collections.unmodifiableSet(out);
    }

    private List<String> resolveGroupIds(String userId) throws Exception {
        LinkedHashSet<String> ids = new LinkedHashSet<>();
        collect(ids, "SELECT GROUPID FROM sys_group_member WHERE MEMBERTYPE = 'U' AND MEMBERID = ?",
                userId);
        collect(ids, "SELECT GROUPID FROM sys_group_member WHERE MEMBERTYPE = 'R' AND MEMBERID IN "
                + "(SELECT ROLEID FROM sys_role_member WHERE USERID = ?)", userId);
        List<String> deptIds = new ArrayList<>();
        try (Connection c = dataSource.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "SELECT DISTINCT p.DEPTID FROM sys_user_post up JOIN sys_post p ON p.ID = up.POSTID "
                   + "WHERE up.USERID = ? AND p.DEPTID IS NOT NULL AND p.DEPTID <> ''")) {
            ps.setString(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    deptIds.add(rs.getString(1));
                }
            }
        }
        if (!deptIds.isEmpty()) {
            ids.addAll(queryStrings(
                    "SELECT GROUPID FROM sys_group_member WHERE MEMBERTYPE = 'D' AND MEMBERID IN (",
                    deptIds, ")"));
        }
        if (ids.isEmpty()) {
            return new ArrayList<>();
        }
        boolean changed = true;
        int guard = 0;
        while (changed && guard++ < 16) {
            changed = false;
            for (String parent : queryStrings(
                    "SELECT GROUPID FROM sys_group_member WHERE MEMBERTYPE = 'G' AND MEMBERID IN (",
                    new ArrayList<>(ids), ")")) {
                if (ids.add(parent)) {
                    changed = true;
                }
            }
        }
        return new ArrayList<>(ids);
    }

    private void collect(LinkedHashSet<String> acc, String sql, String arg) throws SQLException {
        try (Connection c = dataSource.getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, arg);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    acc.add(rs.getString(1));
                }
            }
        }
    }

    private LinkedHashSet<String> queryStrings(String head, List<String> args, String tail)
            throws SQLException {
        LinkedHashSet<String> out = new LinkedHashSet<>();
        try (Connection c = dataSource.getConnection();
             PreparedStatement ps = c.prepareStatement(head + placeholders(args.size()) + tail)) {
            for (int i = 0; i < args.size(); i++) {
                ps.setString(i + 1, args.get(i));
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.add(rs.getString(1));
                }
            }
        }
        return out;
    }

    public void evict(String userId) {
        if (userId != null) {
            cache.remove(userId);
        }
    }

    public void evictAll() {
        cache.clear();
    }

    private static String placeholders(int n) {
        return String.join(",", Collections.nCopies(n, "?"));
    }

    private static final class Entry {
        final Set<String> names;
        final long expiresAt;

        Entry(Set<String> names, long expiresAt) {
            this.names = names;
            this.expiresAt = expiresAt;
        }
    }
}
