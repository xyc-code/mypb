package avicit.pb.partyscore;

import avicit.platform6.api.session.SessionHelper;
import avicit.platform6.bpm.api.ProcessDefinition;
import avicit.platform6.bpm.api.ProcessEngine;
import avicit.platform6.bpm.api.vo.WorkHandUsers;
import avicit.platform6.bpm.pvm.internal.identity.impl.MembershipImpl;
import avicit.platform6.bpm.pvm.internal.model.ProcessDefinitionImpl;
import avicit.platform6.bpm.web.service.BpmOperateService;
import avicit.platform6.bpmreform.bpmbusiness.dto.FormSecurity;
import avicit.platform6.bpmreform.bpmbusiness.service.BusinessService;
import org.hibernate.SessionFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.servlet.http.HttpServletRequest;
import java.util.*;

import static avicit.pb.partyscore.ScoreRules.*;
import static avicit.pb.partyscore.ScoreService.*;

@Service
public class ScoreFlow {
    static final String FORM = "PARTYSCORE";
    static final String DRAFT = "taskDraft", FINAL = "taskFinal", SECRETARY = "taskSecretary", FIRST = "taskOffice";
    static final String AGREE = "to endApproved", SCORED = "endScored", DECISION = "REVIEW_DECISION";
    static final String BRANCH = "SCORE_PARTY_ID";
    static final String NATIVE = "redirect:/platform/bpm/business/detail?extType=2&id=";
    private static final List<String> TASK_TABLES = Arrays.asList("BPM_TASK", "BPM_TASK_EXT1", "BPM_TASK_EXT2", "BPM_TASK_EXT3",
            "BPM_TASK_EXT4", "BPM_TASK_EXT5", "BPM_TASK_EXT6", "BPM_TASK_EXT7", "BPM_TASK_EXT8");
    private static final String PARTS = String.join(" union all ", TASK_TABLES.stream()
            .map(table -> "select DBID_,PROCINST_,ASSIGNEE_,ACTIVITY_NAME_,EXECUTION_ID_ from " + table + " where PROCINST_=?")
            .toArray(String[]::new));
    @Autowired private JdbcTemplate jdbc;
    @Autowired private ProcessEngine engine;
    @Autowired private BpmOperateService bpm;
    @Autowired private BusinessService business;
    @Autowired private SessionFactory hibernate;
    @Autowired private ScoreAccess access;
    @Autowired private ScoreService scores;

    String secretary(String party) {
        List<String> ids = jdbc.queryForList("select distinct m.USER_ID from PARTY_ORGAN_MEMBER m join SYS_LOOKUP_V l "
                + "on l.LOOKUP_TYPE='PARTY_POST' and l.LOOKUP_CODE=m.USER_POST and l.SYS_APPLICATION_ID='1' join SYS_USER u on u.ID=m.USER_ID "
                + "where m.PARTY_ID=? and nvl(m.VALID_FLAG,'1')='1' and u.STATUS='1' "
                + "and l.LOOKUP_NAME in ('党支部书记','支部书记','党总支部书记','党总支书记','总支书记','党委书记','书记')", String.class, party);
        require(ids.size() == 1, "请核对目标基层党组织的书记任职，流程需要唯一的在任书记");
        return ids.get(0);
    }

    String startOffice(String id, HttpServletRequest request) {
        ProcessDefinition definition = engine.getRepositoryService().findProcessDefinitionByKey("partyscoreoffice");
        require(definition != null && !definition.isSuspended(), "请先发布归口单位加减分流程");
        Map<String, Object> vars = new HashMap<>();
        vars.put("id", id);
        vars.put("ID", id);
        vars.put("SCORE_TITLE", "归口单位加减分");
        String user = access.user(request);
        String process = bpm.startProcessInstanceById(definition.getId(), formCode(OFFICE), user,
                SessionHelper.getCurrentDeptId(request), vars);
        jdbc.update("update " + MAIN + " set PROCESS_ID=? where ID=?", process, id);
        hibernate.getCurrentSession().flush();
        requireDraft(process, user);
        return process;
    }

