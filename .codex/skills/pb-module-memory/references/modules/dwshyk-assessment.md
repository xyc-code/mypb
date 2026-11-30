# Module Memory: 党委三会一课考核

## Identity

- 状态：implemented（本地验收完成，未发布内网）；2026-10-12。
- 用户确认建立模块记忆、接入统一月度收集；规则与操作说明见 `docs/dwshyk-assessment.md`。

## Business

- 考核年为去年10月至今年9月；月季年到期即算，每缺次0.2，无满分/封顶，多开不跨期抵扣。
- 支部：支委会月1；有小组才考核小组会，所属小组合计月1；党员大会、党课各季1。
- 党委/总支：对应委员会月1，大会年2、党课年1；有直属纪委的基层党委另考核纪委会季1。
- 月季年扣分全部接入统一收集，归周期结束自然月；年度归9月，不能重复写年度累计。
- 补录计总数、不补按时次数、不恢复缺次扣分；截止依据MEET_DATE/CREATION_DATE，修改时间不参与。
- 用户明确忽略IS_KH；排除公司根及名称含离休的党支部。不擅自扩展退休/离退休范围，不增成立/有效状态免考条件。
- 无会议组织仍列出；本期不做自动提醒。

## Data / Interfaces

- DYN_THREE_FOUR：ID/PARTY_ID/MEET_TYPE/MEET_DATE/CREATION_DATE；忽略IS_KH及MEET_ZJ。
- PARTY_ORGANIZATION：现有类型ATTRIBUTE_01，父级PARENT_ID；根parent=-1；党委/总支按名称区分；直属纪委attribute=3。
- 党小组名含党小组且!=无党小组，通过父级树归支部。小组/纪委对应类型映射后按会议ID+考核组织+类型去重；不汇总普通下属支部会议。
- PARTY_ID为用户确认的内网参会组织ID，多值兼容逗号/分号精确匹配，不用JOIN_ORG名称模糊匹配。
- 新入口 `platform/avicit/pb/dwshyk/assessment/toManage`；GET years、POST list/detail；平台登录沿用。
- Provider DWSHYK/PARTY/version1，部门ATTRIBUTE_02/03，现有Writer/任务/结果表复用。

## Files

- src/avicit/pb/dwshyk；assessment/provider/DwshykMonthlyAssessmentProvider.java。
- WebRoot/avicit/pb/dwshyk；WebRoot/static/pb-modern/dwshyk，namespace .pb-dwshyk-page。
- scripts/DwshykAssessmentFixture.java、DwshykAssessmentTest.java、dwshyk-assessment.ps1；本地DDL db/dwshyk_assessment_local_schema.sql。
- 内网源码交付、内网编译；本次无内网发布。

## Verification

- 2026-10-12真实DM/MyBatis/Spring及边界测试1614项、团委回归222项、统一月度回归292项通过；覆盖12个月与年度合计一致、幂等、补录、零分、部门快照和事务回滚。
- JDK8编译部署后已重启本地Tomcat/Redis；运行Mapper与源码一致。前端冲突扫描0警告，JS语法及本地DDL8项审计字段检查通过。
- 登录后的HTTP检查2126项通过；桌面1440×900和窄屏390×844完成年份、分页、明细与未到期验收，控制台无错误。详细日志/截图见docs/dwshyk-assessment.md。
- 专用演示/集成夹具已清理，组织和会议残留为0；WebRoot临时接口验收页已删除。仅保留scripts/dwshyk-http-acceptance.html作为本地复验工具。
- 内网11项源码/Mapper/页面资源清单：docs/dwshyk-deployment-files.txt；字段只读预检：db/dwshyk_assessment_inspect.sql。
- 11项为增量清单，依赖内网已有当前统一月度模块、成绩表和部门快照表、既有收集/补算任务。首次可用DWSHYK/2026/9补算验收；统一页面模块选项取已存成绩，尚未收集时不会显示本模块。内网未部署公共模块时须按monthly-assessment.md一并交付。

## Next Time

- 先读本记忆、docs/dwshyk-assessment.md、monthly-assessment.md。
- 不套用团委11月至10月、团小组免考或补录恢复扣分规则。
- 不使用本地旧表单对PARTY_ID的申请人归属解释替换用户确认的内网口径。

## 2026-11-04 实时页组织行权限与名称搜索

- 用户明确要求页面适配平台行数据权限，按 `PARTY_ORGANIZATION.ID` 配置；公共 `AssessmentOrganizationPermission` 和 `AssessmentOrganizationPermissionMapper.xml` 复用 checkMapper/splicingSql，从当前会话取角色公式。独立方法 `selectDwshykOrganizationIds`，与其他考核页分开配置。当前用户所有角色均未命中授权公式时返回零行数据（用户2026-11-04确认），不新增本人/部门/下级范围。
- Controller 显式传页面权限到 Service/DAO；列表、总数、详情一致，分页前过滤。后台收集、Provider、积分卡、考核规则和统一月度 DEPT_ID 权限不变。
- 年份旁新增组织名称搜索（POST list.partyName），包含匹配、trim、空值全部、%/_/反斜杠字面匹配，按钮/回车回第一页，翻页保留已提交条件。局部 JSP/JS/CSS 版本 20261104a，无新框架/CDN、无公共资源修改。
- 保留完整组织树计算隐藏党小组及纪委的会议归属，仅过滤展示对象。真实有会议的父组织权限测试证明分值和明细不变。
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
