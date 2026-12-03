package com.l3water.bpmadapter.engine;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

import com.l3water.act.ActRuntimeStore;
import com.l3water.bpmadapter.admin.BpmInstanceAdminService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@Tag("realdb")
class ActLifecycleRealDbTest {

    private static final String BPMN = """
            <?xml version="1.0" encoding="utf-8"?>
            <definitions xmlns="http://www.omg.org/spec/BPMN/20100524/MODEL"
                         xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
                         xmlns:activiti="http://activiti.org/bpmn">
              <process name="L3行为测试流程" id="actdef-l3-behavior" isExecutable="true">
                <startEvent name="开始" id="StartEvent1"/>
                <userTask name="现场处理" id="UserTask_A"/>
                <userTask name="审批" id="UserTask_B"/>
                <endEvent name="结束" id="EndEvent1"/>
                <sequenceFlow id="F1" sourceRef="StartEvent1" targetRef="UserTask_A"/>
                <sequenceFlow id="F2" sourceRef="UserTask_A" targetRef="UserTask_B"/>
                <sequenceFlow id="F3" sourceRef="UserTask_B" targetRef="EndEvent1"/>
              </process>
            </definitions>
            """;

    private static String url;
    private static String user;
    private static String pwd;

    private SingleConnectionDataSource ds;
    private JdbcTemplate jdbc;
    private BpmDefinitionLoader loader;
    private MiniProcessEngine engine;

    private ActRuntimeStore act;

    @BeforeAll
    static void resolveDb() {
        url = System.getenv("L3_TEST_DB_URL");
        user = System.getenv("L3_TEST_DB_USER");
        pwd = System.getenv("L3_TEST_DB_PWD");
    }

    @BeforeEach
    void setUp() {
        Assumptions.assumeTrue(
                url != null && !url.isBlank() && user != null && !user.isBlank(),
                "未配置 L3_TEST_DB_URL/USER，跳过真库行为测试");

        ds = new SingleConnectionDataSource(url, user, pwd == null ? "" : pwd, true);
        ds.setAutoCommit(false);
        jdbc = new JdbcTemplate(ds);
        loader = new BpmDefinitionLoader(jdbc);
        engine = new MiniProcessEngine(jdbc, loader);
        act = new ActRuntimeStore(jdbc);
    }

    @AfterEach
    void tearDown() {
        if (ds == null) {
            return;
        }
        try {

            ds.getConnection().rollback();
        } catch (Exception e) {

            System.err.println("[ActLifecycleRealDbTest] 回滚失败：" + e.getMessage());
        } finally {
            ds.destroy();
        }
    }

    @Test
    @DisplayName("发起：生成实例、落在第一个用户任务、实例处于活动态")
    void startCreatesFirstTask() {
        String versionId = newDeployedDefinition();

        MiniProcessEngine.AdvanceResult r =
                engine.start(versionId, "BIZ-" + uuid(), "u-starter", Map.of());

        assertThat(r.processInstanceId).isNotBlank();
        assertThat(r.tasks).hasSize(1);
        assertThat(r.tasks.get(0).taskDefKey).isEqualTo("UserTask_A");
        assertThat(r.tasks.get(0).taskName).isEqualTo("现场处理");
        assertThat(r.ended).isFalse();
        assertThat(engine.instanceActive(r.processInstanceId)).isTrue();
    }

    @Test
    @DisplayName("认领 + 办理：任务流转到下一节点，回到运行时表")
    void claimAndCompleteAdvances() {
        String versionId = newDeployedDefinition();
        var started = engine.start(versionId, "BIZ-" + uuid(), "u-starter", Map.of());
        String firstTask = started.tasks.get(0).taskId;

        engine.claim(firstTask, "u-handler");
        assertThat(assigneeOf(firstTask)).isEqualTo("u-handler");

        var advanced = engine.complete(firstTask, "u-handler", Map.of());

        assertThat(advanced.ended).isFalse();
        assertThat(advanced.tasks).hasSize(1);
        assertThat(advanced.tasks.get(0).taskDefKey).isEqualTo("UserTask_B");
        assertThat(engine.taskExists(firstTask)).isFalse();
    }

