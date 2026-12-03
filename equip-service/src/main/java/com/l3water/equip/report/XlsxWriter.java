package com.l3water.equip.report;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public final class XlsxWriter {

    private XlsxWriter() {
    }

    private static final int MAX_SHEET_NAME = 31;

    public static byte[] equipReport(String sheetName, List<Map<String, Object>> rows,
                                     List<Map<String, Object>> events) {
        List<List<Object>> data = new ArrayList<>();
        for (Map<String, Object> r : rows == null ? List.<Map<String, Object>>of() : rows) {

            List<Object> line = new ArrayList<>();
            line.add(firstNonNull(r.get("realName"), r.get("userName")));
            line.add(r.get("deptName"));
            line.add(r.get("planMonth"));
            line.add(r.get("totalTasks"));
            line.add(r.get("finishedTasks"));
            line.add(r.get("unfinishedTasks"));
            line.add(r.get("planFinishRate"));
            line.add(lineNames(r.get("lines")));
            data.add(line);
        }
        return write(sheetName,
                List.of("员工姓名", "所属部门", "报告周期（月）", "任务总数",
                        "已完成", "未完成", "计划完成率（%）", "设施维护线路"),
                data,
                List.of("上报时间", "事件地址", "事件描述"),
                eventRows(events));
    }

    private static List<List<Object>> eventRows(List<Map<String, Object>> events) {
        List<List<Object>> data = new ArrayList<>();
        for (Map<String, Object> e : events == null ? List.<Map<String, Object>>of() : events) {
            List<Object> line = new ArrayList<>();
            line.add(text(e.get("eventTime")));
            line.add(text(e.get("eventAddr")));
            line.add(text(e.get("eventDes")));
            data.add(line);
        }
        return data;
    }

    private static String text(Object v) {
        return v == null ? null : String.valueOf(v);
    }

    @SuppressWarnings("unchecked")
    private static String lineNames(Object lines) {
        if (!(lines instanceof List<?> list) || list.isEmpty()) {
            return null;
        }
        List<String> names = new ArrayList<>();
        for (Object o : list) {
            if (o instanceof Map<?, ?> m) {
                Object n = ((Map<String, Object>) m).get("lineName");
                if (n != null && !String.valueOf(n).isBlank()) {
                    names.add(String.valueOf(n));
                }
            }
        }
        return names.isEmpty() ? null : String.join("、", names);
    }

    private static Object firstNonNull(Object a, Object b) {
        return a != null ? a : b;
    }

    public static byte[] write(String sheetName, List<String> headers, List<List<Object>> rows,
                               List<String> secondHeaders, List<List<Object>> secondRows) {
        String sheet = sanitizeSheetName(sheetName == null || sheetName.isBlank()
                ? "Sheet1" : sheetName);
        ByteArrayOutputStream out = new ByteArrayOutputStream(8192);
        try (ZipOutputStream zip = new ZipOutputStream(out, StandardCharsets.UTF_8)) {
            put(zip, "[Content_Types].xml", CONTENT_TYPES);
            put(zip, "_rels/.rels", ROOT_RELS);
            put(zip, "xl/workbook.xml", workbook(sheet));
            put(zip, "xl/_rels/workbook.xml.rels", WORKBOOK_RELS);
            put(zip, "xl/worksheets/sheet1.xml",
                    sheetXml(headers, rows, secondHeaders, secondRows));
        } catch (java.io.IOException e) {

            throw new IllegalStateException("生成 xlsx 失败：" + e.getMessage(), e);
        }
        return out.toByteArray();
    }

    private static void put(ZipOutputStream zip, String name, String content)
            throws java.io.IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(content.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }

    private static String sanitizeSheetName(String raw) {
        String s = raw.replaceAll("[\\[\\]:*?/\\\\]", "_");
        return s.length() > MAX_SHEET_NAME ? s.substring(0, MAX_SHEET_NAME) : s;
    }

    private static String sheetXml(List<String> headers, List<List<Object>> rows,
                                   List<String> secondHeaders, List<List<Object>> secondRows) {
        StringBuilder sb = new StringBuilder(1024);
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
                .append("<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">")
                .append("<sheetData>");
        int rowNo = 1;
        row(sb, rowNo++, headers);
        for (List<Object> r : rows == null ? List.<List<Object>>of() : rows) {
            row(sb, rowNo++, r);
        }
        boolean hasSecond = (secondHeaders != null && !secondHeaders.isEmpty())
                || (secondRows != null && !secondRows.isEmpty());
        if (hasSecond) {

            rowNo++;
            row(sb, rowNo++, secondHeaders == null ? List.of() : secondHeaders);
            for (List<Object> r : secondRows == null ? List.<List<Object>>of() : secondRows) {
                row(sb, rowNo++, r);
            }
        }
        sb.append("</sheetData></worksheet>");
        return sb.toString();
    }

    private static void row(StringBuilder sb, int rowNo, List<?> cells) {
        sb.append("<row r=\"").append(rowNo).append("\">");
        for (int i = 0; i < cells.size(); i++) {
            Object v = cells.get(i);
            if (v == null) {
                continue;
            }
            String ref = colName(i) + rowNo;
            if (v instanceof Number n) {

                sb.append("<c r=\"").append(ref).append("\"><v>")
                        .append(n).append("</v></c>");
            } else {
                sb.append("<c r=\"").append(ref).append("\" t=\"inlineStr\"><is><t>")
                        .append(escape(String.valueOf(v)))
                        .append("</t></is></c>");
            }
        }
        sb.append("</row>");
    }

    private static String colName(int index) {
        StringBuilder s = new StringBuilder(3);
        int i = index;
        while (i >= 0) {
            s.insert(0, (char) ('A' + (i % 26)));
            i = i / 26 - 1;
        }
        return s.toString();
    }

    private static String escape(String raw) {
        StringBuilder sb = new StringBuilder(raw.length() + 16);
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            switch (c) {
                case '&' -> sb.append("&amp;");
                case '<' -> sb.append("&lt;");
                case '>' -> sb.append("&gt;");
                case '"' -> sb.append("&quot;");
                case '\'' -> sb.append("&apos;");
                default -> {

                    if (c >= 0x20 || c == '\t' || c == '\n' || c == '\r') {
                        sb.append(c);
                    }
                }
            }
        }
        return sb.toString();
    }

    private static String workbook(String sheet) {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                + "<workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\""
                + " xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\">"
                + "<sheets><sheet name=\"" + escape(sheet) + "\" sheetId=\"1\" r:id=\"rId1\"/></sheets>"
                + "</workbook>";
    }

    private static final String CONTENT_TYPES = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
            + "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">"
            + "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>"
            + "<Default Extension=\"xml\" ContentType=\"application/xml\"/>"
            + "<Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/>"
            + "<Override PartName=\"/xl/worksheets/sheet1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>"
            + "</Types>";

    private static final String ROOT_RELS = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
            + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
            + "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"xl/workbook.xml\"/>"
            + "</Relationships>";

    private static final String WORKBOOK_RELS = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
            + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
            + "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet1.xml\"/>"
            + "</Relationships>";

    public static Map<String, Object> row(Object... kv) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i + 1 < kv.length; i += 2) {
            m.put(String.valueOf(kv[i]), kv[i + 1]);
        }
        return m;
    }
}
