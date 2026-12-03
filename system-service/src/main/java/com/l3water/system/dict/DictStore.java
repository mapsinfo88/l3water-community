package com.l3water.system.dict;

import java.util.List;
import java.util.Map;

public interface DictStore {

    List<Map<String, Object>> listTypes();

    List<Map<String, Object>> listItems(String paramType);

    Map<String, String> options(String paramType);

    int insert(String paramType, String paramCode, String value, String paramDesc);

    int update(String paramType, String oldCode, String newCode, String value, String paramDesc);

    int delete(String paramType, String paramCode);

    boolean exists(String paramType, String paramCode);
}
