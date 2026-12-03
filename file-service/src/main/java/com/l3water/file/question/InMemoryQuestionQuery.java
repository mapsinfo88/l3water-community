package com.l3water.file.question;

import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

@Configuration
@Profile("test")
public class InMemoryQuestionQuery {

    @Bean
    public QuestionQueryPort inMemoryQuestionQueryPort() {
        return new Impl();
    }

    static class Impl implements QuestionQueryPort {

        private final List<Map<String, Object>> rows = new ArrayList<>();
        private final AtomicInteger idSeq = new AtomicInteger(1000);

        private Map<String, Object> toRow(Map<String, Object> q) {
            Map<String, Object> r = new LinkedHashMap<>();
            r.put("question_ID", q.get("questionId"));
            r.put("person_ID", q.get("personId"));
            r.put("question_Title", q.get("questionTitle"));
            r.put("question_State", q.get("questionState"));
            r.put("question_Type", q.get("questionType"));
            r.put("question_Result", q.get("questionResult"));
            r.put("question_Des", q.get("questionDes"));
            r.put("question_Time", q.get("questionTime"));
            r.put("pixel", q.get("pixel"));
            r.put("color", q.get("color"));
            r.put("shape", q.get("shape"));
            r.put("map_Param", q.get("mapParam"));
            r.put("user_name", "tester");
            return r;
        }

        @Override
        public synchronized int insertQuestion(Map<String, Object> q) {
            Map<String, Object> r = toRow(q);
            if (r.get("question_ID") == null) {
                r.put("question_ID", idSeq.incrementAndGet());
            }
            rows.add(r);
            return 1;
        }

        @Override
        public synchronized int insertSelective(Map<String, Object> q) {
            Map<String, Object> r = toRow(q);
            if (r.get("question_ID") == null) {
                r.put("question_ID", idSeq.incrementAndGet());
            }
            if (r.get("question_Time") == null) {
                r.put("question_Time", new Date());
            }
            rows.add(r);
            return 1;
        }

        @Override
        public synchronized int updateResultAndState(Integer questionId, String result, String state) {
            for (Map<String, Object> r : rows) {
                if (String.valueOf(questionId).equals(String.valueOf(r.get("question_ID")))) {
                    if (result != null) {
                        r.put("question_Result", result);
                    }
                    if (state != null) {
                        r.put("question_State", state);
                    }
                    return 1;
                }
            }
            return 0;
        }

        @Override
        public synchronized List<Map<String, Object>> selectByStateOrTime(String state, Date start, Date end) {
            List<Map<String, Object>> out = new ArrayList<>();
            for (Map<String, Object> r : rows) {
                if (state != null && !state.isEmpty()
                        && !state.equals(String.valueOf(r.get("question_State")))) {
                    continue;
                }
                if (!inRange(r, start, end)) {
                    continue;
                }
                out.add(new LinkedHashMap<>(r));
            }
            return out;
        }

        @Override
        public synchronized List<Map<String, Object>> countGroupByState(Date start, Date end) {
            Map<String, Long> counts = new LinkedHashMap<>();
            for (Map<String, Object> r : rows) {
                if (!inRange(r, start, end)) {
                    continue;
                }
                counts.merge(String.valueOf(r.get("question_State")), 1L, Long::sum);
            }
            List<Map<String, Object>> out = new ArrayList<>();
            counts.forEach((k, v) -> {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("Question_State", k);
                m.put("counts", v);
                out.add(m);
            });
            return out;
        }

        @Override
        public synchronized List<Map<String, Object>> selectPage(String state, Date start, Date end,
                                                                 int offset, int limit) {
            List<Map<String, Object>> all = selectByStateOrTime(state, start, end);
            List<Map<String, Object>> out = new ArrayList<>();
            for (int i = offset; i < all.size() && out.size() < limit; i++) {
                out.add(all.get(i));
            }
            return out;
        }

        @Override
        public synchronized long countByStateOrTime(String state, Date start, Date end) {
            return selectByStateOrTime(state, start, end).size();
        }

        private boolean inRange(Map<String, Object> r, Date start, Date end) {
            if (start == null || end == null) {
                return true;
            }
            Object t = r.get("question_Time");
            if (!(t instanceof Date)) {
                return true;
            }
            Date d = (Date) t;
            return !d.before(start) && !d.after(end);
        }
    }
}
