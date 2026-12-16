<%@ page language="java" contentType="text/html; charset=utf-8" pageEncoding="UTF-8" %>
<%@ taglib uri="http://java.sun.com/jsp/jstl/core" prefix="c" %>
<%@ page import="avicit.platform6.commons.utils.ViewUtil" %>
<%@ taglib prefix="pt6" uri="/WEB-INF/tags/platform6.tld" %>
<!DOCTYPE html>
<html lang="zh-CN" style="overflow:auto;"><head><meta charset="UTF-8">
<base href="<%=ViewUtil.getRequestPath(request)%>"><title>${office ? "归口单位加减分" : "基层党组织加分"}</title>
<jsp:include page="/avicit/platform6/h5component/common/h5uiinclude-css.jsp"><jsp:param name="importlibs" value="common,table,form"/></jsp:include>
<link rel="stylesheet" href="static/css/platform/eform/eformcss.min.css?v=${jsversion}">
<link rel="stylesheet" href="static/h5/jquery-ui-1.9.2.custom/css/base/jquery-ui-1.9.2.custom.css?v=${jsversion}">
<link rel="stylesheet" href="avicit/platform6/eform/formdesign/css/tinymce-content/default.css">
<link rel="stylesheet" href="avicit/pb/partyscore/score-rule-picker.css?v=20261211-4">
<style>
.pb-party-score #score-item-grid tr.jqgrow > td { padding: 2px 6px; }
.pb-party-score #score-item-grid textarea { height: 34px; padding: 2px 6px; line-height: 14px; }
</style>
<c:if test="${nativeFlow}">
<link rel="stylesheet" href="avicit/platform6/bpmreform/bpmbusiness/include2/common/css/style.css">
<link rel="stylesheet" href="static/h5/timeliner/css/timeliner.css">
</c:if>
</head>
<body class="pb-party-score ${nativeFlow ? '' : 'easyui-layout'}" data-mode="form" fit="true" style="height:auto;min-height:100%;overflow:auto">
<c:choose><c:when test="${not empty error}"><div class="alert alert-danger" role="alert"><c:out value="${error}"/></div></c:when>
<c:otherwise>
<c:if test="${nativeFlow}"><%@ include file="/avicit/platform6/bpmreform/bpmbusiness/include2/buttons.jsp" %></c:if>
<div id="formTab" ${nativeFlow ? 'style="display:none"' : 'style="padding:8px 0"'} data-options="region:'center',split:true,border:false">
<form id="score-form" autocomplete="off" data-draft="${draft}" data-admin="${canEditApplicant}" data-source="${source}" data-native="${nativeFlow}" data-link="${canLink}" data-review="${canReview}" data-office-process="${officeProcess}">
    <div class="mce-content-body">
    <div style="text-align:center;font-size:24px;margin:15px">${office ? "归口单位加减分" : "基层党组织加分"}</div>
    <input type="hidden" name="ID" value="<c:out value='${record.ID}'/>">
    <input type="hidden" name="taskId" value="<c:out value='${taskId}'/>">
    <div id="score-original-items" hidden><c:out value="${detailJson}"/></div>
    <div id="score-recorded-rule" hidden><c:out value="${recordedRule}"/></div>
    <div id="score-field-rules" hidden><c:out value="${fieldRules}"/></div>
    <table class="form_commonTable1" border="1" style="border:1px solid"><tbody>
        <tr>
        <td style="width:15%;text-align:right"><label for="score-applicant">申报人</label></td>
        <td style="width:35%"><div class="input-group input-group-sm" style="width:100%">
            <input type="text" id="score-applicant" class="form-control input-sm bpm_nosec_class" readonly value="<c:out value='${record.APPLICANT_NAME}'/>">
            <input type="hidden" id="score-applicant-id" name="applicant" value="<c:out value='${record.APPLICANT_ID}'/>">
            <c:if test="${canEditApplicant}"><span class="input-group-btn"><button type="button" class="btn btn-default score-choose"
                data-field="applicant" aria-label="选择申报人"><i class="glyphicon glyphicon-search"></i></button></span></c:if>
        </div></td>
        <td style="width:15%;text-align:right"><label for="score-party">所在党组织</label></td>
        <td style="width:35%"><div class="input-group input-group-sm" style="width:100%">
            <input type="text" id="score-party" class="form-control input-sm bpm_nosec_class" readonly value="<c:out value='${record.APPLICANT_PARTY_NAME}'/>">
            <input type="hidden" id="score-party-id" name="party" value="<c:out value='${record.APPLICANT_PARTY_ID}'/>">
            <c:if test="${canEditApplicant}"><span class="input-group-btn"><button type="button" class="btn btn-default score-choose"
                data-field="party" aria-label="选择所在党组织"><i class="glyphicon glyphicon-search"></i></button></span></c:if>
        </div></td>
        </tr>
        <tr>
        <td style="width:15%;text-align:right"><label for="score-department">所在单位</label></td>
        <td style="width:35%"><div class="input-group input-group-sm" style="width:100%">
            <input type="text" id="score-department" class="form-control input-sm bpm_nosec_class" readonly value="<c:out value='${record.DEPT_NAME}'/>">
            <input type="hidden" id="score-department-id" name="department" value="<c:out value='${record.APPLICANT_DEPT_ID}'/>">
            <c:if test="${canEditApplicant}"><span class="input-group-btn"><button type="button" class="btn btn-default score-choose"
                data-field="department" aria-label="选择所在单位"><i class="glyphicon glyphicon-search"></i></button></span></c:if>
        </div></td>
            <c:if test="${not hideYear}"><td style="width:15%;text-align:right"><label for="score-form-year">考核年度</label></td>
            <td style="width:35%">
                <c:choose><c:when test="${draft}">
                    <select id="score-form-year" name="SCORE_YEAR" class="form-control input-sm bpm_nosec_class">
                        <c:forEach items="${years}" var="year"><option value="${year}" ${year eq formYear ? "selected" : ""}>${year}</option></c:forEach>
                    </select>
                </c:when><c:otherwise>
                    <input type="text" id="score-form-year" name="SCORE_YEAR" class="form-control input-sm bpm_nosec_class" readonly value="<c:out value='${record.SCORE_YEAR}'/>">
                </c:otherwise></c:choose>
            </td></c:if>
        </tr>
        </tbody>
    </table>
    <table class="form_commonTable1" style="table-layout:fixed"><tr><td>
        <div id="score-item-control" class="eform_subtable_bpm_auth">
            <table id="score-item-grid" name="DYN_PARTY_SCORE_ITEM" class="datatable eform_component customform_subtable_bpm_auth" aria-label="计分明细"></table>
            <div id="score-item-pager"></div>
            <c:if test="${draft}">
                <div id="score-item-toolbar" class="toolbar"><div class="toolbar-left">
                    <button id="score-add-row" type="button" class="btn btn-primary form-tool-btn btn-sm btn-point"><span class="glyphicon glyphicon-plus"></span> 添加</button>
                    <button id="score-remove-row" type="button" class="btn btn-primary form-tool-btn btn-sm"><span class="glyphicon glyphicon-trash"></span> 删除</button>
                </div></div>
            </c:if>
            <pt6:h5resource label="基层党组织" name="PARTY_ID" ref_table="DYN_PARTY_SCORE_ITEM"></pt6:h5resource>
            <pt6:h5resource label="计分依据" name="RULE_ID" ref_table="DYN_PARTY_SCORE_ITEM"></pt6:h5resource>
            <pt6:h5resource label="获奖级别" name="AWARD_LEVEL" ref_table="DYN_PARTY_SCORE_ITEM"></pt6:h5resource>
            <pt6:h5resource label="分值" name="POINTS" ref_table="DYN_PARTY_SCORE_ITEM"></pt6:h5resource>
            <pt6:h5resource label="事项日期" name="EVENT_DATE_TEXT" ref_table="DYN_PARTY_SCORE_ITEM"></pt6:h5resource>
            <pt6:h5resource label="积分说明" name="ITEM_NOTE" ref_table="DYN_PARTY_SCORE_ITEM"></pt6:h5resource>
        </div>
    </td></tr></table>
    </div>
