# 党小组长调整内网首次部署

## 安装

1. 在内网 PB 项目根目录保留现有环境配置和共用选人文件的备份。将 `按模块分开/党小组长调整/` 的内容按原目录复制到项目根目录。共用选人文件是 `CommonActor.js` 和 `ProcessSelectUsers.jsp`，存在内网定制时按同一份 Git 提交合并改动。
2. 在 PB 项目根目录用 JDK 8 编译业务源码和安装器。命令中的 `javac` 和 `java` 使用内网 JDK 8。

   ```powershell
   $pbGroupClasspath = 'WebRoot/WEB-INF/classes;WebRoot/WEB-INF/lib/*'
   $pbGroupSources = (Get-ChildItem src/avicit/pb/partygroupadjust -Filter '*.java').FullName
   javac -encoding UTF-8 -cp $pbGroupClasspath -d WebRoot/WEB-INF/classes $pbGroupSources
   if ($LASTEXITCODE -ne 0) { throw '党小组长调整编译失败' }
   $pbGroupInstallClasses = Join-Path ([IO.Path]::GetTempPath()) ('dxzztz-install-' + [guid]::NewGuid())
   New-Item -ItemType Directory -Path $pbGroupInstallClasses | Out-Null
   javac -encoding UTF-8 -cp $pbGroupClasspath -d $pbGroupInstallClasses scripts/GroupAdjustInstall.java
   if ($LASTEXITCODE -ne 0) { throw '党小组长调整安装器编译失败' }
   java -cp "$pbGroupInstallClasses;$pbGroupClasspath" GroupAdjustInstall --intranet
   if ($LASTEXITCODE -ne 0) { throw '党小组长调整数据库注册失败' }
   ```

3. 安装器读取内网项目现有的 `WebRoot/WEB-INF/classes/jdbc.properties`。它执行 `db/party_group_adjust.sql`，注册流程表单和待发布模型、挂载「党建工作」流程目录，并登记菜单、一般用户授权和行数据权限方法。再执行安装器时会沿用已有模型和授权配置。
4. 重启 PB。管理员进入「流程建模」，发布 `dxzztz`（党小组长调整）。核对党支部书记、党建室干事两节点默认为「所有组织」手动选人，可在流程建模调整候选人。菜单路径为「组织工作 → 党员管理 → 党小组长调整」，入口是 `platform/avicit/pb/partygroupadjust/manage`。
5. 内网如需预置实际数据范围，在 PB 行数据权限中为 `DYN_PARTY_GROUP_ADJUST` 的 `selectVisibleAdjustmentIds` 配置公式和内网角色。列表、详情和导出采用该公式，未命中公式时沿用基础查询。

## 内网验收

- 一般用户重新登录，核对菜单和列表。用拟稿账号保存一张测试申请，验证 `PARTY_ID`、支委会搜索分页、子表回显、模板导入导出及拟稿删除。
- 提交到两级审批账号，分别从待办打开表单。中途核对组织数据，正常办结后核对组长任职回写。审批中及已办结记录的业务删除应被拒绝。
- 使用有流程监控权限的账号，在「流程监控 → 运行实例 → 党建工作 → 党小组长调整」找到仍在运行的测试实例。

交付采用 Java 源码和运行目录 Mapper XML。内网 JDBC 配置、数据库数据、`.class` 文件和测试夹具由目标环境分别管理。
