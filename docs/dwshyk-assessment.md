# 党委“三会一课”考核

## 入口与规则

页面入口：`platform/avicit/pb/dwshyk/assessment/toManage`。页面即查即算，样式沿用团委正式页面，使用平台 jQuery、jqGrid、layer。本期没有消息提醒。

考核年度 Y 为 Y−1 年 10 月 1 日至 Y 年 9 月 30 日，季度为 10—12、1—3、4—6、7—9 月。以 `Asia/Shanghai` 的服务器日期判断周期是否结束；月末、季末、9 月末 24:00 截止，下一天开始扣分。时间查询采用起点包含、下一周期起点不包含。

| 对象 | 项目 | 频次 |
| --- | --- | --- |
| 党支部 | 支部委员会 | 每月1次 |
| 有党小组的党支部 | 党小组会 | 所属小组合计每月1次 |
| 党支部 | 党员大会、党课 | 各每季度1次 |
| 基层党委、党总支 | 党委会、总支委员会 | 对应类型每月1次 |
| 基层党委、党总支 | 党员大会、党课 | 每考核年分别2次、1次 |
| 设直属纪委的基层党委 | 纪律检查委员会 | 每季度1次 |

每周期扣分为 `max(应开次数 − 按时次数, 0) × 0.2`，多开不抵其他周期，不设满分或封顶。未结束周期不扣分。完全缺会的完整年度：无党小组支部4.0，有党小组支部6.4，无纪委党委/总支3.0，设纪委党委3.8。

会议日期为 `MEET_DATE`，建表时间为 `CREATION_DATE`；按时次数要求建表时间也在该周期截止前。补录只增加总次数，不能恢复缺次扣分，不另重复加罚。建表日期缺失的记录计总次数，单独说明无法认定按时，不误标为补录。`LAST_UPDATE_DATE`、`IS_KH`、`MEET_ZJ` 均不参与考核判断。

## 组织与源数据

来源为 `DYN_THREE_FOUR` 和 `PARTY_ORGANIZATION`。所有适用基层党委、党总支和党支部均列出，包括没有会议的组织。公司根节点 `PARENT_ID='-1'` 不考核，名称含“离休”的党支部不考核；不扩大到名字仅含“退休”的组织，不增加成立日期、有效状态、审批或额外权限条件。

组织类型沿用 `ATTRIBUTE_01`：1为党支部，2为党委/总支（按现有名称区分），3用于识别党委直属纪委。党小组按名称含“党小组”且不等于“无党小组”识别，通过组织树归所属支部。普通下属支部会议不向上级汇总。

会议按内网 `PARTY_ID` 精确归属，兼容英文逗号、分号多ID并去空格、去重。党小组会可登记在支部或所属小组，纪委会可登记在党委或直属纪委；归属映射后按会议ID、考核组织ID和会议类型去重。

`MEET_TYPE`：0党员大会、1支部委员会、2党小组会、3党课、4纪律检查委员会、5党委会、6总支委员会。只按会议类型计次；会议主题关键词不拆分为多次会议。

内网截图的 `PARTY_ID` 已由用户确认是参会党组织ID，本地旧填报页仍可能按申请人所属组织写入。考核不改动旧填报页，也不回退到组织名称模糊匹配。内网交付前只读核对字段、类型码和多ID样例。

## 接口与统一月度收集

接口前缀为 `platform/avicit/pb/dwshyk/assessment/`。

| 方法/后缀 | 参数 | 返回 |
| --- | --- | --- |
| GET `toManage` | 无 | JSP页面 |
| GET `years` | 无 | `data`年份数组、`defaultYear`、`asOfDate` |
| POST `list` | `year/page/rows` | `data/page/total/records`及年度区间 |
| POST `detail` | `year/partyId` | `data`单组织结果及`periods` |

成功为 `flag=success`，无效参数返回HTTP400 JSON，服务错误返回HTTP500 JSON。默认每页20，可选5/10/20/50/100；按组织树顺序分页。年份包含当前自然年及会议对应的考核年度，默认当前自然年，10—12月会议归下一考核年。

周期明细包含会议类型、频次、起止、开始考核日、应开/总/按时/补录次数、建表时间缺失次数、状态、原因和扣分。状态为 `PENDING/PASS/DEDUCT`，内部及页面“扣分”栏使用正数，统一收集保存负数加扣分。

Provider编码 `DWSHYK`、板块 `PARTY`、规则版本1。每月仅收集该自然月到期的考核项：月度项归当月，季度项归12/3/6/9月，年度项归9月。例如2026考核年首季归2025-12，年度归2026-09。不得把整个年度累计反复写入各月。

统一模块仍按组织/月保存一份 `ADJUSTMENT`，扣分为负数，达标为0；补录后指定月重算仍保留按时缺次扣分。部门读取 `ATTRIBUTE_02/ATTRIBUTE_03`，复用既有多部门全额成绩、快照冻结、缺部门正常保存、事务和幂等逻辑。现有月度任务自动发现新Provider；手动补算使用现有任务，参数 `moduleCode=DWSHYK`。不新增任务、结果表或结果表专用列。