    @Test
    @DisplayName("办结最后一个任务：实例结束、运行时任务清空")
    void completeLastTaskEndsInstance() {
        var r = startAndReachSecondTask();

        var done = engine.complete(r.tasks.get(0).taskId, "u-approver", Map.of());

        assertThat(done.ended).isTrue();
        assertThat(done.tasks).isEmpty();
        assertThat(engine.instanceActive(r.processInstanceId)).isFalse();
        assertThat(engine.runtimeTasks(null, r.processInstanceId, null)).isEmpty();
    }

    @Test
    @DisplayName("终止：实例标记结束、运行时任务与变量清空、历史留终止原因")
    void terminateClearsRuntime() {
        String versionId = newDeployedDefinition();
        var started = engine.start(versionId, "BIZ-" + uuid(), "u-starter",
                Map.of("amount", "100"));

        engine.terminate(started.processInstanceId, "现场取消");

        assertThat(engine.instanceActive(started.processInstanceId)).isFalse();
        assertThat(engine.runtimeTasks(null, started.processInstanceId, null)).isEmpty();
        assertThat(engine.loadVariables(started.processInstanceId)).isEmpty();
        assertThat(deleteReasonOf(started.processInstanceId)).isEqualTo("现场取消");
    }

    @Test
    @DisplayName("加签：为被签人生成新任务，原任务纳入会签组，进度可查")
    void addSignerRecordsPendingSigner() {
        String versionId = newDeployedDefinition();
        var started = engine.start(versionId, "BIZ-" + uuid(), "u-starter", Map.of());
        String taskId = started.tasks.get(0).taskId;

        var result = engine.addSigner(taskId, "u-extra", "u-handler");

        assertThat(result.taskId).isNotEqualTo(taskId);
        assertThat(engine.taskExists(result.taskId)).isTrue();
        assertThat(engine.taskExists(taskId)).isTrue();
        assertThat(assigneeOf(result.taskId)).isEqualTo("u-extra");

        assertThat(result.sign).isNotNull();
        assertThat(result.sign.signers).hasSizeGreaterThanOrEqualTo(2);
        assertThat(signerNames(taskId)).isNotEmpty();
        assertThat(signerNames(result.taskId)).contains("u-extra");
    }

    @Test
    @DisplayName("多实例隔离：办结 A 的节点不影响 B 的待办")
    void instancesAreIsolated() {
        String versionId = newDeployedDefinition();
        var a = engine.start(versionId, "BIZ-A-" + uuid(), "u1", Map.of());
        var b = engine.start(versionId, "BIZ-B-" + uuid(), "u2", Map.of());

        engine.complete(a.tasks.get(0).taskId, "u1", Map.of());

        List<Map<String, Object>> tasksA = engine.runtimeTasks(null, a.processInstanceId, null);
        List<Map<String, Object>> tasksB = engine.runtimeTasks(null, b.processInstanceId, null);
        assertThat(tasksA).hasSize(1);
        assertThat(tasksB).hasSize(1);
        assertThat(String.valueOf(tasksA.get(0).get("taskDefKey"))).isEqualTo("UserTask_B");
        assertThat(String.valueOf(tasksB.get(0).get("taskDefKey"))).isEqualTo("UserTask_A");
        assertThat(engine.instanceActive(b.processInstanceId)).isTrue();
    }

    @Test
    @DisplayName("变量：发起时写入、推进时合并、可回读")
    void variablesRoundTrip() {
        String versionId = newDeployedDefinition();
        Map<String, Object> vars = new HashMap<>();
        vars.put("leakAction", "2");
        var started = engine.start(versionId, "BIZ-" + uuid(), "u-starter", vars);

        assertThat(engine.loadVariables(started.processInstanceId))
                .containsEntry("leakAction", "2");

        engine.complete(started.tasks.get(0).taskId, "u-handler", Map.of("leakResult", "已修"));

        assertThat(engine.loadVariables(started.processInstanceId))
                .containsEntry("leakAction", "2")
                .containsEntry("leakResult", "已修");
    }

