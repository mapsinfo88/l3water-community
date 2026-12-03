package com.l3water.system.nbs;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Component;

@Component
public class InMemoryNbsStore implements NbsStore {

    private final List<DeptNode> depts = new ArrayList<>();
    private final Map<String, DeptDTO> deptDetails = new LinkedHashMap<>();
    private final List<PostNode> posts = new ArrayList<>();
    private final List<GroupNode> groups = new ArrayList<>();
    private final Map<String, List<GroupMember>> groupMembers = new LinkedHashMap<>();
    private final Map<String, UserDTO> users = new LinkedHashMap<>();
    private final List<RoleNode> roles = new ArrayList<>();
    private final Map<String, UserProfile> profiles = new LinkedHashMap<>();
    private final Set<String> pendingPwdReset = new HashSet<>();
    private final List<MenuNode> menus = new ArrayList<>();
    private final Map<String, Set<String>> groupMenuIds = new LinkedHashMap<>();
    private long userSeq = 100;

    public InMemoryNbsStore() {

        depts.add(new DeptNode("d1", "供水一所", "0", 1, false));
        depts.add(new DeptNode("d2", "供水二所", "0", 2, false));
        depts.add(new DeptNode("d11", "抢修班", "d1", 1, false));

        users.put("l3water-ci-test-user",
                new UserDTO("l3water-ci-test-user", "l3water_ci", "l3water_ci", null, null, null, null, "d1", false));
        users.put("u2", new UserDTO("u2", "zhangsan", "张三", "010-88888888", "13800000000", "zhangsan@example.invalid", "男", "d1", false));
        users.put("u3", new UserDTO("u3", "lisi", "李四", null, null, null, "女", "d2", true));
        profiles.put("l3water-ci-test-user",
                new UserProfile("l3water-ci-test-user", "l3water_ci", null, ""));

        roles.add(new RoleNode("r1", "系统管理员", List.of("system:alarmSetting", "system:user", "system:role")));
        roles.add(new RoleNode("r2", "只读用户", List.of("system:alarmSetting")));

        deptDetails.put("d1", new DeptDTO("d1", "gs1", "供水一所", "0", 1, null, null, null, "供水一所", 1, false));
        deptDetails.put("d2", new DeptDTO("d2", "gs2", "供水二所", "0", 2, null, null, null, "供水二所", 1, false));
        deptDetails.put("d11", new DeptDTO("d11", "gs1-qxb", "抢修班", "d1", 1, null, null, null, "抢修班", 2, false));
        posts.add(new PostNode("p1", "所长", "d1", null, 1, false));
        posts.add(new PostNode("p2", "抢修班长", "d11", null, 1, false));
        posts.add(new PostNode("p3", "所长", "d2", null, 2, false));
        groups.add(new GroupNode("g1", "正式用户", "0", "Group_User", 1, false, 2, 2));
        groups.add(new GroupNode("g2", "抢修2班", "qiangxiuban", null, 2, false, 1, 0));
        groupMembers.put("g1", List.of(
                new GroupMember("l3water-ci-test-user", "l3water_ci", "U", "所长", "供水一所"),
                new GroupMember("u2", "张三", "U", "抢修班长", "抢修班")));
        groupMembers.put("g2", List.of(new GroupMember("u2", "张三", "U", "抢修班长", "抢修班")));

        menus.add(new MenuNode("m1", "组织管理", "0", "0", null, null, 1, null, false));
        menus.add(new MenuNode("m11", "部门管理", "m1", "0", "/system/dept", null, 1, null, false));
        menus.add(new MenuNode("m12", "人员管理", "m1", "0", "/system/user", null, 2, null, false));
        menus.add(new MenuNode("m13", "权限管理", "m1", "0", "/system/grant", null, 3, null, false));
        menus.add(new MenuNode("m2", "报警设置", "0", "0", "/alarmSetting", null, 2, null, false));
        menus.add(new MenuNode("m3", "管网管理", "0", "0", "/gis", null, 3, null, false));
        groupMenuIds.put("g1", new java.util.LinkedHashSet<>(List.of("m1", "m11", "m12", "m2")));
        groupMenuIds.put("g2", new java.util.LinkedHashSet<>(List.of("m3")));
    }

