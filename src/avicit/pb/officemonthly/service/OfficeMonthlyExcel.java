package avicit.pb.officemonthly.service;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.PrintSetup;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFCellStyle;
import org.apache.poi.xssf.usermodel.XSSFColor;
import org.apache.poi.xssf.usermodel.XSSFFont;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import javax.servlet.http.HttpServletResponse;
import java.awt.Color;
import java.io.IOException;
import java.io.OutputStream;
import java.net.URLEncoder;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.StringJoiner;

import static avicit.pb.officemonthly.service.OfficeMonthlyData.text;

public final class OfficeMonthlyExcel {
    private OfficeMonthlyExcel() {}

    public static void write(HttpServletResponse response, String officeName, String month, String kind,
                             String cutoff, List<Map<String, Object>> plans) throws IOException {
        boolean plan = "plan".equals(kind);
        YearMonth ym = YearMonth.parse(month);
        String title = ym.getMonthValue() + (plan ? "月份工作计划" : "月份工作总结");
        String version = plan ? "正式计划" : "report".equals(kind) ? "正式报送版" : "实时汇总";
        String subtitle = officeName + "　" + ym.getYear() + "年　·　" + version + (text(cutoff).isEmpty() ? "" : "　截至 " + cutoff);
        String[] columns = plan ? new String[]{"工作类型", "公司季度要点", "里程碑", "工作内容", "承担人", "备注"}
                : new String[]{"工作类型", "工作内容", "承担人", "完成情况", "备注"};
        int[] widths = plan ? new int[]{20, 28, 26, 42, 19, 14} : new int[]{20, 43, 20, 47, 14};
        XSSFWorkbook book = new XSSFWorkbook();
        XSSFSheet sheet = book.createSheet(title);
        sheet.setDisplayGridlines(false);
        XSSFCellStyle header = style(book, 11, true, true, 0xFFFFFF, 0x9A3031);
        XSSFCellStyle group = style(book, 11, true, true, 0x852B2B, 0xFCF3EF);
        XSSFCellStyle body = style(book, 11, false, false, 0x24272D, 0xFFFFFF);
        XSSFCellStyle center = style(book, 11, false, true, 0x24272D, 0xFFFFFF);
        merged(sheet, 0, columns.length, title, 36, style(book, 18, true, true, 0x842629, 0));
        merged(sheet, 1, columns.length, subtitle, 26, style(book, 10, false, true, 0x545964, 0));
        Row headings = sheet.createRow(2);
        headings.setHeightInPoints(28);
        for (int c = 0; c < columns.length; c++) {
            sheet.setColumnWidth(c, widths[c] * 256);
            cell(headings, c, columns[c], header);
        }
        if (plans.isEmpty()) {
            merged(sheet, 3, columns.length, "本月没有正式计划", 44, center);
        }
        int start = 3;
        for (int i = 0; i < plans.size(); i++) {
            Row row = sheet.createRow(i + 3);
            String[] values = values(plans.get(i), plan);
            int lines = 1;
            for (int c = 0; c < values.length; c++) {
                String value = c == 0 && start != row.getRowNum() ? "" : values[c];
                cell(row, c, value, c == 0 ? group : c == columns.length - 1 ? center : body);
                lines = Math.max(lines, lines(value, widths[c]));
            }
            row.setHeightInPoints(Math.min(405, Math.max(34, 17 * lines + 10)));
            if (i + 1 == plans.size() || !values[0].equals(text(plans.get(i + 1).get("type")))) {
                if (start < row.getRowNum()) {
                    sheet.addMergedRegion(new CellRangeAddress(start, row.getRowNum(), 0, 0));
                }
                start = row.getRowNum() + 1;
            }
        }
        sheet.createFreezePane(1, 3);
        sheet.setRepeatingRows(CellRangeAddress.valueOf("1:3"));
        sheet.setHorizontallyCenter(true);
        sheet.setFitToPage(true);
        sheet.setAutobreaks(true);
        sheet.setMargin(Sheet.LeftMargin, 0.35);
        sheet.setMargin(Sheet.RightMargin, 0.35);
        PrintSetup print = sheet.getPrintSetup();
        print.setPaperSize(PrintSetup.A4_PAPERSIZE);
        print.setLandscape(true);
        print.setFitWidth((short) 1);
        print.setFitHeight((short) 0);
        sheet.getFooter().setCenter("第 &P 页 / 共 &N 页");
        book.setPrintArea(0, 0, columns.length - 1, 0, sheet.getLastRowNum());

        String file = officeName + ym.getYear() + "年" + title + (plan ? "" : "-" + version) + ".xlsx";
        String encoded = URLEncoder.encode(file, "UTF-8").replace("+", "%20");
        response.reset();
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setHeader("Content-Disposition", "attachment; filename=\"" + encoded + "\"; filename*=UTF-8''" + encoded);
        OutputStream out = response.getOutputStream();
        book.write(out);
        out.flush();
    }

