package avicit.pb.officemonthly.service;

import avicit.ims.oa.todo.service.PortalBusinessTodoService;
import avicit.platform6.commons.utils.ComUtil;
import com.alibaba.fastjson.JSON;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationAdapter;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.util.UriComponentsBuilder;

import java.io.StringReader;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class OfficeMonthlyTodoService {
    private static final Logger LOGGER = LoggerFactory.getLogger(OfficeMonthlyTodoService.class);
    private static final String MODULE = "OFFICE_MONTHLY";
    private static final String JOB = "OFFICE_MONTHLY_JOB";
    private static final String INDEX = "platform/avicit/pb/officemonthly/officeMonthlyController/toIndex";
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private OfficeMonthlyData data;
    @Autowired
    private PortalBusinessTodoService portal;
    @Autowired
    @Qualifier("transactionManagerMybatis")
    private PlatformTransactionManager transactionManager;

    @Transactional("transactionManagerMybatis")
    public void open(String officeId, String month, String planId, String scene, String userId, String userName,
                     String title, String operatorId, String deptId, String orgId, String ip) {
        List<String> existing = jdbc.queryForList("select ID from DYN_OM_DELIVERY where BUSINESS_ID=? and SCENE=? and RECEIVER_ID=?",
                String.class, planId, scene, userId);
        String id = existing.isEmpty() ? ComUtil.getId() : existing.get(0);
        String caption = StringUtils.abbreviate(title, 160);
        if (existing.isEmpty()) {
            jdbc.update("insert into DYN_OM_DELIVERY (ID,CREATED_BY,CREATION_DATE,LAST_UPDATED_BY,LAST_UPDATE_DATE," +
                            "LAST_UPDATE_IP,VERSION,ORG_IDENTITY,CREATED_DEPT,OFFICE_ID,MONTH_KEY,BUSINESS_ID,SCENE," +
                            "RECEIVER_ID,RECEIVER_NAME,TITLE,TODO_STATUS,SYNC_PENDING) " +
                            "values (?,?,sysdate,?,sysdate,?,0,?,?,?,?,?,?,?,?,?,'ACTIVE','Y')",
                    id, operatorId, operatorId, ip, orgId, deptId, officeId, month, planId, scene, userId, userName, caption);
        } else {
            jdbc.update("update DYN_OM_DELIVERY set LAST_UPDATED_BY=?,LAST_UPDATE_DATE=sysdate,LAST_UPDATE_IP=?," +
                            "VERSION=VERSION+1,RECEIVER_NAME=?,TITLE=?,TODO_STATUS='ACTIVE',SYNC_PENDING='Y' where ID=?",
                    operatorId, ip, userName, caption, id);
        }
        enqueue(id);
    }

    @Transactional("transactionManagerMybatis")
    public void close(String planId, String scene, String userId, String operatorId, String ip) {
        int changed = jdbc.update("update DYN_OM_DELIVERY set LAST_UPDATED_BY=?,LAST_UPDATE_DATE=sysdate,LAST_UPDATE_IP=?," +
                        "VERSION=VERSION+1,TODO_STATUS='CLOSED',SYNC_PENDING='Y' where BUSINESS_ID=? and SCENE=? " +
                        "and RECEIVER_ID=? and TODO_STATUS='ACTIVE'", operatorId, ip, planId, scene, userId);
        if (changed > 0) {
            enqueue(jdbc.queryForObject("select ID from DYN_OM_DELIVERY where BUSINESS_ID=? and SCENE=? and RECEIVER_ID=?",
                    String.class, planId, scene, userId));
        }
    }

    public boolean reminded(String officeId, String month, String userId) {
        return jdbc.queryForObject("select count(*) from DYN_OM_DELIVERY where OFFICE_ID=? and MONTH_KEY=? " +
                        "and SCENE='REMIND' and RECEIVER_ID=? and TODO_STATUS='ACTIVE'",
                Integer.class, officeId, month, userId) > 0;
    }

    @Transactional("transactionManagerMybatis")
    public void read(String officeId, String month, String scene, String userId, String ip) {
        if (!"REMIND".equals(scene) && !"REPORT".equals(scene)) {
            return;
        }
        for (String id : jdbc.queryForList("select ID from DYN_OM_REPORT where OFFICE_ID=? and MONTH_KEY=?",
                String.class, officeId, month)) {
            close(id, scene, userId, userId, ip);
        }
    }

    public Map<String, Object> report(String officeId, String month) {
        List<Map<String, Object>> rows = jdbc.query("select CUTOFF_AT,SNAPSHOT_JSON from DYN_OM_REPORT " +
                "where OFFICE_ID=? and MONTH_KEY=? and CUTOFF_AT is not null", (rs, row) -> {
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("cutoff", rs.getTimestamp(1).toLocalDateTime().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")));
            result.put("plans", JSON.parseArray(rs.getString(2)));
            return result;
        }, officeId, month);
        return rows.isEmpty() ? null : rows.get(0);
    }

    @Transactional("transactionManagerMybatis")
    public void schedule(Map<String, Object> office, LocalDateTime now) {
        String officeId = (String) office.get("id");
        String current = YearMonth.from(now).toString();
        // 首次只登记本月。跨月恢复运行时，已登记的上月仍按原截止时点报送。
        jdbc.update("insert into DYN_OM_REPORT (ID,CREATED_BY,CREATION_DATE,LAST_UPDATED_BY,LAST_UPDATE_DATE," +
                        "LAST_UPDATE_IP,VERSION,ORG_IDENTITY,CREATED_DEPT,OFFICE_ID,MONTH_KEY) " +
                        "select ?,?,sysdate,?,sysdate,'127.0.0.1',0,?,null,?,? from dual where not exists " +
                        "(select 1 from DYN_OM_REPORT where OFFICE_ID=? and MONTH_KEY=?)",
                ComUtil.getId(), JOB, JOB, office.get("orgId"), officeId, current, officeId, current);
        List<Map<String, Object>> rows = jdbc.queryForList("select ID,MONTH_KEY,REMIND_AT from DYN_OM_REPORT " +
                "where OFFICE_ID=? and MONTH_KEY<=? and CUTOFF_AT is null order by MONTH_KEY for update", officeId, current);
        for (Map<String, Object> row : rows) {
            String reportId = (String) row.get("ID");
            String month = (String) row.get("MONTH_KEY");
            YearMonth ym = YearMonth.parse(month);
            LocalDateTime cutoff = ym.atDay(Math.min(30, ym.lengthOfMonth())).plusDays(1).atStartOfDay();
            String caption = office.get("name") + " " + ym.getYear() + "年" + ym.getMonthValue() + "月份";
            if (!now.isBefore(cutoff)) {
                Timestamp at = Timestamp.valueOf(cutoff);
                String json = JSON.toJSONString(data.activePlans(officeId, month, at));
                int stored = jdbc.update("update DYN_OM_REPORT set CUTOFF_AT=?,SNAPSHOT_JSON=?,LAST_UPDATE_DATE=sysdate," +
                        "VERSION=VERSION+1 where ID=? and CUTOFF_AT is null", ps -> {
                    ps.setTimestamp(1, at);
                    ps.setCharacterStream(2, new StringReader(json), json.length());
                    ps.setString(3, reportId);
                });
                if (stored > 0) {
                    notifyPeople(office, "leaders", month, reportId, "REPORT", caption + "工作总结");
                }
            } else if (row.get("REMIND_AT") == null && !now.isBefore(ym.atDay(28).atTime(8, 0))) {
                int marked = jdbc.update("update DYN_OM_REPORT set REMIND_AT=?,LAST_UPDATE_DATE=sysdate,VERSION=VERSION+1 " +
                        "where ID=? and REMIND_AT is null and CUTOFF_AT is null", Timestamp.valueOf(now), reportId);
                if (marked > 0) {
                    notifyPeople(office, "staff", month, reportId, "REMIND", caption + "工作计划和总结提醒（28日报送）");
                }
            }
        }
    }

    @SuppressWarnings("unchecked")
    private void notifyPeople(Map<String, Object> office, String group, String month, String reportId, String scene, String title) {
        for (Map<String, String> person : (List<Map<String, String>>) office.get(group)) {
            open((String) office.get("id"), month, reportId, scene, person.get("id"), person.get("name"),
                    title, JOB, null, (String) office.get("orgId"), "127.0.0.1");
        }
    }

    // 在同一业务事务内只记每件待办的最终状态。回滚不推送，提交后挂起 JDBC 资源再调门户服务。
    private void enqueue(String id) {
        if (!TransactionSynchronizationManager.isActualTransactionActive()) {
            sync(id);
            return;
        }
        for (TransactionSynchronization item : TransactionSynchronizationManager.getSynchronizations()) {
            if (item instanceof DeliverySync) {
                ((DeliverySync) item).ids.add(id);
                return;
            }
        }
        DeliverySync batch = new DeliverySync();
        batch.ids.add(id);
        TransactionSynchronizationManager.registerSynchronization(batch);
    }

    private class DeliverySync extends TransactionSynchronizationAdapter {
        final Set<String> ids = new LinkedHashSet<>();

        @Override
        public void afterCommit() {
            TransactionTemplate template = new TransactionTemplate(transactionManager);
            template.setPropagationBehavior(TransactionDefinition.PROPAGATION_NOT_SUPPORTED);
            template.execute(status -> {
                ids.forEach(OfficeMonthlyTodoService.this::sync);
                return null;
            });
        }
    }

    public void retryPending() {
        for (String id : jdbc.queryForList("select ID from DYN_OM_DELIVERY where SYNC_PENDING='Y'", String.class)) {
            sync(id);
        }
    }

    private synchronized void sync(String id) {
        try {
            List<Map<String, Object>> rows = jdbc.queryForList("select * from DYN_OM_DELIVERY where ID=? and SYNC_PENDING='Y'", id);
            if (rows.isEmpty()) {
                return;
            }
            Map<String, Object> row = rows.get(0);
            String businessId = (String) row.get("BUSINESS_ID");
            String scene = (String) row.get("SCENE");
            String userId = (String) row.get("RECEIVER_ID");
            String operator = (String) row.get("LAST_UPDATED_BY");
            String ip = (String) row.get("LAST_UPDATE_IP");
            if ("ACTIVE".equals(row.get("TODO_STATUS"))) {
                UriComponentsBuilder url = UriComponentsBuilder.fromPath(INDEX).queryParam("officeId", row.get("OFFICE_ID"))
                        .queryParam("month", row.get("MONTH_KEY")).queryParam("scene", scene);
                if (!"REMIND".equals(scene) && !"REPORT".equals(scene)) {
                    url.queryParam("id", businessId);
                }
                PortalBusinessTodoService.Todo todo = new PortalBusinessTodoService.Todo()
                        .sourceModule(MODULE).businessId(businessId).businessScene(scene)
                        .receiver(userId, (String) row.get("RECEIVER_NAME")).title((String) row.get("TITLE"))
                        .taskType("党建部科室月计划和总结").targetUrl(url.build().encode().toUriString())
                        .audit(operator, ip, (String) row.get("ORG_IDENTITY"));
                if (portal.addTodo(todo) != 1) {
                    LOGGER.warn("门户待办暂未投递，等待重试，ID={}", id);
                    return;
                }
            } else {
                if (!portal.isEnabled()) {
                    return;
                }
                portal.closeTodo(MODULE, businessId, scene, userId, operator, ip, "已办理");
            }
            int synced = jdbc.update("update DYN_OM_DELIVERY set SYNC_PENDING='N' where ID=? and VERSION=?",
                    id, row.get("VERSION"));
            if (synced == 0) {
                // 另一节点在推送期间变更了状态，下一轮按最新状态纠正门户。
                jdbc.update("update DYN_OM_DELIVERY set SYNC_PENDING='Y' where ID=?", id);
            }
        } catch (RuntimeException ex) {
            LOGGER.warn("科室月计划门户待办同步失败，等待重试，ID=" + id, ex);
        }
    }
}
