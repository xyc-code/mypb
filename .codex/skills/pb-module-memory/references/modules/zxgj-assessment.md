# Module Memory: 铸心共建考核

## 2026-11-13 纪委不参与考核

- 用户要求本地实施：按项目申请人 PARTY_ID 对应组织名称，包含“纪委”或“纪律检查委员会”的不考核；沿用名称筛选，不增加类型、权限或配置条件。
- `ZxgjAssessmentMapper.xml` 同步修改组织域发现、年度列表/总数、月度项目查询、组织查询；`countVisibleProject` 用 LEFT JOIN 获取组织名称，仅补纪委排除，保持其他详情规则。运行 Mapper 已同步。
- 新增 `ZxgjAssessmentTest commission` 专项，真实 DM/Spring/MyBatis 29 项检查通过（含既有日历边界），覆盖简称/全称、普通支部对照、列表/详情/月度、仅纪委组织域及无新里程碑/总结扣分标记。旧代码已复现纪委被计入列表。
- 全量回归在旧月度写入数量断言失败：测试组织无完整部门映射，被当前 Writer 跳过；不改既有部门规则。日志 `logs/zxgj-commission-{before,after,targeted}.log`。
- 历史月度结果、既有扣分标记及业务填报均未清理；重算不会自动删除已不参与考核的旧结果。未生成内网包。
- 运行 Mapper 与源码 SHA256 一致，Tomcat/Redis 已重启，登录页 HTTP200；仅 Mapper 变更，无业务 Java 编译需求。未进行登录后浏览器验收。

## Identity

- Module name: 铸心共建考核
- Status: local-verified
- Last updated: 2026-11-02
- 用户已明确同意建立记忆并接入统一月度考核；完整规则见 `docs/zxgj-assessment.md`。

## Business

- 主表DYN_ZHUXINGJ，子表DYN_ZXGJZB，WJ关联主表ID；不要改用ZXGJID。
- BDBH前4位取年度，页面每项目一行，分数只归申请人PARTY_ID。
- SJJD次月1日起每个缺附件里程碑扣0.1；编号年度11月1日起缺年度总结附件扣0.1。分别检查SYS_ATTACHMENT.PARENT_REGISTER_ID=子表ID/主表ID，任意附件满足。
- KHSFKF/NDZJKF是永久保留，补传不恢复；首次计算前已补齐且未标记不追溯。无完成状态/审批限制、无缺项补罚、不封顶。SFKN不影响总结年度。
- 月度ZXGJ/PARTY规则版本1：每项只归开始检查月一次，跨年按实际年月；同组织多项目汇总。仍存在且有共建主表的组织参与，跨所有项目年度，无当月扣分保存0；从未填报的不产生成绩。2026-11-02曾本地尝试限制主表年度，用户随后明确要求撤销，现已恢复原规则，是否变更待用户另行确认。
- 用户明确不要擅自增加业务限制、角色权限、审批、必填或额外配置依赖。

## PB Low-Code Surface

- 独立入口 platform/avicit/pb/zxgj/assessment/toManage，年度/党组织名称筛选，项目分页和明细。
- 沿用团委正式样式和平台登录；现有填报、菜单、角色和流程配置不改。计算查询POST。
- 用户要求明细“判定说明”简短：仅显示未到检查日期、已上传附件、缺少附件已扣分、补传不恢复等结论，不重复项目、编号、主子表ID及日期。后端完整reason仍供月度追溯使用。

## Data

- 标记写入和月度结果共用现有MyBatis事务，失败一起回滚；目标月不顺便认定其他月。
- 部门映射PARTY_ORGANIZATION.ATTRIBUTE_02/ATTRIBUTE_03，复用月度完整分值及历史快照。
- 本地兼容表按截图补建，8审计字段checker通过；SYS_ATTACHMENT复用实际表，不新增生产表。附件表本地无ORG_IDENTITY，必填列ID/ATTACH_NAME/PARENT_REGISTER_ID，夹具按真实结构插入。

## Files

- src/avicit/pb/zxgj/；src/avicit/pb/assessment/provider/ZxgjMonthlyAssessmentProvider.java。
- WebRoot/avicit/pb/zxgj/；WebRoot/static/pb-modern/zxgj/，.pb-zxgj-page命名空间，无新增框架/CDN。
- db/zxgj_assessment_local_schema.sql；scripts/ZxgjAssessment*.java；scripts/zxgj-assessment.ps1。
- scripts/monthly-assessment.ps1及yzbyts-assessment.ps1加入新模块编译扫描。

