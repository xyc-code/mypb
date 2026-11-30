# Learning Log

## [LRN-20261126-001] correction

党费计算的内网行数据权限沿用普通模块登记。此前把“仅过滤列表”误解成要改用电子表单登记，导致现有角色公式无法匹配。对接旧环境时，以实际登记类型、Mapper 和方法为准。修复记录见 `.codex/skills/pb-module-memory/references/modules/party-dues.md`。

## [LRN-20260710-001] correction

**Logged**: 2026-07-10T12:00:00+08:00
**Priority**: high
**Status**: promoted
**Area**: infra

### Summary
PB start, restart, and stop requests must use the dedicated user-level PB skills before any generic Tomcat command.

### Details
The PB restart was initially handled with generic Tomcat scripts. The applicable skills were available under `C:\Users\xyc\.codex\skills`, but only the project-local `.codex\skills` directory was searched after startup trouble began. This caused a false conclusion that no dedicated startup skill was available and led to the wrong Tomcat environment and JVM stack settings being used.

### Suggested Action
For every PB runtime request, inspect the full available skill list first. Use `pb-stop-tomcat-local` with `-StopRedis` followed by `pb-start-local` for restarts. Use `pb-java-web-runbook` only if the fast path fails. Never infer skill absence from the project-local skill directory alone.

### Metadata
- Source: user_feedback
- Related Files: C:/Users/xyc/.codex/skills/pb-start-local/SKILL.md, C:/Users/xyc/.codex/skills/pb-stop-tomcat-local/SKILL.md
- Tags: pb, startup, tomcat, skill-routing
- Promoted: PB runtime operating rule

---

## [LRN-20260908-002] correction

**Logged**: 2026-09-08T10:00:00+08:00
**Priority**: high
**Status**: promoted
**Area**: backend

### Summary
POI 3.9 日期判断必须先检查单元格类型，不能直接对所有单元格调用 `DateUtil.isCellDateFormatted`。

### Details
首版 Excel 原生日期兼容在日期样例上通过，但实际工作簿导入仍失败。运行日志证明普通文本单元格会在 `DateUtil.isCellDateFormatted` 内调用 `getNumericCellValue`，抛出 `IllegalStateException: Cannot get a numeric value from a text cell`。

### Suggested Action
仅对数值单元格或缓存结果为数值的公式单元格调用 POI 日期判断，并用包含普通文本和原生日期的完整实际工作簿扫描验证。

### Metadata
- Source: user_feedback
- Related Files: src/avicit/pb/groupsync/service/GroupFormalDataSyncService.java
- Tags: correction, poi-3.9, excel-date, cell-type
- Promoted: .codex/skills/pb-module-memory/references/modules/sync-group-data.md

---

## [LRN-20260908-001] correction

**Logged**: 2026-09-08T00:00:00+08:00
**Priority**: low
**Status**: pending
**Area**: backend

### Summary
本次 Excel 导入无错误信息的问题属于“同步集团数据”模块，不是“党委计划 3.0”模块。

### Details
用户纠正了最初描述。诊断应转向 `groupsync` 的 JSP、Controller、FormalDataSyncService 和内网运行日志，先前针对 `dwworkplan3` 导入链路的判断不适用。

### Suggested Action
遇到 PB 项目中名称相近或联合部署模块时，先用接口路径或页面标题确认模块，再展开代码诊断。

### Metadata
- Source: user_feedback
- Related Files: WebRoot/avicit/pb/groupsync/GroupDataSyncManage.jsp, src/avicit/pb/groupsync/controller/GroupDataSyncController.java
- Tags: correction, groupsync, excel-import

---
## [LRN-20260902-002] correction

**Logged**: 2026-09-02T14:05:00+08:00
**Priority**: high
**Status**: promoted
**Area**: infra

### Summary
PB 模块只有第一次内网部署打完整包，后续默认只打补丁包。

### Details
将已有模块的后续部署误解为完整安装，会把未改动的 Controller、门户依赖、基础 DDL 和历史 SQL 一并带入，增加部署风险和核对成本。后续包必须以已确认的内网部署提交或基线为起点，只包含实际变化及契约变更要求的最小依赖。

### Suggested Action
打包前确认是否首次部署和内网当前基线；非首次部署使用该基线到 HEAD 的 Git 差异生成补丁候选，禁止为了完整性补入未变化文件。

### Metadata
- Source: user_feedback
- Related Files: .codex/skills/pb-intranet-packager/SKILL.md
- Tags: correction, intranet, packaging, patch, baseline
- Promoted: .codex/skills/pb-intranet-packager/SKILL.md

