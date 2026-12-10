<%@ page language="java" contentType="text/html; charset=utf-8" pageEncoding="UTF-8" %>
<%@ page import="avicit.platform6.commons.utils.ViewUtil" %>
<!DOCTYPE html>
<html lang="zh-CN">
<head>
<meta charset="UTF-8">
<base href="<%=ViewUtil.getRequestPath(request)%>">
<title>党组织加减分年度汇总</title>
<jsp:include page="/avicit/platform6/h5component/common/h5uiinclude-css.jsp"><jsp:param name="importlibs" value="common,table,form"/></jsp:include>
<style>
.pb-party-score #score-totals [data-direction="add"] { color:#286090; }
.pb-party-score #score-totals [data-direction="deduct"] { color:#a94442; }
.pb-party-score .score-summary-popup { padding:12px 16px 0; }
.pb-party-score .score-summary-context { margin-bottom:10px; }
.pb-party-score .score-summary-items { max-height:420px; max-height:min(420px, calc(100vh - 160px)); overflow:auto; }
.pb-party-score .score-summary-items .table { margin-bottom:0; }
.pb-party-score .score-summary-items th { position:sticky; top:0; background:#f5f5f5; white-space:nowrap; }
.pb-party-score .score-summary-items td { white-space:pre-wrap; overflow-wrap:anywhere; }
.pb-party-score .score-summary-items td:nth-child(3),
.pb-party-score .score-summary-items td:nth-child(4) { white-space:nowrap; }
</style>
</head>
<body class="pb-party-score" data-mode="summary">
<div class="toolbar" id="tableToolbar">
    <div class="toolbar-left">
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
<table id="score-totals"></table><div id="score-totals-pager"></div>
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
                    <td colspan="3"><select id="score-category" class="form-control input-sm" name="category"><option value="">全部</option></select></td>
                </tr>
            </tbody>
        </table>
    </form>
</div>
<jsp:include page="/avicit/platform6/h5component/common/h5uiinclude-js.jsp"><jsp:param name="importlibs" value="common,table,form"/></jsp:include>
<script src="avicit/pb/partyscore/party-score.js?v=20261209-12"></script>
</body>
</html>
