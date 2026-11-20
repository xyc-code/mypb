package avicit.pb.dwworkplan3.service;

import avicit.platform6.api.session.SessionHelper;
import avicit.platform6.api.sysuser.SysUserAPI;
import avicit.platform6.api.sysuser.SysUserDeptPositionAPI;
import avicit.platform6.api.sysuser.dto.SysUser;
import avicit.platform6.commons.utils.ComUtil;
import avicit.platform6.modules.system.sysfileupload.domain.SysFileUpload;
import avicit.platform6.modules.system.sysfileupload.service.SwfUploadService;
import avicit.pb.dwworkplan3.dto.DwWorkPlan3Constants;
import com.alibaba.fastjson.JSON;
import org.apache.commons.lang.StringEscapeUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.DataFormat;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URLEncoder;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class DwWorkPlan3Service {
    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private SysUserAPI sysUserAPI;
    @Autowired
    private SysUserDeptPositionAPI sysUserDeptPositionAPI;
    @Autowired
    private SwfUploadService swfUploadService;
    @Autowired
    private DwWorkPlan3PortalTodoService portalTodoService;

    private static final String TASK_ATTACHMENT_ELEMENT_ID = "dwTaskAttachment";
    private static final String FEEDBACK_ATTACHMENT_ELEMENT_ID = "dwFeedbackAttachment";
    private static final String[] IMPORT_HEADERS = new String[]{"任务标题", "工作目标", "工作内容", "截止日期", "接收科员", "备注"};
    private static final String IMPORT_SHEET_NAME = "任务填写";
    private static final String LEADER_VIEW_ROLE_NAME = "党委一级管理员";
    private static final String PLATFORM_ADMIN_ROLE_NAME = "平台管理员";
    private static final String GLOBAL_VIEW_NODE_ID = "__GLOBAL_VIEW__";

    public Map<String, Object> currentUser(HttpServletRequest request) {
        String userId = loginUser(request);
        List<Map<String, Object>> roles = jdbcTemplate.queryForList(
                "select * from DYN_DW_PLAN3_PERSON_TREE where " + userMatchSql("USER_ID") + " and ENABLED='Y' order by SORT_NO, CREATION_DATE",
                userId);
        boolean personTreeAdmin = isPersonTreeAdmin(userId);
        boolean globalViewer = hasPlatformRole(userId, LEADER_VIEW_ROLE_NAME);
        boolean adminViewer = roles.isEmpty() && personTreeAdmin;
        Map<String, Object> result = success();
        result.put("userId", userId);
        result.put("userName", userName(userId));
        result.put("roles", roles);
        result.put("adminViewer", adminViewer);
        result.put("globalViewer", globalViewer);
        result.put("viewAll", adminViewer || globalViewer);
        result.put("personTreeEditable", personTreeAdmin || hasMaintainablePersonRole(roles));
        return result;
    }

    public List<Map<String, Object>> listPersonTree(HttpServletRequest request) {
        String userId = loginUser(request);
        Map<String, Object> currentNode = currentUserNode(request);
        if (isPersonTreeAdmin(userId)) {
            return listPersonTree();
        }
        if (currentNode == null) {
            return Collections.emptyList();
        }
        if (DwWorkPlan3Constants.ROLE_STAFF.equals(string(currentNode.get("ROLE_CODE")))) {
            return Collections.emptyList();
        }
        if (DwWorkPlan3Constants.ROLE_PARTY.equals(string(currentNode.get("ROLE_CODE")))) {
            return jdbcTemplate.queryForList(
                    "select * from DYN_DW_PLAN3_PERSON_TREE where nvl(ENABLED,'Y')='Y' order by SORT_NO, CREATION_DATE");
        }
        List<String> subtreeIds = subtreeNodeIds(string(currentNode.get("ID")));
        if (subtreeIds.isEmpty()) {
            return Collections.emptyList();
        }
        StringBuilder sql = new StringBuilder("select * from DYN_DW_PLAN3_PERSON_TREE where nvl(ENABLED,'Y')='Y' and ID in (");
        appendPlaceholders(sql, subtreeIds.size());
        sql.append(") order by SORT_NO, CREATION_DATE");
        return jdbcTemplate.queryForList(sql.toString(), subtreeIds.toArray());
    }

    public List<Map<String, Object>> listPersonTree() {
        return jdbcTemplate.queryForList(
                "select * from DYN_DW_PLAN3_PERSON_TREE where nvl(ENABLED,'Y')='Y' order by SORT_NO, CREATION_DATE");
    }

    public Map<String, Object> savePerson(Map<String, String> p, HttpServletRequest request) {
        if (!canMaintainPersonTree(request)) {
            return failure("\u5f53\u524d\u7528\u6237\u65e0\u6743\u7ef4\u62a4\u4eba\u5458\u6811");
        }
        ensurePersonUserColumnLength();
        String id = value(p, "id");
        String userId = normalizePersonList(value(p, "userId"));
        String userName = normalizePersonList(value(p, "userName"));
        String parentId = value(p, "parentId");
        String roleCode = value(p, "roleCode");
        String hierarchyError = validatePersonHierarchy(id, parentId, roleCode);
        if (StringUtils.isNotBlank(hierarchyError)) {
            return failure(hierarchyError);
        }
        if (!allowsMultiPerson(roleCode) && splitPersonList(userId).size() > 1) {
            return failure("\u515a\u59d4\u548c\u79d1\u5458\u8282\u70b9\u53ea\u80fd\u5173\u8054\u4e00\u4e2a\u7528\u6237\uff0c\u90e8\u95e8\u548c\u79d1\u5ba4\u8282\u70b9\u53ef\u4ee5\u5173\u8054\u591a\u4e2a\u7528\u6237");
        }
        if (StringUtils.isBlank(userName) && StringUtils.isNotBlank(userId)) {
            userName = userNamesForIds(userId);
        }
        String duplicateError = validateNoCrossLevelDuplicateUsers(id, roleCode, userId, userName);
        if (StringUtils.isNotBlank(duplicateError)) {
            return failure(duplicateError);
        }
        if (StringUtils.isBlank(id)) {
            id = ComUtil.getId();
            jdbcTemplate.update("insert into DYN_DW_PLAN3_PERSON_TREE(" +
                            "ID,CREATED_BY,CREATION_DATE,LAST_UPDATED_BY,LAST_UPDATE_DATE,LAST_UPDATE_IP,VERSION,ORG_IDENTITY," +
                            "PARENT_ID,NODE_NAME,USER_ID,USER_NAME,ROLE_CODE,SORT_NO,ENABLED,REMARK) " +
                            "values(?,?,sysdate,?,sysdate,?,0,?,?,?,?,?,?,?,?,?)",
                    id, loginUser(request), loginUser(request), request.getRemoteAddr(), orgIdentity(request),
                    emptyToNull(parentId), value(p, "nodeName"), emptyToNull(userId), emptyToNull(userName),
                    roleCode, number(value(p, "sortNo")), defaultValue(value(p, "enabled"), "Y"),
                    emptyToNull(value(p, "remark")));
        } else {
            jdbcTemplate.update("update DYN_DW_PLAN3_PERSON_TREE set LAST_UPDATED_BY=?,LAST_UPDATE_DATE=sysdate,LAST_UPDATE_IP=?," +
                            "PARENT_ID=?,NODE_NAME=?,USER_ID=?,USER_NAME=?,ROLE_CODE=?,SORT_NO=?,ENABLED=?,REMARK=? where ID=?",
                    loginUser(request), request.getRemoteAddr(), emptyToNull(parentId), value(p, "nodeName"),
                    emptyToNull(userId), emptyToNull(userName), roleCode, number(value(p, "sortNo")),
                    defaultValue(value(p, "enabled"), "Y"), emptyToNull(value(p, "remark")), id);
        }
        Map<String, Object> result = success();
        result.put("id", id);
        return result;
    }

    public Map<String, Object> disablePerson(String id, HttpServletRequest request) {
        if (!canMaintainPersonTree(request)) {
            return failure("\u5f53\u524d\u7528\u6237\u65e0\u6743\u7ef4\u62a4\u4eba\u5458\u6811");
        }
        if (StringUtils.isBlank(id)) {
            return failure("\u8bf7\u9009\u62e9\u8981\u5220\u9664\u7684\u8282\u70b9");
        }
        Integer childCount = jdbcTemplate.queryForObject("select count(1) from DYN_DW_PLAN3_PERSON_TREE where PARENT_ID=? and nvl(ENABLED,'Y')='Y'",
                Integer.class, id);
        if (childCount != null && childCount > 0) {
            return failure("\u8be5\u8282\u70b9\u4e0b\u8fd8\u6709\u5b50\u8282\u70b9\uff0c\u8bf7\u5148\u5220\u9664\u5b50\u8282\u70b9");
        }
        Integer taskCount = jdbcTemplate.queryForObject("select count(1) from DYN_DW_PLAN3_TASK where PERSON_NODE_ID=? or DRAFT_DEPT_NODE_ID=?",
                Integer.class, id, id);
        if (taskCount != null && taskCount > 0) {
            return failure("\u8be5\u8282\u70b9\u5df2\u88ab\u4efb\u52a1\u5f15\u7528\uff0c\u4e0d\u80fd\u5220\u9664");
        }
        int deleted = jdbcTemplate.update("delete from DYN_DW_PLAN3_PERSON_TREE where ID=?", id);
        if (deleted == 0) {
            return failure("\u8282\u70b9\u5df2\u5220\u9664\u6216\u4e0d\u5b58\u5728\uff0c\u8bf7\u5237\u65b0\u5217\u8868");
        }
        return success();
    }

    public Map<String, Object> createBatch(String year, String quarter, HttpServletRequest request) {
        Map<String, Object> currentNode = currentUserNode(request);
        if (currentNode == null) {
            return failure("\u5f53\u524d\u7528\u6237\u672a\u5728\u4eba\u5458\u6811\u4e2d\u914d\u7f6e\uff0c\u4e0d\u80fd\u521b\u5efa\u4efb\u52a1\u6279\u6b21");
        }
        if (!canCreateRootTaskRole(string(currentNode.get("ROLE_CODE")))) {
            return failure("\u53ea\u6709\u515a\u59d4\u8ba1\u5212\u4e0b\u53d1\u8005\u3001\u5ba4\u4e3b\u4efb\u548c\u79d1\u5458\u53ef\u4ee5\u521b\u5efa\u4efb\u52a1\u6279\u6b21");
        }
        if (StringUtils.isBlank(year) || StringUtils.isBlank(quarter)) {
            return failure("\u5e74\u5ea6\u548c\u5b63\u5ea6\u4e0d\u80fd\u4e3a\u7a7a");
        }
        List<Map<String, Object>> exists = jdbcTemplate.queryForList(
                "select * from DYN_DW_PLAN3_BATCH where PLAN_YEAR=? and QUARTER=?", number(year), quarter);
        if (!exists.isEmpty()) {
            Map<String, Object> result = success();
            result.put("id", exists.get(0).get("ID"));
            result.put("existing", true);
            return result;
        }
        String id = ComUtil.getId();
        String name = year + "/" + quarter.replaceAll("[^0-9]", "") + "\u5b63\u5ea6";
        jdbcTemplate.update("insert into DYN_DW_PLAN3_BATCH(" +
                        "ID,CREATED_BY,CREATION_DATE,LAST_UPDATED_BY,LAST_UPDATE_DATE,LAST_UPDATE_IP,VERSION,ORG_IDENTITY," +
                        "PLAN_YEAR,QUARTER,BATCH_NAME,STATUS,REMARK) values(?,?,sysdate,?,sysdate,?,0,?,?,?,?,?,?)",
                id, loginUser(request), loginUser(request), request.getRemoteAddr(), orgIdentity(request),
                number(year), quarter, name, "ACTIVE", null);
        Map<String, Object> result = success();
        result.put("id", id);
        return result;
    }

    public List<Map<String, Object>> listBatches(HttpServletRequest request) {
        String userId = loginUser(request);
        Map<String, Object> currentNode = currentUserNode(request);
        boolean leaderViewer = currentNode == null && hasPlatformRole(userId, LEADER_VIEW_ROLE_NAME);
        StringBuilder countScope = new StringBuilder();
        List<Object> countArgs = new ArrayList<Object>();
        appendVisibleTaskScope(countScope, "t", currentNode, countArgs, leaderViewer);
        StringBuilder existsScope = new StringBuilder();
        List<Object> existsArgs = new ArrayList<Object>();
        appendVisibleTaskScope(existsScope, "t", currentNode, existsArgs, leaderViewer);
        String sql = "select b.*,(select count(1) from DYN_DW_PLAN3_TASK t where t.BATCH_ID=b.ID" + countScope +
                ") TASK_COUNT from DYN_DW_PLAN3_BATCH b where exists(select 1 from DYN_DW_PLAN3_TASK t where t.BATCH_ID=b.ID" + existsScope +
                ") order by b.PLAN_YEAR desc, b.QUARTER desc, b.CREATION_DATE desc";
        List<Object> args = new ArrayList<Object>();
        args.addAll(countArgs);
        args.addAll(existsArgs);
        return jdbcTemplate.queryForList(sql, args.toArray());
    }

    public Map<String, Object> deleteBatch(String id, HttpServletRequest request) {
        Map<String, Object> currentNode = currentUserNode(request);
        if (currentNode == null || !canCreateRootTaskRole(string(currentNode.get("ROLE_CODE")))) {
            return failure("\u53ea\u6709\u515a\u59d4\u8ba1\u5212\u4e0b\u53d1\u8005\u3001\u5ba4\u4e3b\u4efb\u548c\u79d1\u5458\u53ef\u4ee5\u5220\u9664\u81ea\u5df1\u7684\u6279\u6b21");
        }
        if (StringUtils.isBlank(id)) {
            return failure("\u8bf7\u9009\u62e9\u6279\u6b21");
        }
        List<Map<String, Object>> batchRows = jdbcTemplate.queryForList("select CREATED_BY from DYN_DW_PLAN3_BATCH where ID=?", id);
        if (batchRows.isEmpty()) {
            return failure("\u6279\u6b21\u4e0d\u5b58\u5728");
        }
        if (!loginUser(request).equals(string(batchRows.get(0).get("CREATED_BY")))) {
            return failure("\u53ea\u80fd\u5220\u9664\u81ea\u5df1\u521b\u5efa\u7684\u6279\u6b21");
        }
        List<Map<String, Object>> feedbackIds = jdbcTemplate.queryForList(
                "select f.ID,f.ATTACHMENT_ID from DYN_DW_PLAN3_FEEDBACK f where f.TASK_ID in (select t.ID from DYN_DW_PLAN3_TASK t where t.BATCH_ID=?)",
                id);
        List<Map<String, Object>> taskIds = jdbcTemplate.queryForList(
                "select ID,ATTACHMENT_ID from DYN_DW_PLAN3_TASK where BATCH_ID=?", id);
        closePortalTodos(taskIdsFromRows(taskIds), request, "批次删除");
        jdbcTemplate.update("delete from DYN_DW_PLAN3_FEEDBACK where TASK_ID in (select ID from DYN_DW_PLAN3_TASK where BATCH_ID=?)", id);
        jdbcTemplate.update("delete from DYN_DW_PLAN3_TASK where BATCH_ID=?", id);
        for (Map<String, Object> row : feedbackIds) {
            deleteAttachment(string(row.get("ATTACHMENT_ID")));
        }
        for (Map<String, Object> row : taskIds) {
            deleteAttachment(string(row.get("ATTACHMENT_ID")));
        }
        jdbcTemplate.update("delete from DYN_DW_PLAN3_BATCH where ID=?", id);
        return success();
    }

    public Map<String, Object> saveRootTask(Map<String, String> p, HttpServletRequest request) {
        String userId = loginUser(request);
        Map<String, Object> currentNode = currentUserNode(request);
        if (currentNode == null) {
            return failure("\u5f53\u524d\u7528\u6237\u672a\u5728\u4eba\u5458\u6811\u4e2d\u914d\u7f6e\uff0c\u4e0d\u80fd\u65b0\u5efa\u4efb\u52a1");
        }
        String roleCode = string(currentNode.get("ROLE_CODE"));
        if (!canCreateRootTaskRole(roleCode)) {
            return failure("\u5f53\u524d\u4eba\u5458\u6811\u89d2\u8272\u4e0d\u80fd\u65b0\u5efa\u4efb\u52a1");
        }
        String taskLevel = taskLevelForRole(roleCode);
        if (StringUtils.isBlank(taskLevel)) {
            return failure("\u5f53\u524d\u4eba\u5458\u6811\u89d2\u8272\u4e0d\u80fd\u65b0\u5efa\u4efb\u52a1");
        }
        boolean selfTask = isSelfRootTask(roleCode, p);
        boolean saveAsDraft = "Y".equalsIgnoreCase(value(p, "saveAsDraft"));
        String id = value(p, "id");
        String attachmentId = emptyToNull(value(p, "attachmentId"));
        Map<String, String> draftDept = selfTask ? emptyDraftReceiver() : draftDeptParams(p, request, currentNode);
        String nodeUserName = userNameFromPersonNode(currentNode, userId);
        String status = saveAsDraft ? DwWorkPlan3Constants.STATUS_DRAFT
                : (selfTask ? DwWorkPlan3Constants.STATUS_DOING : DwWorkPlan3Constants.STATUS_DRAFT);
        if (StringUtils.isBlank(id)) {
            id = ComUtil.getId();
            jdbcTemplate.update("insert into DYN_DW_PLAN3_TASK(" +
                            "ID,CREATED_BY,CREATION_DATE,LAST_UPDATED_BY,LAST_UPDATE_DATE,LAST_UPDATE_IP,VERSION,ORG_IDENTITY," +
                            "BATCH_ID,PARENT_ID,ROOT_ID,TASK_LEVEL,TITLE,CONTENT,TARGET_DESC,PLAN_DEADLINE,STATUS," +
                            "SENDER_ID,SENDER_NAME,RECEIVER_ID,RECEIVER_NAME,PERSON_NODE_ID,DRAFT_DEPT_NODE_ID,DRAFT_DEPT_USER_ID,DRAFT_DEPT_NAME,ATTACHMENT_ID,DISPATCH_TIME) " +
                            "values(?,?,sysdate,?,sysdate,?,0,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,sysdate)",
                    id, loginUser(request), loginUser(request), request.getRemoteAddr(), orgIdentity(request),
                    value(p, "batchId"), null, id, taskLevel, value(p, "title"),
                    emptyToNull(value(p, "content")), emptyToNull(value(p, "targetDesc")), date(value(p, "planDeadline")),
                    status, userId, nodeUserName, userId, nodeUserName, string(currentNode.get("ID")),
                    draftDept.get("nodeId"), draftDept.get("userId"), draftDept.get("name"), attachmentId);
        } else {
            int updated = jdbcTemplate.update("update DYN_DW_PLAN3_TASK set LAST_UPDATED_BY=?,LAST_UPDATE_DATE=sysdate,LAST_UPDATE_IP=?," +
                            "BATCH_ID=nvl(?,BATCH_ID),TITLE=?,CONTENT=?,TARGET_DESC=?,PLAN_DEADLINE=?,STATUS=?,DRAFT_DEPT_NODE_ID=?,DRAFT_DEPT_USER_ID=?,DRAFT_DEPT_NAME=?,ATTACHMENT_ID=? " +
                            "where ID=? and PARENT_ID is null and TASK_LEVEL=? and STATUS=? and RECEIVER_ID=? and (PERSON_NODE_ID=? or (PERSON_NODE_ID is null and TASK_LEVEL=?))",
                    userId, request.getRemoteAddr(), value(p, "batchId"), value(p, "title"), emptyToNull(value(p, "content")),
                    emptyToNull(value(p, "targetDesc")), date(value(p, "planDeadline")), status, draftDept.get("nodeId"), draftDept.get("userId"), draftDept.get("name"), attachmentId,
                    id, taskLevel, DwWorkPlan3Constants.STATUS_DRAFT, userId, string(currentNode.get("ID")), taskLevel);
            if (updated == 0) {
                return failure("任务已变更或当前身份不能编辑，请刷新后重试");
            }
        }
        bindAttachment(attachmentId, id, "ROOT_TASK", request);
        if (selfTask) {
            syncPortalTodo(id, request);
        }
        Map<String, Object> result = success();
        result.put("id", id);
        return result;
    }

    @Transactional("transactionManagerMybatis")
    public Map<String, Object> directDispatchRoot(Map<String, String> p, HttpServletRequest request) {
        Map<String, Object> currentNode = currentUserNode(request);
        if (currentNode == null) {
            return failure("\u5f53\u524d\u7528\u6237\u672a\u5728\u4eba\u5458\u6811\u4e2d\u914d\u7f6e\uff0c\u4e0d\u80fd\u4e0b\u53d1\u4efb\u52a1");
        }
        String roleCode = string(currentNode.get("ROLE_CODE"));
        if (!DwWorkPlan3Constants.ROLE_PARTY.equals(roleCode)
                && !DwWorkPlan3Constants.ROLE_OFFICE.equals(roleCode)) {
            return failure("\u53ea\u6709\u515a\u59d4\u8ba1\u5212\u4e0b\u53d1\u8005\u548c\u5ba4\u4e3b\u4efb\u53ef\u4ee5\u76f4\u63a5\u53d1\u9001\u4efb\u52a1");
        }
        boolean selfTask = isSelfRootTask(roleCode, p);
        if (!selfTask && (StringUtils.isBlank(defaultValue(value(p, "draftDeptNodeId"), value(p, "personNodeId")))
                || StringUtils.isBlank(defaultValue(value(p, "draftDeptUserId"), value(p, "receiverId"))))) {
            return failure("\u8bf7\u9009\u62e9\u63a5\u6536\u5bf9\u8c61");
        }
        Map<String, Object> saved = saveRootTask(p, request);
        if (!"success".equals(saved.get("flag"))) {
            return saved;
        }
        if (selfTask) {
            return saved;
        }
        p.put("parentId", string(saved.get("id")));
        return dispatchChild(p, request);
    }

    @Transactional("transactionManagerMybatis")
    public Map<String, Object> batchDirectDispatch(String ids, HttpServletRequest request) {
        Map<String, Object> currentNode = currentUserNode(request);
        if (currentNode == null || !DwWorkPlan3Constants.ROLE_OFFICE.equals(string(currentNode.get("ROLE_CODE")))) {
            return failure("\u53ea\u6709\u5ba4\u4e3b\u4efb\u53ef\u4ee5\u6279\u91cf\u4e0b\u53d1\u4efb\u52a1");
        }
        List<String> idList = splitPersonList(ids);
        if (idList.isEmpty()) {
            return failure("\u8bf7\u9009\u62e9\u8981\u4e0b\u53d1\u7684\u8349\u7a3f\u4efb\u52a1");
        }
        List<Map<String, Object>> tasks = new ArrayList<Map<String, Object>>();
        List<String> errors = new ArrayList<String>();
        for (String id : idList) {
            List<Map<String, Object>> rows = jdbcTemplate.queryForList("select * from DYN_DW_PLAN3_TASK where ID=?", id);
            if (rows.isEmpty()) {
                errors.add("\u4efb\u52a1" + id + "\u4e0d\u5b58\u5728");
                continue;
            }
            Map<String, Object> task = rows.get(0);
            String error = validateBatchDispatchTask(task, request);
            if (StringUtils.isNotBlank(error)) {
                errors.add("\u3010" + defaultValue(string(task.get("TITLE")), id) + "\u3011" + error);
                continue;
            }
            tasks.add(task);
        }
        if (!errors.isEmpty()) {
            Map<String, Object> result = failure("\u90e8\u5206\u4efb\u52a1\u4e0d\u80fd\u6279\u91cf\u4e0b\u53d1\uff1a" + limitedErrorText(errors));
            result.put("errors", errors);
            return result;
        }
        List<String> childIds = new ArrayList<String>();
        for (Map<String, Object> task : tasks) {
            Map<String, String> p = new HashMap<String, String>();
            p.put("parentId", string(task.get("ID")));
            p.put("personNodeId", string(task.get("DRAFT_DEPT_NODE_ID")));
            p.put("receiverId", string(task.get("DRAFT_DEPT_USER_ID")));
            Map<String, Object> dispatched = dispatchChild(p, request);
            if (!"success".equals(dispatched.get("flag"))) {
                throw new IllegalArgumentException("\u3010" + string(task.get("TITLE")) + "\u3011" + string(dispatched.get("errorMsg")));
            }
            childIds.add(string(dispatched.get("id")));
        }
        Map<String, Object> result = success();
        result.put("count", Integer.valueOf(childIds.size()));
        result.put("ids", childIds);
        return result;
    }

    @Transactional("transactionManagerMybatis")
    public Map<String, Object> dispatchChild(Map<String, String> p, HttpServletRequest request) {
        String userId = loginUser(request);
        Map<String, Object> currentNode = currentUserNode(request);
        if (currentNode == null) {
            return failure("\u8bf7\u5148\u5207\u6362\u5230\u4efb\u52a1\u5bf9\u5e94\u7684\u4eba\u5458\u6811\u8eab\u4efd");
        }
        String roleCode = string(currentNode.get("ROLE_CODE"));
        if (!DwWorkPlan3Constants.ROLE_PARTY.equals(roleCode)
                && !DwWorkPlan3Constants.ROLE_DEPT.equals(roleCode)
                && !DwWorkPlan3Constants.ROLE_OFFICE.equals(roleCode)) {
            return failure("\u53ea\u6709\u515a\u59d4\u8ba1\u5212\u4e0b\u53d1\u8005\u3001\u90e8\u957f\u548c\u5ba4\u4e3b\u4efb\u53ef\u4ee5\u53d1\u9001\u4efb\u52a1");
        }
        String parentId = value(p, "parentId");
        Map<String, Object> parent = queryOne("select * from DYN_DW_PLAN3_TASK where ID=? for update", parentId);
        if (!userId.equals(string(parent.get("RECEIVER_ID")))) {
            return failure("\u53ea\u6709\u4efb\u52a1\u63a5\u6536\u4eba\u53ef\u4ee5\u7ee7\u7eed\u4e0b\u53d1\u8be5\u4efb\u52a1");
        }
        if (!taskMatchesCurrentNode(parent, currentNode)) {
            return failure("\u8bf7\u5207\u6362\u5230\u8be5\u4efb\u52a1\u5bf9\u5e94\u7684\u4eba\u5458\u6811\u8eab\u4efd\u540e\u518d\u64cd\u4f5c");
        }
        String parentLevel = string(parent.get("TASK_LEVEL"));
        String parentStatus = string(parent.get("STATUS"));
        boolean draftRootDispatch = StringUtils.isBlank(string(parent.get("PARENT_ID"))) && DwWorkPlan3Constants.STATUS_DRAFT.equals(parentStatus);
        if (!draftRootDispatch && !DwWorkPlan3Constants.STATUS_DOING.equals(parentStatus) && !DwWorkPlan3Constants.STATUS_RETURNED.equals(parentStatus)) {
            return failure("\u8bf7\u5148\u63a5\u6536\u4efb\u52a1\uff0c\u518d\u4e0b\u53d1");
        }
        Integer childCount = jdbcTemplate.queryForObject("select count(1) from DYN_DW_PLAN3_TASK where PARENT_ID=?", Integer.class, parentId);
        if (childCount != null && childCount > 0) {
            return failure("\u8be5\u4efb\u52a1\u5df2\u7ecf\u4e0b\u53d1\u8fc7\uff0c\u4e0d\u80fd\u91cd\u590d\u4e0b\u53d1");
        }
        String nextLevel = DwWorkPlan3Constants.nextLevel(parentLevel);
        if (StringUtils.isBlank(nextLevel)) {
            return failure("\u79d1\u5458\u4efb\u52a1\u4e0d\u80fd\u7ee7\u7eed\u4e0b\u53d1\uff0c\u53ea\u80fd\u53cd\u9988");
        }
        String receiverId = value(p, "receiverId");
        String personNodeId = value(p, "personNodeId");
        Map<String, Object> receiverNode = validateDirectChildReceiver(currentNode, personNodeId, receiverId);
        Integer duplicateCount = jdbcTemplate.queryForObject(
                "select count(1) from DYN_DW_PLAN3_TASK where PARENT_ID=? and RECEIVER_ID=?",
                Integer.class, parentId, receiverId);
        if (duplicateCount != null && duplicateCount > 0) {
            return failure("\u540c\u4e00\u4efb\u52a1\u4e0d\u80fd\u91cd\u590d\u4e0b\u53d1\u7ed9\u540c\u4e00\u4e2a\u4eba");
        }
        String expectedRole = DwWorkPlan3Constants.nextRole(string(receiverNode.get("PARENT_ROLE_CODE")));
        if (StringUtils.isNotBlank(expectedRole) && !expectedRole.equals(string(receiverNode.get("ROLE_CODE")))) {
            return failure("\u53ea\u80fd\u4e0b\u53d1\u7ed9\u5f53\u524d\u4eba\u5458\u6811\u8282\u70b9\u7684\u76f4\u5c5e\u4e0b\u4e00\u7ea7");
        }
        String senderName = userNameFromPersonNode(currentNode, userId);
        String receiverName = defaultValue(value(p, "receiverName"), userNameFromPersonNode(receiverNode, receiverId));
        String attachmentId = emptyToNull(value(p, "attachmentId"));
        String id = ComUtil.getId();
        jdbcTemplate.update("insert into DYN_DW_PLAN3_TASK(" +
                        "ID,CREATED_BY,CREATION_DATE,LAST_UPDATED_BY,LAST_UPDATE_DATE,LAST_UPDATE_IP,VERSION,ORG_IDENTITY," +
                        "BATCH_ID,PARENT_ID,ROOT_ID,TASK_LEVEL,TITLE,CONTENT,TARGET_DESC,PLAN_DEADLINE,STATUS," +
                        "SENDER_ID,SENDER_NAME,RECEIVER_ID,RECEIVER_NAME,PERSON_NODE_ID,ATTACHMENT_ID,DISPATCH_TIME) " +
                        "values(?,?,sysdate,?,sysdate,?,0,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,sysdate)",
                id, loginUser(request), loginUser(request), request.getRemoteAddr(), orgIdentity(request),
                parent.get("BATCH_ID"), parentId, parent.get("ROOT_ID"), nextLevel,
                defaultValue(value(p, "title"), string(parent.get("TITLE"))),
                emptyToNull(defaultValue(value(p, "content"), string(parent.get("CONTENT")))),
                emptyToNull(defaultValue(value(p, "targetDesc"), string(parent.get("TARGET_DESC")))),
                date(defaultValue(value(p, "planDeadline"), dateString(parent.get("PLAN_DEADLINE")))),
                DwWorkPlan3Constants.STATUS_TODO, loginUser(request), senderName, receiverId,
                receiverName, personNodeId, attachmentId);
        bindAttachment(attachmentId, id, "DISPATCH_TASK", request);
        jdbcTemplate.update("update DYN_DW_PLAN3_TASK set STATUS=?,LAST_UPDATED_BY=?,LAST_UPDATE_DATE=sysdate where ID=?",
                DwWorkPlan3Constants.STATUS_WAIT_CHILD, loginUser(request), parentId);
        sendMessage(receiverId, "\u5de5\u4f5c\u8ba1\u5212\u65b0\u4efb\u52a1",
                "\u60a8\u6536\u5230\u65b0\u7684\u5de5\u4f5c\u8ba1\u5212\u4efb\u52a1\uff1a" + defaultValue(value(p, "title"), string(parent.get("TITLE"))));
        syncPortalTodo(parentId, request);
        syncPortalTodo(id, request);
        Map<String, Object> result = success();
        result.put("id", id);
        return result;
    }

    public Map<String, Object> takeBackTask(String id, HttpServletRequest request) {
        if (StringUtils.isBlank(id)) {
            return failure("\u8bf7\u9009\u62e9\u8981\u62ff\u56de\u7684\u4efb\u52a1");
        }
        List<Map<String, Object>> taskRows = jdbcTemplate.queryForList("select * from DYN_DW_PLAN3_TASK where ID=?", id);
        if (taskRows.isEmpty()) {
            return failure("\u4efb\u52a1\u5df2\u5220\u9664\u6216\u4e0d\u5b58\u5728\uff0c\u8bf7\u5237\u65b0\u5217\u8868");
        }
        Map<String, Object> task = taskRows.get(0);
        if (!loginUser(request).equals(string(task.get("SENDER_ID")))) {
            return failure("\u53ea\u6709\u4efb\u52a1\u4e0b\u53d1\u4eba\u53ef\u4ee5\u62ff\u56de\u8be5\u4efb\u52a1");
        }
        if (!DwWorkPlan3Constants.STATUS_TODO.equals(string(task.get("STATUS")))) {
            return failure("\u8be5\u4efb\u52a1\u5df2\u88ab\u63a5\u6536\uff0c\u4e0d\u80fd\u62ff\u56de");
        }
        String parentId = string(task.get("PARENT_ID"));
        if (StringUtils.isBlank(parentId)) {
            return failure("\u6839\u4efb\u52a1\u4e0d\u80fd\u62ff\u56de");
        }
        deleteAttachment(string(task.get("ATTACHMENT_ID")));
        jdbcTemplate.update("delete from DYN_DW_PLAN3_TASK where ID=? and SENDER_ID=? and STATUS=?",
                id, loginUser(request), DwWorkPlan3Constants.STATUS_TODO);
        refreshParentStatusAfterChildRemoval(parentId, loginUser(request), request.getRemoteAddr());
        closePortalTodo(id, request, "任务拿回");
        syncPortalTodo(parentId, request);
        Map<String, Object> result = success();
        result.put("parentId", parentId);
        return result;
    }

    public Map<String, Object> completeSelfTask(Map<String, String> p, HttpServletRequest request) {
        String id = value(p, "id");
        if (StringUtils.isBlank(id)) {
            return failure("\u8bf7\u9009\u62e9\u8981\u5b8c\u6210\u7684\u4efb\u52a1");
        }
        Map<String, Object> task = queryOne("select * from DYN_DW_PLAN3_TASK where ID=?", id);
        if (!loginUser(request).equals(string(task.get("RECEIVER_ID")))) {
            return failure("\u53ea\u6709\u4efb\u52a1\u63a5\u6536\u4eba\u53ef\u4ee5\u5b8c\u6210\u8be5\u4efb\u52a1");
        }
        Map<String, Object> currentNode = currentUserNode(request);
        if (!taskMatchesCurrentNode(task, currentNode)) {
            return failure("\u8bf7\u5207\u6362\u5230\u8be5\u4efb\u52a1\u5bf9\u5e94\u7684\u4eba\u5458\u6811\u8eab\u4efd\u540e\u518d\u64cd\u4f5c");
        }
        if (StringUtils.isNotBlank(string(task.get("PARENT_ID"))) || !directCompletableRootLevel(string(task.get("TASK_LEVEL")))) {
            return failure("\u53ea\u6709\u5ba4\u4e3b\u4efb\u6216\u79d1\u5458\u81ea\u5df1\u521b\u5efa\u7684\u4efb\u52a1\u53ef\u4ee5\u76f4\u63a5\u5b8c\u6210");
        }
        Integer childCount = jdbcTemplate.queryForObject("select count(1) from DYN_DW_PLAN3_TASK where PARENT_ID=?", Integer.class, id);
        if (childCount != null && childCount > 0) {
            return failure("\u5df2\u4e0b\u53d1\u7684\u4efb\u52a1\u9700\u8981\u5148\u5904\u7406\u4e0b\u7ea7\u53cd\u9988\uff0c\u518d\u5411\u4e0a\u7ea7\u53cd\u9988");
        }
        Map<String, Object> grassrootCheck = checkRequiredGrassrootCompletion(id);
        if (!"success".equals(grassrootCheck.get("flag"))) {
            return grassrootCheck;
        }
        String status = string(task.get("STATUS"));
        if (!DwWorkPlan3Constants.STATUS_DOING.equals(status) && !DwWorkPlan3Constants.STATUS_RETURNED.equals(status)) {
            return failure("\u5f53\u524d\u72b6\u6001\u4e0d\u80fd\u76f4\u63a5\u5b8c\u6210");
        }
        String completeDetail = emptyToNull(value(p, "content"));
        String attachmentIds = value(p, "attachmentIds");
        String attachmentId = firstAttachmentId(value(p, "attachmentId"), attachmentIds);
        jdbcTemplate.update("update DYN_DW_PLAN3_TASK set STATUS=?,COMPLETE_TIME=sysdate,COMPLETE_DETAIL=?,ATTACHMENT_ID=nvl(?,ATTACHMENT_ID),RETURN_REASON=null,LAST_UPDATED_BY=?,LAST_UPDATE_DATE=sysdate,LAST_UPDATE_IP=? where ID=?",
                DwWorkPlan3Constants.STATUS_COMPLETED, completeDetail, attachmentId, loginUser(request), request.getRemoteAddr(), id);
        bindAttachments(defaultValue(attachmentIds, attachmentId), id, "COMPLETE_TASK", request);
        syncPortalTodo(id, request);
        Map<String, Object> result = success();
        result.put("id", id);
        return result;
    }

    public Map<String, Object> deleteTask(String id, HttpServletRequest request) {
        if (StringUtils.isBlank(id)) {
            return failure("\u8bf7\u9009\u62e9\u8981\u5220\u9664\u7684\u4efb\u52a1");
        }
        List<Map<String, Object>> taskRows = jdbcTemplate.queryForList("select * from DYN_DW_PLAN3_TASK where ID=?", id);
        if (taskRows.isEmpty()) {
            return failure("\u4efb\u52a1\u5df2\u5220\u9664\u6216\u4e0d\u5b58\u5728\uff0c\u8bf7\u5237\u65b0\u5217\u8868");
        }
        Map<String, Object> task = taskRows.get(0);
        String userId = loginUser(request);
        Map<String, Object> currentNode = currentUserNode(request);
        if (currentNode == null) {
            return failure("\u5f53\u524d\u7528\u6237\u672a\u5728\u4eba\u5458\u6811\u4e2d\u914d\u7f6e\uff0c\u4e0d\u80fd\u5220\u9664\u4efb\u52a1");
        }
        String roleCode = string(currentNode.get("ROLE_CODE"));
        if (!DwWorkPlan3Constants.ROLE_PARTY.equals(roleCode)
                && !DwWorkPlan3Constants.ROLE_OFFICE.equals(roleCode)
                && !DwWorkPlan3Constants.ROLE_STAFF.equals(roleCode)) {
            return failure("\u90e8\u957f\u53ea\u80fd\u67e5\u770b\u6216\u786e\u8ba4\uff0c\u4e0d\u80fd\u5220\u9664\u4efb\u52a1");
        }
        if (StringUtils.isNotBlank(string(task.get("PARENT_ID")))) {
            return failure("\u53ea\u80fd\u5220\u9664\u81ea\u5df1\u521b\u5efa\u7684\u6839\u4efb\u52a1");
        }
        if (!userId.equals(string(task.get("RECEIVER_ID"))) || !taskMatchesCurrentNode(task, currentNode)) {
            return failure("\u53ea\u80fd\u5220\u9664\u5f53\u524d\u8eab\u4efd\u4e0b\u81ea\u5df1\u521b\u5efa\u7684\u4efb\u52a1");
        }
        List<String> taskIds = taskSubtreeIds(id);
        if (taskIds.isEmpty()) {
            return failure("\u4efb\u52a1\u5df2\u5220\u9664\u6216\u4e0d\u5b58\u5728\uff0c\u8bf7\u5237\u65b0\u5217\u8868");
        }
        StringBuilder placeholders = new StringBuilder();
        appendPlaceholders(placeholders, taskIds.size());
        List<Map<String, Object>> feedbackRows = jdbcTemplate.queryForList(
                "select ATTACHMENT_ID from DYN_DW_PLAN3_FEEDBACK where TASK_ID in (" + placeholders + ")",
                taskIds.toArray());
        List<Map<String, Object>> taskAttachmentRows = jdbcTemplate.queryForList(
                "select ATTACHMENT_ID from DYN_DW_PLAN3_TASK where ID in (" + placeholders + ")",
                taskIds.toArray());
        jdbcTemplate.update("delete from DYN_DW_PLAN3_FEEDBACK where TASK_ID in (" + placeholders + ")", taskIds.toArray());
        jdbcTemplate.update("delete from DYN_DW_PLAN3_TASK where ID in (" + placeholders + ")", taskIds.toArray());
        closePortalTodos(taskIds, request, "任务删除");
        for (Map<String, Object> row : feedbackRows) {
            deleteAttachment(string(row.get("ATTACHMENT_ID")));
        }
        for (Map<String, Object> row : taskAttachmentRows) {
            deleteAttachment(string(row.get("ATTACHMENT_ID")));
        }
        String parentId = string(task.get("PARENT_ID"));
        if (StringUtils.isNotBlank(parentId)) {
            refreshParentStatusAfterChildRemoval(parentId, userId, request.getRemoteAddr());
            syncPortalTodo(parentId, request);
        }
        return success();
    }

    public Map<String, Object> acceptTask(String id, HttpServletRequest request) {
        if (StringUtils.isBlank(id)) {
            return failure("\u8bf7\u9009\u62e9\u4efb\u52a1");
        }
        int updated = jdbcTemplate.update("update DYN_DW_PLAN3_TASK set STATUS=?,ACCEPT_TIME=sysdate,LAST_UPDATED_BY=?,LAST_UPDATE_DATE=sysdate,LAST_UPDATE_IP=? where ID=? and RECEIVER_ID=? and STATUS=?",
                DwWorkPlan3Constants.STATUS_DOING, loginUser(request), request.getRemoteAddr(), id, loginUser(request),
                DwWorkPlan3Constants.STATUS_TODO);
        if (updated == 0) {
            return failure("\u8be5\u4efb\u52a1\u5df2\u63a5\u6536\u6216\u5f53\u524d\u7528\u6237\u65e0\u6743\u63a5\u6536");
        }
        syncPortalTodo(id, request);
        return success();
    }

    @Transactional("transactionManagerMybatis")
    public Map<String, Object> submitFeedback(Map<String, String> p, HttpServletRequest request) {
        ensureFeedbackTargetColumns();
        String taskId = value(p, "taskId");
        if (StringUtils.isBlank(taskId)) {
            return failure("\u8bf7\u9009\u62e9\u4efb\u52a1");
        }
        Map<String, Object> task = queryOne("select * from DYN_DW_PLAN3_TASK where ID=? for update", taskId);
        if (!loginUser(request).equals(string(task.get("RECEIVER_ID")))) {
            return failure("\u53ea\u6709\u4efb\u52a1\u63a5\u6536\u4eba\u53ef\u4ee5\u63d0\u4ea4\u53cd\u9988");
        }
        String status = string(task.get("STATUS"));
        if (DwWorkPlan3Constants.STATUS_PENDING_CONFIRM.equals(status)) {
            return failure("\u53cd\u9988\u5df2\u63d0\u4ea4\uff0c\u8bf7\u7b49\u5f85\u4e0a\u7ea7\u786e\u8ba4");
        }
        if (DwWorkPlan3Constants.STATUS_COMPLETED.equals(status)) {
            return failure("\u4efb\u52a1\u5df2\u5b8c\u6210\uff0c\u4e0d\u80fd\u91cd\u590d\u63d0\u4ea4\u53cd\u9988");
        }
        if (!DwWorkPlan3Constants.STATUS_DOING.equals(status) && !DwWorkPlan3Constants.STATUS_RETURNED.equals(status)) {
            return failure("请先接收任务，再提交反馈");
        }
        if (!taskMatchesCurrentNode(task, currentUserNode(request))) {
            return failure("请切换到该任务对应的人员树身份后再操作");
        }
        if (!allChildrenCompleted(taskId)) {
            return failure("\u4e0b\u7ea7\u4efb\u52a1\u5c1a\u672a\u5168\u90e8\u5b8c\u6210\uff0c\u6682\u4e0d\u80fd\u53cd\u9988");
        }
        Map<String, Object> grassrootCheck = checkRequiredGrassrootCompletion(taskId);
        if (!"success".equals(grassrootCheck.get("flag"))) {
            return grassrootCheck;
        }
        Map<String, Object> draft = feedbackDraft(taskId);
        String preparedId = usablePreparedId(value(p, "preparedId"));
        String id = draft == null ? defaultValue(preparedId, ComUtil.getId()) : string(draft.get("ID"));
        String feedbackContent = defaultValue(value(p, "content"), string(draft == null ? null : draft.get("FEEDBACK_CONTENT")));
        String feedbackUserName = defaultValue(string(task.get("RECEIVER_NAME")), currentUserNodeDisplayName(request));
        String attachmentIds = value(p, "attachmentIds");
        String attachmentId = firstAttachmentId(value(p, "attachmentId"), attachmentIds);
        Map<String, Object> target;
        try {
            target = resolveFeedbackTarget(task, p);
        } catch (IllegalArgumentException e) {
            return failure(e.getMessage());
        }
        String targetUserId = emptyToNull(string(target.get("USER_ID")));
        String targetUserName = emptyToNull(string(target.get("USER_NAME")));
        String targetPersonNodeId = emptyToNull(string(target.get("PERSON_NODE_ID")));
        if (StringUtils.isBlank(attachmentId) && draft != null) {
            attachmentId = emptyToNull(string(draft.get("ATTACHMENT_ID")));
        }
        if (draft != null) {
            jdbcTemplate.update("update DYN_DW_PLAN3_FEEDBACK set FEEDBACK_USER_ID=?,FEEDBACK_USER_NAME=?,FEEDBACK_CONTENT=?,FEEDBACK_TIME=sysdate,ATTACHMENT_ID=?,CONFIRM_RESULT=?," +
                            "TARGET_USER_ID=?,TARGET_USER_NAME=?,TARGET_PERSON_NODE_ID=?,LAST_UPDATED_BY=?,LAST_UPDATE_DATE=sysdate,LAST_UPDATE_IP=? where ID=?",
                    loginUser(request), feedbackUserName, emptyToNull(feedbackContent), attachmentId,
                    DwWorkPlan3Constants.FEEDBACK_PENDING, targetUserId, targetUserName, targetPersonNodeId,
                    loginUser(request), request.getRemoteAddr(), id);
        } else {
            id = defaultValue(preparedId, ComUtil.getId());
            jdbcTemplate.update("insert into DYN_DW_PLAN3_FEEDBACK(" +
                            "ID,CREATED_BY,CREATION_DATE,LAST_UPDATED_BY,LAST_UPDATE_DATE,LAST_UPDATE_IP,VERSION,ORG_IDENTITY," +
                            "TASK_ID,FEEDBACK_USER_ID,FEEDBACK_USER_NAME,FEEDBACK_CONTENT,FEEDBACK_TIME,ATTACHMENT_ID,TARGET_USER_ID,TARGET_USER_NAME,TARGET_PERSON_NODE_ID,CONFIRM_RESULT) " +
                            "values(?,?,sysdate,?,sysdate,?,0,?,?,?,?,?,sysdate,?,?,?,?,?)",
                    id, loginUser(request), loginUser(request), request.getRemoteAddr(), orgIdentity(request), taskId,
                    loginUser(request), feedbackUserName, emptyToNull(feedbackContent),
                    attachmentId, targetUserId, targetUserName, targetPersonNodeId, DwWorkPlan3Constants.FEEDBACK_PENDING);
        }
        bindAttachments(defaultValue(attachmentIds, attachmentId), id, "FEEDBACK", request);
        jdbcTemplate.update("update DYN_DW_PLAN3_TASK set STATUS=?,LAST_UPDATED_BY=?,LAST_UPDATE_DATE=sysdate,LAST_UPDATE_IP=? where ID=?",
                DwWorkPlan3Constants.STATUS_PENDING_CONFIRM, loginUser(request), request.getRemoteAddr(), taskId);
        notifyParent(taskId, "\u5de5\u4f5c\u8ba1\u5212\u53cd\u9988\u5f85\u786e\u8ba4", "\u4e0b\u7ea7\u5df2\u63d0\u4ea4\u53cd\u9988\uff0c\u8bf7\u53ca\u65f6\u786e\u8ba4\u3002");
        syncPortalTodo(taskId, request);
        Map<String, Object> result = success();
        result.put("id", id);
        return result;
    }

    public Map<String, Object> prepareFeedback(HttpServletRequest request) {
        Map<String, Object> result = success();
        result.put("id", ComUtil.getId());
        return result;
    }

    @Transactional("transactionManagerMybatis")
    public Map<String, Object> takeBackFeedback(String taskId, HttpServletRequest request) {
        Map<String, Object> task = queryOne("select * from DYN_DW_PLAN3_TASK where ID=?", taskId);
        if (!loginUser(request).equals(string(task.get("RECEIVER_ID")))
                || !taskMatchesCurrentNode(task, currentUserNode(request))) {
            return failure("只能拿回当前身份下自己的反馈");
        }
        List<Map<String, Object>> pending = jdbcTemplate.queryForList("select * from DYN_DW_PLAN3_FEEDBACK where TASK_ID=? and CONFIRM_RESULT=? for update",
                taskId, DwWorkPlan3Constants.FEEDBACK_PENDING);
        if (!DwWorkPlan3Constants.STATUS_PENDING_CONFIRM.equals(string(task.get("STATUS")))
                || pending.isEmpty()
                || !DwWorkPlan3Constants.FEEDBACK_PENDING.equals(string(pending.get(0).get("CONFIRM_RESULT")))) {
            return failure("反馈已审核或已拿回，不能拿回编辑");
        }
        Map<String, Object> feedback = pending.get(0);
        jdbcTemplate.update("update DYN_DW_PLAN3_FEEDBACK set CONFIRM_RESULT=?,LAST_UPDATED_BY=?,LAST_UPDATE_DATE=sysdate,LAST_UPDATE_IP=? where ID=?",
                DwWorkPlan3Constants.FEEDBACK_DRAFT, loginUser(request), request.getRemoteAddr(), feedback.get("ID"));
        jdbcTemplate.update("update DYN_DW_PLAN3_TASK set STATUS=?,LAST_UPDATED_BY=?,LAST_UPDATE_DATE=sysdate,LAST_UPDATE_IP=? where ID=?",
                DwWorkPlan3Constants.STATUS_DOING, loginUser(request), request.getRemoteAddr(), taskId);
        syncPortalTodo(taskId, request);
        return success();
    }

    public Map<String, Object> listFeedbackTargets(String taskId, HttpServletRequest request) {
        ensureFeedbackTargetColumns();
        if (StringUtils.isBlank(taskId)) {
            return failure("\u8bf7\u9009\u62e9\u4efb\u52a1");
        }
        Map<String, Object> task = queryOne("select * from DYN_DW_PLAN3_TASK where ID=?", taskId);
        Map<String, Object> result = success();
        result.put("required", "N");
        result.put("rows", Collections.emptyList());
        if (!departmentConfirmationRequired(task)) {
            return result;
        }
        if (!loginUser(request).equals(string(task.get("RECEIVER_ID"))) || !taskMatchesCurrentNode(task, currentUserNode(request))) {
            return failure("\u8bf7\u5207\u6362\u5230\u8be5\u4efb\u52a1\u5bf9\u5e94\u7684\u4eba\u5458\u6811\u8eab\u4efd\u540e\u518d\u64cd\u4f5c");
        }
        List<Map<String, Object>> targets = departmentConfirmTargets(task);
        result.put("required", "Y");
        result.put("rows", targets);
        if (targets.size() == 1) {
            result.put("defaultUserId", string(targets.get(0).get("USER_ID")));
        }
        return result;
    }

    @Transactional("transactionManagerMybatis")
    public Map<String, Object> confirmFeedback(String feedbackId, HttpServletRequest request) {
        return confirmFeedback(feedbackId, null, request);
    }

    @Transactional("transactionManagerMybatis")
    public Map<String, Object> confirmFeedback(String feedbackId, String content, HttpServletRequest request) {
        Map<String, Object> feedback = queryOne("select f.*,t.SENDER_ID,t.PARENT_ID,t.TITLE,t.TASK_LEVEL,t.PERSON_NODE_ID from DYN_DW_PLAN3_FEEDBACK f join DYN_DW_PLAN3_TASK t on f.TASK_ID=t.ID where f.ID=? for update", feedbackId);
        if (!canConfirmFeedback(feedback, request)) {
            return failure("\u53ea\u6709\u4efb\u52a1\u4e0b\u53d1\u4eba\u53ef\u4ee5\u786e\u8ba4\u53cd\u9988");
        }
        if (!DwWorkPlan3Constants.FEEDBACK_PENDING.equals(string(feedback.get("CONFIRM_RESULT")))) {
            return failure("\u8be5\u53cd\u9988\u5df2\u7ecf\u5904\u7406\uff0c\u4e0d\u80fd\u91cd\u590d\u786e\u8ba4");
        }
        String reviewedContent;
        try {
            reviewedContent = reviewedFeedbackContent(feedback, content, request);
        } catch (IllegalArgumentException e) {
            return failure(e.getMessage());
        }
        confirmFeedbackRecord(feedback, reviewedContent, request);
        return success();
    }

    @Transactional("transactionManagerMybatis")
    public Map<String, Object> confirmAndForwardFeedback(String feedbackId, String content, String targetUserId,
                                                         HttpServletRequest request) {
        Map<String, Object> feedback = queryOne("select f.*,t.SENDER_ID,t.PARENT_ID,t.TITLE,t.TASK_LEVEL,t.PERSON_NODE_ID from DYN_DW_PLAN3_FEEDBACK f join DYN_DW_PLAN3_TASK t on f.TASK_ID=t.ID where f.ID=? for update", feedbackId);
        if (!DwWorkPlan3Constants.FEEDBACK_PENDING.equals(string(feedback.get("CONFIRM_RESULT")))) {
            return failure("\u8be5\u53cd\u9988\u5df2\u7ecf\u5904\u7406\uff0c\u4e0d\u80fd\u91cd\u590d\u786e\u8ba4");
        }
        if (!canEditStaffFeedback(feedback, request)) {
            return failure("\u53ea\u6709\u76f4\u5c5e\u5ba4\u4e3b\u4efb\u53ef\u4ee5\u4fee\u6539\u79d1\u5458\u53cd\u9988\u5e76\u5411\u4e0a\u7ea7\u53cd\u9988");
        }
        String parentTaskId = string(feedback.get("PARENT_ID"));
        Map<String, Object> parentTask = queryOne("select * from DYN_DW_PLAN3_TASK where ID=?", parentTaskId);
        Map<String, Object> currentNode = currentUserNode(request);
        if (!isDepartmentConfirmationTask(parentTask)
                || !loginUser(request).equals(string(parentTask.get("RECEIVER_ID")))
                || !taskMatchesCurrentNode(parentTask, currentNode)) {
            return failure("\u53ea\u6709\u5ba4\u4e3b\u4efb\u81ea\u5df1\u521b\u5efa\u7684\u6839\u4efb\u52a1\u53ef\u4ee5\u5728\u901a\u8fc7\u540e\u76f4\u63a5\u5411\u90e8\u95e8\u53cd\u9988");
        }
        Integer otherOpenChildren = jdbcTemplate.queryForObject(
                "select count(1) from DYN_DW_PLAN3_TASK where PARENT_ID=? and ID<>? and STATUS<>?",
                Integer.class, parentTaskId, feedback.get("TASK_ID"), DwWorkPlan3Constants.STATUS_COMPLETED);
        if (otherOpenChildren != null && otherOpenChildren > 0) {
            return failure("\u8fd8\u6709\u5176\u4ed6\u4e0b\u7ea7\u4efb\u52a1\u672a\u5b8c\u6210\uff0c\u6682\u4e0d\u80fd\u5411\u4e0a\u7ea7\u53cd\u9988");
        }
        String reviewedContent;
        try {
            reviewedContent = reviewedFeedbackContent(feedback, content, request);
            Map<String, String> targetParams = new HashMap<String, String>();
            targetParams.put("targetUserId", targetUserId);
            resolveFeedbackTarget(parentTask, targetParams);
        } catch (IllegalArgumentException e) {
            return failure(e.getMessage());
        }
        confirmFeedbackRecord(feedback, reviewedContent, request);
        Map<String, String> forwardParams = new HashMap<String, String>();
        forwardParams.put("taskId", parentTaskId);
        forwardParams.put("content", reviewedContent);
        forwardParams.put("targetUserId", targetUserId);
        Map<String, Object> forwarded = submitFeedback(forwardParams, request);
        if (!"success".equals(forwarded.get("flag"))) {
            throw new IllegalArgumentException(string(forwarded.get("errorMsg")));
        }
        Map<String, Object> result = success();
        result.put("forwarded", "Y");
        result.put("parentTaskId", parentTaskId);
        result.put("childFeedbackId", feedbackId);
        result.put("feedbackId", forwarded.get("id"));
        return result;
    }

    private void confirmFeedbackRecord(Map<String, Object> feedback, String reviewedContent, HttpServletRequest request) {
        String feedbackId = string(feedback.get("ID"));
        String taskId = string(feedback.get("TASK_ID"));
        String confirmUserName = currentUserNodeDisplayName(request);
        jdbcTemplate.update("update DYN_DW_PLAN3_FEEDBACK set FEEDBACK_CONTENT=?,CONFIRM_RESULT=?,CONFIRM_USER_ID=?,CONFIRM_USER_NAME=?,CONFIRM_TIME=sysdate," +
                        "LAST_UPDATED_BY=?,LAST_UPDATE_DATE=sysdate,LAST_UPDATE_IP=? where ID=?",
                emptyToNull(reviewedContent), DwWorkPlan3Constants.FEEDBACK_CONFIRMED, loginUser(request), confirmUserName, loginUser(request),
                request.getRemoteAddr(), feedbackId);
        jdbcTemplate.update("update DYN_DW_PLAN3_TASK set STATUS=?,COMPLETE_TIME=sysdate,COMPLETE_DETAIL=?,RETURN_REASON=null,LAST_UPDATED_BY=?,LAST_UPDATE_DATE=sysdate,LAST_UPDATE_IP=? where ID=?",
                DwWorkPlan3Constants.STATUS_COMPLETED, emptyToNull(reviewedContent), loginUser(request), request.getRemoteAddr(), taskId);
        syncParentAfterChildDone(taskId, emptyToNull(reviewedContent), string(feedback.get("ATTACHMENT_ID")), request);
        syncPortalTodo(taskId, request);
        syncPortalTodo(string(feedback.get("PARENT_ID")), request);
    }

    @Transactional("transactionManagerMybatis")
    public Map<String, Object> returnFeedback(String feedbackId, String reason, HttpServletRequest request) {
        Map<String, Object> feedback = queryOne("select f.*,t.SENDER_ID,t.PARENT_ID,t.TITLE,t.TASK_LEVEL,t.PERSON_NODE_ID from DYN_DW_PLAN3_FEEDBACK f join DYN_DW_PLAN3_TASK t on f.TASK_ID=t.ID where f.ID=? for update", feedbackId);
        String taskId = string(feedback.get("TASK_ID"));
        if (!canConfirmFeedback(feedback, request)) {
            return failure("\u53ea\u6709\u4efb\u52a1\u4e0b\u53d1\u4eba\u53ef\u4ee5\u9000\u56de\u53cd\u9988");
        }
        if (!DwWorkPlan3Constants.FEEDBACK_PENDING.equals(string(feedback.get("CONFIRM_RESULT")))) {
            return failure("\u8be5\u53cd\u9988\u5df2\u7ecf\u5904\u7406\uff0c\u4e0d\u80fd\u91cd\u590d\u9000\u56de");
        }
        if (StringUtils.isBlank(reason)) {
            return failure("\u8bf7\u586b\u5199\u4e0d\u901a\u8fc7\u539f\u56e0");
        }
        String confirmUserName = currentUserNodeDisplayName(request);
        jdbcTemplate.update("update DYN_DW_PLAN3_FEEDBACK set CONFIRM_RESULT=?,RETURN_REASON=?,CONFIRM_USER_ID=?,CONFIRM_USER_NAME=?,CONFIRM_TIME=sysdate," +
                        "LAST_UPDATED_BY=?,LAST_UPDATE_DATE=sysdate,LAST_UPDATE_IP=? where ID=?",
                DwWorkPlan3Constants.FEEDBACK_RETURNED, emptyToNull(reason), loginUser(request), confirmUserName,
                loginUser(request), request.getRemoteAddr(), feedbackId);
        jdbcTemplate.update("update DYN_DW_PLAN3_TASK set STATUS=?,RETURN_REASON=?,LAST_UPDATED_BY=?,LAST_UPDATE_DATE=sysdate,LAST_UPDATE_IP=? where ID=?",
                DwWorkPlan3Constants.STATUS_RETURNED, emptyToNull(reason), loginUser(request), request.getRemoteAddr(), taskId);
        syncParentAfterChildReturned(taskId, request);
        sendMessage(string(feedback.get("FEEDBACK_USER_ID")), "\u5de5\u4f5c\u8ba1\u5212\u53cd\u9988\u672a\u901a\u8fc7",
                defaultValue(reason, "\u53cd\u9988\u672a\u901a\u8fc7\uff0c\u8bf7\u4fee\u6539\u540e\u91cd\u65b0\u63d0\u4ea4\u3002"));
        syncPortalTodo(taskId, request);
        syncPortalTodo(string(feedback.get("PARENT_ID")), request);
        return success();
    }

    public List<Map<String, Object>> listTasks(HttpServletRequest request, String batchId, String status) {
        return listTasks(request, batchId, null, null, status);
    }

    public List<Map<String, Object>> listTasks(HttpServletRequest request, String batchId, String year, String quarter, String status) {
        ensureFeedbackTargetColumns();
        String userId = loginUser(request);
        StringBuilder sql = new StringBuilder("select t.*," +
                "(select f.ID from DYN_DW_PLAN3_FEEDBACK f where f.TASK_ID=t.ID and f.CONFIRM_RESULT=? and rownum=1) FEEDBACK_DRAFT_ID," +
                "(select dbms_lob.substr(f.FEEDBACK_CONTENT,4000,1) from DYN_DW_PLAN3_FEEDBACK f where f.TASK_ID=t.ID and f.CONFIRM_RESULT=? and rownum=1) FEEDBACK_DRAFT_CONTENT," +
                "(select f.ATTACHMENT_ID from DYN_DW_PLAN3_FEEDBACK f where f.TASK_ID=t.ID and f.CONFIRM_RESULT=? and rownum=1) FEEDBACK_DRAFT_ATTACHMENT_ID," +
                "(select p.ID from DYN_DW_PLAN3_TASK p where p.ID=t.PARENT_ID) PARENT_TASK_ID," +
                "(select p.ATTACHMENT_ID from DYN_DW_PLAN3_TASK p where p.ID=t.PARENT_ID) PARENT_ATTACHMENT_ID," +
                "case when exists(select 1 from DYN_DW_PLAN3_TASK p where p.ID=t.PARENT_ID and p.ATTACHMENT_ID is not null) then 'Y' else 'N' end HAS_PARENT_ATTACHMENT," +
                "(select count(1) from DYN_DW_PLAN3_TASK c where c.PARENT_ID=t.ID) CHILD_COUNT," +
                "(select count(1) from DYN_DW_PLAN3_TASK c where c.PARENT_ID=t.ID and c.STATUS<>?) CHILD_OPEN_COUNT," +
                "case when t.PLAN_DEADLINE<trunc(sysdate) and t.STATUS<>? then 'Y' else 'N' end OVERDUE," +
                "case when t.RECEIVER_ID=? and t.STATUS in (?,?,?) then 'Y' " +
                "when t.SENDER_ID=? and t.STATUS=? then 'Y' " +
                "when t.PARENT_ID is null and t.TASK_LEVEL=? and t.STATUS=? and (" +
                "exists(select 1 from DYN_DW_PLAN3_FEEDBACK f where f.TASK_ID=t.ID and f.CONFIRM_RESULT=? and f.TARGET_USER_ID is not null and f.TARGET_USER_ID=?) " +
                "or (not exists(select 1 from DYN_DW_PLAN3_FEEDBACK f where f.TASK_ID=t.ID and f.CONFIRM_RESULT=? and f.TARGET_USER_ID is not null) " +
                "and exists(select 1 from DYN_DW_PLAN3_PERSON_TREE office_node join DYN_DW_PLAN3_PERSON_TREE dept_node on office_node.PARENT_ID=dept_node.ID where office_node.ID=t.PERSON_NODE_ID and " + userMatchSql("dept_node.USER_ID") + "))) then 'Y' " +
                "else 'N' end NOTICE_FLAG " +
                "from DYN_DW_PLAN3_TASK t where 1=1");
        List<Object> args = new ArrayList<Object>();
        args.add(DwWorkPlan3Constants.FEEDBACK_DRAFT);
        args.add(DwWorkPlan3Constants.FEEDBACK_DRAFT);
        args.add(DwWorkPlan3Constants.FEEDBACK_DRAFT);
        args.add(DwWorkPlan3Constants.STATUS_COMPLETED);
        args.add(DwWorkPlan3Constants.STATUS_COMPLETED);
        args.add(userId);
        args.add(DwWorkPlan3Constants.STATUS_TODO);
        args.add(DwWorkPlan3Constants.STATUS_DOING);
        args.add(DwWorkPlan3Constants.STATUS_RETURNED);
        args.add(userId);
        args.add(DwWorkPlan3Constants.STATUS_PENDING_CONFIRM);
        args.add(DwWorkPlan3Constants.LEVEL_OFFICE);
        args.add(DwWorkPlan3Constants.STATUS_PENDING_CONFIRM);
        args.add(DwWorkPlan3Constants.FEEDBACK_PENDING);
        args.add(userId);
        args.add(DwWorkPlan3Constants.FEEDBACK_PENDING);
        args.add(userId);
        if (StringUtils.isNotBlank(batchId)) {
            sql.append(" and t.BATCH_ID=?");
            args.add(batchId);
        } else if (StringUtils.isNotBlank(year) && StringUtils.isNotBlank(quarter)) {
            sql.append(" and t.BATCH_ID in (select b.ID from DYN_DW_PLAN3_BATCH b where b.PLAN_YEAR=? and b.QUARTER=?)");
            args.add(number(year));
            args.add(quarter);
        }
        if (StringUtils.isNotBlank(status)) {
            sql.append(" and t.STATUS=?");
            args.add(status);
        }
        Map<String, Object> currentNode = currentUserNode(request);
        boolean leaderViewer = currentNode == null && hasPlatformRole(userId, LEADER_VIEW_ROLE_NAME);
        String roleCode = currentNode == null ? "" : string(currentNode.get("ROLE_CODE"));
        if (leaderViewer || DwWorkPlan3Constants.ROLE_PARTY.equals(roleCode)
                || DwWorkPlan3Constants.ROLE_DEPT.equals(roleCode)) {
            sql.append(" and t.TASK_LEVEL<>?");
            args.add(DwWorkPlan3Constants.LEVEL_STAFF);
        }
        if (currentNode == null && !leaderViewer) {
            sql.append(" and 1=0");
        } else if (currentNode != null && !DwWorkPlan3Constants.ROLE_PARTY.equals(string(currentNode.get("ROLE_CODE")))) {
            List<String> subtreeIds = subtreeNodeIds(string(currentNode.get("ID")));
            if (subtreeIds.isEmpty()) {
                return Collections.emptyList();
            }
            sql.append(" and t.PERSON_NODE_ID in (");
            appendPlaceholders(sql, subtreeIds.size());
            sql.append(")");
            args.addAll(subtreeIds);
        }
        sql.append(" order by nvl((select r.CREATION_DATE from DYN_DW_PLAN3_TASK r where r.ID=t.ROOT_ID),t.CREATION_DATE) desc," +
                " t.ROOT_ID," +
                " case t.TASK_LEVEL when ? then 1 when ? then 2 when ? then 3 when ? then 4 else 9 end," +
                " t.CREATION_DATE desc");
        args.add(DwWorkPlan3Constants.LEVEL_PARTY);
        args.add(DwWorkPlan3Constants.LEVEL_DEPT);
        args.add(DwWorkPlan3Constants.LEVEL_OFFICE);
        args.add(DwWorkPlan3Constants.LEVEL_STAFF);
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(sql.toString(), args.toArray());
        enrichTaskAttachmentInfo(rows);
        enrichGrassrootProgress(rows);
        return rows;
    }

    public List<Map<String, Object>> listFeedback(String taskId, HttpServletRequest request) {
        ensureFeedbackTargetColumns();
        if (StringUtils.isBlank(taskId)) {
            return Collections.emptyList();
        }
        List<String> taskIds = taskSubtreeIds(taskId);
        if (taskIds.isEmpty()) {
            return Collections.emptyList();
        }
        StringBuilder placeholders = new StringBuilder();
        appendPlaceholders(placeholders, taskIds.size());
        List<Object> args = new ArrayList<Object>();
        args.add(DwWorkPlan3Constants.LEVEL_OFFICE);
        args.add(loginUser(request));
        args.add(loginUser(request));
        args.add(DwWorkPlan3Constants.LEVEL_OFFICE);
        args.add(loginUser(request));
        args.add(DwWorkPlan3Constants.LEVEL_STAFF);
        args.add(loginUser(request));
        args.addAll(taskIds);
        args.add(DwWorkPlan3Constants.FEEDBACK_DRAFT);
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "select f.*,t.TITLE TASK_TITLE,t.TASK_LEVEL TASK_LEVEL,t.PARENT_ID TASK_PARENT_ID,t.SENDER_ID TASK_SENDER_ID,t.SENDER_NAME TASK_SENDER_NAME,t.RECEIVER_ID TASK_RECEIVER_ID,t.COMPLETE_TIME TASK_COMPLETE_TIME," +
                        "case when (t.PARENT_ID is null and t.TASK_LEVEL=? and ((f.TARGET_USER_ID is not null and f.TARGET_USER_ID=?) or (f.TARGET_USER_ID is null and exists(select 1 from DYN_DW_PLAN3_PERSON_TREE office_node join DYN_DW_PLAN3_PERSON_TREE dept_node on office_node.PARENT_ID=dept_node.ID where office_node.ID=t.PERSON_NODE_ID and " + userMatchSql("dept_node.USER_ID") + ")))) or (not (t.PARENT_ID is null and t.TASK_LEVEL=?) and t.SENDER_ID=?) then 'Y' else 'N' end CAN_CONFIRM," +
                        "case when t.TASK_LEVEL=? and t.SENDER_ID=? then 'Y' else 'N' end CAN_EDIT," +
                        "case when t.TASK_LEVEL='STAFF' and exists(select 1 from DYN_DW_PLAN3_TASK parent_task where parent_task.ID=t.PARENT_ID and parent_task.PARENT_ID is null and parent_task.TASK_LEVEL='OFFICE') then 'Y' else 'N' end CAN_FORWARD " +
                        "from DYN_DW_PLAN3_FEEDBACK f join DYN_DW_PLAN3_TASK t on f.TASK_ID=t.ID " +
                        "where f.TASK_ID in (" + placeholders + ") and nvl(f.CONFIRM_RESULT,'PENDING')<>? " +
                        "order by nvl(f.FEEDBACK_TIME,f.CREATION_DATE), f.CREATION_DATE, f.ID",
                args.toArray());
        enrichFeedbackAttachmentInfo(rows);
        return rows;
    }

    public Map<String, Object> uploadAttachment(MultipartFile file, String businessType, HttpServletRequest request) throws IOException {
        if (file == null || file.isEmpty()) {
            return failure("\u8bf7\u9009\u62e9\u9644\u4ef6");
        }
        String id = ComUtil.getId();
        jdbcTemplate.update("insert into DYN_DW_PLAN3_ATTACHMENT(" +
                        "ID,CREATED_BY,CREATION_DATE,LAST_UPDATED_BY,LAST_UPDATE_DATE,LAST_UPDATE_IP,VERSION,ORG_IDENTITY," +
                        "BUSINESS_ID,BUSINESS_TYPE,FILE_NAME,CONTENT_TYPE,FILE_SIZE,FILE_CONTENT) " +
                        "values(?,?,sysdate,?,sysdate,?,0,?,?,?,?,?,?,?)",
                id, loginUser(request), loginUser(request), request.getRemoteAddr(), orgIdentity(request),
                null, emptyToNull(businessType), file.getOriginalFilename(), file.getContentType(),
                file.getSize(), file.getBytes());
        Map<String, Object> result = success();
        result.put("id", id);
        result.put("fileName", file.getOriginalFilename());
        result.put("fileSize", file.getSize());
        return result;
    }

    public Map<String, Object> getAttachment(String id) {
        return queryOne("select * from DYN_DW_PLAN3_ATTACHMENT where ID=?", id);
    }

    public Map<String, Object> listAttachmentLinks(String businessId, String elementId, String legacyAttachmentId) {
        Map<String, Object> result = success();
        List<Map<String, Object>> rows = new ArrayList<Map<String, Object>>();
        String legacyId = emptyToNull(legacyAttachmentId);
        if (StringUtils.isNotBlank(legacyId)) {
            List<Map<String, Object>> legacyRows = jdbcTemplate.queryForList("select ID,FILE_NAME,FILE_SIZE,CONTENT_TYPE from DYN_DW_PLAN3_ATTACHMENT where ID=?", legacyId);
            if (!legacyRows.isEmpty()) {
                Map<String, Object> legacy = legacyRows.get(0);
                addDwAttachmentItem(rows, legacy);
            }
        }
        if (StringUtils.isNotBlank(businessId)) {
            List<Map<String, Object>> directRows = jdbcTemplate.queryForList(
                    "select ID,FILE_NAME,FILE_SIZE,CONTENT_TYPE from DYN_DW_PLAN3_ATTACHMENT where BUSINESS_ID=? order by CREATION_DATE,ID",
                    businessId);
            for (Map<String, Object> direct : directRows) {
                addDwAttachmentItem(rows, direct);
            }
        }
        if (StringUtils.isNotBlank(businessId) && swfUploadService != null) {
            try {
                List<SysFileUpload> files = StringUtils.isBlank(elementId)
                        ? swfUploadService.getFileListByFormId(businessId)
                        : swfUploadService.getFileListByFormId(businessId, elementId);
                for (SysFileUpload file : files) {
                    Map<String, Object> item = new HashMap<String, Object>();
                    item.put("id", file.getId());
                    item.put("name", file.getFILE_NAME());
                    item.put("size", Long.valueOf(file.getFILE_SIZE()));
                    item.put("source", "PLATFORM");
                    item.put("url", "webuploader/download?fileId=" + url(file.getId()) + "&allowEncry=false");
                    rows.add(item);
                }
            } catch (Exception ignored) {
            }
        }
        result.put("rows", rows);
        return result;
    }

    private void addDwAttachmentItem(List<Map<String, Object>> rows, Map<String, Object> attachment) {
        String id = string(attachment.get("ID"));
        if (StringUtils.isBlank(id) || hasAttachmentItem(rows, id, "DW3")) {
            return;
        }
        Map<String, Object> item = new HashMap<String, Object>();
        item.put("id", id);
        item.put("name", string(attachment.get("FILE_NAME")));
        item.put("size", attachment.get("FILE_SIZE"));
        item.put("source", "DW3");
        item.put("url", "platform/avicit/pb/dwworkplan3/dwWorkPlan3Controller/api/attachment/download?id=" + url(id));
        rows.add(item);
    }

    private boolean hasAttachmentItem(List<Map<String, Object>> rows, String id, String source) {
        for (Map<String, Object> row : rows) {
            if (id.equals(string(row.get("id"))) && source.equals(string(row.get("source")))) {
                return true;
            }
        }
        return false;
    }

    public List<Map<String, Object>> listReceivers(HttpServletRequest request) {
        Map<String, Object> node = currentUserNode(request);
        if (node == null) {
            return Collections.emptyList();
        }
        String roleCode = string(node.get("ROLE_CODE"));
        if (!DwWorkPlan3Constants.ROLE_PARTY.equals(roleCode)
                && !DwWorkPlan3Constants.ROLE_DEPT.equals(roleCode)
                && !DwWorkPlan3Constants.ROLE_OFFICE.equals(roleCode)) {
            return Collections.emptyList();
        }
        String nextRole = DwWorkPlan3Constants.nextRole(roleCode);
        if (StringUtils.isBlank(nextRole)) {
            return Collections.emptyList();
        }
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "select * from DYN_DW_PLAN3_PERSON_TREE where PARENT_ID=? and ROLE_CODE=? and ENABLED='Y' order by SORT_NO, CREATION_DATE",
                node.get("ID"), nextRole);
        if (DwWorkPlan3Constants.ROLE_OFFICE.equals(roleCode)) {
            Map<String, Object> self = new HashMap<String, Object>(node);
            self.put("SELF_RECEIVER", "Y");
            rows.add(0, self);
        }
        return rows;
    }

    public List<Map<String, Object>> listGrassrootBusinessTree(HttpServletRequest request) {
        if (!tableExists("DYN_ZBJHYWS")) {
            return Collections.emptyList();
        }
        return jdbcTemplate.queryForList(
                "select ID,YWMC,YWLX,YWBH,BD_ID,BDBH,ST_ID,ST_BM,SFCZBD,WCLX,PARENT_ID,TREE_LEVEL,TREE_LEAF,TREE_SORT,TREE_SORTS " +
                        "from DYN_ZBJHYWS where length(trim(YWMC))>0 order by TREE_SORTS,TREE_SORT,YWMC");
    }

    public List<Map<String, Object>> listGrassrootPartyOrgTree(HttpServletRequest request) {
        List<Map<String, Object>> rows = new ArrayList<Map<String, Object>>();
        if (tableExists("PARTY_ORGANIZATION")) {
            rows.addAll(jdbcTemplate.queryForList(
                    "select ID,PARTY_NAME,PARENT_ID,TREE_LEVEL,TREE_SORT,TREE_SORTS,'d' ORG_TYPE,'党组织' ORG_TYPE_NAME from PARTY_ORGANIZATION " +
                            "where length(trim(PARTY_NAME))>0 and trim(PARTY_NAME)<>ID and nvl(PARTY_NAME,' ') not like '%党小组%' and ID<>'-1' " +
                            "order by TREE_SORTS,TREE_SORT,PARTY_NAME"));
        }
        if (tableExists("DYN_TRADE_UNION_ORGANIZA")) {
            rows.addAll(jdbcTemplate.queryForList(
                    "select ID,LEAGUE_NAME PARTY_NAME,PARENT_ID,TREE_LEVEL,TREE_SORT,TREE_SORTS,'g' ORG_TYPE,'工会组织' ORG_TYPE_NAME " +
                            "from DYN_TRADE_UNION_ORGANIZA where length(trim(LEAGUE_NAME))>0 and trim(LEAGUE_NAME)<>ID and ID<>'-1' " +
                            "order by TREE_SORTS,TREE_SORT,LEAGUE_NAME"));
        }
        if (tableExists("LEAGUE_ORGANIZATION")) {
            rows.addAll(jdbcTemplate.queryForList(
                    "select ID,LEAGUE_NAME PARTY_NAME,PARENT_ID,TREE_LEVEL,TREE_SORT,TREE_SORTS,'t' ORG_TYPE,'团组织' ORG_TYPE_NAME " +
                            "from LEAGUE_ORGANIZATION where length(trim(LEAGUE_NAME))>0 and trim(LEAGUE_NAME)<>ID and ID<>'-1' " +
                            "order by TREE_SORTS,TREE_SORT,LEAGUE_NAME"));
        }
        return visibleGrassrootOrganizations(rows);
    }

    public Map<String, Object> listGrassrootDispatch(String taskId, HttpServletRequest request) {
        ensureGrassrootDispatchTable();
        Map<String, Object> taskCheck = requireGrassrootTaskView(taskId, request);
        if (!"success".equals(taskCheck.get("flag"))) {
            return taskCheck;
        }
        List<Map<String, Object>> rows = grassrootDispatchRows(taskId);
        Map<String, Object> result = success();
        result.put("rows", rows);
        result.put("summary", grassrootProgressSummary(rows));
        return result;
    }

    @Transactional
    public Map<String, Object> saveGrassrootDispatch(Map<String, String> p, HttpServletRequest request) {
        ensureGrassrootDispatchTable();
        String taskId = value(p, "taskId");
        Map<String, Object> taskCheck = requireGrassrootTask(taskId, request);
        if (!"success".equals(taskCheck.get("flag"))) {
            return taskCheck;
        }
        if (!tableExists("DYN_ZBJHYWS")) {
            return failure("业务树表 DYN_ZBJHYWS 不存在，无法保存基层分发清单");
        }
        String businessTreeId = value(p, "businessTreeId");
        if (StringUtils.isBlank(businessTreeId)) {
            return failure("请选择业务");
        }
        Map<String, Object> business = queryOne(
                "select ID,YWMC,YWLX,YWBH,BD_ID,BDBH,ST_ID,ST_BM,SFCZBD,WCLX from DYN_ZBJHYWS where ID=? and length(trim(YWMC))>0",
                businessTreeId);
        if (business.isEmpty()) {
            return failure("所选业务不存在或名称为空");
        }
        String[] targetOrgTypes = new String[]{"d", "g", "t"};
        String[] targetParamNames = new String[]{"partyOrgIds", "tradeUnionOrgIds", "leagueOrgIds"};
        List<List<String>> targetOrgIdGroups = new ArrayList<List<String>>();
        int targetCount = 0;
        for (String targetParamName : targetParamNames) {
            List<String> targetOrgIds = splitPersonList(value(p, targetParamName));
            targetOrgIdGroups.add(targetOrgIds);
            targetCount += targetOrgIds.size();
        }
        if (targetCount == 0) {
            return failure("请至少选择一个基层党组织、基层工会或基层团委");
        }
        Date deadline = date(defaultValue(value(p, "deadline"), dateString(((Map<String, Object>) taskCheck.get("task")).get("PLAN_DEADLINE"))));
        if (deadline == null) {
            return failure("请填写完成期限");
        }
        List<String> errors = new ArrayList<String>();
        int count = 0;
        for (int groupIndex = 0; groupIndex < targetOrgTypes.length; groupIndex++) {
            String targetOrgType = targetOrgTypes[groupIndex];
            for (String partyOrgId : targetOrgIdGroups.get(groupIndex)) {
                List<Map<String, Object>> partyOrgRows = findGrassrootOrg(partyOrgId, targetOrgType);
                if (partyOrgRows.isEmpty()) {
                    errors.add(grassrootOrgTypeName(targetOrgType) + "不存在：" + partyOrgId);
                    continue;
                }
                Map<String, Object> partyOrg = partyOrgRows.get(0);
                List<Map<String, Object>> existing = jdbcTemplate.queryForList(
                        "select ID,STATUS from DYN_DW_PLAN3_GRASSROOT_DISPATCH where TASK_ID=? and BUSINESS_TREE_ID=? " +
                                "and nvl(TARGET_ORG_TYPE,'d')=? and PARTY_ORG_ID=?",
                        taskId, businessTreeId, targetOrgType, partyOrgId);
                if (!existing.isEmpty() && DwWorkPlan3Constants.GRASSROOT_DISPATCHED.equals(string(existing.get(0).get("STATUS")))) {
                    errors.add("【" + string(partyOrg.get("PARTY_NAME")) + "】已分发，不能重复保存");
                    continue;
                }
                if (existing.isEmpty()) {
                    insertGrassrootDispatch(taskId, business, targetOrgType, partyOrg, deadline, p, request);
                } else {
                    updateGrassrootDispatch(string(existing.get(0).get("ID")), business, targetOrgType, partyOrg, deadline, p, request);
                }
                count++;
            }
        }
        Map<String, Object> result = count > 0 ? success() : failure(limitedErrorText(errors));
        result.put("count", Integer.valueOf(count));
        result.put("errors", errors);
        return result;
    }

    @Transactional
    public Map<String, Object> deleteGrassrootDispatch(String id, HttpServletRequest request) {
        ensureGrassrootDispatchTable();
        if (StringUtils.isBlank(id)) {
            return failure("请选择要删除的基层分发记录");
        }
        Map<String, Object> row = queryOne("select * from DYN_DW_PLAN3_GRASSROOT_DISPATCH where ID=?", id);
        Map<String, Object> taskCheck = requireGrassrootTask(string(row.get("TASK_ID")), request);
        if (!"success".equals(taskCheck.get("flag"))) {
            return taskCheck;
        }
        if (DwWorkPlan3Constants.GRASSROOT_DISPATCHED.equals(string(row.get("STATUS")))) {
            return failure("已分发到基层的记录不能删除");
        }
        jdbcTemplate.update("delete from DYN_DW_PLAN3_GRASSROOT_DISPATCH where ID=?", id);
        return success();
    }

    @Transactional
    public Map<String, Object> dispatchGrassroot(String taskId, String ids, HttpServletRequest request) {
        ensureGrassrootDispatchTable();
        Map<String, Object> taskCheck = requireGrassrootTask(taskId, request);
        if (!"success".equals(taskCheck.get("flag"))) {
            return taskCheck;
        }
        if (!tableExists("DYN_ZBRWB")) {
            return failure("基层接收任务表 DYN_ZBRWB 不存在，无法分发");
        }
        Map<String, Object> task = (Map<String, Object>) taskCheck.get("task");
        List<Object> args = new ArrayList<Object>();
        StringBuilder sql = new StringBuilder("select * from DYN_DW_PLAN3_GRASSROOT_DISPATCH where TASK_ID=? and nvl(STATUS,?)<>?");
        args.add(taskId);
        args.add(DwWorkPlan3Constants.GRASSROOT_DRAFT);
        args.add(DwWorkPlan3Constants.GRASSROOT_DISPATCHED);
        List<String> idList = splitPersonList(ids);
        if (!idList.isEmpty()) {
            sql.append(" and ID in (");
            appendPlaceholders(sql, idList.size());
            sql.append(")");
            args.addAll(idList);
        }
        sql.append(" order by CREATION_DATE,ID");
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(sql.toString(), args.toArray());
        if (rows.isEmpty()) {
            return failure("没有可分发的基层任务");
        }
        Map<String, Object> currentNode = currentUserNode(request);
        List<String> errors = new ArrayList<String>();
        int count = 0;
        for (Map<String, Object> row : rows) {
            try {
                String grassrootTaskId = insertGrassrootReceiveTask(task, row, currentNode, request);
                jdbcTemplate.update("update DYN_DW_PLAN3_GRASSROOT_DISPATCH set STATUS=?,GRASSROOT_TASK_ID=?,DISPATCH_TIME=sysdate,ERROR_MSG=null," +
                                "LAST_UPDATED_BY=?,LAST_UPDATE_DATE=sysdate,LAST_UPDATE_IP=? where ID=?",
                        DwWorkPlan3Constants.GRASSROOT_DISPATCHED, grassrootTaskId, loginUser(request), request.getRemoteAddr(), row.get("ID"));
                count++;
            } catch (Exception ex) {
                String message = defaultValue(ex.getMessage(), "分发失败");
                errors.add("【" + string(row.get("BUSINESS_NAME")) + " - " + string(row.get("PARTY_ORG_NAME")) + "】" + message);
                jdbcTemplate.update("update DYN_DW_PLAN3_GRASSROOT_DISPATCH set STATUS=?,ERROR_MSG=?,LAST_UPDATED_BY=?,LAST_UPDATE_DATE=sysdate,LAST_UPDATE_IP=? where ID=?",
                        DwWorkPlan3Constants.GRASSROOT_FAILED, limitedText(message, 900), loginUser(request), request.getRemoteAddr(), row.get("ID"));
            }
        }
        Map<String, Object> result = count > 0 ? success() : failure(limitedErrorText(errors));
        result.put("count", Integer.valueOf(count));
        result.put("errors", errors);
        return result;
    }

    private Map<String, Object> requireGrassrootTask(String taskId, HttpServletRequest request) {
        Map<String, Object> result = requireGrassrootTaskView(taskId, request);
        if (!"success".equals(result.get("flag"))) {
            return result;
        }
        Map<String, Object> task = (Map<String, Object>) result.get("task");
        String taskStatus = string(task.get("STATUS"));
        if (!DwWorkPlan3Constants.STATUS_DOING.equals(taskStatus) &&
                !DwWorkPlan3Constants.STATUS_RETURNED.equals(taskStatus)) {
            return failure("只有进行中或已退回的任务可以分发到基层组织");
        }
        return result;
    }

    private Map<String, Object> requireGrassrootTaskView(String taskId, HttpServletRequest request) {
        if (StringUtils.isBlank(taskId)) {
            return failure("请选择要分发到基层的科员任务");
        }
        Map<String, Object> task = queryOne("select * from DYN_DW_PLAN3_TASK where ID=?", taskId);
        if (!DwWorkPlan3Constants.LEVEL_STAFF.equals(string(task.get("TASK_LEVEL")))) {
            return failure("只有科员任务可以分发到基层党组织");
        }
        if (!loginUser(request).equals(string(task.get("RECEIVER_ID")))) {
            return failure("只有任务接收科员可以分发到基层党组织");
        }
        if (!taskMatchesCurrentNode(task, currentUserNode(request))) {
            return failure("请切换到该任务对应的科员身份后再操作");
        }
        Map<String, Object> result = success();
        result.put("task", task);
        return result;
    }

    private List<Map<String, Object>> grassrootDispatchRows(String taskId) {
        String taskStatusSql = tableExists("DYN_ZBRWB")
                ? "(select z.RWZT from DYN_ZBRWB z where z.ID=d.GRASSROOT_TASK_ID)"
                : "null";
        return jdbcTemplate.queryForList(
                "select d.*," + taskStatusSql + " GRASSROOT_TASK_STATUS " +
                        "from DYN_DW_PLAN3_GRASSROOT_DISPATCH d where d.TASK_ID=? order by d.CREATION_DATE,d.ID",
                taskId);
    }

    private Map<String, Object> grassrootProgressSummary(List<Map<String, Object>> rows) {
        int totalCount = rows.size();
        int draftCount = 0;
        int failedCount = 0;
        int dispatchedCount = 0;
        int completedCount = 0;
        int requiredTotalCount = 0;
        int requiredCompletedCount = 0;
        for (Map<String, Object> row : rows) {
            String status = string(row.get("STATUS"));
            boolean dispatched = DwWorkPlan3Constants.GRASSROOT_DISPATCHED.equals(status);
            boolean completed = dispatched && "已完成".equals(string(row.get("GRASSROOT_TASK_STATUS")));
            boolean required = "必须完成".equals(string(row.get("COMPLETE_TYPE")));
            if (DwWorkPlan3Constants.GRASSROOT_FAILED.equals(status)) {
                failedCount++;
            } else if (!dispatched) {
                draftCount++;
            }
            if (dispatched) {
                dispatchedCount++;
            }
            if (completed) {
                completedCount++;
            }
            if (required) {
                requiredTotalCount++;
                if (completed) {
                    requiredCompletedCount++;
                }
            }
        }
        Map<String, Object> summary = new HashMap<String, Object>();
        summary.put("totalCount", Integer.valueOf(totalCount));
        summary.put("draftCount", Integer.valueOf(draftCount));
        summary.put("failedCount", Integer.valueOf(failedCount));
        summary.put("dispatchedCount", Integer.valueOf(dispatchedCount));
        summary.put("completedCount", Integer.valueOf(completedCount));
        summary.put("requiredTotalCount", Integer.valueOf(requiredTotalCount));
        summary.put("requiredCompletedCount", Integer.valueOf(requiredCompletedCount));
        summary.put("completionRate", Integer.valueOf(totalCount == 0 ? 0 : completedCount * 100 / totalCount));
        return summary;
    }

    private void enrichGrassrootProgress(List<Map<String, Object>> tasks) {
        for (Map<String, Object> task : tasks) {
            applyGrassrootProgress(task, Collections.<String, Object>emptyMap());
        }
        if (tasks.isEmpty() || !tableExists("DYN_DW_PLAN3_GRASSROOT_DISPATCH")) {
            return;
        }
        List<String> taskIds = new ArrayList<String>();
        for (Map<String, Object> task : tasks) {
            taskIds.add(string(task.get("ID")));
        }
        StringBuilder sql = new StringBuilder("select d.TASK_ID,d.STATUS,d.COMPLETE_TYPE,d.GRASSROOT_TASK_ID,");
        sql.append(tableExists("DYN_ZBRWB") ? "(select z.RWZT from DYN_ZBRWB z where z.ID=d.GRASSROOT_TASK_ID)" : "null");
        sql.append(" GRASSROOT_TASK_STATUS from DYN_DW_PLAN3_GRASSROOT_DISPATCH d where d.TASK_ID in (");
        appendPlaceholders(sql, taskIds.size());
        sql.append(")");
        List<Map<String, Object>> dispatchRows = jdbcTemplate.queryForList(sql.toString(), taskIds.toArray());
        Map<String, List<Map<String, Object>>> rowsByTask = new HashMap<String, List<Map<String, Object>>>();
        for (Map<String, Object> row : dispatchRows) {
            String taskId = string(row.get("TASK_ID"));
            List<Map<String, Object>> taskRows = rowsByTask.get(taskId);
            if (taskRows == null) {
                taskRows = new ArrayList<Map<String, Object>>();
                rowsByTask.put(taskId, taskRows);
            }
            taskRows.add(row);
        }
        for (Map<String, Object> task : tasks) {
            List<Map<String, Object>> taskRows = rowsByTask.get(string(task.get("ID")));
            applyGrassrootProgress(task, taskRows == null
                    ? Collections.<String, Object>emptyMap()
                    : grassrootProgressSummary(taskRows));
        }
    }

    private void applyGrassrootProgress(Map<String, Object> task, Map<String, Object> summary) {
        task.put("GRASSROOT_TOTAL_COUNT", integerValue(summary.get("totalCount")));
        task.put("GRASSROOT_COMPLETED_COUNT", integerValue(summary.get("completedCount")));
        task.put("GRASSROOT_REQUIRED_TOTAL_COUNT", integerValue(summary.get("requiredTotalCount")));
        task.put("GRASSROOT_REQUIRED_COMPLETED_COUNT", integerValue(summary.get("requiredCompletedCount")));
        task.put("GRASSROOT_DRAFT_COUNT", integerValue(summary.get("draftCount")));
        task.put("GRASSROOT_FAILED_COUNT", integerValue(summary.get("failedCount")));
    }

    private int integerValue(Object value) {
        if (value instanceof Number) {
            return ((Number) value).intValue();
        }
        try {
            return Integer.parseInt(string(value));
        } catch (Exception ignored) {
            return 0;
        }
    }

    private Map<String, Object> checkRequiredGrassrootCompletion(String taskId) {
        if (!tableExists("DYN_DW_PLAN3_GRASSROOT_DISPATCH")) {
            return success();
        }
        List<Map<String, Object>> rows = grassrootDispatchRows(taskId);
        List<String> unfinished = new ArrayList<String>();
        for (Map<String, Object> row : rows) {
            if (!"必须完成".equals(string(row.get("COMPLETE_TYPE")))) {
                continue;
            }
            boolean completed = DwWorkPlan3Constants.GRASSROOT_DISPATCHED.equals(string(row.get("STATUS"))) &&
                    "已完成".equals(string(row.get("GRASSROOT_TASK_STATUS")));
            if (!completed) {
                unfinished.add(defaultValue(string(row.get("PARTY_ORG_NAME")), "未命名组织"));
            }
        }
        if (unfinished.isEmpty()) {
            return success();
        }
        StringBuilder names = new StringBuilder();
        for (int i = 0; i < unfinished.size() && i < 3; i++) {
            if (i > 0) {
                names.append("、");
            }
            names.append(unfinished.get(i));
        }
        if (unfinished.size() > 3) {
            names.append("等");
        }
        return failure("还有" + unfinished.size() + "项必须完成的基层任务未完成：" + names.toString());
    }

    private void insertGrassrootDispatch(String taskId, Map<String, Object> business, String targetOrgType, Map<String, Object> partyOrg,
                                         Date deadline, Map<String, String> p, HttpServletRequest request) {
        jdbcTemplate.update("insert into DYN_DW_PLAN3_GRASSROOT_DISPATCH(" +
                        "ID,CREATED_BY,CREATION_DATE,LAST_UPDATED_BY,LAST_UPDATE_DATE,LAST_UPDATE_IP,VERSION,ORG_IDENTITY," +
                        "TASK_ID,BUSINESS_TREE_ID,BUSINESS_NAME,BUSINESS_TYPE,BUSINESS_CODE,FORM_ID,FORM_CODE,VIEW_ID,VIEW_CODE,HAS_FORM,COMPLETE_TYPE," +
                        "TARGET_ORG_TYPE,PARTY_ORG_ID,PARTY_ORG_NAME,PLAN_YEAR,PLAN_MONTH,PLAN_QUARTER,DEADLINE,REMARK,STATUS) " +
                        "values(?,?,sysdate,?,sysdate,?,0,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
                ComUtil.getId(), loginUser(request), loginUser(request), request.getRemoteAddr(), orgIdentity(request),
                taskId, business.get("ID"), business.get("YWMC"), business.get("YWLX"), business.get("YWBH"),
                business.get("BD_ID"), business.get("BDBH"), business.get("ST_ID"), business.get("ST_BM"),
                business.get("SFCZBD"), business.get("WCLX"), targetOrgType, partyOrg.get("ID"), partyOrg.get("PARTY_NAME"),
                emptyToNull(value(p, "year")), emptyToNull(value(p, "month")), emptyToNull(value(p, "quarter")),
                deadline, emptyToNull(value(p, "remark")), DwWorkPlan3Constants.GRASSROOT_DRAFT);
    }

    private void updateGrassrootDispatch(String id, Map<String, Object> business, String targetOrgType, Map<String, Object> partyOrg,
                                         Date deadline, Map<String, String> p, HttpServletRequest request) {
        jdbcTemplate.update("update DYN_DW_PLAN3_GRASSROOT_DISPATCH set BUSINESS_NAME=?,BUSINESS_TYPE=?,BUSINESS_CODE=?,FORM_ID=?,FORM_CODE=?," +
                        "VIEW_ID=?,VIEW_CODE=?,HAS_FORM=?,COMPLETE_TYPE=?,TARGET_ORG_TYPE=?,PARTY_ORG_NAME=?,PLAN_YEAR=?,PLAN_MONTH=?,PLAN_QUARTER=?,DEADLINE=?,REMARK=?," +
                        "STATUS=?,ERROR_MSG=null,LAST_UPDATED_BY=?,LAST_UPDATE_DATE=sysdate,LAST_UPDATE_IP=? where ID=?",
                business.get("YWMC"), business.get("YWLX"), business.get("YWBH"), business.get("BD_ID"), business.get("BDBH"),
                business.get("ST_ID"), business.get("ST_BM"), business.get("SFCZBD"), business.get("WCLX"), targetOrgType, partyOrg.get("PARTY_NAME"),
                emptyToNull(value(p, "year")), emptyToNull(value(p, "month")), emptyToNull(value(p, "quarter")),
                deadline, emptyToNull(value(p, "remark")), DwWorkPlan3Constants.GRASSROOT_DRAFT,
                loginUser(request), request.getRemoteAddr(), id);
    }

    private String insertGrassrootReceiveTask(Map<String, Object> task, Map<String, Object> dispatch,
                                              Map<String, Object> currentNode, HttpServletRequest request) {
        String partyOrgId = string(dispatch.get("PARTY_ORG_ID"));
        String orgType = normalizeGrassrootOrgType(dispatch.get("TARGET_ORG_TYPE"));
        String principalUserId = resolveGrassrootPrincipal(partyOrgId, orgType);
        String receiverUserId = resolveGrassrootReceiver(partyOrgId, orgType, principalUserId);
        if (StringUtils.isBlank(principalUserId)) {
            throw new IllegalArgumentException(grassrootOrgTypeName(orgType) + "未配置负责人");
        }
        if (StringUtils.isBlank(receiverUserId)) {
            throw new IllegalArgumentException(grassrootOrgTypeName(orgType) + "未配置接收人");
        }
        String id = ComUtil.getId();
        String deptId = chiefDeptId(principalUserId, currentNode);
        jdbcTemplate.update("insert into DYN_ZBRWB(" +
                        "ID,FZR,BZ,RWBDID,SFGLRW,RWZT,WCJD,DZZID,DZZMC,RWMC,FK_COL_ID,STID,SFLCRW,JSR,BDBM,STBM,YEAR,MONTH,JD,SFCZBD,FFR,FFBM,WCLX," +
                        "LAST_UPDATE_DATE,CREATION_DATE,CREATED_DEPT,LAST_UPDATE_IP,CREATED_BY,LAST_UPDATED_BY,VERSION,ORG_IDENTITY) " +
                        "values(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,sysdate,sysdate,?,?,?,?,0,?)",
                id, principalUserId, dispatch.get("REMARK"), dispatch.get("FORM_ID"), "否", "未开始", dispatch.get("DEADLINE"),
                dispatch.get("PARTY_ORG_ID"), dispatch.get("PARTY_ORG_NAME"), dispatch.get("BUSINESS_NAME"), dispatch.get("BUSINESS_TREE_ID"),
                dispatch.get("VIEW_ID"), "否", receiverUserId, dispatch.get("FORM_CODE"), dispatch.get("VIEW_CODE"),
                dispatch.get("PLAN_YEAR"), dispatch.get("PLAN_MONTH"), dispatch.get("PLAN_QUARTER"), dispatch.get("HAS_FORM"),
                currentUserNodeDisplayName(request), currentNode == null ? "" : currentNode.get("NODE_NAME"), dispatch.get("COMPLETE_TYPE"),
                deptId, request.getRemoteAddr(), principalUserId, principalUserId, orgIdentity(request));
        jdbcTemplate.update("update DYN_DW_PLAN3_GRASSROOT_DISPATCH set PRINCIPAL_USER_ID=?,RECEIVER_USER_ID=? where ID=?",
                principalUserId, receiverUserId, dispatch.get("ID"));
        return id;
    }

    private List<Map<String, Object>> findGrassrootOrg(String orgId, String orgType) {
        List<Map<String, Object>> rows;
        if ("g".equals(orgType)) {
            if (!tableExists("DYN_TRADE_UNION_ORGANIZA")) {
                return Collections.emptyList();
            }
            rows = jdbcTemplate.queryForList(
                    "select ID,LEAGUE_NAME PARTY_NAME from DYN_TRADE_UNION_ORGANIZA " +
                            "where ID=? and length(trim(LEAGUE_NAME))>0 and trim(LEAGUE_NAME)<>ID", orgId);
        } else if ("t".equals(orgType)) {
            if (!tableExists("LEAGUE_ORGANIZATION")) {
                return Collections.emptyList();
            }
            rows = jdbcTemplate.queryForList(
                    "select ID,LEAGUE_NAME PARTY_NAME from LEAGUE_ORGANIZATION " +
                            "where ID=? and length(trim(LEAGUE_NAME))>0 and trim(LEAGUE_NAME)<>ID", orgId);
        } else {
            if (!tableExists("PARTY_ORGANIZATION")) {
                return Collections.emptyList();
            }
            rows = jdbcTemplate.queryForList(
                    "select ID,PARTY_NAME from PARTY_ORGANIZATION " +
                            "where ID=? and length(trim(PARTY_NAME))>0 and trim(PARTY_NAME)<>ID", orgId);
        }
        return visibleGrassrootOrganizations(rows);
    }

    private List<Map<String, Object>> visibleGrassrootOrganizations(List<Map<String, Object>> rows) {
        List<Map<String, Object>> visibleRows = new ArrayList<Map<String, Object>>();
        for (Map<String, Object> row : rows) {
            String id = string(row.get("ID")).trim();
            String name = grassrootOrganizationDisplayName(row.get("PARTY_NAME"), id);
            if (StringUtils.isNotBlank(name)) {
                row.put("PARTY_NAME", name);
                visibleRows.add(row);
            }
        }
        return visibleRows;
    }

    private String grassrootOrganizationDisplayName(Object nameValue, String id) {
        String name = string(nameValue).trim();
        if (StringUtils.isBlank(name) || name.equals(id)) {
            return "";
        }
        if (StringUtils.isNotBlank(id) && name.length() > id.length() && name.endsWith(id)) {
            name = name.substring(0, name.length() - id.length()).trim();
        }
        return name.length() >= 2 && !name.matches("[A-Za-z0-9_-]+") ? name : "";
    }

    private String resolveGrassrootPrincipal(String orgId, String orgType) {
        if ("g".equals(orgType)) {
            return resolveGrassrootMember("DYN_TU_ORGAN_MEMBER", "LEAGUE_ID", orgId, new String[]{"0"});
        }
        if ("t".equals(orgType)) {
            return resolveGrassrootMember("LEAGUE_ORGAN_MEMBER", "LEAGUE_ID", orgId, new String[]{"0", "6"});
        }
        return resolveGrassrootMember("PARTY_ORGAN_MEMBER", "PARTY_ID", orgId, new String[]{"0", "1", "2", "7"});
    }

    private String resolveGrassrootReceiver(String orgId, String orgType, String principalUserId) {
        if ("g".equals(orgType)) {
            return resolveGrassrootMember("DYN_TU_ORGAN_MEMBER", "LEAGUE_ID", orgId, new String[]{"2"});
        }
        if ("t".equals(orgType)) {
            return principalUserId;
        }
        return resolveGrassrootMember("PARTY_ORGAN_MEMBER", "PARTY_ID", orgId, new String[]{"4", "7"});
    }

    private String resolveGrassrootMember(String tableName, String orgColumn, String orgId, String[] posts) {
        if (!tableExists(tableName)) {
            return "";
        }
        StringBuilder sql = new StringBuilder("select USER_ID from ");
        sql.append(tableName).append(" where ").append(orgColumn).append("=? and USER_POST in (");
        appendPlaceholders(sql, posts.length);
        sql.append(") and nvl(VALID_FLAG,'1')='1' order by case USER_POST");
        List<Object> args = new ArrayList<Object>();
        args.add(orgId);
        for (int i = 0; i < posts.length; i++) {
            args.add(posts[i]);
        }
        for (int i = 0; i < posts.length; i++) {
            sql.append(" when ? then ").append(i);
            args.add(posts[i]);
        }
        sql.append(" else ").append(posts.length).append(" end,CREATION_DATE,ID");
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(sql.toString(), args.toArray());
        return rows.isEmpty() ? "" : string(rows.get(0).get("USER_ID"));
    }

    private String normalizeGrassrootOrgType(Object typeValue) {
        String type = string(typeValue).toLowerCase();
        if (type.indexOf("g") >= 0 || type.indexOf("工") >= 0) {
            return "g";
        }
        if (type.indexOf("t") >= 0 || type.indexOf("团") >= 0) {
            return "t";
        }
        return "d";
    }

    private String grassrootOrgTypeName(String orgType) {
        if ("g".equals(orgType)) {
            return "基层工会";
        }
        if ("t".equals(orgType)) {
            return "基层团委";
        }
        return "基层党组织";
    }

    private String chiefDeptId(String userId, Map<String, Object> currentNode) {
        try {
            if (sysUserDeptPositionAPI != null) {
                String deptId = sysUserDeptPositionAPI.getChiefDeptIdBySysUserId(userId);
                if (StringUtils.isNotBlank(deptId)) {
                    return deptId;
                }
            }
        } catch (Exception ignored) {
        }
        String nodeId = currentNode == null ? "" : string(currentNode.get("ID"));
        return StringUtils.isBlank(nodeId) ? "ORG_ROOT" : nodeId;
    }

    public void downloadImportTemplate(HttpServletResponse response, HttpServletRequest request) throws IOException {
        if (!canImportTasks(request)) {
            response.reset();
            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
            response.setContentType("text/plain;charset=UTF-8");
            response.getWriter().write("只有党委计划下发者和室主任可以下载批量导入模板");
            return;
        }
        String receiverLabel = importReceiverLabel(request);
        XSSFWorkbook workbook = new XSSFWorkbook();
        Sheet taskSheet = workbook.createSheet(IMPORT_SHEET_NAME);
        Row header = taskSheet.createRow(0);
        for (int i = 0; i < IMPORT_HEADERS.length; i++) {
            header.createCell(i).setCellValue(i == 4 ? receiverLabel : IMPORT_HEADERS[i]);
            taskSheet.setColumnWidth(i, i == 0 ? 9000 : 5200);
        }
        CellStyle dateStyle = workbook.createCellStyle();
        DataFormat dataFormat = workbook.createDataFormat();
        dateStyle.setDataFormat(dataFormat.getFormat("yyyy-mm-dd"));
        taskSheet.setDefaultColumnStyle(3, dateStyle);

        Sheet receiverSheet = workbook.createSheet(receiverLabel + "参考");
        Row receiverHeader = receiverSheet.createRow(0);
        String[] receiverHeaders = new String[]{receiverLabel};
        for (int i = 0; i < receiverHeaders.length; i++) {
            receiverHeader.createCell(i).setCellValue(receiverHeaders[i]);
            receiverSheet.setColumnWidth(i, 6800);
        }
        int rowIndex = 1;
        List<String> receiverNames = new ArrayList<String>();
        for (Map<String, String> receiver : importReceiverChoices(request)) {
            String receiverName = receiver.get("userName");
            if (StringUtils.isBlank(receiverName) || receiverNames.contains(receiverName)) {
                continue;
            }
            receiverNames.add(receiverName);
            Row row = receiverSheet.createRow(rowIndex++);
            row.createCell(0).setCellValue(receiverName);
        }

        String fileName = URLEncoder.encode("党委计划3.0导入模板.xlsx", "UTF-8").replace("+", "%20");
        response.reset();
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setHeader("Content-Disposition", "attachment; filename=\"" + fileName + "\"; filename*=UTF-8''" + fileName);
        OutputStream out = response.getOutputStream();
        workbook.write(out);
        out.flush();
    }

    public Map<String, Object> previewImport(MultipartFile file, String year, String quarter, HttpServletRequest request) throws Exception {
        if (!canImportTasks(request)) {
            return failure("只有党委计划下发者和室主任可以使用批量导入");
        }
        String periodError = validateImportPeriod(year, quarter);
        if (StringUtils.isNotBlank(periodError)) {
            return failure(periodError);
        }
        if (file == null || file.isEmpty()) {
            return failure("请选择要导入的 Excel 文件");
        }
        InputStream in = file.getInputStream();
        try {
            Workbook workbook = WorkbookFactory.create(in);
            Sheet sheet = workbook.getNumberOfSheets() == 0 ? null : workbook.getSheetAt(0);
            if (sheet == null) {
                return failure("Excel 文件没有可读取的工作表");
            }
            String headerError = validateImportHeaders(sheet.getRow(0));
            if (StringUtils.isNotBlank(headerError)) {
                return failure(headerError);
            }
            List<Map<String, String>> rows = readImportRows(sheet);
            Map<String, Object> result = validateImportRows(rows, request);
            result.put("year", year);
            result.put("quarter", quarter);
            return result;
        } finally {
            in.close();
        }
    }

    @Transactional
    public Map<String, Object> saveImportDrafts(String rowsJson, String year, String quarter, HttpServletRequest request) {
        return persistImportRows(rowsJson, year, quarter, request, false);
    }

    @Transactional
    public Map<String, Object> directDispatchImport(String rowsJson, String year, String quarter, HttpServletRequest request) {
        return persistImportRows(rowsJson, year, quarter, request, true);
    }

    private Map<String, Object> persistImportRows(String rowsJson, String year, String quarter, HttpServletRequest request, boolean directDispatch) {
        if (!canImportTasks(request)) {
            return failure("只有党委计划下发者和室主任可以使用批量导入");
        }
        String periodError = validateImportPeriod(year, quarter);
        if (StringUtils.isNotBlank(periodError)) {
            return failure(periodError);
        }
        List<Map<String, String>> rows = parseImportRows(rowsJson);
        if (rows.isEmpty()) {
            return failure("没有可保存的导入行");
        }
        Map<String, Object> checked = validateImportRows(rows, request);
        Integer errorCount = (Integer) checked.get("errorCount");
        if (errorCount != null && errorCount > 0) {
            checked.put("flag", "failure");
            checked.put("errorMsg", "导入数据未通过校验，请重新预览后再操作");
            return checked;
        }
        Map<String, Object> batch = createBatch(year, quarter, request);
        if (!"success".equals(batch.get("flag"))) {
            return batch;
        }
        String batchId = string(batch.get("id"));
        List<Map<String, Object>> checkedRows = (List<Map<String, Object>>) checked.get("rows");
        List<String> createdIds = new ArrayList<String>();
        for (Map<String, Object> row : checkedRows) {
            Map<String, String> taskParams = importTaskParams(row, batchId);
            boolean selfReceiver = "Y".equals(string(row.get("selfReceiver")));
            Map<String, Object> saved = directDispatch && !selfReceiver
                    ? directDispatchRoot(taskParams, request)
                    : saveRootTask(taskParams, request);
            if (!"success".equals(saved.get("flag"))) {
                throw new IllegalArgumentException("第" + string(row.get("rowNumber")) + "行处理失败：" + string(saved.get("errorMsg")));
            }
            createdIds.add(string(saved.get("id")));
        }
        Map<String, Object> result = success();
        result.put("count", Integer.valueOf(createdIds.size()));
        result.put("ids", createdIds);
        result.put("batchId", batchId);
        return result;
    }

    private String validateImportPeriod(String year, String quarter) {
        if (StringUtils.isBlank(year) || StringUtils.isBlank(quarter)) {
            return "请选择导入年度和季度";
        }
        try {
            Integer.valueOf(year);
        } catch (Exception ex) {
            return "导入年度必须是有效数字";
        }
        if (!"Q1".equals(quarter) && !"Q2".equals(quarter) && !"Q3".equals(quarter) && !"Q4".equals(quarter)) {
            return "导入季度不正确";
        }
        return "";
    }

    private String validateImportHeaders(Row header) {
        if (header == null) {
            return "Excel 第一行必须是导入模板表头";
        }
        for (int i = 0; i < IMPORT_HEADERS.length; i++) {
            String actual = cellText(header.getCell(i));
            boolean receiverHeader = i == 4 && ("接收科员".equals(actual) || "接收部长".equals(actual));
            if (!receiverHeader && !IMPORT_HEADERS[i].equals(actual)) {
                return "Excel 表头不正确，请使用下载的导入模板";
            }
        }
        return "";
    }

    private List<Map<String, String>> readImportRows(Sheet sheet) {
        List<Map<String, String>> rows = new ArrayList<Map<String, String>>();
        int last = sheet.getLastRowNum();
        for (int i = 1; i <= last; i++) {
            Row excelRow = sheet.getRow(i);
            if (excelRow == null || importRowBlank(excelRow)) {
                continue;
            }
            Map<String, String> row = new HashMap<String, String>();
            row.put("rowNumber", String.valueOf(i + 1));
            row.put("title", cellText(excelRow.getCell(0)));
            row.put("targetDesc", cellText(excelRow.getCell(1)));
            row.put("content", cellText(excelRow.getCell(2)));
            row.put("planDeadline", cellDateText(excelRow.getCell(3)));
            row.put("deptName", cellText(excelRow.getCell(4)));
            row.put("remark", cellText(excelRow.getCell(5)));
            rows.add(row);
        }
        return rows;
    }

    private boolean importRowBlank(Row row) {
        for (int i = 0; i < IMPORT_HEADERS.length; i++) {
            if (StringUtils.isNotBlank(cellText(row.getCell(i)))) {
                return false;
            }
        }
        return true;
    }

    private Map<String, Object> validateImportRows(List<Map<String, String>> sourceRows, HttpServletRequest request) {
        Map<String, Object> result = success();
        List<Map<String, String>> receivers = importReceiverChoices(request);
        List<Map<String, Object>> rows = new ArrayList<Map<String, Object>>();
        int errorCount = 0;
        int warningCount = 0;
        for (Map<String, String> source : sourceRows) {
            Map<String, Object> row = new HashMap<String, Object>();
            List<String> errors = new ArrayList<String>();
            List<String> warnings = new ArrayList<String>();
            String title = decodeImportHtmlEntities(value(source, "title"));
            String content = decodeImportHtmlEntities(value(source, "content"));
            String targetDesc = decodeImportHtmlEntities(value(source, "targetDesc"));
            String planDeadline = normalizeImportDate(value(source, "planDeadline"));
            String deptInput = value(source, "deptName");
            String remark = decodeImportHtmlEntities(value(source, "remark"));

            row.put("rowNumber", defaultValue(value(source, "rowNumber"), String.valueOf(rows.size() + 2)));
            row.put("title", title);
            row.put("content", content);
            row.put("targetDesc", targetDesc);
            row.put("planDeadline", planDeadline);
            row.put("deptName", value(source, "deptName"));
            row.put("deptNodeId", value(source, "deptNodeId"));
            row.put("remark", remark);

            if (StringUtils.isBlank(title)) {
                errors.add("任务标题不能为空");
            }
            if (StringUtils.isBlank(value(source, "planDeadline"))) {
                errors.add("截止日期不能为空");
            } else if (StringUtils.isBlank(planDeadline)) {
                errors.add("截止日期必须是有效日期");
            }
            if (StringUtils.isBlank(deptInput)) {
                errors.add("接收科员不能为空");
            } else {
                fillImportReceiver(row, receivers, deptInput, errors);
            }

            if (errors.isEmpty()) {
                row.put("status", warnings.isEmpty() ? "OK" : "WARN");
                row.put("importable", "Y");
                if (!warnings.isEmpty()) {
                    warningCount++;
                }
            } else {
                row.put("status", "ERROR");
                row.put("importable", "N");
                errorCount++;
            }
            row.put("messages", errors);
            row.put("warnings", warnings);
            rows.add(row);
        }
        result.put("rows", rows);
        result.put("total", Integer.valueOf(rows.size()));
        result.put("validCount", Integer.valueOf(rows.size() - errorCount));
        result.put("importableCount", Integer.valueOf(rows.size() - errorCount));
        result.put("errorCount", Integer.valueOf(errorCount));
        result.put("warningCount", Integer.valueOf(warningCount));
        result.put("blockedCount", Integer.valueOf(errorCount));
        return result;
    }

    private void fillImportReceiver(Map<String, Object> row, List<Map<String, String>> receivers, String deptInput,
                                    List<String> errors) {
        List<Map<String, String>> matches = new ArrayList<Map<String, String>>();
        for (Map<String, String> receiver : receivers) {
            if (deptInput.equals(receiver.get("userName"))) {
                matches.add(receiver);
            }
        }
        if (matches.isEmpty()) {
            errors.add("接收科员不在当前科室下");
            return;
        }
        if (matches.size() > 1) {
            errors.add("当前科室下接收科员姓名重复，请先在人员树中调整为唯一姓名");
            return;
        }
        Map<String, String> matched = matches.get(0);
        if (StringUtils.isBlank(matched.get("userId"))) {
            errors.add("接收科员没有绑定平台用户");
            return;
        }
        row.put("deptName", matched.get("userName"));
        row.put("deptNodeId", matched.get("nodeId"));
        row.put("personNodeId", matched.get("nodeId"));
        row.put("receiverId", matched.get("userId"));
        row.put("receiverName", matched.get("userName"));
        row.put("selfReceiver", matched.get("selfReceiver"));
    }

    private List<Map<String, String>> importReceiverChoices(HttpServletRequest request) {
        return receiverChoices(listReceivers(request));
    }

    private boolean canImportTasks(HttpServletRequest request) {
        Map<String, Object> currentNode = currentUserNode(request);
        if (currentNode == null) {
            return false;
        }
        String roleCode = string(currentNode.get("ROLE_CODE"));
        return DwWorkPlan3Constants.ROLE_PARTY.equals(roleCode)
                || DwWorkPlan3Constants.ROLE_OFFICE.equals(roleCode);
    }

    private String importReceiverLabel(HttpServletRequest request) {
        return currentRoleIs(request, DwWorkPlan3Constants.ROLE_PARTY) ? "接收部长" : "接收科员";
    }

    private List<Map<String, String>> receiverChoices(List<Map<String, Object>> receivers) {
        List<Map<String, String>> result = new ArrayList<Map<String, String>>();
        for (Map<String, Object> receiver : receivers) {
            String selfReceiver = "Y".equals(string(receiver.get("SELF_RECEIVER"))) ? "Y" : "N";
            List<String> userIds = splitPersonList(string(receiver.get("USER_ID")));
            List<String> userNames = splitPersonList(string(receiver.get("USER_NAME")));
            if (userIds.isEmpty()) {
                Map<String, String> item = new HashMap<String, String>();
                item.put("nodeId", string(receiver.get("ID")));
                item.put("nodeName", string(receiver.get("NODE_NAME")));
                item.put("userId", "");
                item.put("userName", "");
                item.put("selfReceiver", selfReceiver);
                result.add(item);
                continue;
            }
            for (int i = 0; i < userIds.size(); i++) {
                String userId = userIds.get(i);
                Map<String, String> item = new HashMap<String, String>();
                item.put("nodeId", string(receiver.get("ID")));
                item.put("nodeName", string(receiver.get("NODE_NAME")));
                item.put("userId", userId);
                String storedName = i < userNames.size() ? userNames.get(i) : "";
                item.put("userName", importReceiverName(storedName, userId));
                item.put("selfReceiver", selfReceiver);
                result.add(item);
            }
        }
        return result;
    }

    private String importReceiverName(String storedName, String userId) {
        String name = defaultValue(storedName, userName(userId)).trim();
        String loginName = userLoginName(userId);
        if (StringUtils.isBlank(loginName)) {
            return name;
        }
        String asciiSuffix = "(" + loginName + ")";
        String chineseSuffix = "（" + loginName + "）";
        if (name.endsWith(asciiSuffix)) {
            return name.substring(0, name.length() - asciiSuffix.length()).trim();
        }
        if (name.endsWith(chineseSuffix)) {
            return name.substring(0, name.length() - chineseSuffix.length()).trim();
        }
        return name;
    }

    private List<Map<String, String>> parseImportRows(String rowsJson) {
        List<Map<String, String>> rows = new ArrayList<Map<String, String>>();
        if (StringUtils.isBlank(rowsJson)) {
            return rows;
        }
        List<Map> rawRows = JSON.parseArray(rowsJson, Map.class);
        if (rawRows == null) {
            return rows;
        }
        for (Map raw : rawRows) {
            Map<String, String> row = new HashMap<String, String>();
            row.put("rowNumber", string(raw.get("rowNumber")));
            row.put("title", string(raw.get("title")));
            row.put("content", string(raw.get("content")));
            row.put("targetDesc", string(raw.get("targetDesc")));
            row.put("planDeadline", string(raw.get("planDeadline")));
            row.put("deptName", string(raw.get("deptName")));
            row.put("deptNodeId", string(raw.get("deptNodeId")));
            row.put("remark", string(raw.get("remark")));
            rows.add(row);
        }
        return rows;
    }

    private Map<String, String> importTaskParams(Map<String, Object> row, String batchId) {
        Map<String, String> p = new HashMap<String, String>();
        p.put("batchId", batchId);
        p.put("title", string(row.get("title")));
        p.put("content", importContent(row));
        p.put("targetDesc", string(row.get("targetDesc")));
        p.put("planDeadline", string(row.get("planDeadline")));
        if (!"Y".equals(string(row.get("selfReceiver")))) {
            p.put("personNodeId", string(row.get("personNodeId")));
            p.put("receiverId", string(row.get("receiverId")));
            p.put("receiverName", string(row.get("receiverName")));
            p.put("draftDeptNodeId", string(row.get("personNodeId")));
            p.put("draftDeptUserId", string(row.get("receiverId")));
            p.put("draftDeptName", string(row.get("deptName")));
        }
        p.put("selfReceiver", string(row.get("selfReceiver")));
        return p;
    }

    private String importContent(Map<String, Object> row) {
        String content = string(row.get("content"));
        String remark = string(row.get("remark"));
        if (StringUtils.isBlank(remark)) {
            return content;
        }
        if (StringUtils.isBlank(content)) {
            return "备注：" + remark;
        }
        return content + "\n\n备注：" + remark;
    }

    private String decodeImportHtmlEntities(String value) {
        String decoded = value;
        for (int i = 0; i < 2 && StringUtils.isNotBlank(decoded); i++) {
            String next = StringEscapeUtils.unescapeHtml(decoded);
            if (decoded.equals(next)) {
                break;
            }
            decoded = next;
        }
        return repairImportedText(decoded);
    }

    private String repairImportedText(String value) {
        if (StringUtils.isBlank(value)) {
            return value;
        }
        if (containsAny(value, "â", "ï", "ð", "Â")) {
            String repaired = new String(value.getBytes(Charset.forName("ISO-8859-1")), StandardCharsets.UTF_8);
            if (isBetterDecodedText(value, repaired)) {
                return repaired;
            }
        }
        if (containsAny(value, "澶", "锛", "鈥", "绾", "鍏")) {
            String repaired = new String(value.getBytes(Charset.forName("GBK")), StandardCharsets.UTF_8);
            if (isBetterDecodedText(value, repaired)) {
                return repaired;
            }
        }
        return value;
    }

    private boolean containsAny(String value, String... markers) {
        for (String marker : markers) {
            if (value.indexOf(marker) >= 0) {
                return true;
            }
        }
        return false;
    }

    private boolean isBetterDecodedText(String original, String candidate) {
        return candidate.indexOf('\ufffd') < 0
                && countCjk(candidate) >= countCjk(original)
                && countMojibake(candidate) < countMojibake(original);
    }

    private int countCjk(String value) {
        int count = 0;
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            if (ch >= '\u4e00' && ch <= '\u9fff') {
                count++;
            }
        }
        return count;
    }

    private int countMojibake(String value) {
        int count = 0;
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            if (ch == '\ufffd' || ch == 'â' || ch == 'ï' || ch == '澶' || ch == '锛' || ch == '鈥') {
                count++;
            }
        }
        return count;
    }

    private String cellText(Cell cell) {
        if (cell == null) {
            return "";
        }
        try {
            if (cell.getCellType() == Cell.CELL_TYPE_STRING) {
                return cell.getStringCellValue() == null ? "" : cell.getStringCellValue().trim();
            }
            if (cell.getCellType() == Cell.CELL_TYPE_NUMERIC) {
                if (org.apache.poi.ss.usermodel.DateUtil.isCellDateFormatted(cell)) {
                    return dateFormat().format(cell.getDateCellValue());
                }
                double value = cell.getNumericCellValue();
                long rounded = Math.round(value);
                if (Math.abs(value - rounded) < 0.000001) {
                    return String.valueOf(rounded);
                }
                return String.valueOf(value);
            }
            if (cell.getCellType() == Cell.CELL_TYPE_BOOLEAN) {
                return cell.getBooleanCellValue() ? "true" : "false";
            }
            if (cell.getCellType() == Cell.CELL_TYPE_FORMULA) {
                try {
                    return cell.getStringCellValue() == null ? "" : cell.getStringCellValue().trim();
                } catch (Exception ex) {
                    double value = cell.getNumericCellValue();
                    long rounded = Math.round(value);
                    return Math.abs(value - rounded) < 0.000001 ? String.valueOf(rounded) : String.valueOf(value);
                }
            }
        } catch (Exception ignored) {
        }
        return "";
    }

    private String cellDateText(Cell cell) {
        if (cell == null) {
            return "";
        }
        boolean numeric = cell.getCellType() == Cell.CELL_TYPE_NUMERIC
                || (cell.getCellType() == Cell.CELL_TYPE_FORMULA && cell.getCachedFormulaResultType() == Cell.CELL_TYPE_NUMERIC);
        if (numeric && org.apache.poi.ss.usermodel.DateUtil.isCellDateFormatted(cell)) {
            return dateFormat().format(cell.getDateCellValue());
        }
        return cellText(cell);
    }

    private String normalizeImportDate(String value) {
        if (StringUtils.isBlank(value)) {
            return "";
        }
        String text = value.trim();
        if (text.length() > 10 && (text.charAt(10) == ' ' || text.charAt(10) == 'T')) {
            text = text.substring(0, 10);
        }
        String[] patterns = new String[]{"yyyy-MM-dd", "yyyy/M/d", "yyyy/MM/dd", "yyyy.M.d", "yyyy.MM.dd", "yyyyMMdd"};
        for (int i = 0; i < patterns.length; i++) {
            try {
                SimpleDateFormat format = new SimpleDateFormat(patterns[i]);
                format.setLenient(false);
                java.text.ParsePosition position = new java.text.ParsePosition(0);
                Date parsed = format.parse(text, position);
                if (parsed != null && position.getIndex() == text.length()) {
                    return dateFormat().format(parsed);
                }
            } catch (Exception ignored) {
            }
        }
        return "";
    }

    public Map<String, Object> stats(HttpServletRequest request, String batchId) {
        Map<String, Object> result = success();
        String userId = loginUser(request);
        Map<String, Object> currentNode = currentUserNode(request);
        boolean leaderViewer = currentNode == null && hasPlatformRole(userId, LEADER_VIEW_ROLE_NAME);

        StringBuilder rootWhere = new StringBuilder(" where t.PARENT_ID is null and t.TASK_LEVEL=?");
        List<Object> rootArgs = new ArrayList<Object>();
        rootArgs.add(DwWorkPlan3Constants.LEVEL_OFFICE);
        if (StringUtils.isNotBlank(batchId)) {
            rootWhere.append(" and t.BATCH_ID=?");
            rootArgs.add(batchId);
        }
        appendVisibleTaskScope(rootWhere, "t", currentNode, rootArgs, leaderViewer);

        result.put("summary", jdbcTemplate.queryForMap(
                "select count(1) TOTAL," +
                        "sum(case when t.STATUS=? then 1 else 0 end) COMPLETED," +
                        "sum(case when t.STATUS=? then 1 else 0 end) PENDING_CONFIRM," +
                        "sum(case when t.PLAN_DEADLINE<trunc(sysdate) and t.STATUS<>? then 1 else 0 end) OVERDUE " +
                        "from DYN_DW_PLAN3_TASK t" + rootWhere,
                prependArgs(rootArgs, DwWorkPlan3Constants.STATUS_COMPLETED,
                        DwWorkPlan3Constants.STATUS_PENDING_CONFIRM, DwWorkPlan3Constants.STATUS_COMPLETED)));

        result.put("byDepartmentStatus", jdbcTemplate.queryForList(
                "select nvl(tree_dept.ID,nvl(feedback_dept.ID,'UNASSIGNED')) DEPT_NODE_ID," +
                        "nvl(tree_dept.NODE_NAME,nvl(feedback_dept.NODE_NAME,'\u672a\u5f52\u5c5e\u90e8\u95e8')) DEPT_NAME," +
                        "t.STATUS,count(1) CNT " +
                        "from DYN_DW_PLAN3_TASK t " +
                        "left join DYN_DW_PLAN3_PERSON_TREE office_node on office_node.ID=t.PERSON_NODE_ID " +
                        "left join DYN_DW_PLAN3_PERSON_TREE tree_dept on tree_dept.ID=office_node.PARENT_ID and tree_dept.ROLE_CODE='DEPT_MINISTER' " +
                        "left join (select TASK_ID,max(TARGET_PERSON_NODE_ID) TARGET_PERSON_NODE_ID from DYN_DW_PLAN3_FEEDBACK " +
                        "where TARGET_PERSON_NODE_ID is not null group by TASK_ID) feedback_target on feedback_target.TASK_ID=t.ID " +
                        "left join DYN_DW_PLAN3_PERSON_TREE feedback_dept on feedback_dept.ID=feedback_target.TARGET_PERSON_NODE_ID " +
                        rootWhere +
                        " group by nvl(tree_dept.ID,nvl(feedback_dept.ID,'UNASSIGNED'))," +
                        "nvl(tree_dept.NODE_NAME,nvl(feedback_dept.NODE_NAME,'\u672a\u5f52\u5c5e\u90e8\u95e8')),t.STATUS " +
                        "order by DEPT_NAME,t.STATUS",
                rootArgs.toArray()));

        StringBuilder levelWhere = new StringBuilder(" where t.TASK_LEVEL in (?,?)");
        List<Object> levelArgs = new ArrayList<Object>();
        levelArgs.add(DwWorkPlan3Constants.LEVEL_OFFICE);
        levelArgs.add(DwWorkPlan3Constants.LEVEL_STAFF);
        if (StringUtils.isNotBlank(batchId)) {
            levelWhere.append(" and t.BATCH_ID=?");
            levelArgs.add(batchId);
        }
        appendVisibleTaskScope(levelWhere, "t", currentNode, levelArgs, leaderViewer);
        result.put("byLevel", jdbcTemplate.queryForList(
                "select t.TASK_LEVEL,count(1) CNT from DYN_DW_PLAN3_TASK t" + levelWhere +
                        " group by t.TASK_LEVEL order by t.TASK_LEVEL", levelArgs.toArray()));
        result.put("recent", jdbcTemplate.queryForList(
                "select t.* from DYN_DW_PLAN3_TASK t" + rootWhere + " order by t.CREATION_DATE desc,t.ID desc",
                rootArgs.toArray()));
        return result;
    }

    private Object[] prependArgs(List<Object> tail, Object first, Object second, Object third) {
        List<Object> args = new ArrayList<Object>();
        args.add(first);
        args.add(second);
        args.add(third);
        args.addAll(tail);
        return args.toArray();
    }

    private boolean allChildrenCompleted(String taskId) {
        Integer total = jdbcTemplate.queryForObject("select count(1) from DYN_DW_PLAN3_TASK where PARENT_ID=?", Integer.class, taskId);
        if (total == null || total == 0) {
            return true;
        }
        Integer open = jdbcTemplate.queryForObject("select count(1) from DYN_DW_PLAN3_TASK where PARENT_ID=? and STATUS<>?", Integer.class,
                taskId, DwWorkPlan3Constants.STATUS_COMPLETED);
        return open == null || open == 0;
    }

    private void syncParentAfterChildDone(String childTaskId, String feedbackContent, String feedbackAttachmentId, HttpServletRequest request) {
        Map<String, Object> child = queryOne("select * from DYN_DW_PLAN3_TASK where ID=?", childTaskId);
        String parentId = string(child.get("PARENT_ID"));
        if (StringUtils.isBlank(parentId)) {
            return;
        }
        Map<String, Object> parent = queryOne("select * from DYN_DW_PLAN3_TASK where ID=?", parentId);
        String draftContent = aggregateChildFeedbackContent(parentId);
        if (allChildrenCompleted(parentId)) {
            String completeDetail = defaultValue(draftContent, feedbackContent);
            if (departmentConfirmationRequired(parent)) {
                String parentAttachmentId = copyAttachment(feedbackAttachmentId, null, "FEEDBACK_DRAFT", request);
                upsertFeedbackDraft(parentId, completeDetail, parentAttachmentId, request);
                jdbcTemplate.update("update DYN_DW_PLAN3_TASK set STATUS=?,RETURN_REASON=null,LAST_UPDATED_BY=?,LAST_UPDATE_DATE=sysdate,LAST_UPDATE_IP=? where ID=?",
                        DwWorkPlan3Constants.STATUS_DOING, loginUser(request), request.getRemoteAddr(), parentId);
                syncPortalTodo(parentId, request);
            } else {
                jdbcTemplate.update("update DYN_DW_PLAN3_TASK set STATUS=?,COMPLETE_TIME=sysdate,COMPLETE_DETAIL=?,RETURN_REASON=null,LAST_UPDATED_BY=?,LAST_UPDATE_DATE=sysdate,LAST_UPDATE_IP=? where ID=?",
                        DwWorkPlan3Constants.STATUS_COMPLETED, emptyToNull(completeDetail), loginUser(request), request.getRemoteAddr(), parentId);
                syncPortalTodo(parentId, request);
                syncParentAfterChildDone(parentId, completeDetail, feedbackAttachmentId, request);
            }
        } else {
            String parentAttachmentId = copyAttachment(feedbackAttachmentId, null, "FEEDBACK_DRAFT", request);
            upsertFeedbackDraft(parentId, defaultValue(draftContent, feedbackContent), parentAttachmentId, request);
            jdbcTemplate.update("update DYN_DW_PLAN3_TASK set LAST_UPDATED_BY=?,LAST_UPDATE_DATE=sysdate,LAST_UPDATE_IP=? where ID=?",
                    loginUser(request), request.getRemoteAddr(), parentId);
        }
    }

    private boolean departmentConfirmationRequired(Map<String, Object> task) {
        return task != null
                && StringUtils.isBlank(string(task.get("PARENT_ID")))
                && DwWorkPlan3Constants.LEVEL_OFFICE.equals(string(task.get("TASK_LEVEL")))
                && !DwWorkPlan3Constants.STATUS_COMPLETED.equals(string(task.get("STATUS")));
    }

    private Map<String, Object> resolveFeedbackTarget(Map<String, Object> task, Map<String, String> p) {
        Map<String, Object> empty = new HashMap<String, Object>();
        if (!departmentConfirmationRequired(task)) {
            return empty;
        }
        List<Map<String, Object>> targets = departmentConfirmTargets(task);
        if (targets.isEmpty()) {
            throw new IllegalArgumentException("\u4e0a\u7ea7\u90e8\u95e8\u8282\u70b9\u672a\u7ed1\u5b9a\u786e\u8ba4\u4eba");
        }
        String targetUserId = value(p, "targetUserId");
        if (StringUtils.isBlank(targetUserId)) {
            if (targets.size() == 1) {
                return targets.get(0);
            }
            throw new IllegalArgumentException("\u8bf7\u9009\u62e9\u53cd\u9988\u7ed9\u54ea\u4f4d\u90e8\u95e8\u786e\u8ba4\u4eba");
        }
        for (Map<String, Object> target : targets) {
            if (targetUserId.equals(string(target.get("USER_ID")))) {
                return target;
            }
        }
        throw new IllegalArgumentException("\u9009\u62e9\u7684\u90e8\u95e8\u786e\u8ba4\u4eba\u4e0d\u5c5e\u4e8e\u5f53\u524d\u79d1\u5ba4\u4e0a\u7ea7\u90e8\u95e8");
    }

    private List<Map<String, Object>> departmentConfirmTargets(Map<String, Object> officeTask) {
        String officeNodeId = string(officeTask.get("PERSON_NODE_ID"));
        if (StringUtils.isBlank(officeNodeId)) {
            return Collections.emptyList();
        }
        List<Map<String, Object>> deptRows = jdbcTemplate.queryForList(
                "select dept_node.ID,dept_node.NODE_NAME,dept_node.USER_ID,dept_node.USER_NAME from DYN_DW_PLAN3_PERSON_TREE office_node " +
                        "join DYN_DW_PLAN3_PERSON_TREE dept_node on office_node.PARENT_ID=dept_node.ID " +
                        "where office_node.ID=? and dept_node.ROLE_CODE=? and dept_node.ENABLED='Y'",
                officeNodeId, DwWorkPlan3Constants.ROLE_DEPT);
        if (deptRows.isEmpty()) {
            return Collections.emptyList();
        }
        Map<String, Object> deptNode = deptRows.get(0);
        List<String> userIds = splitPersonList(string(deptNode.get("USER_ID")));
        List<String> userNames = splitPersonList(string(deptNode.get("USER_NAME")));
        List<Map<String, Object>> targets = new ArrayList<Map<String, Object>>();
        for (int i = 0; i < userIds.size(); i++) {
            String userId = userIds.get(i);
            if (StringUtils.isBlank(userId)) {
                continue;
            }
            Map<String, Object> target = new HashMap<String, Object>();
            target.put("PERSON_NODE_ID", string(deptNode.get("ID")));
            target.put("NODE_NAME", string(deptNode.get("NODE_NAME")));
            target.put("USER_ID", userId);
            target.put("USER_NAME", i < userNames.size() && StringUtils.isNotBlank(userNames.get(i)) ? userNames.get(i) : userName(userId));
            targets.add(target);
        }
        return targets;
    }

    private boolean canConfirmFeedback(Map<String, Object> feedback, HttpServletRequest request) {
        if (feedback == null) {
            return false;
        }
        if (isDepartmentConfirmationTask(feedback)) {
            String targetUserId = string(feedback.get("TARGET_USER_ID"));
            if (StringUtils.isNotBlank(targetUserId)) {
                return loginUser(request).equals(targetUserId);
            }
            return currentUserInParentDeptNode(string(feedback.get("PERSON_NODE_ID")), loginUser(request));
        }
        return loginUser(request).equals(string(feedback.get("SENDER_ID")));
    }

    private String reviewedFeedbackContent(Map<String, Object> feedback, String requestedContent,
                                           HttpServletRequest request) {
        String originalContent = string(feedback.get("FEEDBACK_CONTENT"));
        if (StringUtils.isBlank(requestedContent)) {
            if (StringUtils.isBlank(originalContent)) {
                throw new IllegalArgumentException("\u53cd\u9988\u5185\u5bb9\u4e0d\u80fd\u4e3a\u7a7a");
            }
            return originalContent;
        }
        String reviewedContent = requestedContent.trim();
        if (!reviewedContent.equals(originalContent) && !canEditStaffFeedback(feedback, request)) {
            throw new IllegalArgumentException("\u53ea\u6709\u76f4\u5c5e\u5ba4\u4e3b\u4efb\u53ef\u4ee5\u4fee\u6539\u79d1\u5458\u53cd\u9988\u5185\u5bb9");
        }
        return reviewedContent;
    }

    private boolean canEditStaffFeedback(Map<String, Object> feedback, HttpServletRequest request) {
        if (feedback == null || !DwWorkPlan3Constants.LEVEL_STAFF.equals(string(feedback.get("TASK_LEVEL")))) {
            return false;
        }
        String userId = loginUser(request);
        Map<String, Object> currentNode = currentUserNode(request);
        if (currentNode == null
                || !DwWorkPlan3Constants.ROLE_OFFICE.equals(string(currentNode.get("ROLE_CODE")))
                || !userId.equals(string(feedback.get("SENDER_ID")))) {
            return false;
        }
        String parentTaskId = string(feedback.get("PARENT_ID"));
        if (StringUtils.isBlank(parentTaskId)) {
            return false;
        }
        Map<String, Object> parentTask = queryOne("select * from DYN_DW_PLAN3_TASK where ID=?", parentTaskId);
        return taskMatchesCurrentNode(parentTask, currentNode);
    }

    private boolean isDepartmentConfirmationTask(Map<String, Object> task) {
        return StringUtils.isBlank(string(task.get("PARENT_ID")))
                && DwWorkPlan3Constants.LEVEL_OFFICE.equals(string(task.get("TASK_LEVEL")));
    }

    private boolean currentUserInParentDeptNode(String officeNodeId, String userId) {
        if (StringUtils.isBlank(officeNodeId) || StringUtils.isBlank(userId)) {
            return false;
        }
        Integer count = jdbcTemplate.queryForObject(
                "select count(1) from DYN_DW_PLAN3_PERSON_TREE office_node join DYN_DW_PLAN3_PERSON_TREE dept_node on office_node.PARENT_ID=dept_node.ID " +
                        "where office_node.ID=? and dept_node.ROLE_CODE=? and dept_node.ENABLED='Y' and " + userMatchSql("dept_node.USER_ID"),
                Integer.class, officeNodeId, DwWorkPlan3Constants.ROLE_DEPT, userId);
        return count != null && count > 0;
    }

    private void syncParentAfterChildReturned(String childTaskId, HttpServletRequest request) {
        Map<String, Object> child = queryOne("select * from DYN_DW_PLAN3_TASK where ID=?", childTaskId);
        String parentId = string(child.get("PARENT_ID"));
        if (StringUtils.isBlank(parentId)) {
            return;
        }
        jdbcTemplate.update("update DYN_DW_PLAN3_TASK set STATUS=?,LAST_UPDATED_BY=?,LAST_UPDATE_DATE=sysdate,LAST_UPDATE_IP=? where ID=?",
                DwWorkPlan3Constants.STATUS_WAIT_CHILD, loginUser(request), request.getRemoteAddr(), parentId);
    }

    private void refreshParentStatusAfterChildRemoval(String parentId, String userId, String remoteAddr) {
        if (StringUtils.isBlank(parentId)) {
            return;
        }
        Map<String, Object> parent = queryOne("select TASK_LEVEL from DYN_DW_PLAN3_TASK where ID=?", parentId);
        Integer childCount = jdbcTemplate.queryForObject("select count(1) from DYN_DW_PLAN3_TASK where PARENT_ID=?", Integer.class, parentId);
        String nextStatus;
        if (childCount != null && childCount > 0) {
            nextStatus = DwWorkPlan3Constants.STATUS_WAIT_CHILD;
        } else if (DwWorkPlan3Constants.LEVEL_PARTY.equals(string(parent.get("TASK_LEVEL")))) {
            nextStatus = DwWorkPlan3Constants.STATUS_DRAFT;
        } else {
            nextStatus = DwWorkPlan3Constants.STATUS_DOING;
        }
        jdbcTemplate.update("update DYN_DW_PLAN3_TASK set STATUS=?,LAST_UPDATED_BY=?,LAST_UPDATE_DATE=sysdate,LAST_UPDATE_IP=? where ID=? and STATUS=?",
                nextStatus, userId, remoteAddr, parentId, DwWorkPlan3Constants.STATUS_WAIT_CHILD);
    }

    private String aggregateChildFeedbackContent(String parentId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "select t.TITLE,t.RECEIVER_NAME,f.FEEDBACK_CONTENT from DYN_DW_PLAN3_TASK t join DYN_DW_PLAN3_FEEDBACK f on f.TASK_ID=t.ID " +
                        "where t.PARENT_ID=? and t.STATUS=? and f.CONFIRM_RESULT=? order by f.CONFIRM_TIME, f.FEEDBACK_TIME",
                parentId, DwWorkPlan3Constants.STATUS_COMPLETED, DwWorkPlan3Constants.FEEDBACK_CONFIRMED);
        StringBuilder detail = new StringBuilder();
        for (Map<String, Object> row : rows) {
            String text = string(row.get("FEEDBACK_CONTENT"));
            if (StringUtils.isBlank(text)) {
                continue;
            }
            if (detail.length() > 0) {
                detail.append("\n\n");
            }
            detail.append("[").append(string(row.get("RECEIVER_NAME"))).append("] ")
                    .append(string(row.get("TITLE"))).append("\n").append(text);
        }
        return detail.toString();
    }

    private String validatePersonHierarchy(String id, String parentId, String roleCode) {
        if (StringUtils.isBlank(roleCode)) {
            return "\u8bf7\u9009\u62e9\u4eba\u5458\u89d2\u8272";
        }
        if (DwWorkPlan3Constants.ROLE_PARTY.equals(roleCode)) {
            if (StringUtils.isNotBlank(parentId)) {
                return "\u515a\u59d4\u8ba1\u5212\u4e0b\u53d1\u8005\u5fc5\u987b\u662f\u6839\u8282\u70b9";
            }
            StringBuilder sql = new StringBuilder("select count(1) from DYN_DW_PLAN3_PERSON_TREE where ROLE_CODE=? and nvl(ENABLED,'Y')='Y'");
            List<Object> args = new ArrayList<Object>();
            args.add(DwWorkPlan3Constants.ROLE_PARTY);
            if (StringUtils.isNotBlank(id)) {
                sql.append(" and ID<>?");
                args.add(id);
            }
            Integer count = jdbcTemplate.queryForObject(sql.toString(), Integer.class, args.toArray());
            return count != null && count > 0 ? "\u515a\u59d4\u8ba1\u5212\u4e0b\u53d1\u8005\u6839\u8282\u70b9\u53ea\u80fd\u6709\u4e00\u4e2a" : "";
        }
        if (StringUtils.isBlank(parentId)) {
            return "\u8bf7\u9009\u62e9\u4e0a\u7ea7\u8282\u70b9";
        }
        if (StringUtils.isNotBlank(id) && id.equals(parentId)) {
            return "\u4e0a\u7ea7\u8282\u70b9\u4e0d\u80fd\u662f\u81ea\u8eab";
        }
        if (StringUtils.isNotBlank(id) && subtreeNodeIds(id).contains(parentId)) {
            return "\u4e0a\u7ea7\u8282\u70b9\u4e0d\u80fd\u662f\u5f53\u524d\u8282\u70b9\u7684\u4e0b\u7ea7";
        }
        List<Map<String, Object>> parents = jdbcTemplate.queryForList(
                "select ROLE_CODE from DYN_DW_PLAN3_PERSON_TREE where ID=? and ENABLED='Y'", parentId);
        if (parents.isEmpty()) {
            return "\u4e0a\u7ea7\u8282\u70b9\u4e0d\u5b58\u5728\u6216\u5df2\u7981\u7528";
        }
        String expectedParentRole = expectedParentRole(roleCode);
        if (StringUtils.isBlank(expectedParentRole) || !expectedParentRole.equals(string(parents.get(0).get("ROLE_CODE")))) {
            return "\u4eba\u5458\u8282\u70b9\u5fc5\u987b\u6309\u201c\u515a\u59d4\u8ba1\u5212\u4e0b\u53d1\u8005-\u90e8\u957f-\u5ba4\u4e3b\u4efb-\u79d1\u5458\u201d\u7684\u5c42\u7ea7\u7ef4\u62a4";
        }
        return "";
    }

    private Map<String, String> emptyDraftReceiver() {
        Map<String, String> result = new HashMap<String, String>();
        result.put("nodeId", null);
        result.put("userId", null);
        result.put("name", null);
        return result;
    }

    private Map<String, String> draftDeptParams(Map<String, String> p, HttpServletRequest request, Map<String, Object> currentNode) {
        Map<String, String> result = new HashMap<String, String>();
        String nodeId = defaultValue(value(p, "draftDeptNodeId"), value(p, "personNodeId"));
        String userId = defaultValue(value(p, "draftDeptUserId"), value(p, "receiverId"));
        if (StringUtils.isBlank(nodeId) && StringUtils.isBlank(userId)) {
            return emptyDraftReceiver();
        }
        Map<String, Object> receiverNode = validateDirectChildReceiver(currentNode, nodeId, userId);
        result.put("nodeId", string(receiverNode.get("ID")));
        result.put("userId", userId);
        result.put("name", defaultValue(value(p, "draftDeptName"), string(receiverNode.get("NODE_NAME"))));
        return result;
    }

    private String validateBatchDispatchTask(Map<String, Object> task, HttpServletRequest request) {
        String userId = loginUser(request);
        Map<String, Object> currentNode = currentUserNode(request);
        if (currentNode == null || !DwWorkPlan3Constants.ROLE_OFFICE.equals(string(currentNode.get("ROLE_CODE")))) {
            return "\u8bf7\u5207\u6362\u5230\u5ba4\u4e3b\u4efb\u8eab\u4efd";
        }
        if (!userId.equals(string(task.get("RECEIVER_ID")))) {
            return "\u4e0d\u662f\u5f53\u524d\u7528\u6237\u7684\u8349\u7a3f\u4efb\u52a1";
        }
        if (!taskMatchesCurrentNode(task, currentNode)) {
            return "\u4e0d\u662f\u5f53\u524d\u8eab\u4efd\u4e0b\u7684\u8349\u7a3f\u4efb\u52a1";
        }
        if (!DwWorkPlan3Constants.LEVEL_OFFICE.equals(string(task.get("TASK_LEVEL")))) {
            return "\u53ea\u80fd\u6279\u91cf\u4e0b\u53d1\u79d1\u5ba4\u6839\u4efb\u52a1";
        }
        if (!DwWorkPlan3Constants.STATUS_DRAFT.equals(string(task.get("STATUS")))) {
            return "\u53ea\u80fd\u6279\u91cf\u4e0b\u53d1\u8349\u7a3f\u72b6\u6001\u4efb\u52a1";
        }
        Integer childCount = jdbcTemplate.queryForObject("select count(1) from DYN_DW_PLAN3_TASK where PARENT_ID=?",
                Integer.class, task.get("ID"));
        if (childCount != null && childCount > 0) {
            return "\u5df2\u7ecf\u4e0b\u53d1\u8fc7\uff0c\u4e0d\u80fd\u91cd\u590d\u4e0b\u53d1";
        }
        String nodeId = string(task.get("DRAFT_DEPT_NODE_ID"));
        String receiverId = string(task.get("DRAFT_DEPT_USER_ID"));
        if (StringUtils.isBlank(nodeId) || StringUtils.isBlank(receiverId)) {
            return "\u7f3a\u5c11\u8349\u7a3f\u63a5\u6536\u79d1\u5458\u6216\u63a5\u6536\u4eba";
        }
        try {
            Map<String, Object> receiverNode = validateDirectChildReceiver(currentNode, nodeId, receiverId);
            if (!DwWorkPlan3Constants.ROLE_STAFF.equals(string(receiverNode.get("ROLE_CODE")))) {
                return "\u5ba4\u4e3b\u4efb\u4efb\u52a1\u53ea\u80fd\u4e0b\u53d1\u7ed9\u79d1\u5458";
            }
        } catch (Exception ex) {
            return defaultValue(ex.getMessage(), "\u63a5\u6536\u90e8\u95e8\u6216\u63a5\u6536\u4eba\u4e0d\u6b63\u786e");
        }
        return "";
    }

    private String expectedParentRole(String roleCode) {
        if (DwWorkPlan3Constants.ROLE_DEPT.equals(roleCode)) {
            return DwWorkPlan3Constants.ROLE_PARTY;
        }
        if (DwWorkPlan3Constants.ROLE_OFFICE.equals(roleCode)) {
            return DwWorkPlan3Constants.ROLE_DEPT;
        }
        if (DwWorkPlan3Constants.ROLE_STAFF.equals(roleCode)) {
            return DwWorkPlan3Constants.ROLE_OFFICE;
        }
        return "";
    }

    private String limitedErrorText(List<String> errors) {
        int max = Math.min(errors.size(), 5);
        List<String> visible = errors.subList(0, max);
        String text = StringUtils.join(visible, "\uff1b");
        if (errors.size() > max) {
            text += "\uff1b\u7b49" + errors.size() + "\u9879";
        }
        return text;
    }

    private String limitedText(String text, int maxLength) {
        if (StringUtils.isBlank(text) || text.length() <= maxLength) {
            return text;
        }
        return text.substring(0, maxLength);
    }

    private boolean hasRole(String userId, String role) {
        Integer count = jdbcTemplate.queryForObject("select count(1) from DYN_DW_PLAN3_PERSON_TREE where " + userMatchSql("USER_ID") + " and ROLE_CODE=? and ENABLED='Y'",
                Integer.class, userId, role);
        return count != null && count > 0;
    }

    private boolean currentRoleIs(HttpServletRequest request, String role) {
        Map<String, Object> currentNode = currentUserNode(request);
        return currentNode != null && role.equals(string(currentNode.get("ROLE_CODE")));
    }

    private boolean canCreateRootTaskRole(String roleCode) {
        return DwWorkPlan3Constants.ROLE_PARTY.equals(roleCode)
                || DwWorkPlan3Constants.ROLE_OFFICE.equals(roleCode)
                || DwWorkPlan3Constants.ROLE_STAFF.equals(roleCode);
    }

    private boolean isSelfRootTask(String roleCode, Map<String, String> p) {
        if (DwWorkPlan3Constants.ROLE_STAFF.equals(roleCode)) {
            return true;
        }
        return DwWorkPlan3Constants.ROLE_OFFICE.equals(roleCode)
                && StringUtils.isBlank(defaultValue(value(p, "draftDeptNodeId"), value(p, "personNodeId")))
                && StringUtils.isBlank(defaultValue(value(p, "draftDeptUserId"), value(p, "receiverId")));
    }

    private boolean directCompletableRootLevel(String taskLevel) {
        return DwWorkPlan3Constants.LEVEL_OFFICE.equals(taskLevel) || DwWorkPlan3Constants.LEVEL_STAFF.equals(taskLevel);
    }

    private boolean hasPlatformRole(String userId, String roleName) {
        if (StringUtils.isBlank(userId) || StringUtils.isBlank(roleName)) {
            return false;
        }
        Integer count = jdbcTemplate.queryForObject(
                "select count(1) from sys_user_role ur join sys_role r on r.id=ur.sys_role_id " +
                        "where ur.sys_user_id=? and r.role_name=? and nvl(r.valid_flag,'1')='1'",
                Integer.class, userId, roleName);
        return count != null && count > 0;
    }

    private boolean isPersonTreeAdmin(String userId) {
        return hasPlatformRole(userId, LEADER_VIEW_ROLE_NAME) || hasPlatformRole(userId, PLATFORM_ADMIN_ROLE_NAME);
    }

    private boolean canMaintainPersonTree(HttpServletRequest request) {
        if (isPersonTreeAdmin(loginUser(request))) {
            return true;
        }
        Map<String, Object> currentNode = currentUserNode(request);
        return currentNode != null && !DwWorkPlan3Constants.ROLE_STAFF.equals(string(currentNode.get("ROLE_CODE")));
    }

    private boolean hasMaintainablePersonRole(List<Map<String, Object>> roles) {
        for (Map<String, Object> role : roles) {
            if (!DwWorkPlan3Constants.ROLE_STAFF.equals(string(role.get("ROLE_CODE")))) {
                return true;
            }
        }
        return false;
    }

    private Map<String, Object> topUserNode(String userId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "select * from DYN_DW_PLAN3_PERSON_TREE where " + userMatchSql("USER_ID") + " and ENABLED='Y' order by SORT_NO, CREATION_DATE",
                userId);
        if (rows.isEmpty()) {
            return null;
        }
        Map<String, Object> best = null;
        int bestDepth = Integer.MAX_VALUE;
        for (Map<String, Object> row : rows) {
            int depth = personNodeDepth(string(row.get("ID")));
            if (best == null || depth < bestDepth) {
                best = row;
                bestDepth = depth;
            }
        }
        return best;
    }

    private Map<String, Object> currentUserNode(HttpServletRequest request) {
        return currentUserNode(loginUser(request), request == null ? "" : request.getParameter("currentNodeId"));
    }

    private Map<String, Object> currentUserNode(String userId, String nodeId) {
        if (GLOBAL_VIEW_NODE_ID.equals(nodeId) && hasPlatformRole(userId, LEADER_VIEW_ROLE_NAME)) {
            return null;
        }
        if (StringUtils.isNotBlank(nodeId)) {
            List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                    "select * from DYN_DW_PLAN3_PERSON_TREE where ID=? and ENABLED='Y' and " + userMatchSql("USER_ID"),
                    nodeId, userId);
            if (!rows.isEmpty()) {
                return rows.get(0);
            }
        }
        return topUserNode(userId);
    }

    private String taskLevelForRole(String roleCode) {
        if (DwWorkPlan3Constants.ROLE_PARTY.equals(roleCode)) {
            return DwWorkPlan3Constants.LEVEL_PARTY;
        }
        if (DwWorkPlan3Constants.ROLE_DEPT.equals(roleCode)) {
            return DwWorkPlan3Constants.LEVEL_DEPT;
        }
        if (DwWorkPlan3Constants.ROLE_OFFICE.equals(roleCode)) {
            return DwWorkPlan3Constants.LEVEL_OFFICE;
        }
        if (DwWorkPlan3Constants.ROLE_STAFF.equals(roleCode)) {
            return DwWorkPlan3Constants.LEVEL_STAFF;
        }
        return "";
    }

    private boolean taskMatchesCurrentNode(Map<String, Object> task, Map<String, Object> currentNode) {
        if (task == null || currentNode == null) {
            return false;
        }
        String nodeId = string(currentNode.get("ID"));
        String taskNodeId = string(task.get("PERSON_NODE_ID"));
        if (nodeId.equals(taskNodeId)) {
            return true;
        }
        return StringUtils.isBlank(taskNodeId)
                && DwWorkPlan3Constants.ROLE_PARTY.equals(string(currentNode.get("ROLE_CODE")))
                && DwWorkPlan3Constants.LEVEL_PARTY.equals(string(task.get("TASK_LEVEL")));
    }

    private int personNodeDepth(String nodeId) {
        int depth = 0;
        String current = nodeId;
        while (StringUtils.isNotBlank(current)) {
            List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                    "select PARENT_ID from DYN_DW_PLAN3_PERSON_TREE where ID=? and ENABLED='Y'", current);
            if (rows.isEmpty()) {
                return depth;
            }
            String parentId = string(rows.get(0).get("PARENT_ID"));
            if (StringUtils.isBlank(parentId)) {
                return depth;
            }
            current = parentId;
            depth++;
        }
        return depth;
    }

    private List<String> subtreeNodeIds(String rootNodeId) {
        List<String> result = new ArrayList<String>();
        collectSubtreeNodeIds(rootNodeId, result);
        return result;
    }

    private List<String> taskSubtreeIds(String rootTaskId) {
        List<String> result = new ArrayList<String>();
        collectTaskSubtreeIds(rootTaskId, result);
        return result;
    }

    private void collectTaskSubtreeIds(String taskId, List<String> result) {
        if (StringUtils.isBlank(taskId) || result.contains(taskId)) {
            return;
        }
        List<Map<String, Object>> exists = jdbcTemplate.queryForList("select ID from DYN_DW_PLAN3_TASK where ID=?", taskId);
        if (exists.isEmpty()) {
            return;
        }
        result.add(taskId);
        List<Map<String, Object>> children = jdbcTemplate.queryForList(
                "select ID from DYN_DW_PLAN3_TASK where PARENT_ID=? order by CREATION_DATE",
                taskId);
        for (Map<String, Object> child : children) {
            collectTaskSubtreeIds(string(child.get("ID")), result);
        }
    }

    private void collectSubtreeNodeIds(String nodeId, List<String> result) {
        if (StringUtils.isBlank(nodeId) || result.contains(nodeId)) {
            return;
        }
        result.add(nodeId);
        List<Map<String, Object>> children = jdbcTemplate.queryForList(
                "select ID from DYN_DW_PLAN3_PERSON_TREE where PARENT_ID=? and ENABLED='Y' order by SORT_NO, CREATION_DATE",
                nodeId);
        for (Map<String, Object> child : children) {
            collectSubtreeNodeIds(string(child.get("ID")), result);
        }
    }

    private void appendVisibleTaskScope(StringBuilder sql, String alias, Map<String, Object> topNode, List<Object> args, boolean allowAllWithoutNode) {
        if (topNode == null) {
            if (allowAllWithoutNode) {
                return;
            }
            sql.append(" and 1=0");
            return;
        }
        if (DwWorkPlan3Constants.ROLE_PARTY.equals(string(topNode.get("ROLE_CODE")))) {
            return;
        }
        List<String> subtreeIds = subtreeNodeIds(string(topNode.get("ID")));
        if (subtreeIds.isEmpty()) {
            sql.append(" and 1=0");
            return;
        }
        sql.append(" and ").append(alias).append(".PERSON_NODE_ID in (");
        appendPlaceholders(sql, subtreeIds.size());
        sql.append(")");
        args.addAll(subtreeIds);
    }

    private Map<String, Object> validateDirectChildReceiver(Map<String, Object> currentNode, String personNodeId, String receiverId) {
        if (StringUtils.isBlank(personNodeId) || StringUtils.isBlank(receiverId)) {
            throw new IllegalArgumentException("\u8bf7\u9009\u62e9\u63a5\u6536\u4eba");
        }
        if (currentNode == null) {
            throw new IllegalArgumentException("\u5f53\u524d\u7528\u6237\u672a\u5728\u4eba\u5458\u6811\u4e2d\u914d\u7f6e");
        }
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "select c.*,p.ROLE_CODE PARENT_ROLE_CODE from DYN_DW_PLAN3_PERSON_TREE c left join DYN_DW_PLAN3_PERSON_TREE p on c.PARENT_ID=p.ID where c.ID=? and c.PARENT_ID=? and c.ENABLED='Y' and " + userMatchSql("c.USER_ID"),
                personNodeId, currentNode.get("ID"), receiverId);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("\u53ea\u80fd\u4e0b\u53d1\u7ed9\u5f53\u524d\u8282\u70b9\u7684\u76f4\u5c5e\u4e0b\u4e00\u7ea7");
        }
        Map<String, Object> receiver = rows.get(0);
        String nextRole = DwWorkPlan3Constants.nextRole(string(currentNode.get("ROLE_CODE")));
        if (StringUtils.isBlank(nextRole) || !nextRole.equals(string(receiver.get("ROLE_CODE")))) {
            throw new IllegalArgumentException("\u63a5\u6536\u4eba\u5fc5\u987b\u662f\u5f53\u524d\u8282\u70b9\u7684\u4e0b\u4e00\u7ea7");
        }
        return receiver;
    }

    private void appendPlaceholders(StringBuilder sql, int count) {
        for (int i = 0; i < count; i++) {
            if (i > 0) {
                sql.append(",");
            }
            sql.append("?");
        }
    }

    private void enrichTaskAttachmentInfo(List<Map<String, Object>> rows) {
        for (Map<String, Object> row : rows) {
            int taskAttachmentCount = attachmentCount(string(row.get("ID")), TASK_ATTACHMENT_ELEMENT_ID, row.get("ATTACHMENT_ID"));
            int parentAttachmentCount = attachmentCount(string(row.get("PARENT_TASK_ID")), TASK_ATTACHMENT_ELEMENT_ID, row.get("PARENT_ATTACHMENT_ID"));
            row.put("TASK_ATTACHMENT_COUNT", Integer.valueOf(taskAttachmentCount));
            row.put("PARENT_ATTACHMENT_COUNT", Integer.valueOf(parentAttachmentCount));
            row.put("HAS_PARENT_ATTACHMENT", parentAttachmentCount > 0 ? "Y" : "N");
        }
    }

    private void enrichFeedbackAttachmentInfo(List<Map<String, Object>> rows) {
        for (Map<String, Object> row : rows) {
            int feedbackAttachmentCount = attachmentCount(string(row.get("ID")), FEEDBACK_ATTACHMENT_ELEMENT_ID, row.get("ATTACHMENT_ID"));
            row.put("FEEDBACK_ATTACHMENT_COUNT", Integer.valueOf(feedbackAttachmentCount));
            row.put("HAS_ATTACHMENT", feedbackAttachmentCount > 0 ? "Y" : "N");
        }
    }

    private int attachmentCount(String businessId, String elementId, Object legacyAttachmentId) {
        int count = StringUtils.isBlank(string(legacyAttachmentId)) ? 0 : 1;
        if (StringUtils.isNotBlank(businessId)) {
            List<Object> args = new ArrayList<Object>();
            StringBuilder sql = new StringBuilder("select count(1) from DYN_DW_PLAN3_ATTACHMENT where BUSINESS_ID=?");
            args.add(businessId);
            if (StringUtils.isNotBlank(string(legacyAttachmentId))) {
                sql.append(" and ID<>?");
                args.add(string(legacyAttachmentId));
            }
            Integer directCount = jdbcTemplate.queryForObject(sql.toString(), Integer.class, args.toArray());
            if (directCount != null) {
                count += directCount.intValue();
            }
        }
        if (StringUtils.isBlank(businessId) || swfUploadService == null) {
            return count;
        }
        try {
            List<?> files = swfUploadService.getFileListByFormId(businessId, elementId);
            if (files != null) {
                count += files.size();
            }
        } catch (Exception ignored) {
        }
        return count;
    }

    private void bindAttachment(String attachmentId, String businessId, String businessType, HttpServletRequest request) {
        if (StringUtils.isBlank(attachmentId)) {
            return;
        }
        jdbcTemplate.update("update DYN_DW_PLAN3_ATTACHMENT set BUSINESS_ID=?,BUSINESS_TYPE=?,LAST_UPDATED_BY=?,LAST_UPDATE_DATE=sysdate,LAST_UPDATE_IP=? where ID=?",
                businessId, businessType, loginUser(request), request.getRemoteAddr(), attachmentId);
    }

    private void bindAttachments(String attachmentIds, String businessId, String businessType, HttpServletRequest request) {
        for (String attachmentId : splitIds(attachmentIds)) {
            bindAttachment(attachmentId, businessId, businessType, request);
        }
    }

    private void bindAttachment(String attachmentId, String businessId, String businessType) {
        if (StringUtils.isBlank(attachmentId)) {
            return;
        }
        jdbcTemplate.update("update DYN_DW_PLAN3_ATTACHMENT set BUSINESS_ID=?,BUSINESS_TYPE=?,LAST_UPDATE_DATE=sysdate where ID=?",
                businessId, businessType, attachmentId);
    }

    private String firstAttachmentId(String attachmentId, String attachmentIds) {
        String id = emptyToNull(attachmentId);
        if (StringUtils.isNotBlank(id)) {
            return id;
        }
        List<String> ids = splitIds(attachmentIds);
        return ids.isEmpty() ? null : ids.get(0);
    }

    private List<String> splitIds(String raw) {
        List<String> ids = new ArrayList<String>();
        if (StringUtils.isBlank(raw)) {
            return ids;
        }
        String[] parts = raw.split("[,;\\s]+");
        for (String part : parts) {
            String id = emptyToNull(part);
            if (StringUtils.isNotBlank(id) && !ids.contains(id)) {
                ids.add(id);
            }
        }
        return ids;
    }

    private void deleteAttachment(String attachmentId) {
        if (StringUtils.isBlank(attachmentId)) {
            return;
        }
        jdbcTemplate.update("delete from DYN_DW_PLAN3_ATTACHMENT where ID=?", attachmentId);
    }

    private String copyAttachment(String attachmentId, String businessId, String businessType, HttpServletRequest request) {
        if (StringUtils.isBlank(attachmentId)) {
            return null;
        }
        Map<String, Object> source = queryOne("select * from DYN_DW_PLAN3_ATTACHMENT where ID=?", attachmentId);
        String id = ComUtil.getId();
        jdbcTemplate.update("insert into DYN_DW_PLAN3_ATTACHMENT(" +
                        "ID,CREATED_BY,CREATION_DATE,LAST_UPDATED_BY,LAST_UPDATE_DATE,LAST_UPDATE_IP,VERSION,ORG_IDENTITY," +
                        "BUSINESS_ID,BUSINESS_TYPE,FILE_NAME,CONTENT_TYPE,FILE_SIZE,FILE_CONTENT) " +
                        "values(?,?,sysdate,?,sysdate,?,0,?,?,?,?,?,?,?)",
                id, loginUser(request), loginUser(request), request.getRemoteAddr(), orgIdentity(request),
                businessId, businessType, source.get("FILE_NAME"), source.get("CONTENT_TYPE"),
                source.get("FILE_SIZE"), source.get("FILE_CONTENT"));
        return id;
    }

    private Map<String, Object> feedbackDraft(String taskId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "select * from DYN_DW_PLAN3_FEEDBACK where TASK_ID=? and CONFIRM_RESULT=? order by LAST_UPDATE_DATE desc, CREATION_DATE desc",
                taskId, DwWorkPlan3Constants.FEEDBACK_DRAFT);
        return rows.isEmpty() ? null : rows.get(0);
    }

    private String usablePreparedId(String id) {
        id = StringUtils.trimToEmpty(id);
        if (StringUtils.isBlank(id) || id.length() > 50 || !id.matches("[A-Za-z0-9_\\-]+")) {
            return "";
        }
        Integer count = jdbcTemplate.queryForObject("select count(1) from DYN_DW_PLAN3_FEEDBACK where ID=?", Integer.class, id);
        return count != null && count > 0 ? "" : id;
    }

    private void upsertFeedbackDraft(String taskId, String content, String attachmentId, HttpServletRequest request) {
        if (StringUtils.isBlank(taskId)) {
            return;
        }
        Map<String, Object> task = queryOne("select * from DYN_DW_PLAN3_TASK where ID=?", taskId);
        Map<String, Object> draft = feedbackDraft(taskId);
        String effectiveAttachment = emptyToNull(attachmentId);
        if (StringUtils.isBlank(effectiveAttachment) && draft != null) {
            effectiveAttachment = emptyToNull(string(draft.get("ATTACHMENT_ID")));
        }
        if (draft == null) {
            String id = ComUtil.getId();
            jdbcTemplate.update("insert into DYN_DW_PLAN3_FEEDBACK(" +
                            "ID,CREATED_BY,CREATION_DATE,LAST_UPDATED_BY,LAST_UPDATE_DATE,LAST_UPDATE_IP,VERSION,ORG_IDENTITY," +
                            "TASK_ID,FEEDBACK_USER_ID,FEEDBACK_USER_NAME,FEEDBACK_CONTENT,FEEDBACK_TIME,ATTACHMENT_ID,CONFIRM_RESULT) " +
                            "values(?,?,sysdate,?,sysdate,?,0,?,?,?,?,?,null,?,?)",
                    id, loginUser(request), loginUser(request), request.getRemoteAddr(), orgIdentity(request), taskId,
                    string(task.get("RECEIVER_ID")), string(task.get("RECEIVER_NAME")), emptyToNull(content),
                    effectiveAttachment, DwWorkPlan3Constants.FEEDBACK_DRAFT);
            bindAttachment(effectiveAttachment, id, "FEEDBACK_DRAFT");
        } else {
            String id = string(draft.get("ID"));
            jdbcTemplate.update("update DYN_DW_PLAN3_FEEDBACK set FEEDBACK_USER_ID=?,FEEDBACK_USER_NAME=?,FEEDBACK_CONTENT=?,ATTACHMENT_ID=?,CONFIRM_RESULT=?," +
                            "LAST_UPDATED_BY=?,LAST_UPDATE_DATE=sysdate,LAST_UPDATE_IP=? where ID=?",
                    string(task.get("RECEIVER_ID")), string(task.get("RECEIVER_NAME")), emptyToNull(content),
                    effectiveAttachment, DwWorkPlan3Constants.FEEDBACK_DRAFT, loginUser(request), request.getRemoteAddr(), id);
            bindAttachment(effectiveAttachment, id, "FEEDBACK_DRAFT");
        }
    }

    private void notifyTaskReceiver(String taskId, String title, String content) {
        if (StringUtils.isBlank(taskId)) {
            return;
        }
        Map<String, Object> task = queryOne("select * from DYN_DW_PLAN3_TASK where ID=?", taskId);
        sendMessage(string(task.get("RECEIVER_ID")), title, content);
    }

    private void notifyParent(String taskId, String title, String content) {
        Map<String, Object> task = queryOne("select * from DYN_DW_PLAN3_TASK where ID=?", taskId);
        String parentId = string(task.get("PARENT_ID"));
        if (StringUtils.isBlank(parentId)) {
            return;
        }
        Map<String, Object> parent = queryOne("select * from DYN_DW_PLAN3_TASK where ID=?", parentId);
        sendMessage(string(parent.get("RECEIVER_ID")), title, content);
    }

    private void sendMessage(String recvUser, String title, String content) {
        if (StringUtils.isBlank(recvUser)) {
            return;
        }
        try {
            jdbcTemplate.update("insert into SYS_MSG(" +
                            "ID,TITLE,CONTENT,SEND_USER,SEND_DATE,RECV_USER,IS_READED,LAST_UPDATE_DATE,LAST_UPDATED_BY," +
                            "CREATION_DATE,CREATED_BY,LAST_UPDATE_IP,VERSION,ORG_IDENTITY,MSG_TYPE,RECV_OR_SEND) " +
                            "values(?,?,?,?,sysdate,?,'0',sysdate,?,sysdate,?,?,0,?,?,?)",
                    ComUtil.getId(), title, content, "1", recvUser, "1", "1", "127.0.0.1", "ORG_ROOT", "0", "0");
        } catch (Exception ignored) {
            // Notification tables vary between PB deployments. Never fail the task flow for that.
        }
    }

    private void syncPortalTodo(String taskId, HttpServletRequest request) {
        if (portalTodoService != null) {
            portalTodoService.syncTaskTodo(taskId, request);
        }
    }

    private void closePortalTodo(String taskId, HttpServletRequest request, String reason) {
        if (portalTodoService != null) {
            portalTodoService.closeTaskTodo(taskId, request, reason);
        }
    }

    private void closePortalTodos(List<String> taskIds, HttpServletRequest request, String reason) {
        if (portalTodoService != null) {
            portalTodoService.closeTaskTodos(taskIds, request, reason);
        }
    }

    private List<String> taskIdsFromRows(List<Map<String, Object>> rows) {
        List<String> ids = new ArrayList<String>();
        if (rows == null) {
            return ids;
        }
        for (Map<String, Object> row : rows) {
            String id = string(row.get("ID"));
            if (StringUtils.isNotBlank(id)) {
                ids.add(id);
            }
        }
        return ids;
    }

    private Map<String, Object> queryOne(String sql, Object... args) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(sql, args);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("\u6570\u636e\u4e0d\u5b58\u5728");
        }
        return rows.get(0);
    }

    private Map<String, Object> success() {
        Map<String, Object> map = new HashMap<String, Object>();
        map.put("flag", "success");
        return map;
    }

    private Map<String, Object> failure(String message) {
        Map<String, Object> map = new HashMap<String, Object>();
        map.put("flag", "failure");
        map.put("errorMsg", message);
        return map;
    }

    private String loginUser(HttpServletRequest request) {
        return SessionHelper.getLoginSysUserId(request);
    }

    private String orgIdentity(HttpServletRequest request) {
        String orgIdentity = SessionHelper.getCurrentOrgIdentity(request);
        return StringUtils.isBlank(orgIdentity) ? "ORG_ROOT" : orgIdentity;
    }

    private String userName(String userId) {
        if (StringUtils.isBlank(userId)) {
            return "";
        }
        try {
            SysUser user = sysUserAPI.getSysUserById(userId);
            if (user != null && StringUtils.isNotBlank(user.getName())) {
                return user.getName();
            }
        } catch (Exception ignored) {
        }
        return userId;
    }

    private String userNamesForIds(String userIds) {
        List<String> ids = splitPersonList(userIds);
        List<String> names = new ArrayList<String>();
        for (String id : ids) {
            names.add(userName(id));
        }
        return joinPersonList(names);
    }

    private String userLoginNamesForIds(String userIds) {
        List<String> ids = splitPersonList(userIds);
        List<String> names = new ArrayList<String>();
        for (String id : ids) {
            names.add(userLoginName(id));
        }
        return joinPersonList(names);
    }

    private String userLoginName(String userId) {
        if (StringUtils.isBlank(userId)) {
            return "";
        }
        try {
            SysUser user = sysUserAPI.getSysUserById(userId);
            if (user != null && StringUtils.isNotBlank(user.getLoginName())) {
                return user.getLoginName();
            }
        } catch (Exception ignored) {
        }
        return userId;
    }

    private String userNameFromPersonNode(Map<String, Object> node, String userId) {
        List<String> ids = splitPersonList(string(node.get("USER_ID")));
        List<String> names = splitPersonList(string(node.get("USER_NAME")));
        for (int i = 0; i < ids.size(); i++) {
            if (userId.equals(ids.get(i))) {
                if (i < names.size() && StringUtils.isNotBlank(names.get(i))) {
                    return names.get(i);
                }
                return userName(userId);
            }
        }
        return userName(userId);
    }

    private String currentUserNodeDisplayName(HttpServletRequest request) {
        String userId = loginUser(request);
        Map<String, Object> currentNode = currentUserNode(request);
        if (currentNode != null) {
            return userNameFromPersonNode(currentNode, userId);
        }
        return userName(userId);
    }

    private boolean allowsMultiPerson(String roleCode) {
        return DwWorkPlan3Constants.ROLE_DEPT.equals(roleCode) || DwWorkPlan3Constants.ROLE_OFFICE.equals(roleCode);
    }

    private String validateNoCrossLevelDuplicateUsers(String currentId, String currentRoleCode, String userIds, String userNames) {
        return "";
    }

    private String roleLevelLabel(String roleCode) {
        if (DwWorkPlan3Constants.ROLE_PARTY.equals(roleCode)) {
            return "\u515a\u59d4";
        }
        if (DwWorkPlan3Constants.ROLE_DEPT.equals(roleCode)) {
            return "\u90e8\u95e8";
        }
        if (DwWorkPlan3Constants.ROLE_OFFICE.equals(roleCode)) {
            return "\u79d1\u5ba4";
        }
        if (DwWorkPlan3Constants.ROLE_STAFF.equals(roleCode)) {
            return "\u79d1\u5458";
        }
        return roleCode;
    }

    private String normalizePersonList(String value) {
        return joinPersonList(splitPersonList(value));
    }

    private List<String> splitPersonList(String value) {
        List<String> result = new ArrayList<String>();
        if (StringUtils.isBlank(value)) {
            return result;
        }
        String[] parts = value.split("[,，;；]");
        for (String part : parts) {
            String item = part == null ? "" : part.trim();
            if (StringUtils.isNotBlank(item) && !result.contains(item)) {
                result.add(item);
            }
        }
        return result;
    }

    private String joinPersonList(List<String> values) {
        StringBuilder result = new StringBuilder();
        for (String value : values) {
            if (StringUtils.isBlank(value)) {
                continue;
            }
            if (result.length() > 0) {
                result.append(",");
            }
            result.append(value.trim());
        }
        return result.toString();
    }

    private String userMatchSql(String column) {
        return "instr(','||replace(replace(replace(replace(nvl(" + column + ",''),' ',''),'\uff0c',','),'\uff1b',','),';',',')||',', ','||?||',')>0";
    }

    private void ensurePersonUserColumnLength() {
        ensureColumnLength("DYN_DW_PLAN3_PERSON_TREE", "USER_ID", 1000);
        ensureColumnLength("DYN_DW_PLAN3_PERSON_TREE", "USER_NAME", 1000);
    }

    private void ensureFeedbackTargetColumns() {
        ensureColumnExists("DYN_DW_PLAN3_FEEDBACK", "TARGET_USER_ID", "VARCHAR2(50)");
        ensureColumnExists("DYN_DW_PLAN3_FEEDBACK", "TARGET_USER_NAME", "VARCHAR2(100)");
        ensureColumnExists("DYN_DW_PLAN3_FEEDBACK", "TARGET_PERSON_NODE_ID", "VARCHAR2(50)");
    }

    private void ensureGrassrootDispatchTable() {
        try {
            if (!tableExists("DYN_DW_PLAN3_GRASSROOT_DISPATCH")) {
                jdbcTemplate.execute("CREATE TABLE DYN_DW_PLAN3_GRASSROOT_DISPATCH (" +
                        "ID VARCHAR2(50) NOT NULL,CREATED_BY VARCHAR2(50),CREATION_DATE DATE,LAST_UPDATED_BY VARCHAR2(50)," +
                        "LAST_UPDATE_DATE DATE,LAST_UPDATE_IP VARCHAR2(50),VERSION NUMBER(16),ORG_IDENTITY VARCHAR2(32)," +
                        "TASK_ID VARCHAR2(50) NOT NULL,BUSINESS_TREE_ID VARCHAR2(50) NOT NULL,BUSINESS_NAME VARCHAR2(500)," +
                        "BUSINESS_TYPE VARCHAR2(100),BUSINESS_CODE VARCHAR2(200),FORM_ID VARCHAR2(200),FORM_CODE VARCHAR2(200)," +
                        "VIEW_ID VARCHAR2(200),VIEW_CODE VARCHAR2(200),HAS_FORM VARCHAR2(50),COMPLETE_TYPE VARCHAR2(50)," +
                        "TARGET_ORG_TYPE VARCHAR2(20),PARTY_ORG_ID VARCHAR2(50) NOT NULL,PARTY_ORG_NAME VARCHAR2(500),PRINCIPAL_USER_ID VARCHAR2(50)," +
                        "RECEIVER_USER_ID VARCHAR2(50),PLAN_YEAR VARCHAR2(20),PLAN_MONTH VARCHAR2(20),PLAN_QUARTER VARCHAR2(20)," +
                        "DEADLINE DATE,REMARK VARCHAR2(1000),STATUS VARCHAR2(30),GRASSROOT_TASK_ID VARCHAR2(50),DISPATCH_TIME DATE," +
                        "ERROR_MSG VARCHAR2(1000),CONSTRAINT PK_DW_PLAN3_GRASSROOT_DISPATCH PRIMARY KEY (ID))");
                jdbcTemplate.execute("CREATE INDEX IDX_DW_PLAN3_GRASS_TASK ON DYN_DW_PLAN3_GRASSROOT_DISPATCH (TASK_ID)");
                jdbcTemplate.execute("CREATE INDEX IDX_DW_PLAN3_GRASS_TARGET ON DYN_DW_PLAN3_GRASSROOT_DISPATCH (BUSINESS_TREE_ID, TARGET_ORG_TYPE, PARTY_ORG_ID)");
            }
            ensureColumnExists("DYN_DW_PLAN3_GRASSROOT_DISPATCH", "TARGET_ORG_TYPE", "VARCHAR2(20)");
            List<Map<String, Object>> legacyRows = jdbcTemplate.queryForList(
                    "select ID,BUSINESS_TYPE from DYN_DW_PLAN3_GRASSROOT_DISPATCH where TARGET_ORG_TYPE is null");
            for (Map<String, Object> legacyRow : legacyRows) {
                jdbcTemplate.update("update DYN_DW_PLAN3_GRASSROOT_DISPATCH set TARGET_ORG_TYPE=? where ID=?",
                        normalizeGrassrootOrgType(legacyRow.get("BUSINESS_TYPE")), legacyRow.get("ID"));
            }
        } catch (Exception ignored) {
        }
    }

    private boolean tableExists(String tableName) {
        try {
            Integer count = jdbcTemplate.queryForObject("select count(1) from USER_TABLES where TABLE_NAME=?", Integer.class, tableName);
            return count != null && count > 0;
        } catch (Exception ignored) {
            return false;
        }
    }

    private void ensureColumnExists(String tableName, String columnName, String declaration) {
        try {
            List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                    "select 1 from USER_TAB_COLUMNS where TABLE_NAME=? and COLUMN_NAME=?",
                    tableName, columnName);
            if (rows.isEmpty()) {
                jdbcTemplate.execute("ALTER TABLE " + tableName + " ADD " + columnName + " " + declaration);
            }
        } catch (Exception ignored) {
        }
    }

    private void ensureColumnLength(String tableName, String columnName, int minLength) {
        try {
            List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                    "select DATA_LENGTH from USER_TAB_COLUMNS where TABLE_NAME=? and COLUMN_NAME=?",
                    tableName, columnName);
            if (rows.isEmpty()) {
                return;
            }
            int length = Integer.parseInt(string(rows.get(0).get("DATA_LENGTH")));
            if (length < minLength) {
                jdbcTemplate.execute("ALTER TABLE " + tableName + " MODIFY " + columnName + " VARCHAR2(" + minLength + ")");
            }
        } catch (Exception ignored) {
        }
    }

    private String value(Map<String, String> p, String key) {
        String value = p.get(key);
        return value == null ? "" : value.trim();
    }

    private String defaultValue(String value, String fallback) {
        return StringUtils.isBlank(value) ? fallback : value;
    }

    private String emptyToNull(String value) {
        return StringUtils.isBlank(value) ? null : value;
    }

    private Integer number(String value) {
        if (StringUtils.isBlank(value)) {
            return null;
        }
        return Integer.valueOf(value);
    }

    private SimpleDateFormat dateFormat() {
        SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd");
        format.setLenient(false);
        return format;
    }

    private Date date(String value) {
        if (StringUtils.isBlank(value)) {
            return null;
        }
        try {
            if (!value.matches("\\d{4}-\\d{2}-\\d{2}")) {
                throw new ParseException("Invalid date", 0);
            }
            return dateFormat().parse(value);
        } catch (ParseException e) {
            throw new IllegalArgumentException("Invalid date: " + value);
        }
    }

    private String dateString(Object value) {
        if (value instanceof Date) {
            return dateFormat().format((Date) value);
        }
        return value == null ? "" : String.valueOf(value);
    }

    private String string(Object value) {
        return value == null ? "" : String.valueOf(value);
    }

    private String url(String value) {
        try {
            return URLEncoder.encode(defaultValue(value, ""), "UTF-8");
        } catch (Exception ignored) {
            return defaultValue(value, "");
        }
    }
}


