package com.l3water.monitor.service;

import com.l3water.monitor.query.MonitorQueryPort;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

@Service
public class MonitorAggregateService {

    private final MonitorQueryPort query;

    public MonitorAggregateService(MonitorQueryPort query) {
        this.query = query;
    }

    public Map<String, Object> selectMonitorAll(List<String> deviceTypes, List<List<String>> codeGroups) {
        Map<String, Object> returns = new LinkedHashMap<>();
        for (int i = 0; i < deviceTypes.size(); i++) {
            String type = deviceTypes.get(i).trim();
            List<String> codes = codeGroups.get(i);
            if (type.isEmpty() || codes.isEmpty()) {
                continue;
            }
            switch (type) {
                case "水厂" -> returns.put(type, codes.size() == 1
                        ? query.selectWorksByCode(codes.get(0))
                        : query.selectWorksByDeviceType(type));
                case "水源井" -> returns.put(type, codes.size() == 1
                        ? query.selectWaterCellsByTypeAndParentCode(type, codes.get(0))
                        : query.selectWaterCellsAll());
                case "加压站" -> returns.put(type, codes.size() == 1
                        ? query.selectCompStationMonitorByCode(codes.get(0))
                        : query.selectCompStationMonitorAll());
                case "监测点" -> returns.put(type,
                        query.selectPressPointByTypeAndParentCode(type, codes.get(0)));
                case "大用户" -> returns.put(type, query.selectBigUserMonitorByAreaIds(codes));
                default -> {

                }
            }
        }
        return returns;
    }

    public static List<List<String>> parseCodeGroups(String paras2, int expectedGroups) {
        List<List<String>> groups = new ArrayList<>();
        if (paras2 == null) {
            return groups;
        }
        for (String raw : paras2.split(",")) {
            List<String> codes = new ArrayList<>();
            for (String c : raw.split("/")) {
                String t = c.trim();
                if (!t.isEmpty()) {
                    codes.add(t);
                }
            }
            groups.add(codes);
        }
        return groups;
    }

    public static List<String> parseDeviceTypes(String paras) {
        List<String> types = new ArrayList<>();
        if (paras == null) {
            return types;
        }
        for (String raw : paras.split(",")) {
            String t = raw.trim();
            if (!t.isEmpty()) {
                types.add(t);
            }
        }
        return types;
    }
}
