# Module Memory: ju-shou-bao-gao-award

## Identity and status

- 独立模块：举手报告总结／评奖；项目 D:\codeXPorject\pb\pb。
- 用户已批准独立模块记忆。2026-10-23已恢复开发，代码、两表、存储模型、表单注册及BPM已在本地安装并验证，不是10月22日暂停时的状态。
- 用户授权“系统里随便搞个账号和角色，我去内网再手动换”，已建立专用测试人员及角色，不重复询问。
- 本地入口：http://127.0.0.1:8080/pb/platform/avicit/pb/jushoubaogao/award/manage 。2026-10-26 已通过正常登录加平台原生资源授权的浏览器验收，内网接入待目标环境验收。
- 当前部署以 docs/ju-shou-bao-gao-award-deployment.md 为准；开发历史见 docs/ju-shou-bao-gao-award.md。本次未提交或推送 Git。

## 2026-11-09 导出补丁打包交付

- 用户要求打包到内网，并再次确认附带“月度考核部门完整性”。补丁目录/ZIP：`D:/pb-release/内网补丁-举手报告评奖导出及月度部门完整性-20261109-113742`（ZIP为同名加.zip）。两个中文模块目录，共4个工程文件：评奖 AwardService.java；月度 MonthlyAssessmentResult.java、MonthlyAssessmentWriter.java、monthly_assessment_department_required_patch.sql。
- 本地提交 `02ca1e7` 仅包含这4个工程文件。GitHub HTTPS连接失败后用户明确“别推送了，直接打包吧”，按用户指令跳过推送；未确认远端已更新，未更新内网部署基线。
- 包内3Java干净JDK8编译通过；包内源码产物评奖150项、月度28项数据库/约束回归通过，月度夹具回滚。真实登录浏览器11项通过：当前JSP、JSON、GET导出、实际非管理员角色API及空明细草稿11列XLSX；临时测试口令哈希/资源授权已恢复，Tomcat/Redis重启后登录页200。无评奖业务数据写入。管理员真登录和非空完整数据导出仍待内网验证，本地缺FBDW。
- 目录/ZIP覆盖4/4、缺失0，ZIP CRC及SHA256清单复核通过。附部署说明、只读预检、来源依赖和验证报告，不含class/JAR/环境配置/测试工具/账号数据。内网须先核查FBDW等来源字段；月度空值查询0行后按现有约束状态执行一次新CHECK；3Java编译到实际运行目录并重启。非首次安装，不重带页面、Mapper、流程或原建表SQL。
- 月度一次性携带提醒已标记随本包交付，后续不因该提醒重复加包；是否内网部署仍待用户确认。

## 2026-11-09 导出身份列按管理员角色控制（最新规则）

- 用户新增明确规则：当前登录用户有角色名称“举手报告管理员”时导出全部 13 列，否则从导出中移除“报告人”“报告人工号”两列，只导出 11 列。此规则覆盖下方最初导出的“固定保留身份列、按流程阶段留空”行为。
- 只改业务代码 AwardService.java：注入平台 SysUserRoleAPI；exportIdentityVisible 从当前 HTTP 会话取用户，遍历 getSysRoleListBySysUserId 返回的全部角色，按 getRoleName 精确匹配。无管理员账号特例，无新增菜单、按钮、角色配置或行数据权限限制。
- 导出仍先通过 detail 的原有行权限检查；导出身份显隐只由角色决定，与流程阶段无关。为了让管理员在页面身份隐藏阶段也能导出姓名/工号，原有整单查询同时读取明细表 REPORTER_NAME/REPORTER_NO，按明细左关联 DYN_JSBG，保留原报告缺失时的身份快照。页面详情/原报告等显隐规则不变。
- 表头和数据行同步增删两列；标题合并区域、金额合计、描述/结果列宽随列数自动对齐。仍无数据库结构、流程、配置迁移。
- scripts/AwardExportTest.java 先复现旧实现的普通用户列数断言失败；修改后运行目录 Java 的 150 项检查通过，覆盖多角色精确匹配、相似名称/角色编码不误判、无角色、管理员/普通用户分别在页面身份可见及隐藏阶段、13/11 列及敏感内容不写入普通用户工作簿、快照/空值/金额/合计与行权限先检查。真实 DM 派生 SQL 和真实 XLSX；角色 API、HTTP 会话及详情为测试替身，未做真实登录角色验收。
- 已编译到 WebRoot/WEB-INF/classes，Tomcat/Redis 重启完成、登录页 HTTP 200。本地 FBDW 缺列限制仍在，未补列；完整内网数据导出仍需内网验证。未打包、提交或推送 Git。

## 2026-11-09 奖励清单导出字段

