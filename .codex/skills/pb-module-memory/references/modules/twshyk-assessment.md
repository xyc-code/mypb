# Module Memory: 团委三会一课考核

## Identity

- Module name: 团委三会一课考核
- Status: local-verified
- Last updated: 2026-11-02
- 用户已同意建立模块记忆，规则见 `docs/twshyk-assessment.md`。

## 2026-11-02 重新考核页面

- 用户确认从2026-11-01重新考核，之前考核结果不展示，授权同步本地页面修改。
- 已修改TwshykAssessmentService.years：排除2027之前的考核年度，补入当前考核年度（最低2027），仍保留实际会议中的后续年份；现有validateYear同步阻止旧年度列表及明细请求。
- 已修改TwshykAssessmentController.years：11—12月默认下一年，1—10月默认当年。现在默认2027，对应2026-11-01至2027-10-31。
- 不改计算器、Mapper、前端或会议数据。两个源文件编译通过；temp/twshyk-restart-check/TwshykRestartCheck.java的13项DAO替身检查通过，不写数据库。
- 已按本地运行技能重启Tomcat及Redis，登录页返回HTTP 200；Java源文件git diff --check通过。未执行浏览器登录及页面交互验收。
- 文档原有“仅会议实际年份”“无会议空状态”及2026年度可查行为已被本节覆盖。旧TwshykAssessmentTest.java仍依赖2026年度，本次未运行该历史集成测试。
- 用户随后明确授权统一月度收集同步本地修改，已完成Service分派起点及Mapper列表/BSC过滤，专项143项检查通过，详见monthly-assessment.md。自然月起点为2026年11月，不能误用页面考核年度2027；既有结果数据保留。

## Business

- 最新规则（2026-09-17）：Y年所有考核统一为Y−1年11月1日至Y年10月31日。季度为11—1月、2—4月、5—7月、8—10月；支部大会Y年11月1日起考核，替代原自然年口径。
- 支部委员会每月1次、团课每季度1次、支部大会每年1次。已结束周期缺会扣0.2，未结束显示未到考核时间；全部缺会满周期3.4分。
- 仅显示扣分，不设满分；团小组会不考核，多开不抵扣其他周期。
- 按服务器日期及现有会议日期实时重算，补录影响历史扣分；无定时任务，无结果落库。
- 当前组织域所有非根节点均考核，无会议也列出；不汇总下属、不按有效标志/成立日期免考。
- 年份只取会议表HYRQ实际年份，不能从跨年周期推导补充年份。

## PB Low-Code Surface

- 新增手写JSP考核页，保留既有低代码填报。
- 入口：`platform/avicit/pb/twshyk/assessment/toManage`。
- 菜单、角色权限、字典、工作流未修改；将来在平台菜单中绑定入口。

## Data

- `DYN_TWSHYK`: LEAGUE_ID, HYRQ (TIMESTAMP), HYLX（中文类型值）, ORG_IDENTITY。
- `LEAGUE_ORGANIZATION`: ID, LEAGUE_NAME, PARENT_ID, TREE_SORTS, TREE_SORT, ORG_IDENTITY；根PARENT_ID为-1。
- 本地初始无会议表、团组织表为空。新建会议表按用户截图29字段，不套用新表审计长度覆盖内网定义；全部8审计字段和CREATED_DEPT均存在。
- 本地团组织字段长度较内网小，未擅自更改；内网使用其已有表。
- 夹具：9组织、54会议，ORG_ROOT可见7考核组织。清理同时限制专用ID与CREATED_BY，事务回滚保护。

## Files

- Backend: `src/avicit/pb/twshyk/` 的controller/service/dao/dto及部署classes。
- Frontend: `WebRoot/avicit/pb/twshyk/`，jQuery/jqGrid/layer，CSS命名空间 `.pb-twshyk-page`。
- Local SQL: `db/twshyk_assessment_{inspect,local_schema,fixture,fixture_cleanup}.sql`。
- Scripts: `scripts/twshyk-assessment.ps1`, `TwshykAssessmentFixture.java`, `TwshykAssessmentTest.java`。
- Documentation: `docs/twshyk-assessment.md`。

## Pitfalls And Decisions

