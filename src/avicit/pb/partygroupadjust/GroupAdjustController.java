package avicit.pb.partygroupadjust;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.ModelAndView;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.InputStream;
import java.net.URLEncoder;
import java.util.*;
import java.util.function.Supplier;

import static avicit.pb.partygroupadjust.GroupAdjustService.*;

@Controller
@RequestMapping("avicit/pb/partygroupadjust")
public class GroupAdjustController {
    private static final String VIEW = "avicit/pb/partygroupadjust/";
    private static final Logger LOG = LoggerFactory.getLogger(GroupAdjustController.class);
    private static final TypeReference<List<Map<String, Object>>> ITEMS_TYPE = new TypeReference<List<Map<String, Object>>>() {};
    @Autowired private GroupAdjustService service;
    private final ObjectMapper json = new ObjectMapper();

    @GetMapping("/manage")
    public ModelAndView manage(HttpServletRequest request) {
        login(request);
        return new ModelAndView(VIEW + "GroupAdjustManage");
    }

    @GetMapping({"/edit", "/form"})
    public ModelAndView form(@RequestParam(value="id", defaultValue="") String id, HttpServletRequest request) {
        try {
            login(request);
            boolean editPage = request.getServletPath().endsWith("/edit") || request.getRequestURI().endsWith("/edit");
            Map<String, Object> data = id.isEmpty() && editPage ? new LinkedHashMap<>() : service.detail(id, request);
            boolean editable = id.isEmpty() || Boolean.TRUE.equals(data.get("editable"));
            if (editPage) require(editable, "当前申请不可修改");
            String process = text(data.get("PROCESS_INSTANCE_ID"));
            if (editPage && !process.isEmpty()) {
                return new ModelAndView("redirect:/platform/bpm/business/detail?extType=2&id=" + id);
            }
            boolean task = !process.isEmpty() && (process.equals(request.getParameter("entryId"))
                    || process.equals(request.getParameter("processInstanceId")));
            GroupAdjustFields fields = task ? service.taskFields(data, request, false) : null;
            boolean edit = editPage || (fields != null && fields.editable());
            Object items = data.get("items");
            String jsonItems = json.writeValueAsString(items == null ? Collections.emptyList() : items);
            return new ModelAndView(VIEW + "GroupAdjustForm", "adjustment", data)
                    .addObject("detailsJson", jsonItems)
                    .addObject("groupLabel", GroupAdjustExcel.label(data.get("GROUP_ACTION")))
                    .addObject("leaderLabel", GroupAdjustExcel.label(data.get("LEADER_ACTION")))
                    .addObject("edit", edit).addObject("canEdit", editable && process.isEmpty()).addObject("task", task)
                    .addObject("fieldRules", json.writeValueAsString(fields == null ? Collections.emptyMap() : fields.getRules()))
                    .addObject("adjustTaskId", fields == null ? "" : request.getParameter("taskId"))
                    .addObject("showTaskSave", fields != null && fields.configured() && fields.editable())
                    .addObject("editRows", edit && (fields == null || fields.draft));
        } catch (Exception ex) {
            return new ModelAndView(VIEW + "GroupAdjustForm", "formError", error(ex, "打开表单"));
        }
    }

    @GetMapping("/list")
    @ResponseBody
    public Map<String, Object> list(@RequestParam(value="keyword", defaultValue="") String keyword,
                                    @RequestParam(value="state", defaultValue="") String state,
                                    @RequestParam(value="page", defaultValue="1") int page,
                                    @RequestParam(value="rows", defaultValue="20") int size,
                                    @RequestParam Map<String, String> search, HttpServletRequest request) {
        return result(() -> service.list(keyword, state, search, page, size, request));
    }

    @GetMapping("/branches")
    @ResponseBody
    public Map<String, Object> branches(HttpServletRequest request) {
        return result(() -> {
            String user = login(request);
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("branches", service.branches());
            data.put("draftBranch", service.draftBranch(user));
            return data;
        });
    }

    @GetMapping("/options")
    @ResponseBody
    public Map<String, Object> options(@RequestParam("branch") String branch, HttpServletRequest request) {
        return result(() -> {
            login(request);
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("meetings", service.meetings(branch));
            data.put("groups", service.groups(branch));
            return data;
        });
    }

    @GetMapping("/leader")
    @ResponseBody
    public Map<String, Object> leader(@RequestParam("id") String id, HttpServletRequest request) {
        return result(() -> {
            login(request);
            return Collections.singletonMap("leader", service.leader(id, "", ""));
        });
    }

    @GetMapping("/leaders")
    @ResponseBody
    public Map<String, Object> leaders(@RequestParam("group") String group, HttpServletRequest request) {
        return result(() -> {
            login(request);
            return Collections.singletonMap("leaders", service.currentLeaders(group));
        });
    }

