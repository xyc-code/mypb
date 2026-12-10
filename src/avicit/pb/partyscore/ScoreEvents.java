package avicit.pb.partyscore;

import avicit.platform6.bpm.api.identity.User;
import avicit.platform6.bpm.api.listener.EventListener;
import avicit.platform6.bpm.api.listener.EventListenerExecution;
import avicit.platform6.bpm.api.BpmVariableKey;
import avicit.platform6.core.spring.SpringFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import java.util.ArrayList;
import java.util.List;

import static avicit.pb.partyscore.ScoreRules.*;

public class ScoreEvents implements EventListener {
    public void checkMergedOffice(String id) {
        JdbcTemplate jdbc = SpringFactory.getBean(JdbcTemplate.class);
        require(jdbc.queryForObject("select count(*) from DYN_PARTY_SCORE_ITEM where SCORE_ID=? and RESULT_CODE='ACTIVE'",
                Integer.class, id) > 0, "归口流程没有待确认的计分明细");
    }

    @Override
    public void notify(EventListenerExecution execution) throws Exception {
        ScoreFlow flow = SpringFactory.getBean(ScoreFlow.class);
        String id = text(execution.getVariable("id"));
        String process = execution.getProcessInstanceId();
        String node = execution.getActivityName();
        JdbcTemplate jdbc = SpringFactory.getBean(JdbcTemplate.class);
        if (jdbc.queryForObject("select count(*) from DYN_PARTY_SCORE where ID=? and PROCESS_ID=?", Integer.class, id, process) == 1) {
            if (!node.startsWith("end")) {
                java.util.Map<String,avicit.platform6.bpmreform.bpmbusiness.dto.FormSecurity> fields = flow.fields(execution.getProcessDefinitionId(), node);
                String party = ScoreFlow.SECRETARY.equals(node) ? text(execution.getVariable(ScoreFlow.BRANCH)) : "";
                require(!ScoreFlow.SECRETARY.equals(node) || !party.isEmpty(), "未找到书记待办所属支部");
                for (java.util.Map<String,Object> row : SpringFactory.getBean(ScoreService.class).allItems(id)) {
                    if (party.isEmpty() || party.equals(row.get("PARTY_ID"))) flow.validateRequiredFields(row, fields);
                }
            }
            Object actor = execution.getVariable(BpmVariableKey.USER);
            String user = actor instanceof User ? ((User) actor).getId() : "";
            if ("taskDraft".equals(node)) flow.submitOffice(id, process, user);
            if (ScoreFlow.FIRST.equals(node)) {
                List<String> parties = jdbc.queryForList("select PARTY_ID from DYN_PARTY_SCORE_ITEM where SCORE_ID=?"
                        + " group by PARTY_ID order by min(ROW_NO)", String.class, id);
                require(!parties.isEmpty(), "请添加计分明细");
                execution.setVariable("SCORE_PARTIES", new ArrayList<>(parties));
            }
            if ("endApproved".equals(node) || ScoreFlow.SCORED.equals(node)) {
                flow.completeOffice(id, process, user, ScoreFlow.SCORED.equals(node));
            }
            return;
        }
        if (node.startsWith("end")) {
            Object actor = execution.getVariable(BpmVariableKey.USER);
            String user = actor instanceof User ? ((User) actor).getId() : "";
            flow.complete(id, process, node, user);
        } else {
            flow.validateRequired(id, process, execution.getProcessDefinitionId(), node);
        }
    }
}
