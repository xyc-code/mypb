# Module Memory: ju-shou-bao-gao

## Identity

- Module name: 举手报告
- Memory file: .codex/skills/pb-module-memory/references/modules/ju-shou-bao-gao.md
- Status: developing
- Owner/requester: 用户
- Last updated: 2026-09-24

## Business

- Goal: 为领导提供举手报告流程数据的单页统计总览，直接呈现核心数量、流程状态占比和报告类型分布。
- Users/roles: 领导查看全公司汇总；菜单和权限由用户在内网平台配置。
- Main workflow: 低代码表单 DYN_JSBG 产生报告记录，统计页按流程状态 BUSINESSSTATE_ 汇总。
- Important rules: 默认按当前年份统计；年份筛选和月度归属统一使用 DYN_JSBG.CREATION_DATE（创建时间），FSSJ 不参与统计；发布源码默认使用正式模式并读取 BPM_CLIENT_HIST_PROCINST_V.BUSINESSSTATE_，按 FORMID_=DYN_JSBG.ID 关联并取最新实例；本地测试必须显式设置 `-Dpb.jbg.tempStatusMode=true` 才读取 DYN_JSBG.JBG_TEST_STATUS；报告类型使用 BGLX。
- Out of scope: 不统计附件、密码、测试字段和质量处理环节字段；暂不新增业务统计表。

## PB Low-Code Surface

- Forms: DYN_JSBG（已有低代码表单，未改动）。
- Views: 新增独立统计 JSP，由用户自行挂菜单。
- Workflows: 新增可导入流程草稿 `docs/workflows/ju-shou-bao-gao-responsibility-v2.jpdl`；内网导入后配置参与者、表单权限和责任单位循环变量，不覆盖现有流程。
- Menus: 待用户在内网新增菜单，指向统计 JSP。
- Permissions: 统计接口沿用 PB 登录会话；菜单授权由内网配置。
- Dictionaries/config: BGLX 显示表单实际值；BUSINESSSTATE_ 动态显示数据库原始值。
- Manual platform steps: 新增 JSP 菜单；确认领导角色可访问统计页及接口；内网启动参数不得设置 `-Dpb.jbg.tempStatusMode=true`，可显式设置 `-Dpb.jbg.tempStatusMode=false` 作为部署声明。

## Data

- Tables: DYN_JSBG；内网受理单位子表 DYN_JSBG_YWCL；内网节点轨迹子表 DYN_JSBGYJB；本地专用受理归属测试表 JBG_TEST_ACCEPT_UNIT；本地专用节点轨迹测试表 JBG_TEST_NODE_TRACE。
- Required audit fields checked: JBG_TEST_ACCEPT_UNIT、JBG_TEST_NODE_TRACE 均包含 ID、CREATED_BY、CREATION_DATE、LAST_UPDATED_BY、LAST_UPDATE_DATE、LAST_UPDATE_IP、VERSION、ORG_IDENTITY 八个强制字段。
- SQL/migration notes: 报告单位按 DYN_JSBG.SZDW 汇总；内网受理单位按 DYN_JSBG_YWCL.FK_COL_ID 关联主表，无子表记录时从最新 task21 的 ASSIGNEE_DEPT_ 关联 SYS_DEPT_V；正式效率指标读取 DYN_JSBGYJB.JD/JSSJ/DKSJ/CLSJ，并从 BPM_CLIENT_HIST_PROCINST_V.END_ 取流程结束时间；本地只读取 JBG_TEST_ACCEPT_UNIT 和 JBG_TEST_NODE_TRACE。
- Data backfill or cleanup: none。
- Risky DB assumptions: CREATION_DATE 为 PB 标准创建时间且不能为空；紧急类型字段的真实列名为 `DYN_JSBG.JJ_LX`，不得写成 `JJLX`；DYN_JSBG、BGLX 字段名称按平台配置使用大写；`JBG_TEST_STATUS` 仅为本地 fixture 字段，内网不存在且正式 SQL 不得查询；内网正式模式依赖 BPM_CLIENT_HIST_PROCINST_V。

## Files

