package com.l3water.file.web;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import jakarta.servlet.http.HttpServletRequest;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.l3water.file.question.QuestionQueryPort;

@RestController
public class QuestionController {

    private static final Logger log = LoggerFactory.getLogger(QuestionController.class);

    private static final int SUCCESS = 0;
    private static final int FAILED = 1;

    private final QuestionQueryPort query;

    public QuestionController(QuestionQueryPort query) {
        this.query = query;
    }

    @PostMapping({"/question/insertQuestion", "/question/insertQuestion.do", "/question/insertQuestion.mvc"})
    public Object insertQuestion(HttpServletRequest req, @RequestParam Map<String, String> p) {
        try {
            Map<String, Object> q = new LinkedHashMap<>();
            q.put("personId", userId(req, p));
            q.put("pixel", intOf(p.get("pixel")));
            q.put("color", p.get("color"));
            q.put("questionTitle", firstNonNull(p.get("question_Title"), p.get("questionTitle")));
            q.put("questionType", firstNonNull(p.get("question_Type"), p.get("questionType")));
            q.put("questionDes", firstNonNull(p.get("question_Des"), p.get("questionDes")));
            q.put("questionTime", new Date());
            q.put("mapParam", firstNonNull(p.get("map_Param"), p.get("mapParam")));

            q.put("questionState", "未处理");
            int n = query.insertQuestion(q);
            return n > 0 ? ok(null) : fail();
        } catch (Exception e) {
            log.warn("insertQuestion 失败：{}", e.getMessage());
            return fail();
        }
    }

    @PostMapping({"/question/insertSelective", "/question/insertSelective.do", "/question/insertSelective.mvc"})
    public Object insertSelective(@RequestParam Map<String, String> p) {
        try {
            Map<String, Object> q = new LinkedHashMap<>();
            q.put("questionId", longOf(firstNonNull(p.get("question_ID"), p.get("questionId"))));
            q.put("personId", firstNonNull(p.get("person_ID"), p.get("personId")));
            q.put("questionTitle", firstNonNull(p.get("question_Title"), p.get("questionTitle")));
            q.put("questionState", firstNonNull(p.get("question_State"), p.get("questionState")));
            q.put("questionType", firstNonNull(p.get("question_Type"), p.get("questionType")));
            q.put("questionResult", firstNonNull(p.get("question_Result"), p.get("questionResult")));
            q.put("questionDes", firstNonNull(p.get("question_Des"), p.get("questionDes")));
            q.put("questionTime", parseTime(firstNonNull(p.get("question_Time"), p.get("questionTime"))));
            q.put("pixel", intOf(p.get("pixel")));
            q.put("color", p.get("color"));
            q.put("shape", p.get("shape"));
            q.put("mapParam", firstNonNull(p.get("map_Param"), p.get("mapParam")));
            int n = query.insertSelective(q);
            return n > 0 ? ok(null) : fail();
        } catch (Exception e) {
            log.warn("insertSelective 失败：{}", e.getMessage());
            return fail();
        }
    }

    @PostMapping({"/question/updateQuestionByQuestion_ID", "/question/updateQuestionByQuestion_ID.do",
            "/question/updateQuestionByQuestion_ID.mvc"})
    public Object updateQuestionByQuestion_ID(@RequestParam Map<String, String> p) {
        try {
            Integer id = intOf(firstNonNull(p.get("question_ID"), p.get("questionId")));
            String result = firstNonNull(p.get("question_Result"), p.get("questionResult"));
            String state = firstNonNull(p.get("question_State"), p.get("questionState"));
            if (id == null) {
                return fail("question_ID 不能为空");
            }
            query.updateResultAndState(id, result, state);

            return ok(null);
        } catch (Exception e) {
            log.warn("updateQuestionByQuestion_ID 失败：{}", e.getMessage());
            return fail();
        }
    }

