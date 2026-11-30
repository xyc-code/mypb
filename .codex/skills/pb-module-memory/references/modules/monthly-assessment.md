# Module Memory: 统一月度考核结果收集

## Identity

- Module name: 统一月度考核结果收集
- Memory file: `references/modules/monthly-assessment.md`
- Status: local-verified
- Last updated: 2026-11-06
- 用户在实施计划中明确同意建立独立模块记忆；详细说明见 `docs/monthly-assessment.md`。

## 2026-11-06 部门关联快照必须完整

- **一次性携带已完成（2026-11-09）**：已随 `D:/pb-release/内网补丁-举手报告评奖导出及月度部门完整性-20261109-113742.zip` 交付，用户当次再次明确附带本项。本提醒结束，后续不因此重复加入包。月度目录仅DTO/Writer和约束SQL；与评奖合计4个工程文件，本地提交02ca1e7，用户明确不再推送，未更新内网部署基线。包内源码干净编译及28项真实DM约束回归通过，夹具已回滚；是否内网实际部署仍待用户确认。
- 下次待交付核心：`src/avicit/pb/assessment/dto/MonthlyAssessmentResult.java`、`src/avicit/pb/assessment/service/MonthlyAssessmentWriter.java`、`db/monthly_assessment_department_required_patch.sql` 及部署说明（先核查已有空值、加约束、编译重启、按需重收目标月份）。若内网仍需旧快照迁移，同步 `scripts/MonthlyAssessmentDepartmentMigration.java`；已有表不重复交付或执行整套建表 SQL，不带测试脚本、class、日志、环境配置。
- 包内说明必须区分“后续缺部门组织跳过”和“历史无关联主成绩保留”；用户讨论清历史重收是操作方案，不代表已实际删除或授权打包时自动清理历史。历史数据处理不混进自动部署 SQL。
- 用户明确收窄为关联表 `PB_ASSESS_RESULT_DEPT` 的部门 ID、名称不可为空，并确认缺部门的组织跳过、其他组织继续收集；本条替代下文早期“缺部门照常保存/缺名称仍写关联”的现行业务说明。主表多部门标量为空的兼容规则不变。
- `MonthlyAssessmentResult.hasCompleteDepartments` 供 Writer、旧快照迁移共用。Writer 先沿用已有历史归属，再校验待保存整组；空组或任一 ID/名称为 NULL、空串、纯空格则跳过整个组织，不新增主成绩、不部分写部门，已有历史结果不删除、不覆盖。日志明确跳过域/模块/月/组织，返回条数只计实际保存组织。
- `scripts/MonthlyAssessmentDepartmentMigration.java` 跳过名称不完整的整组旧快照，不迁移部分部门；仍不读取当前组织、不猜填历史名称。
- 已有库补丁 `db/monthly_assessment_department_required_patch.sql` 先 SELECT 定位空值，零行后执行一次 `CK_PB_ASSESS_DEPT_INFO` CHECK，拒绝两字段 NULL/空串/纯空格；有坏数据时约束失败，须按确认的部门信息先修复，补丁不删数据。新安装 `monthly_assessment_department_schema.sql` 同步名称 NOT NULL 和 CHECK。
- 本地启动 DM 后实查全库关联坏数据为0；约束已安装。安装前后主表140条、关联86条，行数不变；未执行真实业务收集、重算或历史清理。
- 新回归 `scripts/MonthlyAssessmentRequiredDepartmentTest.java` 真实 DM/Mapper/Writer/迁移，修复前断言收集条数失败，修复后28项核心检查通过并另核实事务回滚清理。覆盖整组织跳过、部分部门缺值、单/多部门、标量兼容、trim/去重、历史完整组冻结、维护后补算、迁移幂等、数据库直接拒绝6种空值输入；日志 `logs/monthly-required-department-test.log`。既有分派/分页/BSC Mapper回归143项通过，日志 `logs/monthly-required-department-restart-regression.log`。
- Java已编译到运行目录；测试与运行DTO/Writer类哈希一致。Tomcat/Redis已启动验证，登录页HTTP200；新回归再次通过。旧全量 MonthlyAssessmentTest 含旧TWSHYK起点及“缺部门保存”的过时预期，本轮未运行，未宣称其通过。
- 审计字段检查：既有关联表原8字段保持，当前9字段标准中的CREATED_DEPT原本不存在；按技能“不得仅因规范变更改造既有表”条款，本轮不补无关列，不新增业务表。
- 本次未更改 BSC 聚合代码或清理历史无部门主成绩；历史无关联结果仍可能返回 deptName=null，不能将本次关联完整性修改宣称为接口历史空名称过滤修复。内网尚未部署；需同步DTO/Writer并编译重启，已安装库执行上述约束补丁，使用旧迁移工具时同步其校验。

## 2026-11-04 按 DEPT_ID 配置页面行数据权限