- 用户要求导出按图片固定 13 列：序号、表单编号、报告类型、标题、报告人、报告人工号、报告单位、问题或隐患描述、受理业务部门、分办单位、办理结果、奖励等级、奖励金额；标题“举手报告奖励清单”。
- 用户明确三个字段均取 DYN_JSBG：分办单位 FBDW、办理结果 JS_BLJG、受理业务部门 JS_YWBM。报告类型取 BGLX，问题或隐患描述沿用 WTYHMS；其他已有值保留评奖明细快照。按 REPORT_ID 关联原报告，一次查询补取新增字段，CLOB 用 ResultSet.getString 读取，空值留空。
- 仅修改 AwardService.export 及相关 imports；保留现有行权限和身份显隐。身份隐藏时仍保留模板姓名/工号列，单元格留空；金额为数值、两位小数，保留合计。无表结构、流程、配置修改。
- 新 scripts/AwardExportTest.java：旧实现先在模板标题检查失败；修改后 49 项通过，使用真实达梦执行派生表 SQL 和真实 POI XLSX，覆盖列序/内容、CLOB 换行、空值/原报告缺失、整单批量查询、身份隐藏、合计、空单及权限先检查。详情与 HTTP 响应为测试替身，不是登录后的整链路验收。
- 本地 DYN_JSBG 缺 FBDW（其余四个原报告字段存在），未擅自补列或改用其他字段。完整真实数据导出待具有 FBDW 的内网表验证；本地非空评奖单直接导出会因缺列失败。Java 已编译到 WebRoot/WEB-INF/classes，运行目录版本的 49 项检查通过；Tomcat/Redis 已重启，登录页 HTTP 200。未生成补丁包、提交或推送 Git。

## 2026-10-27 创建部门字段范围确认

- 用户明确“评奖的暂时别补了，项目规范里面”。本次只将项目建表规范及检查器补为 9 个必需字段，新增 CREATED_DEPT VARCHAR2(50)。撤回评奖模块相关源码、DDL、安装器和测试的补字段改动；评奖业务表未执行补列。现有评奖表仍无 CREATED_DEPT，不能配置引用此字段的规则。后续迁移须按用户另行明确的范围执行。

## 2026-10-26 内网行权限未命中：Mapper 资源名称修复

- **最终修订**：用户在 Windows 调试读取 Linux 环境登记的权限，实际运行资源与数据库 MAPPER_NAME 不同；用户确认两次 checkMapper 后 rules 仍为 0。仅按当前加载资源查找仍不完整。现在 AwardDataPermission 注入 JdbcTemplate，从 SYS_DATA_PERMISSIONS_METHOD 查询 TYPE=0、TABLE_NAME=DYN_JSBG_PJ 的实际 MAPPER_NAME，按精确文件名（含 Windows/Linux 路径资源格式）识别本模块，再将数据库原值传入平台 checkMapper，继续由原生用户角色、执行方法和公式决定范围。合并命中的规则交给平台原有 SQL 解析；不直接放开/限制未授权账号，不更新内网权限表。
- 新增跨部署目录回归：修复前“配置路径与运行路径不同”断言失败；最终 61 项真实 DM/原生权限引擎检查通过，数据全部回滚。用户内网应完整替换 AwardDataPermission.java（新增 JdbcTemplate 和 ArrayList imports、jdbc 注入字段、规则查找循环），避免只改原方法的一行。原 ZIP 未更新。

- 用户截图确认配置类型为普通模块、表 DYN_JSBG_PJ、方法 selectVisibleAwardIds 均正确；平台保存的 mapperName 是 Linux `file [/mnt/data/newpb/WEB-INF/classes/avicit/pb/jushoubaogao/award/dao/AwardPermissionMapper.xml]`，原代码固定文件名。平台 checkMapper 对 MAPPER_NAME 精确匹配，因此原代码查询不到规则，沿用未配置规则不过滤的逻辑。
- 仅修改 AwardDataPermission.filter()：先读取 SqlSessionFactory 中该 MappedStatement.getResource() 并用其查规则；未匹配到时兼容原文件名。其余角色 OR、规则解析、无公式语义及业务范围保持原样，无新增授权限制。不能继续指导用户将平台自动生成的完整资源名改成文件名。
- AwardDataPermissionTest 增加 Linux/Windows 的 file [...] 资源标识查询及详情越权校验；修复前资源名称规则断言失败，修复后 59 项通过（真实 DM 与原生权限引擎，HTTP/资料接口测试替身）。旧本地元数据字段长度较短，测试使用短部署路径保留完整资源标识格式；未修改表结构，测试数据全部事务回滚。
- 已编译本地权限类；用户继续内网手改，不生成包、不推送 Git。部署说明同步纠正；原 ZIP 未更新。本次不改变表单 activityname 待排查问题。

## 2026-10-26 受理业务部门改取申报表 JS_YWBM

- 用户明确“添加申报单里面的受理业务部门应该对应申报表 JS_YWBM，本地改后告诉修改位置”。本地确认 DYN_JSBG.JS_YWBM 已存在，VARCHAR2(255)，无需增列。
- 仅修改 AwardService.receivingDepartments()，返回 `select ID REPORT_ID,trim(JS_YWBM) UNIT_NAME from DYN_JSBG`。原接口的 ACCEPT_DEPARTMENT 别名、部门模糊筛选、分页总数保持一致。弹窗与参评报告列表复用同一接口，因此两处按同一原表字段显示/筛选；空值显示既有“—”，不再回退业务处理子表或 task21 部门。
- 更新 AwardListQueryTest 的旧子表/任务来源假设，使用派生原报告数据验证 JS_YWBM 原文、首尾空格、多部门文本匹配、空值不匹配/不回退、分页、参数绑定及当前流程信息，262 项真实 DM 只读检查通过。AwardService 编译完成；不生成包、不推送 Git，内网只需手改此方法、编译部署并重启。
- 前一问题“发起页面 activityname 为空”仍待内网页面 `_bpm_defineId/_bpm_firstTaskName/_bpm_firstTaskAlias/_bpm_deploymentId` 输出确认，尚未定位根因或修改其初始化逻辑。

## 2026-10-26 内网参评报告为空：流程状态兼容修复

