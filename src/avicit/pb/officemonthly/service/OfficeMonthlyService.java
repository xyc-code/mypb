package avicit.pb.officemonthly.service;

import avicit.platform6.api.session.SessionHelper;
import avicit.platform6.commons.utils.ComUtil;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.*;

import static avicit.pb.officemonthly.service.OfficeMonthlyData.*;

@Service
public class OfficeMonthlyService {
    @Autowired private JdbcTemplate jdbc;
    @Autowired private OfficeMonthlyData data;
    @Autowired private OfficeMonthlyTodoService todos;

    private static String param(HttpServletRequest req, String name) {
        return text(req.getParameter(name));
    }

    private static String month(HttpServletRequest req) {
        String value = param(req,"month");
        if (value.isEmpty()) return YearMonth.now(ZoneId.of("Asia/Shanghai")).toString();
        try {
            require(value.length() == 7, "月份格式应为 yyyy-MM");
            return YearMonth.parse(value).toString();
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("月份格式应为 yyyy-MM");
        }
    }

    private static String user(HttpServletRequest req) {
        String id = text(SessionHelper.getLoginSysUserId(req));
        require(!id.isEmpty(), "请先登录");
        return id;
    }

    private static Map<String,Object> office(List<Map<String,Object>> offices, String id, String user) {
        require(!offices.isEmpty(), "党委计划 3.0 的党建工作部下暂无启用的科室");
        for (Map<String,Object> office : offices) {
            if (id.equals(office.get("id"))) return office;
            if (id.isEmpty() && (members(office,"directors").containsKey(user)
                    || members(office,"staff").containsKey(user))) return office;
        }
        require(id.isEmpty(), "未找到对应科室");
        return offices.get(0);
    }

    // 以整项计划判断关联，保留同一任务上所有承担人的姓名和反馈。
    private static boolean related(Map<String,Object> plan, String user) {
        if (user.equals(plan.get("authorId"))) return true;
        if ("DRAFT".equals(plan.get("status"))) return false;
        if (user.equals(plan.get("directorId"))) return true;
        return "ACTIVE".equals(plan.get("status")) && list(plan,"members").stream()
                .anyMatch(person -> user.equals(person.get("id")));
    }

    private List<Map<String,Object>> visiblePlans(String id, String month, String user, boolean allPlans, boolean activeOnly) {
        List<Map<String,Object>> plans = data.plans(id,month,activeOnly,null);
        if (!allPlans) plans.removeIf(plan -> !related(plan,user));
        return plans;
    }

    private Map<String,Object> visibleReport(String id, String month, String user, boolean admin) {
        Map<String,Object> report = todos.report(id,month);
        if (report == null || admin) return report;
        // 已阅后及人员树调整后仍以当次报送的实际收件人判断。
        boolean recipient = jdbc.queryForObject("select count(*) from DYN_OM_DELIVERY d " +
                "join DYN_OM_REPORT r on r.ID=d.BUSINESS_ID where r.OFFICE_ID=? and r.MONTH_KEY=? " +
                "and d.SCENE='REPORT' and d.RECEIVER_ID=?",Integer.class,id,month,user) > 0;
        if (!recipient) list(report,"plans").removeIf(plan -> !related(plan,user));
        return report;
    }

    public Map<String,Object> load(HttpServletRequest req) {
        String user = user(req), month = month(req);
        List<Map<String,Object>> offices = data.offices();
        Map<String,Object> selected = office(offices,param(req,"officeId"),user);
        String id = text(selected.get("id"));
        boolean admin = data.isAdministrator(user);
        boolean allPlans = admin || members(selected,"directors").containsKey(user);
        for (Map<String,Object> item : offices) {
            item.remove("leaders");
            if (!admin && !members(item,"directors").containsKey(user) && !members(item,"staff").containsKey(user)) {
                item.put("directors",Collections.emptyList());
                item.put("staff",Collections.emptyList());
            }
        }
        return row("userId",user, "userName",jdbc.queryForObject("select NAME from SYS_USER where ID=?",String.class,user),
                "offices",offices, "officeId",id, "month",month, "allPlans",allPlans,
                "plans",visiblePlans(id,month,user,allPlans,false),
                "report",visibleReport(id,month,user,admin), "remind",todos.reminded(id,month,user));
    }

    private Map<String,Object> lock(String id) {
        List<Map<String,Object>> rows = jdbc.queryForList("select ID,CREATED_BY,AUTHOR_NAME,OFFICE_ID,PLAN_MONTH," +
                "PLAN_STATUS,DIRECTOR_ID from DYN_OM_PLAN where ID=? for update",id);
        require(!rows.isEmpty(), "未找到计划，请刷新列表");
        return rows.get(0);
    }

    private void send(String id, String officeId, String month, String scene, String to, String name,
                      String label, String content, HttpServletRequest req) {
        todos.open(officeId,month,id,scene,to,name,month + " " + label + " · " + content,
                user(req),SessionHelper.getCurrentDeptId(req),SessionHelper.getCurrentOrgIdentity(req),req.getRemoteAddr());
    }