- 用户明确要求自行本地配置并测试页面行数据权限，字段使用 `DEPT_ID`，已有账号由 Agent 选择；本条替代早期“未接部门权限”的现状描述。
- 联合组织完整归属来源为 `PB_ASSESS_RESULT_DEPT`，权限登记选择此表，不能只用主成绩表的单部门兼容列。新增 `MonthlyAssessmentPermissionMapper.xml#selectVisibleResultIds` 返回该表 `RESULT_ID`，由 `MonthlyAssessmentDataPermission` 使用平台 `checkMapper/splicingSql` 解析当前用户角色公式。
- 普通模块方法登记在已有“考核收集”菜单下；平台本地选择器实际返回 Mapper 文件名，方法可发现。沿用评奖模块已验证的登记资源名称兼容逻辑，支持 Windows/Linux 路径及部署目录变化。
- Controller 将服务器生成权限 SQL 传入 Service/DAO，统一过滤列表、total、板块/模块和部门筛选项。请求不接收权限 SQL；联合组织任一部门命中可见一条完整成绩，保留完整部门组和分值，不分摊。当前用户所有角色均未命中授权公式时返回零行数据（用户2026-11-04确认）。
- 后台收集/重算和 BSC 接口保持独立。Service 原无权限参数签名保留供既有内部测试使用；DAO 列表签名增加 permissionSql，已更新 RestartTest 对应调用。
- 本地保留方法 `MONTH_DEPT_LOCAL_METHOD`、两规则和两公式：`JSBG_AWARD_START` 角色使用规则1“DEPT_ID=登录人部门ID”；`JSBG_AWARD_RECEIVER` 使用规则2指定另一本地部门。仅用于本地示例，未改账号密码和原角色成员关系；不复制本地部门ID到内网。
- 真实 DM/MyBatis/平台公式 **77** 项，既有起点回归 **143** 项，真实 JSP/Controller 角色差异 **32** 项，管理员正常登录 HTTP **421** 项通过。角色差异测试使用临时 localhost 测试会话、真实已有测试用户资料和角色，业务响应未模拟；测试账号密码登录未测试，管理员另经正常密码登录与浏览器查看平台配置/结果页。
- Java 已编译到运行目录，两 Mapper 源码/运行文件哈希一致，Tomcat/Redis 已重启，登录页200。临时4条主成绩与4条部门关系已清理，临时会话JSP已删除；正常登录最终确认2026/10原有61条成绩保留。
- 详细配置和部署文件清单：`docs/monthly-assessment-row-permission.md`。日志 `logs/monthly-assessment-data-permission-test.log`、`monthly-assessment-row-permission-restart-regression.log`、`monthly-assessment-data-permission-browser-report.json`、`monthly-assessment-runtime-report.json`。本次无DDL/前端变更，无内网发布。

## 2026-11-02 团委重新考核起点

- 用户明确授权同步本地月度修改。仅`TWSHYK`从2026年11月开始收集，其他模块不受此起点影响；这是自然月2026/11，不是实时页面年度2027。
- `MonthlyAssessmentService.collect`在模块循环开始时跳过`TWSHYK`且`month < 2026-11`，覆盖自动上月收集及手工补算，不读取旧范围组织域、不调用Writer。
- 源码及运行目录`MonthlyAssessmentMapper.xml`的`filter`、`findAllForBsc`同步过滤旧团委成绩，覆盖列表/total/部门筛选及BSC接口。保留原始会议、历史结果与部门快照，不执行DDL、清理、重算或Quartz配置修改。
- 月度规则、净扣分、规则版本和任务时间不变；2026-12-01首次正常收集新周期11月成绩。未结束月份校验仍生效，不提前生成当前月结果。
- 新增`scripts/MonthlyAssessmentRestartTest.java`，读取本地运行配置并通过平台现有DES工具解密数据库连接密码，不输出或保存明文。测试仅允许127.0.0.1:5236的DJ库；专用域MONTH_RESTART_CHECK初始必须为空，插入15条主结果和30条部门快照后始终事务回滚。
- 修改前检查复现手工补算2026年10月仍调用团委Writer；修改后143项检查通过，包括分派、跨年/起点、旧团委结果隐藏、其他模块保留、分页/计数/双部门/BSC及历史结果未删除。
- Java已编译、运行Mapper已同步。旧MonthlyAssessmentTest的2026年9月业务夹具依赖旧起点，本次未运行该历史全量集成测试。
- Tomcat与Redis已重启，登录页HTTP 200；源码/运行Mapper的SHA256一致，变更Java/Mapper及操作文档git diff --check通过。未执行浏览器页面交互或积分卡调用方缓存更新。
- 本次仅本地修改，未发布内网；若BSC调用方独立存储旧分数，需要在调用方重新取数替换。

## Business

- 汇集党、工会、团委各模块自然月成绩，按部门、年、月向平衡积分卡提供查询；后续通过 Provider 增量接入。
- 首期正式 Provider 仅 `TWSHYK`，板块 `LEAGUE`，规则版本 `1`，只收集支部委员会当月考核：至少一次、缺会扣 0.2，保存为 `ADJUSTMENT=-0.2`，达标保存 0 和空原因数组。
- 不收集季度、年度考核，不计算部门总分，不修改原实时页面年度口径。
- 只生成上海时间已结束月份。后台全量包含无会议的非根组织，不依赖页面年份或分页，不新增成立时间、有效标志免考条件。
- 联合团支部支持多个部门，用户确认每个部门均扣完整分值、不分摊。每个组织/月/模块仍只计算保存一条成绩，部门归属另存关联快照。
- 缺少部门照常保存；历史首次非空部门整组（ID＋名称）保留，原整组为空可补齐，之后组织关联增减不改写旧月份。已删除组织保留旧结果并记录日志。
- 每月只生成上月；补录、漏跑、规则更正通过指定月重算，不自动回填全部历史。