- 用户提供内网真实查询截图：SFNM=否、BUSINESSSTATE_=ended 有 279 条，其他状态为 active/start；本地原查询只匹配中文“已完成”，导致内网无参评报告。
- 精准修改两处：AwardService.ELIGIBLE 用 `in ('ended','已完成')`，同时作用于列表、总数、选择预览和保存资格校验；AwardSubmitCheck 的流程提交监听接受这两个完成状态。仍只接受非匿名已办结报告，不放开 active/start 或其他状态，不涉及行权限。
- 新 scripts/AwardReportStateTest.java 使用真实 DM SQL，以派生流程视图复现状态编码差异，无数据库写入。修复前 ended 的列表总数/行、选择预览、BPM 提交校验共 4 项失败；修复后 28 项通过（ended、已完成、active、start、已终止、unknown、null）。原列表 260 项只读 DM 回归通过，两个 Java 已编译到运行目录。
- 用户明确“不要生成，本地改后告诉修改位置，内网手动改”：未生成本次补丁包，原首次安装 ZIP 未更新；不要再把原 ZIP 当成包含此次修复的版本。内网手改后需编译两个类并重启 PB，无 SQL/流程重新导入。

## 2026-10-26 首次内网安装包

- 用户明确“现在打包……不用推送git”；按首次安装范围生成 `D:\pb-release\内网安装-举手报告评奖-20261026-101908.zip`（对应同名目录）。25 个工程文件，ZIP 共 33 个文件，包含安装说明、验证报告、路由审计与 SHA256 清单。未更新内网已部署基线。
- Git 候选加依赖闭包：模块 9 个 Java、权限 Mapper 源/运行时、3 JSP、3 JS/CSS、两表 DDL、AwardInstall.java、三份原生流程文件及最新部署说明。公共 `pic.jsp` 仅可选 showOpenForm 参数，是只读图依赖。没有 class、JAR、环境配置、数据库转储、测试账号/角色/认证辅助工具或无关模块。
- 首次安装/重复安装/旧表补列：`scripts/AwardInstallTest.java` 在临时 DM schema 内验证 8 项通过，schema 已删除。安装器未修改。
- `scripts/test-jbg-award-release.py` 使用标准 PB 登录和真实 DM/Spring/BPM，通过 84 项检查。6 个测试账号，两条首级分支均真实办理至结束；覆盖原生选人、默认信息、保存回填、非法金额保持原数据、办公会提示、末节点/办结身份可见、真实 XLSX、只读流程图与路由方法/JSON。无认证桥、无业务接口模拟。本地临时资源授权和测试口令由本地 runner finally 恢复，重启后登录页 200；业务测试单仅留本地测试库。
- 本次补验前端夹具 46 项（HTTP/选人模拟）；沿用本轮同代码已通过的原生行权限 55 项、真实 DM 列表 260 项、原报告地址回归。全部模块 JDK 8 干净编译出的 11 个 class 与当前运行时逐字节一致；三份 JS 语法通过。jpdlx2 解码与 XML 一致，Mapper 两份哈希一致。目录及 ZIP 覆盖检查 25/25、缺失 0；ZIP CRC 和清单内全部哈希复核通过。
- 发现并写入部署说明：普通账号登录仍需原生菜单/资源授权，不存在模块新增角色限制；安装器默认元数据应用 1、组织 ORG_ROOT、数据源 dataSource，内网应核对。Java 源码需在内网编译，流程需导入发布，人员与行规则按内网业务配置。
- 验证边界：本地缺少原报告 jsbg 低代码表单，仅确认缺失时提示；内网须验证实际原报告内容、组织参与者及行权限公式。本轮未重跑退回/拿回专项及所有并发场景。历史旧脚本含会话桥/过期“是否通过”字段，不要直接运行它们或把历史数量作为最新验收结果。

## 2026-10-26 评奖单与结果接入平台行数据权限

- 用户明确范围为“评奖单与结果”；按平台规则过滤该列表／总数、年度、汇总、详情／open／流程记录、导出、历次参评结果。原报告选择范围及参评次数标记不变，不预设本人、部门等业务范围。
- 新增 `AwardDataPermission` 调用平台本地 `SysDataPermissionsAuthService.checkMapper/splicingSql`，以当前请求登录身份解析规则，将允许 ID 的子查询统一应用到主表别名 `a`。新增 `award/dao/AwardPermissionMapper.xml` 提供平台方法管理可发现的查询；从 SqlSessionFactory 读取该查询，避免重复 SQL。
- 内网配置：类型普通模块、表 `DYN_JSBG_PJ`、mapper **文件名** `AwardPermissionMapper.xml`（不是 Java namespace）、执行方法 `selectVisibleAwardIds`，再建规则并向角色分配公式。规则示例及部署步骤在 docs/ju-shou-bao-gao-award.md。
- 平台原有语义：未匹配到角色授权公式时不做行过滤；多角色按 OR 合并。当前部门变量 `#{loginDeptId}` 对应 `INITIATOR_DEPT_ID`，当前用户变量 `#{loginUserId}` 对应 `CREATED_BY`；变量本身会被平台加引号。不额外添加未授权拒绝、组织范围、角色或本人／待办查看例外。
- `detail()` 及派生读取受限；保存／首次发起继续沿用创建者／待办校验并回填本次操作结果，不因读取范围新增发起前提。后续查看仍按行规则，内网配置需覆盖实际应可见的发起人／办理人。
- `AwardController.open` 将不可见单据显示为业务错误页；years 解析错误走现有 JSON 错误格式。无前端、流程或表结构修改。
- 新 `AwardDataPermissionTest` 55 项通过：真实 DM 权限表、真实平台规则查询／变量替换／SQL 拼接，模拟 HTTP 会话和用户资料接口；验证平台编辑器发现 mapper/方法、两角色、多角色、组合、本人部门变量、列表分页筛选、详情入口、汇总导出历史、无数据及失效规则、原报告范围和草稿保存。测试全部事务回滚，未持久化规则。原 AwardListQueryTest 注入不限制范围的测试替身，继续只检验原列表业务。
- 部署需复制新增权限类及 mapper XML 到 WEB-INF/classes，并更新 AwardService（含内部类）和 AwardController，重启后在内网平台手工配置，无额外应用配置文件。未打包或操作内网。
- 最终 Java 编译及 mapper 复制完成，Tomcat／Redis 重启后登录页 200，评奖路由正常注册，5 个读取／导出接口未登录均 302。55 项权限检查、260 项原列表 DM 检查、原报告表单地址回归通过；mapper 源／部署文件哈希一致。未进行标准登录浏览器验收。

