package avicit.pb.partydues;

import avicit.platform6.api.session.SessionHelper;
import avicit.platform6.bpm.api.*;
import avicit.platform6.bpm.web.service.BpmOperateService;
import org.hibernate.SessionFactory;
import org.slf4j.*;
import org.springframework.beans.factory.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.*;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.*;
import javax.servlet.http.HttpServletRequest;
import java.io.InputStream;
import java.util.*;
import static avicit.pb.partydues.DuesExcel.*;

@Service
public class DuesService {
    public static final String FORM_CODE = "DFJS", PROCESS_KEY = "dfjs";
    private static final Logger LOG = LoggerFactory.getLogger(DuesService.class);
    private static final String STATE = "case when a.PROCESS_INSTANCE_ID is null then 'draft' "
            + "when a.COMPLETED_DATE is not null then 'ended' when h.END_ is not null then 'terminated' "
            + "when h.STATE_='suspended' then 'suspended' else 'active' end";
    @Autowired private JdbcTemplate jdbc;
    @Autowired private DuesPermission permission;
    @Autowired private ProcessEngine engine;
    @Autowired private BpmOperateService bpm;
    @Autowired private SessionFactory sessionFactory;
    @Autowired @Qualifier("transactionManager") private PlatformTransactionManager transactionManager;

