# Module Memory: 主题党日考核

## 2026-11-13 纪委不参与考核

- 用户要求本地实施：名称包含“纪委”或“纪律检查委员会”的组织不参与主题党日考核，沿用现有名称筛选，不增加类型、权限或配置条件。
- `ZtdrAssessmentMapper.xml` 的 `eligibleOrganization` 统一覆盖列表/总数、详情、组织域发现和月度收集；运行 Mapper 已同步。历史月度结果未清理，重算不会自动删除旧结果。
- 新增 `ZtdrAssessmentTest commission` 专项，真实 DM/Spring/MyBatis 35 项检查通过（含既有计算器边界），覆盖简称/全称、普通支部对照、列表/详情/月度及仅纪委组织域。旧代码已复现纪委被计入列表。
- 全量回归在旧“保存25条月度结果”断言失败：除1个组织外测试组织无完整部门映射，被当前 Writer 跳过；不改既有部门规则。日志 `logs/ztdr-commission-{before,after,targeted}.log`。
- 运行 Mapper 与源码 SHA256 一致，Tomcat/Redis 已重启，登录页 HTTP200；仅 Mapper 变更，无业务 Java 编译需求。未进行登录后浏览器验收，未打内网包。

## Identity

- Module name: 主题党日考核
- Status: local-verified
- Last updated: 2026-10-09
- 用户明确同意建立模块记忆、接入统一月度收集；完整规则见 `docs/ztdr-assessment.md`。

## Business

- 名称排除党委、离休、总支，其他组织包括未填报均考核；不加类型、有效标记、审批或页面组织域限制。
- 自然年，只算已结束月。PARTY_ORGANIZATION.CREATION_DATE 创建当月及以前免考，从次月开始，历史年同口径。
- 主表一组织一年一份，重复显式异常。按 NF 和 DATA_4 计划年月归月；空计划日/年份不匹配不另行归属。
- 实际日期使用 DATA_7。跨完整年月无 DATA_12 原因扣 0.1；实际早于今天且 WCQK 非已完成扣 0.1；无实际扣 0.1（与上一项互斥）；DATA_13 空扣 0.1，0 有效。无月度计划扣 0.2。逐条逐项累计无上限。
- 来源只读、补齐可恢复；页面即查即算，已存月度结果按指定月重算覆盖。

## Data / Interfaces

- DYN_ZTDR：ID/PARTY_ID/NF；DYN_ZZDR_INFO：ID/FK_CLO_ID/DATA_4/DATA_5/DATA_7/DATA_12/DATA_13/WCQK/XH。
- 本地两表缺失，按截图建立本地测试结构；FK_CLO_ID 名称依据截图，内网已有业务表不迁移。
- 本地党组织 CREATION_DATE 是 TIMESTAMP，适用组织无空值；空值不推断免考，不新增填报限制。
- 新入口 `platform/avicit/pb/ztdr/assessment/toManage`，年份、名称筛选与十二月台账/明细；平台登录沿用。
- Provider ZTDR/PARTY，版本1；部门字段 ATTRIBUTE_02/ATTRIBUTE_03，复用统一快照与任务。不是团委名称字段 ATTRIBUTE_01。

## Files

- 后端 src/avicit/pb/ztdr/；Provider src/avicit/pb/assessment/provider/ZtdrMonthlyAssessmentProvider.java。
- JSP WebRoot/avicit/pb/ztdr/；JS/CSS WebRoot/static/pb-modern/ztdr/，命名空间 .pb-ztdr-page。
- 本地SQL db/ztdr_assessment_local_schema.sql；scripts/ZtdrAssessmentFixture.java、ZtdrAssessmentTest.java、ztdr-assessment.ps1。
- scripts/monthly-assessment.ps1 加入新模块扫描并保留已有 zxgj 等模块。

## Verification

