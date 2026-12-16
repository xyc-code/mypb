package avicit.pb.officemonthly.job;

import avicit.pb.officemonthly.service.OfficeMonthlyData;
import avicit.pb.officemonthly.service.OfficeMonthlyTodoService;
import avicit.platform6.core.quartz.IBusinessJob;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Map;

/** PB Quartz：officeMonthlyJob#task，每五分钟检查到期事项并补投失败的门户待办。 */
@Component("officeMonthlyJob")
public class OfficeMonthlyJob implements IBusinessJob {
    private static final Logger LOGGER = LoggerFactory.getLogger(OfficeMonthlyJob.class);
    @Autowired
    private OfficeMonthlyData data;
    @Autowired
    private OfficeMonthlyTodoService todos;

    public void task() {
        runAt(LocalDateTime.now(ZoneId.of("Asia/Shanghai")));
    }

    public void task(Map<String, Object> parameters) {
        task();
    }

    public void runAt(LocalDateTime now) {
        todos.retryPending();
        RuntimeException failure = null;
        for (Map<String, Object> office : data.offices()) {
            try {
                todos.schedule(office, now);
            } catch (RuntimeException ex) {
                LOGGER.error("科室月计划和总结定时处理失败，科室=" + office.get("id"), ex);
                failure = ex;
            }
        }
        if (failure != null) {
            throw failure;
        }
    }
}