## 2026-10-23 页面样式优化（Claude 调整之后）

- 用户本轮只要求标题居中和美化。保留当前业务行为，本轮仅修改 award.css 和三个模块 JSP 的 CSS 缓存版本（20261023-7），没有修改 Java、JS、流程或平台公共资源。
- 居中问题根因是 h1 明确设置 text-align:left 覆盖父级居中。现列表、表单标题都显式居中，列表发起按钮独立靠右，窄屏回归自然文档流。
- 采用蓝白表单、标题下金色短线、浅蓝分区标题／表头、隔行底色、金额汇总底色；发起信息桌面四列，中等屏幕两列，窄屏一列。已完成汇总突出数量和总金额。
- 无新框架、字体、图片或CDN依赖；资产仍在 WebRoot/static/pb-modern/jushoubaogao/award，所有CSS规则限定.jbg-award。部署样式时同步模块JSP的CSS版本引用。
- 验证：用当前JSP结构、真实PB样式与示例数据在Edge中做视觉检查（work/award-style-check/preview.py）；列表／表单各1440、1280、390宽度共6组，通过标题居中、页面无横向溢出及桌面四字段对齐。此次不是登录后的办理流程验收，没有重跑已因业务调整而过时的全流程脚本。
- 前端扫描7文件3条既有告警仍是jquery.dragsort插件名及hasOwnProperty只读调用，未添加全局脚本或原型修改。无Java修改，无需重启。

## 2026-10-23 第二轮界面与业务调整

用户提出 5 项调整，全部按原意实现；本轮只改模块内文件，平台公共文件仅加可选参数。

### 1. 去掉只读页三个页签（文本内容／流程图／流程记录）
删除 `AwardForm.jsp` 中的 `nav.award-tabs`。只读页现在直接按“表单 → 流程图 → 流程记录”纵向排列。列表页 `AwardManage.jsp` 的“参评报告／评奖单与结果”页签**保留**，那是业务切换而非页面导航。

### 2. 去掉表单页的流程说明文字
删除 `.award-note` 那段“流程：填写提交 → …”。节点说明改由流程图自身呈现。

### 3. 表单页标题居中
`award-heading` 增加 `award-heading-center` 修饰类，同时给 `#jbg-award-form` 加 `max-width:1320px; margin:0 auto`。原先标题左侧是状态徽标，本轮连同徽标一起移除（徽标内容本来就在顶部按钮区和流程图上重复）。

### 4. 去掉“是否通过”字段
- `AwardForm.Item.passed` 删除；`AwardRules.itemAmount` 删除，只保留 `amount(prize, value, required)`。
- `AwardService.save` 不再读取 `passed`，写库时 `PASSED` 固定为 `'是'`（列保留，旧数据兼容，导出与历史不再显示该列）。
- `AwardSubmitCheck` 同步去掉 `PASSED` 判断，提交时校验每份明细的奖等和金额。
- 前端删除 `.award-pass` 下拉、`sync()` 中的 PASSED 回写、`payload()` 中的 passed 字段，以及“未通过清空奖等金额”的联动。
- **业务含义变化**：现在“在明细里 = 获奖”，不获奖的报告直接从明细移除，不再保留“参与但未获奖”的记录。若要恢复该语义，需要新增独立的“未获奖”标记，不是回退 PASSED。

### 5. 原报告用平台默认方式打开
2026-10-23 用户再次明确已提供表单编码、希望内网直接打开，修正旧的流程历史跳转：`AwardService.reportFormUrl(reportId)` 查询 `EFORM_FORM_INFO where FORM_CODE='jsbg'` 获取当前环境 ID，拼 `platform/eform/bpmsCRUDClient/toDetail?formInfoId=<ID>&id=<原报告ID>`，参数做 URL 编码，前端仍用 `layer.open` type 2 弹窗打开。
- 使用平台原生只读 `toDetail`，不是可编辑的 `toformJsp`；已核对平台控制器字节码及生成视图的现有调用。原生控制器会读取表单当前版本。
- 不再依赖 `BPM_HIST_PROCINST` 来找原报告入口，不写死本地表单 ID、主机、端口，不新增配置或数据库迁移；内网现有 `jsbg` 表单正常发布即可。
- 回归脚本 `scripts/AwardReportFormTest.java` 直接调用真实服务、用 JdbcTemplate 替身提供两套环境的表单元数据。修复前因查询流程历史失败，修复后验证环境 ID、只读路由、报告 ID 编码、缺失元数据及空 ID 提示通过。Java 已编译到 WEB-INF/classes（仅既有 unchecked 警告）；Tomcat 和 Redis 已重启，登录页 HTTP 200。
- 本地 `EFORM_FORM_INFO` 无 `jsbg`（只有不相关的 `JBGS` 揭榜挂帅），`BPM_FORMS` 也没有 jsbg 行；内网存在。因此**内网才能验证真正的申报表内容**，本地只验证路由与弹窗。
- 该改动会让原报告以完整表单呈现，**报告人／工号在这条路径上不受“最后节点前隐藏”规则约束**——平台原生表单直接渲染，弹窗内无法裁剪字段。

