package avicit.pb.partyscore;

import avicit.platform6.api.session.SessionHelper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.servlet.http.HttpServletRequest;
import java.math.BigDecimal;
import java.util.*;

import static avicit.pb.partyscore.ScoreRules.*;
import static avicit.pb.partyscore.ScoreService.*;

@Service
public class ScoreIndicators {
    @Autowired private JdbcTemplate jdbc;
    @Autowired private ScoreAccess access;
    @Autowired private ScoreService scores;

    private String admin(HttpServletRequest request) {
        String user = access.user(request);
        require(access.role(user, "平台管理员"), "仅平台管理员可维护指标");
        return user;
    }

    Map<String, Object> data(HttpServletRequest request) {
        admin(request);
        Map<String, Object> result = new LinkedHashMap<>();
        List<Map<String, Object>> rules = jdbc.queryForList("select * from " + RULE + " order by SORT_NO,ID");
        rules.forEach(rule -> rule.put("DEFAULT_POINTS", defaultPoints(rule)));
        result.put("rules", rules);
        result.put("departments", platformDepartments());
        result.put("grants", jdbc.queryForList("select RULE_ID,DEPT_ID from " + GRANT));
        return result;
    }

    List<Map<String, Object>> platformDepartments() {
        return jdbc.queryForList("select d.ID,coalesce(v.DEPT_NAME,t.DEPT_NAME,d.DEPT_ALIAS,d.DEPT_CODE,d.ID) DEPT_NAME "
                + "from SYS_DEPT d left join (select ID,min(DEPT_NAME) DEPT_NAME from SYS_DEPT_V group by ID) v on v.ID=d.ID "
                + "left join (select SYS_DEPT_ID,min(DEPT_NAME) DEPT_NAME from SYS_DEPT_TL group by SYS_DEPT_ID) t on t.SYS_DEPT_ID=d.ID "
                + "order by DEPT_NAME,d.ID");
    }

    @Transactional
    public String save(Map<String, Object> input, HttpServletRequest request) {
        String user = admin(request);
        String ruleId = text(input.get("ID"));
        boolean add = ruleId.isEmpty();
        Map<String, Object> previous = Collections.emptyMap();
        if (add) ruleId = id();
        else {
            previous = scores.one("select VERSION,CATEGORY,GROUP_NAME,GROUP_CAP from " + RULE + " where ID=? for update", "指标不存在", ruleId);
            require(text(previous.get("VERSION")).equals(text(input.get("VERSION"))), "指标已更新，请刷新后再编辑");
        }
        String name = limit(input.get("RULE_NAME"), 83, "指标名称");
        String basis = limit(input.get("BASIS"), 650, "计分说明");
        require(!name.isEmpty(), "请填写指标名称");
        boolean deduction = "1".equals(text(input.get("DEDUCTION")));
        String category = text(input.get("CATEGORY"));
        Map<String,Object> caps = scores.one("select CATEGORY,min(PARENT_CAP) PARENT_CAP from " + RULE
                + " where CATEGORY=? and DEDUCTION=? group by CATEGORY", "请选择对应计分方向的分类", category, deduction ? 1 : 0);
        String scope = text(input.get("LAUNCH_SCOPE"));
        boolean self = SELF.equals(scope) || BOTH.equals(scope);
        require(self || OFFICE.equals(scope), "请选择发起权限");
        require(!self || !deduction, "基层党组织只发起加分指标");
        String selfCategory = self ? text(input.get("SELF_CATEGORY")) : null;
        require(!self || SELF_CATEGORIES.contains(selfCategory), "请选择基层加分类别");
        BigDecimal points = decimal(input.get("DEFAULT_POINTS"), "分数");
        Set<String> departments = departments(SELF.equals(scope) ? null : input.get("DEPARTMENTS"));
        if (add) {
            jdbc.update("insert into " + RULE + " (" + AUDIT
                    + ",CATEGORY,PARENT_CAP,RULE_NAME,BASIS,DEFAULT_POINTS,DEDUCTION,SELF_REPORT,LAUNCH_SCOPE,SELF_CATEGORY,ENABLED,SORT_NO)"
                    + " values (" + AUDIT_VALUES + ",?,?,?,?,?,?,?,?,?,1,0)", args(scores.audit(ruleId, request),
                    category, caps.get("PARENT_CAP"), name, basis.isEmpty() ? name : basis, points, deduction ? 1 : 0,
                    self ? 1 : 0, scope, selfCategory));
        } else {
            boolean sameCategory = category.equals(previous.get("CATEGORY"));
            jdbc.update("update " + RULE + " set CATEGORY=?,PARENT_CAP=?,GROUP_NAME=?,GROUP_CAP=?,RULE_NAME=?,BASIS=?,DEFAULT_POINTS=?,DEDUCTION=?,"
                            + "SELF_REPORT=?,LAUNCH_SCOPE=?,SELF_CATEGORY=?" + UPDATE + " where ID=?",
                    category, caps.get("PARENT_CAP"), sameCategory ? previous.get("GROUP_NAME") : null, sameCategory ? previous.get("GROUP_CAP") : null,
                    name, basis.isEmpty() ? name : basis, points, deduction ? 1 : 0, self ? 1 : 0, scope, selfCategory,
                    user, SessionHelper.getClientIp(request), ruleId);
        }

        List<String> before = jdbc.queryForList("select DEPT_ID from " + GRANT + " where RULE_ID=?", String.class, ruleId);
        for (String dept : before) {
            if (!departments.remove(dept)) jdbc.update("delete from " + GRANT + " where RULE_ID=? and DEPT_ID=?", ruleId, dept);
        }
        for (String dept : departments) {
            jdbc.update("insert into " + GRANT + " (" + AUDIT + ",RULE_ID,DEPT_ID) values (" + AUDIT_VALUES + ",?,?)",
                    args(scores.audit(id(), request), ruleId, dept));
        }
        return ruleId;
    }

    @Transactional
    public void toggle(String ruleId, boolean enabled, HttpServletRequest request) {
        String user = admin(request);
        require(jdbc.update("update " + RULE + " set ENABLED=?" + UPDATE + " where ID=?",
                enabled ? 1 : 0, user, SessionHelper.getClientIp(request), ruleId) == 1, "指标不存在");
    }

    @Transactional
    public void delete(String ruleId, HttpServletRequest request) {
        admin(request);
        scores.one("select ID from " + RULE + " where ID=? for update", "指标不存在", ruleId);
        String inUse = "该指标已有申报记录，请停用指标";
        require(jdbc.queryForObject("select count(*) from " + ITEM + " where RULE_ID=?", Integer.class, ruleId) == 0, inUse);
        jdbc.update("delete from " + GRANT + " where RULE_ID=?", ruleId);
        try {
            jdbc.update("delete from " + RULE + " where ID=?", ruleId);
        } catch (DataIntegrityViolationException ex) {
            if (jdbc.queryForObject("select count(*) from " + ITEM + " where RULE_ID=?", Integer.class, ruleId) > 0) {
                throw new IllegalArgumentException(inUse, ex);
            }
            throw ex;
        }
    }

    private Set<String> departments(Object value) {
        Set<String> departments = new LinkedHashSet<>();
        if (!(value instanceof List)) return departments;
        for (Object id : (List<?>) value) {
            String dept = text(id);
            require(jdbc.queryForObject("select count(*) from SYS_DEPT where ID=?", Integer.class, dept) > 0, "所选平台单位不存在");
            departments.add(dept);
        }
        return departments;
    }

}
