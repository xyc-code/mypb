(function ($) {
    'use strict';
    var base = 'platform/avicit/pb/partygroupadjust/';
    var form = $('#group-adjust-form');
    var branch = $('#party-id');
    var branchLocked = false;
    var meeting = $('#meeting-id');
    var date = $('#meeting-date');
    var groupAction = $('#group-action');
    var leaderAction = $('#leader-action');
    var rows = JSON.parse($('#existing-details').val());
    var grid = $('#adjust-items');
    var editable = branch.is('select');
    grid.jqGrid({
        datatype: 'local',
        data: editable ? [] : rows,
        autoencode: true,
        toolbar: editable ? [true, 'top'] : [false, 'top'],
        styleUI: 'Bootstrap',
        height: 150,
        rowNum: 10000,
        altRows: true,
        scrollOffset: 20,
        multiselect: editable,
        multiboxonly: true,
        autowidth: true,
        pager: '#adjust-items-pager',
        pagerpos: 'left',
        viewrecords: true,
        colModel: [
            {name: 'GROUP_NAME', label: '党小组名称', width: 140, sortable: false},
            {name: 'LEADER_NAME', label: '党小组长姓名', width: 140, sortable: false},
            {name: 'MEMBER_COUNT', label: '本党小组人数', width: 105, sortable: false, align: 'center'},
            {name: 'LEADER_JOB', label: '党小组长职务', width: 125, sortable: false},
            {name: 'DEPARTMENT_NAME', label: '所在科室（班组）', width: 140, sortable: false},
            {name: 'PARTY_YEARS', label: '党小组长党龄', width: 105, sortable: false, align: 'center'},
            {name: 'REASON', label: '调整原因', width: 160, sortable: false}
        ]
    });
    if (editable) $('#adjust-items-toolbar').appendTo('#t_adjust-items');
    var empty = $('<div class="no_data" style="margin-top:30px">')
        .append('<img style="width:78px" src="static/images/platform/eform/no-data.png" alt=""><p>暂无记录</p>')
        .appendTo(grid.closest('.ui-jqgrid-bdiv')).toggle(!rows.length);
    function resizeGrid() {
        var width = $('#adjust-items-control').width();
        if (width > 0) grid.jqGrid('setGridWidth', width);
    }
    function updateEmptyState() {
        empty.toggle(!rows.length);
        $('#adjust-items-pager_left').toggle(!!rows.length);
    }
    updateEmptyState();
    $(window).on('resize', resizeGrid);
    if (window.ResizeObserver) {
        new window.ResizeObserver(resizeGrid).observe($('#adjust-items-control')[0]);
    }
    resizeGrid();
    function closeDialog() {
        if (window.parent !== window && window.parent.layer) {
            var index = window.parent.layer.getFrameIndex(window.name);
            if (index != null) {
                window.parent.layer.close(index);
                return true;
            }
        }
        return false;
    }
    $('#back-adjust').on('click', function (event) {
        if (closeDialog()) event.preventDefault();
    });
    if (!editable) return;

    var options = {groups: [], meetings: []};
    var leaders = {};
    var ready = false;
    var busy = false;

    function api(path, settings) {
        return $.ajax($.extend({url: base + path, dataType: 'json'}, settings))
            .then(function (response) {
                if (response.ok) return response;
                layer.alert(response.message || '操作失败');
                return $.Deferred().reject().promise();
            }, function (xhr, status) {
                if (status !== 'abort') layer.alert('请求失败，请刷新后重试');
                return $.Deferred().reject().promise();
            });
    }

    function fill(select, choices, idKey, caption, selected, placeholder) {
        select.empty().append($('<option>').val('').text(placeholder));
        choices.forEach(function (choice) { select.append($('<option>').val(choice[idKey]).text(caption(choice))); });
        select.val(selected || '');
        if (select.val() === null && selected) {
            select.append($('<option>').val(selected).text('原选项已不可用')).val(selected);
        }
    }

    function lookup(choices, id) {
        for (var index = 0; index < choices.length; index++) if (choices[index].ID === id) return choices[index];
        return {};
    }

    function render() {
        grid.jqGrid('clearGridData')
            .jqGrid('setGridParam', {data: rows.map(function (_, index) { return {id: 'adjust-detail-' + index}; })})
            .trigger('reloadGrid', [{page: 1}]);
        updateEmptyState();
        var create = groupAction.val() === 'create';
        var appoint = leaderAction.val() === 'appoint';
        var cancel = !groupAction.val() && leaderAction.val() === 'cancel';

        function input(row, key, label, active, attributes) {
            return $('<input class="form-control input-sm">').attr($.extend({'aria-label': label}, attributes))
                .val(row[key] == null ? '' : row[key]).prop('disabled', !active)
                .on('input', function () { row[key] = $(this).val(); });
        }

        rows.forEach(function (row, index) {
            var rowId = 'adjust-detail-' + index;
            var cells = grid.find('#' + rowId).children('td').slice(1);
            var position = 0;
            function appendCell(child) { cells.eq(position++).empty().append(child); }
            if (create) {
                appendCell(input(row, 'GROUP_NAME', '党小组名称', true, {maxlength: 300}));
            } else {
                var group = $('<select class="form-control input-sm" aria-label="党小组名称">');
                fill(group, options.groups, 'ID', function (choice) { return choice.PARTY_NAME; }, row.GROUP_ID, '请选择党小组');
                group.on('change', function () {
                    row.GROUP_ID = $(this).val();
                    var selected = lookup(options.groups, row.GROUP_ID);
                    row.GROUP_NAME = selected.PARTY_NAME || '';
                    if (selected.ID) row.MEMBER_COUNT = selected.MEMBER_COUNT;
                    if (cancel) {
                        row.LEADER_ID = '';
                        row.LEADER_NAME = '';
                        loadLeaders(row);
                    }
                    render();
                });
                appendCell(group);
            }

            if (appoint) {
                var personId = 'leader-id-' + index;
                var personName = 'leader-name-' + index;
                var nameInput = $('<input class="form-control" readonly aria-label="党小组长姓名" placeholder="请选择用户">')
                    .attr('id', personName).val(row.LEADER_NAME || '');
                var userButton = $('<span class="input-group-addon" role="button" tabindex="0" aria-label="选择党小组长"><i class="glyphicon glyphicon-user"></i></span>');
                userButton.on('click keydown', function (event) {
                    if (event.type === 'keydown' && event.which !== 13 && event.which !== 32) return;
                    event.preventDefault();
                    new H5CommonSelect({type: 'userSelect', idFiled: personId, textFiled: personName, selectModel: 'single',
                        callBack: function (selected) {
                            if (!selected.userids) { render(); return; }
                            api('leader', {data: {id: selected.userids}}).done(function (response) {
                                var person = response.leader;
                                row.LEADER_ID = person.ID;
                                row.LEADER_NAME = person.LEADER_NAME;
                                row.EMPLOYEE_CODE = person.EMPLOYEE_CODE;
                                row.DEPARTMENT_NAME = person.DEPARTMENT_NAME || '';
                                row.PARTY_YEARS = person.PARTY_YEARS || '';
                                render();
                            }).fail(render);
                        }});
                });
                appendCell($('<div class="input-group input-group-sm">')
                    .append($('<input type="hidden">').attr('id', personId).val(row.LEADER_ID || ''), nameInput, userButton));
            } else if (cancel) {
                var people = leaders[row.GROUP_ID] || [];
                var person = $('<select class="form-control input-sm" aria-label="党小组长姓名">');
                fill(person, people, 'ID', function (choice) {
                    return choice.LEADER_NAME + (choice.EMPLOYEE_CODE ? '（' + choice.EMPLOYEE_CODE + '）' : '');
                }, row.LEADER_ID, '请选择组长');
                person.on('change', function () {
                    row.LEADER_ID = $(this).val();
                    var selected = lookup(people, row.LEADER_ID);
                    row.LEADER_NAME = selected.LEADER_NAME || '';
                    row.EMPLOYEE_CODE = selected.EMPLOYEE_CODE || '';
                    render();
                });
                appendCell(person);
            } else {
                appendCell(input(row, 'LEADER_NAME', '党小组长姓名', false));
            }
            appendCell(input(row, 'MEMBER_COUNT', '本党小组人数', true, {type: 'number', min: 0, max: 99999999, step: 1}));
            appendCell(input(row, 'LEADER_JOB', '党小组长职务', true, {maxlength: 255}));
            appendCell(input(row, 'DEPARTMENT_NAME', '所在科室（班组）', true, {maxlength: 255}));
            appendCell(input(row, 'PARTY_YEARS', '党小组长党龄', true, {maxlength: 50}));
            appendCell(input(row, 'REASON', '调整原因', true, {placeholder: '例如：工作需要', maxlength: 1000}));
        });
    }

    function loadLeaders(row) {
        var group = row.GROUP_ID;
        if (!group || leaders[group]) return;
        api('leaders', {data: {group: group}}).done(function (response) {
            leaders[group] = response.leaders;
            if (row.GROUP_ID === group && !row.LEADER_ID && response.leaders.length === 1) {
                row.LEADER_ID = response.leaders[0].ID;
                row.LEADER_NAME = response.leaders[0].LEADER_NAME;
            }
            render();
        });
    }

    var meetingName = $('#meeting-name');
    var meetingDialog = $('#meeting-dialog');
    var meetingGrid = $('#meeting-grid');
    var meetingKeyword = $('#meeting-keyword');

    function setMeeting(selected) {
        meeting.val(selected.ID || '');
        meetingName.val(selected.ID ? selected.MEET_NAME || '支部委员会' : '');
        date.val(selected.MEETING_DATE || '').prop('readonly', !!selected.ID);
    }

    function searchMeetings() {
        var keyword = $.trim(meetingKeyword.val()).toLowerCase();
        var matches = options.meetings.filter(function (record) {
            return [record.MEET_NAME || '支部委员会', record.PARTY_NAME, record.MEETING_DATE].some(function (value) {
                return String(value || '').toLowerCase().indexOf(keyword) !== -1;
            });
        });
        meetingGrid.jqGrid('clearGridData').jqGrid('setGridParam', {data: matches, page: 1})
            .trigger('reloadGrid', [{page: 1}]);
        if (meeting.val()) meetingGrid.jqGrid('setSelection', meeting.val(), false);
    }

    function confirmMeeting(index, id) {
        if (!id) { layer.msg('请选择一条支委会记录'); return; }
        setMeeting(lookup(options.meetings, id));
        layer.close(index);
    }

    $('#choose-meeting,#meeting-name').on('click keydown', function (event) {
        if (event.type === 'keydown' && event.which !== 13 && event.which !== 32) return;
        event.preventDefault();
        if (busy) return;
        if (!branch.val()) { layer.msg('请先选择党支部'); return; }
        if (!ready) { layer.msg('正在加载支委会记录，请稍后重试'); return; }
        var dialogWidth = Math.min(1000, document.documentElement.clientWidth - 24);
        var dialogHeight = Math.min(650, document.documentElement.clientHeight - 24);
        layer.open({
            type: 1, title: '选择支委会记录', skin: 'bs-modal', area: [dialogWidth + 'px', dialogHeight + 'px'],
            content: meetingDialog, btn: ['确定', '取消', '清除选择'],
            success: function (dialog, index) {
                meetingKeyword.val('');
                if (!meetingGrid[0].grid) {
                    meetingGrid.jqGrid({
                        datatype: 'local', styleUI: 'Bootstrap', autoencode: true, altRows: true,
                        rowNum: 15, rowList: [10, 15, 30, 50], pager: '#meeting-pager', pagerpos: 'left', viewrecords: true,
                        localReader: {id: 'ID'},
                        colModel: [
                            {name: 'MEET_NAME', label: '会议名称', width: 285},
                            {name: 'PARTY_NAME', label: '党组织', width: 225},
                            {name: 'MEETING_DATE', label: '会议日期', width: 115, align: 'center'}
                        ]
                    });
                }
                var content = dialog.find('.layui-layer-content');
                var gridBox = meetingGrid.closest('.ui-jqgrid');
                var otherHeight = meetingDialog.children('.toolbar').outerHeight(true)
                    + gridBox.find('.ui-jqgrid-hdiv').outerHeight(true) + $('#meeting-pager').outerHeight(true);
                meetingGrid.jqGrid('setGridWidth', content.width() - 2);
                meetingGrid.jqGrid('setGridHeight', Math.max(100, content.height() - otherHeight - 8));
                // Replace the handler on each open so it closes this dialog.
                meetingGrid.jqGrid('setGridParam', {ondblClickRow: function (id) { confirmMeeting(index, id); }});
                searchMeetings();
                meetingKeyword.focus();
            },
            yes: function (index) { confirmMeeting(index, meetingGrid.jqGrid('getGridParam', 'selrow')); },
            btn3: function () { if (meeting.val()) setMeeting({}); }
        });
    });
    $('#search-meetings').on('click', searchMeetings);
    meetingKeyword.on('keydown', function (event) {
        if (event.which === 13) { event.preventDefault(); searchMeetings(); }
    });

    function loadOptions(selectedMeeting) {
        var selectedBranch = branch.val();
        ready = false;
        if (!selectedBranch) {
            options = {groups: [], meetings: []};
            ready = true;
            render();
            return;
        }
        api('options', {data: {branch: selectedBranch}}).done(function (response) {
            if (branch.val() !== selectedBranch) return;
            options = response;
            var selected = lookup(options.meetings, selectedMeeting);
            if (selected.ID) setMeeting(selected);
            else date.prop('readonly', !!selectedMeeting);
            if (!groupAction.val() && leaderAction.val() === 'cancel') rows.forEach(loadLeaders);
            ready = true;
            render();
        });
    }

    date.datepicker({dateFormat: 'yy-mm-dd', beforeShow: function () {
        if (date.prop('readonly')) return false;
        // Datepicker sets its own z-index after beforeShow.
        setTimeout(function () { $('#ui-datepicker-div').css('z-index', 1000); }, 0);
    }});
    branch.on('change', function () {
        rows.forEach(function (row) {
            row.GROUP_ID = '';
            row.LEADER_ID = '';
            row.LEADER_NAME = '';
            row.EMPLOYEE_CODE = '';
        });
        setMeeting({});
        loadOptions('');
    });
    groupAction.add(leaderAction).each(function () { $(this).val($(this).attr('data-selected') || ''); });
    leaderAction.add(groupAction).on('change', function () {
        if ((groupAction.val() === 'create' && leaderAction.val() === 'cancel')
                || (groupAction.val() === 'cancel' && leaderAction.val() === 'appoint')) {
            if (this === groupAction[0]) leaderAction.val('');
            else groupAction.val('');
        }
        rows.forEach(function (row) {
            row.LEADER_ID = '';
            row.LEADER_NAME = '';
            row.EMPLOYEE_CODE = '';
        });
        if (!groupAction.val() && leaderAction.val() === 'cancel') rows.forEach(loadLeaders);
        render();
    });
    $('#add-adjust-item').on('click', function () {
        if (!ready || !branch.val()) { layer.msg('请先选择党支部'); return; }
        if (!groupAction.val() && !leaderAction.val()) { layer.msg('请先选择调整方式'); return; }
        rows.push({});
        render();
    });
    $('#delete-adjust-item').on('click', function () {
        if (busy) return;
        var selected = grid.jqGrid('getGridParam', 'selarrrow');
        if (!selected.length) { layer.msg('请选择要删除的明细'); return; }
        rows = rows.filter(function (_, index) { return selected.indexOf('adjust-detail-' + index) < 0; });
        render();
    });
    $('#import-adjust').on('click', function () {
        if (!ready || !branch.val() || (!groupAction.val() && !leaderAction.val())) {
            layer.msg('请先选择党支部和调整方式');
            return;
        }
        if (!busy) $('#adjust-file').click();
    });
    function setBusy(value) {
        busy = value;
        form.find(':input').prop('disabled', value);
        $('#save-adjust,#submit-adjust').prop('disabled', value);
        branch.prop('disabled', value || branchLocked);
        if (!value) render();
    }
    $('#adjust-file').on('change', function () {
        if (!this.files.length || busy) return;
        var data = new FormData();
        data.append('file', this.files[0]);
        data.append('branch', branch.val());
        data.append('groupAction', groupAction.val());
        data.append('leaderAction', leaderAction.val());
        data.append('existing', JSON.stringify(rows));
        this.value = '';
        setBusy(true);
        api('import', {type: 'POST', data: data, processData: false, contentType: false})
            .done(function (response) {
                rows = rows.concat(response.items);
                if (!groupAction.val() && leaderAction.val() === 'cancel') rows.forEach(loadLeaders);
                layer.msg('已导入 ' + response.items.length + ' 条明细');
            }).always(setBusy.bind(null, false));
    });
    function save(start) {
        if (busy || !ready || !form[0].reportValidity()) return;
        if (start && !rows.length) { layer.msg('请至少填写一条调整明细'); return; }
        var data = form.serializeArray();
        if (branchLocked) data.push({name: 'PARTY_ID', value: branch.val()});
        data.push({name: 'items', value: JSON.stringify(rows)});
        setBusy(true);
        api('save', {type: 'POST', data: data}).then(function (response) {
            var editUrl = base + 'edit?id=' + encodeURIComponent(response.id);
            if (!start) { window.location.replace(editUrl); return; }
            return api('start', {type: 'POST', data: {id: response.id}}).done(function () {
                window.location.replace('platform/bpm/business/detail?extType=2&id=' + encodeURIComponent(response.id));
            }).fail(function () {
                form.find('[name=ID]').val(response.id);
                form.find('[name=VERSION]').val(Number(form.find('[name=VERSION]').val() || '-1') + 1);
                window.history.replaceState(null, '', editUrl);
            });
        }).always(setBusy.bind(null, false));
    }
    $('#save-adjust').on('click', function () { save(false); });
    $('#submit-adjust').on('click', function () { save(true); });
    form.on('submit', function (event) { event.preventDefault(); });
    render();
    api('branches').done(function (response) {
        var savedBranch = branch.attr('data-selected');
        branchLocked = !!response.draftBranch;
        fill(branch, response.branches, 'ID', function (item) { return item.PARTY_NAME; },
            savedBranch || response.draftBranch, '请选择党支部');
        branch.prop('disabled', branchLocked);
        loadOptions(meeting.val());
    });
}(jQuery));
