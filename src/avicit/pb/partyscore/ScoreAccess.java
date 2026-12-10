package avicit.pb.partyscore;

import avicit.platform6.api.session.SessionHelper;
import avicit.platform6.msystem.sysdatapermissions.sysdatapermissionsauth.service.SysDataPermissionsAuthService;
import org.apache.ibatis.session.SqlSessionFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import javax.servlet.http.HttpServletRequest;
import java.util.*;

import static avicit.pb.partyscore.ScoreRules.*;

@Service
public class ScoreAccess {
    private static final String MAPPER = "PartyScorePermissionMapper.xml";
    @Autowired private JdbcTemplate jdbc;
    @Autowired private SysDataPermissionsAuthService permissions;
    @Autowired private SqlSessionFactory sessions;

    String user(HttpServletRequest request) {
        String id = text(SessionHelper.getLoginSysUserId(request));
        require(!id.isEmpty(), "请先登录");
        return id;
    }

    boolean role(String user, String role) {
        return jdbc.queryForObject("select count(*) from SYS_USER_ROLE ur join SYS_ROLE r on r.ID=ur.SYS_ROLE_ID "
                + "where ur.SYS_USER_ID=? and r.ROLE_NAME=? and nvl(r.VALID_FLAG,'1')='1'", Integer.class, user, role) > 0;
    }

    String scope(HttpServletRequest request, String source) {
        return scopeByMethod(request, SELF.equals(source) ? "selectVisibleSelfScoreItemIds" : "selectVisibleScoreItemIds");
    }

    String scopeByMethod(HttpServletRequest request, String method) {
        String userId = user(request);
        List<Map<String, String>> rules = new ArrayList<>();
        List<String> resources = jdbc.queryForList("select distinct MAPPER_NAME from SYS_DATA_PERMISSIONS_METHOD "
                + "where TYPE='0' and TABLE_NAME='DYN_PARTY_SCORE_ITEM' and METHOD=? and MAPPER_NAME is not null", String.class, method);
        for (String resource : resources) {
            String path = resource.trim().replace('\\', '/');
            if (path.endsWith("]")) path = path.substring(0, path.length() - 1);
            if (!MAPPER.equals(path) && !path.endsWith("/" + MAPPER)) continue;
            List<Map<String, String>> matched = permissions.checkMapper(resource, method, userId);
            if (matched != null) rules.addAll(matched);
        }
        if (rules.isEmpty()) return "select ID from DYN_PARTY_SCORE_ITEM where 1=0";
        Map<String, String> args = new HashMap<>();
        args.put("loginUserId", userId);
        args.put("loginDeptId", SessionHelper.getCurrentDeptId(request));
        args.put("loginOrgId", SessionHelper.getCurrentOrgIdentity(request));
        args.put("tableName", "DYN_PARTY_SCORE_ITEM");
        String sql = sessions.getConfiguration().getMappedStatement("avicit.pb.partyscore.dao.PartyScorePermissionMapper." + method)
                .getBoundSql(null).getSql();
        String scoped = permissions.splicingSql(sql, args, rules);
        require(!text(scoped).isEmpty(), "无法读取行数据权限，请核对平台公式");
        return scoped;
    }

    String userName(String id) {
        return jdbc.queryForList("select NAME from SYS_USER where ID=? and STATUS='1'", String.class, id).stream().findFirst().orElse("");
    }

    String deptName(String id) {
        return text(jdbc.queryForObject("select max(DEPT_NAME) from SYS_DEPT_V where ID=?", String.class, id));
    }

    String myParty(String userId) {
        String sql = "select org.ID from (select o.ID,o.PARTY_NAME,o.PARENT_ID,level DISTANCE from PARTY_ORGANIZATION o start with o.ID in (";
        String hierarchy = ") connect by nocycle prior o.PARENT_ID=o.ID) org where " + partyPredicate("org")
                + " order by org.DISTANCE,org.ID";
        List<String> rows = jdbc.queryForList(sql + "select PARTY_ID from PARTY_MEMBER where USER_ID=? and nvl(STATUS,'1')<>'0'"
                + hierarchy, String.class, userId);
        if (rows.isEmpty()) {
            rows = jdbc.queryForList(sql + "select PARTY_ID from PARTY_ORGAN_MEMBER where USER_ID=? and nvl(VALID_FLAG,'1')='1'"
                    + hierarchy, String.class, userId);
        }
        return rows.isEmpty() ? "" : rows.get(0);
    }

    static String partyPredicate(String alias) {
        return alias + ".PARENT_ID is not null and (" + alias + ".PARTY_NAME like '%支部%' or "
                + alias + ".PARTY_NAME like '%党总支%' or " + alias + ".PARTY_NAME like '%党委%') and " + alias + ".PARTY_NAME not like '%党小组%'";
    }
}
