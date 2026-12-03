package com.l3water.monitor.query;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class PageData {

    private final long pageNo;
    private final long pageSize;
    private final long total;
    private final long pages;
    private final List<Map<String, Object>> dataList;

    public PageData(long pageNo, long pageSize, long total, List<Map<String, Object>> dataList) {
        this.pageNo = pageNo;
        this.pageSize = pageSize;
        this.total = total;
        this.pages = pageSize <= 0 ? 0 : (total + pageSize - 1) / pageSize;
        this.dataList = dataList;
    }

    public static PageData empty(long pageNo, long pageSize) {
        return new PageData(pageNo, pageSize, 0, List.of());
    }

    public Map<String, Object> toMap() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("pageNo", pageNo);
        m.put("pageSize", pageSize);
        m.put("total", total);
        m.put("pages", pages);
        m.put("dataList", dataList);
        return m;
    }
}
