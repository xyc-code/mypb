package avicit.pb.partydues;

import avicit.platform6.bpm.api.identity.*;
import avicit.platform6.bpm.pvm.internal.task.actor.UserActor;
import avicit.platform6.core.spring.SpringFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import java.util.*;

/** Resolve this branch's secretary when the draft is submitted. */
public class DuesActors extends UserSelect {
    @Override
    public Actors getActors(String process, String execution, String activity, String form, String user) {
        JdbcTemplate jdbc = SpringFactory.getBean(JdbcTemplate.class);
        String party = jdbc.queryForObject("select PARTY_ID from DYN_DFJS where ID=?", String.class, form);
        String id = SpringFactory.getBean(DuesService.class).officeUser(party, true);
        Actor actor = new UserActor(); actor.setId(id); actor.setType("user");
        actor.setName(jdbc.queryForObject("select NAME from SYS_USER where ID=?", String.class, id));
        jdbc.update("update DYN_DFJS set SECRETARY_ID=? where ID=?", id, form);
        Actors actors = new Actors(); actors.setId(UUID.randomUUID().toString()); actors.setActorlist(Collections.singletonList(actor));
        return actors;
    }
}
