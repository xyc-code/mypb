package avicit.pb.partygroupadjust;

import avicit.platform6.bpm.api.listener.EventListener;
import avicit.platform6.bpm.api.listener.EventListenerExecution;
import avicit.platform6.core.spring.SpringFactory;

import static avicit.pb.partygroupadjust.GroupAdjustService.text;

public class GroupAdjustSubmitCheck implements EventListener {
    @Override
    public void notify(EventListenerExecution execution) throws Exception {
        GroupAdjustService service = SpringFactory.getBean(GroupAdjustService.class);
        service.validateSubmission(text(execution.getVariable("id")), execution.getProcessInstanceId(),
                execution.getProcessDefinitionId(), execution.getActivityName());
    }
}