    @Override
    public synchronized DeptDTO getDept(String deptId) {
        return deptDetails.get(deptId);
    }

    @Override
    public synchronized DeptDTO saveDept(DeptDTO in) {
        if (in == null || in.name() == null || in.name().isBlank()) {
            throw new IllegalArgumentException("部门名称不能为空！");
        }
        String id = in.id();
        boolean isNew = id == null || id.isBlank();
        String parentId = in.parentId() == null || in.parentId().isBlank() ? "0" : in.parentId();
        if (!isNew && id.equals(parentId)) {
            throw new IllegalArgumentException("上级部门不能是自己！");
        }
        if (isNew) {
            id = "d" + (++userSeq);
        } else if (!deptDetails.containsKey(id)) {
            throw new IllegalArgumentException("部门不存在：" + id);
        }
        Integer level = "0".equals(parentId) ? 1
                : (deptDetails.get(parentId) != null && deptDetails.get(parentId).deptLevel() != null
                    ? deptDetails.get(parentId).deptLevel() + 1 : 1);
        DeptDTO saved = new DeptDTO(id, in.code(), in.name().trim(), parentId,
                in.orderNo() == null ? 1 : in.orderNo(), in.description(), in.deptType(),
                in.districtId(), in.abbreviation(), level, in.disabled());
        deptDetails.put(id, saved);
        depts.removeIf(d -> d.id().equals(saved.id()));
        depts.add(new DeptNode(saved.id(), saved.name(), parentId, saved.orderNo(), saved.disabled()));
        return saved;
    }

    @Override
    public synchronized boolean disableDept(String deptId) {
        if (!deptDetails.containsKey(deptId)) {
            return false;
        }
        boolean hasChild = depts.stream().anyMatch(d -> deptId.equals(d.parentId()) && !d.disabled());
        if (hasChild) {
            throw new IllegalArgumentException("该部门下有启用的下级部门，请先停用下级！");
        }
        DeptDTO cur = deptDetails.get(deptId);
        deptDetails.put(deptId, new DeptDTO(cur.id(), cur.code(), cur.name(), cur.parentId(),
                cur.orderNo(), cur.description(), cur.deptType(), cur.districtId(),
                cur.abbreviation(), cur.deptLevel(), true));
        depts.replaceAll(d -> d.id().equals(deptId)
                ? new DeptNode(d.id(), d.name(), d.parentId(), d.orderNo(), true) : d);
        return true;
    }

    @Override
    public synchronized boolean deleteDept(String deptId) {
        if (!deptDetails.containsKey(deptId)) {
            return false;
        }
        boolean hasChild = depts.stream().anyMatch(d -> deptId.equals(d.parentId()));
        if (hasChild) {
            throw new IllegalArgumentException("该部门下有子部门，请先删除子部门！");
        }
        boolean hasPost = posts.stream().anyMatch(p -> deptId.equals(p.deptId()));
        if (hasPost) {
            throw new IllegalArgumentException("该部门下还有岗位，请先删除或调整岗位！");
        }
        deptDetails.remove(deptId);
        depts.removeIf(d -> deptId.equals(d.id()));
        return true;
    }

    @Override
    public synchronized List<PostNode> listPosts(String deptId) {
        if (deptId == null || deptId.isBlank()) {
            return new ArrayList<>(posts);
        }
        return posts.stream().filter(p -> deptId.equals(p.deptId())).collect(java.util.stream.Collectors.toList());
    }

    @Override
    public synchronized List<GroupNode> listGroups(String keyword, String groupType) {
        String k = keyword == null || keyword.isBlank() ? null : keyword.toLowerCase();
        String type = groupType == null || groupType.isBlank() ? null : groupType.trim();
        return groups.stream()
                .filter(g -> k == null || (g.groupName() != null && g.groupName().toLowerCase().contains(k)))
                .filter(g -> type == null || type.equals(g.groupType()))
                .collect(java.util.stream.Collectors.toList());
    }