- 月季与年度统计区间已按用户新要求统一为去年11月1日至今年10月31日，不再沿用原来的不同区间。
- 范围使用>=开始、<下一周期开始，避免月末时间遗漏。
- 精确BigDecimal扣分，不使用浮点累加。
- 不接受客户端考核日期或组织域，SessionHelper取当前组织域。
- 默认年份允许null，避免int与Integer三元运算导致空年份自动拆箱异常。
- 清理前缀 `TWSHYK_TEST_M` 长13，重复seed已验证。
- 不改动用户其他模块工作区修改。
- 用户认为初版样式不好看；2026-09-17改为浅灰底/白色台账区，月季年规则分列，扣分数字与总分状态突出，灰色未到期标记，统一明细按钮/弹窗。只改本模块JSP/JS/CSS，无新增框架，样式继续限制在`.pb-twshyk-page`。
- 用户否决A/B/C三个样式原型，要求删除并直接调整正式页面布局和颜色鲜明度。已删除docs/prototypes/twshyk-styles.html及其NOTES并关闭8766预览服务；不再维护样式选择器。
- 当前正式版：标题与年份筛选合并；规则区改为蓝/月、绿/季、紫/年紧凑卡片，频次与会议名同行；加深表头、正文、行边界和红色扣分。仅改JSP/CSS，版本参数20260917c；未改计算、接口和数据库。

## Verification

- 最新周期调整：213项DM/MyBatis/服务断言通过。覆盖11月起始、月/季结束后一天、年度10月31日/11月1日，以及支部大会开始/结束时间戳包含与排除。2026-09-17完全缺会扣2.6，2026-11-01扣3.4。以下旧周期验收分数仅为历史记录。
- 标题改为团委“三会一课”考核，卡片顺序支部大会/支部委员会/团小组会/团课；团小组会随时开展、不参与考核。CSS/JS版本20260917e，现有分页保留，未新增框架或改公共样式。
- 新周期已编译并重启本地Tomcat/Redis，浏览器确认四卡片顺序、统一日期、团小组会说明、完全缺会2.6分及17周期明细正确；四卡片内容无横向溢出。前端冲突扫描0警告，git diff --check通过。

- 实际DM + MyBatis + 服务114断言通过，补录测试回滚。
- Browser验证列表/明细、默认年份、扣分2.8、3个待考核周期；无浏览器错误。
- Java已编译，Tomcat/Redis已重启；前端冲突扫描0警告。
- 空状态已实测：暂无会议年份，禁用年份框，无错误；恢复seed后点击查询正常加载。
- clean实测清理至0组织/0会议，seed恢复9组织/54会议，最终114断言再次通过。
- 浏览器年份切换：2025完全缺会3.4分，2027未开始0分，2026为2.8分；最后停留2026页。
- 上述浏览器验收是初版功能验收。新版样式完成JS语法及前端冲突检查（0警告）；再次浏览器验收时测试账号910001被平台重定向到loginFailed.jsp，提示无权访问，返回登录入口仍是已登录状态。未修改角色/权限；新版视觉和交互需由具有页面访问权限的账号继续验收。
- 最新版已完成实际浏览器视觉验收：改用项目已有本地admin验证账号，正式页成功渲染；2026完全缺会2.8分、17个明细周期、控制台0错误。910001为无菜单权限测试账号，后续UI验收使用已有有权限账号，不调整权限。
- 390px窄屏检查通过：文档滚动宽度等于视口宽度，表格容器独立横向滚动；CSS冲突检查0警告，JS语法与git diff --check通过。仅前端更新，无需重启后端。

## Intranet Handoff

- 本次未发布；内网两表已有，无生产DDL。
- 交付按最新打包规范仅含5个Java源码、源码及运行目录Mapper XML、JSP/JS/CSS，共10个部署文件；不打包.class，内网使用JDK8编译后重启Tomcat。测试SQL/脚本不在内网执行。
- 2026-09-18首次安装包范围仅本考核模块，既有会议填报和数据库表不变；需配置页面菜单及角色权限。打包前提交推送本模块源码，其他工作区修改不纳入。
- 本次提交4e0fbcb，GitHub连接超时无法推送，用户明确同意跳过推送，以该本地提交打包。目录D:/pb-release/团委三会一课-20260918-082730；仅10个部署文件及说明/清单，不含.class和测试SQL。未确认内网部署完成，不更新部署基线。
- 内网日期按服务器日期，不在生产接口开放测试日期。

## Next Time

- 2026-09-17新增后端分页：list接收page/rows，默认1/20，返回data/page/total/records；rows限1—100，越界回最后一页。DM ROW_NUMBER按TREE_SORTS/TREE_SORT/ID稳定分页，仅聚合当前页ID会议，汇总与明细共用计算规则。
- 页面5/10/20/50/100条可选，翻页/跳页，查询和切年回第一页；禁用表头局部排序。jqGrid定制源码硬编码隐藏pager中心区，模块JS初始化后单独show恢复，并关闭无关列设置/导出按钮；未改平台公共组件。
- 最新验证192断言，包括事务内追加30组织后37条分20+17、无重复遗漏、越界与非法参数。追加数据全回滚，夹具仍9组织54会议；已编译重启Tomcat/Redis，浏览器验证5+2分页、跳页、年份重置及第二页明细17条。JS版本20260917d。

