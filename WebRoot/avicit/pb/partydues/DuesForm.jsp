<%@ page language="java" contentType="text/html; charset=utf-8" pageEncoding="UTF-8" %>
<%@ taglib uri="http://java.sun.com/jsp/jstl/core" prefix="c" %>
<%@ page import="avicit.platform6.commons.utils.ViewUtil" %>
<!DOCTYPE html><html lang="zh-CN"><head>
<meta charset="UTF-8"><meta name="viewport" content="width=device-width,initial-scale=1"><base href="<%=ViewUtil.getRequestPath(request)%>">
<title>党费计算</title>
<jsp:include page="/avicit/platform6/h5component/common/h5uiinclude-css.jsp"><jsp:param name="importlibs" value="common,table,form"/></jsp:include>
<c:if test="${duesFlow}"><link rel="stylesheet" href="avicit/platform6/bpmreform/bpmbusiness/include2/common/css/style.css"><link rel="stylesheet" href="static/h5/timeliner/css/timeliner.css"></c:if>
<style>
#dues-form > h3 { font-size: 28px; }
#dues-form, #dues-form #dues-items-wrap { width: 100%; max-width: 100%; min-width: 0; }
#dues-form #dues-items-wrap { overflow: hidden; }
#dues-form .ui-jqgrid-bdiv { overflow-x: auto; }
</style>
</head><body>
<c:if test="${duesFlow}"><%@ include file="/avicit/platform6/bpmreform/bpmbusiness/include2/buttons.jsp" %></c:if>
<div id="formTab"><div id="dues-form" data-id="<c:out value='${duesNew ? duesNewId : dues.main.ID}'/>" data-flow="${duesFlow}" data-new="${duesNew}">
<h3 class="text-center"><c:out value="${duesNew ? '手动发起党费计算' : dues.main.TITLE}"/></h3>
<form id="form" onsubmit="return false"><table class="form_commonTable">
<c:choose><c:when test="${duesNew}">
<tr><th><label for="dues-new-party-name">党支部</label></th><td><div class="input-group input-group-sm"><input type="hidden" id="dues-new-party-id"><input id="dues-new-party-name" class="form-control" readonly placeholder="请选择党支部"><span id="dues-new-party-select" class="input-group-addon" role="button" tabindex="0" aria-label="选择党支部"><i class="glyphicon glyphicon-list"></i></span></div></td><th>拟稿人</th><td>所选党支部的组织委员</td></tr>
<tr><th><label for="dues-new-year">年份</label></th><td><input id="dues-new-year" type="number" min="1" max="9999" class="form-control input-sm"></td><th><label for="dues-new-month">月份</label></th><td><select id="dues-new-month" class="form-control input-sm"><% for(int m=1;m<=12;m++){ %><option value="<%=m%>"><%=m%>月</option><% } %></select></td></tr>
</c:when><c:otherwise>
<tr><th>党支部</th><td><input class="form-control input-sm" readonly value="<c:out value='${dues.main.PARTY_NAME}'/>"></td><th>拟稿人</th><td><input class="form-control input-sm" readonly value="<c:out value='${dues.main.OFFICER_NAME}'/>"></td></tr>
<tr><th>年份</th><td><input class="form-control input-sm" readonly value="<c:out value='${dues.main.DUES_YEAR}'/>"></td><th>月份</th><td><input class="form-control input-sm" readonly value="<c:out value='${dues.main.DUES_MONTH}'/>"></td></tr>
</c:otherwise></c:choose>
</table></form>
<div id="dues-items-wrap"><div class="toolbar" id="dues-item-toolbar"><div class="toolbar-left">
<button id="dues-item-add" type="button" class="btn btn-primary form-tool-btn btn-sm typeb"><i class="fa fa-plus"></i> 添加</button>
<button id="dues-item-delete" type="button" class="btn btn-primary form-tool-btn btn-sm"><i class="fa fa-trash-o"></i> 删除</button>
<button id="dues-calculate" type="button" class="btn btn-primary form-tool-btn btn-sm typeb"><i class="fa fa-calculator"></i> 计算费用</button>
<c:if test="${not duesFlow}"><button id="dues-save" type="button" class="btn btn-primary form-tool-btn btn-sm typeb"><i class="fa fa-save"></i> ${duesNew ? '保存并发起' : '保存'}</button></c:if>
<c:if test="${duesNew}"><button id="dues-back" type="button" class="btn btn-primary form-tool-btn btn-sm">返回列表</button></c:if>
</div></div><table id="dues-items"></table></div>
</div></div>
<jsp:include page="/avicit/platform6/h5component/common/h5uiinclude-js.jsp"><jsp:param name="importlibs" value="common,table,form"/></jsp:include>
<c:if test="${duesFlow}">
<script src="avicit/platform6/bpmreform/bpmbusiness/include2/common/js/jquery.dragsort-0.5.2.min.js"></script>
<script src="avicit/platform6/bpmreform/bpmbusiness/include2/common/js/nav.js"></script>
<script src="avicit/platform6/bpmreform/bpmbusiness/include2/common/js/main.js"></script>
<script src="static/h5/timeliner/js/timeliner.js"></script>
<script src="avicit/platform6/bpmreform/bpmcommon/flowUtils.js"></script>
<script src="avicit/platform6/bpmreform/bpmbusiness/include2/src/buttons/CommonActor.js"></script>
<script src="avicit/platform6/bpmreform/bpmbusiness/include2/src/buttons/BpmActor.js"></script>
<script src="avicit/platform6/bpmreform/bpmbusiness/include2/src/FlowEditor.js"></script>
</c:if>
<script src="avicit/pb/partydues/dues-form.js?v=20261117-5"></script>
</body></html>