    void requireDraft(String process, String user) {
        List<Map<String, Object>> current = tasks(process);
        require(current.size() == 1 && DRAFT.equals(current.get(0).get("ACTIVITY_NAME_"))
                && user.equals(current.get(0).get("ASSIGNEE_")), "只能修改或删除实际处于拟稿中的申报");
    }

    void lockDraft(String process, String user) {
        List<Map<String, Object>> current = tasks(process);
        require(current.size() == 1 && DRAFT.equals(current.get(0).get("ACTIVITY_NAME_"))
                && user.equals(current.get(0).get("ASSIGNEE_")), "只能删除实际处于拟稿中的申报");
        Map<String, Object> locked = lockTask(process, text(current.get(0).get("DBID_")), user);
        require(locked != null && DRAFT.equals(locked.get("ACTIVITY_NAME_")), "只能删除实际处于拟稿中的申报");
    }

    String draftUrl(String process, String user) {
        String url = bpm.getTaskUrl(process, user);
        require(!text(url).isEmpty(), "无法打开 PB 拟稿待办");
        return url;
    }

    void deleteDraft(String process) throws Exception {
        engine.getExecutionService().deleteProcessInstanceCascade(process);
    }

    Map<String, Object> officeTask(String process, String taskId, String user) {
        return tasks(process).stream().filter(t -> taskId.equals(t.get("DBID_")) && user.equals(t.get("ASSIGNEE_")))
                .findFirst().orElseThrow(() -> new IllegalArgumentException("当前账号没有该流程待办"));
    }

    boolean isCompletedOfficeTask(String process, String taskId) {
        return jdbc.queryForObject("select count(*) from BPM_HIST_TASK_V where PROCINST_=? and DBID_=? and END_ is not null",
                Integer.class, process, taskId) > 0;
    }

    List<Map<String, Object>> officeItems(String id, Map<String, Object> task) {
        List<Map<String, Object>> rows = scores.allItems(id);
        if (SECRETARY.equals(task.get("ACTIVITY_NAME_"))) {
            String party = branch(text(task.get("EXECUTION_ID_")), text(task.get("PROCINST_")));
            require(!party.isEmpty(), "无法识别当前书记待办的党组织");
            rows.removeIf(row -> !party.equals(row.get("PARTY_ID")));
        }
        require(!rows.isEmpty(), "本流程待办没有可办理的计分明细");
        return rows;
    }

    String branch(String execution, String process) {
        return text(engine.getExecutionService().getVariables(execution, Collections.singleton(BRANCH), process).get(BRANCH));
    }

    void submitOffice(String id, String process, String user) {
        int updated = jdbc.update("update " + MAIN + " set SUBMITTED_AT=sysdate where ID=? and PROCESS_ID=? and SUBMITTED_AT is null", id, process);
        require(updated == 1, "申报已提交，请刷新");
        jdbc.update("update " + ITEM + " set RESULT_CODE='ACTIVE' where SCORE_ID=? and RESULT_CODE='DRAFT'", id);
    }

    void completeOffice(String id, String process, String user, boolean review) {
        require(jdbc.queryForObject("select count(*) from " + MAIN + " where ID=? and PROCESS_ID=?", Integer.class, id, process) == 1,
                "申报流程不存在");
        for (Map<String,Object> row : scores.allItems(id)) {
            if (!"ACTIVE".equals(row.get("RESULT_CODE"))) continue;
            boolean accepted = !review || accepted(row);
            writeResult(row, accepted, user);
        }
    }

    boolean canReview(Map<String,Object> task) {
        if (task == null || !FINAL.equals(task.get("ACTIVITY_NAME_"))) return false;
        String definition = jdbc.queryForObject("select PROCDEFID_ from BPM_HIST_PROCINST where DBID_=?", String.class, task.get("PROCINST_"));
        ProcessDefinition model = engine.getRepositoryService().findProcessDefinitionById(definition);
        return model instanceof ProcessDefinitionImpl && ((ProcessDefinitionImpl) model).findActivity(SCORED) != null;
    }

