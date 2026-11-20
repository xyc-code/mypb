import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.sql.*;
import java.util.*;
import java.util.regex.*;

/** Add only this module. Re-running preserves business data, role grants and edited workflow models. */
public class PartyDuesInstall {
    public static void main(String[] args) throws Exception {
        String password = System.getenv("PB_TEST_DB_PASSWORD");
        if (password == null) throw new IllegalStateException("Set PB_TEST_DB_PASSWORD");
        Class.forName("dm.jdbc.driver.DmDriver");
        try (Connection c = DriverManager.getConnection(args.length > 0 ? args[0] : "jdbc:dm://127.0.0.1:5236", args.length > 1 ? args[1] : "DJ", password)) {
            String ddl = new String(Files.readAllBytes(Paths.get("db/party_dues.sql")), StandardCharsets.UTF_8);
            for (String table : new String[]{"DYN_DFJS", "DYN_DFJS_MX"}) {
                if (!exists(c, "select count(*) from USER_TABLES where TABLE_NAME=?", table)) {
                    Matcher m = Pattern.compile("CREATE TABLE " + table + " \\((.*?)\\n\\);", Pattern.DOTALL).matcher(ddl);
                    if (!m.find()) throw new IllegalStateException("Missing DDL for " + table);
                    execute(c, m.group());
                }
            }
            Matcher index = Pattern.compile("CREATE (?:UNIQUE )?INDEX (\\w+).*?;", Pattern.DOTALL).matcher(ddl);
            while (index.find()) if (!exists(c, "select count(*) from USER_INDEXES where INDEX_NAME=?", index.group(1))) execute(c, index.group());
            c.setAutoCommit(false);
            try {
                Map<String, String> labels = new HashMap<String, String>();
                String[][] names = {{"PARTY_ID","党组织ID"},{"PARTY_NAME","党支部"},{"DUES_YEAR","年份"},{"DUES_MONTH","月份"},
                        {"BATCH_NO","导入批次"},{"TITLE","标题"},{"OFFICER_ID","组织委员"},{"SECRETARY_ID","基层书记"},
                        {"PROCESS_INSTANCE_ID","流程实例ID"},{"COMPLETED_DATE","流程完成时间"},{"FK_COL_ID","主表ID"},
                        {"SORT_ORDER","序号"},{"MEMBER_NAME","姓名"},{"IDENTITY_NO","身份证号"},{"POST_SALARY","岗位工资"},
                        {"BASIC_SALARY","基础工资"},{"BONUS","奖金"},{"SENIORITY_SALARY","工龄工资"},{"MEDICAL_INSURANCE","医疗保险"},
                        {"LARGE_MEDICAL_INSURANCE","大额医疗保险"},{"PENSION_INSURANCE","养老保险"},{"HOUSING_FUND","公积金"},
                        {"ENTERPRISE_ANNUITY","企业年金"},{"UNEMPLOYMENT_INSURANCE","失业保险"},{"TAX_BASE","扣税基数"},
                        {"INCOME_TAX","所得税"},{"DUES_BASE","党费基数"},{"PAYABLE_DUES","上交党费"},{"ACTUAL_DUES","实交党费"},{"REMARKS","备注"}};
                for (String[] name : names) labels.put(name[0], name[1]);
                for (String table : new String[]{"DYN_DFJS", "DYN_DFJS_MX"}) {
                    String model = table + "_STORAGE", label = "DYN_DFJS".equals(table) ? "党费计算" : "党费计算明细";
                    if (!exists(c, "select count(*) from DB_TABLE where TABLE_NAME=?", table))
                        update(c, "insert into DB_TABLE (ID,TABLE_NAME,TABLE_COMMENTS,SYS_APPLICATION_ID,ORG_IDENTITY,TABLE_IS_CREATED,CREATION_DATE,"
                                + "LAST_UPDATE_DATE,CREATED_BY,LAST_UPDATED_BY,LAST_UPDATE_IP,VERSION,DATASOURCE_ID,DB_TYPE) "
                                + "values (?,?,?,'1','ORG_ROOT','Y',sysdate,sysdate,'1','1','127.0.0.1',0,'dataSource','1')", model, table, label);
                    else model = scalar(c, "select ID from DB_TABLE where TABLE_NAME=?", table);
                    execute(c, "comment on table " + table + " is '" + label + "'");
                    try (PreparedStatement s = c.prepareStatement("select COLUMN_NAME,DATA_TYPE,DATA_LENGTH,DATA_PRECISION,DATA_SCALE,NULLABLE,COLUMN_ID "
                            + "from USER_TAB_COLUMNS where TABLE_NAME=? order by COLUMN_ID")) {
                        s.setString(1, table);
                        try (ResultSet r = s.executeQuery()) {
                            while (r.next()) {
                                String col = r.getString(1), type = r.getString(2), comment = labels.containsKey(col) ? labels.get(col) : col;
                                execute(c, "comment on column " + table + "." + col + " is '" + comment + "'");
                                if (exists(c, "select count(*) from DB_TABLE_COL where TABLE_ID=? and COL_NAME=?", model, col)) continue;
                                String length = "DATE".equals(type) ? "0" : "NUMBER".equals(type) ? r.getString(4) : r.getString(3);
                                update(c, "insert into DB_TABLE_COL (ID,TABLE_ID,COL_NAME,COL_TYPE,COL_LENGTH,COL_NULLABLE,COL_COMMENTS,COL_IS_PK,COL_IS_UNIQUE,"
                                        + "SYS_APPLICATION_ID,ORG_IDENTITY,CREATION_DATE,LAST_UPDATE_DATE,CREATED_BY,LAST_UPDATED_BY,LAST_UPDATE_IP,VERSION,COL_IS_SYS,COL_DECIMAL) "
                                        + "values (?,?,?,?,?,?,?,?,?,'1','ORG_ROOT',sysdate,sysdate,'1','1','127.0.0.1',0,?,?)", table + "_C" + r.getInt(7), model, col, type,
                                        length, r.getString(6), comment, "ID".equals(col) ? "Y" : "N", "ID".equals(col) ? "Y" : "N", r.getInt(7) <= 9 ? "Y" : "N", "NUMBER".equals(type) ? r.getString(5) : "0");
                            }
                        }
                    }
                }
                if (!exists(c, "select count(*) from BPM_FORMS where FORM_CODE='DFJS'"))
                    update(c, "insert into BPM_FORMS (ID,FORM_CODE,FORM_NAME,FORM_URL,FORM_TYPE,APP_ID,VALID_FLAG,LAST_UPDATE_DATE,LAST_UPDATED_BY,CREATION_DATE,"
                            + "CREATED_BY,LAST_UPDATE_IP,VERSION,IS_PROXY) values ('DFJS','DFJS','党费计算','platform/avicit/pb/partydues/form','uri','1','1',sysdate,'1',sysdate,'1','127.0.0.1',0,'N')");
                if (!exists(c, "select count(*) from BPM_PROCESS_DEF where KEY_='dfjs'")
                        && !exists(c, "select count(*) from BPM_DEPLOYPROP where KEY_='pdkey' and STRINGVAL_='dfjs'"))
                    update(c, "insert into BPM_PROCESS_DEF (DBID_,KEY_,NAME_,XML_,PNG_,STATE_,APP_,DESIGNER_,DEPLOYER_,ISUFLOW_) "
                            + "values ('DFJS_MODEL','dfjs','党费计算',?,?,'0','Platform','1','1','1')",
                            Files.readAllBytes(Paths.get("config/bpm/DFJS.xml")), Files.readAllBytes(Paths.get("config/bpm/DFJS.png")));
                if (!exists(c, "select count(*) from SYS_MENU_DIRECTORY where MENU_CODE='DFJS'")) {
                    String parent = scalar(c, "select ID from SYS_MENU_DIRECTORY where MENU_NAME='党费管理' and rownum=1");
                    if (parent == null) throw new IllegalStateException("Missing 党费管理 parent menu");
                    update(c, "insert into SYS_MENU_DIRECTORY (ID,APP_ID,MENU_CODE,MENU_URL,PARENT_ID,MENU_ORDER,MENU_TYPE,MENU_STATUS,LAST_UPDATE_DATE,LAST_UPDATED_BY,"
                            + "CREATION_DATE,CREATED_BY,LAST_UPDATE_IP,VERSION,MENU_VIEW,IS_MENU,ORG_IDENTITY,IS_SHOW,MENU_NAME,OPEN_TYPE) "
                            + "values ('DFJS_MENU','1','DFJS','platform/avicit/pb/partydues/manage',?,90,'1','1',sysdate,'1',sysdate,'1','127.0.0.1',0,"
                            + "'avicit/pb/partydues/DuesManage.jsp','0','ORG_ROOT','0','党费计算','_mainframe')", parent);
                }
                String menu = scalar(c, "select ID from SYS_MENU_DIRECTORY where MENU_CODE='DFJS'");
                if (!exists(c, "select count(*) from SYS_DATA_PERMISSIONS_METHOD where ID='DFJS_PERMISSION'"))
                    update(c, "insert into SYS_DATA_PERMISSIONS_METHOD (ID,TYPE,TABLE_NAME,TABLE_REMARKS,VIEW_CODE,VIEW_NAME,"
                            + "MENU_ID,LAST_UPDATE_DATE,LAST_UPDATED_BY,CREATION_DATE,CREATED_BY,LAST_UPDATE_IP,VERSION,ORG_IDENTITY) "
                            + "values ('DFJS_PERMISSION','1','DYN_DFJS','党费计算','DFJS','党费计算',"
                            + "?,sysdate,'1',sysdate,'1','127.0.0.1',0,'ORG_ROOT')", menu);
                update(c, "update SYS_DATA_PERMISSIONS_METHOD set TYPE='1',VIEW_CODE='DFJS',VIEW_NAME='党费计算',"
                        + "MAPPER_NAME=null,MAPPER_REMARKS=null,METHOD=null,METHOD_REMARKS=null,LAST_UPDATE_DATE=sysdate "
                        + "where ID='DFJS_PERMISSION' and TYPE='0'");
                rule(c, "DFJS_RULE_ALL", "1", "全部数据", "1=1");
                rule(c, "DFJS_RULE_SELF", "2", "本人创建", "#{t}.CREATED_BY=#{loginUserId}");
                c.commit();
            } catch (Exception ex) { c.rollback(); throw ex; }
            System.out.println("DFJS installed: main/detail tables with nine audit columns, form, workflow model, menu and permission method. No roles granted; office participants are user-configured.");
        }
    }
    static void rule(Connection c, String id, String number, String name, String sql) throws Exception {
        if (!exists(c, "select count(*) from SYS_DATA_PERMISSIONS_RULE where ID=?", id))
            update(c, "insert into SYS_DATA_PERMISSIONS_RULE (ID,METHOD_ID,IDENTIFIER,RULE_NAME,STATE,FILTER_CONDITION_SQL,LAST_UPDATE_DATE,LAST_UPDATED_BY,"
                    + "CREATION_DATE,CREATED_BY,LAST_UPDATE_IP,VERSION,ORG_IDENTITY) values (?,'DFJS_PERMISSION',?,?,'0',?,sysdate,'1',sysdate,'1','127.0.0.1',0,'ORG_ROOT')", id, number, name, sql);
    }
    static boolean exists(Connection c, String sql, Object... args) throws Exception {
        try (PreparedStatement s = c.prepareStatement(sql)) { bind(s, args); try (ResultSet r = s.executeQuery()) { r.next(); return r.getLong(1) > 0; } }
    }
    static String scalar(Connection c, String sql, Object... args) throws Exception {
        try (PreparedStatement s = c.prepareStatement(sql)) { bind(s, args); try (ResultSet r = s.executeQuery()) { return r.next() ? r.getString(1) : null; } }
    }
    static void execute(Connection c, String sql) throws Exception { try (Statement s = c.createStatement()) { s.execute(sql); } }
    static void update(Connection c, String sql, Object... args) throws Exception {
        try (PreparedStatement s = c.prepareStatement(sql)) { bind(s, args); s.executeUpdate(); }
    }
    static void bind(PreparedStatement s, Object[] args) throws Exception {
        for (int i = 0; i < args.length; i++) if (args[i] instanceof byte[]) s.setBytes(i + 1, (byte[]) args[i]); else s.setObject(i + 1, args[i]);
    }
}