- 先读本文和操作文档，按需运行build/seed/test。
- 不将党组织三会一课的频次规则套用到本模块。

## 统一月度结果接入（2026-10-08）

- 新增独立统一考核模块，记忆见 [monthly-assessment.md](monthly-assessment.md)，操作和接口说明见 `docs/monthly-assessment.md`。
- 团委首期只输出指定自然月的支部委员会成绩，缺会保存 `ADJUSTMENT=-0.2`、达标保存 `0`，同时保存逐条扣分原因；季度年度不收集。
- 原实时页面继续按既有考核年度计算；本记忆前文“无定时任务、无结果落库”描述的是该页面原有实时机制。新增统一收集由独立 Provider、结果表、Quartz 任务负责，不能把年度累计字段当单月成绩。
- 部门关联来自团组织 `ATTRIBUTE_02`（部门 ID 列表）和 `ATTRIBUTE_01`（同序名称列表）；标准英文分号分隔、兼容旧英文逗号，名称空槽保留，不因缺名称拒绝入库。无部门正常入库，历史重算的归属规则见统一模块记忆。
- 本轮本地验收完成：统一模块真实 DM/Spring 198 项、旧团委回归 213 项、HTTP/平台 51 项通过；平台任务已配置，详细执行历史、触发时区及日志在统一模块记忆集中记录。本期未发布内网。

## 联合团支部多部门接入（2026-10-09）

- 用户确认联合团支部每个关联部门均取完整扣分，不分摊。一组织/月/模块只计算保存一份成绩，统一模块用 `PB_ASSESS_RESULT_DEPT` 保存完整部门组，任一部门精确查询均返回该成绩。
- 历史首次非空部门整组冻结，首次空组可补齐；旧结果迁移只读取主结果已保存归属，不能用当前团组织关联替换历史。成绩页显示完整部门组，详情说明不分摊，原团委实时页面及评分口径不变。
- 团组织现有维护页已经支持多选，无需改造。最短格式证据：`WebRoot/avicit/platform6/h5component/common/deptselect.jsp` 的 `getDeptList()` 按同一循环生成分号 ID/名称，初始化兼容逗号。
- 迁移、接口契约及最新验收集中维护于 [monthly-assessment.md](monthly-assessment.md)；本次未发布内网。

## 2026-10-09 部署前复核

- 修复Controller缺失/非法/溢出参数返回HTML的问题，统一HTTP400 JSON，新增9项参数检查；真实回归222项通过。
- 全模块31源码干净编译、部署重启和四业务HTTP757项通过，团委7行逐条明细/分数核对；规则未改。交付说明纠正为源码与Mapper，内网编译，不打包class。
- 全部证据及未决环境事项见`docs/assessment-deployment-check-20261009.md`。

## 2026-11-04 实时页组织行权限与名称搜索

- 用户明确要求页面适配平台行数据权限，按 `LEAGUE_ORGANIZATION.ID` 配置；公共 `AssessmentOrganizationPermission` 和 `AssessmentOrganizationPermissionMapper.xml` 复用 checkMapper/splicingSql，从当前会话取角色公式。独立方法 `selectTwshykOrganizationIds`，与其他考核页分开配置。当前用户所有角色均未命中授权公式时返回零行数据（用户2026-11-04确认），不新增本人/部门/下级范围。
- Controller 显式传页面权限到 Service/DAO；列表、总数、详情一致，分页前过滤。后台收集、Provider、积分卡、考核规则和统一月度 DEPT_ID 权限不变。
- 年份旁新增组织名称搜索（GET list.leagueName），包含匹配、trim、空值全部、%/_/反斜杠字面匹配，按钮/回车回第一页，翻页保留已提交条件。局部 JSP/JS/CSS 版本 20261104a，无新框架/CDN、无公共资源修改。
- 本地编译部署并重启 Tomcat/Redis。新增真实 DM/MyBatis/原生平台公式专项 285 项、浏览器 77 项、正常管理员登录入口 7 项通过；原党委/一特色/党日/共建回归 1614/150/494/141 项和统一月度回归 143+77 项通过。前端 6 文件冲突扫描 0 警告。
- 专项与浏览器临时数据、方法、规则及授权均回滚/清理，临时 localhost 会话桥及令牌已删除；保留既有月度 MONTH_DEPT_LOCAL 配置和原业务演示数据，未修改正式角色成员关系/密码/授权。角色浏览器用已有账号测试会话，管理员另正常密码登录，不混称角色密码登录。
- 配置步骤、原生拦截器依赖与旧配置失效排查、测试细节见 `docs/assessment-organization-row-permission.md`；本次 28 应用文件清单 `docs/assessment-organization-deployment-files.txt`。无新表/字段/配置文件或业务迁移，未打内网包或发布。
- 旧 TwshykAssessmentTest 整套仍用 2025/2026 页面年度，与此前已定最早 2027 规则不符；本次仅修正新增参数导致的调用签名并编译，不宣称旧整套通过。新专项覆盖 2027/2028 搜索和权限，不更改年度业务。