    // 科室身份来自 3.0。党组织只记录填报人实际存在且唯一的有效归属，不把科室节点当党组织。
    private String partyId(String user) {
        return jdbc.queryForObject("select case when count(distinct o.ID)=1 then max(o.ID) end " +
                "from PARTY_ORGANIZATION o join PARTY_MEMBER m on o.ID=m.PARTY_ID " +
                "where m.USER_ID=? and nvl(m.STATUS,'1')<>'0'",String.class,user);
    }

    @Transactional("transactionManagerMybatis")
    public Map<String,Object> save(HttpServletRequest req) {
        String user = user(req), id = param(req,"id"), month = month(req);
        Map<String,Object> office = office(data.offices(),param(req,"officeId"),user);
        String officeId = text(office.get("id"));
        Map<String,String> directors = members(office,"directors"), people = members(office,"staff");
        boolean direct = directors.containsKey(user), submit = "true".equals(param(req,"submit"));
        require(direct || people.containsKey(user),"请使用本科室主任或科员身份填报");
        if (direct) people.put(user,directors.get(user));
        else people.putAll(directors);
        Set<String> selected = ids(param(req,"memberIds"));
        if (!direct) selected.add(user);
        require(people.keySet().containsAll(selected),"承担人已发生变化，请重新选择");
        String director = direct ? user : param(req,"directorId");
        if (!direct && directors.size()==1) director = directors.keySet().iterator().next();
        String content = param(req,"content"), type = param(req,"type"), remark = param(req,"remark");
        require(type.isEmpty() || TYPES.contains(type),"工作类型无效");
        require(remark.isEmpty() || "承接任务".equals(remark) || "临时任务".equals(remark),"任务备注无效");
        if (submit) {
            require(!content.isEmpty(),"请填写工作内容");
            require(!type.isEmpty(),"请选择工作类型");
            require(!selected.isEmpty(),"请选择承担人");
            require(directors.containsKey(director),"请选择确认计划的室主任");
        }
        String status = submit ? (direct ? "ACTIVE" : "PENDING") : "DRAFT";
        String ip = req.getRemoteAddr(), org = SessionHelper.getCurrentOrgIdentity(req), dept = SessionHelper.getCurrentDeptId(req);
        if (id.isEmpty()) {
            id = ComUtil.getId();
            jdbc.update("insert into DYN_OM_PLAN (ID,CREATED_BY,CREATION_DATE,LAST_UPDATED_BY,LAST_UPDATE_DATE," +
                    "LAST_UPDATE_IP,VERSION,ORG_IDENTITY,CREATED_DEPT,PARTY_ID,OFFICE_ID,PLAN_MONTH,AUTHOR_NAME,PLAN_STATUS)" +
                    " values (?,?,sysdate,?,sysdate,?,0,?,?,?,?,?,?,'DRAFT')",
                    id,user,user,ip,org,dept,partyId(user),officeId,month,people.get(user));
        } else {
            Map<String,Object> old = lock(id);
            require(user.equals(old.get("CREATED_BY")) && officeId.equals(old.get("OFFICE_ID"))
                    && month.equals(old.get("PLAN_MONTH")),"请在原科室和月份编辑本人计划");
            boolean returned = "RETURNED".equals(old.get("PLAN_STATUS"));
            require(returned || "DRAFT".equals(old.get("PLAN_STATUS")),"该计划已提交，请刷新列表");
            if (returned && !submit) status = "RETURNED";
            if (returned && submit) todos.close(id,"REVISE",user,user,ip);
            jdbc.update("delete from DYN_OM_MEMBER where PLAN_ID=?",id);
        }
        jdbc.update("update DYN_OM_PLAN set LAST_UPDATED_BY=?,LAST_UPDATE_DATE=sysdate,LAST_UPDATE_IP=?,VERSION=VERSION+1," +
                "DIRECTOR_ID=?,KEY_POINTS=?,MILESTONE=?,WORK_CONTENT=?,WORK_TYPE=?,REMARK=?,PLAN_STATUS=?," +
                (submit ? "RETURN_REASON=null," : "") + ("ACTIVE".equals(status) ? "ACTIVE_AT=systimestamp," : "") +
                "AUTHOR_NAME=? where ID=?",user,ip,director,param(req,"points"),param(req,"milestone"),
                content,type,remark,status,people.get(user),id);
        int sort = 0;
        for (String member : selected) {
            jdbc.update("insert into DYN_OM_MEMBER (ID,CREATED_BY,CREATION_DATE,LAST_UPDATED_BY,LAST_UPDATE_DATE," +
                    "LAST_UPDATE_IP,VERSION,ORG_IDENTITY,CREATED_DEPT,PLAN_ID,USER_ID,USER_NAME,SORT_NO)" +
                    " values (?,?,sysdate,?,sysdate,?,0,?,?,?,?,?,?)",
                    ComUtil.getId(),user,user,ip,org,dept,id,member,people.get(member),++sort);
        }
        if ("PENDING".equals(status)) send(id,officeId,month,"REVIEW",director,directors.get(director),"月计划待确认",content,req);
        if ("ACTIVE".equals(status)) dispatch(id,officeId,month,content,req);
        return row("id",id,"status",status);
    }