    @PostMapping("/save")
    @ResponseBody
    public Map<String, Object> save(@RequestParam Map<String, String> data, HttpServletRequest request) {
        try {
            List<Map<String, Object>> items = json.readValue(data.get("items"), ITEMS_TYPE);
            String id = service.save(new HashMap<String, Object>(data), items, request);
            Map<String, Object> saved = new LinkedHashMap<>();
            saved.put("id", id);
            saved.put("items", service.items(id));
            return ok(saved);
        } catch (Exception ex) {
            return failed(error(ex, "保存申请"));
        }
    }

    @PostMapping("/start")
    @ResponseBody
    public Map<String, Object> start(@RequestParam("id") String id, HttpServletRequest request) {
        return result(() -> Collections.singletonMap("process", service.start(id, request)));
    }

    @PostMapping("/delete")
    @ResponseBody
    public Map<String, Object> delete(@RequestParam("ids") String ids, HttpServletRequest request) {
        return result(() -> {
            service.delete(Arrays.asList(ids.split(",")), request);
            return Collections.emptyMap();
        });
    }

    @PostMapping("/import")
    @ResponseBody
    public Map<String, Object> importFile(@RequestParam("file") MultipartFile file, @RequestParam("branch") String branch,
                                          @RequestParam("groupAction") String group, @RequestParam("leaderAction") String leader,
                                          @RequestParam("existing") String existing, HttpServletRequest request) {
        try (InputStream input = file.getInputStream()) {
            login(request);
            List<Map<String, Object>> rows = GroupAdjustExcel.read(input);
            List<Map<String, Object>> approved = service.validateItems(branch, group, leader, rows, true);
            List<Map<String, Object>> existingRows = json.readValue(existing, ITEMS_TYPE);
            Set<String> names = new HashSet<>();
            Set<String> ids = new HashSet<>();
            for (Map<String, Object> row : existingRows) {
                names.add(text(row.get("GROUP_NAME")));
                ids.add(text(row.get("GROUP_ID")));
            }
            for (int i = 0; i < approved.size(); i++) {
                Map<String, Object> item = approved.get(i);
                String groupId = text(item.get("GROUP_ID"));
                require(!names.contains(text(item.get("GROUP_NAME"))) && (groupId.isEmpty() || !ids.contains(groupId)),
                        "Excel 第 " + rows.get(i).get("ROW_NO") + " 行：党小组已存在于当前申请");
            }
            return ok(Collections.singletonMap("items", approved));
        } catch (Exception ex) {
            String errorId = id();
            String filename = text(file.getOriginalFilename()).replaceAll("[\\r\\n]", "_");
            LOG.error("党小组长调整导入失败 errorId={}, file={}", errorId, filename, ex);
            return failed((ex instanceof IllegalArgumentException ? ex.getMessage() : "无法读取 Excel，请检查文件格式")
                    + "（错误编号：" + errorId + "）");
        }
    }

    @GetMapping("/template")
    public void template(HttpServletRequest request, HttpServletResponse response) throws Exception {
        login(request);
        XSSFWorkbook book = new XSSFWorkbook();
        try {
            GroupAdjustExcel.template(book);
            download(book, "党小组长调整明细导入模板", response);
        } finally {
            book.getPackage().close();
        }
    }

    @GetMapping("/export")
    public void export(@RequestParam(value="keyword", defaultValue="") String keyword,
                       @RequestParam(value="state", defaultValue="") String state,
                       @RequestParam Map<String, String> search, HttpServletRequest request, HttpServletResponse response) throws Exception {
        List<Map<String, Object>> applications = service.exportRows(keyword, state, search, false, request);
        List<Map<String, Object>> details = service.exportRows(keyword, state, search, true, request);
        Set<Object> included = new HashSet<>();
        for (Map<String, Object> application : applications) included.add(application.get("ID"));
        details.removeIf(row -> !included.contains(row.get("ADJUST_ID")));
        XSSFWorkbook book = new XSSFWorkbook();
        try {
            GroupAdjustExcel.export(book, applications, details);
            download(book, "党小组长调整", response);
        } finally {
            book.getPackage().close();
        }
    }

    private void download(XSSFWorkbook book, String name, HttpServletResponse response) throws Exception {
        String encoded = URLEncoder.encode(name + ".xlsx", "UTF-8").replace("+", "%20");
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setHeader("Content-Disposition", "attachment; filename=\"" + encoded + "\"; filename*=UTF-8''" + encoded);
        book.write(response.getOutputStream());
    }

    private Map<String, Object> result(Supplier<Map<String, Object>> action) {
        try {
            return ok(action.get());
        } catch (Exception ex) {
            return failed(error(ex, "办理党小组长调整"));
        }
    }

    private Map<String, Object> ok(Map<String, Object> data) {
        Map<String, Object> result = new LinkedHashMap<>(data);
        result.put("ok", true);
        return result;
    }

    private Map<String, Object> failed(String message) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("ok", false);
        result.put("message", message);
        return result;
    }

    private String error(Exception ex, String operation) {
        if (ex instanceof IllegalArgumentException) return ex.getMessage();
        String errorId = id();
        LOG.error("{}失败 errorId={}", operation, errorId, ex);
        return operation + "失败，错误编号：" + errorId;
    }
}
