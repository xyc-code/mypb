package avicit.pb.partyscore;

import avicit.platform6.bpmreform.bpmbusiness.dto.FormSecurity;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.ModelAndView;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.net.URLEncoder;
import java.util.*;

import static avicit.pb.partyscore.ScoreRules.*;

@Controller
@RequestMapping("avicit/pb/partyscore")
public class ScoreController {
    private static final Logger LOG = LoggerFactory.getLogger(ScoreController.class);
    private static final String VIEW = "avicit/pb/partyscore/";
    private static final TypeReference<List<Map<String, Object>>> ITEMS = new TypeReference<List<Map<String, Object>>>() {};
    private static final TypeReference<Map<String, Object>> ITEM = new TypeReference<Map<String, Object>>() {};
    private static final String[] DETAIL_FIELDS = {"SCORE_YEAR", "PARTY_NAME", "SOURCE_TYPE", "CATEGORY", "RULE_NAME",
            "AWARD_LEVEL", "DEDUCTION", "POINTS", "EVENT_DATE_TEXT", "ITEM_NOTE", "DEPT_NAME", "SUBMITTED_DATE", "FLOW_STATE", "FLOW_STEP", "FLOW_HANDLER"};
    private static final String[] DETAIL_LABELS = {"考核年度", "基层党组织", "来源", "分类", "计分依据",
            "获奖级别", "加减分", "分值", "事项日期", "积分说明", "申报单位", "提交日期", "流程状态", "流程当前步骤", "流程当前处理人"};
    private static final String[] SUMMARY_FIELDS = {"SCORE_YEAR", "PARTY_NAME", "ADDED", "DEDUCTED", "NET"};
    private static final String[] SUMMARY_LABELS = {"考核年度", "基层党组织", "加分", "减分", "净分"};
    @Autowired private ScoreService scores;
    @Autowired private ScoreIndicators indicators;
    @Autowired private ScoreFlow flow;
    @Autowired private ScoreAccess access;
    private final ObjectMapper json = new ObjectMapper();

    @GetMapping({"/manage", "/selfManage"})
    public ModelAndView manage(HttpServletRequest request) {
        access.user(request);
        return new ModelAndView(VIEW + (request.getRequestURI().endsWith("/selfManage") ? "PartyScoreSelfManage" : "PartyScoreManage"));
    }

    @GetMapping("/summaryManage")
    public ModelAndView summaryManage(HttpServletRequest request) {
        access.user(request);
        return new ModelAndView(VIEW + "PartyScoreSummary");
    }

    @GetMapping({"/indicators", "/grants"})
    public ModelAndView grants(@RequestParam(value="source", defaultValue="") String source, HttpServletRequest request) {
        access.user(request);
        return new ModelAndView(VIEW + "PartyScoreIndicators", "office", OFFICE.equals(source));
    }

    @GetMapping({"/indicatorDetail", "/indicatorEdit"})
    public ModelAndView indicatorForm(@RequestParam(value="id", defaultValue="") String id,
                                      @RequestParam(value="source", defaultValue="") String source, HttpServletRequest request) {
        access.user(request);
        return new ModelAndView(VIEW + "PartyScoreIndicatorForm", "indicatorId", id)
                .addObject("readonly", request.getRequestURI().endsWith("/indicatorDetail"))
                .addObject("office", OFFICE.equals(source));
    }

    @GetMapping({"/edit", "/officeEdit", "/selfEdit"})
    public ModelAndView edit(@RequestParam(value="id", defaultValue="") String id, HttpServletRequest request) {
        try {
            Map<String, Object> draft = new LinkedHashMap<>(scores.draft(id, request));
            String source = id.isEmpty() ? (request.getRequestURI().endsWith("/selfEdit") ? SELF : OFFICE) : text(draft.get("SOURCE_TYPE"));
            draft.put("SOURCE_TYPE", source);
            return form(draft, (List<?>) draft.getOrDefault("items", Collections.emptyList()))
                    .addObject("draft", true).addObject("canEditApplicant", access.role(access.user(request), "平台管理员"));
        } catch (Exception ex) {
            return new ModelAndView(VIEW + "PartyScoreForm", "error", message(ex));
        }
    }

