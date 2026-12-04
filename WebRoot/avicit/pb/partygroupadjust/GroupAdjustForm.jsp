<%@ page language="java" contentType="text/html; charset=utf-8" pageEncoding="UTF-8" %>
<%@ taglib uri="http://java.sun.com/jsp/jstl/core" prefix="c" %>
<%@ taglib prefix="pt6" uri="/WEB-INF/tags/platform6.tld" %>
<%@ page import="avicit.platform6.commons.utils.ViewUtil" %>
<!DOCTYPE html>
<html lang="zh-CN" style="overflow:auto;">
<head>
<meta charset="UTF-8">
<base href="<%=ViewUtil.getRequestPath(request)%>">
<title>党小组长调整</title>
<jsp:include page="/avicit/platform6/h5component/common/h5uiinclude-css.jsp"><jsp:param name="importlibs" value="common,table,form"/></jsp:include>
<c:if test="${task}">
<link rel="stylesheet" href="avicit/platform6/bpmreform/bpmbusiness/include2/common/css/style.css">
<link rel="stylesheet" href="static/h5/timeliner/css/timeliner.css">
<c:if test="${not showTaskSave}"><style>#doformsave { display: none !important; }</style></c:if>
</c:if>
<link rel="stylesheet" href="static/css/platform/eform/eformcss.min.css?v=${jsversion}">
<link rel="stylesheet" href="avicit/platform6/eform/formdesign/css/tinymce-content/default.css">
<style>
    #group-adjust-form .group-adjust-leader-picker { display: flex; width: 100%; }
    #group-adjust-form .group-adjust-leader-picker .form-control { flex: 1 1 0; min-width: 0; }
    #group-adjust-form .group-adjust-leader-picker .form-control:not(:last-child) {
        border-top-right-radius: 0;
        border-bottom-right-radius: 0;
    }
    #group-adjust-form .group-adjust-leader-picker .btn {
        flex: 0 0 30px;
        height: auto;
        margin: 0 0 0 -1px;
        padding: 0;
        border-top-left-radius: 0;
        border-bottom-left-radius: 0;
    }
    .group-adjust-meeting-layer .layui-layer-title { padding-left: 16px; }
    .group-adjust-meeting-layer .layui-layer-btn {
        padding: 8px 16px;
        border-top: 1px solid #e8e8e8;
    }
    #meeting-dialog { padding: 12px 16px; }
    #meeting-dialog .meeting-search {
        display: flex;
        align-items: center;
        width: 100%;
        max-width: 400px;
        margin-bottom: 12px;
    }
    #meeting-dialog .meeting-search .form-control { flex: 1 1 auto; min-width: 0; }
    #meeting-dialog .meeting-search .btn { flex: 0 0 auto; margin-left: 8px; }
