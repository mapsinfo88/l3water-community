package com.l3water.file.question;

import java.util.Date;
import java.util.List;
import java.util.Map;

public interface QuestionQueryPort {

    int insertQuestion(Map<String, Object> q);

    int insertSelective(Map<String, Object> q);

    int updateResultAndState(Integer questionId, String result, String state);

    List<Map<String, Object>> selectByStateOrTime(String state, Date start, Date end);

    List<Map<String, Object>> countGroupByState(Date start, Date end);

    List<Map<String, Object>> selectPage(String state, Date start, Date end, int offset, int limit);

    long countByStateOrTime(String state, Date start, Date end);
}
