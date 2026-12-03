import avicit.platform6.commons.utils.DESUtils;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.sql.*;
import java.util.Properties;

/** Installs the PB module using the target project's existing JDBC configuration. */
public class GroupAdjustInstall {
    public static void main(String[] args) throws Exception {
        boolean intranet = args.length == 1 && "--intranet".equals(args[0]);
        if (args.length != 0 && !intranet) throw new IllegalArgumentException("Usage: GroupAdjustInstall [--intranet]");
        Properties settings = new Properties();
        try (InputStream input = Files.newInputStream(Paths.get(intranet ? "WebRoot/WEB-INF/classes/jdbc.properties" : "src/jdbc.properties"))) {
            settings.load(input);
        }
        String url = settings.getProperty("bonecp0.url").trim();
        if (!intranet && !url.matches("jdbc:dm://(127\\.0\\.0\\.1|localhost):5236(?:[/?;].*)?"))
            throw new IllegalArgumentException("Use the local PB DM database");
        Class.forName("dm.jdbc.driver.DmDriver");
        try (Connection db = DriverManager.getConnection(url, settings.getProperty("bonecp0.username"),
                DESUtils.decryptBasedDes(settings.getProperty("bonecp0.password")))) {
            installSchema(db);
            db.setAutoCommit(false);
            try {
                register(db);
                db.commit();
            } catch (Exception ex) {
                db.rollback();
                throw ex;
            }
        }
        System.out.println("DXZZTZ tables, BPM form and model, catalog, menu, and permission method installed.");
    }

    private static void installSchema(Connection db) throws Exception {
        String sql = new String(Files.readAllBytes(Paths.get("db/party_group_adjust.sql")), StandardCharsets.UTF_8);
        for (String segment : sql.split(";")) {
            String statement = segment.trim();
            if (statement.isEmpty()) continue;
            if (statement.startsWith("CREATE TABLE ")) {
                String table = statement.split("\\s+")[2];
                if (exists(db, "select count(*) from USER_TABLES where TABLE_NAME=?", table)) continue;
            }
            try (Statement command = db.createStatement()) {
                command.execute(statement);
            }
        }
    }