    @GetMapping("/open")
    public ModelAndView open(@RequestParam("id") String id, HttpServletRequest request) {
        Map<String, Object> row = visible(id, request);
        if (!text(row.get("MAIN_PROCESS_ID")).isEmpty()) return new ModelAndView(ScoreFlow.NATIVE + row.get("SCORE_ID"));
        String process = text(row.get("PROCESS_ID"));
        if (!process.isEmpty()) return new ModelAndView(ScoreFlow.NATIVE + id);
        try {
            return form(row, Collections.singletonList(row));
        } catch (Exception ex) {
            return new ModelAndView(VIEW + "PartyScoreForm", "error", message(ex));
        }
    }

    @GetMapping({"/form", "/officeForm", "/selfForm"})
    public ModelAndView workflow(@RequestParam("id") String id, HttpServletRequest request) {
        try {
            String user = access.user(request);
            String taskId = text(request.getParameter("taskId"));
            if (scores.hasOfficeProcess(id)) return officeWorkflow(id, taskId, user, request);
            Map<String, Object> row = scores.item(id);
            String source = text(row.get("SOURCE_TYPE"));
            String path = request.getRequestURI();
            require((!path.endsWith("/selfForm") || SELF.equals(source)) && (!path.endsWith("/officeForm") || OFFICE.equals(source)),
                    "请从相应的流程入口打开");
            Map<String, Object> task = taskId.isEmpty() ? null : flow.task(row, taskId, user, false);
            if (task == null) row = visible(id, request);
            Map<String, FormSecurity> fieldRules = task == null ? Collections.emptyMap() : flow.taskFields(task);
            Map<String, Object> display = new LinkedHashMap<>(row);
            for (String field : itemFields(source)) {
                if (shown(fieldRules.get(ScoreFlow.tag(field)))) continue;
                display.remove(field);
                if ("PARTY_ID".equals(field)) display.remove("PARTY_NAME");
                if ("RULE_ID".equals(field)) {
                    display.remove("RULE_NAME");
                    display.remove("BASIS");
                }
            }
            boolean showSource = shown(fieldRules.get("score-source"));
            boolean showYear = shown(fieldRules.get("score-form-year"));
            if (!showSource) display.remove("SOURCE_TYPE");
            Map<String, Object> recordedRule = scores.submittedRule(row);
            recordedRule.put("options", ruleOptions(recordedRule));
            if (!shown(fieldRules.get(ScoreFlow.tag("RULE_ID")))) recordedRule.clear();
            if (!showYear) display.remove("SCORE_YEAR");
            boolean review = flow.canReview(task);
            display.keySet().removeAll(Arrays.asList("RULE_NAME_AT_SUBMIT", "BASIS_AT_SUBMIT", "OPTIONS_AT_SUBMIT",
                    "MIN_AT_SUBMIT", "MAX_AT_SUBMIT", "DEDUCT_AT_SUBMIT", "EVENT_DATE", "DUPLICATE_ITEM_ID", "DUPLICATE_EXCLUDED"));
            return form(display, Collections.singletonList(display), source).addObject("nativeFlow", true)
                    .addObject("formCode", request.getRequestURI().endsWith("/form") ? ScoreFlow.FORM : ScoreFlow.formCode(text(row.get("SOURCE_TYPE"))))
                    .addObject("canReview", review)
                    .addObject("canLink", !review && task != null && ScoreFlow.FINAL.equals(task.get("ACTIVITY_NAME_")))
                    .addObject("recordedRule", json.writeValueAsString(recordedRule))
                    .addObject("hideSource", !showSource).addObject("hideYear", !showYear)
                    .addObject("taskId", task == null ? "" : taskId)
                    .addObject("fieldRules", json.writeValueAsString(fieldRules));
        } catch (Exception ex) {
            return new ModelAndView(VIEW + "PartyScoreForm", "error", message(ex));
        }
    }

