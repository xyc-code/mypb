package avicit.pb.partygroupadjust;

import avicit.platform6.bpm.api.listener.EventListener;
import avicit.platform6.bpm.api.listener.EventListenerExecution;
import avicit.platform6.core.spring.SpringFactory;
import avicit.platform6.bpm.api.BpmVariableKey;
import avicit.platform6.bpm.api.identity.User;
import avicit.pb.organize.partyorganization.dto.PartyOrganizationDTO;
import avicit.pb.organize.partyorganization.service.PartyOrganizationService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.List;
import java.util.Map;

import static avicit.pb.partygroupadjust.GroupAdjustService.*;

public class GroupAdjustWriteback implements EventListener {
    @Override
    public void notify(EventListenerExecution execution) throws Exception {
        require("end1".equals(execution.getActivity().getName()), "只能在流程正常结束时回写党小组");
        require(TransactionSynchronizationManager.isActualTransactionActive(), "党小组回写需要流程事务");
        Object user = execution.getVariable(BpmVariableKey.USER);
        String actor = user instanceof User ? text(((User) user).getId()) : "";
        apply(text(execution.getVariable("id")), execution.getProcessInstanceId(), actor);
    }

    void apply(String id, String process, String actor) throws Exception {
        JdbcTemplate jdbc = SpringFactory.getBean(JdbcTemplate.class);
        GroupAdjustService service = SpringFactory.getBean(GroupAdjustService.class);
        Map<String, Object> form = jdbc.queryForMap("select * from " + MAIN + " where ID=? for update", id);
        require(process.equals(text(form.get("PROCESS_INSTANCE_ID"))), "流程实例与调整申请不匹配");
        if (form.get("APPLIED_DATE") != null) return;

        if (actor.isEmpty()) actor = text(form.get("OFFICER_ID"));
        if (actor.isEmpty()) {
            List<String> officers = jdbc.queryForList("select t.ASSIGNEE_ from BPM_HIST_TASK_V t join BPM_HIST_ACTINST a on a.DBID_=t.HISACTINST_ "
                    + "where t.PROCINST_=? and a.ACTIVITY_NAME_='taskOfficer' and t.ASSIGNEE_ is not null "
                    + "order by t.END_ desc nulls last,t.CREATE_ desc",
                    String.class, process);
            require(!officers.isEmpty(), "未能识别末级审批人，无法记录办结回写");
            actor = officers.get(0);
        }
        form.put("OFFICER_ID", actor);

        String branch = text(form.get("PARTY_ID"));
        require(jdbc.queryForList("select ID from PARTY_ORGANIZATION where ID=? for update", String.class, branch).size() == 1,
                "申请所选党支部已不存在");
        String groupAction = text(form.get("GROUP_ACTION"));
        String leaderAction = text(form.get("LEADER_ACTION"));
        List<Map<String, Object>> details = service.items(id);
        service.validateItems(branch, groupAction, leaderAction, details, false);
        for (Map<String, Object> item : details) {
            String group = text(item.get("GROUP_ID"));
            if ("create".equals(groupAction)) group = createGroup(jdbc, form, item);
            if ("cancel".equals(groupAction)) {
                cancelGroup(jdbc, branch, group, text(form.get("OFFICER_ID")));
            } else if ("appoint".equals(leaderAction)) {
                appoint(jdbc, group, form, item);
            } else if ("cancel".equals(leaderAction)) {
                int removed = jdbc.update("delete from PARTY_ORGAN_MEMBER where PARTY_ID=? and USER_ID=? and USER_POST='11'",
                        group, item.get("LEADER_ID"));
                require(removed > 0, "原组长职务已变更，请核对后重新办理");
            }
        }
        jdbc.update("update " + MAIN + " set APPLIED_DATE=sysdate,LAST_UPDATE_DATE=sysdate,LAST_UPDATED_BY=?,OFFICER_ID=?,OFFICER_NAME=(select NAME from SYS_USER where ID=?),VERSION=VERSION+1 "
                + "where ID=?", actor, actor, actor, id);
    }

