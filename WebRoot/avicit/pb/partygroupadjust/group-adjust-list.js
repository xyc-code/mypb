(function ($) {
    'use strict';
    var base = 'platform/avicit/pb/partygroupadjust/';
    var labels = {create: '成立', appoint: '新任', cancel: '取消', draft: '拟稿中', active: '流转中',
        ended: '已完成', terminated: '已终止', suspended: '已挂起'};
    var filters = {};
    var grid = $('#adjust-grid');
    function open(row) {
        var url = row.PROCESS_INSTANCE_ID ? 'platform/bpm/business/detail?extType=2&id=' : base + 'form?id=';
        openWindow(row.PROCESS_INSTANCE_ID ? '流程详细' : '详情', url + encodeURIComponent(row.ID));
    }
    function openWindow(title, url) {
        layer.open({type: 2, area: ['100%', '100%'], title: title, skin: 'bs-modal',
            maxmin: false, content: url, end: function () { grid.trigger('reloadGrid'); }});
    }
    function action(value) { return labels[value] || ''; }
    grid.jqGrid({
        url: base + 'list',
        datatype: 'json',
        autoencode: true,
        autowidth: true,
        height: 240,
        multiselect: true,
        altRows: true,
        styleUI: 'Bootstrap',
        rowNum: 20,
        rowList: [20, 50, 100],
        pager: '#adjust-pager',
        viewrecords: true,
        jsonReader: {repeatitems: false, id: 'ID'},
        colModel: [
            {name: 'ID', hidden: true, key: true},
            {name: 'PROCESS_INSTANCE_ID', hidden: true},
            {name: 'PARTY_NAME', label: '党支部名称', width: 220, sortable: false, formatter: function (value) {
                return $('<a class="adjust-detail" href="#"></a>').text(value || '').prop('outerHTML');
            }},
            {name: 'MEETING_NAME', label: '支委会记录', width: 210, sortable: false},
            {name: 'MEETING_DATE', label: '召开时间', width: 100, sortable: false},
            {name: 'GROUP_ACTION', label: '调整党小组', width: 100, sortable: false, formatter: action},
            {name: 'LEADER_ACTION', label: '调整党小组长', width: 110, sortable: false, formatter: action},
            {name: 'CREATED_AT', label: '拟稿时间', width: 100, sortable: false, formatter: function (value) {
                return (value || '').slice(0, 10);
            }},
            {name: 'DRAFTER_NAME', label: '拟稿人', width: 105, sortable: false},
            {name: 'ACTIVITYALIAS_', label: '流程当前步骤', width: 135, sortable: false},
            {name: 'ADJUST_STATE', label: '流程状态', width: 95, sortable: false, formatter: action,
                cellattr: function (_, __, row) { return ' data-state="' + row.ADJUST_STATE + '"'; },
                unformat: function (_, __, cell) { return $(cell).attr('data-state'); }},
            {name: 'ASSIGNEENAMES_', label: '流程当前处理人', width: 135, sortable: false},
            {name: 'FLOW_DETAIL', label: '流程详细', align: 'center', width: 75, sortable: false,
                formatter: function (_, __, row) {
                    return row.PROCESS_INSTANCE_ID ? '<a href="#" class="adjust-detail" aria-label="流程详细" title="流程详细"><span class="glyphicon glyphicon-pencil"></span></a>' : '';
                }}
        ],
        beforeProcessing: function (data) {
            if (data.ok === false) {
                layer.alert(data.message);
                return false;
            }
        },
        loadError: function () { layer.msg('列表加载失败，请刷新重试'); },
        ondblClickRow: function (id) { open(grid.jqGrid('getRowData', id)); }
    });
    function resize() {
        var width = document.documentElement.clientWidth;
        var height = document.documentElement.clientHeight;
        var gridBox = grid.closest('.ui-jqgrid');
        grid.jqGrid('setGridWidth', width - 2);
        var controlsHeight = gridBox.outerHeight() - grid.closest('.ui-jqgrid-bdiv').outerHeight();
        grid.jqGrid('setGridHeight', Math.max(120, height - $('#tableToolbar').outerHeight() - controlsHeight - 4));
    }
    $(window).on('resize', resize);
    resize();
    grid.on('click', '.adjust-detail', function (event) {
        event.preventDefault();
        open(grid.jqGrid('getRowData', $(this).closest('tr').attr('id')));
    });
    function search(filtersToApply) {
        filters = filtersToApply;
        grid.jqGrid('setGridParam', {page: 1});
        grid[0].p.postData = $.extend({}, filters);
        grid.trigger('reloadGrid');
    }
    function quickSearch() { search({keyword: $('#adjust-keyword').val()}); }
    $('#adjust-quick-search').on('click', quickSearch);
    $('#adjust-keyword').on('keydown', function (event) {
        if (event.which === 13) { event.preventDefault(); quickSearch(); }
    });
    $('.date-picker').datepicker({dateFormat: 'yy-mm-dd'});
    $('#adjust-open-search').on('click', function () {
        layer.open({type: 1, title: '高级查询', skin: 'bs-modal', area: ['650px', '245px'],
            content: $('#adjust-search-dialog'), btn: ['查询', '重置'], yes: function (index) {
                var values = {};
                $('#adjust-search').serializeArray().forEach(function (entry) { values[entry.name] = entry.value; });
                if (values.MEETING_DATE_BEGIN && values.MEETING_DATE_END && values.MEETING_DATE_BEGIN > values.MEETING_DATE_END) {
                    layer.msg('会议开始日期不能晚于结束日期');
                    return;
                }
                $('#adjust-keyword').val('');
                search(values);
                layer.close(index);
            }, btn2: function () {
                $('#adjust-search')[0].reset();
                return false;
            }});
    });
    $('#adjust-search').on('submit', function (event) {
        event.preventDefault();
        $(this).closest('.layui-layer').find('.layui-layer-btn0').click();
    });
    $('#adjust-add').on('click', function () { openWindow('发起流程', base + 'edit'); });
    $('#adjust-delete').on('click', function () {
        var ids = grid.jqGrid('getGridParam', 'selarrrow').slice();
        if (!ids.length) { layer.msg('请选择要删除的记录'); return; }
        if (ids.some(function (id) { return grid.jqGrid('getCell', id, 'ADJUST_STATE') !== 'draft'; })) {
            layer.msg('只能删除拟稿中的数据');
            return;
        }
        layer.confirm('确认删除选中的申请及关联流程记录？', {icon: 3, title: '提示'}, function (index) {
            layer.close(index);
            $.ajax({url: base + 'delete', type: 'POST', dataType: 'json', data: {ids: ids.join(',')}})
                .done(function (response) {
                    if (!response.ok) { layer.alert(response.message); return; }
                    grid.trigger('reloadGrid');
                    layer.msg('删除成功');
                }).fail(function () { layer.alert('删除请求失败，请刷新后重试'); });
        });
    });
    $('#adjust-export').on('click', function () { window.location.href = base + 'export?' + $.param(filters); });
}(jQuery));
