<%@ page language="java" contentType="text/html; charset=utf-8" pageEncoding="UTF-8" %>
<%@ taglib uri="http://java.sun.com/jsp/jstl/core" prefix="c" %>
<%@ page import="avicit.platform6.commons.utils.ViewUtil" %>
<!DOCTYPE html>
<html lang="zh-CN" style="overflow:auto">
<head>
<meta charset="UTF-8">
<base href="<%=ViewUtil.getRequestPath(request)%>">
<title>加减分指标</title>
<jsp:include page="/avicit/platform6/h5component/common/h5uiinclude-css.jsp"><jsp:param name="importlibs" value="common,table,form"/></jsp:include>
<link rel="stylesheet" href="static/css/platform/eform/eformcss.min.css">
<link rel="stylesheet" href="avicit/platform6/eform/formdesign/css/tinymce-content/default.css">
</head>
<body class="easyui-layout pb-party-score" fit="true" data-mode="indicatorForm">
<div data-options="region:'center',split:true,border:false" style="padding:8px 0">
    <form id="indicator-form" data-id="<c:out value='${indicatorId}'/>" data-readonly="${readonly}" autocomplete="off">
        <div class="mce-content-body">
            <div style="text-align:center;font-size:24px;margin:15px">${readonly ? '指标详情' : (empty indicatorId ? '新增指标' : '编辑指标')}</div>
            <table class="form_commonTable1" border="1" style="border:1px solid">
                <tbody>
                    <tr>
                        <td style="width:15%;text-align:right"><label for="indicator-name">指标名称</label></td>
                        <td style="width:35%"><input id="indicator-name" name="RULE_NAME" maxlength="83" class="form-control input-sm" required ${readonly ? 'readonly' : ''}></td>
                        <td style="width:15%;text-align:right"><label for="indicator-points">分数</label></td>
                        <td style="width:35%"><input id="indicator-points" name="DEFAULT_POINTS" type="number" step="0.000001" min="0.000001" required class="form-control input-sm" ${readonly ? 'readonly' : ''}></td>
                    </tr>
                    <tr>
                        <td style="text-align:right"><label for="indicator-direction">计分方向</label></td>
                        <td><select id="indicator-direction" name="DEDUCTION" class="form-control input-sm" ${readonly ? 'disabled' : ''}><option value="0">加分</option><option value="1" ${office and empty indicatorId ? 'selected' : ''}>减分</option></select></td>
                        <td style="text-align:right"><label for="indicator-scope">发起权限</label></td>
                        <td><select id="indicator-scope" name="LAUNCH_SCOPE" class="form-control input-sm" ${readonly ? 'disabled' : ''}>
                            <option value="OFFICE">归口单位</option><option value="SELF">基层党组织</option><option value="BOTH">归口单位/基层党组织</option>
                        </select></td>
                    </tr>
                    <tr>
                        <td style="text-align:right"><label for="indicator-category">指标分类</label></td>
                        <td colspan="3"><select id="indicator-category" name="CATEGORY" class="form-control input-sm" ${readonly ? 'disabled' : ''}></select></td>
                    </tr>
                    <tr id="indicator-self-category-row" style="display:none">
                        <td style="text-align:right"><label for="indicator-self-category">基层加分类别</label></td>
                        <td colspan="3"><select id="indicator-self-category" name="SELF_CATEGORY" class="form-control input-sm" ${readonly ? 'disabled' : ''}>
                            <option value="">请选择</option><option value="EXCHANGE">经验交流</option><option value="HONOR">获得荣誉</option>
                        </select></td>
                    </tr>
                    <tr id="indicator-units-row">
                        <td style="text-align:right"><label for="indicator-units">可发起归口单位</label></td>
                        <td colspan="3"><div class="input-group input-group-sm" style="width:100%">
                            <textarea id="indicator-units" class="form-control" rows="2" readonly></textarea>
                            <input type="hidden" id="indicator-unit-ids">
                            <c:if test="${not readonly}"><span class="input-group-btn"><button id="indicator-unit-pick" type="button" class="btn btn-default" aria-label="选择单位"><i class="glyphicon glyphicon-search"></i></button></span></c:if>
                        </div></td>
                    </tr>
                    <tr>
                        <td style="text-align:right"><label for="indicator-basis">计分说明</label></td>
                        <td colspan="3"><textarea id="indicator-basis" name="BASIS" maxlength="650" rows="4" class="form-control input-sm" ${readonly ? 'readonly' : ''}></textarea></td>
                    </tr>
                </tbody>
            </table>
        </div>
    </form>
</div>
<div data-options="region:'south',border:false" style="height:60px">
    <div class="datagrid-toolbar datagrid-toolbar-extend foot-formopera">
        <table class="tableForm avicTable" style="border:0;width:100%"><tr><td style="padding-right:4%;text-align:right">
            <c:if test="${not readonly}"><button id="indicator-save" type="button" class="btn btn-primary form-tool-btn typeb btn-sm" disabled>保存</button></c:if>
            <a id="indicator-back" class="btn btn-grey form-tool-btn btn-sm" href="platform/avicit/pb/partyscore/indicators${office ? '?source=OFFICE' : ''}">返回</a>
        </td></tr></table>
    </div>
</div>
<jsp:include page="/avicit/platform6/h5component/common/h5uiinclude-js.jsp"><jsp:param name="importlibs" value="common,table,form"/></jsp:include>
<script src="avicit/pb/partyscore/party-score.js?v=20261209-12"></script>
</body>
</html>