## PB Low-Code Surface

- 新增独立只读“月度考核结果”页面，样式参考团委“三会一课”；入口 `platform/avicit/pb/assessment/toManage`，按年份、月份、板块、模块、部门筛选并分页查看成绩及原因详情，默认服务器上海时区上个月。
- 联合团支部在列表换行显示多个部门，详情显示完整部门组和成绩不分摊说明；选择任一关联部门均可查到该成绩，入口不变。
- 不新增低代码表单、审批、菜单、角色或部门权限规则；查询沿用平台登录和当前会话组织域。成绩重算仍在原 Quartz 页面操作。
- 复用 Quartz 管理页 `console/quartz/toSysJobManage`。
- 月度 SpringBean 程序 `monthlyAssessmentJob#collectPreviousMonth`，cron `0 0 2 1 * ?`；补算 `monthlyAssessmentJob#rebuildMonth`，始终保持暂停并手工“立即执行”。
- 补算 Map 参数 `moduleCode/year/month` 必填，`orgIdentity` 可选，省略则全部来源组织域。
- 月度方法兼容无参和空 Map。平台 SpringJobExecutorImpl 按 `getJobVariables()!=null` 选择 Map 签名，即使 Map 为空。

## Data

- 新表 `PB_ASSESS_MONTH_RESULT`，21 列，前 8 列严格遵循 `pb-table-audit-fields` 类型、顺序和英文注释。
- Required audit fields checked: yes，2026-10-08 运行 `check-table-audit-fields.ps1`，8 项均为 OK。
- DDL: 主成绩 `db/monthly_assessment_schema.sql`；部门快照 `db/monthly_assessment_department_schema.sql`。
- 主成绩唯一键：组织域＋模块＋被考核组织＋年＋月；部门不在唯一键。原查询索引保留，部门查询改用关联表 `EXISTS`，不重复结果行和分页计数。
- `PB_ASSESS_RESULT_DEPT` 共 11 列，前 8 列同一审计规范，另有 `RESULT_ID/DEPT_ID/DEPT_NAME`；唯一键为组织域＋结果＋部门，索引为组织域＋部门＋结果，结果外键 `ON DELETE CASCADE`。2026-10-09 审计字段 8/8 通过。此表为完整归属来源；主表单部门列仅兼容保留，多部门时不能拼多个 ID 写回该列。
- `REASON_DETAIL` 为 CLOB JSON 数组，元素 `itemCode/itemName/scoreChange/reason`；使用已有 Jackson/MyBatis，不要求数据库 JSON 功能。
- `RULE_VERSION` 独立规则版本，`VERSION` 保留平台用途，`LAST_UPDATE_DATE` 为最近成功生成日期；本地 DM `COMPATIBLE_MODE=0` 下的 `DATE` 不保存时分秒，不增加历史修订流水表。
- 团委组织部门来自 `LEAGUE_ORGANIZATION.ATTRIBUTE_02`（ID 列表）和 `ATTRIBUTE_01`（同序名称列表），标准英文分号分隔、兼容旧英文逗号；trim、空 ID 忽略、ID 去重，名称空槽不移位，缺名称不拒绝。会议为 `DYN_TWSHYK.HYRQ`，区间左闭右开。
- 平台已有 `SYS_JOB/SYS_JOB_VARIABLES/SYS_JOB_HISTORY` 继续由现有平台接口管理，不直接写入来绕过 Quartz。

## Files

- Backend: `src/avicit/pb/assessment/` 的 dto/provider/dao/service/job/controller；部署到 `WebRoot/WEB-INF/classes/avicit/pb/assessment/`。
- 复用并最小修改 `src/avicit/pb/twshyk/` 计算器、DTO 和 Mapper 查询支持自然月收集，原页面保持兼容。
- API: `GET platform/avicit/pb/assessment/results`，`year/month` 必填，`departmentId/categoryCode/moduleCode` 可选，`page` 默认 1，`pageSize` 默认 20、最大 100。
- Page: `WebRoot/avicit/pb/assessment/MonthlyAssessmentManage.jsp`，Controller `toManage` 提供 `defaultYear/defaultMonth`，按 `Asia/Shanghai` 计算上月。
- 页面静态资源：`WebRoot/static/pb-modern/assessment/monthly-assessment.js`、`monthly-assessment.css`，保持团委“三会一课”的布局和视觉风格，复用平台 jQuery/jqGrid/layer。
- 筛选项 API: `GET platform/avicit/pb/assessment/options`，返回当前登录域全部已保存月份的 `categories[{code,name}]/modules[{code,name,categoryCode}]/departments[{id,name}]`。部门来自关联表，模块编码和部门 ID 去重、采用最近生成名称，不依赖页面分页，新模块有已保存结果即自动出现。
- 返回 `flag/rows/total/page/pageSize`；包含分值、原因数组、规则版本、`calculatedAt` 及部门关联标识。只读已保存结果，无记录不作零分。`calculatedAt` 保持原 ISO 带时区格式，本地数据的零点来自 DATE 存储精度，页面按“生成日期”仅展示年月日。
- 每条结果新增 `departments[{id,name}]` 始终返回完整组，`departmentLinked` 看数组是否非空。指定部门筛选时，标量 `departmentId/departmentName` 返回匹配项；不筛选时仅单部门返回标量，多部门或未关联为 null。调用方按部门展开时每项都取完整分值，按“成绩标识＋部门 ID”区分，不分摊。
- Documentation: `docs/monthly-assessment.md`。
- Build/test: `scripts/monthly-assessment.ps1 -Action build/install/test`、`scripts/MonthlyAssessmentTest.java`；凭据仅从当前进程 `PB_TEST_DB_PASSWORD` 读取。
- `install` 分别跳过已存在的两表并自动执行 `scripts/MonthlyAssessmentDepartmentMigration.java`。迁移仅拆旧成绩主表的已保存部门快照，已有关系整组跳过、事务回滚、可重复执行；不读当前源组织，不改主成绩 ID/分值/原因/规则/生成日期。迁移 main 固定本地，内网另做受控同逻辑迁移。
- HTTP/Quartz acceptance: `scripts/monthly-assessment-runtime-check.js`，凭据来自 `PB_TEST_LOGIN/PB_TEST_LOGIN_PASSWORD`，Cookie 不落盘。不带参数只查接口；`--setup-jobs` 创建/复用并执行两任务，最后启用月度、暂停补算。
- Properties/config: 不新增外部配置依赖，不改 Quartz 全局时区。