    private TransactionTemplate transaction() {
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW); return tx;
    }
    public List<Map<String, Object>> tasks(String process) {
        if (text(process).isEmpty()) return Collections.emptyList();
        List<String> sql = new ArrayList<String>(); List<Object> args = new ArrayList<Object>();
        for (int i = 0; i <= 8; i++) {
            sql.add("select DBID_,PROCINST_,ASSIGNEE_,ACTIVITY_NAME_,NAME_ TASK_TITLE_,EXECUTION_ID_ from BPM_TASK"
                    + (i == 0 ? "" : "_EXT" + i) + " where PROCINST_=?"); args.add(process);
        }
        return jdbc.queryForList(String.join(" union all ", sql), args.toArray());
    }
    private String login(HttpServletRequest request) {
        String user = SessionHelper.getLoginSysUserId(request); require(!text(user).isEmpty(), "请先登录"); return user;
    }
    public Map<String, Object> member(String userId, HttpServletRequest request) {
        login(request); require(!text(userId).isEmpty(), "请选择姓名");
        List<String> users = jdbc.queryForList("select NAME from SYS_USER where ID=?", String.class, userId);
        require(users.size() == 1, "所选用户不存在，请重新选择");
        List<String> cards = jdbc.queryForList("select IDCARD from PARTY_MEMBER where USER_ID=? order by LAST_UPDATE_DATE desc,ID", String.class, userId);
        Map<String, Object> member = new LinkedHashMap<String, Object>();
        member.put("MEMBER_NAME", users.get(0)); member.put("IDENTITY_NO", cards.isEmpty() ? "" : text(cards.get(0)));
        Map<String, Object> result = new LinkedHashMap<String, Object>(); result.put("member", member); return result;
    }
    private boolean editable(Map<String, Object> main, String user) {
        String process = text(main.get("PROCESS_INSTANCE_ID"));
        if (process.isEmpty()) return true;
        for (Map<String, Object> task : tasks(process))
            if ("taskDraft".equals(text(task.get("ACTIVITY_NAME_"))) && user.equals(text(task.get("ASSIGNEE_")))) return true;
        return false;
    }
    public Map<String, Object> detail(String id, HttpServletRequest request, String entryId) {
        String user = login(request);
        List<Map<String, Object>> mains = jdbc.queryForList("select a.*,u.NAME OFFICER_NAME," + STATE
                + " DISPLAY_STATE from DYN_DFJS a left join SYS_USER u on u.ID=a.OFFICER_ID "
                + "left join BPM_HIST_PROCINST h on h.DBID_=a.PROCESS_INSTANCE_ID where a.ID=?", id);
        require(mains.size() == 1, "数据不存在或已删除");
        Map<String, Object> main = mains.get(0);
        Map<String, Object> result = new LinkedHashMap<String, Object>();
        result.put("main", main);
        result.put("items", jdbc.queryForList("select * from DYN_DFJS_MX where FK_COL_ID=? order by SORT_ORDER,ID", id));
        result.put("editable", editable(main, user)); return result;
    }
    public Map<String, Object> list(String partyName, String year, String month, int page, int size, HttpServletRequest request) {
        List<Object> args = new ArrayList<Object>();
        String from = " from DYN_DFJS a left join SYS_USER u on u.ID=a.OFFICER_ID "
                + "left join BPM_HIST_PROCINST h on h.DBID_=a.PROCESS_INSTANCE_ID where a.ID in (" + permission.visibleIds(request) + ")";
        if (!text(partyName).isEmpty()) { from += " and a.PARTY_NAME like ?"; args.add("%" + partyName.trim() + "%"); }
        if (!text(year).isEmpty()) { from += " and a.DUES_YEAR=?"; args.add(Integer.valueOf(year)); }
        if (!text(month).isEmpty()) { from += " and a.DUES_MONTH=?"; args.add(Integer.valueOf(month)); }
        long count = jdbc.queryForObject("select count(*)" + from, args.toArray(), Long.class);
        size = Math.max(1, Math.min(100, size)); page = Math.max(1, page);
        args.add((long) page * size); args.add((long) (page - 1) * size);
        List<Map<String, Object>> rows = jdbc.queryForList("select * from (select q.*,rownum RN from (select a.ID,a.PARTY_ID,a.PARTY_NAME,"
                + "a.DUES_YEAR,a.DUES_MONTH,a.BATCH_NO,a.TITLE,a.PROCESS_INSTANCE_ID,u.NAME OFFICER_NAME,"
                + "to_char(a.CREATION_DATE,'YYYY-MM-DD') CREATION_DATE," + STATE + " DISPLAY_STATE,"
                + "(select count(*) from DYN_DFJS_MX d where d.FK_COL_ID=a.ID) MEMBER_COUNT" + from
                + " order by a.DUES_YEAR desc,a.DUES_MONTH desc,a.CREATION_DATE desc,a.ID) q where rownum<=?) where RN>?", args.toArray());
        addHandlers(rows);
        Map<String, Object> result = new LinkedHashMap<String, Object>(); result.put("rows", rows);
        result.put("total", count); result.put("page", page); result.put("size", size); return result;
    }
    @Transactional(value="transactionManager", readOnly=true)
    public org.apache.poi.ss.usermodel.Workbook export(int year, int month, HttpServletRequest request) {
        login(request); require(year >= 1 && year <= 9999 && month >= 1 && month <= 12, "请选择有效年份和月份");
        List<Map<String, Object>> mains = jdbc.queryForList("select a.* from DYN_DFJS a where a.ID in ("
                + permission.visibleIds(request) + ") and a.DUES_YEAR=? and a.DUES_MONTH=? order by a.PARTY_NAME,a.CREATION_DATE,a.ID", year, month);
        require(!mains.isEmpty(), "所选年月没有可导出的数据");
        org.apache.poi.xssf.usermodel.XSSFWorkbook book = new org.apache.poi.xssf.usermodel.XSSFWorkbook();
        try {
            DuesExport export = new DuesExport(book);
            for (Map<String, Object> main : mains)
                export.add(main, jdbc.queryForList("select * from DYN_DFJS_MX where FK_COL_ID=? order by SORT_ORDER,ID", main.get("ID")));
            return book;
        } catch (RuntimeException ex) {
            try { book.getPackage().close(); } catch (java.io.IOException ignored) { }
            throw ex;
        }
    }
    private void addHandlers(List<Map<String, Object>> rows) {
        Map<String, Set<String>> names = new HashMap<String, Set<String>>(), nodes = new HashMap<String, Set<String>>();
        for (Map<String, Object> row : rows) if (!text(row.get("PROCESS_INSTANCE_ID")).isEmpty()) {
            String process = text(row.get("PROCESS_INSTANCE_ID"));
            names.put(process, new LinkedHashSet<String>()); nodes.put(process, new LinkedHashSet<String>());
        }
        if (!names.isEmpty()) {
            String marks = String.join(",", Collections.nCopies(names.size(), "?"));
            List<String> parts = new ArrayList<String>(); List<Object> args = new ArrayList<Object>();
            for (int i = 0; i <= 8; i++) {
                parts.add("select PROCINST_,ASSIGNEE_,ACTIVITY_NAME_ from BPM_TASK" + (i == 0 ? "" : "_EXT" + i) + " where PROCINST_ in (" + marks + ")");
                args.addAll(names.keySet());
            }
            for (Map<String, Object> task : jdbc.queryForList("select t.PROCINST_,t.ACTIVITY_NAME_,u.NAME from (" + String.join(" union all ", parts)
                    + ") t left join SYS_USER u on u.ID=t.ASSIGNEE_", args.toArray())) {
                String process = text(task.get("PROCINST_")); names.get(process).add(text(task.get("NAME")));
                String node = text(task.get("ACTIVITY_NAME_"));
                nodes.get(process).add("taskDraft".equals(node) ? "拟稿人" : "taskSecretary".equals(node) ? "基层书记阅知"
                        : "taskCommittee".equals(node) ? "党委／党总支书记阅知" : "taskOffice".equals(node) ? "党建室阅知" : node);
            }
        }
        for (Map<String, Object> row : rows) {
            String process = text(row.get("PROCESS_INSTANCE_ID"));
            row.put("PROCESS_HANDLERS", names.containsKey(process) ? String.join("、", names.get(process)) : "");
            row.put("PROCESS_NODES", nodes.containsKey(process) ? String.join("、", nodes.get(process)) : "");
        }
    }
    public String officeUser(String party, boolean secretary) {
        String names = secretary ? "'党支部书记','支部书记','书记'" : "'组织委员','党支部组织委员','支部组织委员'";
        List<String> users = jdbc.queryForList("select distinct m.USER_ID from PARTY_ORGAN_MEMBER m "
                + "join SYS_LOOKUP_V p on p.LOOKUP_TYPE='PARTY_POST' and p.LOOKUP_CODE=m.USER_POST and p.SYS_APPLICATION_ID='1' "
                + "join SYS_USER u on u.ID=m.USER_ID where m.PARTY_ID=? and nvl(m.VALID_FLAG,'1')='1' and p.LOOKUP_NAME in ("
                + names + ")", String.class, party);
        String label = secretary ? "基层书记" : "组织委员";
        require(users.size() == 1, users.isEmpty() ? "该党支部未匹配到" + label : "该党支部匹配到多名" + label);
        return users.get(0);
    }
    public Map<String, Object> importFile(InputStream stream, final String filename, final int year, final int month,
            final HttpServletRequest request) {
        login(request); require(year >= 1 && year <= 9999 && month >= 1 && month <= 12, "请选择有效年份和月份");
        final List<Group> groups;
        try { groups = DuesExcel.read(stream); }
        catch (Exception ex) { throw new IllegalArgumentException(diagnostic(ex, filename, "工作簿")); }
        final String batch = UUID.randomUUID().toString(); List<Map<String, Object>> results = new ArrayList<Map<String, Object>>();
        for (final Group group : groups) {
            Map<String, Object> result = new LinkedHashMap<String, Object>(); result.put("partyName", group.partyName); result.put("rows", group.rows);
            try {
                String id = transaction().execute(new TransactionCallback<String>() {
                    public String doInTransaction(TransactionStatus status) { return importGroup(group, year, month, batch, request); }
                });
                result.put("id", id); result.put("success", true); result.put("memberCount", group.items.size());
            } catch (Exception ex) { result.put("success", false); result.put("message", diagnostic(ex, filename, "行" + group.rows)); }
            results.add(result);
        }
        Map<String, Object> result = summary(results); result.put("batchNo", batch); return result;
    }
    private String importGroup(Group group, int year, int month, String batch, HttpServletRequest request) {
        require(group.error.isEmpty(), group.error);
        List<Map<String, Object>> orgs = jdbc.queryForList("select ID,PARTY_NAME from PARTY_ORGANIZATION where PARTY_NAME=?", group.partyName);
        require(orgs.size() == 1, orgs.isEmpty() ? "未找到该党支部，请填写系统中的完整名称" : "党支部名称匹配到多个组织");
        String id = UUID.randomUUID().toString();
        createMain(id, text(orgs.get(0).get("ID")), group.partyName, year, month, batch, group.items, request);
        return id;
    }
    private void createMain(String id, String party, String partyName, int year, int month, String batch,
            List<Map<String, Object>> items, HttpServletRequest request) {
        String officer = officeUser(party, false);
        List<String> depts = jdbc.queryForList("select DEPT_ID from SYS_USER_DEPT_POSITION where USER_ID=? order by case when IS_CHIEF_DEPT='1' then 0 else 1 end,ID", String.class, officer);
        String dept = depts.isEmpty() ? "" : depts.get(0), org = SessionHelper.getCurrentOrgIdentity(request), ip = SessionHelper.getClientIp(request);
        String title = year + "年" + month + "月" + partyName + "党费计算";
        jdbc.update("insert into DYN_DFJS (ID,CREATED_BY,CREATION_DATE,LAST_UPDATED_BY,LAST_UPDATE_DATE,LAST_UPDATE_IP,VERSION,ORG_IDENTITY,"
                + "CREATED_DEPT,PARTY_ID,PARTY_NAME,DUES_YEAR,DUES_MONTH,BATCH_NO,TITLE,OFFICER_ID) values (?,?,sysdate,?,sysdate,?,0,?,?,?,?,?,?,?,?,?)",
                id, officer, login(request), ip, org, dept, party, partyName, year, month, batch, title, officer);
        int order = 0;
        for (Map<String, Object> item : items) {
            require(item != null, "明细数据无效");
            insertItem(id, item, ++order, officer, dept, org, login(request), ip);
        }
    }
    public Map<String, Object> manualStart(final DuesForm form, final HttpServletRequest request) {
        login(request); require(form != null && !text(form.id).isEmpty() && text(form.id).length() <= 50, "表单标识无效，请重新打开手动发起页面");
        return transaction().execute(new TransactionCallback<Map<String, Object>>() {
            public Map<String, Object> doInTransaction(TransactionStatus status) {
                List<Map<String, Object>> existing = jdbc.queryForList("select ID from DYN_DFJS where ID=? for update", form.id);
                if (existing.isEmpty()) {
                    require(form.year >= 1 && form.year <= 9999 && form.month >= 1 && form.month <= 12, "请选择有效年份和月份");
                    require(form.items != null, "明细数据无效");
                    List<Map<String, Object>> orgs = jdbc.queryForList("select ID,PARTY_NAME from PARTY_ORGANIZATION where ID=?", form.partyId);
                    require(orgs.size() == 1, "请选择党支部");
                    createMain(form.id, text(orgs.get(0).get("ID")), text(orgs.get(0).get("PARTY_NAME")), form.year, form.month,
                            UUID.randomUUID().toString(), form.items, request);
                }
                Map<String, Object> result = new LinkedHashMap<String, Object>();
                result.put("processInstanceId", startOne(form.id, request)); result.put("id", form.id); return result;
            }
        });
    }
    public Map<String, Object> delete(List<String> ids, final HttpServletRequest request) {
        login(request); require(ids != null && !ids.isEmpty(), "请先勾选需要删除的数据");
        List<Map<String, Object>> results = new ArrayList<Map<String, Object>>();
        for (final String id : new LinkedHashSet<String>(ids)) {
            Map<String, Object> result = new LinkedHashMap<String, Object>(); result.put("id", id);
            try {
                transaction().execute(new TransactionCallback<Void>() {
                    public Void doInTransaction(TransactionStatus status) {
                        List<Map<String, Object>> mains = jdbc.queryForList("select PROCESS_INSTANCE_ID from DYN_DFJS where ID=? for update", id);
                        require(mains.size() == 1, "数据不存在或已删除");
                        String process = text(mains.get(0).get("PROCESS_INSTANCE_ID"));
                        if (!process.isEmpty()) {
                            List<Map<String, Object>> pending = tasks(process);
                            boolean draft = !pending.isEmpty();
                            for (Map<String, Object> task : pending)
                                draft &= "taskDraft".equals(text(task.get("ACTIVITY_NAME_")));
                            if (draft) {
                                String instance = jdbc.queryForObject("select ID_ from BPM_HIST_PROCINST where DBID_=?", String.class, process);
                                try { bpm.deleteProcessInstanceCascade(instance); }
                                catch (Exception ex) { throw new IllegalStateException("删除拟稿流程失败", ex); }
                                sessionFactory.getCurrentSession().flush();
                            } else require(jdbc.queryForObject("select count(*) from BPM_HIST_PROCINST where DBID_=? and END_ is not null", Long.class, process) == 1
                                    && pending.isEmpty(), "阅知及其他非拟稿的流转中数据不可以删除");
                        }
                        jdbc.update("delete from DYN_DFJS_MX where FK_COL_ID=?", id);
                        jdbc.update("delete from DYN_DFJS where ID=?", id); return null;
                    }
                });
                result.put("success", true); result.put("message", "已删除");
            } catch (Exception ex) { result.put("success", false); result.put("message", diagnostic(ex, "", "删除 id=" + id)); }
            results.add(result);
        }
        return summary(results);
    }
    private void insertItem(String main, Map<String, Object> item, int order, String creator, String dept, String org, String updater, String ip) {
        DuesCalculation.calculate(item);
        List<Object> args = new ArrayList<Object>(Arrays.<Object>asList(UUID.randomUUID().toString(), creator, updater, ip, org, dept, main, order,
                bounded(item.get("MEMBER_NAME"), 100, "姓名"), bounded(item.get("IDENTITY_NO"), 50, "身份证号")));
        for (int i = 0; i < AMOUNTS.length; i++) args.add(amount(item.get(AMOUNTS[i]), HEADERS[i + 4]));
        for (String field : new String[]{"TAX_BASE", "INCOME_TAX", "DUES_BASE", "PAYABLE_DUES", "ACTUAL_DUES"}) args.add(item.get(field));
        args.add(bounded(item.get("REMARKS"), 2000, "备注"));
        jdbc.update("insert into DYN_DFJS_MX (ID,CREATED_BY,CREATION_DATE,LAST_UPDATED_BY,LAST_UPDATE_DATE,LAST_UPDATE_IP,VERSION,ORG_IDENTITY,"
                + "CREATED_DEPT,FK_COL_ID,SORT_ORDER,MEMBER_NAME,IDENTITY_NO," + String.join(",", AMOUNTS)
                + ",TAX_BASE,INCOME_TAX,DUES_BASE,PAYABLE_DUES,ACTUAL_DUES,REMARKS) values (?,?,sysdate,?,sysdate,?,0," + String.join(",", Collections.nCopies(args.size() - 4, "?")) + ")", args.toArray());
    }
    @Transactional(value="transactionManager", rollbackFor=Exception.class)
    public Map<String, Object> save(DuesForm form, HttpServletRequest request) {
        String user = login(request);
        List<Map<String, Object>> rows = jdbc.queryForList("select * from DYN_DFJS where ID=? for update", form.id);
        require(rows.size() == 1, "数据不存在或已删除"); Map<String, Object> main = rows.get(0);
        require(editable(main, user), "当前节点表单只读，请从组织委员拟稿待办办理");
        require(((Number) main.get("VERSION")).longValue() == form.version, "数据已更新，请刷新后再保存");
        require(form.items != null, "明细数据无效");
        Map<String, Map<String, Object>> existing = new HashMap<String, Map<String, Object>>();
        for (Map<String, Object> item : jdbc.queryForList("select * from DYN_DFJS_MX where FK_COL_ID=?", form.id)) existing.put(text(item.get("ID")), item);
        Set<String> retained = new HashSet<String>(); int order = 0;
        for (Map<String, Object> item : form.items) {
            require(item != null, "明细数据无效"); String id = text(item.get("ID")); ++order;
            if (id.isEmpty()) insertItem(form.id, item, order, text(main.get("CREATED_BY")), text(main.get("CREATED_DEPT")),
                    text(main.get("ORG_IDENTITY")), user, SessionHelper.getClientIp(request));
            else {
                require(existing.containsKey(id) && retained.add(id), "明细不存在或重复，请刷新后再保存");
                DuesCalculation.calculate(item);
                List<Object> args = new ArrayList<Object>(Arrays.<Object>asList(user, SessionHelper.getClientIp(request), order,
                        bounded(item.get("MEMBER_NAME"), 100, "姓名"), bounded(item.get("IDENTITY_NO"), 50, "身份证号")));
                StringBuilder assignments = new StringBuilder();
                for (int i = 0; i < AMOUNTS.length; i++) { assignments.append(',').append(AMOUNTS[i]).append("=?"); args.add(amount(item.get(AMOUNTS[i]), HEADERS[i + 4])); }
                for (String field : new String[]{"TAX_BASE", "INCOME_TAX", "DUES_BASE", "PAYABLE_DUES", "ACTUAL_DUES"}) {
                    assignments.append(',').append(field).append("=?"); args.add(item.get(field));
                }
                args.add(bounded(item.get("REMARKS"), 2000, "备注")); args.add(id); args.add(form.id);
                jdbc.update("update DYN_DFJS_MX set LAST_UPDATED_BY=?,LAST_UPDATE_DATE=sysdate,LAST_UPDATE_IP=?,VERSION=VERSION+1,"
                        + "SORT_ORDER=?,MEMBER_NAME=?,IDENTITY_NO=?" + assignments + ",REMARKS=? where ID=? and FK_COL_ID=?", args.toArray());
            }
        }
        for (String id : existing.keySet()) if (!retained.contains(id)) jdbc.update("delete from DYN_DFJS_MX where ID=? and FK_COL_ID=?", id, form.id);
        jdbc.update("update DYN_DFJS set LAST_UPDATED_BY=?,LAST_UPDATE_DATE=sysdate,LAST_UPDATE_IP=?,VERSION=VERSION+1 where ID=?",
                user, SessionHelper.getClientIp(request), form.id);
        return detail(form.id, request, form.entryId);
    }
    public Map<String, Object> start(List<String> ids, final HttpServletRequest request) {
        login(request); require(ids != null && !ids.isEmpty(), "请先选择需要发起的数据");
        List<Map<String, Object>> results = new ArrayList<Map<String, Object>>();
        for (final String id : new LinkedHashSet<String>(ids)) {
            Map<String, Object> result = new LinkedHashMap<String, Object>(); result.put("id", id);
            try {
                String process = transaction().execute(new TransactionCallback<String>() {
                    public String doInTransaction(TransactionStatus status) { return startOne(id, request); }
                });
                result.put("success", true); result.put("processInstanceId", process);
            } catch (Exception ex) { result.put("success", false); result.put("message", diagnostic(ex, "", "批量发起 id=" + id)); }
            results.add(result);
        }
        return summary(results);
    }
    private String startOne(String id, HttpServletRequest request) {
        List<Map<String, Object>> rows = jdbc.queryForList("select * from DYN_DFJS where ID=? for update", id);
        require(rows.size() == 1, "数据不存在"); Map<String, Object> row = rows.get(0);
        if (!text(row.get("PROCESS_INSTANCE_ID")).isEmpty()) return text(row.get("PROCESS_INSTANCE_ID"));
        ProcessDefinition definition = engine.getRepositoryService().findProcessDefinitionByKey(PROCESS_KEY);
        require(definition != null && !definition.isSuspended(), "请先发布党费计算流程");
        String officer = text(row.get("OFFICER_ID"));
        List<String> depts = jdbc.queryForList("select DEPT_ID from SYS_USER_DEPT_POSITION where USER_ID=? order by case when IS_CHIEF_DEPT='1' then 0 else 1 end,ID", String.class, officer);
        Map<String, Object> variables = new HashMap<String, Object>(); variables.put("id", id); variables.put("ID", id); variables.put("DUES_TITLE", row.get("TITLE"));
        String process = bpm.startProcessInstanceById(definition.getId(), FORM_CODE, officer, depts.isEmpty() ? "" : depts.get(0), variables);
        engine.getHistoryService().updateHisInstanceTitleCmd(process, text(row.get("TITLE")));
        jdbc.update("update DYN_DFJS set PROCESS_INSTANCE_ID=?,LAST_UPDATED_BY=?,LAST_UPDATE_DATE=sysdate,LAST_UPDATE_IP=?,VERSION=VERSION+1 where ID=?",
                process, login(request), SessionHelper.getClientIp(request), id);
        sessionFactory.getCurrentSession().flush();
        List<Map<String, Object>> pending = tasks(process);
        require(pending.size() == 1 && "taskDraft".equals(text(pending.get(0).get("ACTIVITY_NAME_")))
                && officer.equals(text(pending.get(0).get("ASSIGNEE_"))), "未生成对应组织委员的拟稿待办");
        return process;
    }
    private Map<String, Object> summary(List<Map<String, Object>> results) {
        int success = 0; for (Map<String, Object> row : results) if (Boolean.TRUE.equals(row.get("success"))) success++;
        Map<String, Object> result = new LinkedHashMap<String, Object>(); result.put("successCount", success);
        result.put("failureCount", results.size() - success); result.put("results", results); return result;
    }
    private String diagnostic(Exception ex, String filename, String context) {
        String error = UUID.randomUUID().toString();
        LOG.error("党费计算 errorId=" + error + ", file=" + text(filename).replaceAll("[\\r\\n]", "_") + ", " + context, ex);
        return (ex instanceof IllegalArgumentException ? text(ex.getMessage()) : "操作失败，请查询服务器日志") + "；错误编号：" + error;
    }
}
