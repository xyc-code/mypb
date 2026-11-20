package avicit.pb.partydues;

import avicit.platform6.bpm.api.listener.EventListener;
import avicit.platform6.bpm.api.listener.EventListenerExecution;
import avicit.platform6.core.spring.SpringFactory;
import org.springframework.jdbc.core.JdbcTemplate;

/** Normal completion only; termination does not mark a dues record as completed. */
public class DuesCompleted implements EventListener {
    @Override
    public void notify(EventListenerExecution execution) throws Exception {
        DuesExcel.require("end1".equals(execution.getActivity().getName()), "党费计算仅在正常结束时标记完成");
        int changed = SpringFactory.getBean(JdbcTemplate.class).update("update DYN_DFJS set COMPLETED_DATE=sysdate,"
                + "LAST_UPDATE_DATE=sysdate,VERSION=VERSION+1 where ID=? and PROCESS_INSTANCE_ID=? and COMPLETED_DATE is null",
                execution.getVariable("id"), execution.getProcessInstanceId());
        DuesExcel.require(changed == 1, "党费计算数据与流程实例不匹配");
    }
}
