package com.l3water.system.nbs;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.l3water.system.config.SystemDbUrlPresentCondition;

@Component
@Primary
@Conditional(SystemDbUrlPresentCondition.class)
public class JdbcNbsStore implements NbsStore {

    private static final Logger log = LoggerFactory.getLogger(JdbcNbsStore.class);

    private static final int MENU_NAME_MAX = 200;
    private static final int MENU_URL_MAX = 500;
    private static final int MENU_ICON_MAX = 200;
    private static final int MENU_DESC_MAX = 2000;

    private static final String SQL_DEPT_TREE =
            "SELECT ID, DEPTNAME, PDEPTID, SEQ, STATE FROM sys_dept ORDER BY SEQ, ID";

    private static final String SQL_USER_SELECT =
            "SELECT u.ID AS USERID, u.USERNAME, u.REALNAME, u.PHONE, u.MOBILE, u.EMAIL, u.SEX, u.STATUS, "
          + "(SELECT p.DEPTID FROM sys_user_post up JOIN sys_post p ON p.ID = up.POSTID "
          + "  WHERE up.USERID = u.ID ORDER BY p.SEQ, p.ID LIMIT 1) AS DEPTID "
          + "FROM sys_user u ";

    private final JdbcTemplate jdbc;

    private final int passwordMinLength;

    public JdbcNbsStore(JdbcTemplate systemJdbcTemplate,
                        @org.springframework.beans.factory.annotation.Value("${auth.password.min-length:8}")
                        int passwordMinLength) {
        this.jdbc = systemJdbcTemplate;
        this.passwordMinLength = passwordMinLength;
    }

    @Override
    public List<DeptNode> deptTree() {
        List<DeptNode> all = jdbc.query(SQL_DEPT_TREE, (rs, i) -> {
            String parent = rs.getString("PDEPTID");
            return new DeptNode(
                    rs.getString("ID"),
                    rs.getString("DEPTNAME"),
                    parent == null || "-1".equals(parent.trim()) ? "0" : parent,
                    rs.getInt("SEQ"),

                    "0".equals(rs.getString("STATE")));
        });

        return new ArrayList<>(all);
    }

    private static final String SQL_DEPT_ONE =
            "SELECT ID, DEPTCODE, DEPTNAME, ABBREVIATION, PDEPTID, SEQ, DESCRIPTION, DEPTTYPE, "
          + "DISTRICTID, DEPTLEVEL, STATE FROM sys_dept WHERE ID = ?";

    @Override
    public DeptDTO getDept(String deptId) {
        if (deptId == null || deptId.isBlank()) {
            return null;
        }
        List<DeptDTO> rows = jdbc.query(SQL_DEPT_ONE, (rs, i) -> mapDept(rs), deptId);
        return rows.isEmpty() ? null : rows.get(0);
    }

    private static DeptDTO mapDept(java.sql.ResultSet rs) throws java.sql.SQLException {
        String parent = rs.getString("PDEPTID");
        Object level = rs.getObject("DEPTLEVEL");
        return new DeptDTO(
                rs.getString("ID"),
                rs.getString("DEPTCODE"),
                rs.getString("DEPTNAME"),
                parent == null || "-1".equals(parent.trim()) ? "0" : parent,
                rs.getInt("SEQ"),
                rs.getString("DESCRIPTION"),
                rs.getString("DEPTTYPE"),
                rs.getString("DISTRICTID"),
                rs.getString("ABBREVIATION"),
                level == null ? null : ((Number) level).intValue(),
                "0".equals(rs.getString("STATE")));
    }

    @Override
    @Transactional
    public DeptDTO saveDept(DeptDTO in) {
        if (in == null || in.name() == null || in.name().isBlank()) {
            throw new IllegalArgumentException("部门名称不能为空！");
        }
        String name = in.name().trim();
        String code = in.code() == null ? null : in.code().trim();
        boolean isNew = in.id() == null || in.id().isBlank();

        String parentId = normalizeParent(in.parentId());

        if (!isNew) {
            assertNoCycle(in.id(), parentId);
        }
        if (code != null && !code.isEmpty()) {
            Integer dup = isNew
                    ? jdbc.queryForObject("SELECT COUNT(*) FROM sys_dept WHERE DEPTCODE = ?", Integer.class, code)
                    : jdbc.queryForObject("SELECT COUNT(*) FROM sys_dept WHERE DEPTCODE = ? AND ID <> ?",
                            Integer.class, code, in.id());
            if (dup != null && dup > 0) {
                throw new IllegalArgumentException("部门编码已存在：" + code);
            }
        }

        String state = in.disabled() ? "0" : "1";
        int level = levelOf(parentId);
        String id = in.id();
        int seq = in.orderNo() == null ? nextDeptSeq(parentId) : in.orderNo();

        if (isNew) {
            id = UUID.randomUUID().toString();
            jdbc.update("INSERT INTO sys_dept (ID, DEPTCODE, DEPTNAME, ABBREVIATION, PDEPTID, SEQ, DESCRIPTION, "
                      + "DEPTTYPE, DISTRICTID, DEPTLEVEL, STATE) VALUES (?,?,?,?,?,?,?,?,?,?,?)",
                    id, code, name, in.abbreviation(), parentId, seq, in.description(), in.deptType(),
                    in.districtId(), level, state);
        } else {
            int n = jdbc.update("UPDATE sys_dept SET DEPTCODE=?, DEPTNAME=?, ABBREVIATION=?, PDEPTID=?, SEQ=?, "
                    + "DESCRIPTION=?, DEPTTYPE=?, DISTRICTID=?, DEPTLEVEL=?, STATE=? WHERE ID=?",
                    code, name, in.abbreviation(), parentId, seq, in.description(), in.deptType(),
                    in.districtId(), level, state, id);
            if (n == 0) {
                throw new IllegalArgumentException("部门不存在：" + id);
            }

            refreshSubtreeLevel(id, level);
        }
        return getDept(id);
    }

    @Override
    public boolean disableDept(String deptId) {
        Integer child = jdbc.queryForObject(
                "SELECT COUNT(*) FROM sys_dept WHERE PDEPTID = ? AND (STATE IS NULL OR STATE <> '0')",
                Integer.class, deptId);
        if (child != null && child > 0) {
            throw new IllegalArgumentException("该部门下有启用的下级部门，请先停用下级！");
        }
        return jdbc.update("UPDATE sys_dept SET STATE = '0' WHERE ID = ?", deptId) > 0;
    }

