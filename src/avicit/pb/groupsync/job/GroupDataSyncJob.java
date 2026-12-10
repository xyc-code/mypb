package avicit.pb.groupsync.job;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import avicit.pb.groupsync.service.GroupFormalDataSyncService;
import avicit.platform6.core.quartz.IBusinessJob;

/** PB Quartz 执行程序：groupDataSyncJob#task。 */
@Component("groupDataSyncJob")
public class GroupDataSyncJob implements IBusinessJob {
    private static final Logger LOGGER = LoggerFactory.getLogger(GroupDataSyncJob.class);

    @Autowired
    private GroupFormalDataSyncService formalService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    public void task() {
        List<String> identities = jdbcTemplate.queryForList(
                "select distinct ORG_IDENTITY from PARTY_ORGANIZATION where ORG_IDENTITY is not null", String.class);
        List<String> failures = new ArrayList<String>();
        for (String orgIdentity : identities) {
            try {
                Map<String, Object> batch = formalService.sync(orgIdentity, "GROUP_SYNC_JOB", "SCHEDULED", null, "127.0.0.1");
                if (!"SUCCESS".equals(batch.get("status"))) {
                    failures.add(orgIdentity + "（批次 " + batch.get("batchId") + "）");
                }
            } catch (RuntimeException ex) {
                failures.add(orgIdentity);
                LOGGER.error("集团数据同步任务执行失败，ORG_IDENTITY=" + orgIdentity, ex);
            }
        }
        if (!failures.isEmpty()) {
            throw new IllegalStateException("集团数据同步有异常，请查看同步批次：" + String.join("、", failures));
        }
    }

    public void task(Map<String, Object> parameters) {
        task();
    }
}