- JSP/JS/CSS: WebRoot/avicit/pb/jushoubaogao/JuShouBaoGaoStatistics.jsp；WebRoot/static/pb-modern/jushoubaogao/jushoubaogao.js；WebRoot/static/pb-modern/jushoubaogao/jushoubaogao.css。
- Java/classes: src/avicit/pb/jushoubaogao/controller/JuShouBaoGaoController.java。
- Mapper XML: none。
- Properties/config touched: none。
- Generated or uploaded assets: none。
- Local-only test fixture: db/ju_shou_bao_gao_test_data.sql（包含 JBG_TEST_ACCEPT_UNIT、JBG_TEST_NODE_TRACE，可重复执行，不得复制或运行到内网）。

## Pitfalls And Decisions

- Pitfalls: 统计年份和月份只使用 CREATION_DATE，不使用 FSSJ 或质量处理日期 ZL_FSRQ；本地测试不要依赖 BPM 流程状态；内网部署必须通过唯一开关切回 BPM 流程状态。
- Delivery gate: 只有进入“打包到内网”阶段才允许把交付源码切为默认读取 `BPM_CLIENT_HIST_PROCINST_V` 流程状态；本地开发、本地测试、本地验收必须显式设置 `-Dpb.jbg.tempStatusMode=true` 使用 `JBG_TEST_STATUS`。
- Debug notes: 无数据年份仍需返回空数组和 0，页面不能因接口无记录报错。
- Debug notes: JSP 页面使用 `<base href>` 时，模块静态资源必须使用 `request.getContextPath()` 绝对路径；相对 `static/...` 会解析到 `/avicit/pb/jushoubaogao/static/...` 并导致 CSS、JS、ECharts 全部 404，页面表现为改动未生效。
- Rejected approaches: 不新增统计表；不引入 Vue/React 或 CDN；不使用 3D 图表。
- User preferences: 一眼看到结论、图表简洁素雅、关键数字标注、标题直指结果、单页主次分明。
- Product review decision (2026-08-24): 领导首屏必须优先回答报告规模、闭环、积压和紧急风险；数据库实际年份来自 FSSJ，不得固定展示近五年；SZDW 空值必须作为数据质量单列，不能成为单位排名第一；流程覆盖率不足时闭环率必须带数据不完整告警；详见 `docs/reports/ju-shou-bao-gao-product-review.md`。
- Business rule update (2026-08-24): SFNM 为必填字段；匿名统计只展示“匿名/非匿名”，不展示数据库原值“是/否”，也不生成“未填写”类别；空值或未知值只进入数据质量告警。
- Business rule update (2026-08-24): 单位排行不使用饼图，改为分页排行榜；字段顺序为排名、申报单位、报告总数、已完成、流转中、拟稿中、待处理、闭环率、紧急未完成，明确移除“未启动”。
- Business rule update (2026-08-31): 首页四卡固定为年度报告总数量、已完成数量、处理中数量、闭环率；“处理中”仅统计状态“流转中”，不等同于全部未完成；闭环率仍为已完成/年度报告总数量。
- Interaction decision (2026-08-31): 工作进展情况和月度报告趋势各显示“总体、质量、安全、生产、技术、其他”标签栏；两组标签分别独立切换，只更新各自图表、摘要和选中状态，互不影响；总体使用全年全部数据，其余按 BGLX 精确值过滤，切换年份时两组均恢复总体。
- Visual decision (2026-08-31): 移除匿名报告占比图，但保留匿名字段异常数据质量指标；报告类型分布横跨两列占满整行。
- Business rule update (2026-08-31): 报告类型分布的悬浮提示固定展示五项：未受理（状态“拟稿中”）、处理中（状态“流转中”）、已完成（状态“已完成”）、报告数（该类型全部报告）、闭环率（已完成/报告数，固定保留两位小数）；其他流程状态只计入报告数，不并入前三项。
- Business rule correction (2026-08-31): “工作进展情况”图本身也必须固定展示上述五项业务指标，不再直接展示未启动、拟稿中、流转中等原始流程状态；切换总体或任一报告类型时均使用相同映射，摘要和单项悬浮提示同步使用业务名称及单位。
- Business rule update (2026-08-31): 月度趋势的每个月份数据同时返回未受理、处理中、已完成、其他状态、报告数和闭环率；悬浮提示固定展示五项业务指标，存在未启动或异常流程状态时额外显示“其他状态”，各状态之和必须等于当月报告数。
- Visual decision (2026-08-31): 报告类型分布改为横向堆叠柱，未受理使用金黄、处理中使用深蓝、已完成使用绿色、其他状态使用灰色；每根柱子的四色段之和严格等于该类型报告数，右侧继续显示该类型总数及其占全年报告数比例。
- Business rule update (2026-08-31): 单位排行榜增加“报告单位、受理单位”两个独立标签，默认报告单位，切换只使用同一次接口返回的数据。报告单位列固定为排名、报告单位、报告总数、质量、安全、生产、技术、其他；只统计 SZDW 非空记录，各类型按 BGLX 精确值计数，“其他”不吸收空值或未知类型。
- Business rule update (2026-08-31): 受理单位列固定为排名、受理部门、受理总数、已完成、处理中、未受理、闭环率；状态分别对应主流程已完成、流转中、拟稿中，闭环率为已完成/受理总数并保留两位小数。DYN_JSBG_YWCL 每一行均计数且不去重，按修剪后的 ZRDWMC 名称归并，不使用子表 STATUS。
- Intranet data decision (2026-08-31): 正式模式仅在报告完全没有 DYN_JSBG_YWCL 子表行时，取 BPM_CLIENT_HIST_TASK_V 中最新 TASK_NAME_='task21' 记录，使用 ASSIGNEE_DEPT_ 关联 SYS_DEPT_V.DEPT_NAME；有子表脏行不回退。真实表或 BPM 查询失败必须明确报错，不得回落到本地测试数据。
- User delivery instruction (2026-08-31): 打包到内网时必须切换为正式模式。打包门禁必须确认内网 Tomcat JVM 参数包含 `-Dpb.jbg.tempStatusMode=false`，部署后完整重启 Tomcat，并通过接口返回的 `statusTemporary=false` 和 `statusBasis=BPM_CLIENT_HIST_PROCINST_V.BUSINESSSTATE_` 验证切换生效；未完成该检查不得交付。
- Display decision (2026-08-31): 所有五项状态展示统一按“报告数、已完成、闭环率、处理中、未受理”排序，适用于顶部指标、工作进展图及摘要、月度悬浮提示和受理单位表；报告单位的业务类型列不属于状态排序。
- Display decision (2026-09-02): 首页移除流程覆盖率、无流程实例、单位信息缺失、类型信息缺失、匿名字段异常整行；受理单位摘要将 `unresolvedReports`、`childRecords`、`task21Fallbacks` 依次显示为“本单位直接办理数量、分发其他单位办理数量、表单回退数量”。
- Business rule correction (2026-09-01): 全部年度筛选、月度趋势、报告单位及受理单位统计统一按 DYN_JSBG.CREATION_DATE 归属年份和月份，FSSJ 不再参与任何统计时间口径。
- Efficiency rule (2026-09-01): 受理单位“接收平均时间”取单份报告最早非空 `党建工作部.CLSJ` 到其后首条非空 `业务部门分发.DKSJ`；未到分发时计算到接口请求时间，缺少党建处理时间或负时长排除。
- Efficiency rule (2026-09-01): “平均处理时长”取首条非空 `业务部门分发.DKSJ` 到最新流程实例 `END_`，未结束时计算到接口请求时间；“提交人力协办次数”按 `JD='人力复核'` 的轨迹行数统计，未经过按 0 次。三个平均指标按受理单位名下去重后的“单位+报告ID”计算，同单位重复受理子表行只影响受理总数，不重复影响平均。
- Visual decision (2026-08-31): 完整移除“报告类型分布”图及前端 ECharts 初始化/渲染，保留接口 `typeBreakdowns` 供工作进展和月度趋势的类型标签使用；页面主标题改为“全业务域举手报告概览”。
- Visual decisions (2026-08-24): ECharts 4.1.2 使用统一业务色板：深蓝 `#3F5AA9`、绿 `#68A844`、金黄 `#D3A43A`、砖红 `#B3434F`、青蓝 `#4B9BB5`；页头的本地模拟状态使用低干扰状态提示，不使用大块橙色边框。
- Layout decisions (2026-08-24): 首屏突出总量、闭环率、待处理、紧急未完成；状态和月度趋势为主图；单位排行榜全宽放底部，单位列固定约 240px，数字列固定宽度，表格默认每页 10 条并可切换 20/50。
- Delivery priority: P0 数据可信（实际年份、流程覆盖率、对账结果、空值治理）先于 P1 视觉和趋势，P2 再做下钻和导出。

