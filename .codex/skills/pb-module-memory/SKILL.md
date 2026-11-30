---
name: pb-module-memory
description: Use when working on the PB project and the user mentions starting a new module, resuming an old module, changing module business behavior, touching PB low-code form/view/workflow/menu/permission configuration, or preparing a module for intranet handoff.
---

# PB Module Memory

Use this project-local skill to keep module knowledge reusable without creating one skill per module.

## Core Rules

- 用户长期项目规则（2026-11-20）：凡涉及平台表单、流程、组件，以及模块开发或优化，必须重视页面布局、样式和美观，包括按钮样式、间距、对齐、配色等；视觉效果也是验收内容，不能只实现功能而忽略界面质量。
- 用户长期项目规则（2026-11-20）：所有详情页面必须与 PB 平台原生详情页百分之百一致，包括页面布局、样式、按钮样式等。开发或优化前先核对平台现有详情页，复用平台原有页面结构、组件和样式，不自行设计另一套详情页外观；验收时与平台原生详情页逐项对照。
- When the user asks to create a new PB module or substantial feature, ask once whether to create module memory for it.
- 用户长期偏好（2026-11-03）：每次开始开发新模块时，先主动询问用户“这个模块是否需要做可适配系统的行数据权限配置？”，根据用户确认结果实施，不得默认增加行数据权限限制；用户已明确要求或已确认该模块是否需要时，不重复询问。
- 用户明确规则（2026-11-04）：已接入行数据权限的考核页面，当前用户所有角色均未匹配该页授权公式时，必须返回零行数据，不能回退为全部可见。适用于五项实时考核及统一月度考核；不据此擅自修改其他模块或后台收集、重算、积分卡接口。
- 用户长期偏好（2026-10-09）：开发新的考核模块时，先主动询问用户“这个考核模块是否需要接入统一月度考核收集？”，不得默认接入。用户已明确要求或已确认该模块接入时，不重复询问；确认接入后先读 `references/modules/monthly-assessment.md`。
- When the user mentions an existing module, search `references/modules/` for a matching memory before changing files, SQL, low-code forms, views, workflows, menus, or permissions.
- Before creating PB low-code forms, views, or approval workflows, read `references/pb-form-view-workflow-runbook.md` for the reusable browser workflow and verified pitfalls. For the 2026-09-09 test module, also read `references/modules/test-request-0909.md`.
- Before creating, changing, reviewing, or debugging any Excel import in the PB project, read and enforce `references/pb-excel-import-guardrails.md`. These rules apply to every existing and future module.
- During development, append only useful facts: business rules, decisions, pitfalls, changed files, changed tables, SQL/config migration notes, and user preferences.
- After changing PB backend Java code, compile the touched Java sources into `WebRoot/WEB-INF/classes`, then restart the local PB/Tomcat project before final verification or handoff unless the user explicitly says not to.
- Before intranet packaging or handoff, update the module memory with the final handoff summary, then use `pb-intranet-packager`.
- Do not store passwords, private tokens, or local-only secrets in module memory.
- Keep one total skill and many module memory files. Do not create a new skill for each module unless the user explicitly asks.

## Workflow

1. Identify the module name from the user's words or the touched files/tables.
2. Normalize the memory filename to lowercase hyphen-case, for example `party-member-adjustment.md`.
3. If no memory exists and the work is a new module/substantial feature, ask whether to create it.
4. If creating, copy the structure from `references/module-template.md`.
5. If resuming, read the matching module memory before implementation.
6. Update memory after important decisions, resolved bugs, platform pitfalls, or intranet packaging.

## What To Record

- Business purpose and current status.
- Tables, mandatory audit-field notes, and risky SQL.
- Low-code form, view, workflow, menu, permission, dictionary, and platform configuration.
- Java/JSP/JS/CSS/Mapper/XML files changed.
- Local test facts and known verification steps.
- Intranet delivery notes: copied files, SQL/config migration, manual platform steps, and baseline date.
- Communication notes: user preferences, rejected approaches, and decisions that prevented rework.

## Related PB Skills

- Use `pb-table-audit-fields` for every new or changed data table.
- Use `pb-frontend-guardrails` before adding frontend frameworks or shared UI dependencies.
- Use `pb-intranet-packager` when the user says to package or hand off to the intranet.
