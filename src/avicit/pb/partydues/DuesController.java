package avicit.pb.partydues;

import avicit.platform6.api.session.SessionHelper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.slf4j.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.ModelAndView;
import javax.servlet.http.*;
import java.net.URLEncoder;
import java.util.*;
import static avicit.pb.partydues.DuesExcel.*;

@Controller
@RequestMapping("avicit/pb/partydues")
public class DuesController {
    private static final Logger LOG = LoggerFactory.getLogger(DuesController.class);
    @Autowired private DuesService service;
    private final ObjectMapper json = new ObjectMapper();
    @RequestMapping(value="/manage", method=RequestMethod.GET)
    public ModelAndView manage() { return new ModelAndView("avicit/pb/partydues/DuesManage"); }
    @RequestMapping(value="/add", method=RequestMethod.GET)
    public ModelAndView add(HttpServletRequest request) {
        require(!text(SessionHelper.getLoginSysUserId(request)).isEmpty(), "请先登录");
        return new ModelAndView("avicit/pb/partydues/DuesForm").addObject("duesNew", true)
                .addObject("duesNewId", UUID.randomUUID().toString()).addObject("duesFlow", false);
    }
    @RequestMapping(value="/form", method=RequestMethod.GET)
    public ModelAndView form(@RequestParam("id") String id, HttpServletRequest request) {
        try {
            Map<String, Object> data = service.detail(id, request, request.getParameter("entryId"));
            return new ModelAndView("avicit/pb/partydues/DuesForm", "dues", data)
                    .addObject("duesFlow", !text(request.getParameter("entryId")).isEmpty());
        } catch (Exception ex) { return new ModelAndView("avicit/pb/partydues/DuesError", "duesError", failure(ex).get("message")); }
    }
    @RequestMapping(value="/detail", method=RequestMethod.GET)
    @ResponseBody
    public Map<String, Object> detail(@RequestParam("id") String id, HttpServletRequest request) {
        try { return ok(service.detail(id, request, request.getParameter("entryId"))); } catch (Exception ex) { return failure(ex); }
    }
    @RequestMapping(value="/member", method=RequestMethod.GET)
    @ResponseBody
    public Map<String, Object> member(@RequestParam("userId") String userId, HttpServletRequest request) {
        try { return ok(service.member(userId, request)); } catch (Exception ex) { return failure(ex); }
    }
    @RequestMapping(value="/list", method=RequestMethod.GET)
    @ResponseBody
    public Map<String, Object> list(@RequestParam(value="partyName", defaultValue="") String partyName,
            @RequestParam(value="year", defaultValue="") String year, @RequestParam(value="month", defaultValue="") String month,
            @RequestParam(value="page", defaultValue="1") int page, @RequestParam(value="size", defaultValue="20") int size, HttpServletRequest request) {
        try { return ok(service.list(partyName, year, month, page, size, request)); } catch (Exception ex) { return failure(ex); }
    }
    @RequestMapping(value="/template", method=RequestMethod.GET)
    public void template(HttpServletRequest request, HttpServletResponse response) throws Exception {
        require(!text(SessionHelper.getLoginSysUserId(request)).isEmpty(), "请先登录");
        Workbook book = DuesExcel.template();
        try {
            response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
            String filename = URLEncoder.encode("党费计算导入模板.xlsx", "UTF-8").replace("+", "%20");
            response.setHeader("Content-Disposition", "attachment; filename=\"" + filename + "\"; filename*=UTF-8''" + filename);
            book.write(response.getOutputStream());
        } finally { ((XSSFWorkbook) book).getPackage().close(); }
    }
    @RequestMapping(value="/export", method=RequestMethod.GET)
    public void export(@RequestParam("year") int year, @RequestParam("month") int month,
            HttpServletRequest request, HttpServletResponse response) throws Exception {
        Workbook book;
        try { book = service.export(year, month, request); }
        catch (Exception ex) {
            response.setContentType("application/json; charset=UTF-8"); json.writeValue(response.getWriter(), failure(ex)); return;
        }
        try {
            response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
            String filename = URLEncoder.encode("党费计算-" + year + "年" + month + "月.xlsx", "UTF-8").replace("+", "%20");
            response.setHeader("Content-Disposition", "attachment; filename=\"" + filename + "\"; filename*=UTF-8''" + filename);
            book.write(response.getOutputStream());
        } finally { ((XSSFWorkbook) book).getPackage().close(); }
    }
    @RequestMapping(value="/import", method=RequestMethod.POST)
    @ResponseBody
    public Map<String, Object> importFile(@RequestParam("file") MultipartFile file, @RequestParam("year") int year,
            @RequestParam("month") int month, HttpServletRequest request) {
        try (java.io.InputStream in = file.getInputStream()) { return ok(service.importFile(in, file.getOriginalFilename(), year, month, request)); }
        catch (Exception ex) {
            String error = UUID.randomUUID().toString();
            LOG.error("党费计算上传失败 errorId=" + error + ", file=" + text(file.getOriginalFilename()).replaceAll("[\\r\\n]", "_"), ex);
            return failure(new IllegalArgumentException((ex instanceof IllegalArgumentException ? text(ex.getMessage()) : "文件上传失败") + "；错误编号：" + error));
        }
    }
    @RequestMapping(value="/save", method=RequestMethod.POST)
    @ResponseBody
    public Map<String, Object> save(@RequestParam("data") String data, HttpServletRequest request) {
        try { return ok(service.save(json.readValue(data, DuesForm.class), request)); } catch (Exception ex) { return failure(ex); }
    }
    @RequestMapping(value="/calculate", method=RequestMethod.POST)
    @ResponseBody
    public Map<String, Object> calculate(@RequestParam("data") String data, HttpServletRequest request) {
        try {
            require(!text(SessionHelper.getLoginSysUserId(request)).isEmpty(), "请先登录");
            DuesForm form = json.readValue(data, DuesForm.class);
            require(form != null && form.items != null, "明细数据无效");
            for (Map<String, Object> item : form.items) DuesCalculation.calculate(item);
            Map<String, Object> result = new LinkedHashMap<String, Object>(); result.put("items", form.items); return ok(result);
        } catch (Exception ex) { return failure(ex); }
    }
    @RequestMapping(value="/start", method=RequestMethod.POST)
    @ResponseBody
    public Map<String, Object> start(@RequestParam("ids") String ids, HttpServletRequest request) {
        try { return ok(service.start(json.readValue(ids, new TypeReference<List<String>>() { }), request)); }
        catch (Exception ex) { return failure(ex); }
    }
    @RequestMapping(value="/manualStart", method=RequestMethod.POST)
    @ResponseBody
    public Map<String, Object> manualStart(@RequestParam("data") String data, HttpServletRequest request) {
        try { return ok(service.manualStart(json.readValue(data, DuesForm.class), request)); }
        catch (Exception ex) { return failure(ex); }
    }
    @RequestMapping(value="/delete", method=RequestMethod.POST)
    @ResponseBody
    public Map<String, Object> delete(@RequestParam("ids") String ids, HttpServletRequest request) {
        try { return ok(service.delete(json.readValue(ids, new TypeReference<List<String>>() { }), request)); }
        catch (Exception ex) { return failure(ex); }
    }
    private Map<String, Object> ok(Map<String, Object> result) { result.put("ok", true); return result; }
    private Map<String, Object> failure(Exception ex) {
        Map<String, Object> result = new LinkedHashMap<String, Object>(); result.put("ok", false);
        if (ex instanceof IllegalArgumentException) result.put("message", ex.getMessage());
        else {
            String error = UUID.randomUUID().toString(); LOG.error("党费计算操作失败 errorId=" + error, ex);
            result.put("message", "操作失败，请凭错误编号查询日志：" + error);
        }
        return result;
    }
}
