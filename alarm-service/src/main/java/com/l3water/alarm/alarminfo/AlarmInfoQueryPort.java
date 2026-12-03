package com.l3water.alarm.alarminfo;

import java.util.List;
import java.util.Map;

public interface AlarmInfoQueryPort {

    List<Map<String, Object>> selectByMaxTime();
}
