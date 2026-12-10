<%@ page language="java" contentType="text/html; charset=utf-8" pageEncoding="UTF-8" %>
<%@ page import="avicit.platform6.commons.utils.ViewUtil" %>
<!DOCTYPE html>
<html lang="zh-CN">
<head>
<meta charset="UTF-8">
<base href="<%=ViewUtil.getRequestPath(request)%>">
<title>加减分指标维护</title>
<jsp:include page="/avicit/platform6/h5component/common/h5uiinclude-css.jsp"><jsp:param name="importlibs" value="common,table,form"/></jsp:include>
</head>
<body class="pb-party-score" data-mode="indicators" data-office="${office}">
<div id="tableToolbar" class="toolbar">
    <div class="toolbar-left">
        <button id="indicator-add" type="button" class="btn btn-primary form-tool-btn btn-sm btn-point"><i class="fa fa-plus"></i> 新增指标</button>
        <button id="indicator-detail" type="button" class="btn btn-primary form-tool-btn btn-sm"><i class="fa fa-eye"></i> 查看详情</button>
        <button id="indicator-edit" type="button" class="btn btn-primary form-tool-btn btn-sm"><i class="fa fa-pencil"></i> 编辑</button>
        <button id="indicator-delete" type="button" class="btn btn-primary form-tool-btn btn-sm"><i class="fa fa-trash-o"></i> 删除</button>
        <button id="indicator-toggle" type="button" class="btn btn-primary form-tool-btn btn-sm">启用或停用</button>
    </div>
    <div class="toolbar-right"><div class="input-group form-tool-search">
        <input id="indicator-search" type="search" class="form-control input-sm" placeholder="搜索指标、类别、权限或单位" aria-label="搜索指标">
        <label class="icon icon-search form-tool-searchicon" for="indicator-search"></label>
    </div></div>
</div>
<table id="indicator-list"></table><div id="indicator-pager"></div>
<jsp:include page="/avicit/platform6/h5component/common/h5uiinclude-js.jsp"><jsp:param name="importlibs" value="common,table,form"/></jsp:include>
<script src="avicit/pb/partyscore/party-score.js?v=20261209-12"></script>
</body>
</html>