### 6. 样式重整
`award.css` 追加表单页专用区块：卡片圆角与柔和阴影、分区标题左侧色条、明细表更紧凑、金额列加粗、只读输入灰底、页脚与规则条对齐。所有规则仍限定在 `.jbg-award` 下，未引入框架或 CDN。资源版本升到 `20261023-6`。

### 遇到的坑
- `BPM_HIST_PROCINST` 没有 `LAST_UPDATE_DATE_` 列，只有 `START_`／`END_`／`DBID_`／`FORMID_` 等；按不存在列排序会直接抛 `无效的列名`。
- 删页面元素后必须同步清掉 JS 里对它的引用（`#award-form-state`、`.award-pass`），否则控制台报错但不显眼。

### 本轮验证
Java 编译通过（仅 unchecked 警告）；三份 JS `node --check` 通过；`award-pass`、`award-form-state`、`passed` 残留引用扫描为 0；Tomcat/Redis 重启后登录页 200。**界面视觉效果和原报告弹窗未做浏览器实测**，需人工确认。

## 2026-10-23 代码评审整改（P0 缺陷 + 产品能力）

用户要求先修 P0 缺陷、再补齐产品能力，并按 `.codex`/全局 AGENTS.md 规则执行。本轮只改本模块文件，未新增框架或权限限制。

**撤回的误判**：评审初稿曾判定“已完成单据流程图必白”。核对 `pic.jsp` 与 `MyDesignerEditor.js` 后确认该判断错误——`entryId`（流程实例ID）非空时走 `getProcessXml` 分支，不依赖 `deploymentId`，平台自身 `bpmDomainManage.jsp` 也只传 `entryId`。真实缺陷是他人草稿预览路径：`startInfo` 抛异常时页面 500、`deploymentId` 取不到。今后流程图问题不得仅凭参数缺失就下结论，须读 `MyDesignerEditor.init` 的两个分支。

**已修缺陷**
- `AwardController.form()`：`service.detail(id)` 与草稿预览的 `startInfo` 均包 try-catch，非法 id 与流程未发布返回 AwardError 业务页，不再 500。
- `AwardService.activeNodes()`：用一次 `union all` 查询替代 `BPM_TASK + BPM_TASK_EXT1..8` 的 9 次轮询；`detail()` 只算一次节点集合，`save()` 复用。单次调用查询数由约 30 降至 3 以内。
- `save()` 明细校验：整单一次 `in (...)` 查询取快照，替代逐条含 `row_number() over(partition by ...)` 的 N+1；20 条明细的窗口计算由 20 次降为 1 次。
- `summaries()` 新增 `terminated` 状态过滤；`award-manage.js` 按“已终止”映射独立徽标样式，不再显示成草稿；`award.css` 增加 `.award-status-terminated`。
- 空态行 `colspan` 改为按当前 tab 列数计算，明细表按是否显示身份列取 8 或 10。
- `award-common.js` 的 `api()`/`error()` 支持传入错误容器；选单弹窗内新增 `#award-pick-error`，接口报错不再显示在弹窗背后的页面上。

**新增产品能力**
- 评奖年度 `DYN_JSBG_PJ.AWARD_YEAR VARCHAR2(4)`：首次保存默认当年，表单可选（当年+1 至当年-4），保存时校验 `20[0-9]{2}`；`AwardInstall` 幂等增列并按 `CREATION_DATE` 回填历史。
- 列表页新增年度筛选、导出入口与“已完成评奖汇总”卡片（评奖单数、参评报告数、通过数、各奖等份数、合计奖金）。
- 新接口：`/years`（已有年度）、`/summary?year=`（奖等分布与合计）、`/export?id=`（按单据导出 xlsx）。
- 导出用 POI 3.9 `XSSFWorkbook`；POI 3.9 的 `Workbook` 未实现 `Closeable`，**不能调用 `workbook.close()`**。导出列顺序跟随身份可见性规则，与服务端一致。
- 参评历史接口返回 `awarded` 标记，已获过奖的报告在历次参评弹窗顶部给出提示；仅提示，不阻挡，符合“允许跨单再次参评”的既有业务规则。

**本地验证**：JDK 8 编译通过（仅 unchecked 警告）；`AwardYearCheck` 确认列与元数据存在、历史单据年度回填为 2026；三份 JS `node --check` 通过；Tomcat/Redis 重启后登录页 200，`/years`、`/summary`、`/export` 未登录返回 302（路由已注册、登录拦截正常）。HTTP 级业务断言未跑：临时 JSP 会话桥被权限策略按“创建 RCE 面”拒绝，未绕过。

