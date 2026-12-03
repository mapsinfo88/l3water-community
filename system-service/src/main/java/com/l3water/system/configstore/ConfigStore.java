package com.l3water.system.configstore;

import java.util.List;
import java.util.Map;

public interface ConfigStore {

    List<Map<String, Object>> listAll();

    String getValue(String configKey);

    int updateValue(String configKey, String configValue, String updatedBy);
}