## 本地验证与部署

本地脚本 `scripts/dwshyk-assessment.ps1` 提供 `build/install/inspect/seed/clean/test/verify`。数据库密码仅从当前进程 `PB_TEST_DB_PASSWORD` 读取。`install` 只补缺失的本地测试表，不改变已有表；本地测试表包含规定的8个基础审计字段。内网使用既有业务表，不执行本地测试建表或夹具脚本。

运行顺序：检查源表 → 必要时本地install → build → test → 重启Tomcat及Redis → seed进行HTTP/浏览器验证 → clean → verify。集成夹具使用 `DWSHYK_IT_` ID前缀及 `DWSHYK_TEST` 创建者/组织域；演示夹具使用 `DWSHYK_DEMO_` 前缀与专用创建者。清理仅触及本模块有明确标记的数据。

2026-10-12已完成以下运行验收：

- 本地源表已存在，MEET_DATE/CREATION_DATE为TIMESTAMP，CREATION_DATE和CREATED_DEPT非空；未执行建表或修改业务表结构。IS_KH字段不存在，查询仍正常，证明本模块不依赖它。
- 新模块真实DM/MyBatis/Spring及纯计算边界测试1614项通过，见 `logs/dwshyk-assessment-test.log`；包含12个月Writer成绩与年度合计一致、补录保留扣分、零分入库、部门快照、事务回滚及专用集成夹具清理。
- 团委回归222项、统一月度回归292项通过，见 `logs/dwshyk-twshyk-regression.log`、`logs/dwshyk-monthly-regression.log`。
- JDK8编译部署完成并重启Tomcat/Redis；新模块Mapper源文件与运行文件一致。JS语法及前端冲突扫描通过，0警告；本地备用DDL的8项审计字段检查通过。
- 已登录会话的真实HTTP验收2126项通过：19个组织逐页读取、逐组织明细、周期公式/状态/归属月份、无效参数HTTP400、未来年度以及原有四模块接口均正常；报告见 `logs/dwshyk-http-report.json`。
- 浏览器桌面1440×900及窄屏390×844验收通过：年份切换、每页5条/翻页、补录明细、未到期状态正常；窄屏页面无整体横向溢出，台账和明细可独立横向滚动，弹窗保持在视口内；控制台无错误。截图在 `output/dwshyk-assessment/`，其中演示截图仅用于验收。
- 本次演示/集成夹具均已清理，DWSHYK_DEMO_及DWSHYK_IT_的组织/会议记录核对为0；WebRoot中的临时HTTP验收页已删除。清理记录见 `logs/dwshyk-clean-verify.log`。

`scripts/dwshyk-http-acceptance.html` 是仅查询的本地验收工具：临时复制到本地模块目录，使用已登录会话点击运行，检查全部分页、逐组织明细、逐周期公式、非法参数HTTP400和原有四模块接口；完成后删除WebRoot临时副本。它不是部署文件。

内网交付范围：本模块Java源码、源码及运行目录Mapper XML、新Provider、JSP与独立静态JS/CSS，11项部署文件详见 `docs/dwshyk-deployment-files.txt`。只读预检见 `db/dwshyk_assessment_inspect.sql`。使用JDK8在内网编译后重启，菜单按入口绑定。构建脚本加入新模块以编译统一Provider依赖；不交付本地凭据、演示数据、测试脚本、日志或class文件。本次本地实施不代表内网已发布。

该11项清单是增量清单，前提是内网已部署当前统一月度模块（包含多部门快照支持）、`PB_ASSESS_MONTH_RESULT`及`PB_ASSESS_RESULT_DEPT`两张表，并配置既有月度收集/指定月补算任务。若内网尚未部署统一模块，应同时按 `docs/monthly-assessment.md` 交付其公共源码、Mapper、表和任务；仅复制党委页面不能完成统一收集。党委新增Provider由现有Spring组件扫描发现，不需为DWSHYK另建任务或结果表。

编译时必须包含清单中的6个Java源码（党委模块5个及Provider1个）。当前Provider调用公共DTO的 `departments/parseDepartments`，最初不支持多部门的旧统一模块不兼容。若内网沿用旧 `scripts/monthly-assessment.ps1` 构建，应同步已加入dwshyk路径的新版脚本，或由内网IDE/现有构建完整编译；构建脚本本身不是运行依赖。

首次部署验收可执行现有 `monthlyAssessmentJob#rebuildMonth`，参数 `moduleCode=DWSHYK`、`year=2026`、`month=9`，`orgIdentity`沿用现有可选参数规则；在平台执行历史确认成功后，查询统一月度页面的2026年9月。模块下拉来自已保存成绩，首次成功收集前不出现“党委三会一课”是既有页面行为。重算同月不会累加；如需2026考核年度完整历史，按2025年10月至2026年9月逐月补算。正常月度任务后续自动处理DWSHYK上个月到期项目。
