# 考核模块内网部署前检查（2026-10-09）

## 当前结论

已完成统一月度考核和四个接入模块的源码、数据库、事务、部署依赖、真实 HTTP 及页面检查，并修复本轮确认的问题。**本地检查已通过：中文部门 GET 筛选故障已在用户确认后修复，月度 360 项和四业务 757 项 HTTP 复验全部通过。内网数据库/JDK/表结构尚未实测，本报告不等于内网验收完成。**

本报告是部署前检查结果与依赖清单，没有生成发布包、提交推送 Git、修改内网或更新部署基线。

## 检查范围

| 模块 | 代码目录 | 页面入口（加实际应用上下文） |
|---|---|---|
| 统一月度考核 | `src/avicit/pb/assessment` | `platform/avicit/pb/assessment/toManage` |
| 团委三会一课 | `src/avicit/pb/twshyk` | `platform/avicit/pb/twshyk/assessment/toManage` |
| 主题党日 | `src/avicit/pb/ztdr` | `platform/avicit/pb/ztdr/assessment/toManage` |
| 一支部一特色 | `src/avicit/pb/yzbyts` | `platform/avicit/pb/yzbyts/assessment/toManage` |
| 铸心共建 | `src/avicit/pb/zxgj` | `platform/avicit/pb/zxgj/assessment/toManage` |

仓库另有原有积极分子绩效、党员季度积分、人力绩效等个人/季度业务；本轮盘点了入口，未修改，也未将它们当作上述四个 Provider 接入、回归或部署。

## 已修复

1. **Oracle 可空组织名称绑定**：月度 Mapper 的 insert/update 为 `assessmentOrgName` 明确 `jdbcType=VARCHAR`，避免 MyBatis 对 null 使用 `OTHER`。没有增加组织名称必填条件。新增实际 MyBatis 参数处理回归，验证 insert/update 的三个可空文本值均按 VARCHAR 绑定；没有声称在真实 Oracle 实例完成执行。
2. **团委接口错误返回**：缺失、非法、整数溢出的年份/分页参数，以及缺失组织 ID，现在统一返回 HTTP 400 JSON。修改前实际为 HTTP 400 HTML，并非服务端 500。增加 9 项控制器回归。
3. **一特色明细刷新**：打开明细重新计算后同步更新列表行，避免补齐缺项或跨截止时间后显示旧分值；更新资源版本。
4. **独立编译依赖**：一特色构建脚本补入主题党日源码和 Mapper，防止编译统一目录内全部 Provider 时依赖旧 class。
5. **验收脚本和交付说明**：月度 HTTP 检查支持四模块、动态规则版本、全分页和部门筛选；去掉固定假设“2020 年 1 月必定没有数据”。修正团委文档中旧的“必须交付 class”说法，保持源码交付、内网编译。
6. **中文 GET 参数编码**：用户明确确认后，给本地实际启用的 HTTP 8080 Connector 增加 `URIEncoding="UTF-8"`，备份原配置并重启 Tomcat/Redis。两个中文部门筛选由错误的 0 条恢复为 28 条、2 条；未改 Controller 解码或平台过滤器。

## 验证证据

| 检查 | 结果 |
|---|---|
| 干净编译 | 31 个 Java 源码用 JDK 8、只引用既有 lib 编译成功，未引用旧 `WEB-INF/classes` |
| 月度实库/MyBatis/Spring | 292 项通过，含 CLOB、多部门、覆盖清零、唯一键冲突、真实事务回滚与并发 |
| 团委实库/规则/控制器 | 222 项通过 |
| 一特色实库/规则/事务 | 150 项通过 |
| 铸心共建实库/规则/事务 | 141 项通过 |
| 主题党日实库/规则/事务 | 494 项通过 |
| 五部分合计 | **1,299 项断言通过** |
| 四业务模块真实 HTTP | **757 项通过，0 失败**；56 条列表记录逐条校验明细与分数/原因合计 |
| 业务页面请求 | 团委 list/detail 为 GET；其他三项为 POST；页面、years 为 GET，实际引用资源均正常 |
| 浏览器 | 五个页面均可加载、打开明细，检查期间控制台未见 error；月度显示当前域 55 条 |
| 月度中文部门筛选 | **修复后通过**：两个条件分别返回完整28/2条，记录ID、分值、原因和整组部门快照一致；浏览器复验通过 |
| 编码修复后真实 HTTP | 月度360项＋四业务757项，共 **1,117 项通过**，保留原失败证据和前后报告 |
| 新表审计字段 | 两张表各 8 项类型/顺序检查通过 |
| 只读预检 SQL | 本地 DM 执行 30 条 SELECT 通过；源数据异常查询当前均无记录 |
| Mapper 部署 | 5 份源码与运行目录 Mapper SHA 一致 |
| 本地重启 | 已部署源码与 Mapper，并重启 Tomcat/Redis；Java 1.8.0_332、Tomcat 7.0.109、DM8、Asia/Shanghai |
| 重启后真实 Quartz | 2026-10-09 16:05:48 收集 2026-09，历史 `2c948a85a11fa4de01a11fb268c30cea` 为 S；当前域收集前后均 55 条，月度 R、补算 S，任务参数未调整 |