    private ModelAndView officeWorkflow(String id, String taskId, String user, HttpServletRequest request) throws Exception {
        List<Map<String,Object>> rows;
        Map<String, FormSecurity> security = Collections.emptyMap();
        boolean canLink = false;
        boolean review = false;
        String process = scores.officeProcess(id);
        if (taskId.isEmpty() || flow.isCompletedOfficeTask(process, taskId)) {
            rows = scores.visibleItems(id, request);
            taskId = "";
        } else {
            Map<String,Object> task = flow.officeTask(process, taskId, user);
            rows = flow.officeItems(id, task);
            security = flow.taskFields(task);
            review = flow.canReview(task);
            canLink = !review && ScoreFlow.FINAL.equals(task.get("ACTIVITY_NAME_"));
        }
        require(!rows.isEmpty(), "申报不存在或不在当前数据授权范围内");
        Map<String,Object> header = new LinkedHashMap<>(rows.get(0));
        header.put("ID", id);
        for (Map<String,Object> row : rows) {
            for (String field : itemFields(OFFICE)) {
                if (shown(security.get(ScoreFlow.tag(field)))) continue;
                row.remove(field);
                if ("PARTY_ID".equals(field)) row.remove("PARTY_NAME");
                if ("RULE_ID".equals(field)) {
                    row.remove("RULE_NAME");
                    row.remove("BASIS");
                    row.remove("RULE_NAME_AT_SUBMIT");
                    row.remove("BASIS_AT_SUBMIT");
                }
            }
        }
        return form(header, rows, OFFICE).addObject("nativeFlow", true).addObject("officeProcess", true).addObject("canLink", canLink)
                .addObject("canReview", review)
                .addObject("formCode", ScoreFlow.formCode(OFFICE)).addObject("taskId", taskId)
                .addObject("hideYear", !shown(security.get("score-form-year")))
                .addObject("fieldRules", json.writeValueAsString(security));
    }

    private static boolean shown(FormSecurity rule) {
        return rule == null || !Integer.valueOf(0).equals(rule.getAccessibility());
    }

    private Map<String, Object> visible(String id, HttpServletRequest request) {
        List<Map<String, Object>> rows = scores.search(Collections.emptyMap(), request, id);
        require(rows.size() == 1, "明细不存在或不在当前数据授权范围内");
        return rows.get(0);
    }

    private ModelAndView form(Map<String, Object> main, List<?> items) throws Exception {
        return form(main, items, text(main.get("SOURCE_TYPE")));
    }

    private ModelAndView form(Map<String, Object> main, List<?> items, String source) throws Exception {
        int defaultYear = currentYear();
        List<Integer> years = new ArrayList<>();
        for (int value = defaultYear; value <= LAST_YEAR; value++) years.add(value);
        return new ModelAndView(VIEW + (SELF.equals(source) ? "PartyScoreSelfForm" : "PartyScoreForm"), "record", main)
                .addObject("office", OFFICE.equals(source)).addObject("source", source).addObject("years", years)
                .addObject("formYear", main.get("SCORE_YEAR") == null ? Math.min(LAST_YEAR,
                        year(java.time.LocalDate.now(java.time.ZoneId.of("Asia/Shanghai")))) : main.get("SCORE_YEAR"))
                .addObject("detailJson", json.writeValueAsString(items))
                .addObject("fields", ITEM_FIELDS).addObject("labels", ITEM_LABELS);
    }

    @GetMapping("/options")
    @ResponseBody
    public Map<String, Object> options(HttpServletRequest request) {
        return api(() -> scores.options(request));
    }

    @GetMapping("/list")
    @ResponseBody
    public Map<String, Object> list(@RequestParam Map<String, String> filters, HttpServletRequest request) {
        return api(() -> rows(scores.search(filters, request)));
    }

    @GetMapping("/summary")
    @ResponseBody
    public Map<String, Object> summary(@RequestParam Map<String, String> filters, HttpServletRequest request) {
        return api(() -> rows(annualSummary(filters, request)));
    }

    private List<Map<String,Object>> annualSummary(Map<String,String> filters, HttpServletRequest request) {
        return ScoreRules.summary(scores.annualItems(filters, request));
    }

