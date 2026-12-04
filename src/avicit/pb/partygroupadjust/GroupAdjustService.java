package avicit.pb.partygroupadjust;

import avicit.platform6.api.session.SessionHelper;
import avicit.platform6.bpm.api.ProcessDefinition;
import avicit.platform6.bpm.api.ProcessEngine;
import avicit.platform6.bpm.web.service.BpmOperateService;
import avicit.platform6.bpmreform.bpmbusiness.service.BusinessService;
import org.hibernate.SessionFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.servlet.http.HttpServletRequest;
import java.sql.Date;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class GroupAdjustService {
    static final String MAIN = "DYN_PARTY_GROUP_ADJUST";
    static final String ITEMS = "DYN_PARTY_GROUP_ADJUST_ITEM";
    static final String FORM = "DXZZTZ";
    static final String PROCESS = "dxzztz";
    private static final List<String> TASK_TABLES = Arrays.asList("BPM_TASK", "BPM_TASK_EXT1", "BPM_TASK_EXT2",
            "BPM_TASK_EXT3", "BPM_TASK_EXT4", "BPM_TASK_EXT5", "BPM_TASK_EXT6", "BPM_TASK_EXT7", "BPM_TASK_EXT8");
    private static final String DRAFT_TASK = "ACTIVITY_NAME_='taskDraft'";
    private static final String LEADER_PROFILE = "p.POST LEADER_JOB,"
            + "coalesce(floor((current_date-p.JOIN_PARTY)/365),0) PARTY_YEARS ";
    private static final String LEADER_MEMBER_JOIN = "left join PARTY_MEMBER p on p.ID=(select min(p2.ID) from PARTY_MEMBER p2 "
            + "where p2.USER_ID=u.ID and nvl(p2.STATUS,'1')<>'0') ";
    private static final String HAS_DRAFT_TASK = TASK_TABLES.stream()
            .map(table -> "exists (select 1 from " + table + " where PROCINST_=h.DBID_ and " + DRAFT_TASK + ")")
            .collect(Collectors.joining(" or ", "(", ")"));
    private static final String STATE = "case when a.APPLIED_DATE is not null then 'ended' "
            + "when a.PROCESS_INSTANCE_ID is null then 'draft' when h.END_ is not null then 'terminated' "
            + "when h.STATE_='suspended' then 'suspended' when " + HAS_DRAFT_TASK + " then 'draft' else 'active' end";
    private static final String LIST_COLUMNS = "a.ID,a.PARTY_NAME,a.MEETING_NAME,to_char(a.MEETING_DATE,'YYYY-MM-DD') MEETING_DATE,"
            + "a.GROUP_ACTION,a.LEADER_ACTION,a.PROCESS_INSTANCE_ID,"
            + "to_char(a.CREATION_DATE,'YYYY-MM-DD HH24:MI:SS') CREATED_AT," + STATE + " ADJUST_STATE";
    private static final String FROM = " from " + MAIN + " a left join BPM_HIST_PROCINST h on h.DBID_=a.PROCESS_INSTANCE_ID";
    @Autowired private JdbcTemplate jdbc;
    @Autowired private GroupAdjustPermission permission;
    @Autowired private ProcessEngine engine;
    @Autowired private BpmOperateService bpm;
    @Autowired private BusinessService bpmBusiness;
    @Autowired private SessionFactory hibernate;

    static String text(Object value) {
        return value == null ? "" : value.toString().trim();
    }

    static void require(boolean valid, String message) {
        if (!valid) throw new IllegalArgumentException(message);
    }

    static String login(HttpServletRequest request) {
        String user = text(SessionHelper.getLoginSysUserId(request));
        require(!user.isEmpty(), "请先登录");
        return user;
    }

    static String id() {
        return UUID.randomUUID().toString().replace("-", "");
    }

    static String field(Map<String, Object> row, String name, int maxLength) {
        String value = text(row.get(name));
        require(value.length() <= maxLength, name + "长度超过" + maxLength + "个字符");
        return value;
    }

    static Date date(Object value) {
        String input = text(value);
        if (input.isEmpty()) return null;
        try {
            return Date.valueOf(LocalDate.parse(input));
        } catch (DateTimeParseException ex) {
            throw new IllegalArgumentException("会议日期请填写为 yyyy-MM-dd");
        }
    }

    private String where(String keyword, String state, Map<String, String> search, List<Object> args, HttpServletRequest request) {
        String sql = " where a.ID in (" + permission.visibleIds(request) + ")";
        if (!text(keyword).isEmpty()) {
            sql += " and (a.PARTY_NAME like ? or a.MEETING_NAME like ? or exists (select 1 from " + ITEMS
                    + " d where d.ADJUST_ID=a.ID and (d.GROUP_NAME like ? or d.LEADER_NAME like ?)))";
            args.addAll(Collections.nCopies(4, "%" + keyword.trim() + "%"));
        }
        if (!text(state).isEmpty()) {
            sql += " and (" + STATE + ")=?";
            args.add(state);
        }
        for (String column : Arrays.asList("PARTY_NAME", "MEETING_NAME")) {
            String value = text(search.get(column));
            if (!value.isEmpty()) {
                sql += " and a." + column + " like ?";
                args.add("%" + value + "%");
            }
        }
        Date from = date(search.get("MEETING_DATE_BEGIN"));
        Date to = date(search.get("MEETING_DATE_END"));
        require(from == null || to == null || !from.after(to), "会议开始日期不能晚于结束日期");
        if (from != null) {
            sql += " and a.MEETING_DATE>=?";
            args.add(from);
        }
        if (to != null) {
            sql += " and a.MEETING_DATE<?";
            args.add(Date.valueOf(to.toLocalDate().plusDays(1)));
        }
        return sql;
    }

    public Map<String, Object> list(String keyword, String state, Map<String, String> search, int page, int size, HttpServletRequest request) {
        List<Object> args = new ArrayList<>();
        String from = FROM + where(keyword, state, search, args, request);
        long records = jdbc.queryForObject("select count(*)" + from, Long.class, args.toArray());
        int limit = Math.max(1, Math.min(100, size));
        int current = Math.max(1, page);
        args.add((long) current * limit);
        args.add((long) (current - 1) * limit);
        List<Map<String, Object>> rows = jdbc.queryForList("select * from (select q.*,rownum RN from (select "
                + LIST_COLUMNS + ",(select u.NAME from SYS_USER u where u.ID=a.CREATED_BY) DRAFTER_NAME"
                + from + " order by a.CREATION_DATE desc,a.ID) q where rownum<=?) where RN>?", args.toArray());
        addWorkflow(rows);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("page", current);
        result.put("total", (records + limit - 1) / limit);
        result.put("records", records);
        result.put("rows", rows);
        return result;
    }

    public List<Map<String, Object>> exportRows(String keyword, String state, Map<String, String> search, boolean details, HttpServletRequest request) {
        List<Object> args = new ArrayList<>();
        String where = where(keyword, state, search, args, request);
        String select = details ? "a.ID ADJUST_ID,d.ROW_NO,d.GROUP_NAME,d.LEADER_NAME,d.EMPLOYEE_CODE,"
                + "d.MEMBER_COUNT,d.LEADER_JOB,d.DEPARTMENT_NAME,d.PARTY_YEARS,d.REASON" : LIST_COLUMNS;
        List<Map<String, Object>> rows = jdbc.queryForList("select " + select + FROM
                + (details ? " join " + ITEMS + " d on d.ADJUST_ID=a.ID" : "")
                + where + " order by a.CREATION_DATE desc,a.ID" + (details ? ",d.ROW_NO" : ""), args.toArray());
        if (!details) addWorkflow(rows);
        return rows;
    }

    private void addWorkflow(List<Map<String, Object>> rows) {
        Map<String, Map<String, Object>> active = new LinkedHashMap<>();
        for (Map<String, Object> row : rows) {
            String state = text(row.get("ADJUST_STATE"));
            String process = text(row.get("PROCESS_INSTANCE_ID"));
            row.put("ACTIVITYALIAS_", "ended".equals(state) ? "结束" : "draft".equals(state) ? "拟稿人" : "");
            row.put("ASSIGNEENAMES_", "");
            if (!process.isEmpty() && !"ended".equals(state) && !"terminated".equals(state)) active.put(process, row);
        }
        List<String> processes = new ArrayList<>(active.keySet());
        for (int start = 0; start < processes.size(); start += 100) {
            List<String> batch = processes.subList(start, Math.min(start + 100, processes.size()));
            String placeholders = String.join(",", Collections.nCopies(batch.size(), "?"));
            List<String> parts = new ArrayList<>();
            List<String> args = new ArrayList<>();
            for (String table : TASK_TABLES) {
                parts.add("select PROCINST_,ACTIVITY_NAME_,ASSIGNEE_ from " + table + " where PROCINST_ in (" + placeholders + ")");
                args.addAll(batch);
            }
            Map<String, Set<String>> names = new HashMap<>();
            for (Map<String, Object> task : jdbc.queryForList(
                    "select t.PROCINST_,t.ACTIVITY_NAME_,u.NAME from (" + String.join(" union all ", parts)
                            + ") t left join SYS_USER u on u.ID=t.ASSIGNEE_ order by u.NAME", args.toArray())) {
                String process = text(task.get("PROCINST_"));
                String step = text(task.get("ACTIVITY_NAME_"));
                if ("taskDraft".equals(step)) active.get(process).put("ACTIVITYALIAS_", "拟稿人");
                if ("taskSecretary".equals(step)) active.get(process).put("ACTIVITYALIAS_", "党支部书记审批");
                if ("taskOfficer".equals(step)) active.get(process).put("ACTIVITYALIAS_", "党建室干事审批");
                if (task.get("NAME") != null) names.computeIfAbsent(process, key -> new LinkedHashSet<>()).add(text(task.get("NAME")));
            }
            names.forEach((process, handlers) -> active.get(process).put("ASSIGNEENAMES_", String.join("、", handlers)));
        }
    }

    public Map<String, Object> detail(String id, HttpServletRequest request) {
        List<Map<String, Object>> found = jdbc.queryForList("select a.*,to_char(a.MEETING_DATE,'YYYY-MM-DD') MEETING_DATE_TEXT,"
                + STATE + " ADJUST_STATE" + FROM + " where a.ID=? and a.ID in (" + permission.visibleIds(request) + ")", id);
        require(found.size() == 1, "申请不存在或不在当前数据授权范围内");
        Map<String, Object> form = found.get(0);
        form.put("items", items(id));
        form.put("editable", editable(form, login(request)));
        return form;
    }

    private boolean editable(Map<String, Object> form, String user) {
        if (!user.equals(text(form.get("CREATED_BY"))) || form.get("APPLIED_DATE") != null) return false;
        String process = text(form.get("PROCESS_INSTANCE_ID"));
        return process.isEmpty() || (tasks(process).stream().anyMatch(task ->
                "taskDraft".equals(task.get("ACTIVITY_NAME_")) && user.equals(task.get("ASSIGNEE_"))));
    }

    GroupAdjustFields taskFields(Map<String, Object> form, HttpServletRequest request, boolean lockTask) throws Exception {
        String taskId = text(request.getParameter("taskId"));
        String process = text(form.get("PROCESS_INSTANCE_ID"));
        String user = login(request);
        if (taskId.isEmpty() || process.isEmpty() || form.get("APPLIED_DATE") != null) return null;
        Map<String, Object> task = null;
        if (lockTask) {
            for (String table : TASK_TABLES) {
                List<Map<String, Object>> matched = jdbc.queryForList("select ACTIVITY_NAME_ from " + table
                        + " where DBID_=? and PROCINST_=? and ASSIGNEE_=? for update", taskId, process, user);
                if (!matched.isEmpty()) {
                    task = matched.get(0);
                    break;
                }
            }
        } else {
            task = tasks(process).stream().filter(row -> taskId.equals(text(row.get("DBID_")))
                    && user.equals(text(row.get("ASSIGNEE_")))).findFirst().orElse(null);
        }
        if (task == null) return null;
        Map<String, Object> instance = jdbc.queryForMap(
                "select PROCDEFID_,STATE_ from BPM_HIST_PROCINST where DBID_=?", process);
        if ("suspended".equals(text(instance.get("STATE_")))) return null;
        String node = text(task.get("ACTIVITY_NAME_"));
        boolean draft = "taskDraft".equals(node) && user.equals(text(form.get("CREATED_BY")));
        return new GroupAdjustFields(draft, bpmBusiness.getFormSecuritys(text(instance.get("PROCDEFID_")), node));
    }

    List<Map<String, Object>> items(String id) {
        return jdbc.queryForList("select * from " + ITEMS + " where ADJUST_ID=? order by ROW_NO", id);
    }

    void validateSubmission(String id, String process, String definition, String node) throws Exception {
        GroupAdjustFields fields = new GroupAdjustFields("taskDraft".equals(node), bpmBusiness.getFormSecuritys(definition, node));
        if (!fields.configured()) return;
        Map<String, Object> form = jdbc.queryForMap("select a.*,to_char(a.MEETING_DATE,'YYYY-MM-DD') MEETING_DATE_TEXT from "
                + MAIN + " a where ID=? and PROCESS_INSTANCE_ID=?", id, process);
        fields.validateRequired(form, items(id));
    }

    public List<Map<String, Object>> branches() {
        return jdbc.queryForList("select ID,PARTY_NAME from PARTY_ORGANIZATION where PARTY_NAME like '%党支部%' "
                + "and PARTY_NAME not like '%党小组%' order by TREE_SORT,PARTY_NAME,ID");
    }

    public List<Map<String, Object>> groups(String branch) {
        return jdbc.queryForList("select o.ID,o.PARTY_NAME,"
                + "(select min(m.USER_NAME) from PARTY_ORGAN_MEMBER m where m.PARTY_ID=o.ID and m.USER_POST='11') LEADER_NAME,"
                + "(select count(*) from PARTY_MEMBER p where p.ATTRIBUTE_01=o.ID and nvl(p.STATUS,'1')<>'0') MEMBER_COUNT "
                + "from PARTY_ORGANIZATION o where o.PARENT_ID=? and o.PARTY_NAME<>'无党小组' and "
                + "(o.PARTY_NAME like '%党小组%' or exists (select 1 from " + ITEMS + " d join " + MAIN
                + " a on a.ID=d.ADJUST_ID where d.GROUP_ID=o.ID and a.GROUP_ACTION='create' and a.APPLIED_DATE is not null)) "
                + "order by o.TREE_SORT,o.PARTY_NAME,o.ID", branch);
    }

    String draftBranch(String user) {
        String sql = "select b.ID from (select o.ID,o.PARTY_NAME,level DISTANCE from PARTY_ORGANIZATION o "
                + "start with o.ID in (select PARTY_ID from ";
        String ancestors = ") connect by nocycle prior o.PARENT_ID=o.ID) b "
                + "where b.PARTY_NAME like '%党支部%' and b.PARTY_NAME not like '%党小组%' order by b.DISTANCE,b.ID";
        List<String> memberships = jdbc.queryForList(sql + "PARTY_MEMBER where USER_ID=? and nvl(STATUS,'1')<>'0'"
                + ancestors, String.class, user);
        if (!memberships.isEmpty()) return memberships.get(0);
        List<String> appointments = jdbc.queryForList(sql + "PARTY_ORGAN_MEMBER where USER_ID=? and nvl(VALID_FLAG,'1')='1'"
                + ancestors, String.class, user);
        return appointments.isEmpty() ? "" : appointments.get(0);
    }

    Map<String, Object> leader(String user, String code, String name) {
        String sql = "select u.ID,u.NAME LEADER_NAME,coalesce(p.USER_CODE,u.LOGIN_NAME) EMPLOYEE_CODE,"
                + LEADER_PROFILE + ",coalesce(d.DEPT_ID,p.DEPT_ID) DEPT_ID,v.DEPT_NAME DEPARTMENT_NAME "
                + "from SYS_USER u " + LEADER_MEMBER_JOIN
                + "left join SYS_USER_DEPT_POSITION d on d.ID=(select min(d2.ID) from SYS_USER_DEPT_POSITION d2 "
                + "where d2.USER_ID=u.ID and d2.IS_CHIEF_DEPT='1') "
                + "left join SYS_DEPT_V v on v.ID=coalesce(d.DEPT_ID,p.DEPT_ID) where ";
        List<Map<String, Object>> matched;
        if (!user.isEmpty()) {
            matched = jdbc.queryForList(sql + "u.ID=?", user);
        } else if (!code.isEmpty()) {
            matched = jdbc.queryForList(sql + "(p.USER_CODE=? or u.LOGIN_NAME=? or u.NO=?)", code, code, code);
        } else {
            require(!name.isEmpty(), "请选择党小组长姓名");
            matched = jdbc.queryForList(sql + "u.NAME=?", name);
        }
        require(matched.size() == 1, "无法唯一匹配组长人选，请核对工号或姓名");
        return matched.get(0);
    }

    public List<Map<String, Object>> meetings(String branch) {
        return jdbc.queryForList("select m.ID,m.MEET_NAME,to_char(m.MEET_DATE,'YYYY-MM-DD') MEETING_DATE,o.PARTY_NAME "
                + "from DYN_THREE_FOUR m join PARTY_ORGANIZATION o on o.ID=m.PARTY_ID where m.MEET_TYPE='1' "
                + "and o.PARENT_ID is not null and o.PARENT_ID<>'-1' and o.ID in ("
                + "select ID from PARTY_ORGANIZATION start with ID=? connect by nocycle prior ID=PARENT_ID "
                + "union select ID from PARTY_ORGANIZATION start with ID=? connect by nocycle prior PARENT_ID=ID) "
                + "order by m.MEET_DATE desc,m.ID", branch, branch);
    }

    private Map<String, Object> find(List<Map<String, Object>> candidates, String key, String value, String error) {
        List<Map<String, Object>> matches = new ArrayList<>();
        for (Map<String, Object> candidate : candidates) {
            if (value.equals(text(candidate.get(key)))) matches.add(candidate);
        }
        require(matches.size() == 1, error);
        return matches.get(0);
    }

    private static void validateActions(String group, String leader, boolean required) {
        require(Arrays.asList("", "create", "cancel").contains(group)
                && Arrays.asList("", "appoint", "cancel").contains(leader), "调整方式无效");
        require(!required || !group.isEmpty() || !leader.isEmpty(), "请选择调整方式");
        require(!("create".equals(group) && "cancel".equals(leader))
                && !("cancel".equals(group) && "appoint".equals(leader)), "所选的两项调整方式无法同时办理");
    }

    public List<Map<String, Object>> validateItems(String branch, String groupAction, String leaderAction,
                                                   List<Map<String, Object>> raw, boolean importing) {
        validateActions(groupAction, leaderAction, true);
        boolean create = "create".equals(groupAction);
        boolean appoint = "appoint".equals(leaderAction);
        boolean cancelLeaderOnly = groupAction.isEmpty() && "cancel".equals(leaderAction);
        List<Map<String, Object>> groupOptions = groups(branch);
        List<Map<String, Object>> result = new ArrayList<>();
        Set<String> usedGroups = new HashSet<>();
        for (Map<String, Object> input : raw) {
            int line = importing ? Integer.parseInt(text(input.get("ROW_NO"))) : result.size() + 1;
            try {
                String groupId = field(input, "GROUP_ID", 50);
                String groupName = field(input, "GROUP_NAME", 300);
                require(!groupName.isEmpty() || !groupId.isEmpty(), "请填写党小组名称");
                if (create) {
                    require(!"无党小组".equals(groupName), "该名称由平台保留");
                    require(groupOptions.stream().noneMatch(group -> groupName.equals(group.get("PARTY_NAME"))), "该党小组已存在");
                }
                Map<String, Object> item = new LinkedHashMap<>();
                if (create) {
                    item.put("GROUP_NAME", groupName);
                } else {
                    Map<String, Object> group = find(groupOptions, groupId.isEmpty() ? "PARTY_NAME" : "ID",
                            groupId.isEmpty() ? groupName : groupId, "无法唯一匹配本支部党小组，请核对名称");
                    item.put("GROUP_ID", group.get("ID"));
                    item.put("GROUP_NAME", group.get("PARTY_NAME"));
                }
                require(usedGroups.add(text(item.get("GROUP_NAME"))), "申请中党小组重复");
                String count = field(input, "MEMBER_COUNT", 8);
                require(count.isEmpty() || count.matches("[0-9]+"), "本党小组人数请填写非负整数");
                require(!create && !appoint || !count.isEmpty(), "请填写本党小组人数");
                item.put("MEMBER_COUNT", count.isEmpty() ? null : Integer.valueOf(count));
                String job = field(input, "LEADER_JOB", 255);
                String department = field(input, "DEPARTMENT_NAME", 255);
                String years = field(input, "PARTY_YEARS", 50);
                if (appoint) {
                    String user = field(input, "LEADER_ID", 50);
                    String code = field(input, "EMPLOYEE_CODE", 100);
                    String name = field(input, "LEADER_NAME", 100);
                    Map<String, Object> leader = leader(user, code, name);
                    require(!importing || name.isEmpty() || name.equals(text(leader.get("LEADER_NAME"))), "组长姓名与工号不一致");
                    item.putAll(leader);
                    item.put("LEADER_ID", item.remove("ID"));
                    require(!job.isEmpty(), "请填写党小组长职务");
                    require(!years.isEmpty(), "请填写党小组长党龄");
                } else if (cancelLeaderOnly) {
                    String leaderId = text(input.get("LEADER_ID"));
                    List<Map<String, Object>> leaders = currentLeaders(text(item.get("GROUP_ID")));
                    Map<String, Object> leader = find(leaders, "ID", leaderId.isEmpty() && leaders.size() == 1
                            ? text(leaders.get(0).get("ID")) : leaderId, "未能确定要取消的组长，请核对小组的现任组长");
                    String importName = field(input, "LEADER_NAME", 100);
                    String importCode = field(input, "EMPLOYEE_CODE", 100);
                    require(!importing || (importName.isEmpty() || importName.equals(text(leader.get("LEADER_NAME"))))
                            && (importCode.isEmpty() || importCode.equals(text(leader.get("EMPLOYEE_CODE")))), "导入的组长与现任组长不匹配");
                    item.put("LEADER_ID", leader.get("ID"));
                    item.put("LEADER_NAME", leader.get("LEADER_NAME"));
                    item.put("EMPLOYEE_CODE", leader.get("EMPLOYEE_CODE"));
                }
                item.put("LEADER_JOB", job);
                item.put("DEPARTMENT_NAME", department);
                item.put("PARTY_YEARS", years);
                item.put("REASON", field(input, "REASON", 1000));
                result.add(item);
            } catch (IllegalArgumentException ex) {
                throw new IllegalArgumentException((importing ? "Excel 第 " : "明细第 ") + line + " 行：" + ex.getMessage(), ex);
            }
        }
        require(!result.isEmpty(), "请至少填写一条调整明细");
        return result;
    }

    List<Map<String, Object>> currentLeaders(String groupId) {
        return jdbc.queryForList("select distinct m.USER_ID ID,coalesce(u.NAME,m.USER_NAME) LEADER_NAME,u.LOGIN_NAME EMPLOYEE_CODE,"
                + LEADER_PROFILE + "from PARTY_ORGAN_MEMBER m left join SYS_USER u on u.ID=m.USER_ID "
                + LEADER_MEMBER_JOIN
                + "where m.PARTY_ID=? and m.USER_POST='11' order by LEADER_NAME,ID", groupId);
    }

    @Transactional(rollbackFor = Exception.class)
    public String save(Map<String, Object> form, List<Map<String, Object>> details, HttpServletRequest request) throws Exception {
        String user = login(request);
        String formId = text(form.get("ID"));
        Map<String, Object> old = null;
        GroupAdjustFields fields = null;
        if (!formId.isEmpty()) {
            old = lock(formId, request);
            if (text(old.get("PROCESS_INSTANCE_ID")).isEmpty()) {
                require(editable(old, user), "当前申请不可修改");
            } else {
                fields = taskFields(old, request, true);
                require(fields != null && fields.editable(), "当前申请不可修改");
            }
            require(text(old.get("VERSION")).equals(text(form.get("VERSION"))), "申请已更新，请刷新后重试");
            if (fields != null && fields.configured()) {
                old.put("MEETING_DATE_TEXT", old.get("MEETING_DATE") == null ? "" : old.get("MEETING_DATE").toString().substring(0, 10));
                fields.mergeMain(form, old);
                fields.mergeItems(details, items(formId));
            }
        }
        String branch = field(form, "PARTY_ID", 50);
        String belonging = draftBranch(user);
        if ((fields == null || !fields.configured()) && !belonging.isEmpty()) {
            branch = old == null ? belonging : text(old.get("PARTY_ID"));
        }
        Map<String, Object> party = find(branches(), "ID", branch, "请选择党支部");
        String meetingId = field(form, "MEETING_ID", 50);
        Map<String, Object> meeting = meetingId.isEmpty() ? Collections.emptyMap()
                : find(meetings(branch), "ID", meetingId, "所选支委会记录不在该党支部及其上下级组织范围内");
        Date meetingDate = date(meetingId.isEmpty() || (fields != null && fields.configured())
                ? form.get("MEETING_DATE_TEXT") : meeting.get("MEETING_DATE"));
        String group = text(form.get("GROUP_ACTION"));
        String leader = text(form.get("LEADER_ACTION"));
        validateActions(group, leader, !details.isEmpty());
        List<Map<String, Object>> normalized = details.isEmpty() ? Collections.emptyList()
                : validateItems(branch, group, leader, details, false);
        if (fields != null && "true".equals(request.getParameter("submit"))) fields.validateRequired(form, normalized);
        String dept = SessionHelper.getCurrentDeptId(request);
        String org = SessionHelper.getCurrentOrgIdentity(request);
        String ip = SessionHelper.getClientIp(request);
        if (old == null) {
            formId = id();
            jdbc.update("insert into " + MAIN + " (ID,CREATED_BY,CREATION_DATE,LAST_UPDATED_BY,LAST_UPDATE_DATE,"
                    + "LAST_UPDATE_IP,VERSION,ORG_IDENTITY,CREATED_DEPT,PARTY_ID,PARTY_NAME,MEETING_ID,MEETING_NAME,MEETING_DATE,"
                    + "GROUP_ACTION,LEADER_ACTION) values (?,?,sysdate,?,sysdate,?,0,?,?,?,?,?,?,?,?,?)",
                    formId, user, user, ip, org, dept, branch, party.get("PARTY_NAME"), meetingId, meeting.get("MEET_NAME"),
                    meetingDate, group, leader);
        } else {
            jdbc.update("update " + MAIN + " set PARTY_ID=?,PARTY_NAME=?,MEETING_ID=?,MEETING_NAME=?,MEETING_DATE=?,"
                    + "GROUP_ACTION=?,LEADER_ACTION=?,LAST_UPDATED_BY=?,LAST_UPDATE_DATE=sysdate,"
                    + "LAST_UPDATE_IP=?,VERSION=VERSION+1 where ID=?", branch, party.get("PARTY_NAME"), meetingId, meeting.get("MEET_NAME"),
                    meetingDate, group, leader, user, ip, formId);
            if (fields == null || fields.draft) jdbc.update("delete from " + ITEMS + " where ADJUST_ID=?", formId);
        }
        int rowNo = 0;
        for (Map<String, Object> item : normalized) {
            if (fields != null && !fields.draft) {
                jdbc.update("update " + ITEMS + " set GROUP_ID=?,GROUP_NAME=?,LEADER_ID=?,LEADER_NAME=?,EMPLOYEE_CODE=?,"
                                + "MEMBER_COUNT=?,LEADER_JOB=?,DEPARTMENT_NAME=?,PARTY_YEARS=?,REASON=?,LAST_UPDATED_BY=?,"
                                + "LAST_UPDATE_DATE=sysdate,LAST_UPDATE_IP=?,VERSION=VERSION+1 where ADJUST_ID=? and ID=?",
                        item.get("GROUP_ID"), item.get("GROUP_NAME"), item.get("LEADER_ID"), item.get("LEADER_NAME"),
                        item.get("EMPLOYEE_CODE"), item.get("MEMBER_COUNT"), item.get("LEADER_JOB"), item.get("DEPARTMENT_NAME"),
                        item.get("PARTY_YEARS"), item.get("REASON"), user, ip, formId, details.get(rowNo++).get("ID"));
                continue;
            }
            jdbc.update("insert into " + ITEMS + " (ID,CREATED_BY,CREATION_DATE,LAST_UPDATED_BY,LAST_UPDATE_DATE,LAST_UPDATE_IP,"
                    + "VERSION,ORG_IDENTITY,CREATED_DEPT,ADJUST_ID,ROW_NO,GROUP_ID,GROUP_NAME,LEADER_ID,LEADER_NAME,EMPLOYEE_CODE,"
                    + "MEMBER_COUNT,LEADER_JOB,DEPARTMENT_NAME,PARTY_YEARS,REASON) values (?,?,sysdate,?,sysdate,?,0,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
                    id(), user, user, ip, first(old, "ORG_IDENTITY", org), first(old, "CREATED_DEPT", dept), formId, ++rowNo,
                    item.get("GROUP_ID"), item.get("GROUP_NAME"), item.get("LEADER_ID"), item.get("LEADER_NAME"), item.get("EMPLOYEE_CODE"),
                    item.get("MEMBER_COUNT"), item.get("LEADER_JOB"), item.get("DEPARTMENT_NAME"), item.get("PARTY_YEARS"), item.get("REASON"));
        }
        return formId;
    }

    private Object first(Map<String, Object> row, String key, String fallback) {
        return row == null ? fallback : row.get(key);
    }

    private Map<String, Object> lock(String id, HttpServletRequest request) {
        String visible = permission.visibleIds(request);
        require(jdbc.queryForObject("select count(*) from " + MAIN + " where ID=? and ID in (" + visible + ")", Long.class, id) == 1,
                "申请不存在或不在当前数据授权范围内");
        return jdbc.queryForMap("select * from " + MAIN + " where ID=? for update", id);
    }

    @Transactional(rollbackFor = Exception.class)
    public void delete(List<String> ids, HttpServletRequest request) {
        require(!ids.isEmpty(), "请选择要删除的记录");
        Map<String, String> instances = new LinkedHashMap<>();
        for (String id : new TreeSet<>(ids)) {
            Map<String, Object> row = lock(id, request);
            String process = text(row.get("PROCESS_INSTANCE_ID"));
            require(process.isEmpty() || lockDraftTask(process), "只能删除拟稿中的数据");
            Map<String, Object> state = jdbc.queryForMap("select " + STATE + " ADJUST_STATE,h.ID_ INSTANCE_ID"
                    + FROM + " where a.ID=?", id);
            require("draft".equals(state.get("ADJUST_STATE")), "只能删除拟稿中的数据");
            instances.put(id, text(state.get("INSTANCE_ID")));
        }
        for (Map.Entry<String, String> entry : instances.entrySet()) {
            String id = entry.getKey();
            if (!entry.getValue().isEmpty()) {
                try {
                    bpm.deleteProcessInstanceCascade(entry.getValue());
                } catch (Exception ex) {
                    throw new IllegalStateException("删除流程实例失败", ex);
                }
            }
            jdbc.update("delete from " + ITEMS + " where ADJUST_ID=?", id);
            jdbc.update("delete from " + MAIN + " where ID=?", id);
        }
    }

    private boolean lockDraftTask(String process) {
        // Keep native workflow submission from advancing the draft task during deletion.
        for (String table : TASK_TABLES) {
            if (!jdbc.queryForList("select DBID_ from " + table + " where PROCINST_=? and " + DRAFT_TASK + " for update", process).isEmpty()) {
                return true;
            }
        }
        return false;
    }

    @Transactional(rollbackFor = Exception.class)
    public String start(String id, HttpServletRequest request) {
        String user = login(request);
        Map<String, Object> row = lock(id, request);
        require(user.equals(text(row.get("CREATED_BY"))), "请由拟稿人发起申请");
        String process = text(row.get("PROCESS_INSTANCE_ID"));
        if (!process.isEmpty()) {
            require(editable(row, user), "当前申请已提交");
            return process;
        }
        String branch = text(row.get("PARTY_ID"));
        require(!branch.isEmpty(), "请选择党支部");
        validateItems(branch, text(row.get("GROUP_ACTION")), text(row.get("LEADER_ACTION")), items(id), false);
        ProcessDefinition definition = engine.getRepositoryService().findProcessDefinitionByKey(PROCESS);
        require(definition != null && !definition.isSuspended(), "请先发布党小组长调整流程");
        String title = "党小组长调整 - " + text(row.get("PARTY_NAME"));
        Map<String, Object> variables = new HashMap<>();
        variables.put("id", id);
        variables.put("ID", id);
        variables.put("ADJUST_TITLE", title);
        process = bpm.startProcessInstanceById(definition.getId(), FORM, user, SessionHelper.getCurrentDeptId(request), variables);
        engine.getHistoryService().updateHisInstanceTitleCmd(process, title);
        jdbc.update("update " + MAIN + " set PROCESS_INSTANCE_ID=?,LAST_UPDATED_BY=?,LAST_UPDATE_DATE=sysdate,"
                + "LAST_UPDATE_IP=?,VERSION=VERSION+1 where ID=?", process, user, SessionHelper.getClientIp(request), id);
        hibernate.getCurrentSession().flush();
        require(tasks(process).stream().anyMatch(task -> "taskDraft".equals(task.get("ACTIVITY_NAME_"))
                && user.equals(task.get("ASSIGNEE_"))), "未能生成拟稿待办");
        return process;
    }

    List<Map<String, Object>> tasks(String process) {
        List<String> parts = new ArrayList<>();
        for (String table : TASK_TABLES) {
            parts.add("select DBID_,ASSIGNEE_,ACTIVITY_NAME_ from " + table + " where PROCINST_=?");
        }
        return jdbc.queryForList(String.join(" union all ", parts), Collections.nCopies(parts.size(), process).toArray());
    }
}
