package com.l3water.system.alarmsetting;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

public interface AlarmSettingQueryPort {

    Map<String, Object> selectById(Integer settingId);

    int insert(Map<String, Object> a);

    int updateSelective(Map<String, Object> a);

    int deleteByIds(List<Integer> ids);

    java.util.Set<String> columns();

    List<Map<String, Object>> selectAll();

    void reset();
}