    @Test
    @DisplayName("边界：办理不存在的任务明确报错，不静默成功")
    void completeUnknownTaskFails() {
        newDeployedDefinition();
        assertThatThrownBy(() -> engine.complete("no-such-task", "u1", Map.of()))
                .isInstanceOf(RuntimeException.class);
    }

    @Test
    @DisplayName("挂起后办理被拒绝，恢复后可以继续办")
    void suspendBlocksAndResumeAllows() {
        String versionId = newDeployedDefinition();
        var started = engine.start(versionId, "BIZ-" + uuid(), "u-starter", Map.of());
        String taskId = started.tasks.get(0).taskId;

        var admin = new BpmInstanceAdminService(jdbc, engine, "u-starter");

        admin.setSuspended(started.processInstanceId, true, "u-starter");
        assertThatThrownBy(() -> engine.complete(taskId, "u-handler", Map.of()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("挂起");

        admin.setSuspended(started.processInstanceId, false, "u-starter");
        var advanced = engine.complete(taskId, "u-handler", Map.of());
        assertThat(advanced.tasks).hasSize(1);
        assertThat(advanced.tasks.get(0).taskDefKey).isEqualTo("UserTask_B");
    }

    @Test
    @DisplayName("边界：已结束的实例不能挂起")
    void suspendEndedInstanceRejected() {
        var finished = startAndReachSecondTask();
        engine.complete(finished.tasks.get(0).taskId, "u-approver", Map.of());

        var admin = new BpmInstanceAdminService(jdbc, engine, "u-starter");

        assertThatThrownBy(() -> admin.setSuspended(finished.processInstanceId, true, "u-starter"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("已结束");
    }

    @Test
    @DisplayName("转办：会签名单里的办理人同步更新（否则进度显示原办理人）")
    void resignSyncsSignerList() {
        String versionId = newDeployedDefinition();
        var started = engine.start(versionId, "BIZ-" + uuid(), "u-starter", Map.of());
        String taskId = started.tasks.get(0).taskId;

        engine.addSigner(taskId, "u-extra", "u-handler");
        engine.resign(taskId, "u-new");

        assertThat(signerNames(taskId)).contains("u-new");
    }

    private String newDeployedDefinition() {
        String suffix = uuid().substring(0, 8);
        String defId = "TDEF-" + suffix;
        String versionId = "TVER-" + suffix;
        String actDefId = "actdef-test-" + suffix;

        jdbc.update("insert into bpm_definition (DEFID, SUBJECT, DISABLESTATUS, MAXVERSION)"
                + " values (?,?,?,?)", defId, "L3行为测试", "1", 1L);
        jdbc.update("insert into bpm_definition_version"
                        + " (VERSIONID, VERSION, DEFID, DEPLOYSTATUS, DEFXML, ACTDEFID,"
                        + "  ACTDEFKEY, DISABLESTATUS)"
                        + " values (?,?,?,?,?,?,?,?)",
                versionId, "1", defId, "1", BPMN, actDefId, "l3-behavior", "1");
        return versionId;
    }

    private MiniProcessEngine.AdvanceResult startAndReachSecondTask() {
        String versionId = newDeployedDefinition();
        var started = engine.start(versionId, "BIZ-" + uuid(), "u-starter", Map.of());
        return engine.complete(started.tasks.get(0).taskId, "u-handler", Map.of());
    }

    private String assigneeOf(String taskId) {
        return act.taskAssignee(taskId);
    }

    private String deleteReasonOf(String procInstId) {
        return act.instanceDeleteReason(procInstId);
    }

    private List<String> signerNames(String taskId) {
        return jdbc.queryForList("select SIGNER from bpm_task_sign where TASK_ID = ?",
                String.class, taskId);
    }

    private static String uuid() {
        return UUID.randomUUID().toString();
    }
}