## Verification

- Local URL/menu path: /pb/platform/avicit/pb/jushoubaogao/juShouBaoGaoController/toStatistics（标准菜单跳转）；直接 JSP 地址 /pb/avicit/pb/jushoubaogao/JuShouBaoGaoStatistics.jsp
- Test data: `db/ju_shou_bao_gao_test_data.sql` 为现有 DYN_JSBG 表提供可重复的 2026 年 72 条 `JSBG_TEST_` fixture，月度数量为 5,6,5,7,5,8,5,5,9,7,5,5 以验证趋势；只删除该前缀，不碰正式记录。正常年度数据 SFNM 仅使用 是/否，分别显示为 匿名/非匿名；异常空值由独立 fixture 验证并只计入 anonymousInvalidCount。
- Local simulation: 显式设置 `-Dpb.jbg.tempStatusMode=true` 后直接使用 `JBG_TEST_STATUS`，统计接口不触发 BPM 视图查询；未设置参数或设置为 `false` 时使用正式内网数据源。
- Checks performed: Java 编译；Node JS 语法检查；前端冲突检查读取模块文件且 0 warnings；Tomcat 和 Redis 重启；PB/Redis/DM/Tomcat 健康检查；2026 fixture 数据库对账为总量 72、已完成 21、流转中 30、闭环率 29.17%；编译后 Controller 反射聚合验证 `processingCount`、5 个 `typeBreakdowns` 和空分类 12 个月零值；浏览器使用真实模块 JS/CSS/ECharts 验证两组分类标签独立切换、切换年份均恢复总体、匿名图移除、报告类型全宽，以及 1366x900、375x812 布局无页面横向溢出。
- Verification note (2026-08-31): Redis 重启后既有浏览器登录态失效，正式受保护统计接口会 302 到登录页；未猜测或修改账号，接口聚合改由编译后 Controller 直接测试，页面改由真实静态资源加同结构数据验收。用户重新登录后仍需做一次受保护接口冒烟检查。
- Verification note (2026-08-31): 使用真实模块 JS、jQuery 1.8.3 和 ECharts 4.1.2 对质量、安全、生产、技术、其他五个类型逐一触发悬浮提示，确认五项顺序、状态映射、报告总数及闭环率两位小数均正确，包含 `0.00%`、`33.33%`、`50.00%`、`100.00%` 场景。
- Verification note (2026-08-31): 工作进展图使用 2026 年 72 条口径验证为未受理 16、处理中 30、已完成 21、报告数 72、闭环率 29.17%；切换质量类验证为 2、8、5、15、33.33%，月度图保持总体未联动；真实 ECharts 选项、摘要、闭环率 tooltip 和 1366px 截图均确认原始状态名称已从工作进展图移除且无文字重叠。
- Verification note (2026-08-31): JDK 8 编译 Controller 后通过反射聚合验证月度 `1+1+1+1=4`、闭环率 25.00% 和类型 12 个月完整性；浏览器验证 3 月 tooltip 为未受理 1、处理中 2、已完成 1、报告数 4、闭环率 25.00%，安全类型堆叠为 `1+1+2+1=5`，四色、图例、总数标签正确；1366px 与 375px 截图无横向溢出或图例遮挡。
- Verification note (2026-08-31): 单位排行榜分类改造通过 Controller + DM8 反射验证：年度报告 72、有效报告单位 4；质量部报告总数 15 且质量列 15；本地受理源为子表模拟记录 72、最新 task21 回退 1、未解析 1，最终受理记录 73；同报告同单位重复行保留，旧 task21 单位被排除。
- Verification note (2026-08-31): JBG_TEST_ACCEPT_UNIT 建表审计字段 8/8 通过检查；fixture 重复执行后数据库恢复为已完成 21、流转中 30、拟稿中 16、未启动 5。执行 UTF-8 fixture 时 disql 会话必须先设置 `CHAR_CODE UTF8` 和 `LOCAL_CODE UTF8`。
- Verification note (2026-08-31): 真实 jQuery 1.8.3、ECharts 4.1.2、模块 JS/CSS 浏览器验收确认报告单位 8 列与受理单位 7 列独立切换、闭环率固定两位小数；1366px 页面宽度与滚动宽度均为 1351，375px 视口下均为 360，表格仅在自身 275px 容器内横向滚动，标题、标签和分页不重叠。前端冲突扫描 3 文件、0 warnings。
- Verification note (2026-09-01): 受理效率接口在本地测试模式实测 `ok=true`、`statusTemporary=true`；质量受理部总数 16（含同单位重复受理行），三个平均按 15 个唯一单位+报告样本计算，接收平均 60 分钟、人力复核平均 0.13 次；来源为子表记录 72、处理人节点回退 1、未解析 1。真实页面展示 10 列和“处理人节点回退”；受理表最小宽度压缩为 1120px，1366px 视口下 1276px 容器无需横向滚动且末列完整可见，375px 视口页面无横向溢出，表格仅在自身 305px 容器内滚动。
- Verification note (2026-09-01): 本地 DM8 的 DATE 会丢失时分秒，JBG_TEST_NODE_TRACE 四个非审计业务时间列使用 TIMESTAMP；八个 PB 审计字段仍按规范保持 DATE/VARCHAR2/NUMBER。fixture 通过 DATEADD 构造分钟轨迹，重复执行后 147 条轨迹、基准接收间隔 60 分钟，SQL 错误数 0。
- Verification note (2026-09-02): JS 语法、限定文件 `git diff --check`、旧文案/旧 DOM 扫描和 PB 前端冲突扫描（3 文件、0 warnings）通过；已登录 Chrome 打开真实 JSP，确认质量指标整行消失，切换受理单位后摘要按“本单位直接办理数量、分发其他单位办理数量、表单回退数量”顺序渲染且无布局重叠。本地正式模式接口因缺少可用 BPM_CLIENT_HIST 视图数据返回既有配置错误，故页面以 0 值完成本次前端验收。
- Known gaps: 本地 DM8 没有真实 BPM 业务关联，临时模式只能验证演示聚合；开始打包到内网时才允许移除/改写 `pb.jbg.tempStatusMode` JVM 参数、切回 BPM 关联并做一次真实流程状态核对。单位排行榜需继续用 20+ 单位和 10 字单位名做分页截图验收。

