# Module Memory: test-request-0909

## Identity

- Module name: 测试事项申请。
- Memory file: test-request-0909.md。
- Status: local-verified（单用户基本 CRUD 与单级审批路径）。
- Owner/requester: 当前用户，允许自定测试内容与审批；后续明确授权后台代码/数据库元数据修复。
- Last updated: 2026-09-09。

## Business

- Goal: 浏览器创建电子表单、视图、流程，支持基本增删改查与发起审批。
- Users/roles: 当前登录的平台管理员；审批采用拟稿人关系用于自测。
- Main workflow: 开始 → 提交申请 → 管理员审批 → 结束。
- Important rules: 标题、申请日期、事项说明必填，备注选填。普通新增与发起流程为两个入口。
- Out of scope: 普通记录转流程、复杂分支、并发、多角色权限矩阵；没有修改公共平台 Java。

## PB Low-Code Surface

| 对象 | 编码/ID |
| --- | --- |
| 表单分类 | 测试验证 / TEST_VALIDATION_20260909 |
| 模块 | 测试事项申请 / TEST_REQUEST_20260909 |
| 存储分类 | TEST_STORAGE_20260909 |
| 存储模型 | 2c9f4952a07ebf8901a08399d1bc0d43 |
| 流程申请表 | TEST_REQUEST_FORM_0909 / 2c9f4952a07ebf8901a083a31da50d70 |
| 申请表 TAB_FORM_ID | 2c9f4952a07ebf8901a083ae9e3c0d7e |
| 普通维护表 | TEST_REQUEST_EDIT_0909 / 2c9f4952a07ebf8901a083d8f1820dd8 |
| 维护表 TAB_FORM_ID | 2c9f4952a07ebf8901a083d8f1ba0dd9 |
| 列表视图 | TEST_REQUEST_VIEW_0909 / 2c9f4952a07ebf8901a083a3d7c80d71 |
| 表格组件 | table2122b371d29b7242fff85dc14f84d4ea8be8 |
| 流程定义键 | 2c9f4952a07ebf8901a083b18b360d8e |

- Forms: 上述两个表单已发布 V1，bootstrap 风格，共用存储表；申请表 IS_BPM=Y，维护表 IS_BPM=N。
- Views: 普通视图 isbpm=N；隐藏 ID 为主键，业务 4 列显示，系统列隐藏，标题关键词与标题/日期高级查询，分页 20。
- Workflows: 测试事项申请审批0909；拟稿节点不配参与者，管理员审批节点配置拟稿人关系。
- Menus: 已验证前台“其他工作 → 测试事项申请列表”可见且可打开。SYS_MENU_DIRECTORY.ID=2c9f4952a07ebf8901a083cf35240da0，MENU_CODE=TEST_REQUEST_VIEW_0909，PARENT_ID=2，MENU_ORDER=30，地址 platform/eform/bpmsCRUDClient/toViewJsp/TEST_REQUEST_VIEW_0909。
- Permissions: 当前管理员 CRUD/审批验证通过，审批表单沿用只读；未做多角色权限验收。
- Dictionaries/config: 无新增字典。流程标题表达式未按预期生效，不作为已验收功能。
- Manual platform steps: 正常配置保存后发布/重新生成正式页；复制表单后必须核对字段绑定。

## Data

- Tables: DYN_TEST_REQUEST_0909，现有 13 个唯一字段（8 个必需审计字段、CREATED_DEPT、4 个业务字段）。
- Required audit fields checked: 模型名/标签/长度已对齐；物理 DATE 映射显示 TIMESTAMP，未重建物理字段顺序。
- Business fields: REQUEST_TITLE VARCHAR2(200)，REQUEST_DATE 日期，REQUEST_CONTENT VARCHAR2(255)，REMARK VARCHAR2(255)。说明/备注的最终长度为 255，不能沿用最初 2000/500 的设想。
- SQL/migration notes: `db/test_request_0909_backup.sql`、`db/test_request_0909_repair.sql`；辅助检查 SQL 同前缀。均为本次固定 ID 的脚本，不能换个模块直接执行。
- Data backfill or cleanup: 只清理 DB_TABLE_COL 中 8 条冗余非系统审计记录；补齐维护表 8 条 EFORM_TAB_COLUMNS_DETAIL。真实列未删除。
- Backups: BK_TR0909_COL(21)、BK_TR0909_DETAIL(8)、BK_TR0909_FORM(2)、BK_TR0909_INFO(2)、BK_TR0909_DATA(1)，括号为备份时行数。
- Risky DB assumptions: UI 删元数据字段可能 drop 真实列；备份 SQL 含 CREATE TABLE，有 DDL 提交语义。脚本不是通用幂等迁移，不能无检查重跑。

## Files