</form>
</div>
<c:if test="${not nativeFlow}">
<div data-options="region:'south',border:false" style="height:60px">
<div class="datagrid-toolbar datagrid-toolbar-extend foot-formopera">
<table class="tableForm avicTable" style="border:0;width:100%"><tr><td width="50%" style="padding-right:4%;" align="right">
    <c:if test="${draft}"><button id="score-submit" type="button" class="btn btn-primary form-tool-btn typeb btn-sm">发起流程</button></c:if>
    <a class="btn btn-grey form-tool-btn btn-sm" id="score-back" href="platform/avicit/pb/partyscore/manage">返回</a>
</td></tr></table></div></div>
</c:if>
</c:otherwise></c:choose>
<jsp:include page="/avicit/platform6/h5component/common/h5uiinclude-js.jsp"><jsp:param name="importlibs" value="common,table,form"/></jsp:include>
<script src="avicit/pb/partyscore/party-score.js?v=20261211-7"></script>
<c:if test="${nativeFlow and empty error}">
<script src="avicit/platform6/bpmreform/bpmbusiness/include2/common/js/jquery.dragsort-0.5.2.min.js"></script>
<script src="avicit/platform6/bpmreform/bpmbusiness/include2/common/js/nav.js"></script>
<script src="avicit/platform6/bpmreform/bpmbusiness/include2/common/js/main.js"></script>
<script src="static/h5/timeliner/js/timeliner.js"></script>
<script src="avicit/platform6/bpmreform/bpmcommon/flowUtils.js"></script>
<script src="avicit/platform6/bpmreform/bpmbusiness/include2/src/buttons/CommonActor.js?v=20261211-3"></script>
<script src="avicit/platform6/bpmreform/bpmbusiness/include2/src/buttons/BpmActor.js"></script>
<script src="avicit/platform6/bpmreform/bpmbusiness/include2/src/FlowEditor.js"></script>
<script>
$(function () {
    var form = $('#score-form');
    function PartyScoreBusiness() {
        DefaultForm.call(this);
        this.id = form.find('[name=ID]').val();
        this.formcode = '${formCode}';
    }
    PartyScoreBusiness.prototype = Object.create(DefaultForm.prototype);
    PartyScoreBusiness.prototype.constructor = PartyScoreBusiness;
    PartyScoreBusiness.prototype.initFormData = function () {};
    PartyScoreBusiness.prototype.isAutoSave = false;
    PartyScoreBusiness.prototype.afterInit = function () {
        if (flowUtils.getUrlQuery('scoreLaunch') === '1') {
            form.trigger('party-score-launch-submit', [this.flowEditor.bpmSubmit]);
        }
    };
    PartyScoreBusiness.prototype.save = function (callback) {
        form.trigger('party-score-save-task', [callback]);
    };
    function selectOfficeHandler(data, submit) {
        avicAjax.ajax({
            url: 'platform/bpm/business/getActJsonInfo2',
            type: 'POST',
            dataType: 'JSON',
            data: {
                procinstDbid: data.procinstDbid, executionId: data.executionId, taskId: data.taskId,
                outcome: data.name, targetActivityName: data.targetActivityName, type: data.event
            },
            success: function (result) {
                if (flowUtils.notNull(result.error)) return flowUtils.error(result.error);
                var model = result.taskUserSelect;
                var office = model && (model.nextTask || []).filter(function (node) {
                    return node.currentActivityAttr.activityName === 'taskOffice';
                })[0];
                if (!office) return flowUtils.error('当前流程未返回党建室确认节点');
                office.currentActivityAttr.isSelectUser = 'yes';
                office.currentActivityAttr.userSelectType = 'manual';
                new CommonActor(data, model, submit).open();
            }
        });
    }
    PartyScoreBusiness.prototype.beforeSubmit = function (data) {
        var submit = this.flowEditor.bpmSubmit;
        form.trigger('party-score-save-task', [function () {
            submit.validIdeasBySelf('1', function () {
                if (data.targetActivityName === 'taskOffice') selectOfficeHandler(data, submit);
                else submit.executeBack(data);
            });
        }, true]);
        return false;
    };
    var flow = new FlowEditor(new PartyScoreBusiness());
    flow.flowForm.controlFormInput = function () {};
    flow.init();
});
</script>
</c:if>
</body></html>
