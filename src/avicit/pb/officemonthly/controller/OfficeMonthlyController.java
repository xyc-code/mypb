package avicit.pb.officemonthly.controller;

import avicit.pb.officemonthly.service.OfficeMonthlyService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.ModelAndView;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;

@Controller
@RequestMapping("avicit/pb/officemonthly/officeMonthlyController")
public class OfficeMonthlyController {
    private static final Logger LOG = LoggerFactory.getLogger(OfficeMonthlyController.class);
    @Autowired private OfficeMonthlyService service;

    @RequestMapping("toIndex")
    public ModelAndView index() {
        return new ModelAndView("avicit/pb/officemonthly/index");
    }

    @RequestMapping(value="api/{action}",method=RequestMethod.POST)
    @ResponseBody
    public Map<String,Object> api(@PathVariable("action") String action, HttpServletRequest request) {
        Map<String,Object> result = new LinkedHashMap<>();
        try {
            switch (action) {
                case "load": result.putAll(service.load(request)); break;
                case "save": result.putAll(service.save(request)); break;
                case "delete": service.delete(request); break;
                case "review": service.review(request); break;
                case "feedback": service.feedback(request); break;
                case "read": service.read(request); break;
                default: throw new IllegalArgumentException("未知操作");
            }
            result.put("success",true);
        } catch (IllegalArgumentException e) {
            result.put("success",false);
            result.put("message",e.getMessage());
        } catch (Exception e) {
            LOG.error("科室月计划和总结操作失败，action=" + action,e);
            result.put("success",false);
            result.put("message","操作失败，请刷新后重试");
        }
        return result;
    }

    @RequestMapping(value="export",method=RequestMethod.GET)
    public void export(HttpServletRequest req, HttpServletResponse response) throws IOException {
        try {
            service.export(req,response);
        } catch (IllegalArgumentException e) {
            response.sendError(400,e.getMessage());
        }
    }
}
