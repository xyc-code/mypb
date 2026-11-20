(function (window, $) {
    'use strict';
    var root = $('#dues-form'), grid = $('#dues-items'), base = 'platform/avicit/pb/partydues/';
    var names = ['MEMBER_NAME', 'IDENTITY_NO', 'POST_SALARY', 'BASIC_SALARY', 'BONUS', 'SENIORITY_SALARY', 'MEDICAL_INSURANCE', 'LARGE_MEDICAL_INSURANCE', 'PENSION_INSURANCE', 'HOUSING_FUND', 'ENTERPRISE_ANNUITY', 'UNEMPLOYMENT_INSURANCE', 'TAX_BASE', 'INCOME_TAX', 'DUES_BASE', 'PAYABLE_DUES', 'ACTUAL_DUES', 'REMARKS'];
    var labels = ['姓名', '身份证号', '岗位工资', '基础工资', '奖金', '工龄工资', '医疗保险', '大额医疗保险', '养老保险', '公积金', '企业年金', '失业保险', '扣税基数', '个人所得税', '党费基数', '上交党费', '实交党费', '备注'];
    function DuesBusiness() {
        if (window.DefaultForm) window.DefaultForm.call(this);
        this.id = root.attr('data-id'); this.formcode = 'DFJS'; this.version = 0;
        this.isNew = root.attr('data-new') === 'true';
        this.editable = false; this.ready = false; this.busy = false; this.lookup = null; this.last = null; this.counter = 0;
        this.entryId = new URLSearchParams(window.location.search).get('entryId') || '';
    }
    DuesBusiness.prototype = window.DefaultForm ? Object.create(window.DefaultForm.prototype) : {};
    DuesBusiness.prototype.constructor = DuesBusiness;
    DuesBusiness.prototype.controls = function () {
        $('#dues-item-add,#dues-item-delete,#dues-calculate,#dues-save').toggle(this.editable).prop('disabled', this.busy || !this.ready || !!this.lookup);
        $('#dues-items-wrap input').prop('disabled', this.busy);
        $('#dues-new-party-select,#dues-back').toggleClass('disabled', this.busy);
        $('#dues-new-year,#dues-new-month,#dues-back').prop('disabled', this.busy);
        resizeItems();
    };
    DuesBusiness.prototype.endEdit = function () {
        if (this.lookup) { layer.msg('请等待用户信息加载完成'); return false; }
        if (!this.last) return true;
        if (!grid.jqGrid('saveRow', this.last, {url: 'clientArray'})) return false;
        this.last = null; return true;
    };
    DuesBusiness.prototype.accept = function (r) {
        var self = this;
        this.version = r.main.VERSION; this.editable = r.editable; this.last = null;
        grid.jqGrid('clearGridData');
        $.each(r.items || [], function (_, row) {
            // PB escapes strings in JSON responses; decode once before jqGrid safely encodes cell text.
            $.each(names, function (_, name) { if (typeof row[name] === 'string') row[name] = $.jgrid.htmlDecode(row[name]); });
            row.GRID_ID = row.ID; grid.jqGrid('addRowData', row.GRID_ID, row);
        });
        $.each(names, function (i, name) { grid.jqGrid('setColProp', name, {editable: self.editable && (i < 12 || i === 17)}); });
        this.ready = true; this.controls();
    };
    DuesBusiness.prototype.initFormData = function () {
        var self = this;
        if (this.isNew) {
            var now = new Date(); $('#dues-new-year').val(now.getFullYear()); $('#dues-new-month').val(now.getMonth() + 1);
            this.accept({main: {VERSION: 0}, editable: true, items: []}); return;
        }
        $.getJSON(base + 'detail', {id: this.id, entryId: this.entryId}).done(function (r) {
            if (r && r.ok) self.accept(r); else { self.ready = false; self.controls(); layer.alert(r && r.message || '加载失败'); }
        }).fail(function () { self.ready = false; self.controls(); layer.alert('加载失败，请刷新'); });
    };
    DuesBusiness.prototype.save = function (callback) {
        var self = this;
        if (!this.ready || this.busy) return false;
        if (!this.editable) { if (callback) callback(); return true; }
        if (!this.endEdit()) return false;
        var rows = grid.jqGrid('getRowData');
        $.each(rows, function (_, row) { delete row.GRID_ID; });
        var data = {id: this.id, version: this.version, entryId: this.entryId, items: rows};
        if (this.isNew) {
            data.partyId = $('#dues-new-party-id').val(); data.year = Number($('#dues-new-year').val()); data.month = Number($('#dues-new-month').val());
            if (!data.partyId || !Number.isInteger(data.year) || data.year < 1 || data.year > 9999) { layer.msg('请选择党支部及有效年月'); return false; }
        }
        this.busy = true; this.controls();
        $.post(base + (this.isNew ? 'manualStart' : 'save'), {data: JSON.stringify(data)}, null, 'json')
            .done(function (r) {
                if (r && r.ok) {
                    if (self.isNew) {
                        self.ready = false;
                        layer.alert('已生成对应党支部组织委员的拟稿待办', function (index) { layer.close(index); window.location.href = base + 'manage'; });
                    } else { self.accept(r); if (callback) callback(); }
                }
                else layer.alert(r && r.message || '保存失败');
            }).fail(function () { layer.alert('保存请求未完成，请刷新核对数据后重试'); })
              .always(function () { self.busy = false; self.controls(); });
        return true;
    };
    DuesBusiness.prototype.afterControlFormInput = function () { this.controls(); };
    DuesBusiness.prototype.afterCreateButtons = function () { this.controls(); };
    var business = new DuesBusiness(), columns = [{name: 'GRID_ID', key: true, hidden: true}, {name: 'ID', hidden: true}];
    function resizeItems() {
        if (!grid[0].grid || !root.is(':visible')) return;
        grid.jqGrid('setGridWidth', $('#dues-items-wrap').width());
        var top = $('#gview_dues-items .ui-jqgrid-bdiv').offset().top - $(window).scrollTop();
        grid.jqGrid('setGridHeight', Math.max(160, Math.min(380, $(window).height() - top - 32)));
    }
    function editItem(id) {
        if (!business.editable || business.busy || business.last === id || !business.endEdit()) return;
        grid.jqGrid('editRow', id, {keys: false}); business.last = id;
    }
    function memberElement(value, options) {
        var editor = $('<div class="input-group input-group-sm">'), fieldId = options.id;
        $('<input type="hidden">').attr('id', fieldId + '_user').appendTo(editor);
        var name = $('<input class="form-control" readonly placeholder="请选择用户">').attr('id', fieldId + '_name').val(value).appendTo(editor);
        var button = $('<span class="input-group-addon" role="button" tabindex="0" aria-label="选择用户"><i class="glyphicon glyphicon-user"></i></span>').appendTo(editor);
        function select() {
            if (business.busy || business.lookup || !business.editable) return;
            var rowId = business.last, oldName = name.val();
            var identity = $(document.getElementById(rowId + '_IDENTITY_NO')), oldIdentity = identity.val();
            new H5CommonSelect({type: 'userSelect', idFiled: fieldId + '_user', textFiled: fieldId + '_name', selectModel: 'single',
                callBack: function (user) {
                    if (business.last !== rowId) return;
                    identity.val('');
                    if (!user.userids) { name.val(''); return; }
                    business.lookup = $.getJSON(base + 'member', {userId: user.userids}).done(function (r) {
                        if (r && r.ok) {
                            name.val($.jgrid.htmlDecode(r.member.MEMBER_NAME));
                            identity.val($.jgrid.htmlDecode(r.member.IDENTITY_NO || ''));
                        } else { name.val(oldName); identity.val(oldIdentity); layer.alert(r && r.message || '读取用户信息失败'); }
                    }).fail(function () { name.val(oldName); identity.val(oldIdentity); layer.alert('读取用户信息失败，请重试'); })
                      .always(function () { business.lookup = null; business.controls(); });
                    business.controls();
                }});
        }
        name.on('click', select); button.on('click', select).on('keydown', function (event) {
            if (event.key === 'Enter' || event.key === ' ') { event.preventDefault(); select(); }
        });
        return editor[0];
    }
    $.each(names, function (i, name) {
        var column = {name: name, label: labels[i], width: i === 0 || i === 1 ? 190 : i === 17 ? 240 : 110, editable: false,
            editoptions: {maxlength: i === 0 ? 100 : i === 1 ? 50 : i === 17 ? 2000 : 40}};
        if (i === 0) {
            column.edittype = 'custom';
            column.editoptions = {custom_element: memberElement, custom_value: function (element, operation, value) {
                var input = $(element).find('input.form-control');
                if (operation === 'get') return input.val();
                if (operation === 'set') input.val(value);
            }};
        }
        if (name === 'PAYABLE_DUES') { column.formatter = 'number'; column.formatoptions = {decimalPlaces: 2, thousandsSeparator: '', defaultValue: ''}; }
        columns.push(column);
    });
    grid.jqGrid({datatype: 'local', colModel: columns, cmTemplate: {sortable: false},
        autoencode: true, styleUI: 'Bootstrap', autowidth: true, shrinkToFit: false, height: 380,
        rowNum: 10000, rownumbers: true, toolbar: [true, 'top'], multiselect: true, multiboxonly: true,
        beforeSelectRow: function (id, event) { return !business.busy && $(event.target).is('input.cbox'); },
        onCellSelect: function (id, index) {
            if (grid.jqGrid('getGridParam', 'colModel')[index].name !== 'cb') editItem(id);
        }});
    $('#t_dues-items').append($('#dues-item-toolbar'));
    $(window).on('resize.dues', resizeItems);
    $('#dues-item-add').on('click', function () {
        if (!business.editable || business.busy || !business.endEdit()) return;
        var id = 'new_' + (++business.counter); grid.jqGrid('addRowData', id, {GRID_ID: id, ID: ''}); grid.jqGrid('setSelection', id);
        editItem(id);
    });
    $('#dues-item-delete').on('click', function () {
        if (!business.editable || business.busy) return;
        var ids = grid.jqGrid('getGridParam', 'selarrrow').slice(); if (!ids.length) { layer.msg('请先勾选需要删除的明细'); return; }
        layer.confirm('确认删除勾选的 ' + ids.length + ' 条明细？', {icon: 3, title: '删除明细'}, function (index) {
            layer.close(index); if (business.busy) return;
            $.each(ids, function (_, id) {
                if (business.last === id) business.last = null; grid.jqGrid('delRowData', id);
            });
        });
    });
    $('#dues-save').on('click', function () { business.save(function () { layer.msg('保存成功'); }); });
    $('#dues-calculate').on('click', function () {
        if (!business.editable || business.busy || !business.ready || !business.endEdit()) return;
        var ids = grid.jqGrid('getDataIDs'), rows = grid.jqGrid('getRowData');
        business.busy = true; business.controls();
        $.post(base + 'calculate', {data: JSON.stringify({items: rows})}, null, 'json').done(function (r) {
            if (!r || !r.ok) { layer.alert(r && r.message || '计算失败'); return; }
            $.each(r.items, function (i, row) { grid.jqGrid('setRowData', ids[i], {TAX_BASE: row.TAX_BASE, INCOME_TAX: row.INCOME_TAX, DUES_BASE: row.DUES_BASE, PAYABLE_DUES: row.PAYABLE_DUES, ACTUAL_DUES: row.ACTUAL_DUES}); });
            layer.msg('计算完成，请保存');
        }).fail(function () { layer.alert('计算失败，请重试'); }).always(function () { business.busy = false; business.controls(); });
    });
    $('#dues-back').on('click', function () { if (!business.busy) window.location.href = base + 'manage'; });
    $('#dues-new-party-select').on('click keydown', function (event) {
        if (event.type === 'keydown' && event.key !== 'Enter' && event.key !== ' ') return;
        event.preventDefault(); if (business.busy || !business.isNew) return;
        layer.open({type: 2, title: '选择党支部', area: ['50%', '75%'],
            content: 'platform/avicit/pb/organize/partyOrganization/partyOrganizationController/toPartyOrganizationParentSelect',
            btn: ['确定', '取消'], yes: function (index, layero) {
                var selected = layero.find('iframe')[0].contentWindow.getSelectedNode();
                if (!selected || !selected.id) { layer.msg('请选择党支部'); return; }
                if (business.busy) return;
                $('#dues-new-party-id').val(selected.id); $('#dues-new-party-name').val(selected.text || selected.name); layer.close(index);
            }});
    });
    business.controls();
    if (root.attr('data-flow') === 'true') new window.FlowEditor(business).init();
    else business.initFormData();
}(window, jQuery));
