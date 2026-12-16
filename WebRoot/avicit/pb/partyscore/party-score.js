(function ($) {
    'use strict';

    var root = 'platform/avicit/pb/partyscore/';
    var states = {DRAFT: '拟稿', ACTIVE: '办理中', APPROVED: '同意办结', REJECTED: '不同意办结'};
    var sources = {SELF: '基层自报', OFFICE: '归口发起'};
    var scopeLabels = {OFFICE: '归口单位', SELF: '基层党组织', BOTH: '归口单位/基层党组织'};
    var selfCategoryLabels = {EXCHANGE: '经验交流', HONOR: '获得荣誉'};

    function request(path, data, done, post) {
        return $.ajax({url: root + path, data: data, type: post ? 'POST' : 'GET', dataType: 'json'})
            .done(function (result) {
                if (result.ok) done(result);
                else layer.alert(result.message);
            }).fail(function () { layer.alert('请求失败，请刷新后重试'); });
    }

    function options(select, entries, key, label, selected) {
        entries.forEach(function (row) {
            $('<option>').val(key ? row[key] : row).text(label ? row[label] : row).appendTo(select);
        });
        select.val(selected || '');
        return select;
    }

    function grid(id, pager, schema, multi, open, pagerPosition) {
        var table = $(id);
        table.jqGrid({
            datatype: 'local', autowidth: true, height: 240, multiselect: multi, multiboxonly: true, rowNum: 20,
            styleUI: 'Bootstrap', altRows: true,
            rowList: [20, 50, 100], pager: pager, pagerpos: pagerPosition || 'center', viewrecords: true, autoencode: true,
            colModel: schema.map(function (column) {
                return {name: column[0], label: column[1], width: column[2] || 105, formatter: typeof column[3] === 'function' ? column[3] : column[3] ? function (_, opts, row) {
            return row.PROCESS_ID || row.MAIN_PROCESS_ID ? '<button type="button" class="btn btn-link btn-xs score-flow-detail" aria-label="流程详细"><i class="glyphicon glyphicon-pencil"></i></button>' : '';
                } : undefined};
            }),
            ondblClickRow: function (id) { if (open) open(id); }
        });
        return table;
    }

    function fill(table, values) {
        table.jqGrid('clearGridData').jqGrid('setGridParam', {data: values, page: 1}).trigger('reloadGrid');
    }

    function recordLabel(row) {
        return $.extend({}, row, {
            SOURCE_TYPE: sources[row.SOURCE_TYPE], RESULT_CODE: states[row.RESULT_CODE],
            POINTS: Number(row.DEDUCTION) === 1 ? '−' + row.POINTS : row.POINTS
        });
    }

    function fitList(table, extra) {
        if (!table.is(':visible')) return;
        var width = document.documentElement.clientWidth;
        var height = document.documentElement.clientHeight;
        table.jqGrid('setGridWidth', width - 2);
        var box = table.closest('.ui-jqgrid');
        var controls = box.outerHeight() - table.closest('.ui-jqgrid-bdiv').outerHeight();
        var toolbar = $('#tableToolbar').outerHeight() || 0;
        table.jqGrid('setGridHeight', Math.max(100, height - toolbar - extra - controls - 4));
    }

    function modal(url, title, onClose) {
        layer.open({type: 2, title: title, skin: 'bs-modal', area: ['100%', '100%'], content: url, end: onClose});
    }

    function closeDialog() {
        var frame = window.frameElement;
        if (!frame || !/^layui-layer-iframe\d+$/.test(frame.id) || !window.parent.layer) return false;
        var index = window.parent.layer.getFrameIndex(frame.name);
        if (index == null) return false;
        window.parent.layer.close(index);
        return true;
    }

    function searchFilters(defaults, submit) {
        var form = $('#score-filters');
        function quickSearch() {
            var query = $.extend({}, defaults, {keyword: $('#score-keyword').val()});
            form[0].reset();
            submit(query);
        }
        $('#score-quick-search').on('click', quickSearch);
        $('#score-keyword').on('keydown', function (event) {
            if (event.which === 13) quickSearch();
        });
        $('#score-advanced').on('click', function () {
            layer.open({type: 1, title: '高级查询', skin: 'bs-modal', area: ['650px', '205px'],
                content: $('#score-search-dialog'), btn: ['查询', '重置'], yes: function (index) {
                    var query = $.extend({}, defaults, {keyword: $('#score-keyword').val()});
                    form.serializeArray().forEach(function (entry) { query[entry.name] = entry.value; });
                    layer.close(index);
                    submit(query);
                }, btn2: function () {
                    form[0].reset();
                    return false;
                }});
        });
    }

    function manage() {
        var details = {};
        var source = $(document.body).attr("data-source");
        var filters = {source: source};
        var columns = source === 'OFFICE' ? [
            ['SCORE_YEAR', '考核年度', 70], ['APPLICANT_NAME', '申报人', 100], ['DEPT_NAME', '申报单位', 150],
            ['ITEM_COUNT', '明细条数', 75], ['FLOW_STATE', '流程状态', 85], ['FLOW_STEP', '流程当前步骤', 115],
            ['FLOW_HANDLER', '流程当前处理人', 115], ['FLOW_DETAIL', '流程详细', 70, true]
        ] : [
            ['SCORE_YEAR', '年度', 60], ['PARTY_NAME', '基层党组织', 120], ['SOURCE_TYPE', '来源', 85],
            ['CATEGORY', '分类', 120], ['RULE_NAME', '计分依据', 145], ['ITEM_NOTE', '积分说明', 155],
            ['POINTS', '分数', 55], ['FLOW_STATE', '流程状态', 85], ['FLOW_STEP', '流程当前步骤', 115],
            ['FLOW_HANDLER', '流程当前处理人', 115], ['FLOW_DETAIL', '流程详细', 70, true]
        ];
        var list = grid('#score-list', '#score-list-pager', columns, true, openRecord);
        function openRecord(id) {
            var row = details[id];
            var edit = row.RESULT_CODE === 'DRAFT' && !row.MAIN_PROCESS_ID && !row.PROCESS_ID;
            var path = edit ? 'edit?id=' + encodeURIComponent(row.SCORE_ID) : 'open?id=' + encodeURIComponent(row.ID);
            modal(root + path, edit ? '编辑拟稿' : '流程详细', reload);
        }
        list.on('click', '.score-flow-detail', function () { openRecord($(this).closest('tr').attr('id')); });
        var inbox = {};
        var review = grid('#score-review-list', '#score-review-pager', source === 'OFFICE' ? [
            ['SCORE_YEAR', '考核年度'], ['ITEM_COUNT', '明细条数'], ['NODE_NAME_LABEL', '当前节点']
        ] : [
            ['SCORE_YEAR', '考核年度'], ['PARTY_NAME', '基层党组织', 155], ['RULE_NAME', '计分依据', 180], ['ITEM_NOTE', '积分说明', 220],
            ['SOURCE_TYPE', '来源'], ['POINTS', '分值']
        ], source === 'SELF', function (id) {
            var current = inbox[id];
            if (current.TASK_URL) modal(current.TASK_URL.replace(/&amp;/g, '&'), '流程办理', reload);
        });
        function reload() {
            var query = filters;
            request('list', query, function (data) {
                details = {};
                var records = [];
                data.rows.forEach(function (row) {
                    // Historical office requests can have a separate workflow per item.
                    var key = source === 'OFFICE' ? row.MAIN_PROCESS_ID || row.PROCESS_ID || row.SCORE_ID : row.ID;
                    if (details[key]) {
                        details[key].ITEM_COUNT++;
                        return;
                    }
                    row.id = key;
                    row.ITEM_COUNT = 1;
                    details[key] = row;
                    records.push(row);
                });
                fill(list, records.map(recordLabel));
            });
            request('inbox', {source: source}, function (data) {
                inbox = {};
                $('#score-inbox-tab').toggle(data.rows.length > 0 || $('#score-inbox').is(':visible'));
                fill(review, data.rows.map(function (row) {
                    row.NODE_NAME_LABEL = '党建室主确认';
                    inbox[row.ID] = row;
                    return $.extend({id: row.ID}, recordLabel(row));
                }));
            });
        }
        request('options', {}, function (data) {
            options($('#score-party'), data.parties, 'ID', 'PARTY_NAME');
            options($('#score-category'), data.categories);
        });
        function resize() {
            var tabs = $('#score-tabs').outerHeight() || 0;
            fitList(list, tabs);
            fitList(review, tabs + ($('#score-inbox .toolbar').outerHeight() || 0));
        }
        $('#score-tabs a').on('click', function (event) {
            event.preventDefault();
            $(this).parent().addClass('active').siblings().removeClass('active');
            $('.score-panel').hide();
            $('#' + $(this).data('score-panel')).show();
            resize();
            reload();
        });
        $(window).on('resize', resize);
        resize();
        searchFilters({source: source}, function (query) {
            filters = query;
            reload();
        });
        $('#score-add').on('click', function () {
            modal(root + (source === 'SELF' ? 'selfEdit' : 'officeEdit'), source === 'SELF' ? '基层党组织加分' : '归口单位加减分', reload);
        });
        $('#score-delete').on('click', function () {
            var selected = list.jqGrid('getGridParam', 'selarrrow');
            if (!selected.length) return layer.msg('请选择拟稿');
            if (selected.some(function (id) { return details[id].RESULT_CODE !== 'DRAFT'; })) return layer.msg('只能删除拟稿');
            var ids = selected.map(function (id) { return details[id].SCORE_ID; });
            layer.confirm('删除选中的拟稿申报？', function (index) {
                layer.close(index);
                request('delete', {ids: ids.join(',')}, reload, true);
            });
        });
        $('#score-export').on('click', function () { location.href = root + 'export?' + $.param(filters); });
        $('#score-batch').on('click', function () {
            var ids = review.jqGrid('getGridParam', 'selarrrow');
            if (!ids.length) return layer.msg('请选择待确认明细');
            layer.confirm('同意选中的明细？', function (index) {
                layer.close(index);
                request('batch', {ids: ids.join(',')}, reload, true);
            });
        });
        reload();
    }

    function annualSummary() {
        var filters = {};
        var summaryFilters;
        var totals = grid('#score-totals', '#score-totals-pager', [
            ['SCORE_YEAR', '考核年度'], ['PARTY_NAME', '基层党组织', 220],
            ['ADDED', '加分', 75, summaryLink], ['DEDUCTED', '减分', 75, summaryLink], ['NET', '净分']
        ], false, null, 'left');
        function summaryLink(value, cell) {
            var amount = Number(value);
            var direction = cell.colModel.name === 'ADDED' ? 'add' : 'deduct';
            var directionAttribute = ' data-direction="' + direction + '"';
            if (!(amount > 0)) return '<span' + directionAttribute + '>0</span>';
            return '<button type="button" class="btn btn-link btn-xs score-summary-detail"'
                + directionAttribute + '>' + amount + '</button>';
        }
        totals.on('click', '.score-summary-detail', function () {
            var direction = $(this).attr('data-direction');
            var title = direction === 'add' ? '加分明细' : '减分明细';
            var row = totals.jqGrid('getLocalRow', $(this).closest('tr').attr('id'));
            if (!row) return;
            request('summaryDetail', $.extend({}, summaryFilters, {year: row.SCORE_YEAR, party: row.PARTY_ID, direction: direction}), function (data) {
                var panel = $('<div class="score-summary-popup">').hide().appendTo(document.body);
                $('<p class="score-summary-context">').text(row.SCORE_YEAR + ' 年 ' + row.PARTY_NAME
                    + '，计入年度 ' + Number(data.total) + ' 分').appendTo(panel);
                var scroll = $('<div class="score-summary-items">').appendTo(panel);
                var table = $('<table class="table table-bordered table-hover">').attr('aria-label', title).appendTo(scroll);
                var labels = $('<tr>').appendTo($('<thead>').appendTo(table));
                ['指标', '操作单位', '申报分值', '事项日期', '计分说明', '积分说明'].forEach(function (label) {
                    $('<th scope="col">').text(label).appendTo(labels);
                });
                var body = $('<tbody>').appendTo(table);
                data.rows.forEach(function (item) {
                    var line = $('<tr>').appendTo(body);
                    [item.RULE_NAME, item.DEPT_NAME, Number(item.POINTS), item.EVENT_DATE_TEXT, item.BASIS, item.ITEM_NOTE].forEach(function (value) {
                        $('<td>').text(value == null ? '' : value).appendTo(line);
                    });
                });
                if (!data.rows.length) $('<tr><td colspan="6" class="text-center text-muted">暂无计分明细</td></tr>').appendTo(body);
                layer.open({type: 1, title: title, skin: 'bs-modal', content: panel, btn: ['关闭'],
                    area: [Math.min(940, document.documentElement.clientWidth - 24) + 'px', 'auto'],
                    end: function () { panel.remove(); }});
            });
        });

        function reload(query) {
            filters = query;
            request('summary', query, function (data) {
                if (filters !== query) return;
                summaryFilters = query;
                fill(totals, data.rows.map(function (row) {
                    return $.extend({id: row.SCORE_YEAR + '-' + row.PARTY_ID}, row);
                }));
            });
        }
        request('options', {}, function (data) {
            options($('#score-party'), data.parties, 'ID', 'PARTY_NAME');
            options($('#score-category'), data.categories);
        });
        searchFilters({}, reload);
        $('#score-export').on('click', function () { location.href = root + 'summaryExport?' + $.param(filters); });
        $(window).on('resize', function () { fitList(totals, 0); });
        fitList(totals, 0);
        reload(filters);
    }

    function selectParty(title, done) {
        layer.open({type: 2, title: title, skin: 'bs-modal', area: ['60%', '75%'],
            content: 'platform/avicit/pb/organize/partyOrganization/partyOrganizationController/toPartyOrganizationParentSelect',
            btn: ['确定', '取消'], yes: function (index, dialog) {
                var frame = dialog.find('iframe')[0].contentWindow;
                var node = typeof frame.getSelectedNode === 'function' && frame.getSelectedNode();
                if (!node || !node.id) return layer.msg('请选择党组织');
                if (done(node.id, node.text || node.name) !== false) layer.close(index);
            }});
    }

    function selectDept(idField, nameField, mode, done) {
        new H5CommonSelect({type: 'deptSelect', idFiled: idField, textFiled: nameField,
            viewScope: '', defaultOrgId: '', defaultLoadDeptId: '', selectModel: mode, callBack: done});
    }

    function departmentIds(value) {
        return (value || '').split(/[;,]/).filter(Boolean);
    }

    function indicators() {
        var office = $(document.body).attr('data-office') === 'true';
        var rules = {};
        var departments = [];
        var grants = {};
        var list = grid('#indicator-list', '#indicator-pager', [
            ['RULE_NAME', '指标名称', 245], ['DIRECTION_LABEL', '计分方向', 75], ['SCOPE_LABEL', '发起权限', 145],
            ['SELF_CATEGORY_LABEL', '基层加分类别', 95], ['SCORE_LABEL', '分数', 100], ['UNIT_LABEL', '可发起归口单位', 225],
            ['STATUS_LABEL', '状态', 65]
        ], false, detail, 'left');

        function renderList() {
            var keyword = $.trim($('#indicator-search').val()).toLowerCase();
            var values = Object.keys(rules).map(function (id) {
                var rule = rules[id];
                var units = departments.filter(function (dept) { return (grants[id] || []).indexOf(dept.ID) !== -1; });
                return $.extend({id: id, DIRECTION_LABEL: Number(rule.DEDUCTION) ? '减分' : '加分',
                    SCOPE_LABEL: scopeLabels[rule.LAUNCH_SCOPE], SELF_CATEGORY_LABEL: selfCategoryLabels[rule.SELF_CATEGORY] || '',
                    SCORE_LABEL: rule.DEFAULT_POINTS == null ? "申报时填写" : rule.DEFAULT_POINTS, UNIT_LABEL: units.map(function (dept) { return dept.DEPT_NAME; }).join('、'),
                    STATUS_LABEL: Number(rule.ENABLED) ? '启用' : '停用'}, rule, {RULE_NAME: indicatorText(rule.RULE_NAME)});
            }).filter(function (row) {
                return [row.RULE_NAME, row.UNIT_LABEL, row.SCOPE_LABEL, row.SELF_CATEGORY_LABEL].join(' ').toLowerCase().indexOf(keyword) !== -1;
            });
            fill(list, values);
        }

        function reload() {
            request('indicatorData', {}, function (data) {
                rules = {};
                grants = {};
                departments = data.departments;
                data.rules.forEach(function (rule) { rules[rule.ID] = rule; });
                data.grants.forEach(function (grant) {
                    if (!grants[grant.RULE_ID]) grants[grant.RULE_ID] = [];
                    grants[grant.RULE_ID].push(grant.DEPT_ID);
                });
                renderList();
            });
        }

        function detail(id) {
            modal(root + 'indicatorDetail?id=' + encodeURIComponent(id), '指标详情');
        }

        function edit(id) {
            var query = id ? '?id=' + encodeURIComponent(id) : office ? '?source=OFFICE' : '';
            modal(root + 'indicatorEdit' + query, id ? '编辑指标' : '新增指标', reload);
        }

        $('#indicator-detail').on('click', function () {
            var id = list.jqGrid('getGridParam', 'selrow');
            if (id) detail(id);
            else layer.msg('请选择一条指标');
        });

        $('#indicator-search').on('input', renderList);
        $('#indicator-add').on('click', function () { edit(); });
        $('#indicator-edit').on('click', function () {
            var id = list.jqGrid('getGridParam', 'selrow');
            if (id) edit(id);
            else layer.msg('请选择一条指标');
        });
        $('#indicator-toggle').on('click', function () {
            var id = list.jqGrid('getGridParam', 'selrow');
            if (!id) return layer.msg('请选择一条指标');
            var enabled = !Number(rules[id].ENABLED);
            layer.confirm(enabled ? '启用选中的指标？' : '停用选中的指标？', function (index) {
                layer.close(index);
                request('toggleIndicator', {id: id, enabled: enabled}, reload, true);
            });
        });
        $('#indicator-delete').on('click', function () {
            var id = list.jqGrid('getGridParam', 'selrow');
            if (!id) return layer.msg('请选择一条指标');
            layer.confirm('删除选中的指标？', function (index) {
                layer.close(index);
                request('deleteIndicator', {id: id}, reload, true);
            });
        });
        $(window).on('resize', function () { fitList(list, 0); });
        fitList(list, 0);
        reload();
    }

    function indicatorText(value) {
        var field = document.createElement('textarea');
        field.innerHTML = String(value).replace(/</g, '&lt;');
        return field.value;
    }

    function indicatorForm() {
        var editor = $('#indicator-form');
        var id = editor.attr('data-id');
        var found = {};
        var saveButton = $('#indicator-save');
        var scope = $('#indicator-scope');
        var selfCategory = $('#indicator-self-category');

        function showScopeFields() {
            var deduction = $('#indicator-direction').val() === '1';
            scope.find('option[value=SELF], option[value=BOTH]').prop('disabled', deduction);
            if (deduction) scope.val('OFFICE');
            var value = scope.val();
            $('#indicator-units-row').toggle(value !== 'SELF');
            $('#indicator-self-category-row').toggle(value !== 'OFFICE');
        }
        scope.on('change', showScopeFields);
        $('#indicator-direction').on('change', showScopeFields);

        request('indicatorData', {}, function (data) {
            found = data.rules.filter(function (row) { return row.ID === id; })[0];
            if (id && !found) return layer.msg('指标不存在');
            found = found || {};
            function categories() {
                var direction = $('#indicator-direction').val(), choices = [];
                data.rules.forEach(function (rule) {
                    if (String(rule.DEDUCTION) === direction && choices.indexOf(rule.CATEGORY) < 0) choices.push(rule.CATEGORY);
                });
                options($('#indicator-category').empty(), choices, '', '', choices.indexOf(found.CATEGORY) >= 0 ? found.CATEGORY : choices[0]);
            }
            if (id) $('#indicator-direction').val(found.DEDUCTION);
            categories();
            $('#indicator-direction').on('change', categories);
            editor.find('[name]').each(function () {
                if (found[this.name] != null) $(this).val(indicatorText(found[this.name]));
            });
            showScopeFields();
            var ids = data.grants.filter(function (row) { return row.RULE_ID === id; }).map(function (row) { return row.DEPT_ID; });
            $('#indicator-unit-ids').val(ids.join(';'));
            $('#indicator-units').val(data.departments.filter(function (row) { return ids.indexOf(row.ID) !== -1; })
                .map(function (row) { return row.DEPT_NAME; }).join('；'));
            saveButton.prop('disabled', false);
        });

        $('#indicator-unit-pick').on('click', function () {
            selectDept('indicator-unit-ids', 'indicator-units', 'multi');
        });
        saveButton.on('click', function () {
            if (!editor[0].checkValidity()) return layer.msg('请填写指标名称和分数');
            if (scope.val() !== 'OFFICE' && !selfCategory.val()) return layer.msg('请选择基层加分类别');
            var input = {ID: id, VERSION: found.VERSION,
                DEPARTMENTS: scope.val() === 'SELF' ? [] : departmentIds($('#indicator-unit-ids').val())};
            editor.serializeArray().forEach(function (entry) { input[entry.name] = entry.value; });
            saveButton.prop('disabled', true);
            request('saveIndicator', {rule: JSON.stringify(input)}, function () {
                if (!closeDialog()) window.location.href = $('#indicator-back').attr('href');
            }, true).always(function () { saveButton.prop('disabled', false); });
        });
        $('#indicator-back').on('click', function (event) { if (closeDialog()) event.preventDefault(); });
    }

    function form() {
        var form = $('#score-form');
        if (!form.length) return;
        var draft = String(form.data('draft')) === 'true';
        var rows = JSON.parse($('#score-original-items').text() || '[]');
        var security = JSON.parse($('#score-field-rules').text() || '{}');
        var source = form.attr('data-source') || (rows[0] && rows[0].SOURCE_TYPE) || 'OFFICE';
        var listUrl = root + (source === 'SELF' ? 'selfManage' : 'manage');
        function returnToList() {
            var frame = window.frameElement;
            var list = '.pb-party-score[data-mode="manage"][data-source="' + source + '"]';
            if (frame && $(frame.ownerDocument.body).is(list) && closeDialog()) return;
            window.location.replace(listUrl);
        }
        if (form.attr('data-native') === 'true' && window.flowUtils) {
            flowUtils.closeWindowOnDialog = returnToList;
        }
        var admin = form.attr('data-admin') === 'true';
        var applicantGrants;
        var detailGrid = $('#score-item-grid');
        var ruleIndex = {};
        var parties = [];
        var partyIndex = {};
        var levels = [];
        var loaded = false;
        var invalidCells = new Map();
        var optionsReady = $.Deferred();
        form.one('party-score-launch-submit', function (event, submit) {
            optionsReady.done(function () { submit.clickBut(); });
        });

        function configured(field) { return security['DYN_PARTY_SCORE_ITEM__' + field]; }
        function visible(field) { return !configured(field) || Number(configured(field).accessibility) !== 0; }
        function editable(field) { return draft || (visible(field) && configured(field) && Number(configured(field).operability) === 1); }
        function nodeRequires(rule) {
            return rule && Number(rule.accessibility) !== 0
                && Number(rule.operability) === 1 && Number(rule.required) === 1;
        }
        function requiredColumn(field, mode) {
            if (field === 'REVIEW_DECISION') return review;
            if (mode === 'submit') return nodeRequires(configured(field));
            return field === 'RULE_ID' || field === 'POINTS' || field === 'PARTY_ID';
        }

        var columns = [
            ['PARTY_ID', '基层党组织', 150], ['RULE_ID', '计分依据', 225],
            ['AWARD_LEVEL', '获奖级别', 95],
            ['POINTS', '分数', 82],
            ['EVENT_DATE_TEXT', '事项日期', 125], ['ITEM_NOTE', '积分说明', 240]
        ];
        if (source === 'SELF') columns.shift();
        if (form.attr('data-link') === 'true') columns.push(['LINK_REPORT_ID', '关联已有申报', 150]);
        var review = form.attr('data-review') === 'true';
        if (source === 'SELF' || rows.some(function (row) {
            return !Number(row.DEDUCTION) && (review || row.REVIEW_DECISION != null);
        })) {
            columns.push(['REVIEW_DECISION', '是否同意', 90]);
        }
        var fields = columns.map(function (column) { return column[0]; });
        var pageSize = source === 'OFFICE' ? 10 : 10000;
        var header = draft ? ['#score-form-year'].concat(admin ? ['#score-applicant'] : [],
            source === 'SELF' ? ['#score-party'] : ['#score-department'])
            : nodeRequires(security['score-form-year']) ? ['#score-form-year'] : [];
        header.forEach(function (selector) {
            form.find(selector).attr('aria-required', 'true');
        });
        detailGrid.jqGrid({
            datatype: 'local', styleUI: 'Bootstrap', autoencode: true, altRows: true,
            height: source === 'OFFICE' ? 'auto' : 150, rowNum: pageSize, pager: '#score-item-pager', pagerpos: 'left', viewrecords: true,
            gridComplete: renderPage,
            toolbar: [draft, 'top'], multiselect: draft, multiboxonly: true, autowidth: true, scrollOffset: 20,
            colModel: columns.map(function (column) {
                return {name: column[0], label: column[1],
                    width: column[2], align: column[0] === 'POINTS' ? 'center' : 'left',
                    hidden: !visible(column[0]), sortable: false};
            })
        });
        var emptyDetails = $('<div class="has-error"><p class="help-block">请添加计分明细</p></div>')
            .hide().appendTo('#score-item-control');
        if (draft) $('#score-item-toolbar').appendTo('#t_score-item-grid');
        function resizeDetail() {
            var width = $('#score-item-control').width();
            if (width > 0) detailGrid.jqGrid('setGridWidth', width);
        }
        $(window).on('resize', resizeDetail);
        if (window.ResizeObserver) new window.ResizeObserver(resizeDetail).observe($('#score-item-control')[0]);
        resizeDetail();
        $('#score-back').on('click', function (event) { if (closeDialog()) event.preventDefault(); });

        function unitCanLaunch(rule) {
            if (source === 'SELF') return !Number(rule.DEDUCTION) && (rule.LAUNCH_SCOPE === 'SELF' || rule.LAUNCH_SCOPE === 'BOTH');
            if (rule.LAUNCH_SCOPE === 'SELF') return false;
            if (!applicantGrants) return Number(rule.OFFICE_ALLOWED) === 1;
            var dept = form.find('[name=department]').val();
            return applicantGrants.some(function (grant) { return grant.DEPT_ID === dept && grant.RULE_ID === rule.ID; });
        }

        function setApplicant(field, id, name) {
            form.find('[name="' + field + '"]').val(id || '');
            $('#score-' + field).val(name || '');
            if (id) markMissing($('#score-' + field), false);
        }

        function markMissing(element, missing) {
            element.attr('aria-invalid', missing ? 'true' : null);
            if (element.is('td')) {
                element.toggleClass('has-error', missing).find('.form-control').toggleClass('error', missing);
            } else {
                element.toggleClass('error', missing);
                element.closest('td').toggleClass('has-error', missing);
            }
        }

        function markDetailCell(td, row, field) {
            var invalid = invalidCells.get(row);
            if (invalid && $.trim(row[field]) !== '') invalid.delete(field);
            markMissing(td, !!invalid && invalid.has(field));
        }

        function validateFields(mode) {
            invalidCells.clear();
            var first;
            header.forEach(function (selector) {
                var input = form.find(selector);
                var missing = input.length && $.trim(input.val()) === '';
                markMissing(input, missing);
                if (missing && !first) first = input[0];
            });
            var empty = !rows.length;
            emptyDetails.toggle(empty);
            var rowIndex = -1;
            var cell;
            rows.forEach(function (row, index) {
                var invalid = fields.filter(function (field) {
                    return visible(field) && requiredColumn(field, mode)
                        && (field !== 'REVIEW_DECISION' || !Number(row.DEDUCTION)) && $.trim(row[field]) === '';
                });
                if (!invalid.length) return;
                invalidCells.set(row, new Set(invalid));
                if (rowIndex < 0) {
                    rowIndex = index;
                    cell = invalid[0];
                }
            });
            if (empty || rowIndex >= 0) {
                render(rowIndex < 0 ? 1 : Math.floor(rowIndex / pageSize) + 1);
                if (!first) first = empty ? emptyDetails[0]
                    : detailGrid.find('#score-item-' + rowIndex + ' td[aria-describedby="score-item-grid_' + cell + '"]')[0];
            }
            if (first) first.scrollIntoView({block: 'nearest', inline: 'nearest'});
            return !empty && !first && rowIndex < 0;
        }

        function checkRule(row, ruleId, party, done, rejected) {
            var rule = ruleIndex[ruleId];
            if (!draft || !rule || Number(rule.DEDUCTION) || !party) return done();
            var duplicate = rows.some(function (other) {
                var otherParty = source === 'SELF' ? party : other.PARTY_ID;
                return other !== row && other.RULE_ID === ruleId && otherParty === party;
            });
            if (duplicate) {
                layer.alert('本党组织在该考核年度已选择加分指标「' + rule.RULE_NAME + '」');
                if (rejected) rejected();
                return;
            }
            var result = request('checkRule', {year: $('#score-form-year').val(), party: party, rule: ruleId}, done);
            if (rejected) result.done(function (data) { if (!data.ok) rejected(); }).fail(rejected);
            return result;
        }

        function checkRows(party, done, rejected, index) {
            index = index || 0;
            if (index === rows.length) return done();
            var row = rows[index];
            checkRule(row, row.RULE_ID, source === 'SELF' ? party : row.PARTY_ID, function () {
                checkRows(party, done, rejected, index + 1);
            }, rejected);
        }

        var yearField = $('#score-form-year');
        var previousYear = yearField.val();
        if (draft) yearField.on('change', function () {
            var year = yearField.val();
            checkRows(form.find('[name=party]').val(), function () { previousYear = year; },
                function () { yearField.val(previousYear); });
        });

        form.on('click', '.score-choose', function () {
            var field = $(this).data('field');
            if (field === 'applicant') {
                new H5CommonSelect({type: 'userSelect', idFiled: 'score-applicant-id', textFiled: 'score-applicant',
                    selectModel: 'single'});
            } else if (field === 'department') {
                selectDept('score-department-id', 'score-department', 'single', function () {
                    request('applicantGrants', {}, function (data) {
                        applicantGrants = data.rows;
                        render();
                    });
                });
            } else {
                selectParty('选择所在党组织', function (id, name) {
                    if (source === 'SELF' && !partyIndex[id]) {
                        layer.msg('请选择基层党组织');
                        return false;
                    }
                    if (source === 'SELF') checkRows(id, function () { setApplicant('party', id, name); });
                    else setApplicant('party', id, name);
                });
            }
        });

        function chooseRule(row) {
            var panel = $('<div class="score-rule-picker">').hide().appendTo(document.body);
            var returnFocus = document.activeElement;
            var grassroots = source === 'SELF';
            var filters = $('<div class="score-rule-filters">').appendTo(panel);
            var search = $('<input type="search" class="form-control input-sm" aria-label="搜索计分依据" placeholder="搜索指标名称或计分说明">').appendTo(filters);
            var category = $('<select class="form-control input-sm" aria-label="基层加分类别"><option value="">全部类别</option></select>');
            if (grassroots) {
                Object.keys(selfCategoryLabels).forEach(function (key) {
                    $('<option>').val(key).text(selfCategoryLabels[key]).appendTo(category);
                });
                category.val(row.RULE_ID && ruleIndex[row.RULE_ID] ? ruleIndex[row.RULE_ID].SELF_CATEGORY || '' : '').appendTo(filters);
            }
            var results = $('<div class="score-rule-results">').appendTo(panel);
            var table = $('<table class="table table-hover table-bordered" aria-label="计分依据列表">').appendTo(results);
            table.append('<thead><tr><th scope="col" class="score-rule-check">选择</th><th scope="col" class="score-rule-name">指标名称</th>'
                + (grassroots ? '<th scope="col" class="score-rule-category">类别</th>' : '') + '<th scope="col">计分说明</th></tr></thead>');
            var list = $('<tbody>').appendTo(table);
            var rules = Object.keys(ruleIndex).map(function (id) { return ruleIndex[id]; }).filter(unitCanLaunch);
            var selected = row.RULE_ID;
            var dialog;
            var checking = false;
            function apply(index) {
                if (checking) return;
                if (!list.find('input:checked').length) {
                    layer.msg('请选择一条计分依据');
                    return;
                }
                if (row.RULE_ID === selected) {
                    layer.close(index);
                    return;
                }
                var ruleId = selected;
                var party = source === 'SELF' ? form.find('[name=party]').val() : row.PARTY_ID;
                checking = true;
                checkRule(row, ruleId, party, function () {
                    var rule = ruleIndex[ruleId];
                    row.RULE_ID = ruleId;
                    row.RULE_NAME = rule.RULE_NAME;
                    row.BASIS = rule.BASIS;
                    row.POINTS = rule.DEFAULT_POINTS;
                    render();
                    returnFocus = detailGrid.find('#score-item-' + rows.indexOf(row) + ' button[aria-label="选择计分依据"]').get(0);
                    layer.close(index);
                }, function () { checking = false; });
            }
            function filter() {
                list.empty();
                var term = $.trim(search.val()).toLowerCase();
                var selectedCategory = category.val();
                rules.forEach(function (rule) {
                    if (selectedCategory && rule.SELF_CATEGORY !== selectedCategory) return;
                    if ((rule.RULE_NAME + ' ' + (rule.BASIS || '')).toLowerCase().indexOf(term) < 0) return;
                    var entry = $('<tr class="score-rule-option">').toggleClass('active', rule.ID === selected).appendTo(list);
                    var check = $('<td class="score-rule-check">').appendTo(entry);
                    var radio = $('<input type="radio" name="score-picker-rule">').attr('aria-label', rule.RULE_NAME)
                        .prop('checked', rule.ID === selected).appendTo(check);
                    $('<td>').text(rule.RULE_NAME).appendTo(entry);
                    if (grassroots) $('<td>').text(selfCategoryLabels[rule.SELF_CATEGORY] || '').appendTo(entry);
                    $('<td class="score-rule-basis">').text(rule.BASIS).appendTo(entry);
                    radio.on('change', function () {
                        selected = rule.ID;
                        entry.addClass('active').siblings().removeClass('active');
                    });
                    entry.on('click', function (event) {
                        if (event.target !== radio[0]) radio.prop('checked', true).trigger('change');
                    }).on('dblclick', function () { apply(dialog); });
                });
                if (!list.children().length) {
                    $('<tr>').append($('<td class="text-muted text-center">').attr('colspan', grassroots ? 4 : 3)
                        .text(rules.length ? '没有匹配的计分依据' : '没有可选择的计分依据')).appendTo(list);
                }
                results.scrollTop(0);
            }
            search.on('input', filter);
            category.on('change', filter);
            filter();
            dialog = layer.open({
                type: 1, title: '选择计分依据', skin: 'bs-modal',
                area: [Math.min(760, document.documentElement.clientWidth - 24) + 'px', 'auto'],
                content: panel, btn: ['确定', '取消'], yes: apply,
                success: function () { search.focus(); },
                end: function () {
                    panel.remove();
                    if (returnFocus) returnFocus.focus();
                }
            });
        }

        function render(page) {
            page = page || detailGrid.jqGrid('getGridParam', 'page');
            var last = Math.max(1, Math.ceil(rows.length / pageSize));
            detailGrid.jqGrid('clearGridData').jqGrid('setGridParam', {data: rows.map(function (_, index) {
                return {id: 'score-item-' + index};
            }), page: Math.min(page, last)}).trigger('reloadGrid');
        }

        function renderPage() {
            detailGrid.find('tr.jqgrow').each(function () {
                var tr = $(this);
                var row = rows[Number(this.id.substring('score-item-'.length))];
                fields.forEach(function (field) {
                    if (!visible(field)) return;
                    var td = tr.children('td[aria-describedby="score-item-grid_' + field + '"]').empty();
                    if (field === 'REVIEW_DECISION') {
                        if (Number(row.DEDUCTION)) return;
                        var value = row.REVIEW_DECISION;
                        if (review) {
                            var decision = $('<select class="form-control input-sm" aria-label="是否同意">')
                                .append(new Option('请选择', ''), new Option('同意', '1'), new Option('不同意', '0'));
                            decision.val(value == null ? '' : String(value)).appendTo(td).on('change', function () {
                                row.REVIEW_DECISION = decision.val();
                                markDetailCell(td, row, field);
                            });
                            markDetailCell(td, row, field);
                        } else if (value != null) td.text(Number(value) ? '同意' : '不同意');
                        else if (source === 'SELF' && row.RESULT_CODE === 'APPROVED') td.text('同意');
                        else if (source === 'SELF' && row.RESULT_CODE === 'REJECTED') td.text('不同意');
                        return;
                    }
                    if (field === 'LINK_REPORT_ID') {
                        if (!Number(row.DEDUCTION)) $('<button type="button" class="btn btn-link btn-xs">')
                            .text(row.LINK_LABEL || '选择已有申报').appendTo(td).on('click', function () {
                                request('linkOptions', {id:row.ID, taskId:form.find('[name=taskId]').val()}, function (data) {
                                    if (!data.rows.length) return layer.msg('没有同年度、本组织可关联的申报');
                                    var panel = $('<div class="list-group">').hide().appendTo(document.body);
                                    var dialog;
                                    data.rows.forEach(function (item) {
                                        var label = [item.RULE_NAME, item.POINTS + ' 分', item.SUBMITTED_DATE, item.ITEM_NOTE].filter(Boolean).join('　');
                                        $('<button type="button" class="list-group-item">').text(label).appendTo(panel).on('click', function () {
                                            row.LINK_REPORT_ID = item.ID;
                                            row.LINK_LABEL = label;
                                            layer.close(dialog);
                                            render();
                                        });
                                    });
                                    dialog = layer.open({type:1,title:'关联已有申报',area:['70%','60%'],content:panel,end:function () { panel.remove(); }});
                                });
                            });
                        return;
                    }
                    if (field === 'RULE_ID') {
                        td.css({'white-space':'pre-wrap','overflow-wrap':'anywhere'});
                        var basis = row.BASIS || (ruleIndex[row.RULE_ID] || {}).BASIS || '';
                        if (editable(field)) {
                            $('<button type="button" class="btn btn-link btn-xs control-label" aria-label="选择计分依据">')
                                .css({'white-space':'inherit','text-align':'left','max-width':'100%','overflow-wrap':'inherit'})
                                .text(basis || '选择计分依据').appendTo(td).on('click', function (event) {
                                    event.stopPropagation();
                                    chooseRule(row);
                                });
                        } else td.text(basis);
                        markDetailCell(td, row, field);
                        return;
                    }
                    if (editable(field)) {
                        var control;
                        if (field === 'PARTY_ID') {
                            var group = $('<div class="input-group input-group-sm">').appendTo(td);
                            var partyName = $('<input class="form-control" readonly aria-label="党组织名称">')
                                .val(partyIndex[row.PARTY_ID] || row.PARTY_NAME || '').appendTo(group);
                            $('<span class="input-group-btn">').appendTo(group).append(
                                $('<button type="button" class="btn btn-default" aria-label="选择党组织名称"><i class="glyphicon glyphicon-search"></i></button>')
                                    .on('click', function () {
                                        selectParty('选择党组织名称', function (id, name) {
                                            if (!partyIndex[id]) {
                                                layer.msg('请选择基层党组织');
                                                return false;
                                            }
                                            checkRule(row, row.RULE_ID, id, function () {
                                                row.PARTY_ID = id;
                                                row.PARTY_NAME = name;
                                                partyName.val(name);
                                                markDetailCell(td, row, field);
                                            });
                                        });
                                    }));
                            markDetailCell(td, row, field);
                            return;
                        } else if (field === 'ITEM_NOTE') {
                            control = $('<textarea rows="2" wrap="soft" maxlength="500" aria-label="积分说明">')
                                .addClass('form-control input-sm').val(row[field] || '');
                        } else if (field === 'EVENT_DATE_TEXT') {
                            control = $('<input type="date" aria-label="事项日期">').addClass('form-control input-sm').val(row[field] || '');
                        } else if (field === 'POINTS') {
                            control = $('<input maxlength="16" aria-label="分值">').addClass('form-control input-sm')
                                .val(row[field] == null ? '' : row[field]);
                        } else {
                            control = $('<select aria-label="获奖级别" class="form-control input-sm">').append(new Option('请选择', ''));
                            options(control, levels, '', '', row.AWARD_LEVEL);
                        }
                        control.appendTo(td);
                        markDetailCell(td, row, field);
                        control.on('change input', function () {
                            row[field] = control.val();
                            markDetailCell(td, row, field);
                        });
                    } else {
                        var value = row[field];
                        if (field === 'PARTY_ID') value = row.PARTY_NAME || partyIndex[value];
                        td.text(value == null ? '' : value);
                    }
                    if (field === 'ITEM_NOTE') td.css({'white-space': 'pre-wrap', 'overflow-wrap': 'break-word'});
                });
            });
        }

        request('options', {}, function (data) {
            parties = data.parties;
            levels = data.levels;
            parties.forEach(function (party) { partyIndex[party.ID] = party.PARTY_NAME; });
            data.rules.forEach(function (rule) { ruleIndex[rule.ID] = rule; });
            if (draft) {
                if (!form.find('[name=applicant]').val()) setApplicant('applicant', data.applicant, data.applicantName);
                if (!form.find('[name=party]').val()) setApplicant('party', data.myParty, partyIndex[data.myParty]);
                if (!form.find('[name=department]').val()) setApplicant('department', data.dept, data.deptName);
            }
            if (draft && !rows.length) rows.push({});
            render();
            loaded = true;
            optionsReady.resolve();
        });
        $('#score-add-row').on('click', function () {
            if (!loaded) return;
            rows.push({});
            emptyDetails.hide();
            render(Math.ceil(rows.length / pageSize));
        });
        $('#score-remove-row').on('click', function () {
            var selected = detailGrid.jqGrid('getGridParam', 'selarrrow');
            if (!selected.length) return layer.msg('请选择要删除的明细');
            rows = rows.filter(function (row, index) {
                if (selected.indexOf('score-item-' + index) === -1) return true;
                invalidCells.delete(row);
                return false;
            });
            render();
        });
        $('#score-submit').on('click', function () {
            if (!loaded || this.disabled || !validateFields('launch')) return;
            var button = $(this).prop('disabled', true);
            var data = {id: form.find('[name=ID]').val(), source: source, year: $('#score-form-year').val(), items: JSON.stringify(rows)};
            if (admin) ['applicant', 'party', 'department'].forEach(function (field) { data[field] = form.find('[name="' + field + '"]').val(); });
            request('launch', data, function (result) {
                if (result.taskUrl) {
                    var taskUrl = result.taskUrl.replace(/&amp;/g, '&');
                    window.location.replace(taskUrl + (taskUrl.indexOf('?') === -1 ? '?' : '&') + 'scoreLaunch=1');
                } else {
                    returnToList();
                }
            }, true).always(function () { button.prop('disabled', false); });
        });
        form.on('party-score-save-task', function (event, callback, submitting) {
            if (!loaded) return layer.msg('请等待表单加载完成');
            if (submitting && !validateFields('submit')) return;
            var task = form.find('[name=taskId]').val();
            if (!task) return;
            var data = {id: form.find('[name=ID]').val(), taskId: task};
            var officeProcess = form.attr('data-office-process') === 'true';
            if (officeProcess) data.items = JSON.stringify(rows);
            else data.item = JSON.stringify(rows[0]);
            request(officeProcess ? 'saveOfficeTask' : 'saveTask', data, function () {
                if (callback) callback();
            }, true);
        });
    }

    $(function () {
        var mode = $('.pb-party-score').data('mode');
        if (mode === 'manage') manage();
        if (mode === 'summary') annualSummary();
        if (mode === 'form') form();
        if (mode === 'indicators') indicators();
        if (mode === 'indicatorForm') indicatorForm();
    });
})(jQuery);
