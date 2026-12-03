package com.l3water.dispatch.report;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.util.LinkedHashMap;
import java.util.Map;
import org.apache.poi.hssf.usermodel.HSSFWorkbook;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.junit.jupiter.api.Test;

class MonthReportXlsTest {

    @Test
    void repairTemplatePlaceholdersAreReplaced() throws Exception {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("totalCount1", 106);
        data.put("countByDiameter1", 40);
        data.put("countByMateial", 12);
        data.put("countByMateia2", 7);
        data.put("countByReason1", 1);
        data.put("countByReason9", 5);

        byte[] xls = MonthReportXls.fill("/report/templateQX.xls", data);
        assertTrue(xls.length > 10000, "产物太小: " + xls.length);
        assertEquals((byte) 0xD0, xls[0]);
        assertEquals((byte) 0xCF, xls[1]);

        String all = dump(xls);
        assertFalse(all.contains("${"), "仍有未替换的占位符: " + around(all, "${"));

        assertTrue(all.contains("106"), "totalCount1 未写入: " + around(all, "countByReason9"));
    }

    @Test
    void stopWaterTemplatePlaceholdersAreReplaced() throws Exception {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("totalCount1", 70);
        data.put("totalCount2", 55);
        data.put("countByArea1", 9);
        data.put("countByReason1", 3);

        byte[] xls = MonthReportXls.fill("/report/templateTS.xls", data);
        String all = dump(xls);
        assertFalse(all.contains("${"), "仍有未替换的占位符: " + around(all, "${"));
        assertTrue(all.contains("70"), "totalCount1 未写入");
    }

    @Test
    void missingKeyBecomesEmptyLikeLegacy() throws Exception {

        byte[] xls = MonthReportXls.fill("/report/templateQX.xls", new LinkedHashMap<>());
        String all = dump(xls);
        assertFalse(all.contains("${"), "缺键时应替换为空串: " + around(all, "${"));
    }

    private static String dump(byte[] xls) throws Exception {
        StringBuilder sb = new StringBuilder();
        try (HSSFWorkbook wb = new HSSFWorkbook(new ByteArrayInputStream(xls))) {
            for (int s = 0; s < wb.getNumberOfSheets(); s++) {
                Sheet sheet = wb.getSheetAt(s);
                for (Row row : sheet) {
                    for (Cell cell : row) {
                        if (cell.getCellTypeEnum() == CellType.STRING) {
                            sb.append(cell.getStringCellValue()).append('\n');
                        }
                    }
                }
            }
        }
        return sb.toString();
    }

    private static String around(String text, String needle) {
        int i = text.indexOf(needle);
        if (i < 0) {
            return "";
        }
        return text.substring(Math.max(0, i - 40), Math.min(text.length(), i + 60));
    }
}
