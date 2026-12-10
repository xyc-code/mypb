package avicit.pb.partyscore;

import avicit.platform6.bpm.api.identity.*;
import avicit.platform6.bpm.pvm.internal.task.actor.UserActor;
import avicit.platform6.core.spring.SpringFactory;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.*;

import static avicit.pb.partyscore.ScoreRules.*;

public class ScoreActors extends UserSelect {
    @Override
    public Actors getActors(String process, String execution, String activity, String form, String user) {
        String field = ScoreFlow.SECRETARY.equals(activity) ? "SECRETARY_ID" : "REVIEWER_ID";
        JdbcTemplate jdbc = SpringFactory.getBean(JdbcTemplate.class);
        List<Map<String, Object>> rows;
        if (ScoreFlow.SECRETARY.equals(activity) && jdbc.queryForObject("select count(*) from DYN_PARTY_SCORE where ID=?",
                Integer.class, form) == 1) {
            String party = SpringFactory.getBean(ScoreFlow.class).branch(execution, process);
            rows = jdbc.queryForList("select distinct u.ID,u.NAME from DYN_PARTY_SCORE_ITEM i join SYS_USER u on u.ID=i.SECRETARY_ID"
                    + " where i.SCORE_ID=? and i.PARTY_ID=?", form, party);
        } else rows = jdbc.queryForList(
                "select u.ID,u.NAME from DYN_PARTY_SCORE_ITEM i join SYS_USER u on u.ID=i." + field + " where i.ID=?", form);
        require(rows.size() == 1, "流程办理人不存在，请核对平台数据");
        Actor actor = new UserActor();
        actor.setId(text(rows.get(0).get("ID")));
        actor.setName(text(rows.get(0).get("NAME")));
        actor.setType("user");
        Actors actors = new Actors();
        actors.setId(id());
        actors.setActorlist(Collections.singletonList(actor));
        return actors;
    }
}
