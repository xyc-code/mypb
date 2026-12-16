package avicit.pb.grsxndbg;

import avicit.platform6.bpm.api.ProcessDefinition;
import avicit.platform6.bpm.api.ProcessEngine;
import avicit.platform6.bpm.web.service.BpmOperateService;
import org.hibernate.SessionFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;

import java.sql.ResultSetMetaData;
import java.util.*;

@Service
public class GrsxndbgService {
    private static final Logger LOG = LoggerFactory.getLogger(GrsxndbgService.class);
    private static final String MAIN = "DYN_GRSXNDBG";
    private static final List<String> TABLES = Arrays.asList(MAIN, "DYN_GRSXNDZY", "DYN_GRSXNDFC");
    private static final String TASKS = String.join(" union all ", java.util.stream.IntStream.rangeClosed(0, 8)
            .mapToObj(i -> "select ASSIGNEE_ from BPM_TASK" + (i == 0 ? "" : "_EXT" + i) + " where PROCINST_=?")
            .toArray(String[]::new));
    private static final String SOURCE =
            "select a.CREATED_BY,a.CREATED_DEPT,h.FORM_CODE_,k.STRINGVAL_ PROCESS_KEY,f.CURRENT_VERSION "
            + "from DYN_GRSXNDBG a left join BPM_HIST_PROCINST h on h.FORMID_=a.ID "
            + "left join BPM_DEPLOYPROP d on d.KEY_='pdid' and d.STRINGVAL_=h.PROCDEFID_ "
            + "left join BPM_DEPLOYPROP k on k.DEPLOYMENT_=d.DEPLOYMENT_ and k.KEY_='pdkey' "
            + "left join EFORM_FORM_INFO f on f.FORM_CODE=h.FORM_CODE_ where a.ID=? "
            + "order by h.START_ desc nulls last,h.DBID_ desc fetch first 1 row only";

    @Autowired private JdbcTemplate jdbc;
    @Autowired private ProcessEngine engine;
    @Autowired private BpmOperateService bpm;
    @Autowired private SessionFactory sessionFactory;
    @Autowired @Qualifier("transactionManager") private PlatformTransactionManager transactionManager;

    public Map<String, Object> start(Set<String> ids) {
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        List<Map<String, Object>> results = new ArrayList<>();
        int success = 0;
        Map<String, String> statements = new HashMap<>();
        for (String id : ids) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", id);
            try {
                tx.execute(status -> {
                    startOne(id, statements);
                    return null;
                });
                item.put("success", true);
                success++;
            } catch (Exception ex) {
                item.put("success", false);
                if (ex instanceof ReportException) {
                    item.put("message", ex.getMessage());
                } else {
                    LOG.error("个人事项年度报告发起失败，原单 ID=" + id, ex);
                    item.put("message", "复制或发起流程失败，请根据原单 ID 核对服务日志");
                }
            }
            results.add(item);
        }
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("successCount", success);
        summary.put("failureCount", results.size() - success);
        summary.put("results", results);
        return summary;
    }

    private void startOne(String id, Map<String, String> statements) {
        List<Map<String, Object>> rows = jdbc.queryForList(SOURCE, id);
        if (rows.isEmpty()) throw new ReportException("原报告不存在");
        Map<String, Object> source = rows.get(0);
        String creator = (String) source.get("CREATED_BY");
        String dept = (String) source.get("CREATED_DEPT");
        String key = (String) source.get("PROCESS_KEY");
        String form = (String) source.get("FORM_CODE_");
        if (!StringUtils.hasText(creator)) throw new ReportException("原报告缺少创建人");
        if (!StringUtils.hasText(key)) throw new ReportException("未找到原报告的流程定义");
        if (!StringUtils.hasText(form) || source.get("CURRENT_VERSION") == null)
            throw new ReportException("未找到原报告的电子表单或当前版本");
        ProcessDefinition definition = engine.getRepositoryService().findProcessDefinitionByKey(key);
        if (definition == null || definition.isSuspended()) throw new ReportException("原流程没有可用的发布版本");

        String newId = UUID.randomUUID().toString().replace("-", "");
        for (String table : TABLES) {
            int count = jdbc.update(statements.computeIfAbsent(table, this::copySql), newId, id);
            if (MAIN.equals(table) && count != 1) throw new ReportException("未能复制原报告");
        }

        // 与低代码列表发起一致，只建本人拟稿，不提交首节点。
        Map<String, Object> variables = new HashMap<>();
        variables.put("id", newId);
        variables.put("ID", newId);
        variables.put("BPM_EX_EFORM_VERSION", source.get("CURRENT_VERSION"));
        String process = bpm.startProcessInstanceById(definition.getId(), form, creator, dept, variables);
        sessionFactory.getCurrentSession().flush();
        checkDraft(process, newId, creator);
    }

    // 从固定的三张表读取实际列，每批各生成一次 SQL。长文本、金额等直接在库内复制。
    private String copySql(String table) {
        boolean main = MAIN.equals(table);
        return jdbc.query("select * from " + table + " where 1=0", rs -> {
            ResultSetMetaData meta = rs.getMetaData();
            List<String> columns = new ArrayList<>(), values = new ArrayList<>();
            for (int i = 1; i <= meta.getColumnCount(); i++) {
                String name = meta.getColumnName(i);
                String column = "\"" + name.replace("\"", "\"\"") + "\"";
                columns.add(column);
                if ("ID".equalsIgnoreCase(name)) values.add(main ? "?" : "rawtohex(sys_guid())");
                else if (main && "TBRQ".equalsIgnoreCase(name)) values.add("sysdate");
                else if (!main && "WJ".equalsIgnoreCase(name)) values.add("?");
                else values.add(column);
            }
            return "insert into " + table + " (" + String.join(",", columns) + ") select "
                    + String.join(",", values) + " from " + table + " where " + (main ? "ID" : "WJ") + "=?";
        });
    }

    private void checkDraft(String process, String newId, String creator) {
        int linked = jdbc.queryForObject("select count(*) from BPM_HIST_PROCINST where DBID_=? and FORMID_=? "
                + "and USERID_=? and BUSINESSSTATE_='start'", Integer.class, process, newId, creator);
        if (linked != 1) throw new ReportException("新流程未以原创建人身份进入拟稿");
        List<String> owners = jdbc.queryForList(TASKS, String.class, Collections.nCopies(9, process).toArray());
        if (owners.size() != 1 || !creator.equals(owners.get(0))) throw new ReportException("未生成原创建人的拟稿待办");
    }

    private static class ReportException extends RuntimeException {
        ReportException(String message) { super(message); }
    }
}
