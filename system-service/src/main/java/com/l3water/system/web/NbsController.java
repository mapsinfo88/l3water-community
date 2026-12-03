package com.l3water.system.web;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.l3water.system.nbs.NbsStore;
import com.l3water.system.nbs.NbsStore.DeptDTO;
import com.l3water.system.nbs.NbsStore.DeptNode;
import com.l3water.system.nbs.NbsStore.GroupDTO;
import com.l3water.system.nbs.NbsStore.GroupMember;
import com.l3water.system.nbs.NbsStore.GroupNode;
import com.l3water.system.nbs.NbsStore.MemberRef;
import com.l3water.system.nbs.NbsStore.MenuGrant;
import com.l3water.system.nbs.NbsStore.MenuNode;
import com.l3water.system.nbs.NbsStore.Page;
import com.l3water.system.nbs.NbsStore.PostNode;
import com.l3water.system.nbs.NbsStore.RoleNode;
import com.l3water.system.nbs.NbsStore.UserDTO;
import com.l3water.system.nbs.NbsStore.UserProfile;

import jakarta.servlet.http.HttpServletRequest;

@RestController
public class NbsController {

    private final NbsStore store;

    public NbsController(NbsStore store) {
        this.store = store;
    }

    @GetMapping("/system/dept/tree")
    public List<DeptNode> deptTree() {
        return store.deptTree();
    }

    @GetMapping("/system/dept/get")
    public DeptDTO deptGet(@RequestParam String id) {
        return store.getDept(id);
    }

    @PostMapping("/system/dept/save")
    public ResponseEntity<Map<String, Object>> deptSave(@RequestBody DeptDTO body) {
        try {
            return ResponseEntity.ok(okWith("dept", store.saveDept(body)));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.ok(fail(e.getMessage()));
        }
    }

    @PostMapping("/system/dept/disable")
    public ResponseEntity<Map<String, Object>> deptDisable(@RequestParam String deptId) {
        try {
            return ResponseEntity.ok(store.disableDept(deptId) ? ok() : fail("记录不存在！"));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.ok(fail(e.getMessage()));
        }
    }

    @PostMapping("/system/dept/delete")
    public ResponseEntity<Map<String, Object>> deptDelete(@RequestParam String deptId) {
        try {
            return ResponseEntity.ok(store.deleteDept(deptId) ? ok() : fail("记录不存在！"));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.ok(fail(e.getMessage()));
        }
    }

    @GetMapping("/system/post/list")
    public List<PostNode> postList(@RequestParam(required = false) String deptId) {
        return store.listPosts(deptId);
    }

    @GetMapping("/system/group/list")
    public List<GroupNode> groupList(@RequestParam(required = false) String keyword,
                                     @RequestParam(required = false) String groupType) {
        return store.listGroups(keyword, groupType);
    }

    @GetMapping("/system/group/members")
    public List<GroupMember> groupMembers(@RequestParam String groupId) {
        return store.listGroupMembers(groupId);
    }

    @GetMapping("/system/group/get")
    public GroupDTO groupGet(@RequestParam String groupId) {
        return store.getGroup(groupId);
    }

    @PostMapping("/system/group/save")
    public ResponseEntity<Map<String, Object>> groupSave(@RequestBody GroupDTO body) {
        try {
            return ResponseEntity.ok(okWith("group", store.saveGroup(body)));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.ok(fail(e.getMessage()));
        }
    }

    @PostMapping("/system/group/disable")
    public ResponseEntity<Map<String, Object>> groupDisable(@RequestParam String groupId) {
        return ResponseEntity.ok(store.disableGroup(groupId) ? ok() : fail("记录不存在！"));
    }

    @PostMapping("/system/group/enable")
    public ResponseEntity<Map<String, Object>> groupEnable(@RequestParam String groupId) {
        return ResponseEntity.ok(store.enableGroup(groupId) ? ok() : fail("记录不存在！"));
    }

    @PostMapping("/system/group/delete")
    public ResponseEntity<Map<String, Object>> groupDelete(
            @RequestParam(required = false) String groupIdString) {
        if (groupIdString == null || groupIdString.isBlank()) {
            return ResponseEntity.ok(fail("没有选择记录！"));
        }
        int deleted = store.deleteGroups(List.of(groupIdString.split(",")));
        if (deleted == 0) {
            return ResponseEntity.ok(fail("记录不存在！"));
        }
        return ResponseEntity.ok(okWith("deleted", deleted));
    }

    @PostMapping("/system/group/member/add")
    public ResponseEntity<Map<String, Object>> groupMemberAdd(@RequestBody MemberRef body) {
        try {
            return ResponseEntity.ok(okWith("members", store.addGroupMember(body)));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.ok(fail(e.getMessage()));
        }
    }

    @PostMapping("/system/group/member/remove")
    public ResponseEntity<Map<String, Object>> groupMemberRemove(@RequestBody MemberRef body) {
        try {
            return ResponseEntity.ok(okWith("members", store.removeGroupMember(body)));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.ok(fail(e.getMessage()));
        }
    }

    @GetMapping("/system/group/users")
    public NbsStore.GroupUserPage groupUsers(@RequestParam String groupId,
                                             @RequestParam(required = false) String userName,
                                             @RequestParam(required = false) String realName,
                                             @RequestParam(required = false) String sex,
                                             @RequestParam(defaultValue = "1") int page,
                                             @RequestParam(defaultValue = "10") int pageSize) {
        return store.listGroupUsers(groupId, userName, realName, sex, page, pageSize);
    }

    @PostMapping("/system/group/member/batchAdd")
    public ResponseEntity<Map<String, Object>> groupMemberBatchAdd(@RequestBody NbsStore.MemberBatch body) {
        try {
            return ResponseEntity.ok(okWith("batch", store.addGroupMembersBatch(body)));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.ok(fail(e.getMessage()));
        }
    }