- JSP/JS/CSS: `WebRoot/avicit/eformmodule/form/TEST_REQUEST_FORM_0909/V1/bootstrap/`、`TEST_REQUEST_EDIT_0909/V1/bootstrap/`、`WebRoot/avicit/eformmodule/view/TEST_REQUEST_VIEW_0909/V1/bootstrap/`。
- Java/classes: `scripts/TestRequestRepair.java`（JDBC 检查/SQL 执行）、`scripts/TestRequestLayoutRepair.java`（本次限定布局修复）。不是部署的后台业务类。
- Mapper XML: 未修改。
- Properties/config touched: 仅目标模块数据库设计/字段元数据；失效维护表单的精确字段缓存键。
- Generated or uploaded assets: 7 个生成 JSP 布局已修；原始文件备份在 `temp/test-request-0909-backup/`。
- Validation report: `docs/test-request-0909-validation.md`。

## Pitfalls And Decisions

- 详细步骤与排坑见 [通用操作指南](../pb-form-view-workflow-runbook.md)。
- 复制维护表后没有字段明细，编辑 URL、数据库查询均正确却显示空白；补齐明细并失效该表字段缓存后恢复。
- “重新保存/生成页面”、给编辑按钮添加 ID 参数都没有解决该缺失绑定问题；主表标记缺失的假设已被日志排除。
- 手工审计 8 行和平台自动系统 9 行叠加造成元数据重复；实际列并未重复。保留系统主键并修正标签长度。
- 布局出现负 colspan/宽度，已同时修设计元数据、FORM_LAYOUT 和正式 JSP。
- User preferences: 用户要求直接操作浏览器，测试内容/审批自行决定；重视完成与实际验证。本次用户明确要求把流程及坑写入项目记忆，下次先读再执行。

## Verification

- Local URL: http://127.0.0.1:8080/pb/avicit/eformmodule/view/TEST_REQUEST_VIEW_0909/V1/bootstrap/view.jsp
- Test data: 保留 test0909，ID `2c9f4952a07ebf8901a083d262f10da5`，备注 edited0909，VERSION=1。临时 crud0909/regression0909 已通过 UI 删除。
- Checks performed: 必填校验、无选择提示、新增、标题查询、编辑回填/保存/数据库版本变化、删除及空结果；发起、提交到管理员、审批结束；正式列表截图检查。
- Process evidence: 实例 `2c9f4952a07ebf8901a083b18b360d8e.2c9f4952a07ebf8901a083d44a570da7`，BPM_HIST_PROCINST.STATE_=ended，END_=2026-09-09 09:46:02.988，ENDACTIVITY_=end1。
- Known gaps: 流程标题未生效（历史 TITLE_=null）；流程页默认只读；布局修复后的再次设计器发布/再生成未复测；并发和完整权限矩阵未测。
- Menu follow-up (2026-09-09): 用户要求挂菜单后发现原菜单父节点为空，导致树中搜不到但编码已占用。备份到 BK_TR0909_MENU 后仅修正该行父节点和排序，未新增重复菜单。菜单授权缓存不刷新菜单基础数据；使用控制台“刷新缓存 → 刷新其他基础数据缓存”同步后门户可见。末尾排序 460 会在横向菜单中被挤出屏幕，最终设为 30。实际点击入口已确认展示示例数据和添加、编辑、删除、发起流程按钮。脚本为 db/test_request_0909_menu_{inspect,backup,repair,order}.sql。
- Audit caveat: 备注更新时 VERSION 增长，但该示例 LAST_UPDATE_DATE 仍为初建时间，未修复或验收审计时间自动刷新。后续涉及审计语义时需单独检查，不能只凭有字段就判定审计功能完整。

## Intranet Handoff

- Package path: 未打包、未同步内网。
- Files to copy: 若未来交付需使用 pb-intranet-packager 重新核对完整依赖，不能仅复制生成 JSP。
- SQL/platform config to migrate: 表结构、存储/字段元数据、两张表单及字段明细、视图、流程定义及菜单/权限；需要按目标环境生成迁移方案。
- Files/config not to copy: 本地凭据、测试历史任务、临时诊断 class、无关修改；备份保留在原环境。
- Intranet sync date / baseline: 无。

## Next Time

- Read first: 本文件、通用操作指南、pb-table-audit-fields；后端排障另读 pb-java-web-runbook。
- Likely change points: 字段绑定明细、视图按钮关联、流程节点参与者/表单权限、设计与生成布局同步。
- Do not touch without scope/authority: 真实数据列、公共平台代码、全局 Redis 缓存和其他业务配置；本次授权不等于对未来无关模块的授权。
- 核心原则：复用步骤，不照抄固定 ID、缓存键或修复 SQL；先检查已有状态，再做最小配置变更并验证。