</style>
</head>
<body class="${task ? '' : 'easyui-layout'}" fit="true" style="height:auto;min-height:100%;overflow:auto;">
<c:choose>
<c:when test="${not empty formError}"><div class="alert alert-danger" role="alert"><c:out value="${formError}"/></div></c:when>
<c:otherwise>
<c:if test="${task}"><%@ include file="/avicit/platform6/bpmreform/bpmbusiness/include2/buttons.jsp" %></c:if>
<div id="formTab" ${task ? 'style="display:none"' : 'style="padding:8px 0"'} data-options="region:'center',split:true,border:false">
<form id="group-adjust-form" autocomplete="off" data-edit-rows="${editRows}">
    <div class="mce-content-body">
    <div style="text-align:center;font-size:24px;margin:15px;">党小组长调整</div>
    <input type="hidden" name="ID" value="<c:out value='${adjustment.ID}'/>">
    <input type="hidden" name="VERSION" value="<c:out value='${adjustment.VERSION}'/>">
    <input type="hidden" name="taskId" value="<c:out value='${adjustTaskId}'/>">
    <div hidden id="existing-details"><c:out value="${detailsJson}"/></div>
    <div hidden id="group-adjust-field-rules"><c:out value="${fieldRules}"/></div>
    <table class="form_commonTable1" border="1" style="border:1px solid;">
        <tbody>
        <tr>
            <td style="width:15%;text-align:right;border:1px solid;"><label for="party-id"><c:if test="${edit}"><i class="required" aria-hidden="true">*</i> </c:if>党支部名称</label></td>
            <td style="width:35%;border:1px solid;">
                <c:choose><c:when test="${edit}"><select class="form-control input-sm bpm_nosec_class" id="party-id" name="PARTY_ID" data-selected="<c:out value='${adjustment.PARTY_ID}'/>" required></select></c:when>
                <c:otherwise><input class="form-control input-sm" id="party-id" readonly value="<c:out value='${adjustment.PARTY_NAME}'/>"></c:otherwise></c:choose>
            </td>
            <td style="width:15%;text-align:right;border:1px solid;"><label for="meeting-date">召开党支部委员会时间</label></td>
            <td style="width:35%;border:1px solid;"><input type="text" class="form-control input-sm bpm_nosec_class" id="meeting-date" name="MEETING_DATE_TEXT"
                ${edit ? 'placeholder="yyyy-MM-dd"' : 'readonly'} value="<c:out value='${adjustment.MEETING_DATE_TEXT}'/>"></td>
        </tr>
        <tr>
            <td style="text-align:right;border:1px solid;"><label for="meeting-name">支委会记录</label></td>
            <td style="border:1px solid;">
                <c:choose><c:when test="${edit}">
                    <div class="input-group input-group-sm" style="width:100%">
                        <input type="hidden" id="meeting-id" name="MEETING_ID" value="<c:out value='${adjustment.MEETING_ID}'/>">
                        <input type="text" class="form-control bpm_nosec_class" id="meeting-name" readonly placeholder="请选择支委会记录" value="<c:out value='${adjustment.MEETING_NAME}'/>">
                        <span id="choose-meeting" class="input-group-addon bpm_nosec_class" role="button" tabindex="0" aria-label="选择支委会记录"><i class="glyphicon glyphicon-search"></i></span>
                    </div>
                </c:when><c:otherwise>
                    <input class="form-control input-sm" id="meeting-name" readonly value="<c:out value='${adjustment.MEETING_NAME}'/>">
                </c:otherwise></c:choose>
            </td>
            <td colspan="2" style="border:1px solid;vertical-align:middle;">
                <c:if test="${edit}">党支部党员人数不足 6 人可不划分党小组，每个党小组以 10 人左右为宜。</c:if>
            </td>
        </tr>
        <tr>
            <td style="text-align:right;border:1px solid;"><label for="group-action">调整党小组</label></td>
            <td><c:choose><c:when test="${edit}">
                <select class="form-control input-sm bpm_nosec_class" id="group-action" name="GROUP_ACTION" data-selected="<c:out value='${adjustment.GROUP_ACTION}'/>">
                    <option value="">请选择</option><option value="create">成立</option><option value="cancel">撤销</option>
                </select>
            </c:when><c:otherwise><input class="form-control input-sm" id="group-action" readonly value="<c:out value='${groupLabel}'/>"></c:otherwise></c:choose></td>
            <td style="text-align:right;border:1px solid;"><label for="leader-action">调整党小组长</label></td>
            <td><c:choose><c:when test="${edit}">
                <select class="form-control input-sm bpm_nosec_class" id="leader-action" name="LEADER_ACTION" data-selected="<c:out value='${adjustment.LEADER_ACTION}'/>">
                    <option value="">请选择</option><option value="appoint">成立</option><option value="cancel">撤销</option>
                </select>
            </c:when><c:otherwise><input class="form-control input-sm" id="leader-action" readonly value="<c:out value='${leaderLabel}'/>"></c:otherwise></c:choose></td>
        </tr>
        </tbody>
    </table>

    <table class="form_commonTable1" style="table-layout:fixed;">
        <tbody><tr><td>
            <div id="adjust-items-control" class="eform_subtable_bpm_auth">
                <div>
                    <table id="adjust-items" name="DYN_PARTY_GROUP_ADJUST_ITEM" class="datatable eform_component customform_subtable_bpm_auth" aria-label="党小组调整明细"></table>
                    <pt6:h5resource label="党小组名称" name="GROUP_NAME" ref_table="DYN_PARTY_GROUP_ADJUST_ITEM"></pt6:h5resource>
                    <pt6:h5resource label="党小组长姓名" name="LEADER_NAME" ref_table="DYN_PARTY_GROUP_ADJUST_ITEM"></pt6:h5resource>
                    <pt6:h5resource label="本党小组人数" name="MEMBER_COUNT" ref_table="DYN_PARTY_GROUP_ADJUST_ITEM"></pt6:h5resource>
                    <pt6:h5resource label="党小组长职务" name="LEADER_JOB" ref_table="DYN_PARTY_GROUP_ADJUST_ITEM"></pt6:h5resource>
                    <pt6:h5resource label="所在科室（班组）" name="DEPARTMENT_NAME" ref_table="DYN_PARTY_GROUP_ADJUST_ITEM"></pt6:h5resource>
                    <pt6:h5resource label="党小组长党龄" name="PARTY_YEARS" ref_table="DYN_PARTY_GROUP_ADJUST_ITEM"></pt6:h5resource>
                    <pt6:h5resource label="调整原因" name="REASON" ref_table="DYN_PARTY_GROUP_ADJUST_ITEM"></pt6:h5resource>
                    <div id="adjust-items-pager"></div>
                    <c:if test="${editRows}">
                    <div id="adjust-items-toolbar" class="toolbar">
                        <div class="toolbar-left">
                            <button type="button" class="btn btn-primary form-tool-btn btn-sm btn-point" id="add-adjust-item"><span class="glyphicon glyphicon-plus"></span> 添加</button>
                            <button type="button" class="btn btn-primary form-tool-btn btn-sm" id="delete-adjust-item"><span class="glyphicon glyphicon-trash"></span> 删除</button>
                            <button type="button" class="btn btn-primary form-tool-btn btn-sm" id="import-adjust"><span class="glyphicon glyphicon-import"></span> 导入</button>
                            <a class="btn btn-primary form-tool-btn btn-sm" href="platform/avicit/pb/partygroupadjust/template"><span class="glyphicon glyphicon-export"></span> 下载模板</a>
                            <input type="file" id="adjust-file" accept=".xlsx,.xls" class="hidden" aria-label="选择 Excel">
                        </div>
                    </div>
                    </c:if>
                </div>
            </div>
        </td></tr></tbody>
    </table>
    </div>
