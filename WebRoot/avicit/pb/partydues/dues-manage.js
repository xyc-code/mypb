(function ($) {
    'use strict';
    var base = 'platform/avicit/pb/partydues/', grid = $('#dues-grid'), query = {}, busy = false;
    var members = $('#dues-members'), selected = null, detailRequest = null, searchDialog = null;
    var states = {draft: '未发起', active: '流转中', ended: '已完成', suspended: '挂起', terminated: '已终止'};
    function escape(value) { return $('<span>').text(value == null ? '' : String(value)).html(); }
    function lock(value) { busy = value; $('#dues-toolbar button,#dues-search :input').prop('disabled', value); }
    function resize() {
        var width = Math.max(0, $('#dues-list').width() - 2), minWidth = 0;
        $.each(grid.jqGrid('getGridParam', 'colModel'), function (_, column) {
            if (!column.hidden) minWidth += column.widthOrg || column.width;
        });
        grid.jqGrid('setGridWidth', Math.max(width, minWidth), true);
        if (width < minWidth) grid.jqGrid('setGridWidth', width, false);
        if (members[0].grid) {
            members.jqGrid('setGridWidth', Math.max(0, $('#dues-detail-grid').width() - 2));
        }
        var mainBody = $('#gview_dues-grid .ui-jqgrid-bdiv');
        var detailBody = $('#gview_dues-members .ui-jqgrid-bdiv');
        var chromeHeight = $('#dues-list').outerHeight(true) - mainBody.height()
            + $('#dues-detail').outerHeight(true) - detailBody.height();
        var height = Math.max(100, Math.floor($(window).height() - $('#dues-list').offset().top - chromeHeight));
        var mainHeight = Math.floor(height / 2);
        grid.jqGrid('setGridHeight', mainHeight);
        if (members[0].grid) members.jqGrid('setGridHeight', height - mainHeight);
    }
    function clearDetails() {
        selected = null;
        if (detailRequest) { detailRequest.abort(); detailRequest = null; }
        members.jqGrid('clearGridData'); $('#dues-detail-title').text('人员明细（请选择上方记录）');
    }
    function showDetails(id) {
        if (busy || selected === id) return;
        clearDetails(); selected = id; $('#dues-detail-title').text('人员明细（加载中）');
        detailRequest = $.getJSON(base + 'detail', {id: id}).done(function (r) {
            if (selected !== id) return;
            if (!r || !r.ok) { selected = null; $('#dues-detail-title').text('人员明细（加载失败）'); layer.alert(r && r.message || '明细加载失败'); return; }
            $.each(r.items || [], function (_, row) {
                $.each(row, function (key, value) { if (typeof value === 'string') row[key] = $.jgrid.htmlDecode(value); });
                members.jqGrid('addRowData', row.ID, row);
            });
            $('#dues-detail-title').text('人员明细：' + $.jgrid.htmlDecode(r.main.TITLE));
        }).fail(function (_, status) {
            if (status !== 'abort' && selected === id) { selected = null; $('#dues-detail-title').text('人员明细（加载失败，请重新选择）'); }
        });
    }
    function reload(first) { grid.jqGrid('setGridParam', {page: first ? 1 : grid.jqGrid('getGridParam', 'page')}).trigger('reloadGrid'); }
    function results(r, title) {
        var html = '<table class="table table-bordered table-hover"><thead><tr><th>党支部／记录</th><th>结果</th><th>说明</th></tr></thead><tbody>';
        $.each(r.results || [], function (_, row) {
            html += '<tr><td>' + escape(row.partyName || row.id || '未填写党支部') + '</td><td>' + (row.success ? '成功' : '失败') + '</td><td>' + escape(row.message || (row.memberCount != null ? row.memberCount + ' 人' : '已生成组织委员拟稿待办')) + '</td></tr>';
        });
        layer.open({type: 1, title: title + '：成功 ' + r.successCount + ' 条，失败 ' + r.failureCount + ' 条', area: ['80%', '60%'],
            content: html + '</tbody></table>', btn: ['关闭'], yes: function (index) { layer.close(index); }});
    }
    var fields = ['MEMBER_NAME', 'IDENTITY_NO', 'POST_SALARY', 'BASIC_SALARY', 'BONUS', 'SENIORITY_SALARY', 'MEDICAL_INSURANCE', 'LARGE_MEDICAL_INSURANCE', 'PENSION_INSURANCE', 'HOUSING_FUND', 'ENTERPRISE_ANNUITY', 'UNEMPLOYMENT_INSURANCE', 'TAX_BASE', 'INCOME_TAX', 'DUES_BASE', 'PAYABLE_DUES', 'ACTUAL_DUES', 'REMARKS'];
    var labels = ['姓名', '身份证号', '岗位工资', '基础工资', '奖金', '工龄工资', '医疗保险', '大额医疗保险', '养老保险', '公积金', '企业年金', '失业保险', '扣税基数', '个人所得税', '党费基数', '上交党费', '实交党费', '备注'];
    var columns = [];
    $.each(fields, function (i, name) {
        var column = {name: name, label: labels[i], width: i === 1 || i === 17 ? 200 : 110};
        if (name === 'PAYABLE_DUES') { column.formatter = 'number'; column.formatoptions = {decimalPlaces: 2, thousandsSeparator: '', defaultValue: ''}; }
        columns.push(column);
    });
    members.jqGrid({datatype: 'local', colModel: columns, cmTemplate: {sortable: false}, autoencode: true,
        styleUI: 'Bootstrap', autowidth: true, shrinkToFit: false, rowNum: 10000, rownumbers: true,
        multiselect: true, multiboxonly: true, height: 240});
    grid.jqGrid({datatype: function (data) {
        clearDetails();
        lock(true);
        $.getJSON(base + 'list', $.extend({}, query, {page: data.page, size: data.rows})).done(function (r) {
            if (!r || !r.ok) { grid.jqGrid('clearGridData'); layer.alert(r && r.message || '请重新登录'); return; }
            grid[0].addJSONData({rows: r.rows, page: r.page, total: Math.ceil(r.total / r.size), records: r.total});
        }).fail(function () { grid.jqGrid('clearGridData'); layer.alert('查询失败，请重试'); })
          .always(function () { lock(false); $('#load_dues-grid').hide(); resize(); });
    }, cmTemplate: {sortable: false}, colModel: [
        {name: 'ID', key: true, hidden: true},
        {name: 'TITLE', label: '标题', width: 340, formatter: function (v, o, row) {
            var url = row.PROCESS_INSTANCE_ID ? 'platform/bpm/business/detail?id=' + encodeURIComponent(o.rowId) + '&amp;extType=2' : base + 'form?id=' + encodeURIComponent(o.rowId);
            return '<a href="' + url + '" target="_blank" rel="noopener">' + escape(v) + '</a>';
        }},
        {name: 'PARTY_NAME', label: '党支部', width: 220},
        {name: 'DUES_YEAR', label: '年份', width: 70}, {name: 'DUES_MONTH', label: '月份', width: 60},
        {name: 'MEMBER_COUNT', label: '人数', width: 65}, {name: 'OFFICER_NAME', label: '拟稿人', width: 100},
        {name: 'DISPLAY_STATE', label: '流程状态', width: 90, formatter: function (v) { return escape(states[v] || v); }},
        {name: 'PROCESS_NODES', label: '当前节点', width: 150}, {name: 'PROCESS_HANDLERS', label: '处理人', width: 100}
    ], jsonReader: {root: 'rows', page: 'page', total: 'total', records: 'records', repeatitems: false, id: 'ID'},
    autoencode: true, styleUI: 'Bootstrap', autowidth: true, shrinkToFit: false, height: 400,
    rowNum: 20, rowList: [10, 20, 50, 100], pager: '#dues-pager', viewrecords: true,
    multiselect: true, multiboxonly: true, toolbar: [true, 'top'],
    beforeSelectRow: function () { return !busy; }, onPaging: function () { if (busy) return 'stop'; },
    onCellSelect: function (id) { showDetails(id); }, onSelectRow: function (id) { showDetails(id); }
    });
    $('#t_dues-grid').append($('#dues-toolbar')); $(window).on('resize.dues', resize); resize();
    $('#dues-advanced').on('click', function () {
        if (busy || searchDialog !== null) return;
        $('#dues-party').val(query.partyName || ''); $('#dues-year').val(query.year || ''); $('#dues-month').val(query.month || '');
        var button = $(this), width = Math.min(440, $(window).width() - 20);
        layer.config({extend: 'skin/layer-bootstrap.css'});
        searchDialog = layer.open({type: 1, shift: 5, title: false, scrollbar: false, move: false,
            skin: 'dues-query-dialog', area: [width + 'px', 'auto'],
            offset: [(button.offset().top + button.outerHeight(true)) + 'px', Math.max(0, button.offset().left + button.outerWidth() - width) + 'px'],
            closeBtn: 0, shadeClose: true, btn: ['查询', '清空', '取消'], content: $('#dues-search-panel'),
            success: function (layero, index) {
                $('<div class="serachLabel"><span>高级查询</span><span class="caret"></span></div>')
                    .appendTo(layero).css('width', button.innerWidth() + 'px').on('click', function () { layer.close(index); });
            },
            yes: function () { if (!busy) $('#dues-search').submit(); },
            btn2: function () {
                if (!busy) { $('#dues-search')[0].reset(); query = {}; reload(true); }
                return false;
            },
            end: function () { $('#dues-search-panel').hide(); searchDialog = null; }});
    });
    $('#dues-search').on('submit', function () {
        if (busy) return;
        query = {partyName: $('#dues-party').val(), year: $('#dues-year').val(), month: $('#dues-month').val()};
        if (searchDialog !== null) layer.close(searchDialog);
        reload(true);
    });
    $('#dues-manual').on('click', function () { if (!busy) window.location.href = base + 'add'; });
    $('#dues-export').on('click', function () {
        if (busy) return;
        var now = new Date(), months = '', month = Number(query.month) || now.getMonth() + 1;
        for (var m = 1; m <= 12; m++) months += '<option value="' + m + '"' + (m === month ? ' selected' : '') + '>' + m + '月</option>';
        layer.open({type: 1, title: '导出党费计算数据', skin: 'dues-export-dialog', area: [Math.min(400, $(window).width() - 20) + 'px', 'auto'],
            content: '<form id="dues-export-form"><table class="form_commonTable"><tr><th><label for="dues-export-year">年份</label></th><td><input id="dues-export-year" class="form-control input-sm" type="number" min="1" max="9999" value="' + (Number(query.year) || now.getFullYear()) + '"></td></tr><tr><th><label for="dues-export-month">月份</label></th><td><select id="dues-export-month" class="form-control input-sm">' + months + '</select></td></tr></table></form>',
            btn: ['导出', '取消'], yes: function (index) {
                if (busy) return;
                var year = Number($('#dues-export-year').val()), month = Number($('#dues-export-month').val());
                if (!Number.isInteger(year) || year < 1 || year > 9999) { layer.msg('请选择有效年份和月份'); return; }
                lock(true); $('#dues-export-form :input').prop('disabled', true);
                fetch(base + 'export?year=' + year + '&month=' + month, {credentials: 'same-origin'}).then(function (response) {
                    if ((response.headers.get('Content-Type') || '').indexOf('application/json') >= 0)
                        return response.json().then(function (r) { throw new Error(r.message || '导出失败'); });
                    if (!response.ok || (response.headers.get('Content-Type') || '').indexOf('spreadsheetml.sheet') < 0) throw new Error('导出失败，请刷新后重试');
                    return response.blob();
                }).then(function (blob) {
                    var url = URL.createObjectURL(blob), link = document.createElement('a');
                    link.href = url; link.download = '党费计算-' + year + '年' + month + '月.xlsx';
                    document.body.appendChild(link); link.click(); link.remove(); setTimeout(function () { URL.revokeObjectURL(url); }, 1000);
                    layer.close(index);
                }).catch(function (error) { layer.alert(error.message || '导出失败'); }).then(function () {
                    lock(false); $('#dues-export-form :input').prop('disabled', false);
                });
            }, cancel: function () { return !busy; }, btn2: function () { return !busy; }});
    });
    $('#dues-delete').on('click', function () {
        if (busy) return;
        var ids = grid.jqGrid('getGridParam', 'selarrrow').slice();
        if (!ids.length) { layer.msg('请先勾选需要删除的数据'); return; }
        layer.confirm('确认删除所选数据及人员明细？拟稿中的流程数据将一并删除；阅知中的流程不可删除。', {icon: 3, title: '删除党费计算'}, function (index) {
            layer.close(index); if (busy) return; lock(true);
            $.post(base + 'delete', {ids: JSON.stringify(ids)}, null, 'json').done(function (r) {
                if (r && r.ok) results(r, '删除结果'); else layer.alert(r && r.message || '删除失败');
            }).fail(function () { layer.alert('请求未完成，请刷新核对删除结果'); })
              .always(function () { lock(false); reload(true); });
        });
    });
    $('#dues-start').on('click', function () {
        if (busy) return; var ids = grid.jqGrid('getGridParam', 'selarrrow').slice();
        if (!ids.length) { layer.msg('请先勾选数据'); return; }
        lock(true);
        $.post(base + 'start', {ids: JSON.stringify(ids)}, null, 'json').done(function (r) {
            if (r && r.ok) results(r, '批量发起结果'); else layer.alert(r && r.message || '发起失败，请刷新核对结果');
        }).fail(function () { layer.alert('请求未完成，请刷新核对发起结果'); })
          .always(function () { lock(false); reload(); });
    });
    $('#dues-import').on('click', function () {
        if (busy) return;
        var now = new Date(), months = '';
        for (var m = 1; m <= 12; m++) months += '<option value="' + m + '"' + (m === now.getMonth() + 1 ? ' selected' : '') + '>' + m + '月</option>';
        layer.open({type: 1, title: '导入党费计算数据', area: ['520px', '300px'],
            content: '<form id="dues-import-form"><table class="form_commonTable"><tr><th><label for="dues-import-year">年份</label></th><td><input id="dues-import-year" class="form-control input-sm" type="number" min="1" max="9999" value="' + now.getFullYear() + '"></td></tr><tr><th><label for="dues-import-month">月份</label></th><td><select id="dues-import-month" class="form-control input-sm">' + months + '</select></td></tr><tr><th><label for="dues-import-file">Excel文件</label></th><td><input id="dues-import-file" type="file" accept=".xlsx,.xls"></td></tr></table></form>',
            btn: ['导入', '取消'], yes: function (index) {
                if (busy) return;
                var file = $('#dues-import-file')[0].files[0], year = Number($('#dues-import-year').val());
                if (!file || !Number.isInteger(year) || year < 1 || year > 9999) { layer.msg('请选择有效年份、月份和文件'); return; }
                var data = new FormData(); data.append('file', file); data.append('year', year); data.append('month', $('#dues-import-month').val());
                lock(true); $('#dues-import-form :input').prop('disabled', true);
                $.ajax({url: base + 'import', type: 'POST', data: data, processData: false, contentType: false, dataType: 'json'})
                    .done(function (r) { if (r && r.ok) { layer.close(index); results(r, '导入结果'); } else layer.alert(r && r.message || '导入失败'); })
                    .fail(function () { layer.alert('请求未完成，请先刷新列表核对导入结果'); })
                    .always(function () { lock(false); $('#dues-import-form :input').prop('disabled', false); reload(true); });
            }, cancel: function () { return !busy; }, btn2: function () { return !busy; }});
    });
}(jQuery));