    @Override
    public synchronized List<GroupMember> listGroupMembers(String groupId) {
        return new ArrayList<>(groupMembers.getOrDefault(groupId, List.of()));
    }

    @Override
    public synchronized GroupDTO getGroup(String groupId) {
        return groups.stream().filter(g -> g.groupId().equals(groupId)).findFirst()
                .map(g -> new GroupDTO(g.groupId(), g.groupName(), g.groupType(), g.alias(), null,
                        g.orderNo(), g.disabled(), g.memberCount(), g.menuCount()))
                .orElse(null);
    }

    @Override
    public synchronized GroupDTO saveGroup(GroupDTO in) {
        if (in == null || in.groupName() == null || in.groupName().isBlank()) {
            throw new IllegalArgumentException("组名称不能为空！");
        }
        String id = in.groupId();
        boolean isNew = id == null || id.isBlank();
        if (isNew) {
            id = "g" + (++userSeq);
        } else if (getGroup(id) == null) {
            throw new IllegalArgumentException("用户组不存在：" + id);
        }
        final String gid = id;
        groups.removeIf(g -> g.groupId().equals(gid));
        groups.add(new GroupNode(gid, in.groupName().trim(), in.groupType(), in.alias(),
                in.orderNo() == null ? 1 : in.orderNo(), in.disabled(),
                groupMembers.getOrDefault(gid, List.of()).size(),
                groupMenuIds.getOrDefault(gid, Set.of()).size()));
        return getGroup(gid);
    }

    @Override
    public synchronized boolean disableGroup(String groupId) {
        for (int i = 0; i < groups.size(); i++) {
            GroupNode g = groups.get(i);
            if (g.groupId().equals(groupId)) {
                groups.set(i, new GroupNode(g.groupId(), g.groupName(), g.groupType(), g.alias(),
                        g.orderNo(), true, g.memberCount(), g.menuCount()));
                return true;
            }
        }
        return false;
    }

    @Override
    public synchronized boolean enableGroup(String groupId) {
        for (int i = 0; i < groups.size(); i++) {
            GroupNode g = groups.get(i);
            if (g.groupId().equals(groupId)) {
                groups.set(i, new GroupNode(g.groupId(), g.groupName(), g.groupType(), g.alias(),
                        g.orderNo(), false, g.memberCount(), g.menuCount()));
                return true;
            }
        }
        return false;
    }

    @Override
    public synchronized int deleteGroups(List<String> groupIds) {
        int deleted = 0;
        for (String raw : groupIds) {
            String id = raw == null ? "" : raw.trim();
            if (id.isEmpty()) {
                continue;
            }
            boolean hit = groups.removeIf(g -> g.groupId().equals(id));
            groupMembers.remove(id);
            groupMenuIds.remove(id);

            groupMembers.values().forEach(list ->
                    list.removeIf(m -> "G".equals(m.memberType()) && id.equals(m.memberId())));
            if (hit) {
                deleted++;
            }
        }
        return deleted;
    }

    @Override
    public synchronized List<GroupMember> addGroupMember(MemberRef ref) {
        if (ref == null || ref.groupId() == null || ref.memberId() == null
                || ref.memberType() == null || ref.memberType().isBlank()) {
            throw new IllegalArgumentException("组 ID、成员 ID、成员类型都不能为空！");
        }
        if (getGroup(ref.groupId()) == null) {
            throw new IllegalArgumentException("用户组不存在：" + ref.groupId());
        }
        String type = ref.memberType().trim().toUpperCase();
        if (!List.of("U", "R", "G", "D").contains(type)) {
            throw new IllegalArgumentException("成员类型只能是 U(人)/R(角色)/G(组)/D(部门)！");
        }
        if ("G".equals(type) && ref.memberId().equals(ref.groupId())) {
            throw new IllegalArgumentException("不能把组加入它自己！");
        }
        List<GroupMember> cur = new ArrayList<>(groupMembers.getOrDefault(ref.groupId(), List.of()));
        if (cur.stream().anyMatch(m -> m.memberId().equals(ref.memberId()) && m.memberType().equals(type))) {
            throw new IllegalArgumentException("该成员已在组内！");
        }
        cur.add(new GroupMember(ref.memberId(), ref.memberId(), type, null, null));
        groupMembers.put(ref.groupId(), cur);
        refreshGroupCounts();
        return new ArrayList<>(cur);
    }