日志目录：`logs/assessment-predeploy-20261009/`。核心文件包括 `*-test.log`、`business-http.json`、`sql-preflight.log`、`quartz-execution.json`、`monthly-http-after-uriencoding.json`、`business-http-after-uriencoding.json`、`department-encoding-after.json`。

月度验收脚本保留原部门断言，修复编码后完整运行通过，没有替换失败条件或跳过校验。容器配置修复未改 Java/Mapper/数据库，因此未重复已经通过的1,299项实库回归；本次针对请求编码重跑全部业务与月度 HTTP，并完成两个部门的浏览器复验。

## 中文 GET 故障与修复证据

- 修复前：两个中文测试部门 ID 分别关联28/2条，但正常 UTF-8 GET 和页面筛选均返回0。原证据保留在 `logs/monthly-assessment-department-encoding-probe.json`、`output/assessment-predeploy-20261009/department-filter-failure.png`。
- 已确认原因：本地 Tomcat 7 实际 HTTP 8080 Connector 缺少 UTF-8 URI 编码；应用已有 `CharacterEncodingFilter=UTF-8` 未解决查询串编码。
- 用户2026-10-09明确同意后，仅在 `D:/Tomcat/apache-tomcat-7.0.109/conf/server.xml` 实际启用的8080 Connector上增加 `URIEncoding="UTF-8"`，字面比较确认没有其他改动。没有修改注释示例、其他Connector或平台过滤器。
- 原文件备份：`D:/Tomcat/apache-tomcat-7.0.109/conf/server.xml.assessment-uri-20261009-161446.bak`；原/新文件SHA及变更范围记录于 `logs/assessment-predeploy-20261009/tomcat-uri-encoding-change.json`。
- 16:15重启本地Tomcat和Redis后，登录HTTP200；原两部门GET分别返回28/2条，全部记录ID、分数、原因和完整部门归属匹配。月度360项和业务757项HTTP复验均通过。
- 浏览器分别查询两个部门成功，控制台无error，重置恢复55条。截图：`output/assessment-predeploy-20261009/department-filter-28-fixed.png`、`department-filter-2-fixed.png`。
- 内网只核对实际处理PB请求的Connector是否按UTF-8解码URI参数；若已正确配置无需再改，不用本地server.xml覆盖内网配置。
- 本地党组织部门字段含演示文本；内网需核对 `PARTY_ORGANIZATION.ATTRIBUTE_02/ATTRIBUTE_03` 是否分别为真实部门 ID/名称，以及平衡记分卡能否使用同一部门 ID。这不是要求改业务规则或增设权限。

## 内网部署依赖

[完整核对清单](assessment-deployment-files-20261009.txt) 共 59 项：31 Java、5 份源码 Mapper＋5 份运行目录 Mapper、15 个前端文件、2 份按部署现状选用的 DDL、1 份只读预检 SQL。

清单由 Git 已跟踪及未跟踪文件生成并核对文件存在性，表示这五部分的完整依赖。**它不是基于已部署基线生成的增量补丁清单**；首次/后续发布和内网基线尚未确认，正式打包时仍需按实际基线裁剪。

