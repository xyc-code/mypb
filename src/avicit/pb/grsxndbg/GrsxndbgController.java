package avicit.pb.grsxndbg;

import avicit.platform6.api.session.SessionHelper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.util.*;

@Controller
@RequestMapping("avicit/pb/grsxndbg")
public class GrsxndbgController {
    @Autowired private GrsxndbgService service;

    @RequestMapping(value = "/start", method = RequestMethod.POST, consumes = "application/json")
    @ResponseBody
    public Map<String, Object> start(@RequestBody String[] ids, HttpServletRequest request, HttpServletResponse response) {
        if (!StringUtils.hasText(SessionHelper.getLoginSysUserId(request))) {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            return Collections.<String, Object>singletonMap("message", "请先登录");
        }
        Set<String> selected = new LinkedHashSet<>();
        for (String id : ids) {
            if (StringUtils.hasText(id)) selected.add(id.trim());
        }
        if (selected.isEmpty()) {
            response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            return Collections.<String, Object>singletonMap("message", "请选择需要发起的数据");
        }
        return service.start(selected);
    }
}