    @Override
    @Transactional
    public boolean deleteDept(String deptId) {
        Integer children = jdbc.queryForObject(
                "SELECT COUNT(*) FROM sys_dept WHERE PDEPTID = ?", Integer.class, deptId);
        if (children != null && children > 0) {
            throw new IllegalArgumentException("该部门下有 " + children + " 个子部门，请先删除子部门！");
        }
        Integer posts = jdbc.queryForObject(
                "SELECT COUNT(*) FROM sys_post WHERE DEPTID = ?", Integer.class, deptId);
        if (posts != null && posts > 0) {
            throw new IllegalArgumentException("该部门下还有 " + posts + " 个岗位，请先删除或调整岗位！");
        }
        return jdbc.update("DELETE FROM sys_dept WHERE ID = ?", deptId) > 0;
    }

    private static String normalizeParent(String parentId) {
        if (parentId == null || parentId.isBlank() || "0".equals(parentId.trim())) {
            return "-1";
        }
        return parentId.trim();
    }

    private int levelOf(String parentId) {
        if ("-1".equals(parentId)) {
            return 1;
        }
        Integer lv = jdbc.query("SELECT DEPTLEVEL FROM sys_dept WHERE ID = ?",
                rs -> rs.next() ? rs.getInt(1) : null, parentId);
        return (lv == null ? 0 : lv) + 1;
    }

    private int nextDeptSeq(String parentId) {
        Integer s = jdbc.queryForObject("SELECT COALESCE(MAX(SEQ), 0) FROM sys_dept WHERE PDEPTID = ?",
                Integer.class, parentId);
        return (s == null ? 0 : s) + 1;
    }

    private void assertNoCycle(String deptId, String newParentId) {
        if (newParentId == null || "-1".equals(newParentId)) {
            return;
        }
        if (deptId.equals(newParentId)) {
            throw new IllegalArgumentException("上级部门不能是自己！");
        }
        String cur = newParentId;
        int guard = 0;
        while (cur != null && !"-1".equals(cur) && guard++ < 64) {
            if (cur.equals(deptId)) {
                throw new IllegalArgumentException("上级部门不能是自己的下级（会形成环）！");
            }
            List<String> p = jdbc.queryForList("SELECT PDEPTID FROM sys_dept WHERE ID = ?", String.class, cur);
            cur = p.isEmpty() ? null : p.get(0);
        }
    }

    private void refreshSubtreeLevel(String parentId, int parentLevel) {
        List<String> children = jdbc.queryForList("SELECT ID FROM sys_dept WHERE PDEPTID = ?", String.class, parentId);
        for (String child : children) {
            int lv = parentLevel + 1;
            jdbc.update("UPDATE sys_dept SET DEPTLEVEL = ? WHERE ID = ?", lv, child);
            refreshSubtreeLevel(child, lv);
        }
    }

    @Override
    public List<PostNode> listPosts(String deptId) {
        boolean filter = deptId != null && !deptId.isBlank();
        String sql = "SELECT ID, POSTNAME, DEPTID, PPOSTID, SEQ, STATE FROM sys_post "
                   + (filter ? "WHERE DEPTID = ? " : "") + "ORDER BY SEQ, ID";
        return filter ? jdbc.query(sql, this::mapPost, deptId) : jdbc.query(sql, this::mapPost);
    }

    private PostNode mapPost(java.sql.ResultSet rs, int rowNum) throws java.sql.SQLException {
        return new PostNode(
                rs.getString("ID"),
                rs.getString("POSTNAME"),
                rs.getString("DEPTID"),
                rs.getString("PPOSTID"),
                rs.getInt("SEQ"),
                "0".equals(rs.getString("STATE")));
    }

    @Override
    public List<GroupNode> listGroups(String keyword, String groupType) {
        boolean hasKeyword = keyword != null && !keyword.isBlank();
        boolean hasType = groupType != null && !groupType.isBlank();
        List<String> where = new ArrayList<>(2);
        List<Object> args = new ArrayList<>(2);
        if (hasKeyword) {
            where.add("g.GROUPNAME LIKE ?");
            args.add("%" + keyword.trim() + "%");
        }
        if (hasType) {
            where.add("g.GROUPTYPE = ?");
            args.add(groupType.trim());
        }
        String sql = "SELECT g.ID, g.GROUPNAME, g.GROUPTYPE, g.ALIAS, g.SEQ, g.STATE, "
                   + "(SELECT COUNT(*) FROM sys_group_member m WHERE m.GROUPID = g.ID) AS MC, "
                   + "(SELECT COUNT(*) FROM sys_privs_menu p WHERE p.PRIVSID = g.ID AND p.TYPE = 'G') AS PC "
                   + "FROM sys_group g "
                   + (where.isEmpty() ? "" : "WHERE " + String.join(" AND ", where) + " ")
                   + "ORDER BY g.SEQ, g.GROUPNAME";
        return jdbc.query(sql, this::mapGroup, args.toArray());
    }

    private GroupNode mapGroup(java.sql.ResultSet rs, int rowNum) throws java.sql.SQLException {
        Object seq = rs.getObject("SEQ");
        return new GroupNode(
                rs.getString("ID"),
                rs.getString("GROUPNAME"),
                rs.getString("GROUPTYPE"),
                rs.getString("ALIAS"),
                seq == null ? null : ((Number) seq).intValue(),
                "0".equals(rs.getString("STATE")),
                rs.getInt("MC"),
                rs.getInt("PC"));
    }

    @Override
    public List<GroupMember> listGroupMembers(String groupId) {
        List<String[]> raw = jdbc.query(
                "SELECT MEMBERID, MEMBERTYPE FROM sys_group_member WHERE GROUPID = ?",
                (rs, i) -> new String[] { rs.getString("MEMBERID"), rs.getString("MEMBERTYPE") }, groupId);

        List<GroupMember> out = new ArrayList<>(raw.size());
        for (String[] r : raw) {
            String memberId = r[0];
            String type = r[1] == null ? "" : r[1].trim();
            String name = memberId;
            String postName = null;
            String deptName = null;
            switch (type) {
                case "U" -> {
                    List<Map<String, Object>> u = jdbc.queryForList(
                            "SELECT u.REALNAME, u.USERNAME, p.POSTNAME, d.DEPTNAME FROM sys_user u "
                          + "LEFT JOIN sys_user_post up ON up.USERID = u.ID "
                          + "LEFT JOIN sys_post p ON p.ID = up.POSTID "
                          + "LEFT JOIN sys_dept d ON d.ID = p.DEPTID WHERE u.ID = ?", memberId);
                    if (!u.isEmpty()) {
                        Map<String, Object> row = u.get(0);
                        Object rn = row.get("REALNAME");
                        name = rn == null || String.valueOf(rn).isBlank()
                                ? String.valueOf(row.get("USERNAME")) : String.valueOf(rn);
                        postName = row.get("POSTNAME") == null ? null : String.valueOf(row.get("POSTNAME"));
                        deptName = row.get("DEPTNAME") == null ? null : String.valueOf(row.get("DEPTNAME"));
                    }
                }
                case "R" -> name = firstString("SELECT ROLENAME FROM sys_role WHERE ID = ?", memberId, name);
                case "G" -> name = firstString("SELECT GROUPNAME FROM sys_group WHERE ID = ?", memberId, name);
                case "D" -> name = firstString("SELECT DEPTNAME FROM sys_dept WHERE ID = ?", memberId, name);
                default -> { }
            }
            out.add(new GroupMember(memberId, name, type, postName, deptName));
        }
        return out;
    }

