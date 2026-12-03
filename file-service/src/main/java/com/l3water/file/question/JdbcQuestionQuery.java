package com.l3water.file.question;

import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Conditional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import com.l3water.file.config.FileDbUrlPresentCondition;

@Component
@Conditional(FileDbUrlPresentCondition.class)
public class JdbcQuestionQuery implements QuestionQueryPort {

    private static final String COLS = "q.question_ID as question_ID, q.person_ID as person_ID,"
            + " q.question_Title as question_Title, q.question_State as question_State,"
            + " q.question_Type as question_Type, q.question_Result as question_Result,"
            + " q.question_Des as question_Des, q.question_Time as question_Time,"
            + " q.pixel as pixel, q.color as color, q.shape as shape, q.map_Param as map_Param,"

            + " (select u.USERNAME from SYS_USER u where u.ID = q.Person_ID limit 1) as user_name";

    private static final org.springframework.jdbc.core.RowMapper<Map<String, Object>> MAPPER = (rs, n) -> {
        Map<String, Object> m = new LinkedHashMap<>();
        java.sql.ResultSetMetaData md = rs.getMetaData();
        for (int i = 1; i <= md.getColumnCount(); i++) {
            m.put(md.getColumnLabel(i), rs.getObject(i));
        }
        return m;
    };

    private final JdbcTemplate jdbc;

    @Autowired
    public JdbcQuestionQuery(JdbcTemplate fileJdbcTemplate) {
        this.jdbc = fileJdbcTemplate;
    }

    @Override
    public int insertQuestion(Map<String, Object> q) {
        return jdbc.update("insert into question (Person_ID, Pixel, Color, Question_Title, Question_Type,"
                        + " Question_Des, Question_Time, Map_Param, Question_State)"
                        + " values (?,?,?,?,?,?,?,?,?)",
                q.get("personId"), q.get("pixel"), q.get("color"), q.get("questionTitle"),
                q.get("questionType"), q.get("questionDes"), q.get("questionTime"),
                q.get("mapParam"), q.get("questionState"));
    }

    @Override
    public int insertSelective(Map<String, Object> q) {

        return jdbc.update("insert into question (Question_ID, Person_ID, Question_Title, Question_State,"
                        + " Question_Type, Question_Result, Question_Des, Question_Time, Pixel, Color, Shape, Map_Param)"
                        + " values (?,?,?,?,?,?,?,?,?,?,?,?)",
                q.get("questionId"), q.get("personId"), q.get("questionTitle"), q.get("questionState"),
                q.get("questionType"), q.get("questionResult"), q.get("questionDes"), q.get("questionTime"),
                q.get("pixel"), q.get("color"), q.get("shape"), q.get("mapParam"));
    }

    @Override
    public int updateResultAndState(Integer questionId, String result, String state) {

        List<String> sets = new ArrayList<>();
        List<Object> args = new ArrayList<>();
        if (result != null) {
            sets.add("Question_Result = ?");
            args.add(result);
        }
        if (state != null) {
            sets.add("Question_State = ?");
            args.add(state);
        }
        if (sets.isEmpty()) {
            return 0;
        }
        args.add(questionId);
        return jdbc.update("update question set " + String.join(", ", sets) + " where Question_ID = ?", args.toArray());
    }

    @Override
    public List<Map<String, Object>> selectByStateOrTime(String state, Date start, Date end) {
        List<Object> args = new ArrayList<>();
        String where = buildWhere(state, start, end, args);
        return jdbc.query("select " + COLS + " from question q" + where
                + " order by q.Question_Time", MAPPER, args.toArray());
    }

    @Override
    public List<Map<String, Object>> countGroupByState(Date start, Date end) {
        List<Object> args = new ArrayList<>();
        StringBuilder sql = new StringBuilder("select Question_State, count(*) counts from question");
        if (start != null && end != null) {
            sql.append(" where Question_Time between ? and ?");
            args.add(new Timestamp(start.getTime()));
            args.add(new Timestamp(end.getTime()));
        }
        sql.append(" group by Question_State");
        return jdbc.query(sql.toString(), (rs, n) -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("Question_State", rs.getString(1));
            m.put("counts", rs.getLong(2));
            return m;
        }, args.toArray());
    }

    @Override
    public List<Map<String, Object>> selectPage(String state, Date start, Date end, int offset, int limit) {
        List<Object> args = new ArrayList<>();
        String where = buildWhere(state, start, end, args);
        args.add(limit);
        args.add(offset);
        return jdbc.query("select " + COLS + " from question q" + where
                + " order by q.Question_Time limit ? offset ?", MAPPER, args.toArray());
    }

    @Override
    public long countByStateOrTime(String state, Date start, Date end) {
        List<Object> args = new ArrayList<>();

        String where = buildWhere(state, start, end, args).replace("q.", "question.");
        Long n = jdbc.queryForObject("select count(*) from question" + where, Long.class, args.toArray());
        return n == null ? 0L : n;
    }

    private String buildWhere(String state, Date start, Date end, List<Object> args) {
        StringBuilder sb = new StringBuilder(" where 1=1");
        if (state != null && !state.isEmpty()) {
            sb.append(" and q.Question_State = ?");
            args.add(state);
        }
        if (start != null && end != null) {
            sb.append(" and q.Question_Time between ? and ?");
            args.add(new Timestamp(start.getTime()));
            args.add(new Timestamp(end.getTime()));
        }
        return sb.toString();
    }

}
