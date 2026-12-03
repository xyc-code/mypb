<%@ page language="java" contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib uri="http://java.sun.com/jsp/jstl/core" prefix="c" %>
<%@ page import="avicit.platform6.commons.utils.ViewUtil" %>
<!DOCTYPE html>
<html lang="zh-CN">
<head>
<meta charset="UTF-8">
<base href="<%=ViewUtil.getRequestPath(request)%>">
<title>党小组长调整</title>
<jsp:include page="/avicit/platform6/h5component/common/h5uiinclude-css.jsp"><jsp:param name="importlibs" value="common,table,form"/></jsp:include>
</head>
<body>
<div id="tableToolbar" class="toolbar">
    <div class="toolbar-left">
        <button type="button" id="adjust-add" class="btn btn-primary form-tool-btn btn-sm btn-point"><i class="fa fa-plus"></i> 发起流程</button>
        <button type="button" id="adjust-delete" class="btn btn-primary form-tool-btn btn-sm"><i class="fa fa-trash-o"></i> 删除</button>
        <button type="button" id="adjust-export" class="btn btn-primary form-tool-btn btn-sm"><i class="fa fa-download"></i> 导出</button>
    </div>
    <div class="toolbar-right">
        <div class="input-group form-tool-search">
            <input type="text" id="adjust-keyword" style="width:240px" class="form-control input-sm" placeholder="请输入查询条件" aria-label="关键词">
            <label id="adjust-quick-search" class="icon icon-search form-tool-searchicon" for="adjust-keyword" title="查询"></label>
        </div>
        <div class="input-group-btn form-tool-searchbtn">
            <button type="button" id="adjust-open-search" class="btn btn-defaul btn-sm">高级查询 <span class="caret"></span></button>
        </div>
    </div>
</div>
<table id="adjust-grid"></table>
<div id="adjust-pager"></div>
<div id="adjust-search-dialog" style="display:none;overflow:auto">
    <form id="adjust-search" style="padding:10px">
        <table class="form_commonTable">
            <tbody>
                <tr>
                    <th><label for="adjust-party-name">党支部名称</label></th>
                    <td><input id="adjust-party-name" name="PARTY_NAME" class="form-control input-sm"></td>
                    <th><label for="adjust-meeting-name">支委会记录</label></th>
                    <td><input id="adjust-meeting-name" name="MEETING_NAME" class="form-control input-sm"></td>
                </tr>
                <tr>
                    <th><label for="adjust-date-begin">会议日期起</label></th>
                    <td><input id="adjust-date-begin" name="MEETING_DATE_BEGIN" class="form-control input-sm date-picker" placeholder="yyyy-MM-dd"></td>
                    <th><label for="adjust-date-end">会议日期止</label></th>
                    <td><input id="adjust-date-end" name="MEETING_DATE_END" class="form-control input-sm date-picker" placeholder="yyyy-MM-dd"></td>
                </tr>
                <tr>
                    <th><label for="adjust-state">流程状态</label></th>
                    <td colspan="3">
                        <select id="adjust-state" name="state" class="form-control input-sm">
                            <option value="">全部</option><option value="draft">拟稿中</option><option value="active">流转中</option>
                            <option value="ended">已完成</option><option value="terminated">已终止</option><option value="suspended">已挂起</option>
                        </select>
                    </td>
                </tr>
            </tbody>
        </table>
    </form>
</div>
<jsp:include page="/avicit/platform6/h5component/common/h5uiinclude-js.jsp"><jsp:param name="importlibs" value="common,table,form"/></jsp:include>
<script src="avicit/pb/partygroupadjust/group-adjust-list.js?v=20261203-2"></script>
</body>
</html>