    private String firstString(String sql, String arg, String fallback) {
        List<String> v = jdbc.queryForList(sql, String.class, arg);
        return v.isEmpty() || v.get(0) == null ? fallback : v.get(0);
    }

    private static final String SQL_GROUP_ONE =
            "SELECT g.ID, g.GROUPNAME, g.GROUPTYPE, g.ALIAS, g.DESCRIPTION, g.SEQ, g.STATE, "
          + "(SELECT COUNT(*) FROM sys_group_member m WHERE m.GROUPID = g.ID) AS MC, "
          + "(SELECT COUNT(*) FROM sys_privs_menu p WHERE p.PRIVSID = g.ID AND p.TYPE = 'G') AS PC "
          + "FROM sys_group g WHERE g.ID = ?";

    @Override
    public GroupDTO getGroup(String groupId) {
        if (groupId == null || groupId.isBlank()) {
            return null;
        }
        List<GroupDTO> rows = jdbc.query(SQL_GROUP_ONE, (rs, i) -> new GroupDTO(
                rs.getString("ID"),
                rs.getString("GROUPNAME"),
                rs.getString("GROUPTYPE"),
                rs.getString("ALIAS"),
                rs.getString("DESCRIPTION"),
                rs.getInt("SEQ"),
                "0".equals(rs.getString("STATE")),
                rs.getInt("MC"),
                rs.getInt("PC")), groupId);
        return rows.isEmpty() ? null : rows.get(0);
    }

    @Override
    @Transactional
    public GroupDTO saveGroup(GroupDTO in) {
        if (in == null || in.groupName() == null || in.groupName().isBlank()) {
            throw new IllegalArgumentException("组名称不能为空！");
        }
        String name = in.groupName().trim();
        String state = in.disabled() ? "0" : "1";
        boolean isNew = in.groupId() == null || in.groupId().isBlank();
        String id = in.groupId();
        int seq = in.orderNo() == null ? nextGroupSeq() : in.orderNo();

        if (isNew) {
            id = UUID.randomUUID().toString();
            jdbc.update("INSERT INTO sys_group (ID, GROUPNAME, GROUPTYPE, ALIAS, DESCRIPTION, SEQ, STATE) "
                      + "VALUES (?, ?, ?, ?, ?, ?, ?)",
                    id, name, in.groupType(), in.alias(), in.description(), seq, state);
        } else {
            int n = jdbc.update("UPDATE sys_group SET GROUPNAME = ?, GROUPTYPE = ?, ALIAS = ?, DESCRIPTION = ?, "
                    + "SEQ = ?, STATE = ? WHERE ID = ?",
                    name, in.groupType(), in.alias(), in.description(), seq, state, id);
            if (n == 0) {
                throw new IllegalArgumentException("用户组不存在：" + id);
            }
        }
        return getGroup(id);
    }

    @Override
    public boolean disableGroup(String groupId) {
        return jdbc.update("UPDATE sys_group SET STATE = '0' WHERE ID = ?", groupId) > 0;
    }

    @Override
    public boolean enableGroup(String groupId) {
        return jdbc.update("UPDATE sys_group SET STATE = '1' WHERE ID = ?", groupId) > 0;
    }

    @Override
    @Transactional
    public int deleteGroups(List<String> groupIds) {
        int deleted = 0;
        for (String raw : groupIds) {
            String id = raw == null ? "" : raw.trim();
            if (id.isEmpty()) {
                continue;
            }

            jdbc.update("DELETE FROM sys_group_member WHERE GROUPID = ?", id);
            jdbc.update("DELETE FROM sys_group_member WHERE MEMBERID = ? AND MEMBERTYPE = 'G'", id);
            jdbc.update("DELETE FROM sys_privs_menu WHERE PRIVSID = ? AND TYPE = 'G'", id);
            deleted += jdbc.update("DELETE FROM sys_group WHERE ID = ?", id);
        }
        return deleted;
    }

    private int nextGroupSeq() {
        Integer s = jdbc.queryForObject("SELECT COALESCE(MAX(SEQ), 0) FROM sys_group", Integer.class);
        return (s == null ? 0 : s) + 1;
    }

    @Override
    @Transactional
    public List<GroupMember> addGroupMember(MemberRef ref) {
        requireMemberRef(ref);
        String type = ref.memberType().trim().toUpperCase();
        if (!List.of("U", "R", "G", "D").contains(type)) {
            throw new IllegalArgumentException("成员类型只能是 U(人)/R(角色)/G(组)/D(部门)！");
        }
        requireGroup(ref.groupId());
        requireMemberExists(type, ref.memberId());
        if ("G".equals(type)) {
            if (ref.memberId().equals(ref.groupId())) {
                throw new IllegalArgumentException("不能把组加入它自己！");
            }

            if (groupContains(ref.memberId(), ref.groupId(), 0)) {
                throw new IllegalArgumentException("该组已包含当前组，加入会形成环！");
            }
        }
        Integer dup = jdbc.queryForObject(
                "SELECT COUNT(*) FROM sys_group_member WHERE GROUPID = ? AND MEMBERID = ? AND MEMBERTYPE = ?",
                Integer.class, ref.groupId(), ref.memberId(), type);
        if (dup != null && dup > 0) {
            throw new IllegalArgumentException("该成员已在组内！");
        }
        jdbc.update("INSERT INTO sys_group_member (ID, GROUPID, MEMBERID, MEMBERTYPE) VALUES (?, ?, ?, ?)",
                UUID.randomUUID().toString(), ref.groupId(), ref.memberId(), type);
        return listGroupMembers(ref.groupId());
    }

    @Override
    @Transactional
    public List<GroupMember> removeGroupMember(MemberRef ref) {
        requireMemberRef(ref);
        requireGroup(ref.groupId());
        String type = ref.memberType().trim().toUpperCase();
        int n = jdbc.update(
                "DELETE FROM sys_group_member WHERE GROUPID = ? AND MEMBERID = ? AND MEMBERTYPE = ?",
                ref.groupId(), ref.memberId(), type);
        if (n == 0) {
            throw new IllegalArgumentException("该成员不在组内！");
        }
        return listGroupMembers(ref.groupId());
    }