    @GetMapping("/summaryDetail")
    @ResponseBody
    public Map<String,Object> summaryDetail(@RequestParam("year") String year, @RequestParam("party") String party,
            @RequestParam("direction") String direction, @RequestParam Map<String,String> filters, HttpServletRequest request) {
        return api(() -> {
            require(year.matches("[0-9]{4}") && !text(party).isEmpty(), "请选择汇总行");
            require("add".equals(direction) || "deduct".equals(direction), "请选择加分或减分");
            boolean deduction = "deduct".equals(direction);
            Map<String,String> query = new HashMap<>(filters);
            query.put("year", year);
            query.put("party", party);
            List<Map<String,Object>> items = scores.annualItems(query, request);
            items.removeIf(item -> !countsForYear(item) || deduction != "1".equals(text(item.get("DEDUCTION"))));
            List<Map<String,Object>> totals = ScoreRules.summary(items);
            Map<String,Object> result = new LinkedHashMap<>();
            result.put("total", totals.isEmpty() ? 0 : totals.get(0).get(deduction ? "DEDUCTED" : "ADDED"));
            List<Map<String,Object>> details = new ArrayList<>();
            for (Map<String,Object> item : items) {
                Map<String,Object> detail = new LinkedHashMap<>();
                for (String field : Arrays.asList("DEPT_NAME", "CATEGORY", "RULE_NAME", "BASIS", "POINTS", "EVENT_DATE_TEXT", "ITEM_NOTE")) {
                    detail.put(field, item.get(field));
                }
                details.add(detail);
            }
            result.put("rows", details);
            return result;
        });
    }

    @GetMapping("/checkRule")
    @ResponseBody
    public Map<String,Object> checkRule(@RequestParam("year") String year,
            @RequestParam("party") String party, @RequestParam("rule") String rule, HttpServletRequest request) {
        return api(() -> {
            scores.checkNewRule(year, party, rule, request);
            return new LinkedHashMap<>();
        });
    }

    @GetMapping("/linkOptions")
    @ResponseBody
    public Map<String,Object> linkOptions(@RequestParam("id") String id, @RequestParam("taskId") String taskId, HttpServletRequest request) {
        return api(() -> rows(flow.linkOptions(id, taskId, request)));
    }

    @GetMapping("/inbox")
    @ResponseBody
    public Map<String, Object> inbox(@RequestParam(value="source", defaultValue="") String source, HttpServletRequest request) {
        return api(() -> rows(flow.inbox(source, request)));
    }

    @GetMapping("/indicatorData")
    @ResponseBody
    public Map<String, Object> indicatorData(HttpServletRequest request) {
        return api(() -> indicators.data(request));
    }

    @PostMapping("/saveIndicator")
    @ResponseBody
    public Map<String, Object> saveIndicator(@RequestParam("rule") String rule, HttpServletRequest request) {
        return api(() -> new LinkedHashMap<>(Collections.singletonMap("id", indicators.save(json.readValue(rule, ITEM), request))));
    }

    @PostMapping("/toggleIndicator")
    @ResponseBody
    public Map<String, Object> toggleIndicator(@RequestParam("id") String id, @RequestParam("enabled") boolean enabled, HttpServletRequest request) {
        return api(() -> {
            indicators.toggle(id, enabled, request);
            return new LinkedHashMap<>();
        });
    }

    @PostMapping("/deleteIndicator")
    @ResponseBody
    public Map<String, Object> deleteIndicator(@RequestParam("id") String id, HttpServletRequest request) {
        return api(() -> {
            indicators.delete(id, request);
            return new LinkedHashMap<>();
        });
    }

    @GetMapping("/applicantGrants")
    @ResponseBody
    public Map<String, Object> applicantGrants(HttpServletRequest request) {
        return api(() -> {
            require(access.role(access.user(request), "平台管理员"), "仅平台管理员可选择申报信息");
            return rows(scores.applicantGrants());
        });
    }

    @PostMapping("/launch")
    @ResponseBody
    public Map<String, Object> launch(@RequestParam Map<String, String> params, HttpServletRequest request) {
        return api(() -> {
            String taskUrl = scores.launch(text(params.get("id")), text(params.get("source")), text(params.get("year")), params,
                    json.readValue(params.get("items"), ITEMS), request);
            return new LinkedHashMap<>(Collections.singletonMap("taskUrl", taskUrl));
        });
    }

    @PostMapping("/delete")
    @ResponseBody
    public Map<String, Object> delete(@RequestParam("ids") String ids, HttpServletRequest request) {
        return api(() -> {
            scores.delete(ids(ids), request);
            return new LinkedHashMap<>();
        });
    }

    @PostMapping("/saveTask")
    @ResponseBody
    public Map<String, Object> saveTask(@RequestParam("id") String id, @RequestParam("taskId") String taskId,
                                         @RequestParam("item") String item, HttpServletRequest request) {
        return api(() -> {
            flow.saveTask(id, taskId, json.readValue(item, ITEM), request);
            return new LinkedHashMap<>();
        });
    }

