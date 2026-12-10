package avicit.pb.partyscore;

import avicit.platform6.api.session.SessionHelper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.servlet.http.HttpServletRequest;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.util.*;

import static avicit.pb.partyscore.ScoreRules.*;

@Service
public class ScoreService {
    static final String MAIN = "DYN_PARTY_SCORE", ITEM = "DYN_PARTY_SCORE_ITEM";
    static final String RULE = "DYN_PARTY_SCORE_RULE", GRANT = "DYN_PARTY_SCORE_GRANT";
    static final String AUDIT = "ID,CREATED_BY,CREATION_DATE,LAST_UPDATED_BY,LAST_UPDATE_DATE,LAST_UPDATE_IP,VERSION,ORG_IDENTITY,CREATED_DEPT";
    static final String AUDIT_VALUES = "?,?,sysdate,?,sysdate,?,0,?,?";
    static final String UPDATE = ",LAST_UPDATED_BY=?,LAST_UPDATE_DATE=sysdate,LAST_UPDATE_IP=?,VERSION=VERSION+1";

    private static final String PROCESS = "coalesce(a.PROCESS_ID,i.PROCESS_ID)";
    private static final String LIVE_TASK = "t.PROCINST_=" + PROCESS + " and t.TASK_STATE_='1' and t.TASK_FINISHED_='0' and t.END_ is null";
    private static final String DETAIL = "select i.*,to_char(i.EVENT_DATE,'YYYY-MM-DD') EVENT_DATE_TEXT,"
            + "to_char(a.SUBMITTED_AT,'YYYY-MM-DD') SUBMITTED_DATE,coalesce(a.APPLICANT_ID,a.CREATED_BY) APPLICANT_ID,"
            + "coalesce(a.APPLICANT_DEPT_ID,a.CREATED_DEPT) APPLICANT_DEPT_ID,a.PARTY_ID APPLICANT_PARTY_ID,"
            + "u.NAME APPLICANT_NAME,ap.PARTY_NAME APPLICANT_PARTY_NAME,a.PROCESS_ID MAIN_PROCESS_ID,"
            + "(select min(DEPT_NAME) from SYS_DEPT_V where ID=coalesce(a.APPLICANT_DEPT_ID,a.CREATED_DEPT)) DEPT_NAME,"
            + "case when i.RESULT_CODE='DRAFT' then '拟稿' when h.STATE_='suspended' then '已挂起' "
            + "when i.RESULT_CODE='ACTIVE' and h.END_ is not null then '已终止' when i.RESULT_CODE='ACTIVE' then '办理中' "
            + "when i.RESULT_CODE='APPROVED' and a.PROCESS_ID is not null and i.SOURCE_TYPE='OFFICE' then '已办结' "
            + "when i.RESULT_CODE='APPROVED' then '同意办结' else '不同意办结' end FLOW_STATE,"
            + "(select max(t.TASK_TITLE_) from BPM_HIST_TASK_V t where " + LIVE_TASK + ") FLOW_STEP,"
            + "(select max(coalesce(w.NAME,actor.NAME)) from BPM_HIST_TASK_V t left join SYS_USER actor on actor.ID=t.ASSIGNEE_ "
            + "left join SYS_USER w on w.ID=t.WORKHAND_USER_ where " + LIVE_TASK + ") FLOW_HANDLER,"
            + "p.PARTY_NAME,r.CATEGORY,r.GROUP_NAME,coalesce(i.RULE_NAME_AT_SUBMIT,r.RULE_NAME) RULE_NAME,"
            + "coalesce(i.BASIS_AT_SUBMIT,r.BASIS) BASIS,r.GROUP_CAP,(select min(c.PARENT_CAP) from DYN_PARTY_SCORE_RULE c "
            + "where c.CATEGORY=r.CATEGORY and c.DEDUCTION=r.DEDUCTION) PARENT_CAP,coalesce(i.DEDUCT_AT_SUBMIT,r.DEDUCTION) DEDUCTION,"
            + "case when i.SOURCE_TYPE='SELF' and exists (select 1 from " + ITEM + " o where o.SOURCE_TYPE='OFFICE' "
            + "and o.RESULT_CODE='APPROVED' and (o.ID=i.DUPLICATE_ITEM_ID or o.DUPLICATE_ITEM_ID=i.ID)) then 1 else 0 end DUPLICATE_EXCLUDED ";
    private static final String FROM = " from " + ITEM + " i join " + RULE + " r on r.ID=i.RULE_ID"
            + " join " + MAIN + " a on a.ID=i.SCORE_ID left join PARTY_ORGANIZATION p on p.ID=i.PARTY_ID"
            + " left join PARTY_ORGANIZATION ap on ap.ID=a.PARTY_ID left join SYS_USER u on u.ID=coalesce(a.APPLICANT_ID,a.CREATED_BY)"
            + " left join BPM_HIST_PROCINST h on h.DBID_=" + PROCESS;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private ScoreAccess access;
    @Autowired private ScoreFlow flow;