---

## [LRN-20260831-002] correction

**Logged**: 2026-08-31T14:56:45+08:00
**Priority**: high
**Status**: resolved
**Area**: frontend

### Summary
用户要求的五项状态既适用于报告类型悬浮提示，也必须替换“工作进展情况”图中的原始流程状态。

### Details
上一轮只完成了报告类型柱状图的五项悬浮提示，仍让工作进展图展示未启动、拟稿中、已完成、流转中，造成需求只实现一半。正确实现应让工作进展图及其分类切换固定显示未受理、处理中、已完成、报告数、闭环率，同时报告类型图悬浮显示同一套五项口径。

### Suggested Action
当一个编号需求先定义展示模型、后一个编号指定交互位置时，应逐一建立验收项，分别验证主视图和交互提示，不能把前者误解为仅服务于后者的数据定义。

### Metadata
- Source: user_feedback
- Related Files: WebRoot/static/pb-modern/jushoubaogao/jushoubaogao.js
- Tags: correction, incomplete-implementation, progress-chart, tooltip
- See Also: LRN-20260831-001

### Resolution
- **Resolved**: 2026-08-31T14:56:45+08:00
- **Notes**: 工作进展图、摘要和 tooltip 已统一改为五项业务指标，分类切换复用相同映射。

---

## [LRN-20260831-001] correction

**Logged**: 2026-08-31T14:09:58+08:00
**Priority**: medium
**Status**: resolved
**Area**: frontend

### Summary
举手报告的工作进展和月度趋势分类标签应分别独立切换，不应共享选中状态。

### Details
上一版按原计划将两组标签同步联动，用户根据实际使用效果明确纠正为互不影响。每组标签只应更新自身的选中态、摘要和图表数据；切换年份时两组仍都恢复“总体”。

### Suggested Action
涉及同屏多个同构筛选器时，除非用户明确要求联动，否则为每个视图维护独立状态并分别验证交叉点击行为。

### Metadata
- Source: user_feedback
- Related Files: WebRoot/static/pb-modern/jushoubaogao/jushoubaogao.js
- Tags: correction, independent-filters, jushoubaogao

### Resolution
- **Resolved**: 2026-08-31T14:09:58+08:00
- **Notes**: 已拆分工作进展与月度趋势的分类状态和渲染路径。

---

## [LRN-20260820-001] correction

**Logged**: 2026-08-20T14:40:00+08:00
**Priority**: medium
**Status**: pending
**Area**: tests

### Summary
The requested党委计划 3.0 test account is “远古恐惧” (`910034`), not the adjacent seeded user “虚空恐惧” (`910024`).

### Details
The account was initially inferred from an earlier handoff that mentioned “虚空恐惧”. The user corrected the display name before the browser test started. The seeded LoL users have similar names and sequential login names, so display-name code points and the exact login name must be verified before authentication and role checks.

### Suggested Action
For named local test users, query `SYS_USER` and confirm the exact display name/login pair before running an authenticated workflow.

### Metadata
- Source: user_feedback
- Related Files: scripts/SeedLolTestUsers.java
- Tags: correction, test-account, dwworkplan3

---

## [LRN-20260714-001] correction

**Logged**: 2026-07-14T00:00:00+08:00
**Priority**: high
**Status**: pending
**Area**: backend

### Summary
Do not blame 3.0 confirmation data or permission shape after the exact runtime inputs prove the current SQL must return `CAN_CONFIRM=Y`.

### Details
The intranet evidence showed `PARENT_ID=NULL`, `TASK_LEVEL=OFFICE`, `PERSON_NODE_ID=3`, `CONFIRM_RESULT=PENDING`, and the session user ID exactly matching `TARGET_USER_ID`. The current `DwWorkPlan3Service.listFeedback` SQL must return `Y` for that tuple. Earlier suggestions that the personnel tree or an over-strict target rule caused `N` were incorrect. An API result of `N` under these inputs proves the running backend class/query is not the current packaged source behavior.

### Suggested Action
Use a runtime build marker or package the verified class when diagnosing legacy PB deployments, and compare the class actually loaded by Tomcat before asking for more database checks.

### Metadata
- Source: user_feedback
- Related Files: src/avicit/pb/dwworkplan3/service/DwWorkPlan3Service.java
- Tags: correction, deployment, stale-class, can-confirm

---
## [LRN-20260901-001] correction

