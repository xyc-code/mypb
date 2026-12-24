(() => {
  'use strict';
  const $ = id => document.getElementById(id);
  const root = document.querySelector('.pb-competency');
  if (root.classList.contains('pb-competency-embedded')) $('batch-toolbar').prepend(root.querySelector('.nav'));
  const apiRoot = 'platform/avicit/pb/competency/';
  let dims = ['懂政策','懂党建','懂理论','会思想工作','会解决实际问题','会带队伍','政治过硬','本领过硬','作风过硬'];
  const fields = ['THEORY_SCORE','BUSINESS_SCORE','INTERVIEW_SCORE','SATISFACTION_SCORE','ACTIVITY_SCORE'];
  const labels = ['理论考试','业务考核','面试成绩','满意度测评','特色活动'];
  const definition = '三懂：懂政策、懂业务、懂管理；三会：会沟通、会协调、会执行；三过硬：政治过硬、作风过硬、能力过硬。';
  const eightDims = ['政治引领能力','党务实操能力','融入业务能力','群众工作能力','组织动员能力','统筹协调能力','风险管控能力','创新攻坚能力'];
  const colors = ['#26b48d','#5e97fb','#f0b24d','#d87980'];
  const currentModel = () => summary && summary.rule;
  const isLegacy = () => !!(currentModel() && currentModel().legacy);
  const scoreFields = () => isLegacy() ? fields : fields.slice(0,3);
  const scoreItems = () => isLegacy() ? '五项' : '三项';
  const levelNames = () => currentModel() ? currentModel().levelNames : ['优秀','合格','基本合格','不合格'];
  const dimensionLabel = n => n >= 95 ? '优势' : n >= 90 ? '待提升' : '短板';
  const names = {overview:'队伍总览',entry:'成绩录入',profile:'个人画像'};
  let batches = [], batchId = '', page = 'overview', curve = 'mean', summary = null, record = null;
  let rows = [], total = 0, current = 1, listSequence = 0, profileSequence = 0, toastTimer, saving = false;
  let modalFocus = null, modalLocked = false, confirmResolve = null, importing = false, reportFormat = 'docx';
  const size = 20, drafts = new Map(), selectedScores = new Map();
  const esc = s => String(s == null ? '' : s).replace(/[&<>"']/g, c => ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
  const fmt = n => n == null ? '—' : Number(n).toFixed(2);
  const icon = n => `<svg class="icon" aria-hidden="true"><use href="#i-${n}"/></svg>`;
  const badge = r => `<span class="badge ${['胜任','优秀'].includes(r.level) ? 'good' : ['基本胜任','合格'].includes(r.level) ? 'normal' : r.level === '基本合格' ? 'basic' : ['不胜任','不合格'].includes(r.level) ? 'weak' : ''}">${esc(r.level)}</span>`;
  const empty = text => `<div class="empty">${esc(text)}</div>`;
  function error(e) { $('page-error').textContent = e.message || String(e); $('page-error').hidden = false; }
  function clearError() { $('page-error').hidden = true; }
  function toast(s) { $('toast').innerHTML = icon('check') + `<span>${esc(s)}</span>`; $('toast').classList.add('show'); clearTimeout(toastTimer); toastTimer = setTimeout(() => $('toast').classList.remove('show'), 3500); }
  async function api(path, data, get = false) {
    const query = data instanceof FormData ? data : new URLSearchParams(data || {});
    const response = await fetch(apiRoot + path + (get && query.toString() ? '?' + query : ''), {method:get ? 'GET' : 'POST', credentials:'same-origin', cache:'no-store', body:get ? undefined : query});
    let json; try { json = await response.json(); } catch (_) { throw new Error('服务器未返回有效数据，请检查登录状态或稍后重试。'); }
    if (!response.ok || !json.ok) throw new Error(json.message || '操作失败'); return json;
  }
  async function canDiscard() {
    if (!drafts.size) return true;
    modal('放弃未保存的修改？', `<p class="dialog-copy">还有 <strong>${drafts.size} 条</strong>成绩尚未保存，放弃后将恢复为已保存的数据。</p><div class="modal-actions"><button class="button" data-dismiss-modal autofocus>继续编辑</button><button class="button warning" id="discard-confirm">放弃修改</button></div>`, {size:'compact', tone:'warning', mark:'alert'});
    return new Promise(resolve => { confirmResolve=resolve; $('discard-confirm').onclick=()=>closeModal(true); });
  }
  function modal(title, html, options = {}) {
    if ($('comp-modal').hidden) modalFocus=document.activeElement;
    modalLocked=!!options.locked;
    const panel=$('comp-modal').querySelector('.modal');
    panel.dataset.size=options.size||'standard'; panel.dataset.tone=options.tone||'info'; panel.setAttribute('aria-busy',String(modalLocked));
    $('modal-title').textContent=title; $('modal-mark').innerHTML=icon(options.mark||'info'); $('modal-body').innerHTML=html;
    $('modal-close').disabled=modalLocked; $('comp-modal').hidden=false; root.classList.add('modal-open');
    root.querySelector('.shell').setAttribute('inert',''); root.querySelector('.sidebar').setAttribute('inert','');
    (panel.querySelector('[autofocus]') || (modalLocked?panel:$('modal-close'))).focus();
  }
  function closeModal(accepted = false) {
    if (modalLocked) return;
    $('comp-modal').hidden=true; root.classList.remove('modal-open');
    root.querySelector('.shell').removeAttribute('inert'); root.querySelector('.sidebar').removeAttribute('inert');
    if (modalFocus && modalFocus.isConnected && !modalFocus.disabled) modalFocus.focus();
    const resolve=confirmResolve; confirmResolve=null; if (resolve) resolve(accepted);
  }
  async function buttonTask(button, label, action) {
    if (button.dataset.busy) return;
    const original=button.innerHTML, disabled=button.disabled;
    button.dataset.busy='true'; button.disabled=true; button.setAttribute('aria-busy','true'); button.innerHTML=`<span class="spinner" aria-hidden="true"></span>${esc(label)}`;
    try { return await action(); }
    finally { button.innerHTML=original; button.disabled=disabled; delete button.dataset.busy; button.removeAttribute('aria-busy'); }
  }
  function importPrompt() {
    const batch=batches.find(b=>b.ID===batchId);
    modal('导入测评成绩', `<p class="dialog-copy">选择 Excel 文件，更新本批次的测评成绩。</p><div class="import-batch">${icon('calendar')}<span>${esc(batch.BATCH_NAME)}</span></div><div class="import-rules"><p>${icon('check')}仅更新匹配到的人员与党组织记录</p><p>${icon('alert')}${scoreItems()}成绩将覆盖原值，空白成绩会清空原值</p></div><div class="modal-actions"><button class="button" data-dismiss-modal>暂不导入</button><button class="button primary" id="import-choose" autofocus>${icon('upload')}选择 Excel 文件</button></div>`, {size:'compact',mark:'upload'});
    $('import-choose').onclick=()=>{closeModal();$('import-file').click();};
  }
  function importResult(result, refreshIssue) {
    const failed=result.failureCount>0;
    const message=failed?(result.successCount?'部分记录需要核对，成功记录已保存。':'本次没有成功导入的记录，请核对下方原因后重试。'):(result.successCount?'成绩已更新，队伍分析与个人画像已同步。':'文件中没有可导入的成绩，请检查文件内容。');
    modal('成绩导入结果', `<p class="dialog-copy">${message}</p><div class="import-counts"><div class="import-count success">${icon('check')}<span>成功 <strong>${result.successCount}</strong> 条</span></div><div class="import-count ${failed?'failure':''}">${icon('alert')}<span>失败 <strong>${result.failureCount}</strong> 条</span></div></div>${refreshIssue?'<p class="modal-error">成绩已处理，页面刷新失败，请关闭弹窗后刷新查看。</p>':''}<div class="import-result-list"><table><thead><tr><th>Excel 行号</th><th>结果</th><th>说明</th></tr></thead><tbody>${result.results.map(r=>`<tr><td>第 ${r.row} 行</td><td><span class="result-badge ${r.success?'success':'failure'}">${r.success?'成功':'失败'}</span></td><td class="result-message">${esc(r.success?scoreItems()+'成绩已更新':r.message)}</td></tr>`).join('')}</tbody></table></div><div class="modal-actions"><button class="button primary" data-dismiss-modal autofocus>我知道了</button></div>`, {tone:failed?'warning':'success',mark:failed?'alert':'check'});
  }
  function blockMarkup(values) {
    if (!values || !values.length) return empty('暂无板块分析');
    return ['三懂','三会','三过硬'].map((name,i) => `<div class="block-row" data-block="${i}"><div class="block-label"><span>${name}<span style="color:#a1adba;font-size:10px;margin-left:8px">${['知识基础','履职实践','素质作风'][i]}</span></span><b>${fmt(values[i])}</b></div><div class="track"><span style="width:${Number(values[i])}%"></span></div></div>`).join('');
  }
  function dimensionMarkup(values) {
    if (!values || !values.length) return empty('暂无能力分析');
    return dims.map((name,i)=>{
      const value=values[i];
      if(value==null)return `<div class="dimension-row"><div class="dimension-label"><span>${esc(name)}</span><b>—</b><span>暂无核算权重</span></div></div>`;
      const tone=value>=95?'good':value>=90?'normal':'weak';
      return `<div class="dimension-row"><div class="dimension-label"><span>${esc(name)}</span><b>${fmt(value)}</b><span class="dimension-tag ${tone}">${dimensionLabel(value)}</span></div><div class="track dimension-track" role="meter" aria-label="${esc(name)}" aria-valuemin="0" aria-valuemax="100" aria-valuenow="${value}"><span class="${tone}" style="width:${value}%"></span></div></div>`;
    }).join('');
  }
  function updateRuleUI() {
    const model=currentModel(), legacy=!!(model&&model.legacy);
    dims=model?model.dimensionNames:eightDims;
    $('team-dimension-caption').textContent=`${legacy?'九':'八'}项能力 · 识别队伍优势与共性短板`;
    $('personal-dimension-title').textContent=`${legacy?'九':'八'}项能力画像`;
    $('structure-title').textContent=legacy?'原九维板块表现':'八维能力表现';
    $('structure-caption').textContent=legacy?'历史批次沿用原评分规则':'按本批次权重计算，识别优势、待提升与短板';
    const selected=$('level-filter').value;
    $('level-filter').innerHTML='<option value="">全部等次</option>'+levelNames().concat('待录齐').map(n=>`<option>${esc(n)}</option>`).join('');
    $('level-filter').value=levelNames().concat('待录齐').includes(selected)?selected:'';
    $('entry-formula').textContent=legacy?'综合分 = 理论 × 30% + 业务 × 40% + 面试 × 30%':'综合分 = 已计分能力维度的平均分';
    if(legacy) {
      $('scoring-text').textContent=page==='overview'?'首页综合分＝理论×30%＋业务×40%＋面试×30%，按95/85分判定等次。':'本批次沿用原九维规则：五项齐全后，综合分＝理论×30%＋业务×40%＋面试×30%，保留两位后按95/85分判定胜任／基本胜任／不胜任。';
    } else {
      $('scoring-text').textContent='三项成绩录齐后，各维度按理论、业务、面试的原权重比例折算，综合分取已计分维度的算术平均值，均保留两位小数。95分及以上优秀，90至不足95分合格，85至不足90分基本合格，低于85分不合格。维度95分及以上为优势，90至不足95分为待提升，低于90分为短板。';
    }
    $('rule-snapshot').textContent=model?`本批次规则：${model.name}；后续配置变更不影响本批次。`:'';
  }
  function radar(values, label) {
    if (!values || values.length !== dims.length) return empty('暂无能力画像');
    const cx=300, cy=188, radius=130;
    const point=(i,r) => { const a=(i*360/dims.length-90)*Math.PI/180; return [cx+Math.cos(a)*r,cy+Math.sin(a)*r]; };
    const polygon=r => dims.map((_,i) => point(i,r).join(',')).join(' ');
    const grid=[20,40,60,80,100].reverse().map(n => `<polygon points="${polygon(radius*n/100)}" fill="${n===100?'#f9fbfe':'none'}" stroke="#e5ecf4"/>`).join('');
    const axes=dims.map((_,i) => {const p=point(i,radius);return `<line x1="${cx}" y1="${cy}" x2="${p[0]}" y2="${p[1]}" stroke="#e5ecf4"/>`;}).join('');
    const refs=[[90,'#c3a36c'],[95,'#8da6c2']].map(([n,c]) => `<polygon points="${polygon(radius*n/100)}" fill="none" stroke="${c}" stroke-dasharray="3 4"/>`).join('');
    const data=[];
    values.forEach((v,i)=>{if(v!=null)data.push(point(i,radius*v/100));});
    const trace=data.length>=3?`<polygon points="${data.join(' ')}" fill="#3478f6" fill-opacity=".13" stroke="#3478f6" stroke-width="2.4"/>`:data.map(([x,y])=>`<circle cx="${x}" cy="${y}" r="4" fill="#3478f6"/>`).join('');
    const text=dims.map((n,i)=>{const p=point(i,164), anchor=Math.abs(p[0]-cx)<5?'middle':p[0]>cx?'start':'end';return `<text x="${p[0]}" y="${p[1]-2}" text-anchor="${anchor}">${n}<tspan x="${p[0]}" dy="17" style="font-size:12px;fill:#3f79d3">${fmt(values[i])}</tspan></text>`;}).join('');
    return `<svg class="radar" viewBox="0 0 600 390" role="img" aria-label="${esc(label)}">${grid}${axes}${refs}${trace}${text}</svg>`;
  }
  function renderCurve() {
    const keys={mean:'dimensions',max:'maxDimensions',min:'minDimensions'}, text={mean:'队伍均值',max:'逐维度最高分',min:'逐维度最低分'};
    $('team-radar').innerHTML=radar(summary && summary[keys[curve]],text[curve]); $('curve-name').textContent=text[curve];
  }
  function renderOverview() {
    const s=summary || {people:0,records:0,completed:0,counts:[0,0,0,0],blocks:[],weakDimensions:[]};
    const metrics=[['应参加人数',s.people,'人',`本批次去重 · 测评记录 ${s.records} 条`,'users'],['综合平均分',fmt(s.mean),'分',s.completed ? `成绩区间 ${fmt(s.min)} — ${fmt(s.max)}` : '暂无完整成绩','chart'],['已完成测评',s.completed,'条',`共 ${s.records} 条记录 · 未完成 ${s.records-s.completed} 条`,'award'],['需重点提升',s.counts[s.counts.length-1],'条','综合得分低于85分','target']];
    $('metrics').innerHTML=metrics.map(m=>`<div class="metric"><div class="metric-label">${m[0]}<span class="metric-icon">${icon(m[4])}</span></div><div class="metric-value">${m[1]}<small>${m[2]}</small></div><div class="metric-foot">${m[3]}</div></div>`).join('');
    renderCurve(); $('team-blocks').innerHTML=isLegacy()?blockMarkup(s.blocks):dimensionMarkup(s.dimensions);
    $('team-insight').innerHTML=s.completed ? `<h3>${s.weakDimensions.length ? '共性短板优先关注' : '已计分能力均达到90分'}</h3><p>${s.weakDimensions.length ? s.weakDimensions.map(i=>`${dims[i]} ${fmt(s.dimensions[i])}分`).join('、') : '建议持续关注个体差异。'}</p>` : '<h3>暂无可核算成绩</h3><p>请录齐理论考试、业务考核和面试成绩。</p>';
    $('distribution-count').textContent=`完整记录 ${s.completed} 条`;
    $('distribution').innerHTML=s.completed ? `<div class="distribution-bar">${s.counts.map((n,i)=>`<span style="width:${n/s.completed*100}%;background:${colors[i]}"></span>`).join('')}</div><div class="distribution-labels">${levelNames().map((n,i)=>`<span><i class="dot" style="background:${colors[i]}"></i>${n} ${s.counts[i]}条</span>`).join('')}</div>` : empty('暂无等次分布');
    $('team-chart-note').textContent='首页按理论考试、业务考核和面试三项成绩核算，兼职按党组织分别统计。';
  }
  function nameCell(r) {return `<div class="name-cell"><span class="name-initial">${esc(r.MEMBER_NAME.slice(0,1))}</span><div>${esc(r.MEMBER_NAME)}<div style="font-size:10px;color:#9aa6b3;margin-top:1px">${esc(r.PARTY_NAME)}</div></div></div>`;}
  function pagination(target) {$(target).innerHTML=`第 ${current} / ${Math.max(1,Math.ceil(total/size))} 页<button class="pager" data-step="-1" ${current<=1?'disabled':''}>上一页</button><button class="pager" data-step="1" ${current*size>=total?'disabled':''}>下一页</button>`;}
  function updateSelection() {
    const boxes=$('people-table').querySelectorAll('[data-select-score]');
    let checked=0;
    boxes.forEach(box=>{
      box.checked=selectedScores.has(box.dataset.selectScore);
      box.closest('tr').classList.toggle('selected',box.checked);
      if(box.checked)checked++;
    });
    const all=$('select-page');
    all.disabled=!boxes.length;
    all.checked=checked>0&&checked===boxes.length;
    all.indeterminate=checked>0&&checked<boxes.length;
    $('delete-selected').disabled=!selectedScores.size;
    $('selected-count').textContent=selectedScores.size?'('+selectedScores.size+')':'';
  }
  function renderList() {
    $('people-table').innerHTML=rows.map(r=>`<tr><td class="pick-score print-hide"><input type="checkbox" data-select-score="${esc(r.ID)}" aria-label="选择 ${esc(r.MEMBER_NAME+' · '+r.PARTY_NAME)}"></td><td>${nameCell(r)}</td>${fields.slice(0,3).map(f=>`<td class="number">${fmt(r[f])}</td>`).join('')}<td class="number">${fmt(r.total)}</td><td>${badge(r)}</td><td class="weak-text">${r.complete?dims[r.weakIndex]:'待录齐'}</td><td class="row-actions print-hide"><button class="text-link" data-person="${esc(r.ID)}">查看画像 →</button><button class="text-link" data-delete-score="${esc(r.ID)}" aria-label="删除 ${esc(r.MEMBER_NAME+' · '+r.PARTY_NAME)} 的测评记录">删除</button></td></tr>`).join('') || '<tr><td colspan="9">'+empty(batchId?'当前条件下没有测评记录':'请先新建测评批次')+'</td></tr>';
    updateSelection();
    $('table-count').textContent=`${total} 条`; $('table-summary').textContent=`显示 ${rows.length} 条，共 ${total} 条测评记录`; pagination('overview-pager');
    $('entry-count').textContent=`${total} 条`;
    const columns=scoreFields();
    $('entry-head').innerHTML=`<th>姓名 / 党组织</th>${columns.map((_,j)=>`<th>${labels[j]}</th>`).join('')}<th>综合得分</th>`;
    $('entry-table').innerHTML=rows.map((r,i)=>{const d=drafts.get(r.ID);return `<tr class="${d?'pending':''}"><td>${nameCell(r)}</td>${columns.map((f,j)=>`<td><input class="score-input" type="text" inputmode="decimal" value="${esc(d?d[f]:r[f])}" data-row="${i}" data-col="${j}" aria-label="${esc(r.MEMBER_NAME+' '+labels[j])}"></td>`).join('')}<td class="number" id="draft-total-${i}">${d?'待保存':fmt(r.total)}</td></tr>`;}).join('') || `<tr><td colspan="${columns.length+2}">`+empty(batchId?'当前批次没有可见人员，请检查任职名单或刷新人员':'请先新建测评批次')+'</td></tr>';
    $('entry-summary').textContent=`本页 ${rows.length} 条，共 ${total} 条`; pagination('entry-pager'); status();
  }
  function status() {$('save-entry').disabled=saving||!drafts.size;$('cancel-entry').disabled=saving||!drafts.size;$('save-status').classList.toggle('has-drafts',drafts.size>0);$('save-status').textContent=drafts.size?`${drafts.size} 条记录尚未保存；保存成功后更新综合分与画像。`:`修改成绩后请保存，允许暂存缺项；${scoreItems()}录齐后生成综合分。`;}
  async function loadList() {
    const seq=++listSequence;
    if(!batchId){rows=[];total=0;renderList();return;}
    const data=await api('scores',{batchId,page:current,size,overview:page==='overview',keyword:page==='overview'?$('person-search').value.trim():'',level:page==='overview'?$('level-filter').value:''},true);
    if(seq!==listSequence)return;
    const last=Math.max(1,Math.ceil(data.total/size));
    if(current>last){current=last;return loadList();}
    rows=data.rows;total=data.total;renderList();
  }
  async function loadSummary() {const id=batchId, next=id?(await api('overview',{batchId:id},true)).summary:null;if(id!==batchId)return;summary=next;updateRuleUI();renderOverview();renderActions();}
  function confirmDeleteScore(row) {
    const items=row?[{id:row.ID,version:row.VERSION}]:Array.from(selectedScores,([id,version])=>({id,version}));
    if(!items.length)return;
    const otherPages=items.length-rows.filter(r=>selectedScores.has(r.ID)).length;
    const copy=row?`将删除 <strong>${esc(row.MEMBER_NAME)} · ${esc(row.PARTY_NAME)}</strong> 在本批次的测评记录和已录成绩。`:`将删除本批次已选的 <strong>${items.length} 条</strong>测评记录和已录成绩。${otherPages>0?`其中 ${otherPages} 条来自其他页。`:''}`;
    const params=row?{batchId,id:row.ID,version:row.VERSION}:{batchId,rows:JSON.stringify(items)};
    confirmDelete(row?'删除测评记录？':'批量删除测评记录？',copy,'点击「刷新人员」时，仍符合条件的书记会以空白成绩重新加入。',row?'scores/delete':'scores/deleteBatch',params,async()=>{
      items.forEach(({id})=>{
        selectedScores.delete(id);
        drafts.delete(id);
        if(record&&record.ID===id)record=null;
      });
      await Promise.all([loadSummary(),loadList()]);
      toast(row?'已删除测评记录':`已删除 ${items.length} 条测评记录`);
    });
  }
  function confirmDeleteBatch() {
    const batch=batches.find(b=>b.ID===batchId);
    if(!batch||batch.ID!==$('batch-select').value)return;
    const copy=`将删除 <strong>${esc(batch.BATCH_NAME)}</strong>（${esc(batch.EVAL_DATE)}）及该批次的全部参评记录和成绩。`;
    confirmDelete('删除批次？',copy,'删除后无法恢复，其他批次不受影响。','batch/delete',{batchId,version:batch.VERSION},async()=>{
      drafts.clear();selectedScores.clear();record=null;batchId='';
      summary=null;rows=[];total=0;current=1;
      $('person-search').value='';$('level-filter').value='';
      renderList();renderProfile();renderOverview();renderActions();
      await loadBatches();
      toast('已删除批次');
    });
  }
  function confirmDelete(title,copy,note,path,params,refresh) {
    clearError();
    modal(title, `<p class="dialog-copy">${copy}</p><p class="card-caption">${note}</p><p id="delete-score-error" class="modal-error" role="alert"></p><div class="modal-actions"><button class="button" id="delete-score-cancel" data-dismiss-modal autofocus>取消</button><button class="button warning" id="delete-score-confirm">确认删除</button></div>`, {size:'compact',tone:'warning',mark:'alert'});
    const button=$('delete-score-confirm'), cancel=$('delete-score-cancel');
    button.onclick=()=>buttonTask(button,'正在删除',async()=>{
      modalLocked=true;
      $('modal-close').disabled=true;
      cancel.disabled=true;
      $('delete-score-error').textContent='';
      let deleted=false;
      try {
        await api(path,params);
        deleted=true;
        await refresh();
      } catch(ex) {
        if(deleted)error(new Error('删除成功，请刷新页面查看最新数据。'));
        else $('delete-score-error').textContent=ex.message;
      } finally {
        modalLocked=false;
        $('modal-close').disabled=false;
        cancel.disabled=false;
        if(deleted){closeModal();$(path==='batch/delete'?'batch-select':'person-search').focus();}
      }
    });
  }
  async function loadProfile(id) {
    const seq=++profileSequence;
    if(!id){record=null;renderProfile();renderActions();return;}
    const result=await api('detail',{id},true);if(seq!==profileSequence||page!=='profile'||result.record.BATCH_ID!==batchId)return;record=result.record;renderProfile();renderActions();
  }
  function renderProfile() {
    const r=record;
    if(!r){$('profile-banner').innerHTML=empty('请选择测评人员');['personal-radar','personal-analysis','recommendations'].forEach(id=>$(id).innerHTML='');$('personal-note').textContent='';$('recommendation-caption').textContent='';return;}
    $('profile-banner').innerHTML=`<div class="profile-person"><div class="profile-monogram">${esc(r.MEMBER_NAME.slice(0,1))}</div><div><h2>${esc(r.MEMBER_NAME)}</h2><p>${esc(r.PARTY_NAME)} · ${esc(r.POST_NAME)}</p></div></div><div class="profile-result"><div><div class="score-label">综合得分</div><div class="score">${fmt(r.total)}<small>/ 100</small></div></div>${badge(r)}</div>`;
    $('personal-radar').innerHTML=radar(r.dimensions,'个人能力画像');
    if(!r.complete){
      const noWeight=r.level==='无核算权重';
      $('personal-analysis').innerHTML=empty(noWeight?'本批次暂无可核算的能力维度':scoreItems()+'成绩尚未录齐，暂不生成能力分析');
      $('recommendations').innerHTML=empty(noWeight?'暂无对应建议':`录齐${scoreItems()}后生成对应建议`);
      $('personal-note').textContent=noWeight?'本批次各维度的三项成绩权重均为零。':'0分是有效成绩，空白表示尚未录入。';
      $('recommendation-caption').textContent='';return;
    }
    $('personal-note').textContent=`${isLegacy()?'九项能力沿用历史映射':'八项能力按三项成绩的权重比例折算'}，采用「${r.rule.name}」批次快照。`;
    $('personal-analysis').innerHTML=`<h3>${isLegacy()?'原九维板块':'八维得分与标签'}</h3>${isLegacy()?blockMarkup(r.blocks):dimensionMarkup(r.dimensions)}<h3 style="margin-top:22px">${isLegacy()?'相对优势 · 得分最高三项':'优势维度 · 最高三项'}</h3><div class="ability-chips">${r.advantages.length?r.advantages.map(i=>`<span class="ability-chip">${dims[i]}<b>${fmt(r.dimensions[i])}</b></span>`).join(''):'<span class="card-caption">暂无达到95分的维度</span>'}</div><div class="focus-card"><strong>优先关注：${dims[r.weakIndex]} · ${fmt(r.dimensions[r.weakIndex])}分</strong><p>本次相对最低项，同分按本批次维度顺序选取。</p></div>`;
    $('recommendation-caption').textContent=`围绕「${dims[r.weakIndex]}」提供行动参考`;
    $('recommendations').innerHTML=r.suggestions.map((s,i)=>`<div class="recommendation"><span class="step-no">0${i+1}</span><div><h3>${['明确提升方向','结合工作实践','跟踪改进成效'][i]}</h3><p>${esc(s)}</p></div></div>`).join('');
  }
  function renderActions() {
    const disabled=batchId?'':'disabled';
    const reports=`<select id="report-format" aria-label="报告格式"><option value="docx" ${reportFormat==='docx'?'selected':''}>Word 报告</option><option value="pdf" ${reportFormat==='pdf'?'selected':''}>PDF 报告</option></select><button class="button" id="report-download" ${!batchId||(page==='profile'?!(record&&record.complete):!(summary&&summary.reportCompleted))?'disabled':''}>${icon('download')}下载${page==='profile'?'个人':'队伍'}报告</button>`;
    if(page==='overview')$('page-actions').innerHTML=reports+`<button class="button primary" data-page="entry">${icon('edit')}录入成绩</button>`;
    else if(page==='entry')$('page-actions').innerHTML=`<button class="button" id="template-download" ${disabled}>${icon('download')}下载模板</button><button class="button soft" id="import-open" ${disabled}>${icon('upload')}导入成绩</button><button class="button" id="ledger-download" ${disabled}>${icon('download')}导出台账</button>`;
    else $('page-actions').innerHTML=`<select id="person-select" aria-label="选择测评人员"><option value="">请选择人员与党组织</option>${(summary?summary.peopleOptions:[]).map(p=>`<option value="${esc(p.ID)}" ${record&&record.ID===p.ID?'selected':''}>${esc(p.MEMBER_NAME+' · '+p.PARTY_NAME+(p.complete?'':'（待录齐）'))}</option>`).join('')}</select>`+reports;
    $('batch-edit').disabled=!batchId;$('batch-delete').disabled=!batchId;$('roster-refresh').disabled=!batchId;
  }
  function weightsTable(model, editable) {
    if(model.legacy)return '<p class="dialog-copy">原九维批次沿用固定映射及理论30%＋业务40%＋面试30%的规则。</p>';
    const rows=model.dimensionNames.map((name,i)=>{
      const weights=model.weights[i].slice(0,3).map(v=>Math.round(v*100));
      const total=weights.reduce((a,b)=>a+b,0);
      if(editable&&total>0&&total!==10000){
        // 旧快照按三项原比例折算，舍入差额计入权重最大的一项。
        const largest=weights.indexOf(Math.max(...weights));
        weights.forEach((v,j)=>weights[j]=Math.round(v*10000/total));
        weights[largest]+=10000-weights.reduce((a,b)=>a+b,0);
      }
      const cells=weights.map((v,j)=>`<td>${editable?`<input class="weight-input" type="text" inputmode="decimal" value="${v/100}" data-dimension="${i}" data-source="${j}" aria-label="${esc(name+' '+labels[j]+'权重（%）')}">`:v/100+'%'}</td>`).join('');
      return `<tr><th scope="row">${esc(name)}</th>${cells}${editable?`<td id="weight-sum-${i}"></td>`:`<td>${total/100}%</td>`}</tr>`;
    });
    return `<div class="table-scroll weights-scroll"><table class="weights-table"><thead><tr><th>能力维度</th>${labels.slice(0,3).map(n=>`<th>${esc(n)}（%）</th>`).join('')}<th>合计</th></tr></thead><tbody>${rows.join('')}</tbody></table></div>${editable?'':'<p class="card-caption">快照展示三项原始权重。各维度按三项权重比例折算，合计为零的维度不计分。</p>'}`;
  }
  async function editWeights() {
    const data=await api('weights',batchId?{batchId}:{},true), model=data.current;
    modal('权重配置',`<form id="weights-form"><p class="dialog-copy">按能力维度配置三项成绩的权重，每行合计须为100%。保存生成新快照，仅用于之后新建的批次。</p><label>配置名称<input name="name" maxlength="200" value="${esc(model.name)}" autofocus></label>${weightsTable(model,true)}<p class="card-caption">文档中的比例为示例，正式年度权重由党建部门确定。</p>${data.batchRule?`<details class="batch-snapshot"><summary>查看当前批次快照：${esc(data.batchRule.name)}</summary>${weightsTable(data.batchRule,false)}</details>`:''}<div id="weights-error" class="modal-error" role="alert"></div><div class="modal-actions"><button class="button" type="button" data-dismiss-modal>取消</button><button class="button primary" type="submit">${icon('save')}保存为新配置</button></div></form>`,{size:'weights',mark:'layers'});
    const form=$('weights-form'), save=form.querySelector('[type="submit"]');
    function read() {
      const values=Array.from({length:8},()=>Array(3));let valid=true;
      form.querySelectorAll('.weight-input').forEach(input=>{
        const value=input.value.trim(), ok=/^\d{1,3}(\.\d{1,2})?$/.test(value)&&Number(value)<=100;
        input.setAttribute('aria-invalid',String(!ok));values[Number(input.dataset.dimension)][Number(input.dataset.source)]=ok?Math.round(Number(value)*100):null;
      });
      values.forEach((row,i)=>{const total=row.some(v=>v===null)?null:row.reduce((a,b)=>a+b,0);const ok=total===10000;valid=valid&&ok;$('weight-sum-'+i).textContent=total===null?'请检查':(total/100).toFixed(2)+'%';$('weight-sum-'+i).classList.toggle('weight-invalid',!ok);});
      save.disabled=!valid;return valid?values.map(row=>row.map(v=>v/100)):null;
    }
    form.addEventListener('input',read);read();
    form.onsubmit=async e=>{
      e.preventDefault();const values=read();if(!values)return;
      await buttonTask(save,'正在保存',async()=>{
        modalLocked=true;$('modal-close').disabled=true;form.querySelector('[data-dismiss-modal]').disabled=true;
        try{await api('weights/save',{name:form.elements.name.value.trim(),weights:JSON.stringify(values),version:model.version});modalLocked=false;closeModal();toast('新权重配置已保存，已有批次继续使用原快照');}
        catch(ex){$('weights-error').textContent=ex.message;}
        finally{modalLocked=false;$('modal-close').disabled=false;form.querySelector('[data-dismiss-modal]').disabled=false;}
      });
    };
  }
  async function navigate(next,id) {
    clearError();clearTimeout(searchTimer);page=next;current=1;selectedScores.clear();
    ['overview','entry','profile'].forEach(p=>$(p).hidden=p!==page);
    root.querySelectorAll('.nav [data-page]').forEach(b=>{b.classList.toggle('active',b.dataset.page===page);if(b.dataset.page===page)b.setAttribute('aria-current','page');else b.removeAttribute('aria-current');});
    $('crumb').textContent=names[page];updateRuleUI();renderActions();
    if(page==='profile')await loadProfile(id||(record&&record.ID)||(summary&&summary.peopleOptions[0]&&summary.peopleOptions[0].ID));else await loadList();
  }
  async function loadBatches(selected) {
    batches=(await api('batches',{},true)).batches;batchId=selected||batchId||((batches[0]||{}).ID)||'';
    $('batch-select').innerHTML=batches.map(b=>`<option value="${esc(b.ID)}">${esc(b.BATCH_NAME)}</option>`).join('')||'<option value="">暂无批次，请新建</option>';$('batch-select').value=batchId;
    await loadSummary();
    const b=batches.find(b=>b.ID===batchId);$('batch-meta').textContent=b?`${b.EVAL_YEAR}年度 · 测评日期 ${b.EVAL_DATE} · ${scoreItems()}最终成绩人工录入`:'新建批次后按有效书记任职生成人员名单';
    await navigate(page);
  }
  async function editBatch(edit) {
    const newRule=edit?null:(await api('weights',{},true)).current;
    const b=edit?batches.find(x=>x.ID===batchId):{}, today=new Date(), date=`${today.getFullYear()}-${String(today.getMonth()+1).padStart(2,'0')}-${String(today.getDate()).padStart(2,'0')}`;
    modal(edit?'修改批次信息':'新建测评批次',`<form id="batch-form"><p class="dialog-copy">${edit?'调整批次信息，已录入的成绩会完整保留。':'设置本次测评，保存后生成当前可见的书记名单。采用权重：'+esc(newRule.name)+'，保存后按此快照计算。'}</p><label>批次名称<input name="name" maxlength="200" required placeholder="例如：2026 年度书记测评" value="${esc(b.BATCH_NAME||'')}" autofocus></label><div class="form-grid"><label>测评年份<input name="year" type="number" min="1000" max="9999" required value="${b.EVAL_YEAR||today.getFullYear()}"></label><label>测评日期<input name="date" type="date" required value="${b.EVAL_DATE||date}"></label></div><div id="batch-error" class="modal-error" role="alert"></div><div class="modal-actions"><button class="button" type="button" data-dismiss-modal>取消</button><button class="button primary" type="submit">${icon('check')}保存批次</button></div></form>`, {size:'compact',mark:'calendar'});
    $('batch-form').onsubmit=async e=>{
      e.preventDefault();const button=e.target.querySelector('button[type="submit"]');
      await buttonTask(button,'正在保存',async()=>{
        modalLocked=true;$('comp-modal').querySelector('.modal').setAttribute('aria-busy','true');$('modal-close').disabled=true;e.target.querySelector('[data-dismiss-modal]').disabled=true;
        let result;
        try{const data=Object.fromEntries(new FormData(e.target));if(edit){data.id=b.ID;data.version=b.VERSION;}result=await api('batch/save',data);}
        catch(ex){$('batch-error').textContent=ex.message;}
        finally{modalLocked=false;$('comp-modal').querySelector('.modal').setAttribute('aria-busy','false');$('modal-close').disabled=false;e.target.querySelector('[data-dismiss-modal]').disabled=false;}
        if(result){closeModal();if(!edit){drafts.clear();record=null;}await loadBatches(result.batch.ID).catch(error);toast('批次已保存');}
      });
    };
  }
  function updateDraft(input) {
    const i=Number(input.dataset.row), r=rows[i], values=Array.from(root.querySelectorAll(`.score-input[data-row="${i}"]`));
    let valid=true;const data={id:r.ID,version:drafts.has(r.ID)?drafts.get(r.ID).version:r.VERSION};values.forEach((el,j)=>{const raw=el.value.trim(),good=raw===''||(/^\d+(\.\d{1,2})?$/.test(raw)&&Number(raw)<=100);el.classList.toggle('invalid',!good);el.setAttribute('aria-invalid',String(!good));valid=valid&&good;data[fields[j]]=raw;});
    const changed=scoreFields().some(f=>data[f]!==String(r[f]==null?'':r[f]));if(changed){drafts.set(r.ID,data);}else drafts.delete(r.ID);
    input.closest('tr').classList.toggle('pending',changed);$('draft-total-'+i).textContent=changed?'待保存':fmt(r.total);status();return valid;
  }
  async function save() {
    if(saving)return;if(!drafts.size){toast('没有需要保存的修改');return;}
    for(const d of drafts.values())for(const f of scoreFields())if(d[f]!==''&&(!/^\d+(\.\d{1,2})?$/.test(d[f])||Number(d[f])>100)){throw new Error('请填写0—100之间的数字，最多两位小数，或留空暂存。');}
    saving=true;root.setAttribute('inert','');clearError();$('save-entry').innerHTML='<span class="spinner" aria-hidden="true"></span>正在保存';$('save-entry').setAttribute('aria-busy','true');status();
    try{const result=await api('scores/save',{batchId,rows:JSON.stringify(Array.from(drafts.values()))});drafts.clear();await loadSummary();await loadList();toast(`已保存 ${result.saved} 条成绩`);}finally{saving=false;root.removeAttribute('inert');$('save-entry').innerHTML=icon('save')+'保存成绩';$('save-entry').removeAttribute('aria-busy');status();}
  }
  async function download(path,params) {
    const response=await fetch(apiRoot+path+'?'+new URLSearchParams(params),{credentials:'same-origin',cache:'no-store'});
    if(!response.ok||!(response.headers.get('Content-Disposition')||'').includes('attachment')){let message='下载失败，请检查登录状态';try{message=(await response.json()).message||message;}catch(_){}throw new Error(message);}
    const blob=await response.blob(),url=URL.createObjectURL(blob),a=document.createElement('a'),name=(response.headers.get('Content-Disposition')||'').match(/filename\*=UTF-8''([^;]+)/i);a.href=url;a.download=name?decodeURIComponent(name[1]):'测评文件';root.appendChild(a);a.click();a.remove();setTimeout(()=>URL.revokeObjectURL(url),10000);
  }
  $('batch-select').addEventListener('change',async e=>{const next=e.target.value;e.target.value=batchId;if(!await canDiscard())return;drafts.clear();record=null;batchId=next;await loadBatches().catch(error);});
  $('batch-delete').onclick=confirmDeleteBatch;
  $('weights-open').onclick=()=>editWeights().catch(error);
  $('batch-add').onclick=async()=>{if(await canDiscard())await editBatch(false).catch(error);};$('batch-edit').onclick=()=>editBatch(true).catch(error);
  $('roster-refresh').onclick=async()=>{clearError();try{await buttonTask($('roster-refresh'),'正在刷新',async()=>{const result=await api('refresh',{batchId});await loadSummary();if(page!=='profile')await loadList();toast(`补入 ${result.added} 条新增任职记录，原有成绩与任职快照保留。`);});}catch(e){error(e);}};
  $('modal-close').onclick=()=>closeModal();
  $('comp-modal').onclick=e=>{if(e.target===$('comp-modal'))closeModal();};
  root.addEventListener('keydown',e=>{
    if($('comp-modal').hidden)return;
    if(e.key==='Escape'){e.preventDefault();closeModal();}
    if(e.key==='Tab'){
      const focusable=Array.from($('comp-modal').querySelectorAll('button:not(:disabled),input:not(:disabled),select:not(:disabled),[tabindex="0"]')).filter(el=>el.getClientRects().length);
      if(!focusable.length){e.preventDefault();return;}
      const first=focusable[0],last=focusable[focusable.length-1];
      if(e.shiftKey&&document.activeElement===first){e.preventDefault();last.focus();}else if(!e.shiftKey&&document.activeElement===last){e.preventDefault();first.focus();}
    }
  });
  $('save-entry').onclick=()=>save().catch(error);
  $('cancel-entry').onclick=async()=>{if(await canDiscard()){drafts.clear();clearError();root.setAttribute('inert','');try{await loadList();}catch(e){error(e);}finally{root.removeAttribute('inert');}}};
  $('entry-table').addEventListener('input',e=>{if(e.target.matches('.score-input'))updateDraft(e.target);});
  $('entry-table').addEventListener('paste',e=>{
    if(!e.target.matches('.score-input'))return;const text=e.clipboardData.getData('text/plain');if(!/[\t\n]/.test(text))return;e.preventDefault();
    const startRow=Number(e.target.dataset.row),startCol=Number(e.target.dataset.col),matrix=text.replace(/\r/g,'').replace(/\n$/,'').split('\n').map(line=>line.split('\t'));
    if(startRow+matrix.length>rows.length||matrix.some(line=>startCol+line.length>scoreFields().length)){toast(`粘贴区域超出当前页的${scoreItems()}成绩，请调整复制区域或翻页后粘贴。`);return;}
    matrix.forEach((line,di)=>line.forEach((value,dj)=>{const input=root.querySelector(`.score-input[data-row="${startRow+di}"][data-col="${startCol+dj}"]`);input.value=value.trim();updateDraft(input);}));toast('已粘贴，请核对后保存。');
  });
  $('people-table').onchange=e=>{
    const row=rows.find(r=>r.ID===e.target.dataset.selectScore);
    if(!row)return;
    if(e.target.checked)selectedScores.set(row.ID,row.VERSION);else selectedScores.delete(row.ID);
    updateSelection();
  };
  $('select-page').onchange=e=>{
    rows.forEach(r=>{
      if(e.target.checked)selectedScores.set(r.ID,r.VERSION);else selectedScores.delete(r.ID);
    });
    updateSelection();
  };
  $('delete-selected').onclick=()=>confirmDeleteScore();
  let searchTimer;
  function filterList(delay) {
    clearTimeout(searchTimer);selectedScores.clear();updateSelection();
    searchTimer=setTimeout(()=>{selectedScores.clear();current=1;loadList().catch(error);},delay);
  }
  $('person-search').oninput=()=>filterList(250);
  $('level-filter').onchange=()=>filterList(0);
  root.addEventListener('change',e=>{if(e.target.id==='person-select')loadProfile(e.target.value).catch(error);if(e.target.id==='report-format')reportFormat=e.target.value;});
  root.addEventListener('click',async e=>{
    const b=e.target.closest('button');if(!b||b.disabled)return;
    try{
      if(b.hasAttribute('data-dismiss-modal'))closeModal();
      else if(b.dataset.page)await navigate(b.dataset.page);
      else if(b.dataset.person)await navigate('profile',b.dataset.person);
      else if(b.dataset.deleteScore){const row=rows.find(r=>r.ID===b.dataset.deleteScore);if(row)confirmDeleteScore(row);}
      else if(b.dataset.step){current+=Number(b.dataset.step);await loadList();}
      else if(b.dataset.curve){curve=b.dataset.curve;root.querySelectorAll('[data-curve]').forEach(x=>{x.classList.toggle('active',x===b);x.setAttribute('aria-pressed',String(x===b));});renderCurve();}
      else if(b.id==='template-download')await buttonTask(b,'正在下载',()=>download('template',{batchId}));
      else if(b.id==='ledger-download')await buttonTask(b,'正在导出',()=>download('ledger',{batchId}));
      else if(b.id==='report-download')await buttonTask(b,'正在生成',()=>download('report',{batchId,id:page==='profile'&&record?record.ID:'',format:reportFormat}));
      else if(b.id==='import-open'){if(drafts.size){throw new Error('请先保存或取消表格中的修改，再导入文件。');}importPrompt();}
    }catch(ex){error(ex);}
  });
  $('import-file').onchange=async e=>{
    const file=e.target.files[0];if(!file||importing)return;importing=true;clearError();
    const form=new FormData();form.append('batchId',batchId);form.append('file',file);e.target.value='';
    modal('正在导入成绩',`<div class="import-progress"><span class="spinner" aria-hidden="true"></span><strong>正在逐行校验并保存</strong><p>${esc(file.name)}</p><span>请稍候，处理完成后会展示导入结果。</span></div>`,{size:'compact',mark:'upload',locked:true});
    try{
      const result=(await api('import',form)).result;let refreshIssue=false;
      try{await loadSummary();await loadList();}catch(_){refreshIssue=true;}
      importResult(result,refreshIssue);
    }catch(ex){modal('导入未完成',`<p class="dialog-copy">${esc(ex.message)}</p><p class="card-caption">请核对文件后重新选择导入；如处理结果不确定，请先刷新成绩表查看。</p><div class="modal-actions"><button class="button primary" data-dismiss-modal autofocus>我知道了</button></div>`,{size:'compact',tone:'warning',mark:'alert'});}
    finally{importing=false;}
  };
  window.addEventListener('beforeunload',e=>{if(drafts.size){e.preventDefault();e.returnValue='';}});
  loadBatches().catch(error);
})();