    @RequestMapping({"/question/selectQuestionByStateOrTime", "/question/selectQuestionByStateOrTime.do",
            "/question/selectQuestionByStateOrTime.mvc"})
    public Object selectQuestionByStateOrTime(@RequestParam Map<String, String> p) {
        try {
            Date[] range = parseRange(p);
            if (range == null) {
                return fail("时间格式转换发生异常！");
            }
            List<Map<String, Object>> list = query.selectByStateOrTime(
                    p.get("state"), range[0], range[1]);
            return ok(list);
        } catch (Exception e) {
            log.warn("selectQuestionByStateOrTime 失败：{}", e.getMessage());
            return fail();
        }
    }

    @RequestMapping({"/question/selectCountsGroupByStateOrTime", "/question/selectCountsGroupByStateOrTime.do",
            "/question/selectCountsGroupByStateOrTime.mvc"})
    public Object selectCountsGroupByStateOrTime(@RequestParam Map<String, String> p) {
        try {
            Date[] range = parseRange(p);
            if (range == null) {
                return fail("时间格式转换发生异常！");
            }
            return ok(query.countGroupByState(range[0], range[1]));
        } catch (Exception e) {
            log.warn("selectCountsGroupByStateOrTime 失败：{}", e.getMessage());
            return fail();
        }
    }

    @RequestMapping({"/question/selectQuestionByStateOrTimePage", "/question/selectQuestionByStateOrTimePage.do",
            "/question/selectQuestionByStateOrTimePage.mvc"})
    public Object selectQuestionByStateOrTimePage(@RequestParam Map<String, String> p) {
        try {
            Date[] range = parseRange(p);
            if (range == null) {
                return fail("时间格式转换发生异常！");
            }
            int pageNo = intOf(p.get("pageNo")) == null ? 1 : intOf(p.get("pageNo"));
            Integer sizeRaw = intOf(firstNonNull(p.get("PageSize"), p.get("pageSize")));
            int pageSize = sizeRaw == null ? 10 : sizeRaw;
            if (pageNo < 1) {
                pageNo = 1;
            }
            if (pageSize < 1) {
                pageSize = 10;
            }
            String state = p.get("state");
            long total = query.countByStateOrTime(state, range[0], range[1]);
            List<Map<String, Object>> data = query.selectPage(state, range[0], range[1],
                    (pageNo - 1) * pageSize, pageSize);

            Map<String, Object> page = new LinkedHashMap<>();
            page.put("dataList", data);
            page.put("pageNo", pageNo);
            page.put("pageSize", pageSize);
            page.put("total", total);
            page.put("pages", pageSize == 0 ? 0 : (total + pageSize - 1) / pageSize);
            return ok(page);
        } catch (Exception e) {
            log.warn("selectQuestionByStateOrTimePage 失败：{}", e.getMessage());
            return fail();
        }
    }

    private static Map<String, Object> ok(Object data) {
        return envelope(SUCCESS, "", data);
    }

    private static Map<String, Object> fail() {
        return envelope(FAILED, "", null);
    }

    private static Map<String, Object> fail(String msg) {
        return envelope(FAILED, msg, null);
    }

    private static Map<String, Object> envelope(int code, String msg, Object data) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("code", code);
        m.put("msg", msg);
        m.put("data", data);
        return m;
    }

    private static Date[] parseRange(Map<String, String> p) throws Exception {
        String s = p.get("startTime");
        String e = p.get("endTime");
        if (s == null || s.isEmpty() || e == null || e.isEmpty()) {
            return new Date[] {null, null};
        }
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
        try {
            return new Date[] {f.parse(s), f.parse(e)};
        } catch (Exception ex) {
            return null;
        }
    }

    private static Date parseTime(String v) throws Exception {
        if (v == null || v.isEmpty()) {
            return null;
        }
        return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").parse(v);
    }

    private static String userId(HttpServletRequest req, Map<String, String> p) {
        Object u = req.getAttribute("l3.user");
        if (u != null) {
            return String.valueOf(u);
        }
        return p.get("userId");
    }

    private static String firstNonNull(String a, String b) {
        return a != null ? a : b;
    }

    private static Integer intOf(String v) {
        if (v == null || v.isEmpty()) {
            return null;
        }
        try {
            return Integer.valueOf(v.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static Long longOf(String v) {
        if (v == null || v.isEmpty()) {
            return null;
        }
        try {
            return Long.valueOf(v.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