## Pitfalls And Decisions

- 内网照片Service是更新版本，本地旧DynThreeFourService没有zxgjKpi；不修改本地旧方法或错误复用DYN_ZXGJ总表。
- 截图注释“10.30”不采用，用户确认11月1日起；月度归开始检查月，不归计划月，不把年度累计重复保存每月。
- 11月成绩在12月1日收集；历史补算按运行时现状，日期跨月改动需重算旧、新月。

## Verification

- JDK8编译、Mapper部署和Tomcat/Redis重启完成；真实DM/MyBatis/Spring ZXGJ测试141项通过。原始输出在测试子任务记录，未另存日志。
- 团委213项、统一月度284项、一特色150项回归通过，日志logs/zxgj-{twshyk,monthly,yzbyts}-regression.log。JS语法和前端冲突扫描通过，3文件0警告。
- 浏览器8项场景完成：7项目/同组织多项目/5+2分页/名称筛选回首页/有附件锁扣保留/未来跨年待考核/材料齐全状态/桌面及窄屏。报告logs/zxgj-assessment-browser-report.json，模块验收期间0新增error。
- 1440×900、390×844及明细截图保存在output/zxgj-assessment/。最后额外空筛选补查受另一次本地服务重启、登录失效打断；不宣称该浏览器子项通过，数据库空筛选已通过。
- 专用集成测试数据已清理。本地尚未导入内网业务数据；验收后一度清空浏览器示例，用户反馈页面无数据后，于2026-10-09恢复6个演示组织、7个项目、6条里程碑，名称含“铸心演示”。当前保留这些示例供用户查看，不在后续验收结束时自动清理。

## Intranet Handoff

- 尚未打包/发布，无内网部署基线。内网已有业务表，不执行本地建表/夹具/清理脚本。
- 复用已部署统一月度框架及任务；本模块不新增生产结果表、任务或公共Provider接口。

## Next Time

- 先读本记忆、docs/zxgj-assessment.md和monthly-assessment.md。
- 不套用团委的11月至次年10月年度、0.2分或一特色的缺项补罚/组织排除规则。

## 2026-10-09 部署前联合复核

- 真实回归141项通过；编译部署重启后HTTP逐条核对7个项目，列表/明细/原因合计一致，中文POST筛选与空筛选通过，浏览器明细正常。
- 保留既有6组织7项目演示数据，未运行seed/clean；生产表与附件关联需按只读预检核对。完整报告`docs/assessment-deployment-check-20261009.md`。

## 2026-11-02 内网考核页与月度扣分不一致（待定位）

- 用户明确：试验分厂党支部考核页没有扣分，而月度2026/10扣0.4；主表编号20250618001属2025年，含2025和2026里程碑。不能直接归因为跨年筛选，或将月度已有扣分标记视为扣分正确的证据。
- 截图月度里程碑4至7各扣0.1，检查日2026-10-01，原因显示已有永久标记。本地运行Mapper及Service按四条标记模拟，同一项目页面和月度均0.4；用户描述的是党支部考核页未扣、月度扣分，尚未明确考核页所选年度，不能擅自认定用户确认了同一项目在相同数据下为0。内网实际接口及数据未取得，不改计算规则或清除标记。
- 月度原因HTML实体及内部ID展示已在本地前端修复，浏览器夹具验证通过；未发布内网。完整记录见monthly-assessment.md当日条目。

## 2026-11-02 用户要求以考核页面规则为准，查具体差异

- 已确认源码和2026-10-15交付包均存在范围差异：Mapper的annualFilter按SUBSTR(TRIM(M.BDBH),1,4)=year限定主表年度；findMonthlyProjectIds只有党组织域条件，没有主表年度参数/条件。Service.page取所选年度项目逐项目计算；monthly取所有年度项目，再按节点次月与目标年月匹配，按党组织汇总。
- Service和Calculator源码SHA256与上述交付包完全一致；交付包Mapper的上述年度条件差异亦逐段核对。附件关联、标记优先级和单项0.1分在本地新考核页/月度之间共用，未查出不同。
- 本轮再次运行temp/zxgj-cross-year-check/ZxgjCrossYearCheck.java，真实运行Mapper/Service、2025主表+四条2026年9月已标记节点：2026页面项目0条、2026/10月度扣0.4、2025页面项目1条且扣0.4；所有测试写入回滚。这证明年度筛选范围差异，不证明在2025年度查看同项目也会0分。
- 用户说“应该按照考核页面的规则来”，当前请求明确为查找具体区别；本轮未擅自改年度规则。后续对齐须处理已保存的旧扣分：公共Writer对未再返回的组织保留历史结果，仅过滤项目后重算可能仍残留-0.4，需按最终确定口径覆盖旧结果。