## Intranet Handoff

- Current task package (2026-09-24): `D:\pb-release\内网补丁-举手报告统计下钻-20260924-105807.zip`（同名目录）。仅交付本次 JSP、统计 JS、新增下钻 JS 三个运行文件，附接入说明、候选清单、哈希清单、两个修改前本地文件的回退参考。未混入此前安全类型归并 Java 或其他模块改动，内网需先核对已具备安全双值归并逻辑。
- Git release checkpoint (2026-09-24): 本次变更已单独保存并推送 `a17bacc668f7cadf36711ac134f6287303c843ce`，分支 `codex/jsbg-statistics-drilldown-20260924`，父提交 c91e9ab。使用独立临时索引保存本次五个文件和本次记忆条目，未切换工作分支、未改动原暂存区，未推送原分支另一项未发布提交。原工作区修改仍保留，但本次版本可从该发布提交取回。
- Packaging verification (2026-09-24): 从 Git 差异生成 3 个运行候选；模块目录及 ZIP 覆盖 3/3、0 缺失；ZIP 完整性与清单哈希核对通过，ZIP SHA256 为 `2b2d7ccb36acf2d832a513300a9f68131d6aaa7826321ca3357834028ab5f602`。本地 GET 统计入口和接口为 302 登录拦截，新脚本 200；登录态 JSON 与内网专属 jsbg_lcc 真实配置/对账未验证，包明确为待内网配置与验收。未更新内网已部署基线。

