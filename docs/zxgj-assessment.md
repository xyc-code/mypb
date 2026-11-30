# 铸心共建考核

## 规则

主表为 `DYN_ZHUXINGJ`，子表为 `DYN_ZXGJZB`，通过 `子表.WJ=主表.ID` 关联，不使用 `ZXGJID`。项目年度取 `BDBH` 前四位，页面默认上海时区当前年，并提供已有有效编号年份。每个项目一行，以主表 ID 标识；扣分归申请人党组织 `PARTY_ID`。

| 考核项 | 开始检查日期 | 附件绑定 | 扣分 |
| --- | --- | --- | --- |
| 里程碑 | `SJJD` 所在月份的次月1日 | `SYS_ATTACHMENT.PARENT_REGISTER_ID=子表.ID` | 每条缺附件0.1分，不封顶 |
| 年度总结 | 编号所属年度11月1日 | `SYS_ATTACHMENT.PARENT_REGISTER_ID=主表.ID` | 缺附件0.1分 |

两类附件均按任意附件存在判断。用户确认主表附件全部属于年度总结；不增加附件类型、完成状态、审批或有效标志条件。总扣分为两类之和。无项目不补罚，无子项不补造缺项；跨年项目总结仍只按编号年度考核一次，`SFKN` 和结束日期不改变规则。

`KHSFKF=是` 或 `NDZJKF=是` 的对应项永久保留0.1分，后续补传不会恢复。查询或月度计算时发现已到期且缺附件，写入对应标记；首次计算前已经补齐且没有旧标记，不追溯扣分。重复查询只是保留同一笔扣分，不会在已有总分上继续累加。日期缺失、非法编号等无法判定的数据明确提示来源记录，不能默认为达标；不改变现有填报必填设置。

## 页面与接口

登录本地 PB 后打开 `http://127.0.0.1:8080/pb/platform/avicit/pb/zxgj/assessment/toManage`。菜单可绑定相对地址 `platform/avicit/pb/zxgj/assessment/toManage`。

| 方法及后缀 | 参数 | 返回 |
| --- | --- | --- |
| GET `toManage` | 无 | 考核页面 |
| GET `years` | 无 | `flag/data/defaultYear/asOfDate` |
| POST `list` | `year/partyName/page/rows` | `flag/data/page/total/records/asOfDate` |
| POST `detail` | `year/projectId` | `flag/data/asOfDate`，单项目及逐项明细 |

接口前缀为 `platform/avicit/pb/zxgj/assessment/`。列表和明细会认定并保存扣分，因此使用 POST；不接受客户端指定考核当前日期。列表默认20条，支持5/10/20/50/100，年度或名称查询回第一页。列表为项目而非党组织分页，同组织多项目不会共用行ID。

页面沿用团委“三会一课”正式样式：筛选标题栏、两类规则卡片、红色扣分、分页台账、layer明细。明细显示计划日期、开始检查日期、附件、扣分标记、归属月份、状态及原因。日期只显示年月日。内部扣分使用正数 BigDecimal，页面显示负分，0分显示0。

资源为 `WebRoot/avicit/pb/zxgj/ZxgjAssessmentManage.jsp` 和 `WebRoot/static/pb-modern/zxgj/`，CSS限定 `.pb-zxgj-page`。复用已有 jQuery/jqGrid/layer，无新框架、CDN或全局样式升级。沿用平台登录，不新增角色、组织范围、审批、导出或填报改造。

## 统一月度收集

Provider 为 `ZxgjMonthlyAssessmentProvider`，模块 `ZXGJ`、板块 `PARTY`、结果类型 `ADJUSTMENT`、规则版本 `1`。复用公共接口、Writer、结果表、部门快照和现有Quartz任务。

