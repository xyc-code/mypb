package avicit.pb.partygroupadjust;

import avicit.platform6.api.session.SessionHelper;
import avicit.platform6.msystem.sysdatapermissions.sysdatapermissionsauth.service.SysDataPermissionsAuthService;
import org.apache.ibatis.session.SqlSessionFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import javax.servlet.http.HttpServletRequest;
import java.util.*;

@Service
public class GroupAdjustPermission {
    private static final String MAPPER = "PartyGroupAdjustPermissionMapper.xml";
    private static final String METHOD = "selectVisibleAdjustmentIds";
    @Autowired private SysDataPermissionsAuthService permissions;
    @Autowired private SqlSessionFactory sessions;
    @Autowired private JdbcTemplate jdbc;

    public String visibleIds(HttpServletRequest request) {
        String user = GroupAdjustService.login(request);
        List<Map<String, String>> rules = new ArrayList<>();
        List<String> resources = jdbc.queryForList("select distinct MAPPER_NAME from SYS_DATA_PERMISSIONS_METHOD "
                + "where TYPE='0' and TABLE_NAME='DYN_PARTY_GROUP_ADJUST' and METHOD=? and MAPPER_NAME is not null",
                String.class, METHOD);
        for (String resource : resources) {
            String path = resource.trim().replace('\\', '/');
            if (path.endsWith("]")) path = path.substring(0, path.length() - 1);
            if (MAPPER.equals(path) || path.endsWith("/" + MAPPER)) {
                List<Map<String, String>> matched = permissions.checkMapper(resource, METHOD, user);
                if (matched != null) rules.addAll(matched);
            }
        }
        String sql = sessions.getConfiguration().getMappedStatement(
                "avicit.pb.partygroupadjust.dao.PartyGroupAdjustPermissionMapper." + METHOD).getBoundSql(null).getSql();
        if (rules.isEmpty()) return sql;

        Map<String, String> parameters = new HashMap<>();
        parameters.put("loginUserId", user);
        parameters.put("loginDeptId", SessionHelper.getCurrentDeptId(request));
        parameters.put("loginOrgId", SessionHelper.getCurrentOrgIdentity(request));
        parameters.put("tableName", "DYN_PARTY_GROUP_ADJUST");
        String scoped = permissions.splicingSql(sql, parameters, rules);
        GroupAdjustService.require(!GroupAdjustService.text(scoped).isEmpty(), "行数据权限公式解析失败，请核对平台配置");
        return scoped;
    }
}
