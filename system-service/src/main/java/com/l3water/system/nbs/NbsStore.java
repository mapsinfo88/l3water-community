package com.l3water.system.nbs;

import java.util.List;

public interface NbsStore {

    List<DeptNode> deptTree();

    DeptDTO getDept(String deptId);

    DeptDTO saveDept(DeptDTO in);

    boolean disableDept(String deptId);

    boolean deleteDept(String deptId);

    List<PostNode> listPosts(String deptId);

    PostNode savePost(PostNode in);

    boolean disablePost(String postId);

    List<GroupNode> listGroups(String keyword, String groupType);

    List<GroupMember> listGroupMembers(String groupId);

    GroupDTO getGroup(String groupId);

    GroupDTO saveGroup(GroupDTO in);

    boolean disableGroup(String groupId);

    boolean enableGroup(String groupId);

    int deleteGroups(List<String> groupIds);

    List<GroupMember> addGroupMember(MemberRef ref);

    List<GroupMember> removeGroupMember(MemberRef ref);

    GroupUserPage listGroupUsers(String groupId, String userName, String realName,
                                 String sex, int page, int pageSize);

    BatchAddResult addGroupMembersBatch(MemberBatch batch);

    List<MenuNode> menuTree();

    MenuNode getMenu(String menuId);

    MenuNode saveMenu(MenuNode in);

    int deleteMenu(String menuId);

    List<MenuNode> menusOfUser(String userId);

    List<String> menusOfGroup(String groupId);

    int saveGroupMenus(MenuGrant in);

    Page listUsers(int page, int pageSize, String keyword, String userName,
                   String realName, String sex);

    UserDTO saveUser(UserDTO in);

    boolean disableUser(String userId);

    boolean enableUser(String userId);

    boolean deleteUser(String userId);

    boolean resetPwd(String userId, String newPassword);

    boolean unlockUser(String username);

    List<RoleNode> roleTree();

    List<RoleInfo> roleList();

    UserProfile profileOf(String userId, String userName);

    UserProfile updateProfile(String userId, UserProfile in);

    record DeptNode(String id, String name, String parentId, Integer orderNo, boolean disabled) {}

    record DeptDTO(String id, String code, String name, String parentId, Integer orderNo,
                   String description, String deptType, String districtId, String abbreviation,
                   Integer deptLevel, boolean disabled) {}

    record PostNode(String postId, String postName, String deptId, String parentPostId,
                    Integer orderNo, boolean disabled) {}

    record GroupNode(String groupId, String groupName, String groupType, String alias,
                     Integer orderNo, boolean disabled, int memberCount, int menuCount) {}

    record GroupDTO(String groupId, String groupName, String groupType, String alias, String description,
                    Integer orderNo, boolean disabled, int memberCount, int menuCount) {}

    record MemberRef(String groupId, String memberId, String memberType) {}

    record MemberBatch(String groupId, String memberType, List<String> memberIds) {}

    record BatchAddResult(int added, int skipped, List<GroupMember> members) {}

    record GroupUser(String userId, String username, String realName, String email,
                     String mobile, String phone, String sex, boolean disabled) {}

    record GroupUserPage(long total, List<GroupUser> list) {}

    record MenuNode(String menuId, String menuName, String parentId, String type,
                    String url, String icon, Integer orderNo, String description, boolean disabled) {}

    record MenuGrant(String groupId, List<String> menuIds) {}

    record GroupMember(String memberId, String memberName, String memberType,
                       String postName, String deptName) {}

    record UserDTO(String userId, String username, String realName, String phone, String mobile,
                   String email, String sex, String deptId, boolean disabled) {}

    record RoleNode(String roleId, String roleName, List<String> permissions) {}

    record RoleInfo(String roleId, String roleName, String alias, String description,
                    String state, Integer orderNo) {}

    record UserProfile(String userId, String realName, String phone, String avatarUrl) {}

    record Page(long total, List<UserDTO> list) {}
}
