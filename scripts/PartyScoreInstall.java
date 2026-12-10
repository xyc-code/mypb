import avicit.platform6.commons.utils.DESUtils;

import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.sql.*;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class PartyScoreInstall {
    private static final String AUDIT = "ID,CREATED_BY,CREATION_DATE,LAST_UPDATED_BY,LAST_UPDATE_DATE,LAST_UPDATE_IP,VERSION,ORG_IDENTITY,CREATED_DEPT";
    private static final String INITIAL = "?,'1',sysdate,'1',sysdate,'127.0.0.1',0,'ORG_ROOT',null";
    private static final Map<String, String> DEDUCTION_NAMES = new LinkedHashMap<>();
    static {
        DEDUCTION_NAMES.put("安全", "生产安全部");
        DEDUCTION_NAMES.put("保密", "保密部");
        DEDUCTION_NAMES.put("保卫", "保卫部");
        DEDUCTION_NAMES.put("质量", "质量与适航部");
    }

    public static void main(String[] args) throws Exception {
        boolean intranet = args.length == 1 && "--intranet".equals(args[0]);
        if (args.length != 0 && !intranet) throw new IllegalArgumentException("Usage: PartyScoreInstall [--intranet]");
        Properties settings = new Properties();
        try (InputStream input = Files.newInputStream(Paths.get(intranet ? "WebRoot/WEB-INF/classes/jdbc.properties" : "src/jdbc.properties"))) {
            settings.load(input);
        }
        String jdbc = settings.getProperty("bonecp0.url").trim();
        if (!intranet && !jdbc.matches("jdbc:dm://(127\\.0\\.0\\.1|localhost):5236(?:[/?;].*)?"))
            throw new IllegalArgumentException("Use the local PB DM database");
        Class.forName("dm.jdbc.driver.DmDriver");
        try (Connection db = DriverManager.getConnection(jdbc, settings.getProperty("bonecp0.username"),
                DESUtils.decryptBasedDes(settings.getProperty("bonecp0.password")))) {
            installSchema(db);
            upgradeSchema(db);
            upgradeIndicatorScopes(db);
            db.setAutoCommit(false);
            try {
                seed(db);
                migrateIndicatorScopes(db);
                register(db);
                db.commit();
            } catch (Exception ex) {
                db.rollback();
                throw ex;
            }
        }
        System.out.println("PARTYSCORE schema, rules and BPM models installed.");
    }

    private static void installSchema(Connection db) throws Exception {
        String sql = new String(Files.readAllBytes(Paths.get("db/party_score.sql")), StandardCharsets.UTF_8);
        for (String segment : sql.split(";")) {
            String statement = segment.trim();
            if (statement.isEmpty()) continue;
            if (statement.startsWith("CREATE TABLE ") && exists(db, "select TABLE_NAME from USER_TABLES where TABLE_NAME=?", statement.split("\\s+")[2])) continue;
            update(db, statement);
        }
    }

    private static void upgradeSchema(Connection db) throws SQLException {
        addColumn(db, "DYN_PARTY_SCORE", "APPLICANT_ID", "VARCHAR2(50)");
        addColumn(db, "DYN_PARTY_SCORE", "APPLICANT_DEPT_ID", "VARCHAR2(50)");
        addColumn(db, "DYN_PARTY_SCORE", "PROCESS_ID", "VARCHAR2(50)");
        addColumn(db, "DYN_PARTY_SCORE_RULE", "DEFAULT_POINTS", "NUMBER(14,6)");
        addColumn(db, "DYN_PARTY_SCORE_RULE", "ENABLED", "NUMBER(1) DEFAULT 1 NOT NULL");
        addColumn(db, "DYN_PARTY_SCORE_ITEM", "EVENT_DATE", "DATE");
        addColumn(db, "DYN_PARTY_SCORE_ITEM", "ITEM_NOTE", "VARCHAR2(1500)");
        addColumn(db, "DYN_PARTY_SCORE_ITEM", "RULE_NAME_AT_SUBMIT", "VARCHAR2(250)");
        addColumn(db, "DYN_PARTY_SCORE_ITEM", "BASIS_AT_SUBMIT", "VARCHAR2(2000)");
        addColumn(db, "DYN_PARTY_SCORE_ITEM", "OPTIONS_AT_SUBMIT", "VARCHAR2(1000)");
        addColumn(db, "DYN_PARTY_SCORE_ITEM", "MIN_AT_SUBMIT", "NUMBER(14,6)");
        addColumn(db, "DYN_PARTY_SCORE_ITEM", "MAX_AT_SUBMIT", "NUMBER(14,6)");
        addColumn(db, "DYN_PARTY_SCORE_ITEM", "DEDUCT_AT_SUBMIT", "NUMBER(1)");
        addColumn(db, "DYN_PARTY_SCORE_ITEM", "REVIEW_DECISION", "NUMBER(1) CHECK (REVIEW_DECISION IN (0,1))");
        update(db, "update DYN_PARTY_SCORE_ITEM i set "
                + "(RULE_NAME_AT_SUBMIT,BASIS_AT_SUBMIT,OPTIONS_AT_SUBMIT,MIN_AT_SUBMIT,MAX_AT_SUBMIT,DEDUCT_AT_SUBMIT)="
                + "(select RULE_NAME,BASIS,FIXED_OPTIONS,MIN_SCORE,MAX_SCORE,DEDUCTION from DYN_PARTY_SCORE_RULE r where r.ID=i.RULE_ID)"
                + " where i.RESULT_CODE<>'DRAFT' and i.RULE_NAME_AT_SUBMIT is null");
        // Existing seed edits keep their business values and grants.
        update(db, "update DYN_PARTY_SCORE_RULE set RULE_NAME=replace(RULE_NAME,'·',' '),LAST_UPDATE_DATE=sysdate,VERSION=VERSION+1"
                + " where ID in ('R1','R2','R3','R4','R5','R6','R7') and RULE_NAME like '%·%'");
        update(db, "update DYN_PARTY_SCORE_RULE set BASIS=replace(BASIS,'≥','不少于'),FIXED_OPTIONS=replace(FIXED_OPTIONS,'≥','不少于'),"
                + "LAST_UPDATE_DATE=sysdate,VERSION=VERSION+1 where ID='R20' and (BASIS like '%≥%' or FIXED_OPTIONS like '%≥%')");
        update(db, "update DYN_PARTY_SCORE_RULE set BASIS=replace(BASIS,'–','至'),LAST_UPDATE_DATE=sysdate,VERSION=VERSION+1"
                + " where ID in ('R34','R47') and BASIS like '%–%'");
    }

    private static void addColumn(Connection db, String table, String column, String type) throws SQLException {
        if (!exists(db, "select COLUMN_NAME from USER_TAB_COLUMNS where TABLE_NAME=? and COLUMN_NAME=?", table, column)) {
            update(db, "alter table " + table + " add " + column + " " + type);
        }
    }

    private static void upgradeIndicatorScopes(Connection db) throws SQLException {
        addColumn(db, "DYN_PARTY_SCORE_RULE", "LAUNCH_SCOPE", "VARCHAR2(6)");
        addColumn(db, "DYN_PARTY_SCORE_RULE", "SELF_CATEGORY", "VARCHAR2(8)");
    }

    private static void migrateIndicatorScopes(Connection db) throws SQLException {
        update(db, "update DYN_PARTY_SCORE_RULE r set LAUNCH_SCOPE=case when r.SELF_REPORT=1 and r.DEDUCTION=0 "
                + "then case when exists (select 1 from DYN_PARTY_SCORE_GRANT g where g.RULE_ID=r.ID) then 'BOTH' else 'SELF' end "
                + "else 'OFFICE' end, SELF_CATEGORY=case when r.SELF_REPORT=1 and r.DEDUCTION=0 then "
                + "case r.CATEGORY when '获得荣誉奖项' then 'HONOR' when '经验交流及发表与用户满意度评价' then 'EXCHANGE' end end, "
                + "LAST_UPDATE_DATE=sysdate,VERSION=VERSION+1 where r.LAUNCH_SCOPE is null");
    }

    private static void seed(Connection db) throws Exception {
        Set<String> missing = new TreeSet<>();
        List<String> lines = Files.readAllLines(Paths.get("db/party_score_rules.tsv"), StandardCharsets.UTF_8);
        for (String line : lines.subList(1, lines.size())) {
            String[] c = line.split("\t", -1);
            if (c.length != 14) throw new IllegalArgumentException("Rule row length " + c[0]);
            if (exists(db, "select ID from DYN_PARTY_SCORE_RULE where ID=?", c[0])) {
                if ("R28".equals(c[0])) {
                    update(db, "update DYN_PARTY_SCORE_RULE set RULE_NAME=?,BASIS=?,FIXED_OPTIONS=?,LAST_UPDATE_DATE=sysdate,VERSION=VERSION+1"
                                    + " where ID='R28' and RULE_NAME=? and BASIS=? and FIXED_OPTIONS=? and DEFAULT_POINTS is null",
                            c[3], c[4], c[5], "先进基层党组织表彰奖励", "获市级、省部级先进基层党组织表彰奖励加0.1分，获国家级先进基层党组织表彰奖励加0.2分。",
                            "市级或省部级=0.1|国家级=0.2");
                }
                continue;
            }
            update(db, "insert into DYN_PARTY_SCORE_RULE (" + AUDIT
                            + ",SORT_NO,CATEGORY,RULE_NAME,BASIS,FIXED_OPTIONS,MIN_SCORE,MAX_SCORE,GROUP_NAME,GROUP_CAP,PARENT_CAP,DEDUCTION,SELF_REPORT)"
                            + " values (" + INITIAL + ",?,?,?,?,?,?,?,?,?,?,?,?)", c[0], Integer.valueOf(c[1]), c[2], c[3], c[4], c[5],
                    num(c[6]), num(c[7]), c[8], num(c[9]), num(c[10]), Integer.valueOf(c[11]), Integer.valueOf(c[12]));
            if (c[13].isEmpty()) continue;
            Set<String> matched = new HashSet<>();
            for (String name : c[13].split("\\|")) {
                List<String> dept = strings(db, "select distinct ID from SYS_DEPT_V where DEPT_NAME=?", name);
                if (dept.isEmpty() && DEDUCTION_NAMES.containsKey(name))
                    dept = strings(db, "select distinct ID from SYS_DEPT_V where DEPT_NAME=?", DEDUCTION_NAMES.get(name));
                if (dept.size() != 1) {
                    missing.add(name);
                } else if (matched.add(dept.get(0))) {
                    update(db, "insert into DYN_PARTY_SCORE_GRANT (" + AUDIT + ",RULE_ID,DEPT_ID) values (" + INITIAL + ",?,?)",
                            UUID.randomUUID().toString().replace("-", ""), c[0], dept.get(0));
                }
            }
        }
        if (!missing.isEmpty()) System.out.println("请在归口权限维护页核对并补齐单位：" + String.join("、", missing));
    }

    private static void register(Connection db) throws Exception {
        registerForm(db, "PARTYSCORE", "基层党组织加减分", "form", "PartyScoreForm");
        registerForm(db, "PARTYSCOREOFFICE", "归口单位加减分", "officeForm", "PartyScoreForm");
        registerForm(db, "PARTYSCORESELF", "基层党组织加分", "selfForm", "PartyScoreSelfForm");
        for (String source : Arrays.asList("self", "office")) {
            String key = "partyscore" + source, code = key.toUpperCase(Locale.ROOT);
            String modelId = code + "_MODEL";
            byte[] xml = Files.readAllBytes(Paths.get("config/bpm/" + code + ".xml"));
            if (!exists(db, "select DBID_ from BPM_PROCESS_DEF where KEY_=?", key)) {
                byte[] png = Files.readAllBytes(Paths.get("config/bpm/" + code + ".png"));
                update(db, "insert into BPM_PROCESS_DEF (DBID_,KEY_,NAME_,XML_,PNG_,STATE_,APP_,DESIGNER_,DEPLOYER_,ISUFLOW_)"
                                + " values (?,?,?,?,?,'0','Platform','1','1','1')", modelId, key,
                        "基层党组织加减分（" + ("self".equals(source) ? "基层自报" : "归口发起") + "）", xml, png);
            } else {
                try (PreparedStatement query = db.prepareStatement("select XML_ from BPM_PROCESS_DEF where DBID_=? and KEY_=?")) {
                    bind(query, modelId, key);
                    try (ResultSet rs = query.executeQuery()) {
                        if (rs.next()) {
                            byte[] previous = rs.getBytes(1);
                            if (previous != null) {
                                String model = new String(previous, StandardCharsets.UTF_8);
                                String legacy = "=" + (char) 34 + "PARTYSCORE" + (char) 34;
                                String current = "=" + (char) 34 + code + (char) 34;
                                String upgraded = withoutLegacyReviewActors(model.replace(legacy, current));
                                if ("office".equals(source)) upgraded = officeModel(upgraded, xml);
                                else upgraded = selfSecretarySelection(upgraded);
                                upgraded = lineReviewModel(upgraded);
                                if (!model.equals(upgraded)) update(db, "update BPM_PROCESS_DEF set XML_=? where DBID_=?",
                                        upgraded.getBytes(StandardCharsets.UTF_8), modelId);
                            }
                        }
                    }
                }
            }
            update(db, "insert into BPM_CATALOG_PROCESS_RELATION (DBID_,BUSSINESS_CATALOG_DBID_,BPM_PROCESS_KEY_) "
                    + "select ?,c.DBID_,? from BPM_CATALOG c where c.CODE_='partyWork' and c.ORG_IDENTITY='ORG_ROOT' and rownum=1"
                    + " and not exists (select 1 from BPM_CATALOG_PROCESS_RELATION where BPM_PROCESS_KEY_=?)", code + "_CAT", key, key);
        }
    }

    static String selfSecretarySelection(String model) {
        return model.replaceFirst("(?s)(<task\\b[^>]*\\bname=\"taskSecretary\"[^>]*>(?:(?!</task>).)*?<meta name=\"isSelectUser\">)no(</meta>)", "$1yes$2");
    }

    static String lineReviewModel(String model) {
        return model.replaceAll("(?s)\\s*<transition\\b[^>]*\\bto=\"endRejected\"[^>]*>.*?</transition>", "")
                .replaceAll("(?s)\\s*<end\\b[^>]*\\bname=\"endRejected\"[^>]*>.*?</end>", "")
                .replaceAll("(<transition\\b[^>]*\\bto=\"endApproved\"[^>]*\\balias=\")[^\"]*", "$1办结")
                .replaceAll("(<end\\b[^>]*\\bname=\"endApproved\"[^>]*?)(label=\"[^\"]*\"\\s+alias=\")[^\"]*", "$1label=\"办结\" alias=\"办结")
                .replace("endApproved", "endScored");
    }

    static String officeModel(String existing, byte[] template) throws Exception {
        javax.xml.parsers.DocumentBuilder builder = javax.xml.parsers.DocumentBuilderFactory.newInstance().newDocumentBuilder();
        org.w3c.dom.Document previous = builder.parse(new java.io.ByteArrayInputStream(existing.getBytes(StandardCharsets.UTF_8)));
        org.w3c.dom.Document updated = builder.parse(new java.io.ByteArrayInputStream(template));
        if (previous.getElementsByTagName("foreach").getLength() > 0) {
            return existing.replace("alias=\"同意\"","alias=\"办结\"").replace("同意办结","办结");
        }
        org.w3c.dom.NodeList oldTasks = previous.getElementsByTagName("task");
        org.w3c.dom.NodeList newTasks = updated.getElementsByTagName("task");
        for (int i=0; i<oldTasks.getLength(); i++) {
            org.w3c.dom.Element oldTask = (org.w3c.dom.Element)oldTasks.item(i);
            for (int j=0; j<newTasks.getLength(); j++) {
                org.w3c.dom.Element task = (org.w3c.dom.Element)newTasks.item(j);
                if (!oldTask.getAttribute("name").equals(task.getAttribute("name"))) continue;
                if (oldTask.hasAttribute("candidate-users") && !task.hasAttribute("candidate-users")) {
                    task.setAttribute("candidate-users",oldTask.getAttribute("candidate-users"));
                    org.w3c.dom.NodeList actors = oldTask.getElementsByTagName("actors");
                    for (int k=0;k<actors.getLength();k++) task.appendChild(updated.importNode(actors.item(k),true));
                }
            }
        }
        java.io.StringWriter writer = new java.io.StringWriter();
        javax.xml.transform.TransformerFactory.newInstance().newTransformer().transform(
                new javax.xml.transform.dom.DOMSource(updated),new javax.xml.transform.stream.StreamResult(writer));
        return writer.toString();
    }

    static String withoutLegacyReviewActors(String model) {
        Pattern review = Pattern.compile("(?s)<task\\b(?=[^>]*\\bname=\"(?:taskOffice|taskFinal)\")[^>]*>.*?</task>");
        Matcher tasks = review.matcher(model);
        StringBuffer result = new StringBuffer();
        while (tasks.find()) {
            String task = tasks.group();
            String updated = task.replaceFirst("(?s)<actors\\b[^>]*>\\s*<actor\\b[^>]*>"
                    + "(?:(?!</actor>).)*<id>avicit\\.pb\\.partyscore\\.ScoreActors</id>"
                    + "(?:(?!</actor>).)*</actor>\\s*</actors>\\s*", "");
            if (!task.equals(updated)) updated = updated.replaceFirst(" candidate-users=\"[^\"]*\"", "");
            tasks.appendReplacement(result, Matcher.quoteReplacement(updated));
        }
        return tasks.appendTail(result).toString();
    }

    private static void registerForm(Connection db, String code, String label, String route, String view) throws Exception {
        if (exists(db, "select ID from BPM_FORMS where FORM_CODE=?", code)) {
            if ("PARTYSCORESELF".equals(code)) {
                update(db, "update BPM_FORMS set ATTRIBUTE_01=? where FORM_CODE=? and ATTRIBUTE_01=?",
                        "/avicit/pb/partyscore/" + view + ".jsp", code, "/avicit/pb/partyscore/PartyScoreForm.jsp");
            }
            return;
        }
        update(db, "insert into BPM_FORMS (ID,FORM_CODE,FORM_NAME,FORM_URL,ATTRIBUTE_01,FORM_TYPE,APP_ID,VALID_FLAG,"
                + "LAST_UPDATE_DATE,LAST_UPDATED_BY,CREATION_DATE,CREATED_BY,LAST_UPDATE_IP,VERSION,IS_PROXY) values"
                + " (?,?,?,?,?,'uri','1','1',sysdate,'1',sysdate,'1','127.0.0.1',0,'N')", code, code, label,
                "platform/avicit/pb/partyscore/" + route, "/avicit/pb/partyscore/" + view + ".jsp");
    }

    private static BigDecimal num(String value) {
        return value.isEmpty() ? null : new BigDecimal(value);
    }

    private static boolean exists(Connection db, String sql, Object... args) throws SQLException {
        return !strings(db, sql, args).isEmpty();
    }

    private static List<String> strings(Connection db, String sql, Object... args) throws SQLException {
        try (PreparedStatement query = db.prepareStatement(sql)) {
            bind(query, args);
            try (ResultSet rs = query.executeQuery()) {
                List<String> values = new ArrayList<>();
                while (rs.next()) values.add(rs.getString(1));
                return values;
            }
        }
    }

    private static void update(Connection db, String sql, Object... args) throws SQLException {
        try (PreparedStatement stmt = db.prepareStatement(sql)) {
            bind(stmt, args);
            stmt.executeUpdate();
        }
    }

    private static void bind(PreparedStatement stmt, Object... args) throws SQLException {
        for (int i = 0; i < args.length; i++) {
            if (args[i] instanceof byte[]) stmt.setBytes(i + 1, (byte[]) args[i]);
            else stmt.setObject(i + 1, args[i]);
        }
    }
}