**未做（避免擅自扩大需求）**：草稿离开页面保护、只读页真 tab 切换、金额规则收敛到单一真源、结束节点 ID 去硬编码、节点标签去人名、旧人员列与 `AwardActors`/`AwardOfficeRoute` 清理、选单全选。均需用户确认后再做。

## Confirmed business

- 仅原流程已完成、非匿名（SFNM='否'）报告；一批一单一个实例；通过明细查参评历史，允许再次参评，不改原表标志。
- 特等奖3000～50000、一等奖3000、二等奖2000、三等奖1000、优秀奖200～500；含边界，最多两位小数，前后端校验。
- 填写提交 → 科室主任或副部长（二选一） → 部长／书记 → 公司领导 → 张梦办理 → end1。
- 2026-10-23最新规则：所有已登录用户可填报及发起，不校验发起角色或平台流程发起授权。列表直接发起空白表单，回填发起人、部门、完整时间；表内多选添加申报单。删除“审批安排”，各节点默认平台所有组织手工选人，内网由用户配置节点参与者，不在表单预选整条流程人员。
- 明细新增“是否通过”：否保留报告、清空奖等金额；是按金额规则。空单和待评定可暂存，提交至少一份且完成评定。审批可改评定和金额，返回填写节点可增删报告。PB原生上一步退回及拿回。
- 最后办理节点之前页面及模块接口均隐藏报告人／工号，并去掉前期按身份搜索；taskReceiver显示，用户明确办结后继续显示。退回前级再次隐藏。原报告自身页面及自由文本不在两个专用字段隐藏范围。
- 公司领导按钮“审批”；确认框只列特／一／二等奖及金额，取消不流转，修改后按最新明细确认。办公会线下，无额外线上节点、导出及奖金发放。
- 用户偏好：不新增组织数据范围、额外业务限制或配置文件依赖；保留平台已有安全机制。

## Files and configuration

- Java：src/avicit/pb/jushoubaogao/award/ 下 AwardForm、AwardRules、AwardService、AwardController、AwardActors、AwardSubmitCheck、AwardOfficeRoute、AwardDeputyRoute。
- JSP：WebRoot/avicit/pb/jushoubaogao/award/ 下 AwardManage.jsp、AwardForm.jsp、AwardError.jsp。
- 资产：WebRoot/static/pb-modern/jushoubaogao/award/ 下 award.css、award-common.js、award-manage.js、award-form.js；CSS限定 .jbg-award，复用PB控件，无新框架/CDN。
- db/ju_shou_bao_gao_award.sql：DYN_JSBG_PJ主表、DYN_JSBG_PJ_MX明细已安装；8审计字段符合规定；仅单内报告唯一，不限制跨单参评。主表新增INITIATOR_DEPT_NAME、INITIATION_TIME TIMESTAMP，明细新增PASSED；安装器幂等增列及元数据，旧有奖等迁移为通过。旧日期无法恢复已丢失的时分秒。
- scripts/AwardInstall.java 幂等安装两表、DB_TABLE/DB_TABLE_COL、BPM_FORMS；可传JDBC URL／库用户，口令只读环境变量。默认本地，元数据沿用应用1、ORG_ROOT、dataSource；不安装账号／菜单／流程。
- 存储模型 JSBG_AWARD_MAIN、JSBG_AWARD_ITEMS；URI表单code JSBG_AWARD、URL platform/avicit/pb/jushoubaogao/award/form。列表为独立JSP/controller，没有EFORM_TAB_VIEW，不需低代码生成。
- 流程 config/bpm/JSBG_AWARD.xml、PNG、原生.jpdlx2；key必须为小写 jsbgaward，本地最新定义jsbgaward-3。key只接受小写字母数字，与大写表单code不同。首级分支通过PB提交菜单选择；审批节点allorguser、isSelectUser=yes、userSelectType=manual、isAutoGetUser=no，无自定义路由条件或AwardActors。
- .jpdlx2通过当前PB实际DesignerAction.downJpdl从已发布定义导出，解码与受测XML逐字节一致。内网选子分类导入BPMS文件，核对表单、保存发布；先部署Java类。内网未执行。
- 本地用户 JSBG_TEST_START/OFFICE/DEPUTY/MINISTER/LEADER/RECEIVER，RECEIVER姓名张梦，TYPE=0普通用户以便原生选人树显示。旧JSBG_AWARD_*测试角色保留但新流程不依赖。随机密码不可直接登录，人工测试需平台重置密码。
- 内网直接配置节点参与者；无业务角色绑定、固定账号或姓名解析，无部门范围SQL限制。旧AwardActors/AwardOfficeRoute/AwardDeputyRoute及旧人员列仅为旧版本实例兼容保留，新版本不读写。旧实例继续原版本，新体验需新发起。
- scripts/AwardLocalFixture.java仅本地。报告1/2/5可参评，3匿名，4未完成；JSBG_IT_*及部分UUID验收单据保留。

## Platform pitfalls