- Package path: `D:\pb-release\内网补丁-党委计划3.0-举手报告统计-20260902-140543` 及同名 ZIP；此前 `内网部署-举手报告统计-党委计划3.0-20260902-134653` 完整包已被补丁包取代，不用于本次部署。
- Files to copy: `JuShouBaoGaoStatistics.jsp`、`jushoubaogao.js`、`jushoubaogao.css`、`JuShouBaoGaoController.java`；按当前 PB 内网发布规范不打包 `.class`，由内网测试环境使用 JDK 8 编译源码。
- SQL/platform config to migrate: 无举手报告建表 SQL；手工新增菜单并配置访问权限，部署前只读核验 DYN_JSBG、DYN_JSBG_YWCL、DYN_JSBGYJB、BPM_CLIENT_HIST_PROCINST_V、BPM_CLIENT_HIST_TASK_V 和 SYS_DEPT_V；内网 Tomcat JVM 参数必须为 `-Dpb.jbg.tempStatusMode=false` 或不设置该参数。
- Files/config not to copy: 模块记忆、`db/ju_shou_bao_gao_test_data.sql`、`db/ju_shou_bao_gao_invalid_anonymous_fixture.sql`、JBG_TEST_ACCEPT_UNIT、JBG_TEST_NODE_TRACE、本地 Tomcat/Redis/DM 配置、截图和测试缓存。
- Mandatory delivery rule: 内网包中的源码必须默认使用真实 BPM 流程状态，且不得包含启用测试模式的环境配置；打包清单记录不得设置 `-Dpb.jbg.tempStatusMode=true`，建议显式设置 `false`，重启后核验 `statusTemporary=false`，否则阻止上线。本地测试必须显式启用测试模式。
- Packaging verification (2026-09-02): 两模块联合补丁目录和 ZIP 均通过 8/8 候选覆盖检查、0 缺失，源文件与包内文件哈希一致；举手报告统计目录仅含 4 个运行文件，无 SQL、测试数据或环境配置。JDK 8 编译、JS 语法和正式模式源码门禁通过；本地入口返回登录拦截 302、静态脚本返回 200。ZIP SHA256 为 `49C3A1156BC95B71A882C43526C836648D258B7D7A8CAF7B8B356ED7DFFD30AD`；内网部署后仍须登录核验 `statusTemporary=false`。