    private String createGroup(JdbcTemplate jdbc, Map<String, Object> form, Map<String, Object> item) throws Exception {
        PartyOrganizationService tree = SpringFactory.getBean(PartyOrganizationService.class);
        String branch = text(form.get("PARTY_ID"));
        String name = text(item.get("GROUP_NAME"));
        require(jdbc.queryForObject("select count(*) from PARTY_ORGANIZATION where PARENT_ID=? and PARTY_NAME=?", Long.class,
                branch, name) == 0, "党小组已存在：" + name);
        PartyOrganizationDTO group = new PartyOrganizationDTO();
        group.setPartyName(name);
        group.setParentId(branch);
        group.setOrgIdentity(text(form.get("ORG_IDENTITY")));
        group.setTreeSort(tree.getNewTreeSortByParentId(branch));
        String groupId = tree.insertPartyOrganization(group);
        jdbc.update("update " + ITEMS + " set GROUP_ID=?,LAST_UPDATE_DATE=sysdate,LAST_UPDATED_BY=?,VERSION=VERSION+1 where ID=?",
                groupId, form.get("OFFICER_ID"), item.get("ID"));
        return groupId;
    }

    private void cancelGroup(JdbcTemplate jdbc, String branch, String group, String officer) throws Exception {
        require(jdbc.queryForObject("select count(*) from PARTY_ORGANIZATION where PARENT_ID=?", Long.class, group) == 0,
                "小组有下级组织，请核对党组织树后重试");
        jdbc.update("update PARTY_MEMBER set ATTRIBUTE_01=null,LAST_UPDATED_BY=?,LAST_UPDATE_DATE=sysdate,VERSION=nvl(VERSION,0)+1 "
                + "where ATTRIBUTE_01=?", officer, group);
        jdbc.update("delete from PARTY_ORGAN_MEMBER where PARTY_ID=? and USER_POST='11'", group);
        jdbc.update("delete from PARTY_ORGAN_MEMBER m where m.PARTY_ID=? and exists (select 1 from PARTY_ORGAN_MEMBER b "
                + "where b.PARTY_ID=? and b.USER_ID=m.USER_ID and nvl(b.USER_POST,'#')=nvl(m.USER_POST,'#') "
                + "and nvl(b.VALID_FLAG,'1')=nvl(m.VALID_FLAG,'1'))", group, branch);
        jdbc.update("update PARTY_ORGAN_MEMBER set PARTY_ID=?,LAST_UPDATED_BY=?,LAST_UPDATE_DATE=sysdate,VERSION=nvl(VERSION,0)+1 "
                + "where PARTY_ID=?", branch, officer, group);
        SpringFactory.getBean(PartyOrganizationService.class).deletePartyOrganizationById(group);
    }

    private void appoint(JdbcTemplate jdbc, String group, Map<String, Object> form, Map<String, Object> item) {
        Object user = item.get("LEADER_ID");
        List<String> current = jdbc.queryForList("select ID from PARTY_ORGAN_MEMBER where PARTY_ID=? and USER_POST='11' "
                + "and USER_ID=? order by ID", String.class, group, user);
        String keep = current.isEmpty() ? id() : current.get(0);
        jdbc.update("delete from PARTY_ORGAN_MEMBER where PARTY_ID=? and USER_POST='11' and ID<>?", group, keep);
        Object officer = form.get("OFFICER_ID");
        if (current.isEmpty()) {
            Map<String, Object> person = SpringFactory.getBean(GroupAdjustService.class).leader(text(user), "", "");
            jdbc.update("insert into PARTY_ORGAN_MEMBER (ID,USER_ID,USER_NAME,PARTY_ID,USER_POST,DEPT_ID,DEPT_NAME,VALID_FLAG,"
                    + "CREATED_BY,CREATION_DATE,LAST_UPDATED_BY,LAST_UPDATE_DATE,LAST_UPDATE_IP,VERSION,ORG_IDENTITY,CREATED_DEPT) "
                    + "values (?,?,?,?,'11',?,?,'1',?,sysdate,?,sysdate,?,0,?,?)", keep, user, person.get("LEADER_NAME"), group,
                    person.get("DEPT_ID"), person.get("DEPARTMENT_NAME"), officer, officer, form.get("LAST_UPDATE_IP"), form.get("ORG_IDENTITY"),
                    form.get("CREATED_DEPT"));
        } else {
            jdbc.update("update PARTY_ORGAN_MEMBER set VALID_FLAG='1',LAST_UPDATED_BY=?,LAST_UPDATE_DATE=sysdate,"
                    + "VERSION=nvl(VERSION,0)+1 where ID=?", officer, keep);
        }
    }
}
