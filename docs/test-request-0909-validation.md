# 测试事项申请：交付与验证

验证日期：2026-09-09。本模块由 PB 浏览器设计器创建；经授权，修复了本模块数据库元数据与生成页面布局。未修改公共 Java 服务或其他业务模块。

## 入口与配置

- 列表：http://127.0.0.1:8080/pb/avicit/eformmodule/view/TEST_REQUEST_VIEW_0909/V1/bootstrap/view.jsp
- 前台菜单：其他工作 → 测试事项申请列表（2026-09-09 已实际点击验证，列表数据与操作按钮正常显示）。
- 申请表：TEST_REQUEST_FORM_0909（流程表单）。
- 维护表：TEST_REQUEST_EDIT_0909（普通新增、编辑）。
- 视图：TEST_REQUEST_VIEW_0909。
- 存储表：DYN_TEST_REQUEST_0909。
- 流程：测试事项申请审批0909，提交申请 → 管理员审批 → 结束；测试审批人使用拟稿人关系，当前登录管理员可完成闭环。
- 业务字段：申请标题、申请日期、事项说明、备注。前三项必填；标题与日期并排，说明与备注各占一行。
- 必需审计字段已包含：ID、CREATED_BY、CREATION_DATE、LAST_UPDATED_BY、LAST_UPDATE_DATE、LAST_UPDATE_IP、VERSION、ORG_IDENTITY；模型字段名、标签和长度已对齐。另保留平台生成的 CREATED_DEPT。

“添加”保存普通记录；“发起流程”填写新的流程申请。它们是两个明确入口。

## 验证结果

| 检查 | 结果与证据 |
| --- | --- |
| 必填校验 | 空表单不能提交，必填提示生效 |
| 新增 | regression0909 保存后列表出现新记录 |
| 查询 | 按 regression0909 标题查询只返回该记录 |
| 编辑 | 标题、日期、说明完整回填，保存备注 updated 后列表与数据库一致，VERSION 从 0 变为 1 |
| 删除 | 删除确认后目标查询为空，数据库仅保留已审批示例 |
| 发起和审批 | 浏览器完成发起、提交到审批人、审批提交；历史实例 STATE_=ended，END_=2026-09-09 09:46:02.988，ENDACTIVITY_=end1 |
| 元数据 | 13 个唯一字段，无重复名称；两个表单各有 8 条字段/标签绑定明细 |
| 布局 | 已纠正负数宽度与跨列配置，两个设计布局及 7 个生成 JSP 同步修正 |

保留示例 test0909，业务 ID 为 2c9f4952a07ebf8901a083d262f10da5。回归临时记录已删除。

## 修复与备份

编辑空白根因是复制后的维护表缺少 EFORM_TAB_COLUMNS_DETAIL 明细，数据库查询虽返回数据，字段转换却过滤掉了业务字段。补齐明细并仅失效该维护表的字段缓存后回填恢复。清理的 8 条重复记录仅位于 DB_TABLE_COL，未删除物理数据列。

数据库备份表：BK_TR0909_COL、BK_TR0909_DETAIL、BK_TR0909_FORM、BK_TR0909_INFO、BK_TR0909_DATA。生成页面原始文件位于 temp/test-request-0909-backup。SQL 与修复脚本保留于 db/test_request_0909_*、scripts/TestRequestRepair.java、scripts/TestRequestLayoutRepair.java，运行凭据通过环境变量读取。

以上结论覆盖已执行的单用户基本操作及单级审批路径，不代表所有并发、权限组合和异常输入均已穷尽验证。审批页沿用平台默认只读字段；表单修改从维护入口进行。