</form>
</div>

<c:if test="${not task}">
<div data-options="region:'south',border:false" style="height:60px">
<div id="toolbar" class="datagrid-toolbar datagrid-toolbar-extend foot-formopera">
    <table class="tableForm avicTable" style="border:0;width:100%"><tr><td width="50%" style="padding-right:4%;" align="right">
    <c:choose><c:when test="${edit}">
        <button type="button" class="btn btn-primary form-tool-btn typeb btn-sm" id="submit-adjust">发起流程</button>
    </c:when><c:when test="${canEdit}">
        <c:url var="editUrl" value="platform/avicit/pb/partygroupadjust/edit"><c:param name="id" value="${adjustment.ID}"/></c:url>
        <a href="<c:out value='${editUrl}'/>" class="btn btn-primary form-tool-btn btn-sm">编辑</a>
    </c:when></c:choose>
    <c:if test="${not task}"><a href="platform/avicit/pb/partygroupadjust/manage" class="btn btn-grey form-tool-btn btn-sm" id="back-adjust">返回</a></c:if>
    </td></tr></table>
</div>
</div>
</c:if>
<c:if test="${edit}">
<div id="meeting-dialog" style="display:none;">
    <div class="meeting-search">
        <input type="search" id="meeting-keyword" class="form-control input-sm" aria-label="会议名称、党组织或日期" placeholder="会议名称、党组织或日期">
        <button type="button" id="search-meetings" class="btn btn-primary form-tool-btn btn-sm">
            <span class="glyphicon glyphicon-search" aria-hidden="true"></span> 查询
        </button>
    </div>
    <table id="meeting-grid" aria-label="三会一课支委会记录"></table>
    <div id="meeting-pager"></div>
