package avicit.pb.partydues;

import java.io.InputStream;
import java.math.BigDecimal;
import java.util.*;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

/** Image 1 is the input contract. The five calculated values are never imported. */
public final class DuesExcel {
    public static final String[] HEADERS = {"序号", "党支部", "姓名", "身份证号", "岗位工资", "基础工资", "奖金", "工龄工资",
            "医疗保险", "大额医疗保险", "养老保险", "公积金", "企业年金", "失业保险"};
    public static final String[] AMOUNTS = {"POST_SALARY", "BASIC_SALARY", "BONUS", "SENIORITY_SALARY", "MEDICAL_INSURANCE",
            "LARGE_MEDICAL_INSURANCE", "PENSION_INSURANCE", "HOUSING_FUND", "ENTERPRISE_ANNUITY", "UNEMPLOYMENT_INSURANCE"};
    private DuesExcel() { }
    public static String text(Object value) { return value == null ? "" : value.toString().trim(); }
    public static void require(boolean condition, String message) { if (!condition) throw new IllegalArgumentException(message); }
    public static String bounded(Object value, int length, String label) {
        String s = text(value); require(s.length() <= length, label + "超出字段长度（" + length + "）"); return s;
    }
    public static BigDecimal amount(Object value, String label) {
        String raw = text(value);
        if (raw.isEmpty()) return null;
        try {
            BigDecimal number = new BigDecimal(raw).stripTrailingZeros();
            require(Math.max(0, number.scale()) <= 8 && number.precision() - number.scale() <= 16, label + "超出金额字段精度");
            return number;
        } catch (NumberFormatException ex) { throw new IllegalArgumentException(label + "应为数字"); }
    }
    public static Workbook template() {
        Workbook book = new XSSFWorkbook(); Sheet sheet = book.createSheet("党费计算");
        CellStyle text = book.createCellStyle(); text.setDataFormat(book.createDataFormat().getFormat("@"));
        Row header = sheet.createRow(0);
        for (int i = 0; i < HEADERS.length; i++) {
            header.createCell(i).setCellValue(HEADERS[i]);
            sheet.setColumnWidth(i, (i == 1 ? 36 : i == 3 ? 26 : 18) * 256);
            if (i < 4) sheet.setDefaultColumnStyle(i, text);
        }
        sheet.createFreezePane(4, 1); return book;
    }
    public static String value(Cell cell) {
        if (cell == null) return "";
        int type = cell.getCellType() == Cell.CELL_TYPE_FORMULA ? cell.getCachedFormulaResultType() : cell.getCellType();
        if (type == Cell.CELL_TYPE_BLANK) return "";
        if (type == Cell.CELL_TYPE_STRING) return cell.getStringCellValue().trim();
        if (type == Cell.CELL_TYPE_NUMERIC) {
            require(!DateUtil.isCellDateFormatted(cell), "此模板没有日期列，请填写文本或金额");
            return BigDecimal.valueOf(cell.getNumericCellValue()).stripTrailingZeros().toPlainString();
        }
        throw new IllegalArgumentException("单元格应为文本或数字，公式需有有效结果");
    }
    public static class Group {
        public final String partyName;
        public final List<Map<String, Object>> items = new ArrayList<Map<String, Object>>();
        public final List<Integer> rows = new ArrayList<Integer>();
        public String error = "";
        Group(String name) { partyName = name; }
    }
    public static List<Group> read(InputStream input) throws Exception {
        Workbook book = WorkbookFactory.create(input);
        try {
            require(book.getNumberOfSheets() > 0, "工作簿没有数据页");
            Sheet sheet = book.getSheetAt(0); Row header = sheet.getRow(0);
            for (int i = 0; i < HEADERS.length; i++)
                require(header != null && HEADERS[i].equals(value(header.getCell(i))), "第" + (i + 1) + "列表头应为“" + HEADERS[i] + "”，请使用党费计算导入模板");
            Map<String, Group> groups = new LinkedHashMap<String, Group>();
            for (int index = 1; index <= sheet.getLastRowNum(); index++) {
                Row row = sheet.getRow(index); if (row == null) continue;
                boolean blank = true;
                for (int i = 0; i < HEADERS.length; i++) {
                    Cell cell = row.getCell(i);
                    if (cell != null && cell.getCellType() != Cell.CELL_TYPE_BLANK
                            && !(cell.getCellType() == Cell.CELL_TYPE_STRING && cell.getStringCellValue().trim().isEmpty())) blank = false;
                }
                if (blank) continue;
                String name;
                try { name = value(row.getCell(1)); } catch (IllegalArgumentException ex) { name = ""; }
                String key = name.isEmpty() ? "#missing-row-" + index : name;
                Group group = groups.get(key);
                if (group == null) { group = new Group(name); groups.put(key, group); }
                group.rows.add(index + 1);
                try {
                    require(!name.isEmpty(), "党支部不能为空");
                    Map<String, Object> item = new LinkedHashMap<String, Object>();
                    item.put("MEMBER_NAME", bounded(value(row.getCell(2)), 100, "姓名"));
                    Cell identity = row.getCell(3); String identityText = value(identity);
                    int identityType = identity == null ? Cell.CELL_TYPE_BLANK : identity.getCellType() == Cell.CELL_TYPE_FORMULA
                            ? identity.getCachedFormulaResultType() : identity.getCellType();
                    require(identityType != Cell.CELL_TYPE_NUMERIC || identityText.length() <= 15, "身份证号请按文本填写，避免Excel丢失精度");
                    item.put("IDENTITY_NO", bounded(identityText, 50, "身份证号"));
                    for (int i = 0; i < AMOUNTS.length; i++) item.put(AMOUNTS[i], amount(value(row.getCell(i + 4)), HEADERS[i + 4]));
                    group.items.add(item);
                } catch (IllegalArgumentException ex) {
                    if (group.error.isEmpty()) group.error = "第" + (index + 1) + "行：" + ex.getMessage();
                }
            }
            require(!groups.isEmpty(), "文件没有可导入的数据");
            return new ArrayList<Group>(groups.values());
        } finally { if (book instanceof XSSFWorkbook) ((XSSFWorkbook) book).getPackage().close(); }
    }
}
