package com.l3water.dispatch.work;

import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Set;

public interface WorkQueryPort {

    Map<String, Object> selectRow(WorkDomain domain, String id);

    int updateRow(WorkDomain domain, String id, Map<String, Object> cols);

    int insertRow(WorkDomain domain, Map<String, Object> cols);

    Set<String> columns(WorkDomain domain);

    default int columnLength(WorkDomain domain, String column) {
        return Integer.MAX_VALUE;
    }

    int updateEventAfterSend(String eventId, String sendType, Date sendTime);

    int updateEventFinishTime(String eventId, Date finishTime);

    int replaceCutWaterReasons(String cutWaterId, List<String> reasonTypes);

    int linkParent(WorkDomain parentDomain, String parentId, String childColumn, String childId);

    String nextBatchNum();

    int insertAttachment(Map<String, Object> attachment);

    List<String> attachmentsOf(String batchNum);
}
