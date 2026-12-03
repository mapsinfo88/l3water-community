package com.l3water.security.authz;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import com.l3water.security.authz.WriteAuthorizer.Verdict;

class WriteAuthorizerTest {

    private static final class StubStore implements ModuleAccessStore {
        final AtomicInteger calls = new AtomicInteger();
        final Set<String> authorized;
        final RuntimeException boom;

        StubStore(String... names) {
            Set<String> s = new LinkedHashSet<>();
            for (String n : names) {
                s.add(AuthzRules.normalizeName(n));
            }
            this.authorized = s;
            this.boom = null;
        }

        StubStore(Set<String> names, RuntimeException e) {
            this.authorized = names;
            this.boom = e;
        }

        @Override
        public Set<String> authorizedTopNames(String userId) {
            calls.incrementAndGet();
            if (boom != null) {
                throw boom;
            }
            return authorized;
        }
    }

    private static WriteAuthorizer authorizer(ModuleAccessStore store) {
        return new WriteAuthorizer(store);
    }

    @Test
    void getIsAllowedWithoutTouchingStore() {
        StubStore store = new StubStore("调度管理");
        WriteAuthorizer a = authorizer(store);
        assertTrue(a.check("GET", "/kpi/whatever", "u1").allowed());
        assertTrue(a.check("get", "/system/user/list", "u1").allowed());
        assertEquals(0, store.calls.get(), "读放行必须连库都不碰，否则列表页把 sjspipe 拖死");
    }

    @Test
    void postThatIsReallyAQueryIsAllowed() {
        StubStore store = new StubStore();
        WriteAuthorizer a = authorizer(store);
        for (String p : new String[] {"/gis/query/byAttribute", "/workLeak/listPage",
                "/event/listPage", "/routing/getRoutingMans.mvc"}) {
            assertTrue(a.check("POST", p, "u1").allowed(), p + " 是 POST 传参的查询，必须放行");
        }
        assertEquals(0, store.calls.get(), "读例外命中后不该再查授权");
    }

    @Test
    void loginAndInternalPathsSkipCheck() {
        StubStore store = new StubStore();
        WriteAuthorizer a = authorizer(store);
        assertEquals(Verdict.SKIP, a.check("POST", "/login/doLogin", "u1").verdict);
        assertEquals(Verdict.SKIP, a.check("POST", "/auth/login/doLogOut", "u1").verdict);
        assertEquals(Verdict.SKIP, a.check("POST", "/bpm/process/start", "u1").verdict);
        assertEquals(Verdict.SKIP, a.check("POST", "/system/profile/changePwd", "u1").verdict);

        assertEquals(Verdict.SKIP, a.check("POST", "/attachment/mobileUpload", "u1").verdict);
        assertEquals(Verdict.SKIP, a.check("POST", "/attachment/mobileUpload.do", "u1").verdict);
        assertEquals(0, store.calls.get(), "SKIP 前缀不该查授权");
    }

    @Test
    void mobileUploadSkipsButLegacyAttachmentStillRequiresGis() {
        StubStore store = new StubStore();
        WriteAuthorizer a = authorizer(store);

        assertEquals(Verdict.DENY, a.check("POST", "/attachment/upload", "u1").verdict);
        assertEquals(1, store.calls.get(), "没授权时应真实查库后才拒");
    }

    @Test
    void profileBeatsSystemPrefix() {
        assertEquals("SKIP", AuthzRules.unitOf("/system/profile/update"));
        assertEquals("SYSTEM", AuthzRules.unitOf("/system/user/save"));
        assertEquals("SYSTEM", AuthzRules.unitOf("/system/group/menus/save"));
    }

    @Test
    void metaEndpointsSkipCheck() {
        StubStore store = new StubStore();
        WriteAuthorizer a = authorizer(store);
        assertEquals(Verdict.SKIP, a.check("POST", "/dispatch/_routes", "u1").verdict);
        assertEquals(Verdict.SKIP, a.check("POST", "/file/_routes.mvc", "u1").verdict);
        assertEquals(0, store.calls.get(), "自省口不该查授权");

        assertTrue(AuthzRules.isMetaPath("/dispatch/_routesx"), "末段下划线开头即自省口");
        assertFalse(AuthzRules.isMetaPath("/workLeak/save"), "业务写口绝不能被误判成自省口");
        assertFalse(AuthzRules.isMetaPath("/dispatch/routes"), "下划线必须在段首");
    }

    @Test
    void authorizedTopAllowsTheWrite() {
        WriteAuthorizer a = authorizer(new StubStore("调度管理"));
        WriteAuthorizer.Decision d = a.check("POST", "/workLeak/makeLeakTask", "u1");
        assertTrue(d.allowed(), "授权了「调度管理」就该放行工单写: " + d);
        assertEquals("DISPATCH", d.unit);
    }

    @Test
    void unauthorizedTopDeniesTheWrite() {
        WriteAuthorizer a = authorizer(new StubStore("绩效分析"));
        WriteAuthorizer.Decision d = a.check("POST", "/system/user/save", "u1");
        assertFalse(d.allowed(), "只授权了绩效，不该能写人员: " + d);
        assertEquals(Verdict.DENY, d.verdict);
    }

    @Test
    void threeSystemTopsCollapseToOneUnit() {
        for (String top : new String[] {"系统设置", "系统管理", "组织管理"}) {
            WriteAuthorizer a = authorizer(new StubStore(top));
            assertTrue(a.check("POST", "/system/user/save", "u1").allowed(),
                    "只授权「" + top + "」也应能维护人员");
            assertTrue(a.check("POST", "/alarmSetting/saveOrUpdateAlarmSetting", "u1").allowed(),
                    "只授权「" + top + "」也应能改报警设置");
        }
    }