    Map<String, Object> options(HttpServletRequest request) {
        String user = access.user(request);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("parties", jdbc.queryForList("select p.ID,p.PARTY_NAME from PARTY_ORGANIZATION p where "
                + ScoreAccess.partyPredicate("p") + " order by p.TREE_SORT,p.PARTY_NAME,p.ID"));
        data.put("myParty", access.myParty(user));
        data.put("levels", LEVELS);
        data.put("categories", jdbc.queryForList("select CATEGORY from " + RULE + " group by CATEGORY order by min(SORT_NO)", String.class));
        data.put("rules", optionsFor(SessionHelper.getCurrentDeptId(request)));
        data.put("admin", access.role(user, "平台管理员"));
        data.put("applicant", user);
        data.put("applicantName", access.userName(user));
        String dept = SessionHelper.getCurrentDeptId(request);
        data.put("dept", dept);
        data.put("deptName", access.deptName(dept));
        return data;
    }

    List<Map<String, Object>> applicantGrants() {
        return jdbc.queryForList("select RULE_ID,DEPT_ID from " + GRANT);
    }

    private List<Map<String, Object>> optionsFor(String dept) {
        List<Map<String, Object>> rows = jdbc.queryForList("select r.ID,r.CATEGORY,r.GROUP_NAME,r.RULE_NAME,r.BASIS,r.LAUNCH_SCOPE,r.SELF_CATEGORY,r.DEDUCTION,"
                + "case when exists (select 1 from " + GRANT + " g where g.DEPT_ID=? and g.RULE_ID=r.ID) then 1 else 0 end OFFICE_ALLOWED,"
                + "r.FIXED_OPTIONS,r.DEFAULT_POINTS from " + RULE + " r where r.ENABLED=1 order by r.SORT_NO,r.ID", dept);
        rows.forEach(row -> row.put("DEFAULT_POINTS", defaultPoints(row)));
        return rows;
    }

    List<Map<String, Object>> search(Map<String, String> filters, HttpServletRequest request, Object... detailIds) {
        return search(filters, request, false, detailIds);
    }

    List<Map<String, Object>> annualItems(Map<String, String> filters, HttpServletRequest request) {
        Map<String, String> query = new HashMap<>(filters);
        query.remove("source");
        query.remove("state");
        return search(query, request, true, new Object[0]);
    }

    private List<Map<String, Object>> search(Map<String, String> filters, HttpServletRequest request, boolean annual, Object[] detailIds) {
        List<Object> params = new ArrayList<>();
        String user = access.user(request);
        String source = text(filters.get("source"));
        require(source.isEmpty() || SELF.equals(source) || OFFICE.equals(source), "申报来源无效");
        StringJoiner scopes = new StringJoiner(" or ", " where (", ")");
        if (annual) {
            scopes.add("i.ID in (" + access.scopeByMethod(request, "selectVisibleAnnualScoreItemIds") + ")");
        } else if (source.isEmpty() || SELF.equals(source)) {
            scopes.add("(i.SOURCE_TYPE='SELF' and i.ID in (" + access.scope(request, SELF) + "))");
        }
        if (!annual && (source.isEmpty() || OFFICE.equals(source))) {
            boolean allOffice = access.role(user, "党委一级管理员");
            scopes.add("(i.SOURCE_TYPE='OFFICE' and i.ID in (" + access.scope(request, OFFICE) + ")"
                    + (allOffice ? ")" : " and a.CREATED_BY=?)"));
            if (!allOffice) params.add(user);
        }
        StringBuilder where = new StringBuilder(scopes.toString());
        filter(where, params, detailIds.length == 2 ? "i.SCORE_ID" : "i.ID", detailIds.length == 0 ? "" : detailIds[0]);
        filter(where, params, "i.PARTY_ID", filters.get("party"));
        filter(where, params, "r.CATEGORY", filters.get("category"));
        filter(where, params, "i.SOURCE_TYPE", filters.get("source"));
        filter(where, params, "i.RESULT_CODE", filters.get("state"));
        String year = text(filters.get("year"));
        if (!year.isEmpty()) {
            require(year.matches("[0-9]{4}"), "请填写四位考核年度");
            filter(where, params, "i.SCORE_YEAR", Integer.valueOf(year));
        }
        String name = text(filters.get("keyword"));
        if (!name.isEmpty()) {
            where.append(" and (i.ITEM_NOTE like ? or coalesce(i.RULE_NAME_AT_SUBMIT,r.RULE_NAME) like ? or p.PARTY_NAME like ?)");
            Collections.addAll(params, "%" + name + "%", "%" + name + "%", "%" + name + "%");
        }
        return jdbc.queryForList(DETAIL + FROM + where + " order by a.CREATION_DATE desc,a.ID,i.ROW_NO", params.toArray());
    }