**Logged**: 2026-09-01T00:00:00+08:00
**Priority**: high
**Status**: promoted
**Area**: backend

### Summary
举手报告紧急类型真实字段为 `DYN_JSBG.JJ_LX`，内网不存在 `JBG_TEST_STATUS`。

### Details
正式统计 SQL 曾将紧急类型写成 `JJLX`。用户确认内网真实列为 `JJ_LX`；`JBG_TEST_STATUS` 只是本地测试 fixture 字段，不能成为正式模式依赖。

### Suggested Action
正式查询和聚合统一使用 `JJ_LX`，并保持 `JBG_TEST_STATUS` 只在显式本地测试分支可达。

### Metadata
- Source: user_feedback
- Related Files: src/avicit/pb/jushoubaogao/controller/JuShouBaoGaoController.java
- Tags: jushoubaogao, schema, intranet
- Promoted: .codex/skills/pb-module-memory/references/modules/ju-shou-bao-gao.md

---

## [LRN-20260929-FZ1] correction

**Logged**: 2026-09-29T14:28:17+08:00
**Priority**: high
**Status**: promoted
**Area**: backend

### Summary
不得未经用户确认新增权限、数据范围限制或额外部署配置。

### Details
发展党员转党员需求只要求选中数据、流程完成、不可重复，并后续明确按身份证查重。Agent 自行增加操作资源授权、视图数据权限、组织边界及 viewCode 配置文件，增加了部署负担。用户指出没有先询问，并明确要求记住、下次不要再犯。把限制写入方案不能替代明确确认。

### Suggested Action
严格围绕明确需求采用最小实现；涉及新增操作资格、可处理数据范围、额外业务门槛或部署依赖时，先说明必要性和影响，再取得用户明确确认。保留对已有机制的事实辨别，不将此规则误读为可以擅自关闭既有安全机制。常规实现细节仍应自主完成，不反复询问。

### Metadata
- Source: user_feedback
- Related Files: src/avicit/pb/fzdy/service/FzdyAccessService.java, src/fzdy-conversion.properties
- Tags: correction, scope-control, unauthorized-requirements, permissions, user-preference
- Promoted: C:/Users/xyc/.codex/AGENTS.md; .codex/skills/pb-module-memory/references/modules/fzdy-member-conversion.md

---

## [LRN-20261117-DF1] correction

**Logged**: 2026-11-17T13:25:00+08:00
**Priority**: high
**Status**: resolved
**Area**: backend

### Summary
党费计算使用按需配置的视图行数据权限，不能把行过滤作为保存发起的前置条件。

### Details
用户明确纠正：“别跟我搞这个校验，行数据权限只有在我配置的时候才生效，而且看的是视图行数据权限”。此前误用普通模块Mapper权限并让无授权账号无法保存发起，随后仅改提示而未纠正边界。现已改为原生checkEform的视图配置，只过滤列表和统计；未配置或无匹配公式不附加过滤，业务操作不执行该校验。此规则仅适用于本模块，不改变考核模块已有无授权零行规则。

### Metadata
- Source: user_feedback
- Related Files: src/avicit/pb/partydues/DuesPermission.java, src/avicit/pb/partydues/DuesService.java
- Tags: correction, partydues, view-permission, scope-control
- Promoted: .codex/skills/pb-module-memory/references/modules/party-dues.md

---

## [LRN-20261120-DW3] correction

**Logged**: 2026-11-20T00:00:00+08:00
**Priority**: high
**Status**: resolved
**Area**: backend

### Summary
党委计划3.0反馈可直接提交进展，不能擅自要求基层必做任务全部完成。

### Details
11月17日整体测试将本人任务完成接口的基层完成条件复制到反馈提交接口，扩大了业务要求。用户11月20日明确纠正截图中的阻止提交提示，要求直接提交。已移除submitFeedback内新增的checkRequiredGrassrootCompletion调用，测试改为未完成基层事项仍能反馈、拿回重提及审核上报。保留原有直接完成接口规则。

### Suggested Action
整体测试发现不同路径的校验不一致时，先区分业务语义，不得自动将较严格条件扩散到其他路径。技术回归与防并发不能作为新增业务限制的授权。

### Metadata
- Source: user_feedback
- Related Files: src/avicit/pb/dwworkplan3/service/DwWorkPlan3Service.java, scripts/test-dwworkplan3-review.py
- Tags: correction, scope-control, dwworkplan3, feedback
- Promoted: .codex/skills/pb-module-memory/references/modules/party-committee-work-plan-3.md

---
