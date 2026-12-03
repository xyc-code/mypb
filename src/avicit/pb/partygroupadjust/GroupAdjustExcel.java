package avicit.pb.partygroupadjust;

import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.io.InputStream;
import java.util.*;

import static avicit.pb.partygroupadjust.GroupAdjustService.*;

final class GroupAdjustExcel {
    private static final String[] DETAIL_KEYS = {"GROUP_NAME", "EMPLOYEE_CODE", "LEADER_NAME", "MEMBER_COUNT", "LEADER_JOB",
            "DEPARTMENT_NAME", "PARTY_YEARS", "REASON"};
    private static final String[] DETAIL_HEADERS = {"党小组名称", "党小组长工号", "党小组长姓名", "本党小组人数", "党小组长职务",
            "所在科室（班组）", "党小组长党龄", "调整原因"};

    private GroupAdjustExcel() {}

    static List<Map<String, Object>> read(InputStream input) throws Exception {
        Workbook book = WorkbookFactory.create(input);
        try {
            Sheet sheet = book.getSheetAt(0);
            DataFormatter formatter = new DataFormatter();
            Row header = sheet.getRow(0);
            Map<String, Integer> columns = new HashMap<>();
            require(header != null, "Excel 缺少表头");
            for (Cell cell : header) {
                String label = text(formatter.formatCellValue(cell));
                if (!label.isEmpty()) require(columns.put(label, cell.getColumnIndex()) == null, "Excel 表头重复：" + label);
            }
            require(columns.containsKey(DETAIL_HEADERS[0]), "请使用党小组调整明细模板");
            List<Map<String, Object>> rows = new ArrayList<>();
            for (int line = 1; line <= sheet.getLastRowNum(); line++) {
                Row row = sheet.getRow(line);
                if (row == null) continue;
                Map<String, Object> item = new LinkedHashMap<>();
                boolean present = false;
                for (int i = 0; i < DETAIL_HEADERS.length; i++) {
                    Integer column = columns.get(DETAIL_HEADERS[i]);
                    Cell cell = column == null ? null : row.getCell(column);
                    String value = cell == null ? "" : text(formatter.formatCellValue(cell));
                    present |= !value.isEmpty();
                    item.put(DETAIL_KEYS[i], value);
                }
                if (present) {
                    item.put("ROW_NO", line + 1);
                    rows.add(item);
                }
            }
            require(!rows.isEmpty(), "Excel 中没有党小组明细");
            return rows;
        } finally {
            if (book instanceof XSSFWorkbook) ((XSSFWorkbook) book).getPackage().revert();
        }
    }

    static void template(Workbook book) {
        Sheet sheet = book.createSheet("调整明细");
        write(sheet, DETAIL_HEADERS, DETAIL_KEYS, Collections.emptyList());
        CellStyle textStyle = book.createCellStyle();
        textStyle.setDataFormat(book.getCreationHelper().createDataFormat().getFormat("@"));
        sheet.setDefaultColumnStyle(1, textStyle);
    }

    static void export(Workbook book, List<Map<String, Object>> applications, List<Map<String, Object>> details) {
        write(book.createSheet("申请"), new String[]{"申请编号", "党支部名称", "支委会记录", "会议日期", "调整党小组", "调整党小组长",
                        "流程当前步骤", "流程状态", "流程当前处理人", "拟稿时间"},
                new String[]{"ID", "PARTY_NAME", "MEETING_NAME", "MEETING_DATE", "GROUP_ACTION", "LEADER_ACTION",
                        "ACTIVITYALIAS_", "ADJUST_STATE", "ASSIGNEENAMES_", "CREATED_AT"}, applications);
        String[] headers = new String[DETAIL_HEADERS.length + 2];
        String[] keys = new String[DETAIL_KEYS.length + 2];
        headers[0] = "申请编号";
        headers[1] = "序号";
        keys[0] = "ADJUST_ID";
        keys[1] = "ROW_NO";
        System.arraycopy(DETAIL_HEADERS, 0, headers, 2, DETAIL_HEADERS.length);
        System.arraycopy(DETAIL_KEYS, 0, keys, 2, DETAIL_KEYS.length);
        write(book.createSheet("调整明细"), headers, keys, details);
    }

    static String label(Object value) {
        switch (text(value)) {
            case "create": return "成立";
            case "appoint": return "新任";
            case "cancel": return "取消";
            case "draft": return "拟稿";
            case "active": return "流转中";
            case "ended": return "已办结";
            case "terminated": return "已终止";
            case "suspended": return "已挂起";
            default: return text(value);
        }
    }

    private static void write(Sheet sheet, String[] headers, String[] keys, List<Map<String, Object>> rows) {
        Row header = sheet.createRow(0);
        Font font = sheet.getWorkbook().createFont();
        font.setBoldweight(Font.BOLDWEIGHT_BOLD);
        CellStyle style = sheet.getWorkbook().createCellStyle();
        style.setFont(font);
        for (int column = 0; column < headers.length; column++) {
            Cell cell = header.createCell(column);
            cell.setCellValue(headers[column]);
            cell.setCellStyle(style);
            sheet.setColumnWidth(column, (column == 0 ? 34 : 24) * 256);
        }
        sheet.createFreezePane(0, 1);
        int index = 1;
        for (Map<String, Object> data : rows) {
            Row row = sheet.createRow(index++);
            for (int column = 0; column < keys.length; column++) {
                String key = keys[column];
                Object value = data.get(key);
                Cell cell = row.createCell(column);
                if (value instanceof Number) cell.setCellValue(((Number) value).doubleValue());
                else cell.setCellValue(key.endsWith("_ACTION") || "ADJUST_STATE".equals(key) ? label(value) : text(value));
            }
        }
    }
}
