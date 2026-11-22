<%@ page language="java" contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ page import="avicit.platform6.commons.utils.ViewUtil" %>
<!DOCTYPE html><html lang="zh-CN"><head>
<meta charset="UTF-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<base href="<%=ViewUtil.getRequestPath(request)%>"><title>党费计算</title>
<jsp:include page="/avicit/platform6/h5component/common/h5uiinclude-css.jsp"><jsp:param name="importlibs" value="common,table,form"/></jsp:include>
<style>
#dues-list, #dues-detail-grid { width: 100%; max-width: 100%; min-width: 0; overflow: hidden; }
#dues-list .ui-jqgrid-bdiv, #dues-detail-grid .ui-jqgrid-bdiv { overflow-x: auto; }
#dues-list .ui-jqgrid-bdiv::-webkit-scrollbar:horizontal,
#dues-detail-grid .ui-jqgrid-bdiv::-webkit-scrollbar:horizontal { height: 14px; }
#dues-list .ui-jqgrid-bdiv::-webkit-scrollbar-track:horizontal,
#dues-detail-grid .ui-jqgrid-bdiv::-webkit-scrollbar-track:horizontal { background: #e8edf2; }
#dues-list .ui-jqgrid-bdiv::-webkit-scrollbar-thumb:horizontal,
#dues-detail-grid .ui-jqgrid-bdiv::-webkit-scrollbar-thumb:horizontal { background: #667789; border-radius: 7px; }
.dues-query-dialog #dues-search, .dues-export-dialog #dues-export-form { padding: 12px 18px; }
.dues-query-dialog .form_commonTable, .dues-export-dialog .form_commonTable { width: 100%; table-layout: fixed; }
.dues-query-dialog .form_commonTable th, .dues-export-dialog .form_commonTable th { width: 64px; padding: 6px 10px 6px 0; }
.dues-query-dialog .form_commonTable td, .dues-export-dialog .form_commonTable td { padding: 6px 0; }
</style>
</head><body>
<div id="dues-search-panel" style="overflow:auto;display:none"><form id="dues-search" onsubmit="return false"><table class="form_commonTable">
<tr><th><label for="dues-party">党支部</label></th><td><input id="dues-party" class="form-control input-sm" type="text"></td></tr>
<tr><th><label for="dues-year">年份</label></th><td><input id="dues-year" class="form-control input-sm" type="number" min="1" max="9999"></td></tr>
<tr><th><label for="dues-month">月份</label></th><td><select id="dues-month" class="form-control input-sm"><option value="">全部</option><% for(int m=1;m<=12;m++){ %><option value="<%=m%>"><%=m%>月</option><% } %></select></td></tr>
</table></form></div>
<div id="dues-list"><div id="dues-toolbar" class="toolbar"><div class="toolbar-left">
<button id="dues-manual" type="button" class="btn btn-primary form-tool-btn btn-sm typeb"><i class="fa fa-plus"></i> 手动发起</button>
<button id="dues-import" type="button" class="btn btn-primary form-tool-btn btn-sm typeb"><i class="fa fa-upload"></i> 导入</button>
<a href="platform/avicit/pb/partydues/template" class="btn btn-primary form-tool-btn btn-sm"><i class="fa fa-download"></i> 下载模板</a>
<button id="dues-start" type="button" class="btn btn-primary form-tool-btn btn-sm typeb"><i class="fa fa-send-o"></i> 批量发起</button>
<button id="dues-delete" type="button" class="btn btn-primary form-tool-btn btn-sm"><i class="fa fa-trash-o"></i> 删除</button>
<button id="dues-export" type="button" class="btn btn-primary form-tool-btn btn-sm typeb"><i class="fa fa-download"></i> 导出</button>
</div><div class="toolbar-right"><div class="input-group-btn form-tool-searchbtn"><button id="dues-advanced" type="button" class="btn btn-default btn-sm">高级查询 <span class="caret"></span></button></div></div></div><table id="dues-grid"></table><div id="dues-pager"></div></div>
<div id="dues-detail" class="panel panel-default"><div id="dues-detail-title" class="panel-heading">人员明细（请选择上方记录）</div><div id="dues-detail-grid"><table id="dues-members"></table></div></div>
<jsp:include page="/avicit/platform6/h5component/common/h5uiinclude-js.jsp"><jsp:param name="importlibs" value="common,table,form"/></jsp:include>
<script src="avicit/platform6/bpmreform/bpmcommon/flowUtils.js"></script>
<script src="avicit/pb/partydues/dues-manage.js?v=20261120-3"></script>
</body></html>
