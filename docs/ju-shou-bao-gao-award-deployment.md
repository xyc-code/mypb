# 举手报告评奖：内网首次安装说明

本说明对应 2026-10-26 安装包，以包内源码及本说明为准。历史开发记录中的“是否通过”、只读页签、固定审批账号和测试会话桥不属于当前交付方案。

## 包的范围

`按模块分开/举手报告评奖/` 内保持 PB 工程相对路径。包含模块 Java、Mapper、JSP、JS/CSS、安装器、两表 DDL、流程导入文件，以及只读流程图需要的公共 `pic.jsp`。公共文件仅增加 `showOpenForm=no` 可选参数；其他调用保留原行为。内网若自行改过该文件，请合并这项改动，勿直接覆盖自己的改动。

不含 class、JAR、数据库转储、环境配置、本地账号/角色、测试数据或测试认证工具。不修改原举手报告流程。没有提交或推送 Git；哈希清单标识本次实际交付文件，不代表某个已提交版本。

## 1. 安装前核对与备份

- 目标为现有 PB Java Web 平台，使用兼容的 JDK 8、现有平台 JAR 和达梦数据库。本包不是独立运行程序。
- 原举手报告已安装：`DYN_JSBG` 包含 `ID/BDBH/BT/XM/GH/SZDW/SFNM/CREATION_DATE/JS_YWBM`；平台流程历史视图正常。受理业务部门直接读取原申报表 `JS_YWBM`，显示和筛选共用该字段，不依赖业务处理子表或 task21 部门。
- 原报告低代码表单编码必须是 `jsbg`，代码按编码查询本环境 ID，无需外网表单 ID。请在目标环境确认至少一份“已完成、非匿名”的原报告可打开。
- 安装器使用平台默认应用 `1`、组织 `ORG_ROOT`、数据源 `dataSource`。若目标环境标识不同，先按目标平台核对安装器中的元数据值再运行；业务规则本身没有新增组织限制。
- 备份即将覆盖的模块文件、公共 `pic.jsp`、平台表单/流程配置。数据库采用本单位既有备份方式；DDL 会自动提交，不能依赖事务回滚撤销建表。

## 2. 复制并编译

停止目标 PB 服务，在 PB 工程根目录复制模块目录中的 `src`、`WebRoot`、`scripts`、`db`、`config`、`docs` 对应内容。保留内网原有数据库、Redis、消息服务等配置。不要将整个“按模块分开”目录作为 Web 应用部署。

使用目标 JDK 8 编译全部模块源码，包含内部类。以下是 Windows PowerShell 示例，在 **PB 工程根目录**执行，`$awardJdk` 改为内网 JDK 8 路径：

```powershell
$awardJdk = 'D:\jdk1.8'
$awardSources = @(Get-ChildItem src/avicit/pb/jushoubaogao/award -Recurse -Filter *.java | ForEach-Object FullName)
& "$awardJdk/bin/javac.exe" -encoding UTF-8 -source 1.8 -target 1.8 -cp 'WebRoot/WEB-INF/classes;WebRoot/WEB-INF/lib/*' -d WebRoot/WEB-INF/classes $awardSources
if ($LASTEXITCODE -ne 0) { throw '评奖源码编译失败，停止部署' }
```

如使用 Eclipse/MyEclipse，执行同等工程编译并检查输出目录。不要只复制 Java 后直接启动。

Mapper 必须同时存在于以下位置，包中已提供两份相同内容：

- `src/avicit/pb/jushoubaogao/award/dao/AwardPermissionMapper.xml`
- `WebRoot/WEB-INF/classes/avicit/pb/jushoubaogao/award/dao/AwardPermissionMapper.xml`

## 3. 创建表、模型与 URI 表单

推荐运行幂等安装器；它创建 `DYN_JSBG_PJ`、`DYN_JSBG_PJ_MX`，注册存储模型和 URI 表单，已有表时仅补缺列/索引/模型字段。不要先后重复执行完整 CREATE TABLE。

在工程根目录执行以下命令，连接地址及账号填写**内网实际值**；输入口令仅用于当前安装进程，不写入包或命令历史：

```powershell
New-Item -ItemType Directory -Force work/award-install | Out-Null
& "$awardJdk/bin/javac.exe" -encoding UTF-8 -d work/award-install scripts/AwardInstall.java
if ($LASTEXITCODE -ne 0) { throw '安装器编译失败' }
$awardSecret = Read-Host '内网数据库口令' -AsSecureString
$awardSecretPtr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($awardSecret)
try {
    $env:PB_TEST_DB_PASSWORD = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($awardSecretPtr)
    & "$awardJdk/bin/java.exe" -cp 'work/award-install;WebRoot/WEB-INF/lib/*' AwardInstall 'jdbc:dm://内网数据库地址:5236' '内网业务库账号'
    if ($LASTEXITCODE -ne 0) { throw '安装失败，请保留输出并检查，不要继续发布' }
} finally {
    Remove-Item Env:PB_TEST_DB_PASSWORD -ErrorAction SilentlyContinue
    [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($awardSecretPtr)
}
```

环境变量名称是安装器现有接口；安装器连接到命令行明确指定的数据库。安装完成核对：

