package com.l3water.bpmadapter.act;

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

import static org.assertj.core.api.Assertions.assertThat;
import com.l3water.act.ActTaskQueryStore;

@Tag("realdb")
class ActTaskQueryStoreRealDbTest {

    private static final String BPMN = """
            <?xml version="1.0" encoding="utf-8"?>
            <definitions xmlns="http://www.omg.org/spec/BPMN/20100524/MODEL"
                         xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
                         xmlns:activiti="http://activiti.org/bpmn">
              <process name="L3查询测试流程" id="actdef-l3-query" isExecutable="true">
                <startEvent name="开始" id="StartEvent1"/>
                <userTask name="处理" id="UserTask_A"/>
                <endEvent name="结束" id="EndEvent1"/>
                <sequenceFlow id="F1" sourceRef="StartEvent1" targetRef="UserTask_A"/>
                <sequenceFlow id="F2" sourceRef="UserTask_A" targetRef="EndEvent1"/>
              </process>
            </definitions>
            """;

    private static String url;
    private static String user;
    private static String pwd;

    private SingleConnectionDataSource ds;
    private JdbcTemplate jdbc;
    private ActTaskQueryStore store;
    private com.l3water.bpmadapter.engine.MiniProcessEngine engine;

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
                "未配置 L3_TEST_DB_URL/USER，跳过真库测试");

        ds = new SingleConnectionDataSource(url, user, pwd == null ? "" : pwd, true);
        ds.setAutoCommit(false);
        jdbc = new JdbcTemplate(ds);
        store = new ActTaskQueryStore(jdbc);
        engine = new com.l3water.bpmadapter.engine.MiniProcessEngine(
                jdbc, new com.l3water.bpmadapter.engine.BpmDefinitionLoader(jdbc));
    }

    @AfterEach
    void tearDown() {
        if (ds == null) {
            return;
        }
        try {
            ds.getConnection().rollback();
        } catch (Exception e) {
            System.err.println("[ActTaskQueryStoreRealDbTest] 回滚失败：" + e.getMessage());
        } finally {
            ds.destroy();
        }
    }

    @Test
    @DisplayName("待办：指派给我的任务出现在我的列表里")
    void todoContainsAssignedTask() {
        String me = newUser("张三");
        String taskId = startTaskFor(me);

        List<Map<String, Object>> rows = store.todo(me);

        assertThat(taskIds(rows)).contains(taskId);
    }

    @Test
    @DisplayName("待办：候选指到我的任务也算（本库 552 条 candidate 走 USER_ID_ 这条路）")
    void todoContainsCandidateByUserId() {
        String me = newUser("李四");
        String taskId = startUnassignedTask();
        addCandidateUser(taskId, me);

        List<Map<String, Object>> rows = store.todo(me);

        assertThat(taskIds(rows)).contains(taskId);
    }

    @Test
    @DisplayName("待办：无主且无候选的任务对所有人可见（老行为，保住 387 条历史无主任务）")
    void todoContainsOrphanTask() {
        String me = newUser("王五");
        String taskId = startUnassignedTask();

        assertThat(taskIds(store.todo(me))).contains(taskId);
    }

    @Test
    @DisplayName("待办：候选指到别人时，我的列表里不应出现")
    void todoExcludesOthersCandidate() {
        String me = newUser("赵六");
        String other = newUser("钱七");
        String taskId = startUnassignedTask();
        addCandidateUser(taskId, other);

        assertThat(taskIds(store.todo(me))).doesNotContain(taskId);
    }

    @Test
    @DisplayName("可办：无主 + 候选命中才出现；已认领后消失")
    void candidateOnlyWhenUnassigned() {
        String me = newUser("孙八");
        String taskId = startUnassignedTask();
        addCandidateUser(taskId, me);

        assertThat(taskIds(store.candidate(me))).contains(taskId);

        engine.claim(taskId, me);

        assertThat(taskIds(store.candidate(me))).doesNotContain(taskId);
    }

    @Test
    @DisplayName("已办：办理完之后进已办，且带结束时间")
    void doneContainsCompletedTask() {
        String me = newUser("周九");
        String taskId = startTaskFor(me);
        engine.complete(taskId, me, Map.of());

        List<Map<String, Object>> rows = store.done(me);

        assertThat(taskIds(rows)).contains(taskId);
        assertThat(rows.stream().filter(r -> taskId.equals(str(r.get("taskId")))).findFirst()
                .orElseThrow().get("endTime")).isNotNull();
    }

    @Test
    @DisplayName("我发起：按实例维度返回，发起人是我")
    void startedContainsMyInstance() {
        String me = newUser("吴十");
        String pid = startInstance(me);

        List<Map<String, Object>> rows = store.started(me);

        assertThat(rows.stream().map(r -> str(r.get("processInstanceId"))).toList()).contains(pid);
    }

    @Test
    @DisplayName("我参与：办理过的实例；没参与过的人看不到")
    void involvedContainsParticipatedInstance() {
        String handler = newUser("郑十一");
        String outsider = newUser("王十二");

        String versionId = newDeployedDefinition();
        var r = engine.start(versionId, "BIZ-" + uuid(), handler, Map.of());
        String pid = r.processInstanceId;
        engine.claim(r.tasks.get(0).taskId, handler);

        assertThat(rowsPid(store.involved(handler))).contains(pid);
        assertThat(rowsPid(store.involved(outsider))).doesNotContain(pid);
    }

    private String startInstance(String assignee) {
        String versionId = newDeployedDefinition();
        var r = engine.start(versionId, "BIZ-" + uuid(), assignee, Map.of());
        return r.processInstanceId;
    }

    private String startTaskFor(String assignee) {
        String versionId = newDeployedDefinition();
        var r = engine.start(versionId, "BIZ-" + uuid(), assignee, Map.of());
        String taskId = r.tasks.get(0).taskId;
        engine.claim(taskId, assignee);
        return taskId;
    }

    private String startUnassignedTask() {
        String versionId = newDeployedDefinition();
        var r = engine.start(versionId, "BIZ-" + uuid(), newUser("发起人"), Map.of());
        return r.tasks.get(0).taskId;
    }

    private void addCandidateUser(String taskId, String userId) {
        jdbc.update("insert into act_ru_identitylink (ID_, REV_, USER_ID_, TYPE_, TASK_ID_, PROC_INST_ID_)"
                        + " select ?, 1, ?, 'candidate', ?, PROC_INST_ID_ from act_ru_task where ID_ = ?",
                uuid(), userId, taskId, taskId);
    }

    private String newUser(String name) {
        String id = "TUSR-" + uuid().substring(0, 8);
        jdbc.update("insert into sys_user (ID, USERNAME, REALNAME) values (?,?,?)", id, id, name);
        return id;
    }

    private String newDeployedDefinition() {
        String suffix = uuid().substring(0, 8);
        String defId = "TDEF-" + suffix;
        String versionId = "TVER-" + suffix;
        jdbc.update("insert into bpm_definition (DEFID, SUBJECT, DISABLESTATUS, MAXVERSION)"
                + " values (?,?,?,?)", defId, "L3查询测试", "1", 1L);
        jdbc.update("insert into bpm_definition_version"
                        + " (VERSIONID, VERSION, DEFID, DEPLOYSTATUS, DEFXML, ACTDEFID, ACTDEFKEY, DISABLESTATUS)"
                        + " values (?,?,?,?,?,?,?,?)",
                versionId, "1", defId, "1", BPMN, "actdef-q-" + suffix, "l3-query", "1");
        return versionId;
    }

    private static List<String> taskIds(List<Map<String, Object>> rows) {
        return rows.stream().map(r -> str(r.get("taskId"))).toList();
    }

    private static List<String> rowsPid(List<Map<String, Object>> rows) {
        return rows.stream().map(r -> str(r.get("processInstanceId"))).toList();
    }

    private static String str(Object o) {
        return o == null ? null : String.valueOf(o);
    }

    private static String uuid() {
        return UUID.randomUUID().toString();
    }
}