    private void filter(StringBuilder where, List<Object> params, String col, Object value) {
        if (text(value).isEmpty()) return;
        where.append(" and ").append(col).append("=?");
        params.add(value);
    }

    List<Map<String, Object>> allItems(String score) {
        return jdbc.queryForList(DETAIL + FROM + " where i.SCORE_ID=? order by i.ROW_NO", score);
    }

    Map<String, Object> item(String id) {
        return one(DETAIL + FROM + " where i.ID=?", "明细不存在", id);
    }

    List<Map<String, Object>> visibleItems(String id, HttpServletRequest request) {
        return search(Collections.singletonMap("source", OFFICE), request, id, "i.SCORE_ID");
    }

    boolean hasOfficeProcess(String id) {
        return jdbc.queryForObject("select count(*) from " + MAIN + " where ID=? and SOURCE_TYPE='OFFICE' and PROCESS_ID is not null",
                Integer.class, id) == 1;
    }

    String officeProcess(String id) {
        require(hasOfficeProcess(id), "归口流程不存在");
        return jdbc.queryForObject("select PROCESS_ID from " + MAIN + " where ID=?", String.class, id);
    }

    Map<String, Object> one(String sql, String error, Object... args) {
        List<Map<String, Object>> rows = jdbc.queryForList(sql, args);
        require(rows.size() == 1, error);
        return rows.get(0);
    }

    private Map<String, Object> ownedDraft(String id, HttpServletRequest request, boolean lock) {
        Map<String, Object> main = one("select * from " + MAIN + " where ID=? and CREATED_BY=?" + (lock ? " for update" : ""),
                "当前申报不存在或不属于你", id, access.user(request));
        require(main.get("SUBMITTED_AT") == null && jdbc.queryForObject("select count(*) from " + ITEM
                + " where SCORE_ID=? and RESULT_CODE<>'DRAFT'", Integer.class, id) == 0, "只能修改或删除实际处于拟稿中的申报");
        return main;
    }

    Map<String, Object> draft(String id, HttpServletRequest request) {
        access.user(request);
        if (id.isEmpty()) return Collections.emptyMap();
        Map<String, Object> main = ownedDraft(id, request, false);
        List<Map<String, Object>> items = allItems(id);
        require(items.stream().allMatch(item -> text(item.get("PROCESS_ID")).isEmpty()), "请从流程详细打开拟稿待办");
        main.put("items", items);
        if (!items.isEmpty()) {
            Map<String, Object> first = items.get(0);
            for (String column : Arrays.asList("APPLICANT_ID", "APPLICANT_NAME", "APPLICANT_DEPT_ID", "APPLICANT_PARTY_ID",
                    "APPLICANT_PARTY_NAME", "DEPT_NAME")) main.put(column, first.get(column));
        }
        return main;
    }