## 2026-11-02 年度范围修复曾本地完成（随后用户要求撤销，已撤销）

- 用户随后明确要求“告诉我改哪些地方，我手动去内网改，你自己本地也改一下”。仅改ZxgjAssessmentService.monthly与ZxgjMonthlyAssessmentProvider.ruleVersion=2；不改Mapper、DAO、公共Writer、计算器或表结构。
- monthly先按既有组织/项目候选创建零分汇总，再以String.format("%04d",month.getYear())及TRIM(BDBH).startsWith(yearText)筛选主表年度，之后才calculate及加入pending列表。与页面SQL的前四位年度相同，同时避免旧项目组织被漏返回导致旧成绩残留。往年源KHSFKF/NDZJKF不清除，也不新增认定。
- 新增scripts/ZxgjAssessmentTest.java的testMonthlyYearAlignment，修复前真实复现YEAROLD期望0实际-0.4000；修复后161项实库/MyBatis/Spring断言通过，覆盖旧负分及原因覆盖、版本2、历史部门快照、混合年度仅算当年、旧标记保留、新标记不扩散、重复补算及原有事务回滚。原CROSS往年项目次年1月期望改0。专用测试域最终清理。
- Java编译到WebRoot/WEB-INF/classes，按本地技能重启Tomcat和Redis后登录页HTTP200；重启后原2025/2026案例实库回滚检查：2026月度0且原因空，2025页面仍0.4，事务写入均回滚。未读取内网数据或执行内网补算。
- 手动修改说明docs/zxgj-monthly-year-scope-fix-20261102.md提供完整monthly方法、Provider版本修改及现有暂停补算任务ZXGJ/2026/10立即执行步骤。既有-0.4须补算覆盖，其他受影响月份分别补算。没有打包、提交或推送；内网发布由用户自行操作。
- 原因展示两份JS/JSP为本会话此前独立修复，用户可一并手动同步，不能代替两Java及补算。主规则说明docs/zxgj-assessment.md已更新。

## 2026-11-02 用户撤销年度范围变更，仅保留原因展示修复

- 用户明确要求“刚刚的修改先撤销，问别人改不改”，并仅索要乱码引号/内部ID显示修复的内网手改位置。已恢复ZxgjAssessmentService.monthly原有跨所有主表年度逻辑、Provider规则版本1；撤回年度范围回归用例及CROSS期望变更，docs/zxgj-assessment.md恢复原规则，删除本会话新增的年度范围手改指南，避免误用。
- 两份业务Java的git diff已为空，恢复后编译到运行classes，原ZXGJ实库/Spring141项回归通过；专属夹具清理，未补算真实业务结果。按本地流程重启Tomcat/Redis。
- 保留本会话此前原因展示修复：monthly-assessment.js新增entityDecoder/serverText/reasonText及两处原因渲染替换；MonthlyAssessmentManage.jsp的JS缓存版本为20261102a。只改页面显示，无需业务补算或清标记。
- 规则变更目前未授权继续，后续不得根据已撤销指南恢复版本2或建议执行其2026/10补算。内网手动操作由用户自行执行。

## 2026-11-04 实时页组织行权限

- 用户明确要求页面适配平台行数据权限，按 `PARTY_ORGANIZATION.ID` 配置；公共 `AssessmentOrganizationPermission` 和 `AssessmentOrganizationPermissionMapper.xml` 复用 checkMapper/splicingSql，从当前会话取角色公式。独立方法 `selectZxgjOrganizationIds`，与其他考核页分开配置。当前用户所有角色均未命中授权公式时返回零行数据（用户2026-11-04确认），不新增本人/部门/下级范围。
- Controller 显式传页面权限到 Service/DAO；列表、总数、详情一致，分页前过滤。后台收集、Provider、积分卡、考核规则和统一月度 DEPT_ID 权限不变。
- 权限在锁源数据、计算和认定扣分之前生效；不可见组织/项目不因页面访问写永久标记。项目按 PARTY_ID 权限过滤，仍每项目一行。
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