    @Override
    public synchronized List<GroupMember> removeGroupMember(MemberRef ref) {
        if (ref == null || ref.groupId() == null || ref.memberId() == null || ref.memberType() == null) {
            throw new IllegalArgumentException("组 ID、成员 ID、成员类型都不能为空！");
        }
        String type = ref.memberType().trim().toUpperCase();
        List<GroupMember> cur = new ArrayList<>(groupMembers.getOrDefault(ref.groupId(), List.of()));
        boolean removed = cur.removeIf(m -> m.memberId().equals(ref.memberId()) && m.memberType().equals(type));
        if (!removed) {
            throw new IllegalArgumentException("该成员不在组内！");
        }
        groupMembers.put(ref.groupId(), cur);
        refreshGroupCounts();
        return cur;
    }

    @Override
    public synchronized GroupUserPage listGroupUsers(String groupId, String userName, String realName,
                                                     String sex, int page, int pageSize) {
        if (groupId == null || groupId.isBlank()) {
            throw new IllegalArgumentException("组 ID 不能为空！");
        }
        List<GroupUser> all = new ArrayList<>();
        for (GroupMember m : groupMembers.getOrDefault(groupId, List.of())) {
            if (!"U".equals(m.memberType())) {
                continue;
            }
            UserDTO u = users.get(m.memberId());
            if (u == null) {
                continue;
            }
            all.add(new GroupUser(u.userId(), u.username(), u.realName(), u.email(), u.mobile(),
                    u.phone(), u.sex(), u.disabled()));
        }
        if (userName != null && !userName.isBlank()) {
            String k = userName.toLowerCase();
            all.removeIf(u -> !contains(u.username(), k));
        }
        if (realName != null && !realName.isBlank()) {
            String k = realName.toLowerCase();
            all.removeIf(u -> !contains(u.realName(), k));
        }
        if (sex != null && !sex.isBlank()) {
            all.removeIf(u -> u.sex() == null || !sex.trim().equals(u.sex()));
        }
        all.sort(Comparator.comparing(u -> u.username() == null ? "" : u.username()));
        long total = all.size();
        int size = pageSize <= 0 ? 10 : Math.min(pageSize, 200);
        int from = Math.max(0, (page - 1) * size);
        List<GroupUser> pageRows =
                from >= all.size() ? List.of() : all.subList(from, Math.min(from + size, all.size()));
        return new GroupUserPage(total, new ArrayList<>(pageRows));
    }