- 用引擎内 avicit.platform6.bpm.web.service.BpmOperateService、avicit.platform6.bpm.bpmreform.service.BpmReformService，共享transactionManager；bpmclient HTTP会分离事务。实际已验证业务/BPM一起回滚。
- 启动返回DBID，历史用BPM_HIST_PROCINST.DBID_关联，不能用带key前缀的ID_。待办可能在BPM_TASK_EXT1…8，保存权用getTaskUrl。
- startInfo要显式补defineId，buttons.jsp依赖它。拟稿节点不配置参与者；process至少一条meta；发布PNG不可为空。
- JSP静态include的contentType/pageEncoding大小写与buttons.jsp一致：text/html; charset=utf-8、utf-8。
- PB默认暂存会启动新流程，本模块只覆盖自身bpmSave.execute，保存无流程草稿。异步保存回调前释放busy以便自动首次提交。
- 金额payload统一toFixed(2)，避免保存回填改变签名造成办公会确认重复弹出。
- 历史doGettracksByPage返回TrackVo数组，用currentActiveLabel、operateUserName/assigneeName、message/comment、eTime/timeName。
- 重复发起按同单ID幂等；并发首次插入可能一方报冲突，但不产生第二实例。跨单重复参评允许。
- AWARD_TITLE流程标题meta表达式未单独验证，不宣称标题表达式已确认生效。

## Validation and handoff

- Java已编译到WebRoot/WEB-INF/classes，重启Tomcat与Redis后验证。
- scripts/test-jbg-award-runtime.py：127项通过，真实DM/Spring事务代理/BPM。资格、金额边界、是否通过、身份隐藏／最终显示、两路径、各节点保存/退回/拿回、最终汇总、重复参评/发起/并发发起、事务回滚。
- scripts/test-jbg-award-browser.py：39项通过，新发起、子表加单、自动金额、越界、草稿、未通过清空、增删保留值、领导高低奖等/取消/修改后确认、PB原生自由选人及办结、历史只读、时间回填和无JS异常。test-jbg-award-open.py验证18项查看／办理和真实SVG流程图。
- 原统计下钻脚本通过30组列表组合、30次图表点击等回归；真实前端库配隔离统计/视图响应，不是生产数据库全链路统计验收。
- 自动化经localhost随机令牌临时JSP会话桥；服务/引擎/JSP真实，标准登录、门户可见性和内网角色组织未验证。模板 scripts/AwardRuntimeCheck.jsp.template 只供本地，脚本finally删除桥。
- 前端扫描6文件有3条已判读误报：jquery.dragsort插件名、两个JS读取Object.prototype.hasOwnProperty.call。未修改全局原型。3个JS语法检查、审计字段检查通过。
- 手工探索WebRoot/login/award-runtime-1023.jsp与award-test-1023.jsp收尾删除；正式模块不依赖它们。
- 仓库有大量无关脏文件，包括原统计下钻变更；本次只新增award子模块，勿回滚或打包无关内容。
- 内网仍需安装发布、用户自行配置节点参与者、真实登录复验。若用户要求正式打包，使用pb-intranet-packager处理相关Git提交/推送及首包范围，不把本次说明当已部署。
- 不记录凭据、令牌或密码。

## 2026-10-23 用户反馈后的修复

以下为历史过程记录；与上方最新规则冲突时以上方及本文件末尾为准。

- 用户反馈“页面太丑”“点击查看办理报错”。日志定位具体单据为他人创建的无流程草稿。通过实际Controller的pageModel调用复现原始IllegalArgumentException（推进员／科室主任发起角色校验），平台通用异常处理进一步NPE；不是原报告数据错误。
- AwardController.form分离草稿查看和发起：非创建者只读，不查发起权；本人草稿按原有角色与流程权限判断能否继续编辑。新建无权时展示AwardError.jsp业务提示。保存/发起服务端权限保持原逻辑，无新增角色或范围限制。
- 第二个复现问题：只读页先加载PB工具栏再隐藏，resize时main.js的smartBtnBar/diffWidth无限递归。AwardForm.jsp现仅在可编辑时包含buttons.jsp及流程样式/脚本；只读页不初始化FlowEditor/DefaultForm，无需改PB公共main.js。
- 界面采用统计页配色（灰底、白色内容区、靛蓝操作）、下划线标签页、带标签筛选、金额列右对齐、状态色。表单分审批安排/评奖明细；原报告弹窗分区。summaries新增FIRST_REPORT_TITLE供列表显示第一份报告标题，替代大段内部ID。样式仍限定.jbg-award，资源版本v=20261023-2。
- 重新编译AwardController/AwardService等模块Java并重启Tomcat和Redis。101项服务端、22项原浏览器、11项新增open入口/只读缩放专项检查通过。
- 新测试scripts/test-jbg-award-open.py；模板增加pageModel以直接验证实际Controller。重定向在会话桥中按控制器实际Location跟随，因为Playwright只拦截重定向首请求；没有模拟业务响应或宣称标准登录验收。
- 前端扫描现在7文件，仍是3条已判读误报（插件名称、Object.prototype只读调用）。测试模板和脚本仅本地使用，临时JSP由finally移除。

## 2026-10-23 后续明确调整

- 列表标题统一“举手报告评奖”；删除结果页“张梦确认办结后进入已完成状态，保留每次参评的独立结果。”及占位。
- 用户明确“发起流程都可以发起，别做限制”。删除 AwardService.requireStartPermission、BpmDisplayService依赖及Controller/save调用；所有登录用户可发起。此规则覆盖上文历史修复中的发起角色／权限描述。他人草稿只读、审批待办权、审批人角色、参评与金额规则不变。
- 流程图在可办理评奖单顶部“文本内容”旁“流程图”导航及下方区域；已用真实页面验证草稿图、审批中高亮及导航点击。只读预览目前只有流程记录。
- 旧验收截图流程图空白并非流程XML缺失，而是测试会话未覆盖mxGraph配置XML，返回登录页面。测试桥只增加两个固定图接口及workfloweditor.xml、wfeditor-commons.xml、wfgraph-commons.xml三个精确路径；未修改平台公共图形代码。今后图测试必须检查SVG节点和文本，不能只查HTTP200。
- 资源版本v=20261023-3；后端重新编译、Tomcat及Redis重启后，101项服务端回归、16项入口浏览器检查通过。无START/OFFICE角色的RECEIVER账号实际保存、启动及提交到主任；标准登录／内网仍未验收。
- 本轮未新增UI框架或依赖；前端冲突扫描仍为三条已判读误报。记忆及接入说明已同步最新发起规则，截图及说明复制到本会话outputs。

