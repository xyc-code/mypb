(function (window, $) {
    'use strict';
    var busy = false;

    function showUnknownResult() {
        layer.alert('未能确认发起结果，可能已有记录发起成功。请刷新列表核对后再操作。');
    }

    window.grsxndbgStartSelected = function (gridId, button) {
        if (busy) { return; }
        var grid = $(document.getElementById(gridId));
        if (!grid.length) { layer.alert('未找到年度报告列表，请检查按钮绑定。'); return; }
        var selected = grid.jqGrid('getGridParam', 'selarrrow') || [];
        if (grid.jqGrid('getGridParam', 'multiselect') === false) {
            var rowId = grid.jqGrid('getGridParam', 'selrow');
            selected = rowId ? [rowId] : [];
        }
        if (!selected.length) { layer.msg('请选择需要发起的数据'); return; }

        var ids = [];
        for (var i = 0; i < selected.length; i++) {
            var row = grid.jqGrid('getRowData', selected[i]);
            if (!row || !row.ID) { layer.alert('请检查列表是否包含主表 ID 列。'); return; }
            if ($.inArray(row.ID, ids) === -1) { ids.push(row.ID); }
        }
        busy = true;
        $(button).prop('disabled', true).attr('aria-disabled', 'true');
        $.ajax({
            url: 'platform/avicit/pb/grsxndbg/start',
            type: 'POST',
            contentType: 'application/json; charset=UTF-8',
            dataType: 'json',
            data: JSON.stringify(ids),
            success: function (result) {
                if (!result || !$.isArray(result.results) || result.successCount + result.failureCount !== ids.length) {
                    showUnknownResult();
                    return;
                }
                if (!result.failureCount) {
                    layer.alert('成功发起 ' + result.successCount + ' 条个人事项年度报告。');
                    return;
                }
                var message = '成功发起 ' + result.successCount + ' 条，失败 ' + result.failureCount + ' 条。';
                $.each(result.results, function (_, item) {
                    if (!item.success) {
                        message += '<br>' + $('<span>').text(item.id + '：' + item.message).html();
                    }
                });
                layer.alert(message);
            },
            error: showUnknownResult,
            complete: function () {
                busy = false;
                $(button).prop('disabled', false).removeAttr('aria-disabled');
                grid.trigger('reloadGrid');
            }
        });
    };
}(window, jQuery));
