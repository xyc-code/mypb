<%@ page language="java" contentType="text/html; charset=utf-8" pageEncoding="UTF-8" %>
<%@ page import="avicit.platform6.commons.utils.ViewUtil" %>
<!DOCTYPE html>
<html lang="zh-CN">
<head>
<meta charset="UTF-8">
<base href="<%=ViewUtil.getRequestPath(request)%>">
<title>基层党组织加分</title>
<jsp:include page="/avicit/platform6/h5component/common/h5uiinclude-css.jsp"><jsp:param name="importlibs" value="common,table,form"/></jsp:include>
</head>
<body class="pb-party-score" data-mode="manage" data-source="SELF">
<div class="toolbar" id="tableToolbar">
    <div class="toolbar-left">
        <button id="score-add" type="button" class="btn btn-primary form-tool-btn btn-sm btn-point"><i class="fa fa-plus"></i> 发起基层加分</button>
        <button id="score-delete" type="button" class="btn btn-primary form-tool-btn btn-sm"><i class="fa fa-trash-o"></i> 删除拟稿</button>
        <button id="score-export" type="button" class="btn btn-primary form-tool-btn btn-sm"><i class="fa fa-download"></i> 导出</button>
    </div>
    <div class="toolbar-right">
        <div class="input-group form-tool-search">
            <input type="text" id="score-keyword" class="form-control input-sm" style="width:220px" placeholder="说明、依据或党组织" aria-label="关键词">
            <label id="score-quick-search" class="icon icon-search form-tool-searchicon" for="score-keyword" title="查询"></label>
        </div>
        <div class="input-group-btn form-tool-searchbtn">
            <button id="score-advanced" type="button" class="btn btn-defaul btn-sm">高级查询 <span class="caret"></span></button>
        </div>
    </div>
</div>
<ul class="nav nav-tabs" id="score-tabs">
    <li class="active"><a href="#score-details" data-score-panel="score-details">计分明细</a></li>
    <li id="score-inbox-tab" style="display:none"><a href="#score-inbox" data-score-panel="score-inbox">最终确认待办</a></li>
</ul>
<div id="score-details" class="score-panel"><table id="score-list"></table><div id="score-list-pager"></div></div>
<div id="score-inbox" class="score-panel" style="display:none">
    <div class="toolbar"><div class="toolbar-left">
        <button id="score-batch" type="button" class="btn btn-primary form-tool-btn btn-sm"><i class="fa fa-check"></i> 批量确认同意</button>
    </div></div>
    <table id="score-review-list"></table><div id="score-review-pager"></div>
</div>
<div id="score-search-dialog" style="display:none;overflow:auto">
    <form id="score-filters" style="padding:10px">
        <table class="form_commonTable">
            <tbody>
                <tr>
                    <th><label for="score-year">考核年度</label></th>
                    <td><input id="score-year" class="form-control input-sm" name="year" maxlength="4" inputmode="numeric"></td>
                    <th><label for="score-party">基层党组织</label></th>
                    <td><select id="score-party" class="form-control input-sm" name="party"><option value="">全部</option></select></td>
                </tr>
                <tr>
                    <th><label for="score-category">分类</label></th>
                    <td><select id="score-category" class="form-control input-sm" name="category"><option value="">全部</option></select></td>
                    <th><label for="score-state">办理状态</label></th>
                    <td><select id="score-state" class="form-control input-sm" name="state"><option value="">全部</option><option value="DRAFT">拟稿</option>
                        <option value="ACTIVE">办理中</option><option value="APPROVED">同意办结</option><option value="REJECTED">不同意办结</option></select></td>
                </tr>
            </tbody>
        </table>
    </form>
</div>
<jsp:include page="/avicit/platform6/h5component/common/h5uiinclude-js.jsp"><jsp:param name="importlibs" value="common,table,form"/></jsp:include>
<script src="avicit/pb/partyscore/party-score.js?v=20261209-12"></script>
</body>
</html>