- 本地缺表已补建，两表八个规范审计字段均检查通过；内网现有定义未改。
- 2026-10-09 JDK8编译通过，Mapper部署完成并重启本地Tomcat/Redis。运行服务已注册四个接口，真实浏览器成功调用years/list/detail并展示JSP。
- 新模块计算器＋真实DM/MyBatis/Spring Provider/Writer测试494断言通过（工具运行输出），含五类扣分、10项1.0、月末/跨年/免考、27组织分页、25组织全量收集、10—12月、补齐覆盖清零和事务回滚。专属集成夹具及成绩/部门快照finally清理。
- 统一月度回归284项、团委回归213项通过，日志分别logs/ztdr-monthly-regression.log、logs/ztdr-twshyk-regression.log。
- 浏览器1440×900及390×844通过：名称筛选、分页/翻页、明细原因与总分、空查询、2025全年和2027全部未到期；无console error。文档没有整体横向溢出，明细/台账容器独立横滚。桌面列宽收紧，使12个月/年度合计/明细入口直接可见。
- JS语法检查、三文件前端冲突检查通过（0警告）；仅使用已有jQuery/jqGrid/layer和独立命名空间。
- output/ztdr-assessment/保存desktop.jpg、detail.jpg、mobile.jpg、mobile-detail.jpg，为临时演示数据验收截图。最后clean已验证演示组织/主表/活动均为0，源表不留本次测试数据。

## Intranet Handoff

- 本次未发布内网。内网使用已有业务表及统一结果表/任务，不执行本地夹具、补表或清理 SQL。
- 不复制凭据和测试产物；后续用户要求打包时按 pb-intranet-packager 执行。

## Next Time

- 先读本文件、docs/ztdr-assessment.md、monthly-assessment.md。
- 不恢复旧方法字符串拼分、rownum=1、查询写旧月度表、排除10—12月或重复累扣逻辑。

## 2026-10-09 部署前联合复核

- 真实回归494项通过；编译部署重启后，HTTP逐条验证21个组织明细，月份/原因/总分一致，中文POST筛选通过。浏览器列表与明细正常，无新增业务规则。
- 内网现有表/字段与日期类型须按`db/assessment_intranet_preflight.sql`核对；完整报告`docs/assessment-deployment-check-20261009.md`。

## 2026-11-04 实时页组织行权限

- 用户明确要求页面适配平台行数据权限，按 `PARTY_ORGANIZATION.ID` 配置；公共 `AssessmentOrganizationPermission` 和 `AssessmentOrganizationPermissionMapper.xml` 复用 checkMapper/splicingSql，从当前会话取角色公式。独立方法 `selectZtdrOrganizationIds`，与其他考核页分开配置。当前用户所有角色均未命中授权公式时返回零行数据（用户2026-11-04确认），不新增本人/部门/下级范围。
- Controller 显式传页面权限到 Service/DAO；列表、总数、详情一致，分页前过滤。后台收集、Provider、积分卡、考核规则和统一月度 DEPT_ID 权限不变。
- 本地编译部署并重启 Tomcat/Redis。新增真实 DM/MyBatis/原生平台公式专项 285 项、浏览器 77 项、正常管理员登录入口 7 项通过；原党委/一特色/党日/共建回归 1614/150/494/141 项和统一月度回归 143+77 项通过。前端 6 文件冲突扫描 0 警告。
- 专项与浏览器临时数据、方法、规则及授权均回滚/清理，临时 localhost 会话桥及令牌已删除；保留既有月度 MONTH_DEPT_LOCAL 配置和原业务演示数据，未修改正式角色成员关系/密码/授权。角色浏览器用已有账号测试会话，管理员另正常密码登录，不混称角色密码登录。
- 配置步骤、原生拦截器依赖与旧配置失效排查、测试细节见 `docs/assessment-organization-row-permission.md`；本次 28 应用文件清单 `docs/assessment-organization-deployment-files.txt`。无新表/字段/配置文件或业务迁移，未打内网包或发布。