</div>
</c:if>
</c:otherwise></c:choose>
<jsp:include page="/avicit/platform6/h5component/common/h5uiinclude-js.jsp"><jsp:param name="importlibs" value="common,table,form"/></jsp:include>
<c:if test="${empty formError}"><script src="avicit/pb/partygroupadjust/group-adjust-form.js?v=20261204-1"></script></c:if>
<c:if test="${task}">
<script src="avicit/platform6/bpmreform/bpmbusiness/include2/common/js/jquery.dragsort-0.5.2.min.js"></script>
<script src="avicit/platform6/bpmreform/bpmbusiness/include2/common/js/nav.js"></script>
<script src="avicit/platform6/bpmreform/bpmbusiness/include2/common/js/main.js"></script>
<script src="static/h5/timeliner/js/timeliner.js"></script>
<script src="avicit/platform6/bpmreform/bpmcommon/flowUtils.js"></script>
<script src="avicit/platform6/bpmreform/bpmbusiness/include2/src/buttons/CommonActor.js?v=20261203-1"></script>
<script src="avicit/platform6/bpmreform/bpmbusiness/include2/src/buttons/BpmActor.js"></script>
<script src="avicit/platform6/bpmreform/bpmbusiness/include2/src/FlowEditor.js"></script>
<script>
$(function () {
    var closeBpmPage = flowUtils.closeWindowOnDialog;
    flowUtils.closeWindowOnDialog = function () {
        var frame = window.frameElement;
        if (frame && /^layui-layer-iframe\d+$/.test(frame.id) && window.parent.layer) {
            window.parent.layer.close(window.parent.layer.getFrameIndex(frame.name));
        } else if (window === window.top && !window.opener) {
            window.location.replace('platform/avicit/pb/partygroupadjust/manage');
        } else {
            closeBpmPage.call(flowUtils);
        }
    };
    function GroupAdjustBusiness() {
        DefaultForm.call(this);
        this.id = $('#group-adjust-form [name=ID]').val();
        this.formcode = 'DXZZTZ';
    }
    GroupAdjustBusiness.prototype = Object.create(DefaultForm.prototype);
    GroupAdjustBusiness.prototype.constructor = GroupAdjustBusiness;
    GroupAdjustBusiness.prototype.initFormData = function () {};
    GroupAdjustBusiness.prototype.save = function (callback) {
        var form = $('#group-adjust-form');
        if (form.find('#party-id').is('select')) form.trigger('save-adjustment', [callback, false]);
    };
    GroupAdjustBusiness.prototype.isAutoSave = false;
    GroupAdjustBusiness.prototype.beforeSubmit = function (data) {
        var draftForm = $('#group-adjust-form');
        if (!draftForm.find('#party-id').is('select')) return true;
        var submit = this.flowEditor.bpmSubmit;
        draftForm.trigger('save-adjustment', [function () {
            submit.validIdeasBySelf("1", function () { submit.executeBack(data); });
        }, true]);
        return false;
    };
    var flow = new FlowEditor(new GroupAdjustBusiness());
    // The module applies the same node rules to its composite controls and dynamic grid.
    flow.flowForm.controlFormInput = function () {};
    flow.init();
});
</script>
</c:if>
</body>
</html>