    @Transactional(rollbackFor = Exception.class)
    public String launch(String id, String source, String yearText, Map<String, String> fields,
                       List<Map<String, Object>> rows, HttpServletRequest request) throws Exception {
        String user = access.user(request);
        require(!rows.isEmpty(), "请添加计分明细");
        require(SELF.equals(source) || OFFICE.equals(source), "请选择申报入口");
        require(yearText.matches("[1-9][0-9]{3}"), "请选择考核年度");
        int year = Integer.parseInt(yearText);
        boolean office = OFFICE.equals(source);
        require(year >= currentYear() && year <= LAST_YEAR, "请选择考核年度");
        String applicant = user, party = access.myParty(user), dept = SessionHelper.getCurrentDeptId(request);
        if (access.role(user, "平台管理员")) {
            applicant = text(fields.getOrDefault("applicant", applicant));
            party = text(fields.getOrDefault("party", party));
            dept = text(fields.getOrDefault("department", dept));
            require(!access.userName(applicant).isEmpty(), "请选择申报人");
            require(dept.isEmpty() || !access.deptName(dept).isEmpty(), "请选择所在单位");
            require(party.isEmpty() || jdbc.queryForObject("select count(*) from PARTY_ORGANIZATION where ID=?", Integer.class, party) == 1,
                    "请选择所在党组织");
        }
        require(!SELF.equals(source) || !party.isEmpty(), "请先确定申报人所在党组织");
        List<Map<String, Object>> details = new ArrayList<>();
        Set<String> reservations = new HashSet<>();
        for (Map<String, Object> row : rows) {
            Map<String, Object> item = validateItem(row, source, party, dept);
            item.put("ID", id());
            item.put("ROW_NO", details.size() + 1);
            if (!"1".equals(text(item.get("DEDUCTION")))) {
                String key = reservation(year, text(item.get("PARTY_ID")), text(item.get("RULE_ID")));
                require(reservations.add(key), duplicateMessage(item));
                checkAvailable(year, text(item.get("PARTY_ID")), text(item.get("RULE_ID")), "", id, text(item.get("RULE_NAME")));
                item.put("RESERVED_KEY", key);
            }
            details.add(item);
        }
        details.sort(Comparator.comparing(item -> text(item.get("RESERVED_KEY"))));
        String process = "";
        if (id.isEmpty()) {
            id = id();
            jdbc.update("insert into " + MAIN + " (" + AUDIT + ",PARTY_ID,SOURCE_TYPE,APPLICANT_ID,APPLICANT_DEPT_ID,SCORE_YEAR)"
                            + " values (" + AUDIT_VALUES + ",?,?,?,?,?)", args(audit(id, request), party, source, applicant, dept, year));
        } else {
            Map<String, Object> draft = ownedDraft(id, request, true);
            require(source.equals(draft.get("SOURCE_TYPE")), "请选择对应的申报入口");
            require(jdbc.queryForObject("select count(*) from " + ITEM + " where SCORE_ID=? and PROCESS_ID is not null",
                    Integer.class, id) == 0, "请从流程详细打开拟稿待办");
            process = text(draft.get("PROCESS_ID"));
            if (!process.isEmpty()) flow.requireDraft(process, user);
            jdbc.update("update " + MAIN + " set PARTY_ID=?,APPLICANT_ID=?,APPLICANT_DEPT_ID=?,SCORE_YEAR=?" + UPDATE + " where ID=?",
                    party, applicant, dept, year, user, SessionHelper.getClientIp(request), id);
            jdbc.update("delete from " + ITEM + " where SCORE_ID=?", id);
        }
        for (Map<String, Object> item : details) {
            Object key = item.get("RESERVED_KEY");
            try {
                jdbc.update("insert into " + ITEM + " (" + AUDIT
                                + ",SCORE_ID,PARTY_ID,ROW_NO,RULE_ID,AWARD_LEVEL,POINTS,SOURCE_TYPE,EVENT_DATE,ITEM_NOTE"
                                + ",SCORE_YEAR,RESERVED_KEY,SECRETARY_ID,RESULT_CODE"
                                + ",RULE_NAME_AT_SUBMIT,BASIS_AT_SUBMIT,OPTIONS_AT_SUBMIT,MIN_AT_SUBMIT,MAX_AT_SUBMIT,DEDUCT_AT_SUBMIT)"
                                + " values (" + AUDIT_VALUES + ",?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
                        withRuleSnapshot(item, args(audit(text(item.get("ID")), request), id, item.get("PARTY_ID"), item.get("ROW_NO"),
                                item.get("RULE_ID"), item.get("AWARD_LEVEL"), item.get("POINTS"), source,
                                item.get("EVENT_DATE"), item.get("ITEM_NOTE"), year, key,
                                flow.secretary(text(item.get("PARTY_ID"))), "DRAFT")));
            } catch (DataIntegrityViolationException ex) {
                if (key != null && isDuplicateKey(ex)) throw new IllegalArgumentException(duplicateMessage(item));
                throw ex;
            }
        }
        if (office) {
            if (process.isEmpty()) process = flow.startOffice(id, request);
            return flow.draftUrl(process, user);
        }
        String firstDraft = "";
        for (Map<String, Object> item : details) {
            process = flow.startSelf(text(item.get("ID")), text(item.get("RULE_NAME")), request);
            if (Integer.valueOf(1).equals(item.get("ROW_NO"))) firstDraft = flow.draftUrl(process, user);
        }
        return firstDraft;
    }