    @Test
    void topNameNormalizationMatchesFrontendRule() {

        WriteAuthorizer a = authorizer(new StubStore("GIS 分析"));
        assertTrue(a.check("POST", "/gis/valves/123/state", "u1").allowed());
        WriteAuthorizer b = authorizer(new StubStore("设施维护"));
        assertTrue(b.check("POST", "/equip/go2AddEquipPlan.mvc", "u1").allowed(),
                "少一个「管理」的写法也要认得");
    }

    @Test
    void storeFailureFailsClosed() {
        StubStore store = new StubStore(Set.of(), new IllegalStateException("sjspipe 挂了"));
        WriteAuthorizer a = authorizer(store);
        WriteAuthorizer.Decision d = a.check("POST", "/system/menu/delete", "u1");
        assertFalse(d.allowed(), "查授权异常必须拒，不能默认放行");
        assertTrue(d.reason.contains("授权查询失败"), "理由要写明是故障，别伪装成没权限: " + d.reason);
    }

    @Test
    void missingIdentityDenies() {
        WriteAuthorizer a = authorizer(new StubStore("调度管理"));
        assertFalse(a.check("POST", "/event/makeEvent", null).allowed());
        assertFalse(a.check("POST", "/event/makeEvent", "  ").allowed());
    }

    @Test
    void unregisteredWritePathDenies() {
        WriteAuthorizer a = authorizer(new StubStore("调度管理", "GIS分析"));
        WriteAuthorizer.Decision d = a.check("POST", "/newdomain/create", "u1");
        assertFalse(d.allowed(), "未登记归属的写路径不能默认放行");
        assertTrue(d.reason.contains("未登记"), d.reason);
    }

    @Test
    void fieldRoleReachesMobileWorkActionsOnly() {
        WriteAuthorizer a = authorizer(new StubStore("业务办理", "巡检管理"));
        assertTrue(a.check("POST", "/workIllRunWater/finishIllRunWaterMobile", "u1").allowed());
        assertTrue(a.check("POST", "/workRepair/submitRepairMobile", "u1").allowed());
        assertTrue(a.check("POST", "/workEquip/acceptEquipTask", "u1").allowed());
        assertFalse(a.check("POST", "/workRepair/makeRepairTask", "u1").allowed(), "派工仍要调度管理");
        assertFalse(a.check("POST", "/workRepair/finishRepairTask", "u1").allowed(), "PC 结单仍要调度管理");
    }

    @Test
    void prefixBoundariesDoNotEatSiblings() {
        assertEquals("DISPATCH", AuthzRules.unitOf("/workLeak/makeLeakTask"));
        assertEquals("DISPATCH", AuthzRules.unitOf("/eventWork/x"));
        assertEquals("DISPATCH", AuthzRules.unitOf("/event/makeEvent"));

        assertEquals("EVENT_REPORT", AuthzRules.unitOf("/event/reportEvent"));

        assertEquals("EVENT_REPORT", AuthzRules.unitOf("/workIllRunWater/finishIllRunWaterMobile"));
        assertEquals("EVENT_REPORT", AuthzRules.unitOf("/workRepair/acceptRepairTask"));
        assertEquals("EVENT_REPORT", AuthzRules.unitOf("/workWaterSupply/submitWaterSupplyMobile"));

        assertEquals("DISPATCH", AuthzRules.unitOf("/workRepair/makeRepairTask"));
        assertEquals("DISPATCH", AuthzRules.unitOf("/workIllRunWater/finishIllRunWaterTask"));
        assertEquals("SYSTEM", AuthzRules.unitOf("/alarmSetting/daleteAlarmSetting"));
        assertEquals("ALARM", AuthzRules.unitOf("/alarm/latest"));
        assertEquals("MONITOR", AuthzRules.unitOf("/devicepara/x"));
        assertEquals("MONITOR", AuthzRules.unitOf("/device/x"));
        assertEquals("MONITOR", AuthzRules.unitOf("/areaRelate/x"));
        assertEquals("MONITOR", AuthzRules.unitOf("/area/x"));
    }

    @Test
    void normalizeStripsContextPathAndSlashes() {
        assertEquals("/system/user/save", AuthzRules.normalize("/vdms/system/user/save"));
        assertEquals("/system/user/save", AuthzRules.normalize("/vdms//system//user/save/"));
        assertEquals("/system/user/save", AuthzRules.normalize("  /vdms/system/user/save  "));
        assertEquals("/", AuthzRules.normalize("/vdms"));

        assertEquals("/vdmsx/y", AuthzRules.normalize("/vdmsx/y"));
    }

    @Test
    void everyRegisteredWriteUnitHasTopNames() {
        for (String unit : AuthzRules.unitsInTable()) {
            if (AuthzRules.SKIP.equals(unit)) {
                continue;
            }
            assertFalse(AuthzRules.topNamesOf(unit).isEmpty(),
                    unit + " 没有可接受的顶层名，判定会永远 fail-closed");
        }
    }

    @Test
    void wildcardPermissionIsRecognizedOnlyAsExactToken() {
        assertTrue(AuthzGuard.hasWildcardPermission(Map.of("perms", "调度管理,*:*:*")));
        assertTrue(AuthzGuard.hasWildcardPermission(Map.of("perms", " *:*:* ")));
        assertFalse(AuthzGuard.hasWildcardPermission(Map.of("perms", "调度管理")));
        assertFalse(AuthzGuard.hasWildcardPermission(Map.of("perms", "*:*:*x")));
        assertFalse(AuthzGuard.hasWildcardPermission(Map.of()));
    }
}