    @Override
    public GroupUserPage listGroupUsers(String groupId, String userName, String realName,
                                        String sex, int page, int pageSize) {
        if (groupId == null || groupId.isBlank()) {
            throw new IllegalArgumentException("组 ID 不能为空！");
        }
        List<String> conditions = new ArrayList<>();
        conditions.add("m.GROUPID = ?");
        conditions.add("m.MEMBERTYPE = 'U'");
        List<Object> args = new ArrayList<>();
        args.add(groupId.trim());
        if (userName != null && !userName.isBlank()) {
            conditions.add("u.USERNAME LIKE ?");
            args.add("%" + userName.trim() + "%");
        }
        if (realName != null && !realName.isBlank()) {
            conditions.add("u.REALNAME LIKE ?");
            args.add("%" + realName.trim() + "%");
        }
        if (sex != null && !sex.isBlank()) {
            conditions.add("u.SEX = ?");
            args.add(sex.trim());
        }
        String whereSql = "WHERE " + String.join(" AND ", conditions) + " ";

        Long total = jdbc.queryForObject(
                "SELECT COUNT(*) FROM sys_group_member m JOIN sys_user u ON u.ID = m.MEMBERID "
              + whereSql, Long.class, args.toArray());

        int size = pageSize <= 0 ? 10 : Math.min(pageSize, 200);
        int from = Math.max(0, (page - 1) * size);
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(size);
        pageArgs.add(from);
        List<GroupUser> rows = jdbc.query(
                "SELECT DISTINCT u.ID, u.USERNAME, u.REALNAME, u.EMAIL, u.MOBILE, u.PHONE, u.SEX, u.STATUS "
              + "FROM sys_group_member m JOIN sys_user u ON u.ID = m.MEMBERID "
              + whereSql + "ORDER BY u.USERNAME, u.ID LIMIT ? OFFSET ?",
                (rs, i) -> new GroupUser(
                        rs.getString("ID"), rs.getString("USERNAME"), rs.getString("REALNAME"),
                        rs.getString("EMAIL"), rs.getString("MOBILE"), rs.getString("PHONE"),
                        rs.getString("SEX"), "0".equals(rs.getString("STATUS"))),
                pageArgs.toArray());
        return new GroupUserPage(total == null ? 0 : total, rows);
    }