## 2026-09-01 Intranet Packaging Mode Gate

- 发布源码的 `pb.jbg.tempStatusMode` 默认值已从 `true` 改为 `false`，防止内网漏配 JVM 参数时访问仅本地存在的 `JBG_TEST_STATUS` 和 `JBG_TEST_ACCEPT_UNIT`。
- 正式查询只允许使用 `BPM_CLIENT_HIST_PROCINST_V`、`BPM_CLIENT_HIST_TASK_V`、`DYN_JSBG_YWCL` 和 `SYS_DEPT_V`。流程视图或真实子表查询失败时接口明确返回错误，不再降级到旧 `BPM_HIST_*` 表，更不会降级到本地测试表。
- 本地回归如需测试数据，必须在本地 Tomcat 启动参数中显式添加 `-Dpb.jbg.tempStatusMode=true`；该本地参数和测试 SQL 不得进入内网包。
- Schema correction (2026-09-01): 紧急类型使用真实字段 `DYN_JSBG.JJ_LX`。正式查询和聚合统一读取 `JJ_LX`；`JBG_TEST_STATUS` 不属于内网 DYN_JSBG 表，仅保留在显式本地测试分支，默认正式模式不会解析或查询该列。
- Workflow design update (2026-08-25): 采用责任单位子表驱动的 foreach/join 结构；1 个主责单位、多个次责单位并行办理，全部完成后统一质量审核，审核退回只回到指定单位；质量分发和业务部门分发共用同一责任清单规则。
- Intranet sync date: pending。
- Baseline update status: pending。

## Next Time