    @PostMapping("/saveOfficeTask")
    @ResponseBody
    public Map<String,Object> saveOfficeTask(@RequestParam("id") String id, @RequestParam("taskId") String taskId,
                                             @RequestParam("items") String items, HttpServletRequest request) {
        return api(() -> {
            flow.saveOfficeTask(id, taskId, json.readValue(items, ITEMS), request);
            return new LinkedHashMap<>();
        });
    }

    @PostMapping("/batch")
    @ResponseBody
    public Map<String, Object> batch(@RequestParam("ids") String ids, HttpServletRequest request) {
        return api(() -> {
            flow.batch(ids(ids), request);
            return new LinkedHashMap<>();
        });
    }

    @GetMapping("/export")
    public void export(@RequestParam Map<String, String> filters, HttpServletRequest request, HttpServletResponse response) throws Exception {
        exportSheet(response, "基层党组织加减分", "计分明细", DETAIL_FIELDS, DETAIL_LABELS, scores.search(filters, request));
    }

    @GetMapping("/summaryExport")
    public void summaryExport(@RequestParam Map<String, String> filters, HttpServletRequest request, HttpServletResponse response) throws Exception {
        exportSheet(response, "党组织加减分年度汇总", "年度汇总", SUMMARY_FIELDS, SUMMARY_LABELS, annualSummary(filters, request));
    }

    private static void exportSheet(HttpServletResponse response, String name, String title,
                                    String[] fields, String[] labels, List<Map<String, Object>> rows) throws Exception {
        XSSFWorkbook book = new XSSFWorkbook();
        try {
            sheet(book, title, fields, labels, rows);
            String filename = URLEncoder.encode(name + ".xlsx", "UTF-8");
            response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
            response.setHeader("Content-Disposition", "attachment; filename=\"" + filename + "\"; filename*=UTF-8''" + filename);
            book.write(response.getOutputStream());
        } finally {
            book.getPackage().close();
        }
    }

    private static void sheet(XSSFWorkbook book, String title, String[] fields, String[] labels, List<Map<String, Object>> rows) {
        Sheet sheet = book.createSheet(title);
        Row header = sheet.createRow(0);
        for (int i = 0; i < labels.length; i++) {
            header.createCell(i).setCellValue(labels[i]);
            sheet.setColumnWidth(i, (i == 1 || "ITEM_NOTE".equals(fields[i]) || "RULE_NAME".equals(fields[i]) ? 34 : 16) * 256);
        }
        int index = 0;
        for (Map<String, Object> row : rows) {
            Row data = sheet.createRow(++index);
            for (int i = 0; i < fields.length; i++) {
                Object value = row.get(fields[i]);
                Cell cell = data.createCell(i);
                switch (fields[i]) {
                    case "DEDUCTION":
                        cell.setCellValue("1".equals(text(value)) ? "减分" : "加分");
                        break;
                    case "SOURCE_TYPE":
                        cell.setCellValue(SELF.equals(value) ? "基层自报" : "归口发起");
                        break;
                    case "RESULT_CODE":
                        cell.setCellValue(state(text(value)));
                        break;
                    default:
                        if (value instanceof Number) cell.setCellValue(((Number) value).doubleValue());
                        else cell.setCellValue(text(value));
                }
            }
        }
        sheet.createFreezePane(0, 1);
    }

    private static String state(String state) {
        switch (state) {
            case "DRAFT": return "拟稿";
            case "ACTIVE": return "办理中";
            case "APPROVED": return "同意办结";
            case "REJECTED": return "不同意办结";
            default: return state;
        }
    }

    private List<String> ids(String ids) {
        return Arrays.asList(ids.split(","));
    }

    private Map<String, Object> rows(List<Map<String, Object>> rows) {
        return new LinkedHashMap<>(Collections.singletonMap("rows", rows));
    }

    private interface ApiAction {
        Map<String, Object> run() throws Exception;
    }

    private Map<String, Object> api(ApiAction action) {
        try {
            Map<String, Object> result = action.run();
            result.put("ok", true);
            return result;
        } catch (Exception ex) {
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("ok", false);
            result.put("message", message(ex));
            return result;
        }
    }

    private String message(Exception ex) {
        if (ex instanceof IllegalArgumentException) return ex.getMessage();
        String code = id();
        LOG.error("基层党组织加减分处理失败 " + code, ex);
        return "操作失败，错误编号 " + code;
    }
}