    private void saveDecision(Map<String,Object> row, Map<String,Object> input, HttpServletRequest request) {
        if ("1".equals(text(row.get("DEDUCTION"))) || !input.containsKey(DECISION)) return;
        String decision = text(input.get(DECISION));
        require(decision.isEmpty() || "0".equals(decision) || "1".equals(decision), "请选择是否同意");
        jdbc.update("update " + ITEM + " set REVIEW_DECISION=?" + UPDATE + " where ID=? and RESULT_CODE='ACTIVE'",
                decision.isEmpty() ? null : Integer.valueOf(decision), access.user(request), SessionHelper.getClientIp(request), row.get("ID"));
    }

    private boolean accepted(Map<String,Object> row) {
        if ("1".equals(text(row.get("DEDUCTION")))) return true;
        String decision = text(row.get(DECISION));
        require(!decision.isEmpty(), "请选择指标「" + row.get("RULE_NAME") + "」是否同意");
        return "1".equals(decision);
    }

    @Transactional(rollbackFor = Exception.class)
    public void saveOfficeTask(String id, String taskId, List<Map<String,Object>> changes, HttpServletRequest request) throws Exception {
        String process = scores.officeProcess(id);
        String user = access.user(request);
        Map<String,Object> task = officeTask(process, taskId, user);
        require(lockTask(process, taskId, user) != null, "当前账号没有该流程待办");
        Map<String,FormSecurity> security = taskFields(task);
        boolean review = canReview(task);
        Map<String,Map<String,Object>> byId = new HashMap<>();
        for (Map<String,Object> row : officeItems(id, task)) byId.put(text(row.get("ID")), row);
        for (Map<String,Object> input : changes) {
            String itemId = text(input.get("ID"));
            Map<String,Object> original = byId.get(itemId);
            require(original != null, "当前待办无权编辑该明细");
            if (review) saveDecision(original, input, request);
            else saveLink(original, task, input, request);
            Map<String,Object> edited = new LinkedHashMap<>(original);
            for (String field : ITEM_FIELDS) {
                if (editable(security.get(tag(field))) && input.containsKey(field)) edited.put(field, input.get(field));
            }
            String oldParty = text(original.get("PARTY_ID"));
            require(oldParty.equals(text(edited.get("PARTY_ID"))) || FIRST.equals(task.get("ACTIVITY_NAME_"))
                    || "taskDraft".equals(task.get("ACTIVITY_NAME_")), "书记确认期间不能更改接收党组织");
            if (ITEM_FIELDS.stream().noneMatch(f -> !text(original.get(f)).equals(text(edited.get(f))))) continue;
            Map<String,Object> values = scores.validateItem(edited, OFFICE, oldParty, text(original.get("APPLICANT_DEPT_ID")), original);
            Object party = values.get("PARTY_ID");
            String key = scores.reservationForEdit(values, original);
            try {
                jdbc.update("update " + ITEM + " set PARTY_ID=?,RULE_ID=?,AWARD_LEVEL=?,POINTS=?,SECRETARY_ID=?,EVENT_DATE=?,ITEM_NOTE=?,RESERVED_KEY=?,"
                            + SNAPSHOT + UPDATE + " where ID=? and SCORE_ID=?",
                    withRuleSnapshot(values, new Object[]{party, values.get("RULE_ID"), values.get("AWARD_LEVEL"), values.get("POINTS"),
                            oldParty.equals(party) ? original.get("SECRETARY_ID") : secretary(text(party)), values.get("EVENT_DATE"), values.get("ITEM_NOTE"), key},
                            user, SessionHelper.getClientIp(request), itemId, id));
            } catch (org.springframework.dao.DataIntegrityViolationException ex) {
                if (key != null && isDuplicateKey(ex)) throw new IllegalArgumentException(duplicateMessage(values));
                throw ex;
            }
        }
    }

