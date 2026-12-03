package com.l3water.dispatch.report;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.apache.poi.hssf.usermodel.HSSFWorkbook;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;

public final class MonthReportXls {

    private static final Pattern PH = Pattern.compile("\\$\\{(\\w+)\\}");

    private MonthReportXls() {
    }

    public static byte[] fill(String template, Map<String, Object> data) throws IOException {
        try (InputStream in = MonthReportXls.class.getResourceAsStream(template)) {
            if (in == null) {
                throw new IOException("月报模板缺失: " + template);
            }

            try (Workbook wb = new HSSFWorkbook(in);
                 ByteArrayOutputStream out = new ByteArrayOutputStream(8192)) {
                for (int s = 0; s < wb.getNumberOfSheets(); s++) {
                    Sheet sheet = wb.getSheetAt(s);
                    for (Row row : sheet) {
                        for (Cell cell : row) {
                            if (cell.getCellTypeEnum() != CellType.STRING) {
                                continue;
                            }
                            String text = cell.getStringCellValue();
                            if (text == null || !text.contains("${")) {
                                continue;
                            }
                            cell.setCellValue(replace(text, data));
                        }
                    }
                }
                wb.write(out);
                return out.toByteArray();
            }
        }
    }

    private static String replace(String text, Map<String, Object> data) {
        Matcher m = PH.matcher(text);
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            Object v = data.get(m.group(1));

            m.appendReplacement(sb, Matcher.quoteReplacement(v == null ? "" : String.valueOf(v)));
        }
        m.appendTail(sb);
        return sb.toString();
    }
}
