package com.l3water.mobile.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.l3water.mobile.task.TaskMapInfo;
import com.l3water.mobile.task.TaskQueryPort;
import com.l3water.mobile.task.TaskSummary;

class TaskControllerTest {

    private final CapturingPort port = new CapturingPort();
    private final MockMvc mvc = MockMvcBuilders
            .standaloneSetup(new TaskController(port, 100, 20))
            .setControllerAdvice(new BusinessExceptionHandler())
            .build();

    @Test
    void keywordIsTrimmedBeforeQuery() throws Exception {
        mvc.perform(get("/mobile/tasks")
                        .requestAttr(BearerAuthFilter.ATTR_USER, "u-1")
                        .param("keyword", "  泵站  "))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        assertEquals("泵站", port.last.keyword());
    }

    @Test
    void blankKeywordBecomesNull() throws Exception {
        mvc.perform(get("/mobile/tasks")
                        .requestAttr(BearerAuthFilter.ATTR_USER, "u-1")
                        .param("keyword", "   "))
                .andExpect(status().isOk());

        assertNull(port.last.keyword());
    }

    @Test
    void keywordLongerThan50IsRejected() throws Exception {
        mvc.perform(get("/mobile/tasks")
                        .requestAttr(BearerAuthFilter.ATTR_USER, "u-1")
                        .param("keyword", "水".repeat(51)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1))
                .andExpect(jsonPath("$.msg").value("keyword 不能超过 50 字"));

        assertNull(port.last, "参数不合法时不应走到查询");
    }

    private static final class CapturingPort implements TaskQueryPort {

        private TaskQuery last;

        @Override
        public PageResult<TaskSummary> query(TaskQuery query) {
            this.last = query;
            return new PageResult<>(0, query.page(), query.size(), List.of());
        }

        @Override
        public boolean available() {
            return true;
        }

        @Override
        public TaskMapInfo mapInfo(String taskId) {
            return null;
        }
    }
}