## Pitfalls And Decisions

- 现有团委 `monthlyDeduction` 是年度各月累计值，`totalDeduction` 还含季度年度，不能直接落入单月成绩。
- 统一事务经独立 Spring Bean 的公开方法生效，指定 `transactionManagerMybatis`；同类自调用可能绕过代理。
- 每个组织域/模块/月整批事务：锁定旧行、计算、更新；首批并发由唯一键冲突整批回滚。分值、原因、规则版本和生成日期一起更新。
- 当前 `calculatedAt` 不能辨识同一天内多次补算更新。调用方应在补算成功后重拉对应范围并替换旧结果，不能用该字段是否改变判断是否更新；实际执行时刻查看平台任务历史。多部门改造保持生成日期现状。
- 某范围失败不阻塞其余范围，但任务最终必须抛出汇总失败，让平台历史显示失败；不能吞异常并显示成功。
- 重算用执行时规则，调整计算规则需增加模块规则版本；零分必须保存才能覆盖旧扣分。
- 首次部门缺失并不要求用户先维护部门；是否关联由接口 `departmentLinked` 表达。
- 格式最短证据：`WebRoot/avicit/platform6/h5component/common/deptselect.jsp` 的 `getDeptList()` 同序生成分号 ID/名称，初始化兼容逗号；`CommonSelect.js` 将二者直接回填团组织 `ATTRIBUTE_02/01`。团组织维护页 `selectModel:""` 实际进入 multi，别按过时的单选注释擅自改页面。
- Quartz `JobUtils` 未显式指定时区，cron 使用 JVM 默认时区；生成年月另行固定 `Asia/Shanghai`，启用前核验触发器实际时区和下一次执行时间。
- Quartz 管理接口返回 `ModelAndView`，脚本需 `Accept: application/json` 或平台支持的 `.json` 后缀，避免写入后视图协商返回 HTML/404；出现异常响应先查列表，不盲目重建。save 不返回 ID，列表 `rows[].id` 取 ID；更新 `variables` 全量替换并重新生成变量 ID。
- 用户长期偏好：不能自行增加角色授权、部门范围、审批、必填业务条件或额外配置依赖。

## Verification

- 2026-10-09：部门关联表本地安装，审计字段 8/8 通过，Java/Mapper 已编译部署；首次旧快照迁移插入 0 条（原 7 条页面可见成绩无部门）。以下 2026-10-08 验收记录为既有功能历史。
- 2026-10-08：新表本地已安装；核心 Java 编译及 Mapper 部署通过，重启后 HTTP/Quartz 运行验收完成。
- 新模块真实 DM＋MyBatis＋Spring 事务代理测试 198 项断言通过，日志 `logs/monthly-assessment-test.log`。覆盖日期边界、112 个非根组织全量与分页、无会议年份、补录清零、归属保留/补齐、组织域与模块隔离、失效组织保留、超过 32KB CLOB、真实事务回滚和并发冲突/加锁，以及第二个测试 Provider。
- 专用测试组织域结果最终清理为 0；旧团委 DM/MyBatis/业务回归 213 项断言通过，日志 `logs/twshyk-assessment-regression.log`。
- HTTP/平台 51 项断言通过，见 `logs/monthly-assessment-runtime-report.json`，含结果字段、原因、分页、部门筛选、空结果，以及缺失/非法/溢出/超上限参数 HTTP 400 JSON。
- 平台历史 `S/F/S/S` 实测：补算成功、未结束月份拒绝、恢复成功、月度成功。补算参数最终恢复 `TWSHYK/2026/9`，不限定来源组织域，状态 S。
- 当前登录域保留 2026-09 的 7 条既有团委夹具组织成绩，由平台任务实际产生；专用集成测试域已清理，不混淆两者。
- 月度任务 ID `40288085a11a8f1f01a11a9745d80cdd` 状态 R；补算 ID `40288085a11a8f1f01a11a99138c0ce0` 状态 S。只读核对两个程序各仅 1 条，无重复。
- Tomcat JVM `user.timezone=Asia/Shanghai`，实际 `QRTZ_TRIGGERS/QRTZ_CRON_TRIGGERS` 月度触发器 WAITING、Asia/Shanghai、下一次 2026-11-01 02:00:00+08:00；补算暂停无定时触发器。核查日志 `logs/monthly-assessment-quartz-inspection.log`。
- Quartz 已静态核验：管理 `console/quartz/toSysJobManage`；保存 `console/quartz/operation/save`；启动/暂停/立即执行 `platform/jobSchedulerController/executeStartJob|executeStopJob|executeRunRightNow`；历史 `sysJobHistoryController/operation/getSysJobHistorysByPage`。
- 历史字段 `END_STATUS_='S'` 成功、`'F'` 失败，任务 `STATUS_='S'` 则表示已暂停，勿混淆。
- 本地正常登录使用已有具访问权限账号；不记录凭据，不为验收修改账号权限。
- 2026-10-08 追加结果查询页：编译 Java/Mapper 并重启 Tomcat/Redis后，只读实库 options/default-month 核对 21 项通过（2 个有结果域＋1 个空域），日志 `logs/monthly-assessment-options-check.log`；正常登录后的页面路由、JSP 默认值、options 与原 results/400/空结果共 13 项 HTTP 检查通过，报告 `logs/monthly-assessment-page-http-report.json`。原 7 条本地成绩均未关联部门，当前部门选项只有全部部门符合数据现状，未为页面测试改动源组织或成绩。
- 时间精度只读核查：Mapper 入参/结果均为 `jdbcType=TIMESTAMP`；数据库 `TO_CHAR(LAST_UPDATE_DATE, 'YYYY-MM-DD HH24:MI:SS')` 与 `CAST(CURRENT_TIMESTAMP AS DATE)` 均为零点，原因是本地 DM 的 DATE 类型，非前端或 MyBatis 截断。日志 `logs/monthly-assessment-time-inspection.log`；页面改为生成日期显示，未改表、重启或重算。