    private static String[] values(Map<String, Object> item, boolean plan) {
        StringJoiner names = new StringJoiner("、");
        StringJoiner feedback = new StringJoiner("\n");
        StringJoiner missing = new StringJoiner("、");
        for (Map<String, Object> person : OfficeMonthlyData.<Object>list(item, "members")) {
            String name = text(person.get("name"));
            names.add(name);
            String progress = text(person.get("feedback"));
            if (progress.isEmpty()) missing.add(name);
            else feedback.add(progress);
        }
        if (missing.length() > 0) feedback.add("未报　" + missing);
        String type = text(item.get("type"));
        String content = text(item.get("content"));
        String remark = text(item.get("remark"));
        return plan ? new String[]{type, text(item.get("points")), text(item.get("milestone")), content, names.toString(), remark}
                : new String[]{type, content, names.toString(), feedback.toString(), remark};
    }

    private static int lines(String value, int width) {
        int count = 0;
        for (String line : value.split("\n", -1)) {
            int units = 0;
            for (int i = 0; i < line.length(); i++) units += line.charAt(i) < 128 ? 1 : 2;
            count += Math.max(1, (int) Math.ceil(units / (width * 0.8)));
        }
        return count;
    }

    private static void merged(XSSFSheet sheet, int index, int columns, String value, int height, CellStyle style) {
        Row row = sheet.createRow(index);
        row.setHeightInPoints(height);
        for (int c = 0; c < columns; c++) cell(row, c, c == 0 ? value : "", style);
        sheet.addMergedRegion(new CellRangeAddress(index, index, 0, columns - 1));
    }

    private static void cell(Row row, int column, String value, CellStyle style) {
        Cell cell = row.createCell(column);
        cell.setCellStyle(style);
        cell.setCellValue(value);
    }

    private static XSSFCellStyle style(XSSFWorkbook book, int size, boolean bold, boolean center, int ink, int fill) {
        XSSFFont font = book.createFont();
        font.setFontName("微软雅黑");
        font.setFontHeightInPoints((short) size);
        font.setBold(bold);
        font.setColor(new XSSFColor(new Color(ink)));
        XSSFCellStyle style = book.createCellStyle();
        style.setFont(font);
        style.setWrapText(true);
        style.setVerticalAlignment(CellStyle.VERTICAL_CENTER);
        style.setAlignment(center ? CellStyle.ALIGN_CENTER : CellStyle.ALIGN_LEFT);
        if (!center) style.setIndention((short) 1);
        if (fill != 0) {
            style.setFillForegroundColor(new XSSFColor(new Color(fill)));
            style.setFillPattern(CellStyle.SOLID_FOREGROUND);
            XSSFColor line = new XSSFColor(new Color(0xD4D1CE));
            style.setBorderLeft(CellStyle.BORDER_THIN);
            style.setBorderRight(CellStyle.BORDER_THIN);
            style.setBorderTop(CellStyle.BORDER_THIN);
            style.setBorderBottom(CellStyle.BORDER_THIN);
            style.setLeftBorderColor(line);
            style.setRightBorderColor(line);
            style.setTopBorderColor(line);
            style.setBottomBorderColor(line);
        }
        return style;
    }
}
