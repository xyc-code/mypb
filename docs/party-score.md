# 基层党组织加减分部署与验收

## 入口与权限

| 用途 | 地址 |
| --- | --- |
| 归口单位加减分视图 | `platform/avicit/pb/partyscore/manage` |
| 基层党组织加分视图 | `platform/avicit/pb/partyscore/selfManage` |
| 党组织加减分年度汇总 | `platform/avicit/pb/partyscore/summaryManage` |
| 指标维护 | `platform/avicit/pb/partyscore/indicators` |
| BPM 表单 URL | `platform/avicit/pb/partyscore/form` |
| BPM 表单实际视图地址 `BPM_FORMS.ATTRIBUTE_01` | `/avicit/pb/partyscore/PartyScoreForm.jsp` |
| 归口行权限方法 | `selectVisibleScoreItemIds` |
| 基层行权限方法 | `selectVisibleSelfScoreItemIds` |
| 年度汇总行权限方法 | `selectVisibleAnnualScoreItemIds` |

在 PB 行数据权限登记中，选择业务表 `DYN_PARTY_SCORE_ITEM` 和 Mapper `PartyScorePermissionMapper.xml`。归口和基层方法分别绑定两个申报视图，按角色配置组织或人员公式。年度汇总单独绑定年度汇总菜单，汇总、加减分明细弹窗和汇总导出都使用该方法，只统计授权范围内已同意办结的两类来源明细。未匹配公式时返回空数据。属于本人实际 BPM 待办的明细可从原生待办办理。指标维护沿用「平台管理员」角色。

在 PB 菜单树的「党组织建设」下挂载年度汇总，视图地址为 `avicit/pb/partyscore/PartyScoreSummary.jsp`。在现有「基层党组织加分」下挂载「指标维护」，视图地址为 `avicit/pb/partyscore/PartyScoreIndicators.jsp`。本地已登记菜单与年度汇总行权限方法，内网菜单和公式通过平台手工配置。

## 本地和内网安装

1. 把模块的 Java、Mapper、JSP、JS、两套 BPM XML 与 PNG、建表文件、规则 TSV 和安装器同步到目标 PB 工作树，使用 JDK 8 编译。视图继续使用 PB 本地 jQuery、jqGrid、表单及 BPM 资产，页面局部样式使用 `.pb-party-score`。
2. 在项目目录运行安装器。内网运行时附加 `--intranet`，让安装器读取运行环境的 JDBC 配置。安装器登记流程表单和模型，初始化规则，并尝试以现有平台单位名称解析归口权限。
3. 核对安装器报告的未匹配单位。从「指标维护」为这些计分依据选定实际归口单位。安全、保密、保卫和质量各对应全部 9 个减分项。安装器对已有规则保留归口维护结果。
4. 重启后在 PB 流程设计器打开 `partyscoreself`、`partyscoreoffice`。为归口流程的初次确认节点和两条流程的最终确认节点配置实际参与者，书记节点按目标党组织的任职关系派送。核对表单 URL 和实际 JSP 视图地址，逐节点重新解析表单并发布新版本。
5. 用发起人、两个基层党组织书记、平台配置的确认人和一级管理员验证两条流程。核对跨组织待办只打开对应明细，以及无公式为空、重复申报整单拒绝、不同意办结、批量办理、拟稿删除和 Excel。

```powershell
$scoreCp = 'WebRoot/WEB-INF/classes;WebRoot/WEB-INF/lib/*;D:/Tomcat/apache-tomcat-7.0.109/lib/servlet-api.jar'
$scoreSources = Get-ChildItem src/avicit/pb/partyscore -Recurse -Filter *.java | Select-Object -ExpandProperty FullName
javac -encoding UTF-8 -cp $scoreCp -d WebRoot/WEB-INF/classes $scoreSources
if ($LASTEXITCODE -ne 0) { throw '模块编译失败' }
$scoreMapper = 'WebRoot/WEB-INF/classes/avicit/pb/partyscore/dao'
New-Item -ItemType Directory -Force $scoreMapper,temp/party-score-install | Out-Null
Copy-Item src/avicit/pb/partyscore/dao/PartyScorePermissionMapper.xml $scoreMapper
javac -encoding UTF-8 -cp $scoreCp -d temp/party-score-install scripts/PartyScoreInstall.java
if ($LASTEXITCODE -ne 0) { throw '安装器编译失败' }
java -Dfile.encoding=UTF-8 -cp "temp/party-score-install;$scoreCp" PartyScoreInstall
```

## 表单拆分与升级

| 用途 | 拟稿入口 | BPM 表单编码 | BPM 表单 URL |
| --- | --- | --- | --- |
| 归口单位加减分 | platform/avicit/pb/partyscore/officeEdit | PARTYSCOREOFFICE | platform/avicit/pb/partyscore/officeForm |
| 基层党组织加分 | platform/avicit/pb/partyscore/selfEdit | PARTYSCORESELF | platform/avicit/pb/partyscore/selfForm |

归口加减分的实际表单视图地址为 /avicit/pb/partyscore/PartyScoreForm.jsp，基层加分为 /avicit/pb/partyscore/PartyScoreSelfForm.jsp。旧实例通过 PARTYSCORE 原入口查看。

指标的「发起权限」可选归口单位、基层党组织、归口单位/基层党组织。归口单位按配置的单位授权查询，基层无需选单位。基层加分申报可按「经验交流」「获得荣誉」筛选指标，明细按申报人所属党组织保存。基层加分类别独立于现有计分分类，计分上限仍使用原分类。安装器只迁移尚未设置发起权限的指标，旧基层加分指标按归口授权记录映射为基层专用或两者均可发起。

两张表单使用可换行的积分说明字段。考核年度按北京时间自然年起至 2035 年升序选择。两个入口共用「党组织 + 考核年度 + 加分指标」的查重规则。选择时提示重复的指标名称，提交时由数据库唯一键防止并发重复。不同意办结会释放该指标的申报名额。

归口流程升级时先运行安装器，为主表添加 `PROCESS_ID`，再在 PB 中发布 `config/bpm/PARTYSCOREOFFICE.xml` 对应的模型。拟稿人在原生待办提交时选人发送至党建室。初次确认后，PB 按目标党组织循环，每个组织生成一个书记待办，同一组织的多条明细由同一待办办理。合并节点等所有书记确认后进入一个党建室主确认待办。运行中的旧单继续按原发布版本办理。

两套模型在「流程建模 → 党建工作」。归口和基层的新流程模型各有一个「办结」出口。党建室在明细「是否同意」列填写加分审批结果。办结后，年度汇总按行数据权限汇入两个来源已同意的加分。已有流程实例按原发布版本办理。12 月新单默认次年，仍可在当年至 2035 年之间选择。

基层自报的「发起流程」打开 PB 拟稿待办。拟稿人点击「提交」打开平台选人弹窗，从配置的本支部书记候选人中选择后发送。安装器更新设计模型的书记选人开关，发布前核对党建室最终确认的参与者配置。验收先核对拟稿时的待办状态，再验证提交选人后才产生书记待办。