## Intranet Handoff

- 2026-10-09 多部门最终验收：真实 DM/MyBatis/Spring **284** 项、旧团委回归 **213** 项、真实 HTTP **21** 项通过，日志分别 `logs/monthly-assessment-joint-department-test.log`、`logs/twshyk-assessment-joint-department-regression.log`、`logs/monthly-assessment-joint-http-report.json`。已编译/部署并重启 Tomcat 和 Redis。
- 浏览器验证两部门分别查到同一条完整 -0.2、总列表一条联合组织、完整部门列表和原因详情、无控制台错误；前端冲突检查 0 警告。截图 `output/monthly-assessment/joint-department-detail.jpg` 为临时验收数据，随后主结果和关联全部清理，DB/HTTP确认原7条结果保留且临时部门选项移除（`logs/monthly-assessment-joint-cleanup-report.json`）；未改原组织、任务、角色及原有成绩。

- 结果页浏览器验收：默认上海上月、板块/模块筛选、5＋2 分页、扣分原因、零分空原因、空月份及重置均正常。1440px/390px 布局检查通过，窄屏文档宽度等于视口、表格独立横向滚动；控制台 0 错误、JS 语法通过、前端冲突扫描 0 警告。预览 `output/monthly-assessment/results-page.jpg`。页面仅复用平台 jQuery/jqGrid/layer，样式命名空间 `.pb-monthly-assessment-page`，独立资源在 `WebRoot/static/pb-modern/assessment/`。

- 本期未发布内网；本地验证不代表平衡积分卡实际调用已联调。
- 内网按部署现状需要主成绩表和部门关联表 DDL；已有旧成绩需按已保存部门快照受控迁移，再部署统一模块源码与 Mapper、团委共用计算改动、查询页 JSP 与 `static/pb-modern/assessment/` 资源、编译/重启及两条现有 Quartz 任务配置。本次未在内网执行上述操作。
- 不复制本地凭据、夹具、测试清理数据，不自动回填全部历史，不改现有业务表的生产定义。
- 未建立内网部署基线；后续用户要求打包时再使用 `pb-intranet-packager`。

## Next Time

- 2026-10-20 增加平衡积分卡只读聚合接口 `GET /api/avicit/pb/member/partyMember/rest/monthAssessment/{year}/{month}`。固定查询 `ORG_ROOT` 已保存结果，按部门 ID 汇总所有模块和被考核组织分值；多部门每个部门取完整分值，`reason` 为全部原因文本按换行拼接，`totalScore` 为分值合计。无部门关联的结果保留为 `deptName: null`，无数据返回空数组。实现文件为 `MonthlyAssessmentBscService`、`MonthlyAssessmentRest` 及 DAO/Mapper 的全量查询；待本地 Tomcat 重启后做 HTTP 联调。