    private static void register(Connection db) throws Exception {
        if (!exists(db, "select count(*) from BPM_FORMS where FORM_CODE='DXZZTZ'")) {
            update(db, "insert into BPM_FORMS (ID,FORM_CODE,FORM_NAME,FORM_URL,FORM_TYPE,APP_ID,VALID_FLAG,LAST_UPDATE_DATE,"
                    + "LAST_UPDATED_BY,CREATION_DATE,CREATED_BY,LAST_UPDATE_IP,VERSION,IS_PROXY) values ('DXZZTZ','DXZZTZ','党小组长调整',"
                    + "'platform/avicit/pb/partygroupadjust/form','uri','1','1',sysdate,'1',sysdate,'1','127.0.0.1',0,'N')");
        }
        if (!exists(db, "select count(*) from BPM_PROCESS_DEF where KEY_='dxzztz'")
                && !exists(db, "select count(*) from BPM_DEPLOYPROP where KEY_='pdkey' and STRINGVAL_='dxzztz'")) {
            byte[] flow = Files.readAllBytes(Paths.get("config/bpm/DXZZTZ.xml"));
            update(db, "insert into BPM_PROCESS_DEF (DBID_,KEY_,NAME_,XML_,PNG_,STATE_,APP_,DESIGNER_,DEPLOYER_,ISUFLOW_) "
                    + "values ('DXZZTZ_MODEL','dxzztz','党小组长调整',?,?,'0','Platform','1','1','1')", flow, Files.readAllBytes(Paths.get("config/bpm/DXZZTZ.png")));
        }
        update(db, "insert into BPM_CATALOG_PROCESS_RELATION (DBID_,BUSSINESS_CATALOG_DBID_,BPM_PROCESS_KEY_) "
                + "select 'DXZZTZ_PARTYWORK',c.DBID_,'dxzztz' from BPM_CATALOG c "
                + "where c.CODE_='partyWork' and c.ORG_IDENTITY='ORG_ROOT' and rownum=1 "
                + "and not exists (select 1 from BPM_CATALOG_PROCESS_RELATION where BPM_PROCESS_KEY_='dxzztz')");
        if (!exists(db, "select count(*) from SYS_DATA_PERMISSIONS_METHOD where ID='DXZZTZ_PERMISSION'")) {
            update(db, "insert into SYS_DATA_PERMISSIONS_METHOD (ID,TYPE,TABLE_NAME,TABLE_REMARKS,MAPPER_NAME,MAPPER_REMARKS,METHOD,"
                    + "METHOD_REMARKS,LAST_UPDATE_DATE,LAST_UPDATED_BY,CREATION_DATE,CREATED_BY,LAST_UPDATE_IP,VERSION,ORG_IDENTITY) "
                    + "values ('DXZZTZ_PERMISSION','0','DYN_PARTY_GROUP_ADJUST','党小组长调整','PartyGroupAdjustPermissionMapper.xml','党小组长调整',"
                    + "'selectVisibleAdjustmentIds','申请列表、详情及导出',sysdate,'1',sysdate,'1','127.0.0.1',0,'ORG_ROOT')");
        }
        if (!exists(db, "select count(*) from SYS_MENU_DIRECTORY where MENU_CODE='DXZZTZ'")) {
            String parent = parentMenu(db);
            update(db, "insert into SYS_MENU_DIRECTORY (ID,APP_ID,MENU_CODE,MENU_URL,PARENT_ID,MENU_ORDER,MENU_TYPE,MENU_STATUS,"
                    + "LAST_UPDATE_DATE,LAST_UPDATED_BY,CREATION_DATE,CREATED_BY,LAST_UPDATE_IP,VERSION,MENU_VIEW,IS_MENU,ORG_IDENTITY,"
                    + "IS_SHOW,MENU_NAME,OPEN_TYPE) values ('DXZZTZ_MENU','1','DXZZTZ','platform/avicit/pb/partygroupadjust/manage',?,91,'1','1',"
                    + "sysdate,'1',sysdate,'1','127.0.0.1',0,'avicit/pb/partygroupadjust/GroupAdjustManage.jsp','0','ORG_ROOT','0','党小组长调整','_mainframe')",
                    parent);
        }
        update(db, "insert into SYS_RESOURCE (ID,KEY,VALUE,TYPE,PARENT_ID,RES_STATUS,ORG_IDENTITY,SYS_APPLICATION_ID,"
                + "LAST_UPDATE_DATE,LAST_UPDATED_BY,CREATION_DATE,CREATED_BY,LAST_UPDATE_IP,VERSION) "
                + "select m.ID,m.MENU_NAME,m.MENU_URL,'MENU',m.PARENT_ID,m.MENU_STATUS,m.ORG_IDENTITY,m.APP_ID,"
                + "sysdate,'1',sysdate,'1','127.0.0.1',0 from SYS_MENU_DIRECTORY m "
                + "where m.MENU_CODE='DXZZTZ' and m.MENU_URL='platform/avicit/pb/partygroupadjust/manage' "
                + "and not exists (select 1 from SYS_RESOURCE where ID=m.ID)");
        update(db, "insert into SYS_ACCESSCONTROL (ID,TARGET_TYPE,TARGET_ID,RESOURE_ID,ACCESSIBILITY,OPERABILITY,"
                + "SYS_APPLICATION_ID,LAST_UPDATE_DATE,LAST_UPDATED_BY,CREATION_DATE,CREATED_BY,LAST_UPDATE_IP,VERSION,ORG_IDENTITY) "
                + "select 'DXZZTZ_MENU_COMM_USER','R',role.ID,r.ID,1,1,r.SYS_APPLICATION_ID,sysdate,'1',sysdate,'1','127.0.0.1',0,r.ORG_IDENTITY "
                + "from SYS_MENU_DIRECTORY m join SYS_RESOURCE r on r.ID=m.ID "
                + "join SYS_ROLE role on role.ORG_IDENTITY=r.ORG_IDENTITY and role.SYS_APPLICATION_ID=r.SYS_APPLICATION_ID "
                + "where m.MENU_CODE='DXZZTZ' and r.VALUE='platform/avicit/pb/partygroupadjust/manage' and r.TYPE='MENU' "
                + "and role.ROLE_CODE='comm_user' and not exists (select 1 from SYS_ACCESSCONTROL a "
                + "where a.RESOURE_ID=r.ID and a.TARGET_ID=role.ID and a.TARGET_TYPE='R')");
    }

    private static String parentMenu(Connection db) throws Exception {
        try (Statement command = db.createStatement(); ResultSet cursor = command.executeQuery(
                "select ID from SYS_MENU_DIRECTORY where MENU_NAME in ('党组织管理','党员管理') order by "
                + "case when MENU_NAME='党员管理' then 0 else 1 end,ID")) {
            if (cursor.next()) return cursor.getString(1);
            throw new IllegalStateException("找不到党组织管理或党员管理菜单");
        }
    }

    private static boolean exists(Connection db, String sql, Object... values) throws Exception {
        try (PreparedStatement command = db.prepareStatement(sql)) {
            bind(command, values);
            try (ResultSet cursor = command.executeQuery()) {
                return cursor.next() && cursor.getLong(1) > 0;
            }
        }
    }

    private static void update(Connection db, String sql, Object... values) throws Exception {
        try (PreparedStatement command = db.prepareStatement(sql)) {
            bind(command, values);
            command.executeUpdate();
        }
    }

    private static void bind(PreparedStatement command, Object[] values) throws SQLException {
        for (int index = 0; index < values.length; index++) {
            if (values[index] instanceof byte[]) command.setBytes(index + 1, (byte[]) values[index]);
            else command.setObject(index + 1, values[index]);
        }
    }
}
