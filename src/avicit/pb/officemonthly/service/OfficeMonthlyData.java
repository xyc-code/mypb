package avicit.pb.officemonthly.service;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.stereotype.Service;

import java.sql.Timestamp;
import java.time.YearMonth;
import java.util.*;

@Service
public class OfficeMonthlyData {
    @Autowired private JdbcTemplate jdbc;

    static final List<String> TYPES = Arrays.asList("基本组织", "基本队伍", "基本制度", "管理成果及取得荣誉", "信息化开发");
    private static final String OFFICE_FILTER =
            "d.NODE_NAME='党建工作部' and d.ROLE_CODE='DEPT_MINISTER' and d.ENABLED='Y' " +
            "and o.ROLE_CODE='OFFICE_DIRECTOR' and o.ENABLED='Y'";

    static String text(Object value) {
        return value == null ? "" : value.toString().trim();
    }

    static void require(boolean valid, String message) {
        if (!valid) throw new IllegalArgumentException(message);
    }

    static Map<String,Object> row(Object... pairs) {
        Map<String,Object> result = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) result.put((String) pairs[i], pairs[i+1]);
        return result;
    }

    // 同一节点可以绑定多人。姓名从平台账号取，避免人员调整后依靠姓名反查收件人。
    public List<Map<String,Object>> offices() {
        List<Map<String,Object>> nodes = jdbc.queryForList(
                "select o.ID,o.NODE_NAME,o.ORG_IDENTITY,d.USER_ID LEADERS,o.USER_ID DIRECTORS,s.USER_ID STAFF " +
                "from DYN_DW_PLAN3_PERSON_TREE d join DYN_DW_PLAN3_PERSON_TREE o on o.PARENT_ID=d.ID " +
                "left join DYN_DW_PLAN3_PERSON_TREE s on s.PARENT_ID=o.ID and s.ROLE_CODE='STAFF' and s.ENABLED='Y' " +
                "where " + OFFICE_FILTER + " order by o.SORT_NO,o.ID,s.SORT_NO,s.ID");
        Map<String,String> names = new HashMap<>();
        for (Map<String,Object> n : nodes) {
            for (String key : Arrays.asList("LEADERS","DIRECTORS","STAFF")) {
                for (String id : ids(n.get(key))) names.put(id, id);
            }
        }
        if (!names.isEmpty()) {
            String marks = String.join(",", Collections.nCopies(names.size(), "?"));
            jdbc.query("select ID,NAME from SYS_USER where ID in ("+marks+")", names.keySet().toArray(),
                    (RowCallbackHandler) rs -> names.put(rs.getString(1), rs.getString(2)));
        }
        Map<String,Map<String,Object>> result = new LinkedHashMap<>();
        for (Map<String,Object> n : nodes) {
            String id = text(n.get("ID"));
            Map<String,Object> office = result.computeIfAbsent(id, k -> row("id", id, "name", n.get("NODE_NAME"),
                    "orgId",text(n.get("ORG_IDENTITY")), "leaders", people(n.get("LEADERS"),names),
                    "directors",people(n.get("DIRECTORS"),names), "staff",new ArrayList<Map<String,String>>()));
            List<Map<String,String>> staff = list(office,"staff");
            for (Map<String,String> person : people(n.get("STAFF"),names)) {
                if (!staff.contains(person)) staff.add(person);
            }
        }
        return new ArrayList<>(result.values());
    }

    static Set<String> ids(Object value) {
        Set<String> result = new LinkedHashSet<>();
        for (String s : text(value).split("[,，;；]")) if (!s.trim().isEmpty()) result.add(s.trim());
        return result;
    }

    private List<Map<String,String>> people(Object raw, Map<String,String> names) {
        List<Map<String,String>> result = new ArrayList<>();
        for (String id : ids(raw)) {
            Map<String,String> person = new LinkedHashMap<>();
            person.put("id",id);
            person.put("name",names.get(id));
            result.add(person);
        }
        return result;
    }

    @SuppressWarnings("unchecked")
    static <T> List<Map<String,T>> list(Map<String,Object> obj, String key) {
        return (List<Map<String,T>>) obj.get(key);
    }

    static Map<String,String> members(Map<String,Object> office, String key) {
        Map<String,String> result = new LinkedHashMap<>();
        List<Map<String,String>> people = list(office,key);
        for (Map<String,String> p : people) result.put(p.get("id"),p.get("name"));
        return result;
    }

    boolean isAdministrator(String user) {
        return jdbc.queryForObject("select count(*) from SYS_USER_ROLE ur join SYS_ROLE r on r.ID=ur.SYS_ROLE_ID " +
                "where ur.SYS_USER_ID=? and nvl(r.VALID_FLAG,'1')='1' and r.ROLE_NAME in ('平台管理员','党委一级管理员')",
                Integer.class,user) > 0;
    }

    // 定时作业始终按整个科室的生效计划生成快照，查看范围只作用于页面和导出。
    public List<Map<String,Object>> activePlans(String officeId, String month, Timestamp cutoff) {
        return plans(officeId, month, true, cutoff);
    }

    List<Map<String,Object>> plans(String officeId, String month, boolean activeOnly, Timestamp cutoff) {
        List<Object> args = new ArrayList<>(Arrays.asList(officeId,month));
        String where = activeOnly ? " and p.PLAN_STATUS='ACTIVE'" : "";
        if (cutoff != null) {
            where += " and p.ACTIVE_AT<?";
            args.add(cutoff);
        }
        Map<String,Map<String,Object>> result = new LinkedHashMap<>();
        jdbc.query("select p.*,m.USER_ID,m.USER_NAME,m.FEEDBACK,m.FEEDBACK_AT from DYN_OM_PLAN p " +
                "left join DYN_OM_MEMBER m on p.ID=m.PLAN_ID where p.OFFICE_ID=? and p.PLAN_MONTH=?" + where +
                " order by p.CREATION_DATE desc,p.ID,m.SORT_NO", args.toArray(), (RowCallbackHandler) rs -> {
            String id = rs.getString("ID");
            Map<String,Object> plan = result.get(id);
            if (plan == null) {
                plan = row("id",id, "officeId",officeId, "month",month, "authorId",rs.getString("CREATED_BY"),
                        "authorName",rs.getString("AUTHOR_NAME"), "directorId",text(rs.getString("DIRECTOR_ID")),
                        "status",rs.getString("PLAN_STATUS"), "points",text(rs.getString("KEY_POINTS")),
                        "milestone",text(rs.getString("MILESTONE")), "content",text(rs.getString("WORK_CONTENT")),
                        "type",text(rs.getString("WORK_TYPE")), "remark",text(rs.getString("REMARK")),
                        "reason",text(rs.getString("RETURN_REASON")), "members",new ArrayList<Map<String,Object>>());
                result.put(id,plan);
            }
            if (rs.getString("USER_ID") != null) {
                Timestamp at = rs.getTimestamp("FEEDBACK_AT");
                boolean submitted = at != null && (cutoff == null || at.before(cutoff));
                list(plan,"members").add(row("id",rs.getString("USER_ID"),"name",rs.getString("USER_NAME"),
                        "feedback",submitted ? text(rs.getString("FEEDBACK")) : ""));
            }
        });
        List<Map<String,Object>> rows = new ArrayList<>(result.values());
        rows.sort(Comparator.comparingInt(p -> TYPES.indexOf(p.get("type"))));
        appendCompletedTasks(rows,officeId,month,cutoff);
        return rows;
    }

    // 3.0 会逐级回写完成。只取实际承办行，按完成月只读并入，生成报送版时仍以原截止点为界。
    private void appendCompletedTasks(List<Map<String,Object>> rows, String officeId, String month, Timestamp cutoff) {
        YearMonth ym = YearMonth.parse(month);
        Timestamp start = Timestamp.valueOf(ym.atDay(1).atStartOfDay());
        Timestamp end = Timestamp.valueOf(ym.plusMonths(1).atDay(1).atStartOfDay());
        if (cutoff != null && cutoff.before(end)) end = cutoff;
        // 人员节点换绑后仍归原承办人，人员树只用于定位科室。
        jdbc.query("select t.ID,t.TITLE,t.CONTENT,t.RECEIVER_ID,t.RECEIVER_NAME,t.COMPLETE_DETAIL " +
                "from DYN_DW_PLAN3_TASK t join DYN_DW_PLAN3_PERSON_TREE n on n.ID=t.PERSON_NODE_ID " +
                "join DYN_DW_PLAN3_PERSON_TREE o on ((t.TASK_LEVEL='STAFF' and n.ROLE_CODE='STAFF' and n.PARENT_ID=o.ID) " +
                "or (t.TASK_LEVEL='OFFICE' and n.ID=o.ID)) " +
                "join DYN_DW_PLAN3_PERSON_TREE d on d.ID=o.PARENT_ID where o.ID=? and " + OFFICE_FILTER +
                " and t.STATUS='COMPLETED' and t.COMPLETE_TIME>=? and t.COMPLETE_TIME<? " +
                "and not exists (select 1 from DYN_DW_PLAN3_TASK c where c.PARENT_ID=t.ID) " +
                "order by t.COMPLETE_TIME desc,t.ID", new Object[]{officeId,start,end}, (RowCallbackHandler) rs -> {
            String user = text(rs.getString("RECEIVER_ID"));
            String name = text(rs.getString("RECEIVER_NAME"));
            String title = text(rs.getString("TITLE")), content = text(rs.getString("CONTENT"));
            String feedback = text(rs.getString("COMPLETE_DETAIL"));
            if (content.isEmpty() || content.equals(title)) content = title;
            else content = title + "\n" + content;
            rows.add(row("id","DW3_" + rs.getString("ID"), "officeId",officeId, "month",month,
                    "authorId",user, "authorName",name, "status","ACTIVE", "type","党委计划3.0", "content",content,
                    "members",Collections.singletonList(row("id",user, "name",name,
                            "feedback",feedback.isEmpty() ? "已完成" : feedback))));
        });
    }
}