- 2026-10-12 新增党委三会一课 Provider `DWSHYK`（`PARTY`，规则版本 `1`），用户已确认接入。全部到期月、季、年项目按周期结束自然月收集：月项归当月、季项归季度末月、年项归考核年9月；去年10月至当年9月的12个月扣分合计等于年度总扣分，`ADJUSTMENT`以扣分负值保存，零分照常输出。补录计记录总数但保留按时缺次扣分，重算不因补录清零。
- 党委接入同库读取 `DYN_THREE_FOUR`、`PARTY_ORGANIZATION`，部门取 `ATTRIBUTE_02/ATTRIBUTE_03`，复用现有结果表、部门快照、Writer事务和月度/补算任务，不新建表或任务。源码 `src/avicit/pb/dwshyk/` 与 `DwshykMonthlyAssessmentProvider.java`；构建脚本已加入该模块。业务详情见 `dwshyk-assessment.md`。
- 2026-10-12 本地党委考核实库测试 **1614** 项、团委回归 **222** 项、统一月度回归 **292** 项通过；本条仅记录已完成的后端验证，页面与内网交付状态见对应模块记录。
- 2026-10-09 新增主题党日 Provider `ZTDR`（`PARTY`），用户明确确认接入。按主表 NF 与 DATA_4 计划自然月归属，创建当月及以前免考；缺计划 0.2，其余缺项逐条每项 0.1，无上限，补齐可恢复。来源只读、目标月覆盖保存、零分清旧原因，复用现有部门快照和任务。详见 `ztdr-assessment.md`。
- 2026-10-09 新增铸心共建 Provider `ZXGJ`（`PARTY`），用户明确确认接入。明细按共建项目，统一月度按申请人党组织合并；里程碑归SJJD次月，总结归BDBH年度11月，仅所属月扣一次。有主表且仍存在的党组织无当月扣分保存0。主子表扣分标记与成绩同事务。详见 `zxgj-assessment.md`。
- 2026-10-09 新增一支部一特色 Provider `YZBYTS`（`PARTY`），用户已明确确认接入；详细规则及验收见 `yzbyts-assessment.md`。仅归属月扣一次，缺项归年度开始月，里程碑归 `max(开始日,计划完成时间+24小时)` 所在月。每项原因编码含业务年度和源ID/缺项序号，不把年度累计重复写入各月。
- 一特色真实里程碑 `KHSFKF=是` 永久保留，缺项补齐可恢复；按运行时现状认定。标记写入加入既有 Writer 事务，失败同时回滚。部门读取党组织 `ATTRIBUTE_02/ATTRIBUTE_03`。不增加结果表列、生产表、任务或公共 Provider 接口，构建脚本增加新模块源码/Mapper扫描。

- 用户长期偏好（2026-10-09）：开发新的考核模块时，先问是否需要接入统一月度考核收集，不能默认接入；用户已明确要求或确认过该模块接入时，不重复询问。
- 先读 `docs/monthly-assessment.md`、本记忆和团委 `twshyk-assessment.md`。
- 用户确认接入后，新模块实现 `MonthlyAssessmentProvider`，复用其已有业务公式和组织范围，补充月度结果及原因测试；不要为新模块给结果表增加专属列。
- 新业务规则和内网登录接入另行按用户明确需求处理，不把通用最佳实践当新增业务限制。

## 2026-10-09 内网部署前联合检查

- 完整记录：`docs/assessment-deployment-check-20261009.md`；依赖核对清单59项，`db/assessment_intranet_preflight.sql`只有SELECT，本地30条通过。没有正式打包或更新内网基线。
- 修复Mapper可空assessmentOrgName的Oracle JDBC类型（insert/update显式VARCHAR），增加8项实际MyBatis参数绑定检查。四Provider共同干净编译31源码通过；5个Mapper源码/运行目录一致。
- 本轮真实DM/Spring回归：月度292、团委222、一特色150、共建141、主题党日494，共1299；四业务HTTP757通过。Tomcat/Redis重启后实际月度任务2026-10-09 16:05:48成功，当前域仍55条，月度R/补算S不变。
- 月度HTTP脚本修正为多模块检查；真实中文部门GET筛选仍失败（28/2条应匹配均返回0，浏览器亦复现），不能宣称该脚本全通过。当前Tomcat7 8080 Connector未配置URIEncoding，但根因尚待配置验证；未擅自改容器全局配置或用猜测解码绕过请求过滤器。
- 本地党组织部门字段含中文测试值，不能替代内网真实部门ID映射验证。内网数据库/JDK/字段/部署基线待确认，首次表安装与旧快照迁移按真实部署现状选择。

## 2026-10-09 中文GET筛选修复完成

- 用户在部署检查后明确回复“可以”，授权本地Tomcat 8080 Connector补URIEncoding=UTF-8、备份并重启验证。仅增加这一个属性；备份D:/Tomcat/apache-tomcat-7.0.109/conf/server.xml.assessment-uri-20261009-161446.bak，变更SHA记录logs/assessment-predeploy-20261009/tomcat-uri-encoding-change.json。
- 已重启Tomcat/Redis。此前中文部门GET返回0已恢复为28/2，ID/分值/原因/整组部门快照完全匹配；真实浏览器两个筛选均通过、无console error，重置仍55条。
- 当前月度HTTP360项、四业务HTTP757项全部通过，前文“中文GET未通过/请求编码根因待验证”现已关闭。前后报告分别保留于logs/assessment-predeploy-20261009，部署检查报告已更新。
- 未修改Java、Mapper、权限或业务数据来绕过问题。内网核对实际入口UTF-8参数解码，已有配置不用再改，禁止直接覆盖内网server.xml。内网真实数据库/JDK/表结构和部门ID映射仍须部署时预检，不宣称已在内网发布或联调。

## 2026-10-12 全模块重新收集