- Accepted correction (2026-09-24): 用户因内网没有复选框选项、导出视图不可直接编辑，明确改用文本框，并确认已按三处 JS 替换在内网测试通过。当前有效方案：JBG_REPORT_TYPES 查询项为 text；总体传空，其余传标签原文；使用平台包含查询，“安全”也会匹配额外含该词的名称，用户已接受。统计图自身精确归并口径不变。此条取代下方初版复选框部署方案，不再要求修改视图 XML。
- Local synchronization (2026-09-24): `jushoubaogao-drilldown.js` 已同步类型参数、文本回显和 text 控件检查三处；部署说明与浏览器测试同步。内网上下文为 `/newpb`，本地为 `/pb`。旧 ZIP `20260924-105807` 和发布提交 a17bacc 保留为初版回退参考，未覆盖；本次文本框修正尚未重新打包或推送，不应再次交付旧包作为最新版。
- Text-mode verification (2026-09-24): JS 语法检查通过；系统 Edge 使用真实 jQuery/jqGrid/ECharts 的浏览器回归全部通过，覆盖 30 组列表、30 组图表点击、文本回显及锁定、“安全异常值”也被包含的接受口径、分页/排序/重置、空年份和配置缺失阻断，无页面脚本错误。

- Interaction update (2026-09-24): 工作进展图支持柱条、数值标签及指标名称下钻；报告数→all，已完成/闭环率→ended，处理中→active，未受理→start。目标为内网标准视图 `jsbg_lcc`，入口 `platform/eform/bpmsCRUDClient/toViewJsp/jsbg_lcc`，系统内新页签保留统计页。条件使用已渲染的统计年份、工作进展图独立类型标签；总体不限制类型，安全同时精确匹配两个历史值。零数据仍展示可点击的五项名称。
- Implementation update (2026-09-24): 修改统计 JSP 与 `jushoubaogao.js`，新增 `jushoubaogao-drilldown.js`。同一扩展脚本通过内网视图“JS文件扩展”接入；只在 jsbg_lcc 且带 jbgDrilldown=1 时向标准列表请求 param 注入条件，首次请求、分页、排序及重置均保留范围，普通菜单请求不改写。下钻禁用独立后端分支的快捷关键词查询，保留其他高级查询项。
- Deployment prerequisite (2026-09-24): 内网视图须增加主表 CREATION_DATE 的 dateTime 查询项（formFiledID=JBG_CREATION_DATE）和主表 BGLX 的 checkbox 查询项（formFiledID=JBG_REPORT_TYPES）。当前设计器隐藏 checkbox 选项，需在备份的视图 XML 中调整该专用项后重新导入发布；不能只改生成 HTML。脚本检测缺项后中止查询，避免显示全部记录。日期按 PB DATE 秒级精度传当年 01-01 00:00:00 至 12-31 23:59:59。完整步骤见 `docs/jsbg-lcc-drilldown.md`。
- Verification (2026-09-24): `scripts/test-jbg-drilldown.py` 使用系统 Edge、真实 jQuery 1.8.3/jqGrid 5.2.0/ECharts 4.1.2 与模拟数据接口，通过 30 组列表条件、30 组坐标轴实际点击及柱条点击、月度标签独立性、切换零值年份、年度边界、安全别名、分页/排序/重置、普通菜单及错误配置阻断测试，无浏览器错误；JS 语法与限定文件 diff 检查通过。未改 Java，无编译重启需求。内网真实视图尚未配置/联调，不得将本地模拟列表回归描述为内网对账完成。

- Business rule update (2026-09-21): 用户确认安全分类兼容 BGLX 旧值“安全”和完整值“安全（技安环保/保密/保卫/合规等）”；在 Controller.aggregate() 读取类型后统一映射为“安全”，工作进展、月度趋势及报告单位排行榜共同生效，前端显示及接口分类键保持“安全”。

- Read first: 本文件及 JuShouBaoGaoController.java。
- Likely change points: 统计维度、年份筛选、页面图表配置和单位排行榜分页；单位明细通过 unitDetails 返回全部有效单位，前端默认每页 10 条。
- Do not touch without confirmation: DYN_JSBG 表结构、既有低代码表单和流程状态含义。