    Map<String, Object> validateItem(Map<String, Object> row, String source, String ownParty, String dept) {
        return validateItem(row, source, ownParty, dept, Collections.emptyMap());
    }

    Map<String, Object> validateItem(Map<String, Object> row, String source, String ownParty, String dept, Map<String, Object> original) {
        Map<String, Object> item = new LinkedHashMap<>(row);
        String party = SELF.equals(source) ? ownParty : text(item.get("PARTY_ID"));
        require(!party.isEmpty() && jdbc.queryForObject("select count(*) from PARTY_ORGANIZATION p where p.ID=? and "
                + ScoreAccess.partyPredicate("p"), Integer.class, party) == 1, "请选择实际基层党组织");
        String ruleId = text(item.get("RULE_ID"));
        Map<String, Object> rule = one("select * from " + RULE + " where ID=?", "请选择计分依据", ruleId);
        boolean sameRule = ruleId.equals(original.get("RULE_ID"));
        if (sameRule) {
            rule = submittedRule(original);
        } else {
            require("1".equals(text(rule.get("ENABLED"))), "该指标已停用：" + rule.get("RULE_NAME"));
            String scope = text(rule.get("LAUNCH_SCOPE"));
            require(SELF.equals(source) ? (SELF.equals(scope) || BOTH.equals(scope)) && "0".equals(text(rule.get("DEDUCTION")))
                    : (OFFICE.equals(scope) || BOTH.equals(scope)) && jdbc.queryForObject(
                    "select count(*) from " + GRANT + " where DEPT_ID=? and RULE_ID=?", Integer.class, dept, ruleId) == 1,
                    "无权发起该计分依据：" + rule.get("RULE_NAME"));
        }
        String level = text(item.get("AWARD_LEVEL"));
        require(level.isEmpty() || LEVELS.contains(level), "获奖级别无效");
        BigDecimal value = decimal(item.get("POINTS"), "分数");
        item.put("PARTY_ID", party);
        item.put("RULE_ID", ruleId);
        item.put("AWARD_LEVEL", level);
        item.put("POINTS", value);
        item.put("EVENT_DATE", eventDate(item.get("EVENT_DATE_TEXT")));
        item.put("ITEM_NOTE", limit(item.get("ITEM_NOTE"), 500, "积分说明"));
        for (String column : Arrays.asList("RULE_NAME", "BASIS", "FIXED_OPTIONS", "MIN_SCORE", "MAX_SCORE", "DEDUCTION")) {
            item.put(column, rule.get(column));
        }
        return item;
    }

    Map<String, Object> submittedRule(Map<String, Object> row) {
        Map<String, Object> rule = new LinkedHashMap<>();
        for (String column : Arrays.asList("CATEGORY", "RULE_NAME", "BASIS", "DEDUCTION")) rule.put(column, row.get(column));
        rule.put("ID", row.get("RULE_ID"));
        rule.put("FIXED_OPTIONS", row.get("OPTIONS_AT_SUBMIT"));
        rule.put("MIN_SCORE", row.get("MIN_AT_SUBMIT"));
        rule.put("MAX_SCORE", row.get("MAX_AT_SUBMIT"));
        return rule;
    }

    static final String SNAPSHOT = "RULE_NAME_AT_SUBMIT=?,BASIS_AT_SUBMIT=?,OPTIONS_AT_SUBMIT=?,MIN_AT_SUBMIT=?,MAX_AT_SUBMIT=?,DEDUCT_AT_SUBMIT=?";

    static Object[] withRuleSnapshot(Map<String, Object> item, Object[] before, Object... after) {
        List<Object> arguments = new ArrayList<>(Arrays.asList(before));
        for (String column : Arrays.asList("RULE_NAME", "BASIS", "FIXED_OPTIONS", "MIN_SCORE", "MAX_SCORE", "DEDUCTION")) arguments.add(item.get(column));
        Collections.addAll(arguments, after);
        return arguments.toArray();
    }

