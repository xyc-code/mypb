# 主题党日考核

## 使用

入口：`platform/avicit/pb/ztdr/assessment/toManage`。按自然年及党组织名称查询，默认当前年；列表展示十二个月和年度累计，明细按月列出活动与逐项扣分原因。页面源表只读，补齐材料后重新查询即可恢复分数。

沿用团委三会一课的页面风格和平台 jQuery、jqGrid、layer。默认每页 20 条，可选 5/10/20/50/100 条，表格和明细在窄屏独立横向滚动。

## 已确认的规则

- 名称含“党委”“离休”“总支”的党组织排除，其余参加；页面不增加类型、有效标志、审批状态或组织域过滤。
- 自然年 1—12 月，只考核上海服务器日期已结束月份。历史年正常计算，创建当月及以前免考，从次月开始；创建日期取党组织 `CREATION_DATE`。
- 主表 `DYN_ZTDR` 按 `PARTY_ID + NF` 定位。一组织一年一份，重复时报告组织、年份和记录 ID，不任取一份。
- 子表 `DYN_ZZDR_INFO` 的 `FK_CLO_ID` 关联主表 ID；按 `DATA_4` 计划日期归月，且年月必须匹配主表 NF。计划日期为空或年份冲突的记录不移入其他月份。
- `DATA_5` 是计划文本；考核实际日期使用 `DATA_7`，不使用 `DATA_6` 或 `DATA_10`。

| 条件 | 扣分 |
| --- | --- |
| 当月没有符合条件的活动计划（含无年度主表） | 该月 0.2 |
| 实际年月与计划年月不同，且 DATA_12 调整原因为空 | 每条 0.1 |
| DATA_7 早于今天，且 WCQK 不是“已完成” | 每条 0.1 |
| DATA_7 未填 | 每条 0.1 |
| DATA_13 参与党员人数未填 | 每条 0.1 |

空白文本视为未填，人数 `0` 有效。实际日期未填与日期已过未完成互斥；其他问题按活动逐条累加，不设上限、不设基础满分。日期比较精确到天，实际等于今天不扣“未完成”；跨月比较完整年月。BigDecimal 累加，10 项 0.1 分正确得到 1.0。

没有创建日期时不推断免考。本地元数据检查时，全部适用组织均有创建日期；未增加源表保存校验。

## 接口与月度收集

前缀 `platform/avicit/pb/ztdr/assessment/`：GET `toManage`、GET `years`、POST `list(year,partyName,page,rows)`、POST `detail(year,partyId)`。返回沿用 `flag/data/asOfDate`，列表附 `year/page/total/records`；扣分字段为正数，月份状态为 `EXEMPT/PENDING/ASSESSED`。

新 Provider 为 `ZTDR`，板块 `PARTY`，规则版本 `1`。年度页和 Provider 共用计算器，每月只输出目标自然月。统一结果保存 `ADJUSTMENT` 负数扣分；达标、免考保存零分和空原因。补录后通过现有 Quartz 补算 `monthlyAssessmentJob#rebuildMonth`，传 `moduleCode=ZTDR/year/month`，可选 `orgIdentity`。既有定时任务只生成上月，不自动回填历史。

部门读取党组织 `ATTRIBUTE_02/ATTRIBUTE_03`，复用统一模块的多部门快照、不分摊和历史归属保留规则。Provider 按现有组织域全量收集，不使用页面筛选和分页。月度覆盖写入，重复执行不累扣；异常由现有 Writer 事务回滚。页面和 Provider 均不读写旧 `DYN_DJYFKH`，10—12 月正常计算。

## 本地验证与部署

`scripts/ztdr-assessment.ps1` 支持 `inspect/install/build/test/seed/clean/verify`。数据库测试凭据仅由当前进程 `PB_TEST_DB_PASSWORD` 提供，不记录在文件中。测试限定本地 127.0.0.1，夹具使用专用前缀和创建人双重保护。

本地原先没有两张来源表；`db/ztdr_assessment_local_schema.sql` 仅供本地补表，含八个标准审计字段。内网沿用其已有业务表，不执行本地测试 SQL。构建脚本已加入 ztdr 源码与 Mapper；Java 修改后编译到运行目录并重启本地 Tomcat/Redis。

内网部署涉及新模块源码、Mapper、JSP、本地 JS/CSS，以及统一收集 Provider；复用现有统一考核结果表和任务，不增加生产表或专用任务。未执行内网发布。

### 2026-10-09 验证结果

- 新模块 494 项断言通过：计算器边界、真实 DM/MyBatis/Spring、统一 Provider/Writer、重算与事务回滚。
- 统一月度 284 项、团委 213 项回归通过。日志为 `logs/ztdr-monthly-regression.log`、`logs/ztdr-twshyk-regression.log`。
- JDK8 编译、运行 Mapper 部署、本地 Tomcat/Redis 重启完成；真实页面的年份、列表、明细接口正常。
- 1440×900 桌面与 390×844 窄屏验证筛选、分页、原因合计、空状态、历史/未来年份；无浏览器错误或文档横向溢出。JS 语法及三个前端文件冲突检查通过，0 警告。
- 演示截图在 `output/ztdr-assessment/`，包括台账、明细和窄屏。测试组织、主表、活动及专属测试成绩已清理；截图中的“党日演示”记录仅用于验收。