    @GetMapping("/system/menu/tree")
    public List<MenuNode> menuTree() {
        return store.menuTree();
    }

    @GetMapping("/system/menu/get")
    public MenuNode menuGet(@RequestParam String menuId) {
        return store.getMenu(menuId);
    }

    @PostMapping("/system/menu/save")
    public ResponseEntity<Map<String, Object>> menuSave(@RequestBody MenuNode body) {
        try {
            return ResponseEntity.ok(okWith("menu", store.saveMenu(body)));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.ok(fail(e.getMessage()));
        }
    }

    @PostMapping("/system/menu/delete")
    public ResponseEntity<Map<String, Object>> menuDelete(@RequestParam String menuId) {
        int deleted = store.deleteMenu(menuId);
        if (deleted == 0) {
            return ResponseEntity.ok(fail("记录不存在！"));
        }
        Map<String, Object> m = ok();
        m.put("deleted", deleted);
        return ResponseEntity.ok(m);
    }

    @GetMapping("/system/menu/my")
    public List<MenuNode> menuMy(HttpServletRequest req) {
        return store.menusOfUser(userId(req));
    }

    @GetMapping("/system/group/menus")
    public List<String> groupMenus(@RequestParam String groupId) {
        return store.menusOfGroup(groupId);
    }

    @PostMapping("/system/group/menus/save")
    public ResponseEntity<Map<String, Object>> groupMenusSave(@RequestBody MenuGrant body) {
        try {
            Map<String, Object> m = ok();
            m.put("count", store.saveGroupMenus(body));
            return ResponseEntity.ok(m);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.ok(fail(e.getMessage()));
        }
    }

    @PostMapping("/system/post/save")
    public ResponseEntity<Map<String, Object>> postSave(@RequestBody PostNode body) {
        try {
            return ResponseEntity.ok(okWith("post", store.savePost(body)));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.ok(fail(e.getMessage()));
        }
    }

    @PostMapping("/system/post/disable")
    public ResponseEntity<Map<String, Object>> postDisable(@RequestParam String postId) {
        try {
            return ResponseEntity.ok(store.disablePost(postId) ? ok() : fail("记录不存在！"));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.ok(fail(e.getMessage()));
        }
    }

    @GetMapping("/system/user/list")
    public Page userList(@RequestParam(defaultValue = "1") int page,
                         @RequestParam(defaultValue = "20") int pageSize,
                         @RequestParam(required = false) String keyword,
                         @RequestParam(required = false) String userName,
                         @RequestParam(required = false) String realName,
                         @RequestParam(required = false) String sex) {
        return store.listUsers(page, pageSize, keyword, userName, realName, sex);
    }

    @PostMapping("/system/user/save")
    public ResponseEntity<Map<String, Object>> userSave(@RequestBody UserDTO body) {
        try {
            store.saveUser(body);
            return ResponseEntity.ok(ok());
        } catch (IllegalArgumentException e) {
            return ResponseEntity.ok(fail(e.getMessage()));
        }
    }

    @PostMapping("/system/user/disable")
    public ResponseEntity<Map<String, Object>> userDisable(@RequestParam String userId) {
        return ResponseEntity.ok(store.disableUser(userId) ? ok() : fail("记录不存在！"));
    }

    @PostMapping("/system/user/enable")
    public ResponseEntity<Map<String, Object>> userEnable(@RequestParam String userId) {
        return ResponseEntity.ok(store.enableUser(userId) ? ok() : fail("记录不存在！"));
    }

    @PostMapping("/system/user/delete")
    public ResponseEntity<Map<String, Object>> userDelete(@RequestParam String userId) {
        return ResponseEntity.ok(store.deleteUser(userId) ? ok() : fail("记录不存在！"));
    }

    @PostMapping("/system/user/resetPwd")
    public ResponseEntity<Map<String, Object>> userResetPwd(@RequestParam String userId,
                                                           @RequestParam(required = false) String newPassword) {
        try {
            return ResponseEntity.ok(store.resetPwd(userId, newPassword) ? ok() : fail("记录不存在！"));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.ok(fail(e.getMessage()));
        }
    }

    @PostMapping("/system/user/unlock")
    public ResponseEntity<Map<String, Object>> userUnlock(@RequestParam String username) {
        boolean cleared = store.unlockUser(username);
        Map<String, Object> m = ok();
        m.put("cleared", cleared);
        return ResponseEntity.ok(m);
    }

    @GetMapping("/system/role/tree")
    public List<RoleNode> roleTree() {
        return store.roleTree();
    }

    @GetMapping("/system/role/list")
    public List<NbsStore.RoleInfo> roleList() {
        return store.roleList();
    }

    @GetMapping("/system/profile/get")
    public UserProfile profileGet(HttpServletRequest req) {
        return store.profileOf(userId(req), (String) req.getAttribute("l3.userName"));
    }

    @PostMapping("/system/profile/update")
    public ResponseEntity<Map<String, Object>> profileUpdate(@RequestBody UserProfile body, HttpServletRequest req) {
        UserProfile updated = store.updateProfile(userId(req), body);
        return ResponseEntity.ok(okWith("profile", updated));
    }

    private static Map<String, Object> ok() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("result", "success");
        return m;
    }

    private static Map<String, Object> okWith(String key, Object extra) {
        Map<String, Object> m = ok();
        m.put(key, extra);
        return m;
    }

    private static Map<String, Object> fail(String message) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("result", "fail");
        m.put("message", message);
        return m;
    }

    private static String userId(HttpServletRequest req) {
        Object v = req.getAttribute("l3.user");
        return v == null ? null : String.valueOf(v);
    }
}