    String startSelf(String id, String title, HttpServletRequest request) {
        ProcessDefinition definition = engine.getRepositoryService().findProcessDefinitionByKey("partyscoreself");
        require(definition != null && !definition.isSuspended(), "请先发布基层党组织加分流程");
        String user = access.user(request);
        String dept = SessionHelper.getCurrentDeptId(request);
        Map<String, Object> vars = new HashMap<>();
        vars.put("id", id);
        vars.put("ID", id);
        vars.put("SCORE_TITLE", "基层党组织加减分 - " + title);
        String process = bpm.startProcessInstanceById(definition.getId(), formCode(SELF), user, dept, vars);
        engine.getHistoryService().updateHisInstanceTitleCmd(process, text(vars.get("SCORE_TITLE")));
        jdbc.update("update " + ITEM + " set PROCESS_ID=? where ID=?", process, id);
        hibernate.getCurrentSession().flush();
        requireDraft(process, user);
        return process;
    }

    static String formCode(String source) {
        return SELF.equals(source) ? "PARTYSCORESELF" : "PARTYSCOREOFFICE";
    }

    private void advance(String process, String task, String user, String dept, String transition, String note) {
        bpm.completeTask(task, user, dept, transition,
                Collections.<String, List<MembershipImpl>>emptyMap(), Collections.<String, List<WorkHandUsers>>emptyMap(),
                Collections.<String, Object>emptyMap(), note, "", process);
        hibernate.getCurrentSession().flush();
    }

    List<Map<String, Object>> tasks(String process) {
        return jdbc.queryForList(PARTS, Collections.nCopies(TASK_TABLES.size(), process).toArray());
    }

    Map<String, Object> task(Map<String, Object> item, String taskId, String user, boolean lock) {
        String process = text(item.get("PROCESS_ID"));
        boolean draft = "DRAFT".equals(item.get("RESULT_CODE"));
        if (process.isEmpty() || (!draft && !"ACTIVE".equals(item.get("RESULT_CODE"))) || jdbc.queryForObject(
                "select count(*) from BPM_HIST_PROCINST where DBID_=? and END_ is null and STATE_<>'suspended'", Integer.class, process) != 1) return null;
        if (!lock) {
            return tasks(process).stream().filter(row -> user.equals(row.get("ASSIGNEE_"))
                    && (!draft || DRAFT.equals(row.get("ACTIVITY_NAME_")))
                    && (taskId.isEmpty() || taskId.equals(row.get("DBID_")))).findFirst().orElse(null);
        }
        Map<String, Object> task = lockTask(process, taskId, user);
        return draft && task != null && !DRAFT.equals(task.get("ACTIVITY_NAME_")) ? null : task;
    }

    private Map<String,Object> lockTask(String process, String taskId, String user) {
        for (String table : TASK_TABLES) {
            List<Map<String, Object>> rows = jdbc.queryForList("select DBID_,PROCINST_,ASSIGNEE_,ACTIVITY_NAME_,EXECUTION_ID_ from " + table
                    + " where PROCINST_=? and ASSIGNEE_=? and DBID_=? for update", process, user, taskId);
            if (!rows.isEmpty()) return rows.get(0);
        }
        return null;
    }

    Map<String, FormSecurity> fields(String definition, String node) throws Exception {
        Map<String, FormSecurity> fields = new LinkedHashMap<>();
        List<FormSecurity> rules = business.getFormSecuritys(definition, node);
        if (rules != null) {
            for (FormSecurity rule : rules) fields.put(rule.getTag(), rule);
        }
        return fields;
    }

    Map<String, FormSecurity> taskFields(Map<String, Object> task) throws Exception {
        String definition = jdbc.queryForObject("select PROCDEFID_ from BPM_HIST_PROCINST where DBID_=?", String.class, task.get("PROCINST_"));
        return fields(definition, text(task.get("ACTIVITY_NAME_")));
    }

    static boolean editable(FormSecurity rule) {
        return rule != null && !Integer.valueOf(0).equals(rule.getAccessibility()) && Integer.valueOf(1).equals(rule.getOperability());
    }

    static String tag(String field) {
        return ITEM + "__" + field;
    }