    private void dispatch(String id, String officeId, String month, String content, HttpServletRequest req) {
        for (Map<String,Object> person : jdbc.queryForList("select USER_ID,USER_NAME from DYN_OM_MEMBER where PLAN_ID=?",id)) {
            send(id,officeId,month,"FEEDBACK",text(person.get("USER_ID")),text(person.get("USER_NAME")),"工作待反馈",content,req);
        }
    }

    @Transactional("transactionManagerMybatis")
    public void review(HttpServletRequest req) {
        String user = user(req), id = param(req,"id"), choice = param(req,"approve");
        require("true".equals(choice) || "false".equals(choice),"请选择确认或退回");
        boolean approve = Boolean.parseBoolean(choice);
        Map<String,Object> old = lock(id);
        require("PENDING".equals(old.get("PLAN_STATUS")) && user.equals(old.get("DIRECTOR_ID")),"当前没有待您确认的计划");
        String officeId = text(old.get("OFFICE_ID")), month = text(old.get("PLAN_MONTH"));
        String content = jdbc.queryForObject("select WORK_CONTENT from DYN_OM_PLAN where ID=?",String.class,id);
        jdbc.update("update DYN_OM_PLAN set PLAN_STATUS=?,RETURN_REASON=?,LAST_UPDATED_BY=?,LAST_UPDATE_DATE=sysdate," +
                "LAST_UPDATE_IP=?,VERSION=VERSION+1" + (approve ? ",ACTIVE_AT=systimestamp" : "") + " where ID=?",
                approve ? "ACTIVE" : "RETURNED",approve ? null : param(req,"reason"),user,req.getRemoteAddr(),id);
        todos.close(id,"REVIEW",user,user,req.getRemoteAddr());
        if (approve) dispatch(id,officeId,month,content,req);
        else send(id,officeId,month,"REVISE",text(old.get("CREATED_BY")),text(old.get("AUTHOR_NAME")),"月计划退回修改",content,req);
    }

    @Transactional("transactionManagerMybatis")
    public void feedback(HttpServletRequest req) {
        String user = user(req), id = param(req,"id"), feedback = param(req,"feedback");
        require(!feedback.isEmpty(),"请填写反馈内容");
        int count = jdbc.update("update DYN_OM_MEMBER set FEEDBACK=?,FEEDBACK_AT=systimestamp,LAST_UPDATED_BY=?," +
                "LAST_UPDATE_DATE=sysdate,LAST_UPDATE_IP=?,VERSION=VERSION+1 where PLAN_ID=? and USER_ID=? " +
                "and FEEDBACK_AT is null and exists (select 1 from DYN_OM_PLAN where ID=? and PLAN_STATUS='ACTIVE')",
                feedback,user,req.getRemoteAddr(),id,user,id);
        require(count==1,"当前没有待您反馈的任务");
        todos.close(id,"FEEDBACK",user,user,req.getRemoteAddr());
    }

    @Transactional("transactionManagerMybatis")
    public void delete(HttpServletRequest req) {
        String user = user(req), id = param(req,"id");
        Map<String,Object> old = lock(id);
        require("DRAFT".equals(old.get("PLAN_STATUS")) && user.equals(old.get("CREATED_BY")),"只能删除本人拟稿中的计划");
        jdbc.update("delete from DYN_OM_MEMBER where PLAN_ID=?",id);
        jdbc.update("delete from DYN_OM_PLAN where ID=?",id);
    }

    public void read(HttpServletRequest req) {
        todos.read(param(req,"officeId"),month(req),param(req,"scene"),user(req),req.getRemoteAddr());
    }

    public void export(HttpServletRequest req, HttpServletResponse response) throws IOException {
        String user = user(req), month = month(req), kind = param(req,"kind");
        Map<String,Object> office = office(data.offices(),param(req,"officeId"),user);
        String id = text(office.get("id")), cutoff = "";
        boolean admin = data.isAdministrator(user);
        List<Map<String,Object>> plans;
        if ("report".equals(kind)) {
            Map<String,Object> report = visibleReport(id,month,user,admin);
            require(report != null,"本月尚未报送");
            cutoff = text(report.get("cutoff"));
            plans = list(report,"plans");
        } else {
            require("plan".equals(kind) || "summary".equals(kind),"请选择计划表或总结表");
            plans = visiblePlans(id,month,user,admin || members(office,"directors").containsKey(user),true);
        }
        OfficeMonthlyExcel.write(response,text(office.get("name")),month,kind,cutoff,plans);
    }
}