- 统一目录中的四个 Provider 直接依赖四业务模块 DAO/Service/DTO/Calculator。当前源码不能只复制 `assessment` 目录；应一起编译其依赖，避免 Spring 启动时报类或 Bean 缺失。
- 本地共产生 67 个 class（含内部类），仅作编译核对。交付按既有规范不打包 class，内网用 JDK 8 编译源码并复制 Mapper 到运行目录，再重启 Tomcat。
- 团委 JS/CSS 位于 `WebRoot/avicit/pb/twshyk/`；其他四部分位于 `WebRoot/static/pb-modern/<模块>/`。不覆盖平台公共静态资源或本地环境配置。
- 新增正式表仅 `PB_ASSESS_MONTH_RESULT`、`PB_ASSESS_RESULT_DEPT`。首次安装顺序为 `monthly_assessment_schema.sql` → `monthly_assessment_department_schema.sql`；已有表不重复建表。
- 如内网曾部署旧单部门结果，必须迁移已保存部门快照；迁移逻辑参考 `scripts/MonthlyAssessmentDepartmentMigration.java#migrate`。该类 main 固定指向本地，不能当成内网连接脚本直接执行。全新安装且没有旧结果无需迁移旧数据。
- `*_local_schema.sql`、测试数据、fixture/seed/clean 脚本、日志、数据库转储、凭据及环境配置不属于内网业务部署文件。
- 平台已有 Spring/MyBatis/Jackson/Quartz 依赖本地可用；没有新增外部框架或下载依赖。内网版本若与本地不同仍需编译与启动实测。

## 内网只读检查及运行验收

先用实际 PB 业务库账号执行 [assessment_intranet_preflight.sql](../db/assessment_intranet_preflight.sql)；其中结果表检查在安装后运行。此文件只有 SELECT，不创建、更新或删除数据。

1. 核对既有业务表/列可查询，特别是 `DYN_ZZDR_INFO.FK_CLO_ID`、`DYN_YZBYTS_LCB.FK_COL_ID`、`DYN_ZXGJZB.WJ`，不要混用名称近似的历史总表。
2. `HYRQ/JHWCSJ/SJJD/DATA_4/DATA_7/CREATION_DATE` 按 Mapper 预期使用 DATE/TIMESTAMP；缺列或类型差异先与真实表定义核对，不执行本地补表 SQL 覆盖内网定义。
3. 一特色沿用内网已有 `DYN_YZBYTSKHRQ` 的有效且一致开始月日，不能复制本地 3 月 1 日测试配置。重复年度主表、无效年度、缺失里程碑日期按查询结果核对；源表诊断覆盖全表，要结合考核范围判断。
4. 只读预检不验证 UPDATE/INSERT 权限。应沿用当前 PB 应用账号既有写能力，验证月度两表保存，以及一特色 `KHSFKF`、共建 `KHSFKF/NDZJKF` 的事务写入；没有新增角色或部门授权。
5. `USER_TAB_COLUMNS` 等元数据针对当前 schema。若内网用跨 schema 同义词，不能仅因元数据无行断定表不存在，需按真实 owner 核对；前面的实际 SELECT 仍可验证读访问。
6. 配置或复用原 Quartz 平台两任务：月度 `monthlyAssessmentJob#collectPreviousMonth`、`0 0 2 1 * ?`、无固定年月参数；补算 `monthlyAssessmentJob#rebuildMonth` 保持暂停，参数 `moduleCode/year/month`，可选 `orgIdentity`。不要直接写任务表绕过 Quartz。
7. 核对 JVM 与触发器实际时区为上海时间、HTTP入口能正确解析UTF-8查询串。用一个已结束月份通过平台执行一次，历史应显示 S，再检查四模块结果、扣分原因、多部门完整分值、重复执行不增行及部门筛选。无数据不等于零分。
8. 正式环境入口绑定按平台既有菜单机制处理；本轮不增设角色、业务权限或自定义 Token。平衡记分卡实际登录方式与部门编码仍属内网联调，未宣称完成。

## 本轮没有覆盖的环境事实

尚未获得内网数据库产品/版本、JDK 版本、实际表定义、已部署基线及容器请求编码配置。本地 DM 回归不能替代真实 Oracle/内网数据验收，因此本报告不作“复制后绝不报错”的保证。