## 2026-10-23 表内选单、节点选人和公平评奖

- 最新页面无审批安排；默认列表为“评奖单与结果”，发起直接开空表单。发起信息只读，子表添加报告；是否通过、身份显隐规则见当前规则。静态资源版本20261023-4。
- 只读详情新增文本内容／流程图／流程记录导航，iframe嵌入平台pic.jsp，按实际deployment和entryId显示。详情图测试必须检查SVG节点，不仅HTTP状态。
- 新流程jsbgaward-3已发布并用真实DesignerAction.downJpdl导出.jpdlx2，与源XML解码一致。没有绑定张梦账号，不需要旧业务角色。
- 部门名称查SYS_DEPT_V.DEPT_NAME，不是SYS_DEPT.NAME。达梦本地DATE实际仅保存日期；发起时间使用独立INITIATION_TIME TIMESTAMP，读出格式yyyy-MM-dd HH:mm:ss，保留审计DATE类型。
- 列表与参评历史也按INITIATION_TIME倒序，兼容旧值回退CREATION_DATE；旧DATE同日值相同会导致新单按随机ID落到后页。浏览器39项已包含当前时间及保存回填专项。
- Headless Chromium对可编辑PB页面fullPage截图会触发平台main.js的smartBtnBar/diffWidth递归；普通1280／1440窗口resize和视口截图通过。测试可编辑页使用视口截图，只读页可全页；未改平台公共脚本。
- 本轮限定模块Java/JSP/JS/CSS/SQL/流程与验证脚本；无新框架/CDN，CSS限定.jbg-award，8审计字段检查通过，前端扫描3条均为插件名称／hasOwnProperty只读使用误报。
- 最终编译与重启后127项服务端、39项表单浏览器、18项查看办理检查通过，临时JSP清理。文档与截图已同步当前聊天outputs；未打包、提交或推送。

## 2026-10-23 筛选、行内提示与首次提交反馈

- 添加申报单关键词控件补 `type=text`，应用现有样式；弹窗及参评报告页新增受理业务部门筛选和展示。`reports` 新增可选 `department` 参数，旧 Java 四参数方法保留兼容。
- 部门查询沿用原统计来源：`DYN_JSBG_YWCL` 按 `FK_COL_ID` 关联，`ZRDWMC` 去重；无子记录时取最近 `task21` 的 `ASSIGNEE_DEPT_` 对应 `SYS_DEPT_V.DEPT_NAME`。本地缺子表则使用流程回退。参数绑定及 EXISTS 避免多部门重复计数，无数据权限、组织范围或配置依赖增加。
- 明细奖等／金额错误逐格标红于控件上方，加红边并聚焦首个错误；修改对应值时清除旧消息。空子表提示位于子表上方，接口错误仍用原错误区。清理行内消息只能选 `#award-items .award-field-error`，不能误删永久空表提示元素。
- 首次提交原生 `clickBut` 对多分支只提示“流程已创建”，因此本模块包装自身 editor.createButtons：启动成功后读取 `bpmSubmit.data` 打开节点选择，随后调用原生 BpmSubmit.execute 和选人；单分支直接选人。取消后重开不重复创建流程，已保存的首次提交跳过第二次自动保存。未改共享平台 JS，路由及参与者继续由平台配置。
- summaries 批量读取 `BPM_HIST_TASK_V` 的当前待办，`TASK_STATE_='1' AND TASK_FINISHED_='0' AND END_ IS NULL`，节点显示 `TASK_TITLE_`（`TASK_NAME_` 是内部 ID）；处理人使用 `SYS_USER`，优先 WORKHAND_USER_ 再 ASSIGNEE_。待办可能在扩展任务表，不能只查 BPM_TASK。新增 CURRENT_NODE／CURRENT_HANDLER，草稿显示填写／提交和发起人，办结或终止无处理人。
- 涉及 AwardController／AwardService、AwardForm.jsp／AwardManage.jsp、award-form.js／award-manage.js／award.css。无数据库结构、流程定义或配置迁移；资源版本 20261023-8。
- 最终 Java 已编译到 WEB-INF/classes，Tomcat／Redis 重启后登录页 HTTP 200，JS 语法检查通过。AwardListQueryTest 259 项只读达梦检查通过（部门子表用虚拟派生表补充，参评及待办使用真实数据）；AwardReportFormTest 回归通过。
- 新 test-jbg-award-feedback.py 通过 46 项浏览器检查：真实 JSP 主体／模块 JS CSS／原生 FlowEditor 与 BpmSubmit，HTTP 和选人边界模拟，覆盖红字位置、金额、首提单双路由、取消重开、部门筛选及当前处理信息，1440／1280／390 布局截图。不是登录后真实全流程验收，不创建临时 JSP 会话桥。截图在 output/playwright/award-feedback/。内网需真实登录复验。
