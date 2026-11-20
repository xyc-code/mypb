package avicit.pb.partydues;

import java.util.*;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.ss.util.WorkbookUtil;
import static avicit.pb.partydues.DuesExcel.*;

/** One saved master record per sheet; keep repeated branch/month records separate. */
public final class DuesExport {
    private static final String[] OUTPUTS = {"TAX_BASE", "INCOME_TAX", "DUES_BASE", "PAYABLE_DUES", "ACTUAL_DUES"};
    private static final String[] OUTPUT_LABELS = {"扣税基数", "个人所得税", "党费基数", "上交党费", "实交党费", "备注"};
    private final Workbook book;
    private final CellStyle header, number, integer, cents, tenth, identity, title;

    public DuesExport(Workbook book) {
        this.book = book;
        Font font = book.createFont(); font.setFontName("宋体"); font.setFontHeightInPoints((short) 11);
        number = book.createCellStyle(); number.setFont(font); number.setDataFormat(book.createDataFormat().getFormat("0.########"));
        integer = book.createCellStyle(); integer.cloneStyleFrom(number); integer.setDataFormat(book.createDataFormat().getFormat("0"));
        cents = book.createCellStyle(); cents.cloneStyleFrom(number); cents.setDataFormat(book.createDataFormat().getFormat("0.00"));
        tenth = book.createCellStyle(); tenth.cloneStyleFrom(number); tenth.setDataFormat(book.createDataFormat().getFormat("0.0"));
        identity = book.createCellStyle(); identity.cloneStyleFrom(number); identity.setDataFormat(book.createDataFormat().getFormat("@"));
        Font bold = book.createFont(); bold.setFontName("宋体"); bold.setFontHeightInPoints((short) 11); bold.setBoldweight(Font.BOLDWEIGHT_BOLD);
        header = book.createCellStyle(); header.setFont(bold); header.setAlignment(CellStyle.ALIGN_CENTER); header.setWrapText(true);
        header.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex()); header.setFillPattern(CellStyle.SOLID_FOREGROUND);
        title = book.createCellStyle(); title.cloneStyleFrom(header); title.setFillPattern(CellStyle.NO_FILL);
    }

    public void add(Map<String, Object> main, List<Map<String, Object>> items) {
        String name = WorkbookUtil.createSafeSheetName(text(main.get("PARTY_NAME")));
        if (name.trim().isEmpty()) name = "党支部";
        String candidate = name;
        for (int i = 2; book.getSheet(candidate) != null; i++) {
            String suffix = "_" + i;
            candidate = name.substring(0, Math.min(name.length(), 31 - suffix.length())) + suffix;
        }
        Sheet sheet = book.createSheet(candidate);
        Row heading = sheet.createRow(0); heading.setHeightInPoints(28);
        Cell cell = heading.createCell(0); cell.setCellStyle(title);
        cell.setCellValue(text(main.get("DUES_YEAR")) + "年" + text(main.get("DUES_MONTH")) + "月 " + text(main.get("PARTY_NAME")) + " 党费计算（金额单位：元）");
        sheet.addMergedRegion(new CellRangeAddress(0, 0, 0, 19));
        Row labels = sheet.createRow(1); labels.setHeightInPoints(30);
        for (int i = 0; i < 20; i++) {
            cell = labels.createCell(i); cell.setCellValue(i < HEADERS.length ? HEADERS[i] : OUTPUT_LABELS[i - HEADERS.length]); cell.setCellStyle(header);
            sheet.setColumnWidth(i, (i == 1 || i == 19 ? 36 : i == 3 ? 26 : 16) * 256);
        }
        int index = 2;
        for (Map<String, Object> item : items) {
            Row row = sheet.createRow(index++);
            row.createCell(0).setCellValue(index - 2); row.createCell(1).setCellValue(text(main.get("PARTY_NAME")));
            row.createCell(2).setCellValue(text(item.get("MEMBER_NAME")));
            cell = row.createCell(3); cell.setCellStyle(identity); cell.setCellValue(text(item.get("IDENTITY_NO")));
            for (int i = 4; i < 19; i++) {
                String field = i < 14 ? AMOUNTS[i - 4] : OUTPUTS[i - 14];
                cell = row.createCell(i);
                java.math.BigDecimal value = amount(item.get(field), field);
                CellStyle style = value != null && value.scale() <= 0 ? integer : number;
                cell.setCellStyle(i == 15 || i == 17 ? cents : i == 18 ? tenth : style);
                if (value != null) cell.setCellValue(value.doubleValue());
            }
            row.createCell(19).setCellValue(text(item.get("REMARKS")));
        }
        sheet.createFreezePane(4, 2);
        sheet.setAutoFilter(new CellRangeAddress(1, Math.max(1, index - 1), 0, 19));
        sheet.getPrintSetup().setLandscape(true); sheet.setFitToPage(true); sheet.getPrintSetup().setFitWidth((short) 1); sheet.getPrintSetup().setFitHeight((short) 0);
    }
}