| 项目 | 预期 |
| --- | --- |
| 主/明细表 | DYN_JSBG_PJ / DYN_JSBG_PJ_MX |
| 存储模型 | JSBG_AWARD_MAIN / JSBG_AWARD_ITEMS（已有表沿用原模型 ID） |
| URI 表单编码/ID | JSBG_AWARD |
| 表单类型 | uri |
| 表单地址 | platform/avicit/pb/jushoubaogao/award/form |

两表保留平台规定的八个审计字段。`PASSED` 及旧审批人员列仅兼容历史结构；当前界面不显示“是否通过”，所有所选明细按获奖项处理。

## 4. 流程发布与菜单授权

启动 PB，在平台流程设计器导入 `config/bpm/JSBG_AWARD.jpdlx2`，核对全局/各任务表单为 `JSBG_AWARD`，发布流程 key `jsbgaward`。XML/PNG 是对应定义和图的核对材料，不另行导入重复流程。

流程为：填写/提交 → 科室主任或副部长 → 部长/书记 → 公司领导 → 最后办理人 → 结束。保留技术节点 `taskDraft/taskOffice/taskDeputy/taskMinister/taskLeader/taskReceiver/end1`；身份显示及办结判断依赖这些节点 ID。

默认节点使用平台“所有组织”范围手工选人，没有固定测试账号，也不要求建立外网测试角色。按内网实际业务在流程设计器配置参与者。新版本只影响新发起实例，已有实例继续使用其原版本。

在平台菜单管理中挂载：

```text
名称：举手报告评奖
地址：platform/avicit/pb/jushoubaogao/award/manage
```

通过平台既有菜单/资源授权界面给实际使用人员授权，并核对 `/form`、`/open` 和模块接口可随该菜单正常访问。普通账号有登录权限不代表有菜单访问权限；缺少资源授权会显示“您无权访问该页面”。请按内网现有资源管理方式设置，勿导入本地测试角色或关闭平台鉴权。

## 5. “评奖单与结果”的行数据权限

文件和编译完成、重启后，在平台“行数据权限”的方法管理中选择评奖菜单，登记普通模块方法：

| 配置项 | 值 |
| --- | --- |
| 类型 | 普通模块 |
| 表 | DYN_JSBG_PJ |
| Mapper 名称 | 从平台列表选择 AwardPermissionMapper.xml 对应项，保留生成的完整值 |
| 执行方法 | selectVisibleAwardIds |

Mapper 保留平台选择后生成的值，Linux 环境可能是 `file [/部署目录/WEB-INF/classes/avicit/pb/jushoubaogao/award/dao/AwardPermissionMapper.xml]`，不要填 Java namespace。2026-10-26 最终修复后的 AwardDataPermission 查询本表在平台登记的 Mapper 名称，按文件名识别本模块，再使用登记原值读取当前用户的角色公式；因此兼容文件名、Windows/Linux 路径及部署目录变化。原首次安装包不含此修复。建立规则，再将规则公式分配到需要限制的角色。以下仅是可选示例，不会自动安装：

| 所需范围 | 规则表达式 |
| --- | --- |
| 本人发起 | `#{t}.CREATED_BY = #{loginUserId}` |
| 当前部门发起 | `#{t}.INITIATOR_DEPT_ID = #{loginDeptId}` |

变量由平台加引号，不要再手工加单引号。多角色按平台规则合并。**未匹配到角色授权公式时，平台默认不过滤数据**；要限制的角色必须配置公式。

此方法统一作用于评奖单列表/总数、年度、结果汇总、详情、查看入口、流程记录、导出、历次参评结果。原报告选择范围与参评次数标记不变。发起/保存仍沿用创建者/当前待办校验；读取不自动附加本人或待办例外，请按实际需要为办理人配置查看范围。

## 6. 重启与目标环境验收

完成 Java/Mapper 更新后重启 PB，并按内网现有运维方式刷新相关权限/流程缓存。不要复制外网 Redis 配置。浏览器强制刷新后，用实际业务账号验证：

1. 菜单正常打开；参评报告仅有已完成、非匿名记录；原报告弹窗能打开本环境 `jsbg` 原生只读表单。
2. 新建评奖单，选择报告、设置年度和奖等，保存后重开。固定奖金为一等 3000、二等 2000、三等 1000；特等 3000～50000、优秀 200～500；金额最多两位小数。
3. 分别发起科室主任和副部长两条路径，确认实际参与者能收到并打开待办；办理、退回/拿回及再次提交符合原流程。
4. 最后办理节点之前，模块报告人/工号字段隐藏；最后办理节点和正常办结结果显示。原报告原生表单遵循它自身配置。
5. 办结后核对列表状态、年度汇总、金额、导出文件、只读流程图及流程记录。
6. 使用至少两个配置不同数据公式的实际账号验证列表/详情/导出范围一致，并确认未配置公式账号的范围符合平台默认语义。

本地可验证源码、安装器、真实接口和本地流程；目标数据库版本、原报告表单、组织人员、菜单授权和权限公式必须在内网实际环境验收。具体本地通过项目及未覆盖项见包根目录“验证报告.md”。

## 回退

停止 PB，恢复本次覆盖文件及相应编译产物/Mapper，按平台方式停用本次新流程版本并恢复原菜单/权限配置。已有流程实例不能通过删表回退；保留实例及评奖数据，按备份和平台运维流程处理。首次安装产生的新表/模型/表单，只有确认无业务数据及引用后才由数据库管理员处理，不提供自动删除脚本。