    @Override
    @Transactional
    public BatchAddResult addGroupMembersBatch(MemberBatch batch) {
        if (batch == null || batch.groupId() == null || batch.groupId().isBlank()) {
            throw new IllegalArgumentException("组 ID 不能为空！");
        }
        if (batch.memberType() == null || batch.memberType().isBlank()) {
            throw new IllegalArgumentException("成员类型不能为空！");
        }
        String type = batch.memberType().trim().toUpperCase();
        if (!List.of("U", "R", "G", "D").contains(type)) {
            throw new IllegalArgumentException("成员类型只能是 U(人)/R(角色)/G(组)/D(部门)！");
        }
        List<String> ids = new ArrayList<>();
        if (batch.memberIds() != null) {
            for (String raw : batch.memberIds()) {
                String id = raw == null ? "" : raw.trim();
                if (!id.isEmpty() && !ids.contains(id)) {
                    ids.add(id);
                }
            }
        }
        if (ids.isEmpty()) {
            throw new IllegalArgumentException("请至少选择一个成员！");
        }
        requireGroup(batch.groupId());
        int added = 0;
        int skipped = 0;
        for (String memberId : ids) {

            Integer dup = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM sys_group_member WHERE GROUPID = ? AND MEMBERID = ? AND MEMBERTYPE = ?",
                    Integer.class, batch.groupId(), memberId, type);
            if (dup != null && dup > 0) {
                skipped++;
                continue;
            }
            requireMemberExists(type, memberId);
            if ("G".equals(type)) {
                if (memberId.equals(batch.groupId())) {
                    throw new IllegalArgumentException("不能把组加入它自己！");
                }
                if (groupContains(memberId, batch.groupId(), 0)) {
                    throw new IllegalArgumentException("该组已包含当前组，加入会形成环：" + memberId);
                }
            }
            jdbc.update("INSERT INTO sys_group_member (ID, GROUPID, MEMBERID, MEMBERTYPE) VALUES (?, ?, ?, ?)",
                    UUID.randomUUID().toString(), batch.groupId(), memberId, type);
            added++;
        }
        return new BatchAddResult(added, skipped, listGroupMembers(batch.groupId()));
    }

    private void requireMemberRef(MemberRef ref) {
        if (ref == null || ref.groupId() == null || ref.groupId().isBlank()) {
            throw new IllegalArgumentException("组 ID 不能为空！");
        }
        if (ref.memberId() == null || ref.memberId().isBlank()) {
            throw new IllegalArgumentException("成员 ID 不能为空！");
        }
        if (ref.memberType() == null || ref.memberType().isBlank()) {
            throw new IllegalArgumentException("成员类型不能为空！");
        }
    }

    private void requireGroup(String groupId) {
        Integer n = jdbc.queryForObject("SELECT COUNT(*) FROM sys_group WHERE ID = ?", Integer.class, groupId);
        if (n == null || n == 0) {
            throw new IllegalArgumentException("用户组不存在：" + groupId);
        }
    }

    private void requireMemberExists(String type, String memberId) {
        String table = switch (type) {
            case "U" -> "sys_user";
            case "R" -> "sys_role";
            case "G" -> "sys_group";
            case "D" -> "sys_dept";
            default -> throw new IllegalArgumentException("成员类型只能是 U/R/G/D！");
        };
        Integer n = jdbc.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE ID = ?", Integer.class, memberId);
        if (n == null || n == 0) {
            throw new IllegalArgumentException("成员不存在（" + type + "）：" + memberId);
        }
    }

    private boolean groupContains(String start, String target, int depth) {
        if (depth > 16) {
            return false;
        }
        List<String> children = jdbc.queryForList(
                "SELECT MEMBERID FROM sys_group_member WHERE GROUPID = ? AND MEMBERTYPE = 'G'",
                String.class, start);
        for (String c : children) {
            if (c.equals(target) || groupContains(c, target, depth + 1)) {
                return true;
            }
        }
        return false;
    }

    private static final String SQL_MENU_SELECT =
            "SELECT ID, MENUNAME, PID, TYPE, URL, ICON, SEQ, DESCRIPTION, STATE FROM sys_menu ";

    @Override
    public List<MenuNode> menuTree() {

        return jdbc.query(SQL_MENU_SELECT + "ORDER BY SEQ, ID", this::mapMenu);
    }

    private MenuNode mapMenu(java.sql.ResultSet rs, int rowNum) throws java.sql.SQLException {
        String parent = rs.getString("PID");
        return new MenuNode(
                rs.getString("ID"),
                rs.getString("MENUNAME"),
                parent == null || parent.isBlank() || "-1".equals(parent.trim()) ? "0" : parent,
                rs.getString("TYPE"),
                rs.getString("URL"),
                rs.getString("ICON"),
                rs.getInt("SEQ"),
                rs.getString("DESCRIPTION"),
                "0".equals(rs.getString("STATE")));
    }

    @Override
    public MenuNode getMenu(String menuId) {
        if (menuId == null || menuId.isBlank()) {
            return null;
        }
        List<MenuNode> rows = jdbc.query(SQL_MENU_SELECT + "WHERE ID = ?", this::mapMenu, menuId);
        return rows.isEmpty() ? null : rows.get(0);
    }

    @Override
    @Transactional
    public MenuNode saveMenu(MenuNode in) {
        if (in == null || in.menuName() == null || in.menuName().isBlank()) {
            throw new IllegalArgumentException("菜单名称不能为空！");
        }
        String name = in.menuName().trim();
        assertMenuLength("菜单名称", name, MENU_NAME_MAX);
        assertMenuLength("链接", in.url(), MENU_URL_MAX);
        assertMenuLength("图标", in.icon(), MENU_ICON_MAX);
        assertMenuLength("备注", in.description(), MENU_DESC_MAX);

        boolean isNew = in.menuId() == null || in.menuId().isBlank();
        String id = in.menuId();

        String previousName = null;
        String previousParent = null;
        if (!isNew) {
            List<Map<String, Object>> olds = jdbc.queryForList(
                    "SELECT MENUNAME, PID FROM sys_menu WHERE ID = ?", id);
            if (olds.isEmpty()) {
                throw new IllegalArgumentException("菜单不存在：" + id);
            }
            previousName = asText(olds.get(0).get("MENUNAME"));
            previousParent = asText(olds.get(0).get("PID"));
        }

        String parentId = normalizeMenuParent(in.parentId());
        if (!"-1".equals(parentId)) {
            List<String> parentTypes = jdbc.queryForList(
                    "SELECT TYPE FROM sys_menu WHERE ID = ?", String.class, parentId);
            if (parentTypes.isEmpty()) {
                throw new IllegalArgumentException("上级菜单不存在：" + parentId);
            }

            boolean keepExistingParent = !isNew && parentId.equals(previousParent);
            if ("0".equals(parentTypes.get(0)) && !keepExistingParent) {
                throw new IllegalArgumentException(
                        "上级节点是「按钮/权限点」，不能作为父菜单（已在它下面且不改父级的可以正常保存）");
            }
        }
        if (!isNew) {
            assertNoMenuCycle(id, parentId);
        }

        assertMenuNameUnique(name, parentId, isNew ? null : id);

        String state = in.disabled() ? "0" : "1";
        int seq = in.orderNo() == null ? nextMenuSeq(parentId) : in.orderNo();

        if (isNew) {
            id = UUID.randomUUID().toString();
            jdbc.update("INSERT INTO sys_menu (ID, MENUNAME, PID, TYPE, URL, ICON, STATE, SEQ, DESCRIPTION) "
                      + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    id, name, parentId, in.type(), in.url(), in.icon(), state, seq, in.description());
        } else {
            int n = jdbc.update("UPDATE sys_menu SET MENUNAME = ?, PID = ?, TYPE = ?, URL = ?, ICON = ?, "
                    + "STATE = ?, SEQ = ?, DESCRIPTION = ? WHERE ID = ?",
                    name, parentId, in.type(), in.url(), in.icon(), state, seq, in.description(), id);
            if (n == 0) {
                throw new IllegalArgumentException("菜单不存在：" + id);
            }

            if ("-1".equals(previousParent) && (!name.equals(previousName) || !"-1".equals(parentId))) {
                log.warn("顶级菜单被修改：id={} 「{}」→「{}」，parent {} → {}。"
                                + "顶级 MENUNAME 参与写鉴权模块判定（AuthzRules），需同步核对，否则该模块写接口会 403。",
                        id, previousName, name, previousParent, parentId);
            }
        }
        return getMenu(id);
    }

    private static String asText(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    private static void assertMenuLength(String label, String value, int max) {
        if (value == null) {
            return;
        }
        String trimmed = value.trim();
        if (trimmed.length() > max) {
            throw new IllegalArgumentException(
                    label + "最多 " + max + " 个字符（当前 " + trimmed.length() + " 个）");
        }
    }

    private void assertMenuNameUnique(String name, String parentId, String selfId) {
        String sql = "SELECT COUNT(*) FROM sys_menu WHERE PID = ? AND MENUNAME = ?";
        Integer dup = selfId == null
                ? jdbc.queryForObject(sql, Integer.class, parentId, name)
                : jdbc.queryForObject(sql + " AND ID <> ?", Integer.class, parentId, name, selfId);
        if (dup != null && dup > 0) {
            throw new IllegalArgumentException("同一个上级下已有同名菜单：「" + name + "」");
        }
    }

    @Override
    @Transactional
    public int deleteMenu(String menuId) {
        if (menuId == null || menuId.isBlank()) {
            return 0;
        }
        java.util.LinkedHashSet<String> ids = new java.util.LinkedHashSet<>();
        collectMenuSubtree(menuId, ids, 0);
        if (ids.isEmpty()) {
            return 0;
        }
        String in = placeholders(ids.size());

        jdbc.update("DELETE FROM sys_privs_menu WHERE MENUID IN (" + in + ")", ids.toArray());
        return jdbc.update("DELETE FROM sys_menu WHERE ID IN (" + in + ")", ids.toArray());
    }

    private void collectMenuSubtree(String id, java.util.Set<String> out, int depth) {
        if (depth > 64 || !out.add(id)) {
            return;
        }
        List<String> children = jdbc.queryForList(
                "SELECT ID FROM sys_menu WHERE PID = ?", String.class, id);
        for (String child : children) {
            collectMenuSubtree(child, out, depth + 1);
        }
    }

    private static String normalizeMenuParent(String parentId) {
        if (parentId == null || parentId.isBlank() || "0".equals(parentId.trim())) {
            return "-1";
        }
        return parentId.trim();
    }

    private void assertNoMenuCycle(String menuId, String newParentId) {
        if ("-1".equals(newParentId)) {
            return;
        }
        if (menuId.equals(newParentId)) {
            throw new IllegalArgumentException("上级菜单不能是自己！");
        }
        String cur = newParentId;
        int guard = 0;
        while (cur != null && !"-1".equals(cur) && guard++ < 64) {
            if (cur.equals(menuId)) {
                throw new IllegalArgumentException("上级菜单不能是自己的下级（会形成环）！");
            }
            List<String> p = jdbc.queryForList("SELECT PID FROM sys_menu WHERE ID = ?", String.class, cur);
            cur = p.isEmpty() ? null : p.get(0);
        }
    }

    private int nextMenuSeq(String parentId) {
        Integer s = jdbc.queryForObject(
                "SELECT COALESCE(MAX(SEQ), 0) FROM sys_menu WHERE PID = ?", Integer.class, parentId);
        return (s == null ? 0 : s) + 1;
    }

    @Override
    public List<MenuNode> menusOfUser(String userId) {
        if (userId == null || userId.isBlank()) {
            return List.of();
        }
        List<String> names = jdbc.queryForList("SELECT USERNAME FROM sys_user WHERE ID = ?", String.class, userId);
        if (!names.isEmpty() && "Administrator".equalsIgnoreCase(names.get(0))) {
            return jdbc.query(SQL_MENU_SELECT + "WHERE COALESCE(STATE, '1') <> '0' ORDER BY SEQ, ID", this::mapMenu);
        }
        List<String> groupIds = resolveGroupIds(userId);
        if (groupIds.isEmpty()) {
            return List.of();
        }
        String in = placeholders(groupIds.size());
        return jdbc.query(
                "SELECT DISTINCT m.ID, m.MENUNAME, m.PID, m.TYPE, m.URL, m.ICON, m.SEQ, m.DESCRIPTION, m.STATE "
              + "FROM sys_menu m JOIN sys_privs_menu p ON p.MENUID = m.ID "
              + "WHERE p.TYPE = 'G' AND p.PRIVSID IN (" + in + ") "
              + "AND COALESCE(m.STATE, '1') <> '0' ORDER BY m.SEQ, m.ID",
                this::mapMenu, groupIds.toArray());
    }

    private List<String> resolveGroupIds(String userId) {
        java.util.LinkedHashSet<String> ids = new java.util.LinkedHashSet<>();

        ids.addAll(jdbc.queryForList(
                "SELECT GROUPID FROM sys_group_member WHERE MEMBERTYPE = 'U' AND MEMBERID = ?",
                String.class, userId));

        ids.addAll(jdbc.queryForList(
                "SELECT GROUPID FROM sys_group_member WHERE MEMBERTYPE = 'R' AND MEMBERID IN "
              + "(SELECT ROLEID FROM sys_role_member WHERE USERID = ?)", String.class, userId));

        List<String> deptIds = jdbc.queryForList(
                "SELECT DISTINCT p.DEPTID FROM sys_user_post up JOIN sys_post p ON p.ID = up.POSTID "
              + "WHERE up.USERID = ? AND p.DEPTID IS NOT NULL AND p.DEPTID <> ''", String.class, userId);
        if (!deptIds.isEmpty()) {
            ids.addAll(jdbc.queryForList(
                    "SELECT GROUPID FROM sys_group_member WHERE MEMBERTYPE = 'D' AND MEMBERID IN ("
                  + placeholders(deptIds.size()) + ")", String.class, deptIds.toArray()));
        }

        if (ids.isEmpty()) {
            return new ArrayList<>();
        }
        boolean changed = true;
        int guard = 0;
        while (changed && guard++ < 16) {
            changed = false;
            for (String parent : jdbc.queryForList(
                    "SELECT GROUPID FROM sys_group_member WHERE MEMBERTYPE = 'G' AND MEMBERID IN ("
                  + placeholders(ids.size()) + ")", String.class, ids.toArray())) {
                if (ids.add(parent)) {
                    changed = true;
                }
            }
        }
        return new ArrayList<>(ids);
    }

    private static String placeholders(int n) {
        return String.join(",", java.util.Collections.nCopies(n, "?"));
    }

    @Override
    public List<String> menusOfGroup(String groupId) {
        if (groupId == null || groupId.isBlank()) {
            return List.of();
        }
        return jdbc.queryForList(
                "SELECT MENUID FROM sys_privs_menu WHERE PRIVSID = ? AND TYPE = 'G'", String.class, groupId);
    }

    @Override
    @Transactional
    public int saveGroupMenus(MenuGrant in) {
        if (in == null || in.groupId() == null || in.groupId().isBlank()) {
            throw new IllegalArgumentException("组 ID 不能为空！");
        }
        requireGroup(in.groupId());
        java.util.LinkedHashSet<String> ids = new java.util.LinkedHashSet<>();
        if (in.menuIds() != null) {
            for (String m : in.menuIds()) {
                if (m != null && !m.isBlank()) {
                    ids.add(m.trim());
                }
            }
        }

        for (String menuId : ids) {
            Integer n = jdbc.queryForObject("SELECT COUNT(*) FROM sys_menu WHERE ID = ?", Integer.class, menuId);
            if (n == null || n == 0) {
                throw new IllegalArgumentException("菜单不存在：" + menuId);
            }
        }

        java.util.LinkedHashSet<String> complete = new java.util.LinkedHashSet<>(ids);
        for (String menuId : ids) {
            String pid = jdbc.queryForObject("SELECT PID FROM sys_menu WHERE ID = ?",
                    String.class, menuId);
            java.util.Set<String> seen = new java.util.HashSet<>();
            while (pid != null && !pid.isBlank() && !"0".equals(pid) && !"-1".equals(pid)
                    && !complete.contains(pid) && seen.add(pid)) {
                String state = jdbc.queryForObject("SELECT STATE FROM sys_menu WHERE ID = ?",
                        String.class, pid);
                if ("0".equals(state)) {
                    break;
                }
                complete.add(pid);
                pid = jdbc.queryForObject("SELECT PID FROM sys_menu WHERE ID = ?",
                        String.class, pid);
            }
        }
        jdbc.update("DELETE FROM sys_privs_menu WHERE PRIVSID = ? AND TYPE = 'G'", in.groupId());
        if (complete.isEmpty()) {
            return 0;
        }
        List<Object[]> args = new ArrayList<>(complete.size());
        for (String menuId : complete) {
            args.add(new Object[] { UUID.randomUUID().toString(), in.groupId(), menuId });
        }
        jdbc.batchUpdate("INSERT INTO sys_privs_menu (ID, PRIVSID, MENUID, TYPE) VALUES (?, ?, ?, 'G')", args);
        return complete.size();
    }

    @Override
    @Transactional
    public PostNode savePost(PostNode in) {
        if (in == null || in.postName() == null || in.postName().isBlank()) {
            throw new IllegalArgumentException("岗位名称不能为空！");
        }
        if (in.deptId() == null || in.deptId().isBlank()) {
            throw new IllegalArgumentException("岗位必须归属部门！");
        }
        Integer dept = jdbc.queryForObject("SELECT COUNT(*) FROM sys_dept WHERE ID = ?",
                Integer.class, in.deptId());
        if (dept == null || dept == 0) {
            throw new IllegalArgumentException("部门不存在：" + in.deptId());
        }
        String name = in.postName().trim();
        String state = in.disabled() ? "0" : "1";
        boolean isNew = in.postId() == null || in.postId().isBlank();
        String id = in.postId();
        int level = 1;
        if (in.parentPostId() != null && !in.parentPostId().isBlank()) {
            List<Integer> lv = jdbc.queryForList("SELECT POSTLEVEL FROM sys_post WHERE ID = ?",
                    Integer.class, in.parentPostId());
            if (lv.isEmpty()) {
                throw new IllegalArgumentException("上级岗位不存在：" + in.parentPostId());
            }
            level = (lv.get(0) == null ? 0 : lv.get(0)) + 1;
        }
        int seq = in.orderNo() == null ? nextPostSeq(in.deptId()) : in.orderNo();

        if (isNew) {
            id = UUID.randomUUID().toString();
            jdbc.update("INSERT INTO sys_post (ID, POSTNAME, DEPTID, PPOSTID, POSTLEVEL, SEQ, STATE) "
                      + "VALUES (?, ?, ?, ?, ?, ?, ?)",
                    id, name, in.deptId(), in.parentPostId(), level, seq, state);
        } else {
            int n = jdbc.update("UPDATE sys_post SET POSTNAME = ?, DEPTID = ?, PPOSTID = ?, POSTLEVEL = ?, "
                    + "SEQ = ?, STATE = ? WHERE ID = ?",
                    name, in.deptId(), in.parentPostId(), level, seq, state, id);
            if (n == 0) {
                throw new IllegalArgumentException("岗位不存在：" + id);
            }
        }
        return jdbc.query("SELECT ID, POSTNAME, DEPTID, PPOSTID, SEQ, STATE FROM sys_post WHERE ID = ?",
                this::mapPost, id).get(0);
    }

    private int nextPostSeq(String deptId) {
        Integer s = jdbc.queryForObject("SELECT COALESCE(MAX(SEQ), 0) FROM sys_post WHERE DEPTID = ?",
                Integer.class, deptId);
        return (s == null ? 0 : s) + 1;
    }

    @Override
    public boolean disablePost(String postId) {
        Integer bound = jdbc.queryForObject("SELECT COUNT(*) FROM sys_user_post WHERE POSTID = ?",
                Integer.class, postId);
        if (bound != null && bound > 0) {
            throw new IllegalArgumentException("该岗位下还有 " + bound + " 名人员，请先调整人员岗位！");
        }
        return jdbc.update("UPDATE sys_post SET STATE = '0' WHERE ID = ?", postId) > 0;
    }

    @Override
    public Page listUsers(int page, int pageSize, String keyword, String userName,
                          String realName, String sex) {
        List<String> conditions = new ArrayList<>();
        List<Object> args = new ArrayList<>();
        if (keyword != null && !keyword.isBlank()) {
            conditions.add("(u.USERNAME LIKE ? OR u.REALNAME LIKE ?)");
            String like = "%" + keyword.trim() + "%";
            args.add(like);
            args.add(like);
        }
        if (userName != null && !userName.isBlank()) {
            conditions.add("u.USERNAME LIKE ?");
            args.add("%" + userName.trim() + "%");
        }
        if (realName != null && !realName.isBlank()) {
            conditions.add("u.REALNAME LIKE ?");
            args.add("%" + realName.trim() + "%");
        }
        if (sex != null && !sex.isBlank()) {
            conditions.add("u.SEX = ?");
            args.add(sex.trim());
        }
        String whereSql =
                conditions.isEmpty() ? "" : "WHERE " + String.join(" AND ", conditions) + " ";

        Long total = jdbc.queryForObject(
                "SELECT COUNT(*) FROM sys_user u " + whereSql, Long.class, args.toArray());

        int from = Math.max(0, (page - 1) * pageSize);
        args.add(pageSize);
        args.add(from);
        List<UserDTO> rows = jdbc.query(
                SQL_USER_SELECT + whereSql + "ORDER BY u.USERNAME LIMIT ? OFFSET ?",
                this::mapUser, args.toArray());

        return new Page(total == null ? 0 : total, rows);
    }

    private UserDTO mapUser(java.sql.ResultSet rs, int rowNum) throws java.sql.SQLException {
        return new UserDTO(
                rs.getString("USERID"),
                rs.getString("USERNAME"),
                rs.getString("REALNAME"),
                rs.getString("PHONE"),
                rs.getString("MOBILE"),
                rs.getString("EMAIL"),
                rs.getString("SEX"),
                rs.getString("DEPTID"),
                "0".equals(rs.getString("STATUS")));
    }

    @Override
    @Transactional
    public UserDTO saveUser(UserDTO in) {
        if (in == null || in.username() == null || in.username().isBlank()) {
            throw new IllegalArgumentException("用户名不能为空！");
        }
        String username = in.username().trim();
        boolean isNew = in.userId() == null || in.userId().isBlank();

        Integer dup = isNew
                ? jdbc.queryForObject("SELECT COUNT(*) FROM sys_user WHERE USERNAME = ?", Integer.class, username)
                : jdbc.queryForObject("SELECT COUNT(*) FROM sys_user WHERE USERNAME = ? AND ID <> ?",
                        Integer.class, username, in.userId());
        if (dup != null && dup > 0) {
            throw new IllegalArgumentException("用户名已存在：" + username);
        }

        String id = in.userId();
        String status = in.disabled() ? "0" : "1";
        if (isNew) {
            id = UUID.randomUUID().toString();
            Integer maxSeq = jdbc.queryForObject("SELECT COALESCE(MAX(SEQ), 0) FROM sys_user", Integer.class);

            jdbc.update("INSERT INTO sys_user (ID, USERNAME, REALNAME, PASSWORD, PWD_UPDATED_AT, PHONE, MOBILE, EMAIL, SEX, STATUS, SEQ) "
                    + "VALUES (?, ?, ?, ?, NOW(), ?, ?, ?, ?, ?, ?)",
                    id, username, in.realName(), com.l3water.security.pwd.PasswordHasher.hash(username),
                    in.phone(), in.mobile(), in.email(), in.sex(),
                    status, (maxSeq == null ? 0 : maxSeq) + 1);
        } else {
            int n = jdbc.update("UPDATE sys_user SET USERNAME = ?, REALNAME = ?, PHONE = ?, MOBILE = ?, "
                    + "EMAIL = ?, SEX = ?, STATUS = ? WHERE ID = ?",
                    username, in.realName(), in.phone(), in.mobile(), in.email(), in.sex(), status, id);
            if (n == 0) {
                throw new IllegalArgumentException("用户不存在：" + id);
            }
        }

        bindDept(id, in.deptId());
        return findUser(id);
    }

    private void bindDept(String userId, String deptId) {
        if (deptId == null || deptId.isBlank()) {
            return;
        }
        List<String> postIds = jdbc.queryForList(
                "SELECT ID FROM sys_post WHERE DEPTID = ? AND STATE = '1' ORDER BY SEQ, ID LIMIT 1",
                String.class, deptId);
        if (postIds.isEmpty()) {
            throw new IllegalArgumentException("该部门下没有启用岗位，无法设置部门：" + deptId);
        }
        String postId = postIds.get(0);
        List<String> current = jdbc.queryForList(
                "SELECT POSTID FROM sys_user_post WHERE USERID = ?", String.class, userId);
        if (current.size() == 1 && postId.equals(current.get(0))) {
            return;
        }
        jdbc.update("DELETE FROM sys_user_post WHERE USERID = ?", userId);
        jdbc.update("INSERT INTO sys_user_post (ID, USERID, POSTID) VALUES (?, ?, ?)",
                UUID.randomUUID().toString(), userId, postId);
    }

    private UserDTO findUser(String userId) {
        List<UserDTO> rows = jdbc.query(SQL_USER_SELECT + "WHERE u.ID = ?", this::mapUser, userId);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("用户不存在：" + userId);
        }
        return rows.get(0);
    }

    @Override
    public boolean disableUser(String userId) {
        return jdbc.update("UPDATE sys_user SET STATUS = '0' WHERE ID = ?", userId) > 0;
    }

    @Override
    public boolean enableUser(String userId) {
        return jdbc.update("UPDATE sys_user SET STATUS = '1' WHERE ID = ?", userId) > 0;
    }

    @Override
    @Transactional
    public boolean deleteUser(String userId) {

        jdbc.update("DELETE FROM sys_user_post WHERE USERID = ?", userId);
        return jdbc.update("DELETE FROM sys_user WHERE ID = ?", userId) > 0;
    }

    @Override
    @Transactional
    public boolean resetPwd(String userId, String newPassword) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT USERNAME FROM sys_user WHERE ID = ?", userId);
        if (rows.isEmpty()) {
            return false;
        }
        String username = rows.get(0).get("USERNAME") == null
                ? "" : String.valueOf(rows.get(0).get("USERNAME"));

        com.l3water.security.pwd.PasswordHasher.validate(newPassword, passwordMinLength, username);
        int n = jdbc.update("UPDATE sys_user SET PASSWORD = ?, PWD_UPDATED_AT = NOW() WHERE ID = ?",
                com.l3water.security.pwd.PasswordHasher.hash(newPassword), userId);
        if (n == 0) {
            return false;
        }

        jdbc.update("DELETE FROM sys_login_attempt WHERE USERNAME = ?", username);
        return true;
    }

    @Override
    public boolean unlockUser(String username) {
        if (username == null || username.isBlank()) {
            return false;
        }
        return jdbc.update("DELETE FROM sys_login_attempt WHERE USERNAME = ?", username.trim()) > 0;
    }

    @Override
    public List<RoleNode> roleTree() {
        List<RoleNode> groups = jdbc.query(
                "SELECT ID, GROUPNAME FROM sys_group WHERE STATE = '1' ORDER BY GROUPNAME",
                (rs, i) -> new RoleNode(rs.getString("ID"), rs.getString("GROUPNAME"), new ArrayList<>()));
        if (groups.isEmpty()) {
            return groups;
        }

        Map<String, List<String>> perms = new HashMap<>();

        jdbc.query("SELECT pm.PRIVSID, m.MENUNAME FROM sys_privs_menu pm "
                 + "JOIN sys_menu m ON m.ID = pm.MENUID "
                 + "WHERE pm.TYPE = 'G' ORDER BY m.SEQ",
                rs -> {
                    perms.computeIfAbsent(rs.getString("PRIVSID"), k -> new ArrayList<>())
                         .add(rs.getString("MENUNAME"));
                });

        List<RoleNode> out = new ArrayList<>(groups.size());
        for (RoleNode g : groups) {
            out.add(new RoleNode(g.roleId(), g.roleName(),
                    perms.getOrDefault(g.roleId(), new ArrayList<>())));
        }
        return out;
    }

    @Override
    public List<RoleInfo> roleList() {
        return jdbc.query(
                "SELECT ID, ROLENAME, ALIAS, DESCRIPTION, STATE, SEQ FROM sys_role ORDER BY SEQ, ROLENAME",
                (rs, i) -> new RoleInfo(rs.getString("ID"), rs.getString("ROLENAME"),
                        rs.getString("ALIAS"), rs.getString("DESCRIPTION"),
                        rs.getString("STATE"), rs.getObject("SEQ") == null ? null : rs.getInt("SEQ")));
    }

    @Override
    public UserProfile profileOf(String userId, String userName) {
        List<UserProfile> rows = jdbc.query(
                "SELECT REALNAME, PHONE FROM sys_user WHERE ID = ?",
                (rs, i) -> new UserProfile(userId, rs.getString("REALNAME"), rs.getString("PHONE"), null),
                userId);
        if (rows.isEmpty()) {
            return new UserProfile(userId, userName == null ? userId : userName, null, null);
        }
        return rows.get(0);
    }

    @Override
    public UserProfile updateProfile(String userId, UserProfile in) {
        UserProfile cur = profileOf(userId, null);
        String realName = in.realName() == null || in.realName().isBlank() ? cur.realName() : in.realName();
        String phone = in.phone() == null || in.phone().isBlank() ? cur.phone() : in.phone();
        int n = jdbc.update("UPDATE sys_user SET REALNAME = ?, PHONE = ? WHERE ID = ?", realName, phone, userId);
        if (n == 0) {
            throw new IllegalArgumentException("用户不存在：" + userId);
        }

        return new UserProfile(userId, realName, phone, in.avatarUrl());
    }

    public String impl() {
        return "jdbc";
    }
}
