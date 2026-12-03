package com.l3water.dispatch.work;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class WorkCompensationReplay {

    private static final Logger log = LoggerFactory.getLogger(WorkCompensationReplay.class);
    private static final ObjectMapper JSON = new ObjectMapper();

    private final WorkQueryPort db;
    private final WorkCompensationPort compensation;

    public WorkCompensationReplay(WorkQueryPort db, WorkCompensationPort compensation) {
        this.db = db;
        this.compensation = compensation;
    }

    public int replay(int limit) {
        List<WorkCompensationPort.Pending> rows = compensation.pending(limit);
        int ok = 0;
        for (WorkCompensationPort.Pending p : rows) {
            try {
                Map<String, Object> cols = columnsOf(p);
                if (cols == null) {
                    continue;
                }
                int n = db.updateRow(p.domain(), p.workId(), cols);
                if (n > 0) {
                    compensation.markDone(p.id());
                    ok++;
                } else {

                    compensation.markRetryFailed(p.id(), "补写影响 0 行（工单可能已不存在）");
                }
            } catch (RuntimeException e) {
                compensation.markRetryFailed(p.id(), String.valueOf(e.getMessage()));
                log.warn("补偿重放失败 id={} domain={} work={}", p.id(), p.domain(), p.workId(), e);
            }
        }
        if (!rows.isEmpty()) {
            log.info("补偿重放：待处理 {} 条，成功 {} 条", rows.size(), ok);
        }
        return ok;
    }

    private Map<String, Object> columnsOf(WorkCompensationPort.Pending p) {
        if (WorkCompensationPort.FORM_MARKER.equals(p.column())) {
            if (p.payload() == null || p.payload().isBlank()) {
                compensation.markRetryFailed(p.id(), "快照行为空，无法重放");
                return null;
            }
            try {
                return JSON.readValue(p.payload(), new TypeReference<Map<String, Object>>() { });
            } catch (Exception e) {
                compensation.markRetryFailed(p.id(), "快照 JSON 解析失败：" + e.getMessage());
                return null;
            }
        }
        if (p.column() == null || p.column().isBlank()) {
            compensation.markRetryFailed(p.id(), "台账缺少 SET_COLUMN，无法补写");
            return null;
        }
        Map<String, Object> cols = new LinkedHashMap<>();
        cols.put(p.column(), p.value());
        return cols;
    }
}