- 用户要求重新收集所有考核模块，按既有上月规则执行2026年9月，包含新接入的DWSHYK，共5个正式Provider。
- 平台月度任务于2026-10-12 16:06:57—16:06:58成功，历史ID `2c948a85a12eff8601a12f268ecb0ce9`、endStatus=S；任务配置保持月度R、补算S。
- 当前登录域ORG_ROOT由55条变为68条：党委三会一课13、团委三会一课7、一支部一特色21、主题党日21、铸心共建6。党委模块已实际保存，可在统一页面模块筛选中查询。25条仍无部门，按既有规则正常保存。
- 日志确认6个组织域/模块范围全部成功，另原有TWSHYK_TEST_OTHER域1条，全域本次共69条。未回填其他历史月份。
- 执行及前后结果：`logs/monthly-assessment-collection-20261012.json`；范围日志：`logs/monthly-assessment-collection-20261012-scopes.log`。

## 2026-10-21 平衡记分卡接口增量交付

- 用户确认内网已部署2026-10-15“统一月度考核及考核模块”包，manifest源码基线fed02e7。本次只交付昨天新增的平衡记分卡只读聚合接口增量，不重新带整套月度模块、旧建表DDL或历史迁移SQL。
- 交付5文件：MonthlyAssessmentRest.java、MonthlyAssessmentBscService.java、MonthlyAssessmentDAO.java、src与WebRoot/WEB-INF/classes两份MonthlyAssessmentMapper.xml。新增findAllForBsc(orgIdentity,year,month)调用链声明及映射齐全；DTO及MonthlyAssessmentService与部署基线无变更，作为已有依赖不重复交付。
- 2026-10-21真实GET /pb/api/avicit/pb/member/partyMember/rest/monthAssessment/2026/9返回200 JSON数组；9998/12为空数组；13月/0月/0年/非数字年/溢出年均400 failure JSON；POST返回405，共8项HTTP检查通过。五项部门聚合检查通过，含多部门完整分值及无部门保留。
- 六个待交付Java源码（含总结模块）独立编译成功，生成class与当前Tomcat对应class哈希一致；源码与运行Mapper哈希一致。未改接口业务规则，不新增数据表、定时任务、权限或配置依赖。
- 固定读取ORG_ROOT保存结果，GET接口不触发收集/重算；调用方须在原有月度收集/补算后重新拉取。不宣称平衡记分卡客户端已在内网联调。本次未更新新包部署基线。

## 2026-10-27 工会自动收集组织域查询兼容修复

- 用户反馈内网工会配置已开启，统一月度收集无工会结果，但补算可收集；尚未取得补算年月、是否指定 `orgIdentity`、内网数据库类型及执行日志，不再将问题归因为未启用配置或本地接口登录跳转。
- 工会 `TradeUnionAssessmentSourceMapper.xml#findOrgIdentities` 原用 `TRIM(ORG_IDENTITY) <> ''`；Oracle 将空字符串视为 NULL，会导致非空组织域也不返回。改为 `LENGTH(TRIM(ORG_IDENTITY)) > 0`，与其他月度模块一致；同步源码与 `WebRoot/WEB-INF/classes` 两份 Mapper，不修改业务范围、数据表或任务配置。
- 自动收集依赖来源组织域＋该模块已有结果的组织域；指定 `orgIdentity` 补算绕过来源查询。因此首次漏收、指定域补算成功、已有结果后自动收集恢复是此缺陷的可验证表现。不能据此宣称已确认内网根因。
- 新增只读回归 `scripts/TradeUnionMonthlyDiscoveryTest.java`：真实本地 DM Mapper＋实际 MonthlyAssessmentService 分派，记录 Writer 调用，不发 HTTP、不写业务结果。默认读取源码 Mapper，可传 Mapper 路径；第二参数 `oracle-empty-string` 仅在测试中将空字符串字面量转为 NULL，模拟 Oracle 语义，不改变 DM 配置，不等同真实 Oracle 验收。
- 修复前普通 DM 模式通过，Oracle 语义模拟复现有效域1／首次自动调用0／指定域补算调用1／历史域回退调用1；修复后源码普通 DM 与运行 Mapper 的 Oracle 语义模拟均通过。输出在 `temp/union-discovery-check/`。内网应用修复需更新两份 Mapper 并重启 Tomcat；已漏月份仍按既有规则补收。
- 已重启本地 Tomcat/Redis，2026-10-27 10:33 登录页返回 HTTP 200，源码与运行 Mapper 哈希一致；未修改内网文件或执行内网任务，本地工会真实 HTTP 接口仍未纳入本次验收。

## 2026-11-02 月度原因展示修复及铸心分数差异待查