- 每项只在开始检查的月份扣一次：10月计划归11月；年度总结归编号年度11月。12月计划归次年1月，月度计算不按目标年的BDBH限制项目。
- 同组织多项目合并一条成绩，负分及原因逐项保存。原因包含项目编号、名称和来源ID。所有仍存在、具有共建主表的申请人党组织参与；跨所有项目年度，无当月扣分保存0；未填报项目的组织不产生本模块成绩。
- 党组织部门来自 `ATTRIBUTE_02`（ID）、`ATTRIBUTE_03`（名称），沿用完整分值、多部门及历史快照规则，未关联部门也保存成绩。
- 月度只计算目标月份的项目项，不顺便锁扣其他月份。主子扣分标记与成绩、原因及部门关系同事务提交，失败整批回滚。
- 统一任务只收集已结束月份，11月成绩在12月1日收集。页面提前认定的同一笔扣分仍只归11月。
- 补算使用 `monthlyAssessmentJob#rebuildMonth`，参数 `moduleCode=ZXGJ`、`year`、`month`，可选 `orgIdentity`；按运行时现状计算。日期跨月变更需重算旧、新月份，不自动回填历史。无法重算的历史组织结果沿用公共Writer保留并记录日志的行为。

## 本地验证和交付

`db/zxgj_assessment_local_schema.sql` 仅供本地缺表时使用，两张表按截图保留业务字段并包含8个规范审计字段。复用现有 `SYS_ATTACHMENT`，不改附件表。内网已有业务表不重建、不执行测试SQL。

本地脚本 `scripts/zxgj-assessment.ps1` 支持 `build/install/test/seed/clean/verify`。数据库固定本机 DJ，凭据仅从进程环境 `PB_TEST_DB_PASSWORD` 读取。集成测试使用 `ZXGJ_TEST` 组织域和专用ID；浏览器示例使用 `ZXGJ_DEMO_` 前缀，清理同时核对创建者，不触碰业务数据。

统一和一特色构建脚本纳入ZXGJ源码及Mapper，使新增Provider在干净编译时可解析依赖。后端编译部署至 `WebRoot/WEB-INF/classes` 后重启Tomcat及Redis，再验证接口和浏览器。

交付文件为ZXGJ后端源码/Mapper、Provider、JSP及本地JS/CSS，内网按既有方式用JDK8编译部署并重启。统一月度框架若尚未部署，沿用其原有安装步骤；本模块不增加生产表或任务。当前任务只本地实施，后续打包使用 `pb-intranet-packager`。

### 2026-10-09 验证记录

| 检查 | 结果 |
| --- | --- |
| ZXGJ真实DM/MyBatis/Spring集成测试 | 141项通过，包含主子表标记和成绩同事务回滚；执行输出在本次测试子任务记录，未另存原始日志 |
| 团委考核回归 | 213项通过，`logs/zxgj-twshyk-regression.log` |
| 统一月度回归 | 284项通过，`logs/zxgj-monthly-regression.log` |
| 一支部一特色回归 | 150项通过，`logs/zxgj-yzbyts-regression.log` |
| 前端检查 | JavaScript语法通过，3个文件冲突扫描0警告 |
| 表字段检查 | 本地兼容表8个规范审计字段检查通过 |
| 编译与运行 | JDK8编译、Mapper部署、Tomcat/Redis重启及登录页HTTP 200通过 |
| 浏览器 | 8项已完成场景，报告 `logs/zxgj-assessment-browser-report.json`；模块验收期间无新增浏览器错误 |

真实浏览器通过登录后的页面加载、years和POST list/detail交互，显示7个项目、同组织两个项目各占一行；每页5条时分页5+2，名称筛选回到第一页。锁扣明细在有附件时仍保留两项各0.1，未来节点归次年1月且待考核；材料齐全的已到期节点为已满足。1440×900桌面和390×844窄屏已检查，窄屏文档宽380px（预留滚动条），表格独立横向滚动，弹窗正常。

最后额外补查浏览器空筛选时，本地服务被再次重启导致登录失效，该补查未完成；数据库/Service空筛选已通过。不将此项记作浏览器成功。截图 `output/zxgj-assessment/desktop.jpg`、`locked-detail.jpg`、`mobile.jpg`、`mobile-detail.jpg` 为临时示例验收画面。

测试专用组织域数据已清理。浏览器示例在验收后一度清空，用户反馈页面无数据后，于2026-10-09重新执行本地seed，核对为6个演示组织、7个项目、6条里程碑；当前保留供用户查看，党组织名称含“铸心演示”。选择2026年度、清空名称筛选即可查看。本地尚未导入内网实际业务数据，本次未打包或发布内网。