    void checkAvailable(int year, String party, String rule, String item, String form, String name) {
        String sql = "select count(*) from " + ITEM + " i join " + RULE + " r on r.ID=i.RULE_ID"
                + " where i.SCORE_YEAR=? and i.PARTY_ID=? and i.RULE_ID=? and i.RESULT_CODE in ('DRAFT','ACTIVE','APPROVED')"
                + " and coalesce(i.DEDUCT_AT_SUBMIT,r.DEDUCTION)=0";
        List<Object> args = new ArrayList<>(Arrays.asList(year, party, rule));
        if (!item.isEmpty()) {
            sql += " and i.ID<>?";
            args.add(item);
        }
        if (!form.isEmpty()) {
            sql += " and i.SCORE_ID<>?";
            args.add(form);
        }
        require(jdbc.queryForObject(sql, Integer.class, args.toArray()) == 0, duplicateMessage(name));
    }

    void checkNewRule(String yearText, String party, String rule, HttpServletRequest request) {
        access.user(request);
        require(yearText.matches("[0-9]{4}") && !party.isEmpty(), "请先选择考核年度和党组织");
        Map<String,Object> indicator = one("select RULE_NAME,DEDUCTION from " + RULE + " where ID=?", "请选择计分依据", rule);
        if (!"1".equals(text(indicator.get("DEDUCTION")))) {
            checkAvailable(Integer.parseInt(yearText), party, rule, "", "", text(indicator.get("RULE_NAME")));
        }
    }

    String reservationForEdit(Map<String,Object> values, Map<String,Object> original) {
        if ("1".equals(text(values.get("DEDUCTION")))) return null;
        if (Objects.equals(values.get("PARTY_ID"), original.get("PARTY_ID"))
                && Objects.equals(values.get("RULE_ID"), original.get("RULE_ID"))) return text(original.get("RESERVED_KEY"));
        int year = Integer.parseInt(text(original.get("SCORE_YEAR")));
        String party = text(values.get("PARTY_ID")), rule = text(values.get("RULE_ID"));
        checkAvailable(year, party, rule, text(original.get("ID")), "", text(values.get("RULE_NAME")));
        return reservation(year, party, rule);
    }

    static String duplicateMessage(Map<String, Object> item) {
        return duplicateMessage(text(item.get("RULE_NAME")));
    }

    static String duplicateMessage(String indicator) {
        return "本党组织在该考核年度已申报加分指标「" + indicator + "」";
    }

    @Transactional(rollbackFor = Exception.class)
    public void delete(List<String> selected, HttpServletRequest request) throws Exception {
        require(!selected.isEmpty(), "请选择拟稿申报");
        Set<String> ids = new TreeSet<>(selected);
        Set<String> processes = new LinkedHashSet<>();
        for (String id : ids) {
            Map<String, Object> owned = ownedDraft(id, request, false);
            String process = text(owned.get("PROCESS_ID"));
            if (!process.isEmpty() && processes.add(process)) flow.lockDraft(process, access.user(request));
            for (String itemProcess : jdbc.queryForList("select PROCESS_ID from " + ITEM
                    + " where SCORE_ID=? and PROCESS_ID is not null order by PROCESS_ID", String.class, id)) {
                if (processes.add(itemProcess)) flow.lockDraft(itemProcess, access.user(request));
            }
            Map<String, Object> draft = ownedDraft(id, request, true);
            String scope = access.scope(request, text(draft.get("SOURCE_TYPE")));
            int visible = jdbc.queryForObject("select count(*) from " + ITEM + " where SCORE_ID=? and ID in (" + scope + ")", Integer.class, id);
            int count = jdbc.queryForObject("select count(*) from " + ITEM + " where SCORE_ID=?", Integer.class, id);
            require(count > 0 && visible == count, "选中的申报含有超出数据授权范围的明细");
        }
        for (String process : processes) flow.deleteDraft(process);
        for (String id : ids) {
            jdbc.update("delete from " + ITEM + " where SCORE_ID=?", id);
            jdbc.update("delete from " + MAIN + " where ID=?", id);
        }
    }

    static boolean isDuplicateKey(DataIntegrityViolationException error) {
        Throwable cause = error.getMostSpecificCause();
        if (!(cause instanceof SQLException)) return false;
        int code = ((SQLException) cause).getErrorCode();
        return code == -6602 || code == 1;
    }

    List<Object> audit(String id, HttpServletRequest request) {
        String user = access.user(request);
        return Arrays.asList(id, user, user, SessionHelper.getClientIp(request),
                SessionHelper.getCurrentOrgIdentity(request), SessionHelper.getCurrentDeptId(request));
    }

    static Object[] args(List<Object> first, Object... rest) {
        List<Object> all = new ArrayList<>(first);
        Collections.addAll(all, rest);
        return all.toArray();
    }
}
