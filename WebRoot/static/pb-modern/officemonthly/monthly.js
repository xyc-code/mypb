(function () {
    'use strict';
    const root = document.body;
    const base = root.dataset.base;
    const byId = id => document.getElementById('om-' + id);
    const main = byId('main'), drawer = byId('drawer'), notice = byId('notice');
    const types = ['基本组织', '基本队伍', '基本制度', '管理成果及取得荣誉', '信息化开发'];
    const displayTypes = [...types, '党委计划3.0'];
    const labels = {DRAFT: '草稿', PENDING: '待确认', RETURNED: '已退回', TODO: '待反馈', DONE: '已反馈'};
    const query = new URLSearchParams(location.search);
    const scene = query.get('scene');
    let view = scene === 'REMIND' ? 'closing' : scene === 'REPORT' ? 'summary' : 'mine';
    let official = scene === 'REPORT', landing = true;
    let data, following, office, director, participant, editing;
    let month = query.get('month') || '', officeId = query.get('officeId') || '';
    let type = '', status = '', keyword = '', sequence = 0, saving = false, timer;

    function esc(value) {
        return String(value == null ? '' : value).replace(/[&<>"']/g, c =>
            ({'&':'&amp;', '<':'&lt;', '>':'&gt;', '"':'&quot;', "'":'&#39;'})[c]);
    }
    function period(value) {
        return value.slice(0, 4) + '年' + Number(value.slice(5)) + '月';
    }
    function shift(value, n) {
        const d = new Date(+value.slice(0, 4), +value.slice(5) - 1 + n, 1);
        return d.getFullYear() + '-' + ('0' + (d.getMonth() + 1)).slice(-2);
    }
    function option(value, text, selected) {
        return `<option value="${esc(value)}"${value === selected ? ' selected' : ''}>${esc(text)}</option>`;
    }
    function button(action, text, style = '', id = '') {
        return `<button type="button" class="${style}" data-act="${action}" data-id="${esc(id)}">${text}</button>`;
    }
    function toast(text) {
        clearTimeout(timer);
        notice.textContent = text;
        notice.hidden = false;
        timer = setTimeout(() => { notice.hidden = true; }, 3500);
    }
    async function api(action, params) {
        const response = await fetch(base + 'api/' + action, {
            method: 'POST', body: new URLSearchParams(params), headers: {'X-Requested-With':'XMLHttpRequest'}
        });
        const result = await response.json().catch(() => { throw Error('请求失败，请刷新页面并检查登录状态。'); });
        if (!response.ok || !result.success) throw Error(result.message || '操作未完成，请重试。');
        return result;
    }
    const isMe = user => user.id === data.userId;
    const mine = p => p.authorId === data.userId;
    const review = p => p.status === 'PENDING' && p.directorId === data.userId;
    const active = p => p.status === 'ACTIVE';
    const member = p => p.members.find(isMe);
    const related = p => mine(p) || review(p) || (active(p) && member(p));
    const editable = p => mine(p) && (p.status === 'DRAFT' || p.status === 'RETURNED');
    const submitted = p => p.members.filter(m => m.feedback);
    function taskStatus(p) {
        if (!active(p)) return p.status;
        const done = view !== 'plan' && member(p) ? member(p).feedback : submitted(p).length === p.members.length;
        return done ? 'DONE' : 'TODO';
    }

    async function load(keepPosition) {
        const request = ++sequence;
        const top = keepPosition ? window.scrollY : 0;
        const openIds = keepPosition ? Array.from(main.querySelectorAll('.om-progress[aria-expanded=true]'), el => el.dataset.id) : [];
        document.querySelectorAll('[data-view]').forEach(b => b.setAttribute('aria-current', b.dataset.view === view ? 'page' : 'false'));
        main.inert = true;
        main.setAttribute('aria-busy', 'true');
        try {
            const result = await api('load', {officeId, month});
            if (request !== sequence) return;
            data = result;
            officeId = data.officeId || '';
            month = data.month;
            office = data.offices.find(o => o.id === officeId);
            byId('office').innerHTML = data.offices.map(o => option(o.id, o.name, officeId)).join('');
            byId('month').value = month;
            if (!office) {
                main.innerHTML = empty('暂无可查看的科室', '请核对党建部的科室和人员信息。');
                return;
            }
            director = office.directors.some(isMe);
            participant = director || office.staff.some(isMe);
            const next = view === 'closing' ? await api('load', {officeId, month: shift(month, 1)}) : null;
            if (request !== sequence) return;
            following = next;
            render();
            main.querySelectorAll('.om-progress').forEach(el => {
                if (openIds.includes(el.dataset.id)) toggleProgress(el);
            });
            window.scrollTo(0, top);
            if (landing && ['REVIEW','REVISE','FEEDBACK'].includes(scene)) {
                const p = data.plans.find(p => p.id === query.get('id'));
                if (p) openTask(p);
                else toast('该计划已处理或当前不可查看。');
            }
            landing = false;
            if ((view === 'closing' && data.remind) || (view === 'summary' && official && data.report)) {
                const readScene = view === 'closing' ? 'REMIND' : 'REPORT';
                api('read', {officeId, month, scene: readScene}).catch(error => {
                    if (request === sequence) toast(error.message);
                });
            }
        } catch (error) {
            if (request === sequence) main.innerHTML = empty('页面加载失败', error.message, button('retry', '重新加载', 'om-btn'));
        } finally {
            if (request === sequence) {
                main.inert = false;
                main.removeAttribute('aria-busy');
            }
        }
    }

    function empty(title, hint, extra = '') {
        return `<div class="om-empty">
            <svg viewBox="0 0 160 98" aria-hidden="true">
                <ellipse cx="80" cy="87" rx="61" ry="6" fill="#e8edf4"/>
                <path fill="#dce5ef" d="M38 24L93 9l17 66-55 12z"/>
                <g stroke-linecap="round" stroke-linejoin="round">
                    <rect x="55" y="12" width="59" height="73" rx="5" stroke="#b3c2d5" stroke-width="1.7" fill="#fff"/>
                    <path d="M70 26h24" stroke="#b4232d" stroke-width="4"/>
                    <path d="M70 40h31M70 51h31M70 62h18" stroke="#cbd5e3" stroke-width="3"/>
                    <path d="M92 74l3-11 27-27q4-4 8 0t0 8l-27 27z" fill="#cf6570"/>
                    <path d="M95 63l8 8-11 3z" fill="#203653"/>
                    <path d="M34 45h-9m11-8-6-5m8 20-6 6" stroke="#c4d0e0" stroke-width="2"/>
                </g>
            </svg>
            <strong>${esc(title)}</strong><span>${esc(hint)}</span>${extra}</div>`;
    }
    function addPlan(next = false) {
        return participant ? button(next ? 'add-next' : 'add', '＋ 新增计划', 'om-btn om-red') : '';
    }
    function download(kind) {
        const params = new URLSearchParams({officeId, month, kind});
        return `<a class="om-btn" href="${esc(base + 'export?' + params)}">
            <svg aria-hidden="true" viewBox="0 0 20 20"><path d="M10 2v11m-4-4 4 4 4-4M3 13v4h14v-4"/></svg>导出 Excel</a>`;
    }
    function grouped(plans) {
        return [...displayTypes, ''].map(t => {
            const list = plans.filter(p => (p.type || '') === t);
            if (!list.length) return '';
            return `<section class="om-group">
                <div class="om-headings">
                    <h3>${t || '未选工作类型'}<small>${list.length} 项</small></h3>
                    <span>承担人</span><span>反馈进度</span><span>状态</span><span>操作</span>
                </div>${list.map(row).join('')}</section>`;
        }).join('');
    }
    function toggleProgress(button) {
        const panel = document.getElementById(button.getAttribute('aria-controls'));
        panel.hidden = !panel.hidden;
        button.setAttribute('aria-expanded', String(!panel.hidden));
    }
    function feedbackList(p) {
        return p.members.map(m => `<div class="om-response"><strong>${esc(m.name)}</strong>
            <span>${m.feedback ? esc(m.feedback) : '<em>未报</em>'}</span></div>`).join('');
    }
    function row(p) {
        const state = taskStatus(p), count = submitted(p).length;
        const action = editable(p) ? '编辑' : review(p) ? '确认计划' :
            (active(p) && member(p) && !member(p).feedback ? '填写反馈' : '查看详情');
        const total = p.members.length, id = esc(p.id);
        const progress = active(p) ? `<button class="om-progress" data-act="progress" data-id="${id}"
                aria-expanded="false" aria-controls="om-replies-${id}" title="展开或收起个人反馈">
                <span><b>${count}/${total}</b> 人已反馈</span>
                <span class="om-track" aria-hidden="true"><i style="width:${total ? count / total * 100 : 0}%"></i></span>
            </button>` : '<span class="om-no-progress">—</span>';
        const names = active(p) ? p.members.map(m => {
            const status = m.feedback ? '已反馈' : '未反馈';
            return `<span class="om-person${m.feedback ? ' om-submitted' : ''}" title="${status}">${esc(m.name)}</span>`;
        }).join('') : esc(p.members.map(m => m.name).join('、'));
        return `<article class="om-task">
            <div class="om-task-top">
                <div class="om-copy">
                    <button class="om-content" data-act="task" data-id="${id}">${esc(p.content || '未填写工作内容')}</button>
                    ${p.remark ? `<span class="om-tag">${esc(p.remark)}</span>` : ''}
                    ${p.status === 'PENDING' ? `<small>提交人　${esc(p.authorName)}</small>` : ''}
                </div>
                <div class="om-assignees"><small>承担人</small>${names || '待选择'}</div>
                ${progress}
                <span class="om-state om-${state}">${labels[state]}</span>
                ${button('task', action, action === '查看详情' ? 'om-btn' : 'om-btn om-outline', p.id)}
            </div>
            ${p.status === 'RETURNED' && p.reason ? `<p class="om-reason">退回原因　${esc(p.reason)}</p>` : ''}
            ${active(p) ? `<div class="om-replies" id="om-replies-${id}" hidden>${feedbackList(p)}</div>` : ''}
        </article>`;
    }
    function tasks() {
        if (view === 'mine') return data.plans.filter(related);
        return data.allPlans ? data.plans : data.plans.filter(active);
    }
    function renderTasks() {
        const plans = tasks().filter(p => (!type || p.type === type) && (!status || taskStatus(p) === status) &&
            (!keyword || (p.content || '').toLowerCase().includes(keyword.toLowerCase())));
        const filter = type || status || keyword;
        byId('list').innerHTML = plans.length ? grouped(plans) : filter ?
            empty('没有符合条件的任务', '可更换工作类型、任务状态或关键词。', button('clear', '清空筛选', 'om-btn')) :
            view === 'mine' ? empty('本月暂无个人任务', participant ? '可新增月计划，或切换月份查看其他任务。' : '可在科室月计划中查看已发布的任务。') :
            empty('本月暂无可查看的计划', '可切换月份查看其他计划。');
    }
    function render() {
        if (view === 'summary') return renderSummary();
        if (view === 'closing') return renderClosing();
        const personal = view === 'mine';
        const plans = tasks();
        const statuses = personal || data.allPlans ? ['PENDING','TODO','DONE','DRAFT','RETURNED'] : ['TODO','DONE'];
        const metrics = personal ? ['PENDING','TODO','DONE'].map(key => {
            const count = plans.filter(p => taskStatus(p) === key).length;
            return `<button class="om-stat om-${key}" data-act="filter" data-id="${key}" aria-pressed="${status === key}">
                <span>${labels[key]}</span><b>${count}</b></button>`;
        }).join('') : '';
        main.innerHTML = `${personal && data.remind ? `<div class="om-remind">
            <strong>28 日报送工作计划和总结</strong>${button('closing', '去填报 →')}</div>` : ''}
            <section class="om-paper">
                <div class="om-tools">
                    <div class="om-title"><h2>${personal ? '我的工作' : '科室月计划'}</h2><small>共 ${plans.length} 项</small></div>
                    ${personal ? `<div class="om-stats">${metrics}</div>` : ''}
                    <div class="om-actions">${personal ? '' : download('plan')}${addPlan()}</div>
                </div>
                <div class="om-filters">
                    <select id="om-type" aria-label="工作类型">${option('', '全部工作类型', type)}${displayTypes.map(t => option(t, t, type)).join('')}</select>
                    <select id="om-status" aria-label="任务状态">${option('', '全部状态', status)}${statuses.map(s => option(s, labels[s], status)).join('')}</select>
                    <label class="om-search"><svg viewBox="0 0 20 20" aria-hidden="true"><circle cx="8" cy="8" r="6"/><path d="M13 13l5 5"/></svg>
                        <input id="om-search" type="search" placeholder="搜索工作内容" aria-label="搜索工作内容" value="${esc(keyword)}"></label>
                    ${button('clear', '重置', 'om-clear')}
                </div>
                <div id="om-list"></div>
            </section>`;
        renderTasks();
    }
    function renderClosing() {
        const current = data.plans.filter(p => active(p) && member(p));
        const next = following.plans.filter(related);
        const count = current.filter(p => member(p).feedback).length;
        main.innerHTML = `<div class="om-columns">
            <section class="om-paper">
                <div class="om-tools"><div><small>${period(month)}</small><h2>本月总结</h2></div>
                <span>已反馈 ${count} / ${current.length} 项</span></div>
                ${grouped(current) || empty('本月无待填任务', '本人承担的正式任务会显示在这里。')}
            </section>
            <section class="om-paper">
                <div class="om-tools"><div><small>${period(following.month)}</small><h2>下月计划</h2></div>${addPlan(true)}</div>
                ${grouped(next) || empty('暂无下月计划', participant ? '点击新增计划，安排下月工作。' : '可在科室月计划中查看已发布的任务。')}
            </section>
        </div>`;
    }

    function renderSummary() {
        const report = data.report;
        const plans = official ? (report ? report.plans : []) : data.plans.filter(active);
        const rows = displayTypes.map(t => {
            const group = plans.filter(p => p.type === t);
            return group.map((p, i) => {
                const missing = p.members.filter(m => !m.feedback).map(m => m.name).join('、');
                const content = submitted(p).map(m => esc(m.feedback)).join('<br>');
                return `<tr>${i ? '' : `<th scope="rowgroup" rowspan="${group.length}">${t}</th>`}
                    <td>${esc(p.content)}</td>
                    <td>${esc(p.members.map(m => m.name).join('、'))}</td>
                    <td>${content}${missing ? `<em>未报　${esc(missing)}</em>` : ''}</td>
                    <td>${esc(p.remark || '—')}</td></tr>`;
            }).join('');
        }).join('');
        main.innerHTML = `<section class="om-paper">
            <div class="om-tools">
                <div class="om-switch">${button('live','实时汇总',official ? '' : 'om-selected')}${button('official','正式报送版',official ? 'om-selected' : '')}</div>
                ${!official || report ? download(official ? 'report' : 'summary') : ''}
            </div>
            ${official && !report ? empty('本月尚未报送', '报送后可在这里查看正式版本。') : `
            <div class="om-document">
                <h2>${Number(month.slice(5))}月份工作总结</h2>
                <div class="om-caption"><strong>${esc(office.name)}　${month.slice(0,4)}年</strong>
                    <span>${official ? '正式报送版 · 截至 ' + esc(report.cutoff) : '实时汇总'}</span></div>
                ${rows ? `<div class="om-table"><table>
                    <colgroup><col width="14%"><col width="28%"><col width="16%"><col width="30%"><col width="12%"></colgroup>
                    <thead><tr><th>工作类型</th><th>工作内容</th><th>承担人</th><th>完成情况</th><th>备注</th></tr></thead>
                    <tbody>${rows}</tbody></table></div>` :
                    empty('暂无汇总内容', '本月没有可查看的工作记录。')}
            </div>`}
        </section>`;
    }

    function showDrawer(title, p, body, actions) {
        editing = p;
        drawer.innerHTML = `<header><div><small>${esc(office.name)}　${period(p.month)}</small><h2 id="om-heading">${title}</h2></div>
            <button aria-label="关闭" data-act="close">×</button></header>
            <div class="om-fields">${body}</div>
            <div id="om-error" role="alert" hidden></div>
            <footer>${actions}</footer>`;
        drawer.showModal();
    }
    function edit(p) {
        const people = new Map();
        office.directors.concat(office.staff).forEach(user => {
            if (!director || isMe(user) || office.staff.some(s => s.id === user.id)) people.set(user.id, user);
        });
        const members = Array.from(people.values()).map(user => {
            const self = !director && isMe(user);
            const selected = self || p.members.some(m => m.id === user.id);
            return `<label><input name="memberIds" type="checkbox" value="${esc(user.id)}"${selected ? ' checked' : ''}${self ? ' disabled' : ''}>
                ${esc(user.name)}${isMe(user) ? '（本人）' : ''}</label>`;
        }).join('');
        const reviewer = p.directorId || (office.directors.length === 1 ? office.directors[0].id : '');
        const returned = p.status === 'RETURNED';
        const body = `${returned && p.reason ? `<p class="om-reason">退回原因　${esc(p.reason)}</p>` : ''}
            <label>公司季度要点<textarea name="points" rows="2" placeholder="填写本月承接的季度要点">${esc(p.points)}</textarea></label>
            <label>里程碑<textarea name="milestone" rows="2" placeholder="填写阶段目标或关键节点">${esc(p.milestone)}</textarea></label>
            <label>工作内容<textarea name="content" rows="4" placeholder="填写具体工作安排">${esc(p.content)}</textarea></label>
            <div class="om-pair">
                <label>工作类型<select name="type">${option('', '请选择工作类型', p.type)}${types.map(t => option(t, t, p.type)).join('')}</select></label>
                <label>备注<select name="remark">${option('', '请选择', p.remark)}${['承接任务','临时任务'].map(t => option(t, t, p.remark)).join('')}</select></label>
            </div>
            <fieldset><legend>承担人 <small>可多选</small></legend><div class="om-people">${members}</div></fieldset>
            ${director ? '' : `<label>确认主任<select name="directorId">${option('', '请选择主任', reviewer)}${office.directors.map(u => option(u.id, u.name, reviewer)).join('')}</select></label>`}`;
        showDrawer(p.id ? '编辑计划' : '新增计划', p, body,
            (p.status === 'DRAFT' ? button('delete', '删除草稿', 'om-remove') : '') +
            button('close','取消','om-btn') + (returned ? '' : button('draft','保存草稿','om-btn')) +
            button('submit', director ? '发布计划' : returned ? '重新提交' : '提交确认', 'om-btn om-red'));
    }
    function openTask(p) {
        if (editable(p)) return edit(p);
        const feedback = active(p) && member(p) && !member(p).feedback;
        const details = [
            ['提交人', p.authorName], ['工作类型', p.type], ['备注', p.remark],
            ['公司季度要点', p.points], ['里程碑', p.milestone], ['工作内容', p.content],
            ['承担人', p.members.map(m => m.name).join('、')]
        ].map(([key, value]) => `<dt>${key}</dt><dd>${esc(value || '—')}</dd>`).join('');
        let body = `<dl>${details}</dl>`, actions = button('close', '关闭', 'om-btn'), title = '计划详情';
        if (active(p)) body += `<h3>任务反馈</h3>${feedbackList(p)}`;
        if (feedback) {
            title = '填写反馈';
            body += `<label>我的反馈<textarea name="feedback" rows="5" placeholder="填写本月完成情况，提交后不能修改"></textarea></label>`;
            actions += button('feedback', '提交反馈', 'om-btn om-red');
        } else if (review(p)) {
            title = '确认计划';
            body += `<label>退回原因<textarea name="reason" rows="3" placeholder="需要退回修改时可填写"></textarea></label>`;
            actions += button('return', '退回', 'om-btn om-outline') + button('approve', '确认发布', 'om-btn om-red');
        }
        showDrawer(title, p, body, actions);
    }

    async function save(action) {
        if (saving) return;
        const value = key => drawer.querySelector(`[name="${key}"]`).value.trim();
        const id = editing.id;
        let route, params = {id}, message;
        if (action === 'submit' || action === 'draft') {
            const ids = Array.from(drawer.querySelectorAll('input:checked'), el => el.value);
            const submit = action === 'submit';
            route = 'save';
            params = {id, officeId, month: editing.month, submit, memberIds: ids.join(','),
                directorId: director ? data.userId : value('directorId'), points: value('points'),
                milestone: value('milestone'), content: value('content'), type: value('type'), remark: value('remark')};
            message = !submit ? '草稿已保存' : director ? '计划已发布' : '已提交主任确认';
            if (view === 'plan' && (!submit || !director)) message += '，可在“我的工作”查看';
        } else if (action === 'delete') {
            if (!confirm('确定删除这份计划草稿吗？')) return;
            route = 'delete';
            message = '草稿已删除';
        } else if (action === 'feedback') {
            route = 'feedback';
            params.feedback = value('feedback');
            message = '反馈已提交';
        } else {
            route = 'review';
            params.approve = action === 'approve';
            params.reason = params.approve ? '' : value('reason');
            message = params.approve ? '计划已确认发布' : '计划已退回';
        }
        saving = true;
        byId('error').hidden = true;
        drawer.setAttribute('aria-busy', 'true');
        try {
            await api(route, params);
            drawer.close();
            toast(message);
            await load(true);
        } catch (error) {
            byId('error').textContent = error.message;
            byId('error').hidden = false;
        } finally {
            drawer.removeAttribute('aria-busy');
            saving = false;
        }
    }

    function reset() {
        type = status = keyword = '';
    }
    function navigate(page) {
        view = page;
        official = false;
        reset();
        load();
    }
    root.addEventListener('click', e => {
        const button = e.target.closest('button');
        if (!button || saving) return;
        const {view: page, act, id} = button.dataset;
        if (page) return navigate(page);
        if (act === 'retry') return load();
        if (act === 'prev' || act === 'next') {
            if (!month) return;
            month = shift(month, act === 'next' ? 1 : -1);
            return load();
        }
        if (!office) return;
        switch (act) {
            case 'progress': return toggleProgress(button);
            case 'closing': return navigate('closing');
            case 'live': case 'official':
                official = act === 'official';
                return load();
            case 'clear': reset(); return render();
            case 'filter': status = status === id ? '' : id; return render();
            case 'add': case 'add-next':
                return edit({id:'', month: act === 'add' ? month : following.month, members:[]});
            case 'task':
                return openTask(data.plans.find(p => p.id === id) || following.plans.find(p => p.id === id));
            case 'close': return drawer.close();
            case 'delete': case 'feedback': case 'return': case 'approve': case 'submit': case 'draft':
                return save(act);
        }
    });
    drawer.addEventListener('cancel', e => { if (saving) e.preventDefault(); });
    byId('office').addEventListener('change', e => {
        officeId = e.target.value;
        reset();
        load();
    });
    byId('month').addEventListener('change', e => {
        if (!e.target.value) { e.target.value = month; return; }
        month = e.target.value;
        load();
    });
    main.addEventListener('change', e => {
        if (e.target.id === 'om-type') {
            type = e.target.value;
            renderTasks();
        }
        if (e.target.id === 'om-status') {
            status = e.target.value;
            render();
        }
    });
    main.addEventListener('input', e => {
        if (e.target.id === 'om-search') {
            keyword = e.target.value.trim();
            renderTasks();
        }
    });
    load();
})();
