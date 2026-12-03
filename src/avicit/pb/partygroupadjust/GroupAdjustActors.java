package avicit.pb.partygroupadjust;

import avicit.platform6.bpm.api.identity.Actor;
import avicit.platform6.bpm.api.identity.Actors;
import avicit.platform6.bpm.api.identity.UserSelect;
import avicit.platform6.bpm.pvm.internal.task.actor.UserActor;
import avicit.platform6.core.spring.SpringFactory;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.*;

import static avicit.pb.partygroupadjust.GroupAdjustService.*;

public class GroupAdjustActors extends UserSelect {
    static List<Map<String, Object>> secretaries(JdbcTemplate jdbc, String branch) {
        List<Map<String, Object>> rows = jdbc.queryForList("select distinct u.ID,u.NAME from PARTY_ORGAN_MEMBER m "
                + "join SYS_USER u on u.ID=m.USER_ID where m.PARTY_ID=? and m.USER_POST='0' and nvl(m.VALID_FLAG,'1')='1' "
                + "order by u.NAME,u.ID", branch);
        require(!rows.isEmpty(), "所选党支部尚未维护党支部书记");
        return rows;
    }

    @Override
    public Actors getActors(String process, String execution, String activity, String form, String user) {
        JdbcTemplate jdbc = SpringFactory.getBean(JdbcTemplate.class);
        Map<String, Object> application = jdbc.queryForMap("select PARTY_ID,OFFICER_ID from " + MAIN + " where ID=?", form);
        List<Map<String, Object>> users = "taskOfficer".equals(activity)
                ? jdbc.queryForList("select ID,NAME from SYS_USER where ID=?", application.get("OFFICER_ID"))
                : secretaries(jdbc, text(application.get("PARTY_ID")));
        require(!users.isEmpty(), "申请指定的党建室干事不存在");
        List<Actor> list = new ArrayList<>();
        for (Map<String, Object> row : users) {
            Actor actor = new UserActor();
            actor.setId(text(row.get("ID")));
            actor.setName(text(row.get("NAME")));
            actor.setType("user");
            list.add(actor);
        }
        Actors actors = new Actors();
        actors.setId(id());
        actors.setActorlist(list);
        return actors;
    }
}
