package avicit.pb.partydues;

import avicit.platform6.api.session.SessionHelper;
import avicit.platform6.msystem.sysdatapermissions.sysdatapermissionsauth.service.SysDataPermissionsAuthService;
import org.apache.ibatis.session.SqlSessionFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import javax.servlet.http.HttpServletRequest;
import java.util.*;

@Service
public class DuesPermission {
    public static final String VIEW_CODE = "DFJS";
    public static final String METHOD = "selectVisibleDuesIds";
    @Autowired private SysDataPermissionsAuthService dataPermissions;
    @Autowired private SqlSessionFactory sqlSessionFactory;

    public String visibleIds(HttpServletRequest request) {
        String user = SessionHelper.getLoginSysUserId(request);
        DuesExcel.require(!DuesExcel.text(user).isEmpty(), "请先登录");
        String sql = sqlSessionFactory.getConfiguration().getMappedStatement(
                "avicit.pb.partydues.dao.DuesPermissionMapper." + METHOD).getBoundSql(null).getSql();
        List<Map<String, String>> rules = dataPermissions.checkEform(VIEW_CODE, "DYN_DFJS", user);
        // Match the native view: only an assigned view formula adds a row filter.
        if (rules == null || rules.isEmpty()) return sql;
        Map<String, String> parameters = new HashMap<String, String>();
        parameters.put("loginUserId", user);
        parameters.put("loginDeptId", SessionHelper.getCurrentDeptId(request));
        parameters.put("loginOrgId", SessionHelper.getCurrentOrgIdentity(request));
        parameters.put("tableName", "DYN_DFJS");
        String scoped = dataPermissions.splicingSql(sql, parameters, rules);
        DuesExcel.require(scoped != null && !scoped.trim().isEmpty(), "党费计算行数据权限解析失败，请核对系统授权公式");
        return scoped;
    }
}