    @Override
    public synchronized BatchAddResult addGroupMembersBatch(MemberBatch batch) {
        if (batch == null || batch.groupId() == null || batch.groupId().isBlank()) {
            throw new IllegalArgumentException("组 ID 不能为空！");
        }
        if (batch.memberType() == null || batch.memberType().isBlank()) {
            throw new IllegalArgumentException("成员类型不能为空！");
        }
        if (getGroup(batch.groupId()) == null) {
            throw new IllegalArgumentException("用户组不存在：" + batch.groupId());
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
        if ("G".equals(type) && ids.contains(batch.groupId())) {
            throw new IllegalArgumentException("不能把组加入它自己！");
        }
        List<GroupMember> cur = new ArrayList<>(groupMembers.getOrDefault(batch.groupId(), List.of()));
        int added = 0;
        int skipped = 0;
        for (String memberId : ids) {
            if (cur.stream().anyMatch(m -> m.memberId().equals(memberId) && m.memberType().equals(type))) {
                skipped++;
                continue;
            }
            cur.add(new GroupMember(memberId, memberId, type, null, null));
            added++;
        }
        groupMembers.put(batch.groupId(), cur);
        refreshGroupCounts();
        return new BatchAddResult(added, skipped, new ArrayList<>(cur));
    }

    @Override
    public synchronized List<MenuNode> menuTree() {
        return new ArrayList<>(menus);
    }

    @Override
    public synchronized MenuNode getMenu(String menuId) {
        return menus.stream().filter(m -> m.menuId().equals(menuId)).findFirst().orElse(null);
    }

    @Override
    public synchronized MenuNode saveMenu(MenuNode in) {
        if (in == null || in.menuName() == null || in.menuName().isBlank()) {
            throw new IllegalArgumentException("菜单名称不能为空！");
        }
        String id = in.menuId();
        boolean isNew = id == null || id.isBlank();
        String parentId = in.parentId() == null || in.parentId().isBlank() ? "0" : in.parentId();
        if (!"0".equals(parentId) && menus.stream().noneMatch(m -> m.menuId().equals(parentId))) {
            throw new IllegalArgumentException("上级菜单不存在：" + parentId);
        }

        String currentParent = isNew ? null
                : menus.stream().filter(m -> m.menuId().equals(in.menuId()))
                       .map(MenuNode::parentId).findFirst().orElse(null);
        if (!"0".equals(parentId) && !parentId.equals(currentParent)) {
            menus.stream()
                    .filter(m -> m.menuId().equals(parentId))
                    .findFirst()
                    .filter(m -> "0".equals(m.type()))
                    .ifPresent(m -> {
                        throw new IllegalArgumentException(
                                "上级节点是「按钮/权限点」，不能作为父菜单（已在它下面且不改父级的可以正常保存）");
                    });
        }

        String name = in.menuName().trim();
        boolean dup = menus.stream().anyMatch(m -> parentId.equals(m.parentId())
                && name.equals(m.menuName())
                && !m.menuId().equals(in.menuId()));
        if (dup) {
            throw new IllegalArgumentException("同一个上级下已有同名菜单：「" + name + "」");
        }
        if (name.length() > 200) {
            throw new IllegalArgumentException("菜单名称最多 200 个字符（当前 " + name.length() + " 个）");
        }
        if (!isNew && !"0".equals(parentId)) {
            Set<String> subtree = new java.util.LinkedHashSet<>();
            collectMenuSubtree(id, subtree);
            if (subtree.contains(parentId)) {
                throw new IllegalArgumentException("上级菜单不能是自己的下级（会形成环）！");
            }
        }
        if (isNew) {
            id = "m" + (++userSeq);
        } else if (menus.stream().noneMatch(m -> m.menuId().equals(in.menuId()))) {
            throw new IllegalArgumentException("菜单不存在：" + id);
        }
        final String mid = id;
        MenuNode saved = new MenuNode(mid, in.menuName().trim(), parentId, in.type(), in.url(), in.icon(),
                in.orderNo() == null ? 1 : in.orderNo(), in.description(), in.disabled());
        menus.removeIf(m -> m.menuId().equals(mid));
        menus.add(saved);
        return saved;
    }

    @Override
    public synchronized int deleteMenu(String menuId) {
        Set<String> ids = new java.util.LinkedHashSet<>();
        collectMenuSubtree(menuId, ids);
        menus.removeIf(m -> ids.contains(m.menuId()));
        for (Set<String> granted : groupMenuIds.values()) {
            granted.removeAll(ids);
        }
        return ids.size();
    }

    private void collectMenuSubtree(String id, Set<String> out) {
        if (!out.add(id)) {
            return;
        }
        for (MenuNode m : menus) {
            if (id.equals(m.parentId())) {
                collectMenuSubtree(m.menuId(), out);
            }
        }
    }

    @Override
    public synchronized List<MenuNode> menusOfUser(String userId) {

        Set<String> ids = new java.util.LinkedHashSet<>();
        for (Map.Entry<String, List<GroupMember>> e : groupMembers.entrySet()) {
            for (GroupMember m : e.getValue()) {
                if ("U".equals(m.memberType()) && userId != null && userId.equals(m.memberId())) {
                    ids.addAll(groupMenuIds.getOrDefault(e.getKey(), Set.of()));
                }
            }
        }
        return menus.stream()
                .filter(mn -> ids.contains(mn.menuId()) && !mn.disabled())
                .collect(java.util.stream.Collectors.toList());
    }

    @Override
    public synchronized List<String> menusOfGroup(String groupId) {
        return new ArrayList<>(groupMenuIds.getOrDefault(groupId, Set.of()));
    }

    @Override
    public synchronized int saveGroupMenus(MenuGrant in) {
        if (in == null || in.groupId() == null || in.groupId().isBlank()) {
            throw new IllegalArgumentException("组 ID 不能为空！");
        }
        if (getGroup(in.groupId()) == null) {
            throw new IllegalArgumentException("用户组不存在：" + in.groupId());
        }
        Set<String> ids = new java.util.LinkedHashSet<>();
        if (in.menuIds() != null) {
            for (String m : in.menuIds()) {
                if (m != null && !m.isBlank()) {
                    ids.add(m.trim());
                }
            }
        }
        for (String mid : ids) {
            if (menus.stream().noneMatch(mn -> mn.menuId().equals(mid))) {
                throw new IllegalArgumentException("菜单不存在：" + mid);
            }
        }
        groupMenuIds.put(in.groupId(), ids);
        refreshGroupCounts();
        return ids.size();
    }

    @Override
    public synchronized PostNode savePost(PostNode in) {
        if (in == null || in.postName() == null || in.postName().isBlank()) {
            throw new IllegalArgumentException("岗位名称不能为空！");
        }
        if (in.deptId() == null || in.deptId().isBlank()) {
            throw new IllegalArgumentException("岗位必须归属部门！");
        }
        String id = in.postId();
        boolean isNew = id == null || id.isBlank();
        if (isNew) {
            id = "p" + (++userSeq);
        } else if (posts.stream().noneMatch(p -> p.postId().equals(in.postId()))) {
            throw new IllegalArgumentException("岗位不存在：" + id);
        }
        final String pid = id;
        posts.removeIf(p -> p.postId().equals(pid));
        PostNode saved = new PostNode(pid, in.postName().trim(), in.deptId(), in.parentPostId(),
                in.orderNo() == null ? 1 : in.orderNo(), in.disabled());
        posts.add(saved);
        return saved;
    }

    @Override
    public synchronized boolean disablePost(String postId) {
        if (posts.stream().noneMatch(p -> p.postId().equals(postId))) {
            return false;
        }
        posts.replaceAll(p -> p.postId().equals(postId)
                ? new PostNode(p.postId(), p.postName(), p.deptId(), p.parentPostId(), p.orderNo(), true) : p);
        return true;
    }

    private void refreshGroupCounts() {
        for (int i = 0; i < groups.size(); i++) {
            GroupNode g = groups.get(i);
            groups.set(i, new GroupNode(g.groupId(), g.groupName(), g.groupType(), g.alias(), g.orderNo(),
                    g.disabled(),
                    groupMembers.getOrDefault(g.groupId(), List.of()).size(),
                    groupMenuIds.getOrDefault(g.groupId(), Set.of()).size()));
        }
    }

    @Override
    public synchronized List<DeptNode> deptTree() {
        return new ArrayList<>(depts);
    }

    @Override
    public synchronized Page listUsers(int page, int pageSize, String keyword, String userName,
                                       String realName, String sex) {
        List<UserDTO> all = new ArrayList<>(users.values());
        if (keyword != null && !keyword.isBlank()) {
            String k = keyword.toLowerCase();
            all.removeIf(u -> !contains(u.username(), k) && !contains(u.realName(), k));
        }
        if (userName != null && !userName.isBlank()) {
            String k = userName.toLowerCase();
            all.removeIf(u -> !contains(u.username(), k));
        }
        if (realName != null && !realName.isBlank()) {
            String k = realName.toLowerCase();
            all.removeIf(u -> !contains(u.realName(), k));
        }
        if (sex != null && !sex.isBlank()) {
            all.removeIf(u -> u.sex() == null || !sex.equals(u.sex()));
        }
        all.sort(Comparator.comparing(UserDTO::userId));
        long total = all.size();
        int from = Math.max(0, (page - 1) * pageSize);
        List<UserDTO> pageRows = from >= all.size() ? List.of() : all.subList(from, Math.min(from + pageSize, all.size()));
        return new Page(total, new ArrayList<>(pageRows));
    }

    @Override
    public synchronized UserDTO saveUser(UserDTO in) {
        if (in == null || in.username() == null || in.username().isBlank()) {
            throw new IllegalArgumentException("用户名不能为空！");
        }
        String id = in.userId();
        boolean disabled = in.disabled();
        UserDTO saved = new UserDTO(id, in.username(), in.realName(), in.phone(), in.mobile(),
                in.email(), in.sex(), in.deptId(), disabled);
        if (id == null || id.isBlank()) {
            id = "u" + (++userSeq);
            saved = new UserDTO(id, in.username(), in.realName(), in.phone(), in.mobile(),
                    in.email(), in.sex(), in.deptId(), disabled);
        }
        users.put(id, saved);
        return saved;
    }

    @Override
    public synchronized boolean disableUser(String userId) {
        UserDTO u = users.get(userId);
        if (u == null) {
            return false;
        }
        users.put(userId, new UserDTO(u.userId(), u.username(), u.realName(), u.phone(), u.mobile(),
                u.email(), u.sex(), u.deptId(), true));
        return true;
    }

    @Override
    public synchronized boolean enableUser(String userId) {
        UserDTO u = users.get(userId);
        if (u == null) {
            return false;
        }
        users.put(userId, new UserDTO(u.userId(), u.username(), u.realName(), u.phone(), u.mobile(),
                u.email(), u.sex(), u.deptId(), false));
        return true;
    }

    @Override
    public synchronized boolean deleteUser(String userId) {
        if (!users.containsKey(userId)) {
            return false;
        }
        users.remove(userId);
        return true;
    }

    @Override
    public synchronized boolean resetPwd(String userId, String newPassword) {
        if (!users.containsKey(userId)) {
            return false;
        }

        com.l3water.security.pwd.PasswordHasher.validate(newPassword, 8, null);
        pendingPwdReset.add(userId);
        return true;
    }

    @Override
    public synchronized boolean unlockUser(String username) {

        return false;
    }

    @Override
    public synchronized List<RoleNode> roleTree() {
        return new ArrayList<>(roles);
    }

    @Override
    public synchronized List<RoleInfo> roleList() {

        List<RoleInfo> out = new ArrayList<>();
        for (RoleNode r : roles) {
            out.add(new RoleInfo(r.roleId(), r.roleName(), null, null, "1", null));
        }
        return out;
    }

    @Override
    public synchronized UserProfile profileOf(String userId, String userName) {
        UserProfile p = profiles.get(userId);
        if (p != null) {
            return p;
        }

        return new UserProfile(userId, userName == null ? userId : userName, null, "");
    }

    @Override
    public synchronized UserProfile updateProfile(String userId, UserProfile in) {
        UserProfile cur = profileOf(userId, null);
        UserProfile updated = new UserProfile(userId,
                in.realName() == null ? cur.realName() : in.realName(),
                in.phone() == null ? cur.phone() : in.phone(),
                in.avatarUrl() == null ? cur.avatarUrl() : in.avatarUrl());
        profiles.put(userId, updated);
        return updated;
    }

    private static boolean contains(String s, String lowerKeyword) {
        return s != null && s.toLowerCase().contains(lowerKeyword);
    }
}