    void validateRequired(String id, String process, String definition, String node) throws Exception {
        Map<String, Object> row = scores.item(id);
        boolean selfDraft = SELF.equals(row.get("SOURCE_TYPE")) && DRAFT.equals(node) && "DRAFT".equals(row.get("RESULT_CODE"));
        require(process.equals(row.get("PROCESS_ID")) && (selfDraft || "ACTIVE".equals(row.get("RESULT_CODE"))), "该明细不在当前办理流程中");
        Map<String, FormSecurity> fields = fields(definition, node);
        validateRequiredFields(row, fields);
        if (selfDraft) {
            jdbc.update("update " + MAIN + " set SUBMITTED_AT=sysdate where ID=? and SUBMITTED_AT is null", row.get("SCORE_ID"));
            int updated = jdbc.update("update " + ITEM + " set RESULT_CODE='ACTIVE' where ID=? and PROCESS_ID=? and RESULT_CODE='DRAFT'", id, process);
            require(updated == 1, "申报已提交，请刷新");
        }
    }

    void validateRequiredFields(Map<String,Object> row, Map<String,FormSecurity> fields) {
        for (String field : Arrays.asList("score-source", "score-form-year")) {
            FormSecurity rule = fields.get(field);
            if (editable(rule) && Integer.valueOf(1).equals(rule.getRequired())) {
                String column = "score-source".equals(field) ? "SOURCE_TYPE" : "SCORE_YEAR";
                require(!text(row.get(column)).isEmpty(), "请填写" + rule.getTagName());
            }
        }
        for (String field : itemFields(text(row.get("SOURCE_TYPE")))) {
            FormSecurity rule = fields.get(tag(field));
            if (editable(rule) && Integer.valueOf(1).equals(rule.getRequired())) {
                require(!text(row.get(field)).isEmpty(), "请填写" + rule.getTagName());
            }
        }
    }

    List<Map<String, Object>> inbox(String source, HttpServletRequest request) {
        String user = access.user(request);
        List<Map<String, Object>> rows = jdbc.queryForList("select i.ID,coalesce(i.RULE_NAME_AT_SUBMIT,r.RULE_NAME) RULE_NAME,"
                + "i.ITEM_NOTE,i.SCORE_YEAR,i.SOURCE_TYPE,p.PARTY_NAME,"
                + "t.DBID_ TASK_ID,t.TASK_NAME_ NODE_NAME,t.PROCINST_ PROCESS_ID,a.PROCESS_ID MAIN_PROCESS_ID,a.ID SCORE_ID,i.RESULT_CODE,i.POINTS from BPM_HIST_TASK_V t"
                + " join " + MAIN + " a on a.PROCESS_ID=t.PROCINST_ or a.ID in (select x.SCORE_ID from " + ITEM + " x where x.PROCESS_ID=t.PROCINST_)"
                + " join " + ITEM + " i on i.SCORE_ID=a.ID and (i.PROCESS_ID=t.PROCINST_ or a.PROCESS_ID=t.PROCINST_)"
                + " join PARTY_ORGANIZATION p on p.ID=i.PARTY_ID"
                + " join " + RULE + " r on r.ID=i.RULE_ID"
                + " where t.TASK_STATE_='1' and t.TASK_FINISHED_='0' and t.END_ is null and t.ASSIGNEE_=?"
                + " and i.RESULT_CODE='ACTIVE' and t.TASK_NAME_=?"
                + (source.isEmpty() ? "" : " and i.SOURCE_TYPE=?") + " order by i.SCORE_YEAR desc,i.ID",
                source.isEmpty() ? new Object[]{user, FINAL} : new Object[]{user, FINAL, source});
        Map<String,Map<String,Object>> byTask = new LinkedHashMap<>();
        for (Map<String,Object> row : rows) {
            String taskId = text(row.get("TASK_ID"));
            if (!byTask.containsKey(taskId)) {
                row.put("TASK_URL", bpm.getTaskUrl(text(row.get("PROCESS_ID")), user));
                byTask.put(taskId, row);
                row.put("ITEM_COUNT", 0);
            }
            Map<String,Object> entry = byTask.get(taskId);
            entry.put("ITEM_COUNT", (Integer)entry.get("ITEM_COUNT") + 1);
        }
        return new ArrayList<>(byTask.values());
    }