- 2026-11-04 部署补核：16 个 Java 独立 JDK8 编译生成 23 个 class，与已验收运行版本逐个 SHA256 一致；6 个 Mapper 源/运行副本一致。实际拷贝清单现为 34 个位置（28 源码/页面 + 6 运行 Mapper），须一起编译并保留全部内部类、同步运行 Mapper、重启后按内网真实组织 ID 分配公式。未在内网实机验收，不能记录内网已通过。

- 2026-11-04 内网增量包已生成：`D:\pb-release\内网补丁-考核搜索与组织权限-20261104-101413.zip`；用户确认五页已安装，本次只交付搜索/组织权限。应用文件34个（16 Java+6源码Mapper+6运行Mapper+6前端），六个中文模块文件夹；包目录和ZIP覆盖34/34、缺失0，全部归档条目逐字节一致。包内16源码JDK8编译生成23类，与本地已验收版本SHA256一致。发布提交 `4e87d06b4aca676c28130786791e24b45fd71d00` 已推送 `codex/assessment-organization-permissions-20261104`，远端SHA核实一致。包不带class、环境配置、jar、SQL/测试数据；先按说明复制/编译/重启，再用内网组织ID逐页配置公式。ZIP SHA256 `043596382622da2b83f8424ae802853d0b51a1c3fba89c00e2fed814677f0d01`。尚未确认内网部署完成，未更新内网基线。

- 2026-11-04 用户追问“月度考核呢”后补齐遗漏：使用合并包 `D:\pb-release\内网补丁-五项考核及月度权限-20261104-102415.zip`，替代先前仅五页包。七个中文模块目录共42应用文件：原五页34文件逐字节不变，月度新增8位置（4Java、2源Mapper、2运行Mapper）；合并20Java编译28类通过，交付月度源码/Mapper真实DM原生规则77项通过并回滚，正常管理员月度入口/options/results GET200、61条原成绩保留。目录及ZIP覆盖42/42、缺失0，归档逐字节一致。提交 `af60ade7e0c741b50b4ab2a80dcd329f3bdc82b3` 已推送codex/assessment-all-permissions-20261104并核验远端SHA。月度权限使用PB_ASSESS_RESULT_DEPT.DEPT_ID/MonthlyAssessmentPermissionMapper.xml/selectVisibleResultIds。月度权限交付版从父版本隔离，仅权限增量，不混入本地尚未发布的2026-11团委起点/工会发现修复/原因展示；如内网已有手工月度修改，按包内月度权限专用差异.patch合并保留，不能直接覆盖已有规则。未更改本地工作区业务文件或本地运行规则。无class/环境配置/jar/SQL/临时授权；正式公式在内网按真实组织/部门ID配置。ZIP SHA256 03a9791a790822f948737fe9470b6570f8bf6ea84e8bcf1ba9e20b1c726bc51a。内网尚未验收、部署基线未更新。

## 2026-11-04 未授权用户返回零行（用户明确修正）

- 五项实时考核及统一月度考核：用户全部角色均未命中该页授权公式时不得看到任何行，不再回退为全部可见；本条替代此前“无公式不附加过滤”的行为。未命中也不增加管理员或其他角色的默认放行例外。
- 仅修改 `AssessmentOrganizationPermission.visibleOrganizationSql()` 和 `MonthlyAssessmentDataPermission.visibleResultSql()` 的 `rules.isEmpty()` 分支，分别返回组织 ID／成绩 RESULT_ID 的 `WHERE 1=0` 子查询。命中授权仍按原公式；后台收集、重算、BSC 接口不受页面授权影响。
- 本地两类已编译到运行目录，Tomcat/Redis已重启、登录页200；真实 DM/MyBatis/平台公式回归五页300项、月度82项通过，临时数据及授权回滚。日志 `logs/assessment-no-authorization-organization-test.log`、`logs/assessment-no-authorization-monthly-test.log`。
- 用户自行内网手改这两个 Java 分支，再编译到运行 classes 并重启；XML 和平台规则登记不需改。此次不生成补丁包，不更新已有发布包或内网部署基线。手改代码见 `docs/assessment-organization-row-permission.md` 文末。
