package com.l3water.dispatch.work;

public enum WorkDomain {

    LEAK("workLeak", "work_leak", "demo_leak", "Leak_ID", "Event_ID", "测漏任务单"),
    EQUIP("workEquip", "work_equip", "demo_equip", "RepairForm_ID", "Event_ID", "设施维护任务单"),
    REPAIR("workRepair", "work_repair", "demo_repair", "Repair_ID", "Event_ID", "抢修任务单"),
    ILL_RUN_WATER("workIllRunWater", "work_illrunwater", "demo_water", "RiunWateForm_ID", "Event_ID", "违章跑水任务单"),
    LOCATION("workLocation", "work_location", "demo_locate", "Location_ID", "Event_ID", "漏点定位任务单"),
    WATER_SUPPLY("workWaterSupply", "work_watersupply", "demo_supply", "CutWater_ID", "Event_ID", "停水（供水）任务单");

    public final String path;

    public final String table;

    public final String demoKey;

    public final String pk;

    public final String eventColumn;

    public final String label;

    WorkDomain(String path, String table, String demoKey, String pk, String eventColumn, String label) {
        this.path = path;
        this.table = table;
        this.demoKey = demoKey;
        this.pk = pk;
        this.eventColumn = eventColumn;
        this.label = label;
    }

    public String resolveMappingKey(java.util.Set<String> mappingKeys) {
        if (mappingKeys.contains(demoKey)) {
            return demoKey;
        }
        return table;
    }

    public String versionId(WorkFlowProperties props) {
        return props.versionOf(this);
    }

    public static WorkDomain byPath(String path) {
        for (WorkDomain d : values()) {
            if (d.path.equals(path)) {
                return d;
            }
        }
        return null;
    }
}