    @Transactional(rollbackFor = Exception.class)
    public void saveTask(String id, String taskId, Map<String, Object> changes, HttpServletRequest request) throws Exception {
        String user = access.user(request), ip = SessionHelper.getClientIp(request);
        Map<String, Object> item = scores.item(id);
        Map<String, Object> task = task(item, taskId, user, true);
        require(task != null, "当前账号没有该明细的待办");
        final Map<String, Object> original = scores.item(id);
        Map<String, FormSecurity> fields = taskFields(task);
        Map<String, Object> edited = new LinkedHashMap<>(original);
        String source = text(item.get("SOURCE_TYPE"));
        if (canReview(task)) saveDecision(original, changes, request);
        else saveLink(original, task, changes, request);
        List<String> itemFields = itemFields(source);
        for (String field : itemFields) {
            if (editable(fields.get(tag(field))) && changes.containsKey(field)) edited.put(field, changes.get(field));
        }
        require(!SELF.equals(source) || Objects.equals(item.get("PARTY_ID"), edited.get("PARTY_ID")), "基层自报归属为发起党组织");
        require(FIRST.equals(task.get("ACTIVITY_NAME_")) || Objects.equals(item.get("PARTY_ID"), edited.get("PARTY_ID")),
                "书记待办已派送，党组织须保持为该待办的接收党组织");
        if (itemFields.stream().anyMatch(field -> !Objects.equals(text(original.get(field)), text(edited.get(field))))) {
            Map<String, Object> values = scores.validateItem(edited, source, text(item.get("PARTY_ID")), text(item.get("APPLICANT_DEPT_ID")), original);
            String key = scores.reservationForEdit(values, original);
            try {
                jdbc.update("update " + ITEM + " set PARTY_ID=?,RULE_ID=?,AWARD_LEVEL=?,POINTS=?,"
                                + "SECRETARY_ID=?,RESERVED_KEY=?,EVENT_DATE=?,ITEM_NOTE=?," + SNAPSHOT + UPDATE + " where ID=?",
                        withRuleSnapshot(values, new Object[]{values.get("PARTY_ID"), values.get("RULE_ID"), values.get("AWARD_LEVEL"),
                                values.get("POINTS"), values.get("PARTY_ID").equals(original.get("PARTY_ID"))
                                ? original.get("SECRETARY_ID") : secretary(text(values.get("PARTY_ID"))), key, values.get("EVENT_DATE"), values.get("ITEM_NOTE")},
                                user, ip, id));
            } catch (org.springframework.dao.DataIntegrityViolationException ex) {
                if (key != null && isDuplicateKey(ex)) throw new IllegalArgumentException(duplicateMessage(values));
                throw ex;
            }
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public void batch(List<String> ids, HttpServletRequest request) throws Exception {
        String user = access.user(request);
        List<Map<String, Object>> tasks = new ArrayList<>();
        Set<String> added = new HashSet<>();
        for (String id : new TreeSet<>(ids)) {
            Map<String, Object> task;
            Map<String, Object> item = scores.item(id);
            require(SELF.equals(item.get("SOURCE_TYPE")), "请打开归口主确认待办，核对整张申报后办结");
            task = task(item, "", user, false);
            require(task != null && FINAL.equals(task.get("ACTIVITY_NAME_")),
                    "所选明细中有记录不在你的最终确认待办");
            if (!added.add(text(task.get("DBID_")))) continue;
            task = lockTask(text(task.get("PROCINST_")), text(task.get("DBID_")), user);
            require(task != null && FINAL.equals(task.get("ACTIVITY_NAME_")), "所选明细待办已变化，请刷新");
            if (canReview(task)) {
                saveDecision(item, Collections.singletonMap(DECISION, 1), request);
                task.put("outcome", "to " + SCORED);
            } else task.put("outcome", AGREE);
            tasks.add(task);
        }
        require(!tasks.isEmpty(), "请选择待确认明细");
        for (Map<String, Object> task : tasks) {
            advance(text(task.get("PROCINST_")), text(task.get("DBID_")), user, SessionHelper.getCurrentDeptId(request),
                    text(task.get("outcome")), "批量确认");
        }
    }

    List<Map<String,Object>> linkOptions(String id, String taskId, HttpServletRequest request) {
        Map<String,Object> row = scores.item(id);
        String process = text(row.get("MAIN_PROCESS_ID"));
        Map<String,Object> task = process.isEmpty() ? task(row, taskId, access.user(request), false)
                : officeTask(process, taskId, access.user(request));
        require(task != null && FINAL.equals(task.get("ACTIVITY_NAME_")), "请从当前党建室最终待办关联申报");
        return matchingReports(row, request);
    }

    private List<Map<String,Object>> matchingReports(Map<String,Object> row, HttpServletRequest request) {
        Map<String,String> filters = new HashMap<>();
        filters.put("source", OFFICE.equals(row.get("SOURCE_TYPE")) ? SELF : OFFICE);
        filters.put("year", text(row.get("SCORE_YEAR")));
        filters.put("party", text(row.get("PARTY_ID")));
        List<Map<String,Object>> candidates = scores.search(filters, request);
        candidates.removeIf(r -> "1".equals(text(r.get("DEDUCTION"))) || !Arrays.asList("ACTIVE","APPROVED").contains(r.get("RESULT_CODE")));
        for (Map<String,Object> candidate : candidates)
            candidate.keySet().retainAll(Arrays.asList("ID","RULE_NAME","ITEM_NOTE","POINTS","SUBMITTED_DATE"));
        return candidates;
    }

    private void saveLink(Map<String,Object> row, Map<String,Object> task, Map<String,Object> input, HttpServletRequest request) {
        String target = text(input.get("LINK_REPORT_ID"));
        if (target.isEmpty()) return;
        require(FINAL.equals(task.get("ACTIVITY_NAME_")) && !"1".equals(text(row.get("DEDUCTION"))), "只能在最终办理节点关联加分申报");
        String own = text(row.get("ID"));
        jdbc.queryForList("select ID from " + ITEM + " where ID in (?,?) order by ID for update", own, target);
        require(matchingReports(row, request).stream().anyMatch(r -> target.equals(r.get("ID"))), "请选择同年度、本组织可见的另一来源申报");
        String office = OFFICE.equals(row.get("SOURCE_TYPE")) ? own : target;
        String self = office.equals(own) ? target : own;
        require(jdbc.queryForObject("select count(*) from " + ITEM + " where (DUPLICATE_ITEM_ID=? and ID<>?) or "
                + "(DUPLICATE_ITEM_ID=? and ID<>?) or (ID=? and DUPLICATE_ITEM_ID<>?) or (ID=? and DUPLICATE_ITEM_ID<>?)",
                Integer.class, self, office, office, self, office, self, self, office) == 0, "所选明细已与其他申报关联");
        jdbc.update("update " + ITEM + " set DUPLICATE_ITEM_ID=?" + UPDATE + " where ID=?",
                self, access.user(request), SessionHelper.getClientIp(request), office);
    }

    void complete(String id, String process, String end, String user) {
        Map<String,Object> row = scores.item(id);
        require(process.equals(row.get("PROCESS_ID")), "该明细不在当前办理流程中");
        writeResult(row, SCORED.equals(end) ? accepted(row) : "endApproved".equals(end), user);
    }

    private void writeResult(Map<String,Object> row, boolean accepted, String user) {
        int updated = jdbc.update("update " + ITEM + " set RESULT_CODE=?,"
                        + "RESERVED_KEY=case when ?=1 then RESERVED_KEY else null end,"
                        + "LAST_UPDATED_BY=?,LAST_UPDATE_DATE=sysdate,VERSION=VERSION+1 where ID=? and RESULT_CODE='ACTIVE'",
                accepted ? "APPROVED" : "REJECTED", accepted ? 1 : 0, user, row.get("ID"));
        require(updated == 1, "办理明细已更新，请刷新");
    }
}
