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
    var rows = JSON.parse($('#existing-details').text());
    var grid = $('#adjust-items');
    var editable = branch.is('select');
    var editRows = form.attr('data-edit-rows') === 'true';
    var rules = JSON.parse($('#group-adjust-field-rules').text() || '{}');
    var configured = Object.keys(rules).length > 0;
    var itemPrefix = 'DYN_PARTY_GROUP_ADJUST_ITEM__';
    var newGroupNames = ['第一党小组', '第二党小组', '第三党小组', '第四党小组', '第五党小组', '第六党小组'];

    function allowed(tag) {
        return !configured || (rules[tag] && rules[tag].accessibility !== 0 && rules[tag].operability === 1);
    }

    function applyMainRules() {
        ['party-id', 'meeting-name', 'meeting-date', 'group-action', 'leader-action'].forEach(function (tag) {
            var rule = rules[tag];
            var field = $('#' + tag);
            var visible = !rule || rule.accessibility !== 0;
            var canEdit = editable && allowed(tag);
            var required = canEdit && rule && rule.required === 1;
            var label = form.find('label[for="' + tag + '"]');
            field.closest('td').css('visibility', visible ? '' : 'hidden');
            label.closest('td').css('visibility', visible ? '' : 'hidden');
            if (!configured) return;
            field.prop('disabled', !canEdit || !!busy);
            if (tag !== 'meeting-name') field.prop('required', !!required);
            label.find('i.required').remove();
            if (required) label.prepend($('<i class="required" aria-hidden="true">* </i>'));
            if (tag === 'meeting-name') $('#choose-meeting').toggle(canEdit);
        });
    }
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
    grid.jqGrid('getGridParam', 'colModel').forEach(function (column) {
        var rule = rules[itemPrefix + column.name];
        if (rule && rule.accessibility === 0) grid.jqGrid('hideCol', column.name);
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
    applyMainRules();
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

    function setLeader(row, person) {
        row.LEADER_ID = person.ID || '';
        row.LEADER_NAME = person.LEADER_NAME || '';
        row.EMPLOYEE_CODE = person.EMPLOYEE_CODE || '';
        if (allowed(itemPrefix + 'LEADER_JOB')) row.LEADER_JOB = person.LEADER_JOB || '';
        if (allowed(itemPrefix + 'PARTY_YEARS')) {
            row.PARTY_YEARS = person.PARTY_YEARS == null ? '' : person.PARTY_YEARS;
        }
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
            return $('<input class="form-control input-sm bpm_nosec_class">').attr($.extend({'aria-label': label}, attributes))
                .val(row[key] == null ? '' : row[key]).prop('disabled', !active || !allowed(itemPrefix + key) || busy)
                .on('input', function () { row[key] = $(this).val(); });
        }

        rows.forEach(function (row, index) {
            var rowId = 'adjust-detail-' + index;
            var cells = grid.find('#' + rowId).children('td').slice(1);
            var position = 0;
            function appendCell(child) { cells.eq(position++).empty().append(child); }
            var group = $('<select class="form-control input-sm bpm_nosec_class" aria-label="党小组名称">');
            group.prop('disabled', !allowed(itemPrefix + 'GROUP_NAME') || busy);
            if (create) {
                group.append($('<option>').val('').text('请选择党小组'));
                newGroupNames.forEach(function (name) { group.append($('<option>').val(name).text(name)); });
                if (row.GROUP_NAME && newGroupNames.indexOf(row.GROUP_NAME) === -1) {
                    group.append($('<option>').val(row.GROUP_NAME).text(row.GROUP_NAME));
                }
                group.val(row.GROUP_NAME || '').on('change', function () {
                    row.GROUP_ID = '';
                    row.GROUP_NAME = $(this).val();
                });
            } else {
                fill(group, options.groups, 'ID', function (choice) { return choice.PARTY_NAME; }, row.GROUP_ID, '请选择党小组');
                group.on('change', function () {
                    row.GROUP_ID = $(this).val();
                    var selected = lookup(options.groups, row.GROUP_ID);
                    row.GROUP_NAME = selected.PARTY_NAME || '';
                    if (selected.ID && allowed(itemPrefix + 'MEMBER_COUNT')) row.MEMBER_COUNT = selected.MEMBER_COUNT;
                    if (cancel) {
                        if (allowed(itemPrefix + 'LEADER_NAME')) {
                            setLeader(row, {});
                            loadLeaders(row);
                        }
                    }
                    render();
                });
            }
            appendCell(group);

            if (appoint) {
                var personId = 'leader-id-' + index;
                var personName = 'leader-name-' + index;
                var nameInput = $('<input class="form-control input-sm bpm_nosec_class" readonly aria-label="党小组长姓名" placeholder="请选择用户">')
                    .attr('id', personName).val(row.LEADER_NAME || '');
                var userButton = $('<button type="button" class="btn btn-default btn-sm bpm_nosec_class" title="选择党小组长" aria-label="选择党小组长"><i class="glyphicon glyphicon-user" aria-hidden="true"></i></button>');
                userButton.on('click', function () {
                    if (busy || !allowed(itemPrefix + 'LEADER_NAME')) return;
                    new H5CommonSelect({type: 'userSelect', idFiled: personId, textFiled: personName, selectModel: 'single',
                        callBack: function (selected) {
                            if (!selected.userids) { render(); return; }
                            api('leader', {data: {id: selected.userids}}).done(function (response) {
                                var person = response.leader;
                                setLeader(row, person);
                                if (allowed(itemPrefix + 'DEPARTMENT_NAME')) row.DEPARTMENT_NAME = person.DEPARTMENT_NAME || '';
                                render();
                            }).fail(render);
                        }});
                });
                var picker = $('<div class="group-adjust-leader-picker">')
                    .append($('<input type="hidden">').attr('id', personId).val(row.LEADER_ID || ''), nameInput);
                if (allowed(itemPrefix + 'LEADER_NAME') && !busy) picker.append(userButton);
                appendCell(picker);
            } else if (cancel) {
                var people = leaders[row.GROUP_ID] || [];
                var person = $('<select class="form-control input-sm bpm_nosec_class" aria-label="党小组长姓名">');
                fill(person, people, 'ID', function (choice) {
                    return choice.LEADER_NAME + (choice.EMPLOYEE_CODE ? '（' + choice.EMPLOYEE_CODE + '）' : '');
                }, row.LEADER_ID, '请选择组长');
                person.prop('disabled', !allowed(itemPrefix + 'LEADER_NAME') || busy);
                person.on('change', function () {
                    setLeader(row, lookup(people, $(this).val()));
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
        if (!group) return;
        function selectOnlyLeader(people) {
            if (row.GROUP_ID === group && !row.LEADER_ID && people.length === 1 && allowed(itemPrefix + 'LEADER_NAME')) {
                setLeader(row, people[0]);
            }
        }
        if (leaders[group]) {
            selectOnlyLeader(leaders[group]);
            return;
        }
        api('leaders', {data: {group: group}}).done(function (response) {
            leaders[group] = response.leaders;
            selectOnlyLeader(response.leaders);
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
        if (!configured || allowed('meeting-date')) date.val(selected.MEETING_DATE || '');
        date.prop('readonly', !configured && !!selected.ID);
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
        if (busy || !allowed('meeting-name')) return;
        if (!branch.val()) { layer.msg('请先选择党支部'); return; }
        if (!ready) { layer.msg('正在加载支委会记录，请稍后重试'); return; }
        var dialogWidth = Math.min(1000, document.documentElement.clientWidth - 24);
        var dialogHeight = Math.min(650, document.documentElement.clientHeight - 24);
        layer.open({
            type: 1, title: '选择支委会记录', skin: 'bs-modal group-adjust-meeting-layer',
            area: [dialogWidth + 'px', dialogHeight + 'px'],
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
                var padding = meetingDialog.innerHeight() - meetingDialog.height();
                var controlsHeight = meetingKeyword.parent().outerHeight(true)
                    + gridBox.find('.ui-jqgrid-hdiv').outerHeight(true) + $('#meeting-pager').outerHeight(true);
                meetingGrid.jqGrid('setGridWidth', Math.floor(meetingDialog.width()));
                meetingGrid.jqGrid('setGridHeight', Math.max(100, content.height() - padding - controlsHeight - 2));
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
            if (selected.ID && !configured) setMeeting(selected);
            else date.prop('readonly', !configured && !!selectedMeeting);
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
        $('#submit-adjust').prop('disabled', value);
        branch.prop('disabled', value || branchLocked);
        applyMainRules();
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
    function save(callback, submit) {
        if (busy || !ready || !form[0].reportValidity()) return;
        if (!rows.length) { layer.msg('请至少填写一条调整明细'); return; }
        var data = form.serializeArray();
        if (branchLocked) data.push({name: 'PARTY_ID', value: branch.val()});
        if (submit) data.push({name: 'submit', value: 'true'});
        data.push({name: 'items', value: JSON.stringify(rows)});
        setBusy(true);
        api('save', {type: 'POST', data: data}).then(function (response) {
            form.find('[name=ID]').val(response.id);
            var version = form.find('[name=VERSION]');
            version.val(Number(version.val() || '-1') + 1);
            rows = response.items;
            return callback(response.id);
        }).always(setBusy.bind(null, false));
    }
    form.on('save-adjustment', function (event, callback, submit) { save(callback, submit); });
    $('#submit-adjust').on('click', function () {
        save(function (id) {
            return api('start', {type: 'POST', data: {id: id}}).done(function () {
                window.location.replace('platform/bpm/business/detail?extType=2&id=' + encodeURIComponent(id));
            }).fail(function () {
                window.history.replaceState(null, '', base + 'edit?id=' + encodeURIComponent(id));
            });
        });
    });
    form.on('submit', function (event) { event.preventDefault(); });
    render();
    api('branches').done(function (response) {
        var savedBranch = branch.attr('data-selected');
        branchLocked = !configured && !!response.draftBranch;
        fill(branch, response.branches, 'ID', function (item) { return item.PARTY_NAME; },
            savedBranch || response.draftBranch, '请选择党支部');
        branch.prop('disabled', branchLocked);
        applyMainRules();
        loadOptions(meeting.val());
    });
}(jQuery));