- 内网截图：试验分厂党支部，2026年10月ZXGJ结果-0.4，编号20250618001，里程碑4至7各-0.1，检查日2026-10-01，原因为“已认定永久扣分，补传不恢复”。用户反复明确考核页没有扣分；不能把它直接解释为年度筛选漏项目，也不能用已有标记证明扣分正确。
- 仅本地修改monthly-assessment.js和MonthlyAssessmentManage.jsp的JS版本号：原因及考核项名称按平台惯例还原一层HTML实体，仍通过text输出；ZXGJ原因隐藏主子表内部ID，保留编号、里程碑、日期和归属月份，“已认定永久扣分”显示为“已有扣分记录”。完整存储原因、计算、分值及其他模块原因内容保留。
- 浏览器诊断夹具实际加载生产JS：修改前复现实体、内部ID问题，修改后通过；覆盖四笔-0.1/总-0.4保留、业务定位信息、文本不作为HTML执行、仅还原一层实体、其他模块保留原文。JS语法、两文件前端冲突扫描（0警告）和diff检查通过。夹具验证不等同内网或登录后业务验收；未发布内网。
- 本地真实DM/运行Mapper/Service针对2025主表、四条2026年9月节点且KHSFKF=是的事务回滚检查，2025考核页和2026年10月月度均扣0.4，2026考核页不返回该项目。用户尚未明确考核页所选年，不能把用户反馈自动解释成同一项目同数据为0。内网数据未读取，扣分规则未改。
- temp/zxgj-cross-year-check/intranet-read-only.sql按编号和党支部限定，只读核对节点日期、标记、当前附件数及已保存月度原因。本地两条查询可执行（无对应内网业务数据），未在内网执行。定位分数问题还需内网源数据与考核页实际接口返回值。
- 随后按用户“以考核页规则为准、找具体区别”核对源码及2026-10-15交付包：页面annualFilter限定主表BDBH年度，月度findMonthlyProjectIds不限定年度，再按节点归属月过滤并按党组织汇总。附件/标记判断共用。已实库验证这处范围差异，细节见zxgj-assessment.md当日后续条目。对齐时不能只过滤后补算：Writer会保留未再返回组织的历史结果，须处理旧扣分覆盖。
- 用户随后授权本地修复、自己手工内网修改：ZxgjAssessmentService.monthly先建组织零分汇总，再仅计算BDBH前四位与目标月年份一致的项目，Provider规则版本升2。只往年项目的组织返回0及空原因，原Writer正常覆盖旧扣分并保留部门历史快照。公共收集/Writer/Mapper/表结构及源标记均未改。
- 修复前复现旧结果-0.4未归零，修复后ZXGJ实库/Spring回归161项通过，Java已编译并重启Tomcat/Redis、登录HTTP200；原2025主表/2026节点案例目标月归零、2025原页面扣分保留。专属夹具清理或事务回滚。手工修改及ZXGJ/2026/10补算说明见docs/zxgj-monthly-year-scope-fix-20261102.md，未发布内网、未生成包或提交推送。
- 同日用户随后明确撤销上述年度范围变更、先咨询他人：已恢复Service原有跨年度计算、Provider版本1、测试及主规则文档，删除已撤销的手改指南；两业务Java无git差异，重新编译、原141项实库回归通过并重启本地Tomcat/Redis。未执行真实业务补算。年度规则后续是否修改等用户确认。
- 只保留原因展示的JS/JSP修复，用户索要内网手改位置：JS新增单层实体解码及ZXGJ显示去ID函数，detail渲染用text调用；JSP的JS版本改20261102a。页面显示修复无需补算或清源标记。

- 2026-11-04 用户追问“月度考核呢”后补齐遗漏：使用合并包 `D:\pb-release\内网补丁-五项考核及月度权限-20261104-102415.zip`，替代先前仅五页包。七个中文模块目录共42应用文件：原五页34文件逐字节不变，月度新增8位置（4Java、2源Mapper、2运行Mapper）；合并20Java编译28类通过，交付月度源码/Mapper真实DM原生规则77项通过并回滚，正常管理员月度入口/options/results GET200、61条原成绩保留。目录及ZIP覆盖42/42、缺失0，归档逐字节一致。提交 `af60ade7e0c741b50b4ab2a80dcd329f3bdc82b3` 已推送codex/assessment-all-permissions-20261104并核验远端SHA。月度权限使用PB_ASSESS_RESULT_DEPT.DEPT_ID/MonthlyAssessmentPermissionMapper.xml/selectVisibleResultIds。月度权限交付版从父版本隔离，仅权限增量，不混入本地尚未发布的2026-11团委起点/工会发现修复/原因展示；如内网已有手工月度修改，按包内月度权限专用差异.patch合并保留，不能直接覆盖已有规则。未更改本地工作区业务文件或本地运行规则。无class/环境配置/jar/SQL/临时授权；正式公式在内网按真实组织/部门ID配置。ZIP SHA256 03a9791a790822f948737fe9470b6570f8bf6ea84e8bcf1ba9e20b1c726bc51a。内网尚未验收、部署基线未更新。

## 2026-11-04 未授权用户返回零行（用户明确修正）

- 五项实时考核及统一月度考核：用户全部角色均未命中该页授权公式时不得看到任何行，不再回退为全部可见；本条替代此前“无公式不附加过滤”的行为。未命中也不增加管理员或其他角色的默认放行例外。
- 仅修改 `AssessmentOrganizationPermission.visibleOrganizationSql()` 和 `MonthlyAssessmentDataPermission.visibleResultSql()` 的 `rules.isEmpty()` 分支，分别返回组织 ID／成绩 RESULT_ID 的 `WHERE 1=0` 子查询。命中授权仍按原公式；后台收集、重算、BSC 接口不受页面授权影响。
- 本地两类已编译到运行目录，Tomcat/Redis已重启、登录页200；真实 DM/MyBatis/平台公式回归五页300项、月度82项通过，临时数据及授权回滚。日志 `logs/assessment-no-authorization-organization-test.log`、`logs/assessment-no-authorization-monthly-test.log`。
- 用户自行内网手改这两个 Java 分支，再编译到运行 classes 并重启；XML 和平台规则登记不需改。此次不生成补丁包，不更新已有发布包或内网部署基线。手改代码见 `docs/assessment-organization-row-permission.md` 文末。