- 2026-11-04 部署补核：16 个 Java 独立 JDK8 编译生成 23 个 class，与已验收运行版本逐个 SHA256 一致；6 个 Mapper 源/运行副本一致。实际拷贝清单现为 34 个位置（28 源码/页面 + 6 运行 Mapper），须一起编译并保留全部内部类、同步运行 Mapper、重启后按内网真实组织 ID 分配公式。未在内网实机验收，不能记录内网已通过。

- 2026-11-04 内网增量包已生成：`D:\pb-release\内网补丁-考核搜索与组织权限-20261104-101413.zip`；用户确认五页已安装，本次只交付搜索/组织权限。应用文件34个（16 Java+6源码Mapper+6运行Mapper+6前端），六个中文模块文件夹；包目录和ZIP覆盖34/34、缺失0，全部归档条目逐字节一致。包内16源码JDK8编译生成23类，与本地已验收版本SHA256一致。发布提交 `4e87d06b4aca676c28130786791e24b45fd71d00` 已推送 `codex/assessment-organization-permissions-20261104`，远端SHA核实一致。包不带class、环境配置、jar、SQL/测试数据；先按说明复制/编译/重启，再用内网组织ID逐页配置公式。ZIP SHA256 `043596382622da2b83f8424ae802853d0b51a1c3fba89c00e2fed814677f0d01`。尚未确认内网部署完成，未更新内网基线。

- 2026-11-04 用户追问“月度考核呢”后补齐遗漏：使用合并包 `D:\pb-release\内网补丁-五项考核及月度权限-20261104-102415.zip`，替代先前仅五页包。七个中文模块目录共42应用文件：原五页34文件逐字节不变，月度新增8位置（4Java、2源Mapper、2运行Mapper）；合并20Java编译28类通过，交付月度源码/Mapper真实DM原生规则77项通过并回滚，正常管理员月度入口/options/results GET200、61条原成绩保留。目录及ZIP覆盖42/42、缺失0，归档逐字节一致。提交 `af60ade7e0c741b50b4ab2a80dcd329f3bdc82b3` 已推送codex/assessment-all-permissions-20261104并核验远端SHA。月度权限使用PB_ASSESS_RESULT_DEPT.DEPT_ID/MonthlyAssessmentPermissionMapper.xml/selectVisibleResultIds。月度权限交付版从父版本隔离，仅权限增量，不混入本地尚未发布的2026-11团委起点/工会发现修复/原因展示；如内网已有手工月度修改，按包内月度权限专用差异.patch合并保留，不能直接覆盖已有规则。未更改本地工作区业务文件或本地运行规则。无class/环境配置/jar/SQL/临时授权；正式公式在内网按真实组织/部门ID配置。ZIP SHA256 03a9791a790822f948737fe9470b6570f8bf6ea84e8bcf1ba9e20b1c726bc51a。内网尚未验收、部署基线未更新。

## 2026-11-04 未授权用户返回零行（用户明确修正）

- 五项实时考核及统一月度考核：用户全部角色均未命中该页授权公式时不得看到任何行，不再回退为全部可见；本条替代此前“无公式不附加过滤”的行为。未命中也不增加管理员或其他角色的默认放行例外。
- 仅修改 `AssessmentOrganizationPermission.visibleOrganizationSql()` 和 `MonthlyAssessmentDataPermission.visibleResultSql()` 的 `rules.isEmpty()` 分支，分别返回组织 ID／成绩 RESULT_ID 的 `WHERE 1=0` 子查询。命中授权仍按原公式；后台收集、重算、BSC 接口不受页面授权影响。
- 本地两类已编译到运行目录，Tomcat/Redis已重启、登录页200；真实 DM/MyBatis/平台公式回归五页300项、月度82项通过，临时数据及授权回滚。日志 `logs/assessment-no-authorization-organization-test.log`、`logs/assessment-no-authorization-monthly-test.log`。
- 用户自行内网手改这两个 Java 分支，再编译到运行 classes 并重启；XML 和平台规则登记不需改。此次不生成补丁包，不更新已有发布包或内网部署基线。手改代码见 `docs/assessment-organization-row-permission.md` 文末。
