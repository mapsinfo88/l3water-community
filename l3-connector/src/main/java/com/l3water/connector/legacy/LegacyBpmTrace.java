package com.l3water.connector.legacy;

public final class LegacyBpmTrace {

    private LegacyBpmTrace() {
    }

    public static String instance() {
        return "select PROC_INST_ID_ processInstanceId, BUSINESS_KEY_ businessKey,"
                + " PROC_DEF_ID_ procDefId, NAME_ processName, START_USER_ID_ startUserId,"
                + " DELETE_REASON_ deleteReason,"
                + " DATE_FORMAT(START_TIME_,'%Y-%m-%d %H:%i:%s') startTime,"
                + " DATE_FORMAT(END_TIME_,'%Y-%m-%d %H:%i:%s') endTime"
                + " from act_hi_procinst where PROC_INST_ID_ = ?";
    }

    public static String tasks() {
        return "select ID_ taskId, NAME_ taskName, TASK_DEF_KEY_ taskDefKey, ASSIGNEE_ assignee,"
                + " DATE_FORMAT(START_TIME_,'%Y-%m-%d %H:%i:%s') startTime,"
                + " DATE_FORMAT(END_TIME_,'%Y-%m-%d %H:%i:%s') endTime,"
                + " DURATION_ duration, DELETE_REASON_ deleteReason"
                + " from act_hi_taskinst where PROC_INST_ID_ = ? order by START_TIME_ asc";
    }

    public static String activities() {
        return "select ACT_ID_ actId, ACT_NAME_ actName, ACT_TYPE_ actType,"
                + " DATE_FORMAT(START_TIME_,'%Y-%m-%d %H:%i:%s') startTime,"
                + " DATE_FORMAT(END_TIME_,'%Y-%m-%d %H:%i:%s') endTime"
                + " from act_hi_actinst where PROC_INST_ID_ = ? order by START_TIME_ asc, ACT_ID_ asc";
    }

    public static String currentActIds() {
        return "select ACT_ID_ actId from act_ru_execution where PROC_INST_ID_ = ?";
    }

    public static String variables() {
        return "select NAME_ name, TEXT_ value, TYPE_ type from act_ru_variable"
                + " where PROC_INST_ID_ = ? order by NAME_ asc";
    }
}
