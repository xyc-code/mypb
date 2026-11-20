# Module Memory: 一支部一特色考核

## 2026-11-17 仅已申报党支部参与考核（最新规则）

- 用户明确要求修改代码：只考核申报了的党支部，未申报不考核；以前计算结果不用管，不执行历史业务成绩清理或重算。本条替代早期“未填报也考核”的规则。
- 申报认定为 `DYN_D_YZBYTS` 存在对应 `PARTY_ID` 与 `TRIM(NF)` 记录，不增加审批、角色、组织或配置条件。保留原组织排除和页面行数据权限。
- 年度列表、总数及详情按所选年度申报记录筛选；月度组织域发现/组织名单仅取有申报记录者，只计算实际申报且不晚于目标月所在年的业务年度，保留往年项目跨年到期，不再补入未申报的当前年度。
- 计算器无申报不计算，不再生成年度提交扣分项；已申报的缺里程碑、到期检查及永久扣分规则不变。DTO原字段保留兼容，`submissionDeduction`为零；页面移除“未填报扣分”列，说明与JS版本更新为20261117a。
- 涉及DAO/Mapper、Service、Calculator、考核JSP/JS及文档和测试；不改表结构、历史成绩或统一Writer。
- 验证：先在旧代码复现未申报组织域仍被月度发现；修改后185项真实DM/Spring/MyBatis回归通过，覆盖名单/总数/详情/权限交集、无申报/仅往年/仅未来申报、跨年里程碑、原扣分及事务回滚。测试数据均使用既有专用域，执行后清理；测试夹具补全当前Writer已要求的部门映射，不改变业务部门规则。日志 `logs/yzbyts-submitted-{before,after,regression}.log`。
- 三个Java源已用JDK8编译到运行classes，Mapper源码/运行文件SHA256一致；Tomcat/Redis已重启，登录页和新版静态JS均HTTP200，运行JS已无“未填报扣分”列。JS语法和指定变更文件检查通过；本轮未做登录后浏览器交互，未打内网包。

## 2026-11-13 纪委不参与考核

- 用户明确要求一支部一特色、铸心共建、主题党日不考核纪委，并要求本地实施。沿用名称筛选，排除名称包含“纪委”或“纪律检查委员会”的组织，不新增类型、权限或配置条件。
- `YzbytsAssessmentMapper.xml` 的 `eligibleOrganization` 同时覆盖实时列表/总数、详情、组织域发现和月度收集；运行 Mapper 已同步。填报及总结不改，历史月度结果未清理，重算也不会自动删除旧结果。
- 新增 `YzbytsAssessmentTest commission` 专项，真实 DM/Spring/MyBatis 15 项检查通过，覆盖简称/全称、普通支部对照、列表/详情/月度及无新扣分标记。旧代码已复现纪委被计入列表。
- 全量回归在既有月度写入断言失败：测试组织无完整部门映射，被当前 Writer 跳过；本次不改既有部门规则或旧断言。日志 `logs/yzbyts-commission-{before,after,targeted}.log`。
- 本次仅改 Mapper，无业务 Java 编译需求；测试源码已用 JDK8 编译。三个运行 Mapper 与源码 SHA256 一致，Tomcat/Redis 已重启，登录页 HTTP200；未进行登录后浏览器验收，未打内网包。

## Identity

- Module name: 一支部一特色考核
- Status: local-verified
- Last updated: 2026-10-09
- 用户已同意建立模块记忆并接入统一月度考核收集。详细规则见 `docs/yzbyts-assessment.md`。

## Business

- 沿用现有名称排除规则，仅对应年度有申报主表的支部参与；未申报不考核，不增加类型、有效标志、根节点、审批状态等业务限制。
- 年度来自 NF，默认上海当前自然年，支持已有历史年；当前年无填报也可考核。
- 开始日取 DYN_YZBYTSKHRQ.KH_MONTH/KH_DAY；当天起，已申报但缺里程碑补足3条每条0.1；实际超过3条全部考核；无主表不参与。
- 已有里程碑计划完成时间加24小时后缺佐证或非已完成扣0.1，同条不重复；KHSFKF=是永久保留。缺项补齐可恢复。
- 查询/月度收集运行时认定；首次计算前已补齐且无旧标记不追溯。无上传/完成时点历史，不能推断逾期曾发生。
- 一组织一年一份主表；重复、缺计划日期等显式异常，不任取一份或当零分。
- 用户确认月度仅归属月扣一次：缺项归开始月，里程碑归max(开始日,计划完成时间+24小时)的月份；跨年计划按实际到期归属。
- 补算按运行时现状，缺项恢复需重算原月；日期跨月变更需重算旧、新月。不新增生产流水表、不自动回填全部历史。

## PB Low-Code Surface

- 新入口：platform/avicit/pb/yzbyts/assessment/toManage。
- 既有填报不改。复用平台登录机制，不新增菜单/角色授权、视图数据权限、部门操作限制或审批。
- 年度页延续旧考核全党组织查询范围；月度收集按统一框架现有组织域分批。
- 2026-10-09 用户要求页面日期仅显示年月日：考核截至、开始考核、明细计划完成/开始扣分均显示YYYY-MM-DD；归属月份仍显示YYYY-MM。后台时间精度和24小时到期规则不变。

## Data

- DYN_D_YZBYTS：ID/PARTY_ID/NF；DYN_YZBYTS_LCB：ID/FK_COL_ID/LCBJH/JHWCSJ/ZZCL/ZT/XH/KHSFKF。
- PARTY_ORGANIZATION：ID/PARTY_NAME/ORG_IDENTITY；部门映射 ATTRIBUTE_02（ID）、ATTRIBUTE_03（名称），不能误用团组织字段。
- 日期表 DYN_YZBYTSKHRQ：KH_MONTH/KH_DAY。本地缺表，测试默认3月1仅本地示例，内网读取其实际已有配置。
- Required audit fields checked: passed，本地新增表包含八个规范审计字段；内网已有业务表不迁移。
- 本地DM DATE按日期保存，数据库边界测试用午夜；计算器另验证含时分秒的精确24小时。保持内网照片字段定义。
- 同一MyBatis事务中更新KHS和月度结果，失败全批回滚，不写年终分字段。

## Files

- Backend: src/avicit/pb/yzbyts/；统一 Provider：YzbytsMonthlyAssessmentProvider。
- Frontend: WebRoot/avicit/pb/yzbyts/、WebRoot/static/pb-modern/yzbyts/，命名空间.pb-yzbyts-page。
- Local schema/fixture/tests: db/yzbyts_assessment_local_schema.sql、scripts/YzbytsAssessment*.java、scripts/yzbyts-assessment.ps1。
- 统一build脚本增加yzbyts源/Mapper扫描；公共Provider接口和结果表不改。

## Verification

- 2026-10-09 JDK8编译及本地服务重启完成。真实DM/Spring/MyBatis测试150项、团委回归213项、统一月度回归284项通过；包含跨年月归属、指定月重算、标记和成绩同事务失败回滚。
- HTTP检查72项通过（logs/yzbyts-assessment-http-report.json），参数错误稳定返回400 JSON。
- 浏览器1440×900、390×844验证筛选、分页、六种场景明细合计和未到期状态；页面无整体横向溢出，表格/明细可横向滚动，控制台无error。
- 前端冲突检查3文件0警告，JavaScript语法检查通过。平台JSON的HTML实体转义在本页面响应边界只还原一层，仍用autoencode/text输出，解决名称显示编码文字。
- output/yzbyts-assessment/保留桌面/明细/窄屏截图。示例组织和里程碑已清理为0；本地页面恢复现有15个组织，3月1日本地测试配置保留。

## Intranet Handoff

- 2026-10-09 部署前审核修复：打开考核明细后，用接口返回的最新计算结果同步更新列表行，避免补齐缺项/跨截止时间后列表和弹窗分数不一致；JS资源版本更新为20261009d。
- 本次未发布。内网已有三张业务/日期表；仅本地补表与测试SQL不交付内网。
- 若统一月度模块尚未部署，仍需其原有结果表及任务；本模块不新增生产表/任务。
- 后续用户要求打包时使用pb-intranet-packager；不复制凭据、测试夹具或临时结果。

## Next Time

- 先读本记忆、docs/yzbyts-assessment.md及monthly-assessment.md。
- 不将团委11月至次年10月考核年度套用本模块；2026-11-17起按用户最新要求仅已申报支部考核。

## 2026-10-21 年度总结页面续作

- 新增年度总结页面脚本 `WebRoot/static/pb-modern/yzbyts/yzbyts-summary.js`，补齐配置读取、组织列表筛选/分页、弹窗编辑、草稿保存、提交、照片上传/删除和Excel导出。
- 年度总结页面样式在 `WebRoot/static/pb-modern/yzbyts/yzbyts-summary.css`；入口为 `platform/avicit/pb/yzbyts/summary/toManage`。
- 后端年度总结控制器/服务已编译到 `WebRoot/WEB-INF/classes`，本地 PB/Tomcat 已按运行手册重启；未登录请求按既有机制返回302，静态 JS/CSS 返回200。
- 2026-10-21 Node JavaScript语法检查通过，年度总结表SQL审计字段检查通过；本地登录态接口业务验收仍需可用的PB_TEST_LOGIN/PB_TEST_LOGIN_PASSWORD或浏览器登录会话。
- 2026-10-21 本地已执行 `scripts/yzbyts-summary.ps1 install` 和 `seed`：创建 `DYN_YZBYTS_SUMMARY`、`DYN_YZBYTS_SUMMARY_FILE`，生成6条带 `PARTY_ID` 的2026测试申报记录和4条测试总结记录（DRAFT/SUBMITTED各两条，另有两条未开始）。测试名称包含“一支部一特色测试”，清理使用 `scripts/yzbyts-summary.ps1 clean`，仅按 `YZBYTS_SUMMARY_DEMO_` 前缀及测试创建人删除。
- 2026-10-21 根据真实访问日志修复年度总结：状态筛选改为使用结果列别名，`NOT_STARTED`正确匹配NULL状态；照片上传INSERT占位符数量修正，DM BLOB插入/回滚验证通过；编辑弹窗改为双栏卡片式布局，保留活动字段、计数器和照片操作。

## 2026-10-09 部署前联合复核

- 独立构建脚本补入ztdr源码/Mapper，避免统一Provider依赖旧class。详情刷新列表的修复已部署并重启验证。
- 真实回归150项通过，四业务HTTP757项中一特色21行逐条明细/分数一致，中文POST筛选正常。内网已有日期配置不可用本地3月1日测试配置覆盖。
- 完整报告及待确认环境事项：`docs/assessment-deployment-check-20261009.md`。


## 2026-10-21 年度总结重做（替代当天旧弹窗实现）

- 用户逐项确认保留2026年度、仅已有当年申报组织、目标70/背景250/思路50/做法550/成效200字、最多3张JPG/JPEG/PNG且单张10MB、北京时间2026-11-10 23:59:59截止、草稿/提交、提交后截止前可修改、名称和状态筛选分页；Excel改为嵌入实际照片。
- 用户明确选择：重做总结代码，保留所有已有总结及照片；保留PARTY_ID供内网配置行数据权限；不改原申报和考核，不加角色/组织范围/审批/必填/配置依赖。
- 原toManage入口保留，新增toEdit整页表单。旧弹窗DOM、JS及样式已替换；新增YzbytsSummaryEdit.jsp，资源版本20261021r2，CSS限定.pb-yzbyts-summary-page，复用平台现有jQuery，无CDN/新增框架。
- submit接收完整表单，在同一Spring事务内save和提交；新记录首次上传自动保存草稿，已有记录显式清空的主题/背景不再从申报表回填；保存已提交记录不改变状态。
- 首次保存锁定对应组织行防重复；上传/删除锁定总结行，避免并发突破3张上限；JPG/PNG校验真实图片内容；截止校验在写入与取得锁后执行。
- download增加可选inline=true用于缩略图及原图查看；默认仍下载。export独立查询全部筛选结果，不受单页100条限制；每支部一行、3个照片列、图片按比例缩放、正文自动换行。
- 真实DM/Spring回归57项通过（scripts/YzbytsSummaryTest.java），含105条导出、原图字节、照片行列对应、并发首次保存、并发照片限制、失败提交事务回滚、字数/截止边界及数据保全。执行脚本scripts/yzbyts-summary.ps1新增build/test操作。
- HTTP验收11项通过（scripts/yzbyts-summary-http-check.js）；用真实本地账号登录，浏览器完成填写/字数阻止/保存/刷新/提交最新文字/提交后修改/返回筛选；页面实际出现照片上传成功，刷新预览正常，HTTP原图字节校验通过。
- 浏览器自动setFiles仍被Chrome扩展文件访问权限拦截；用户表示已开启后工具仍报权限错误。实际页面中出现用户选择照片后的成功状态。不得把自动选文件、浏览器删除或原生Microsoft Excel打开宣称为已自动验证。
- 已导出文件用Artifact Tool重新导入渲染，确认中文、换行和嵌入照片；1366x768、1920x1080、390x844页面截图在output/yzbyts-summary，未见整体横向溢出，底部按钮可见。
- 重做前5条总结、1条照片、6条申报的SHA256：39933cc4d155834049bce7db9ddbc36c4fe35110230efb076c659208f5389722；重做后排除新增验收组织YZSUM_REBUILD_IT_UI，全部原始内容指纹一致。
- 本轮新建“总结重做验收浏览器支部”仅供本地验收，保留该总结及用户在验收时上传的照片；原有测试数据保持不动。回归用其他专用前缀记录回滚/精确清理，不部署测试数据到内网。
- 本次仅本地重做，未生成内网包；交付需包含summary后端class、两个JSP及summary JS/CSS，不执行建表、清表或种子重置脚本。
- 最终summary三类Java已编译，Tomcat和Redis已重启；重启后11项HTTP检查再次通过，并在Chrome重新登录后打开正式列表，原数据正常显示。部署目录仅三个对应class，无失效summary编译产物。临时渲染依赖链接的清理被自动审批策略拒绝，保留在output/yzbyts-summary/render，不交付内网。


## 2026-10-21 年度总结第二轮调整（最新规则）

- 用户明确新要求：填报说明换成所给照片中的四项；照片最多4张；保存成功后自动关闭表单；重新改善布局和样式。
- 列表与填报页显示同一四项说明：提升基层党建工作质效/减轻负担/不组织现场汇报；内容真实/实际成果/杜绝空话套话/不夸大成效；控制字数/逻辑清晰/数据支撑/无数据写具体结果/不使用“效果显著”等模糊表述；请于11月10日（二）前报送总结。说明文字变更不扩展校验或改变既有截止时间。
- PHOTO_MAX=4，前端读取config.photoMax，Excel4个照片列按原比例嵌入，不改表结构或清除照片。
- 显式保存/提交成功后location.replace返回原列表，并保留名称/状态/页码；失败停留，上传触发的首次自动保存不关闭表单。
- 页面重新编排为材料头部、分组表单、右侧填报说明；目标/背景、做法/成效分列，照片4列；窄屏单栏。CSS仍限定.pb-yzbyts-summary-page，无新依赖；资源20261021r4。
- 新版真实DM/Spring回归58项通过；包含4张上传/嵌入导出、第5张拒绝、并发4张上限及原数据保全；前端扫描4文件0警告。后续浏览器验收另记录。

- 本轮最终验证：后端编译并重启Tomcat/Redis，58项DM/Spring回归与12项HTTP检查通过；浏览器实测保存/提交成功自动返回及筛选保留，超字数保存仍停留原表单。1366桌面、1920宽屏、390窄屏已检查；窄屏填报说明默认折叠，可展开查看，操作按钮在屏幕内。4照片导出已检查N1第四列与K/L/M/N图片锚点，并重新导入渲染确认四张照片比例和位置。前端冲突扫描4文件0警告，原申报/总结/照片内容未清理。


## 2026-10-21 列表高度收紧

- 用户反馈列表顶部过高、首屏看不到下面数据。仅data-view=list范围压缩页面边距、标题/说明/台账标题/查询区和表格行上下留白，桌面筛选标签改为同行排列；填报说明完整保留，编辑表单布局不变。
- 列表CSS缓存版本20261021r5。真实浏览器1366x768：表格顶部由589.9px上移至414.4px，首屏完整数据由1行增至6行；1266x635可完整显示3行；390窄屏无整体横向溢出。前端冲突扫描2文件0警告。本次仅CSS/JSP，无需后端重启。

## 2026-10-21 总结六项文字必填（最新确认）

- 用户明确确认：仅活动主题、活动目标、活动背景、工作思路、具体做法、突出成效六项文字必填；照片可选。保存草稿、保存修改、提交、更新并提交都必须填全，不允许空白草稿。
- 后端复用required逐项校验，前端保存/提交提示具体缺项并聚焦；JSP增加required和填写提示，JS资源版本20261021r6。照片仍最多4张、单张10MB，其余截止/状态/权限规则不变。
- 新总结首次上传会自动保存草稿，因此也须先填全；已有总结上传照片不保存文字，不额外加必填拦截。历史记录原样保留，历史空值不自动填补，再保存/提交需补全。
- 新检查先在旧class上复现空主题仍能保存；修改后122项真实DM/Spring回归通过，覆盖各字段缺失/空串/半角与全角纯空白、已提交记录缺项修改失败且原内容和时间不变、无照片提交、原始数据保全。33项前端校验函数检查通过。
- 后端已编译；按运行手册重启Tomcat和Redis，登录页与新版静态JS均HTTP 200。此次浏览器登录页无可用登录信息，未进行登录后UI/HTTP业务验收，不沿用上轮验收冒充本轮实测。
- 扩展主题边界检查发现既有问题：1000个汉字通过应用层字符上限，但DM写入报字符串截断；本次不改表结构或原主题长度规则，仅记录待处理。原有五项正文字数边界仍通过。
## 2026-10-21 按申报表最新年度自动切换（最新规则）

- 用户要求总结自动获取申报表最新年度，并明确确认截止时间随年度切换，仍为该年11月10日23:59:59（北京时间）。替代此前固定2026的规则。
- latestYear读取DYN_D_YZBYTS.NF的最大有效四位年份，去首尾空格，忽略空值/非年份；不按LAST_UPDATE_DATE选年度，不回退自然年。无有效年度返回明确提示。
- 打开或刷新列表自动选择最新年度；config/list/get/export未传year也读取最新年度。列表中的整页表单携带明确year，config支持指定year，避免页面重新打开时将旧表单静默转成新年度。返回列表重新读取最新年度，不新增历史年度选择器或定时任务。
- 截止日期、星期、页面年度和Excel文件名动态更新；save/submit按明确year检查，上传/删除照片锁定总结行后按SUMMARY_YEAR检查，不能因最新年度变化绕过历史截止。
- 新测试先在旧class复现新增2027仍返回2026；修改后152项真实DM/Spring及Controller回归通过，含2027→2028切换、旧记录更新更晚不影响最大年度、无效值/首尾空格、默认年度接口、对应年度保存导出、旧表单保持原年度、逐年截止及照片操作、原数据指纹一致。21项前端年度/截止显示绑定检查通过；JS语法与3文件冲突扫描无问题。
- summary三类Java已编译；Tomcat/Redis已重启，登录页和r7版本JS均HTTP 200。本轮未做登录后的真实浏览器业务验收，Controller检查在真实Spring/DM集成环境执行。
- 无表结构/数据迁移；不清理原数据、不改其他业务模块。最新前端JS版本20261021r7。
## 2026-10-21 总结首次内网安装交付

- 用户明确确认总结首次部署；统一月度考核已部署2026-10-15包（源码基线fed02e7）。本次总结按首次安装交付，平衡记分卡接口按fed02e7增量，二者分中文目录。
- 总结交付8文件：summary三类Java源码、两个JSP、summary JS/CSS、yzbyts_summary_schema.sql。首次安装须建立DYN_YZBYTS_SUMMARY及DYN_YZBYTS_SUMMARY_FILE；SQL含规定顺序/类型的八个审计字段及同名英文注释。已有表不得重复创建，不交付本地夹具或照片数据。
- 交付前当前登录态浏览器实际打开列表、填报页并加载照片，config真实JSON确认动态年度/截止、4张照片限制；当次访问日志GET toManage/config/toEdit/download及POST list/get均200，近期同版本GET export为200。源码请求路径与Controller方法映射一致，未引用废弃api/list、api/logs或DYN直连路由。
- 待交付Java在独立目录干净编译，与运行目录对应class逐个SHA256一致；沿用本轮152项真实DM/Spring/Controller回归及21项前端年度检查，不修改或清理原始业务数据。
- 内网须用JDK8编译源文件到运行classes目录并重启Tomcat；Java源码包不含class、环境配置、JAR、日志或测试数据。本次仅生成交付包，未确认新包已部署，不更新新包部署基线。
- 已知非阻断项：主题1000汉字的数据库容量问题仍记录于docs/yzbyts-summary.md，本次未擅自扩大表字段。
## 2026-10-23 总结填写灰色提示与导出对齐

- 按用户图片为活动目标、活动背景、工作思路、具体做法、突出成效五个输入框添加placeholder，页面局部CSS显示灰色；空值时提示、输入后隐藏，提示不作为填报内容。图片字数仅作参考，不改变既有字数上限及必填规则；工作思路沿用现有独立字段。
- Excel表头和正文统一显式设置水平左对齐、垂直居中，正文保留自动换行及照片嵌入。修改SummaryService、SummaryEdit.jsp、summary.css；编辑页CSS版本20261023r1。
- summary后端编译完成；152项真实DM/Spring回归通过，实际生成xlsx的14个表头及10个正文单元格逐个检查均为left/center。五项placeholder属性检查通过，前端冲突扫描2文件0警告。
- 按运行手册重启Tomcat和Redis，登录页HTTP 200；本轮未进行登录后浏览器业务验收，未打内网包。

## 2026-10-23 总结提交时间仅显示年月日

- 用户反馈列表提交时间显示13位毫秒时间戳，并明确要求页面及Excel均只显示年月日。
- 最终只改SummaryService.sourceSql()选择列：S.SUBMITTED_AT改为TO_CHAR(S.SUBMITTED_AT,'YYYY-MM-DD') SUBMITTED_AT。list/get/export共用查询，在JSON序列化前统一返回日期字符串；原始提交时刻仍按已有SYSDATE写入数据库。
- 本轮JS与列表JSP无需修改；内网手动改上述Java查询一处，重新编译并重启Tomcat即可，无SQL迁移。
- 后端编译通过，152项DM/Spring回归通过；另以真实DM验证TIMESTAMP值转换，7条实际提交记录的列表/详情返回字符串日期、7个Excel提交日期单元格均为YYYY-MM-DD。未打包、未提交推送。
- 本地Tomcat/Redis已按运行手册重启，登录页HTTP 200；现有前端单元格渲染检查确认日期字符串原样显示、空值继续显示“—”。

## 2026-11-04 实时页组织行权限

- 用户明确要求页面适配平台行数据权限，按 `PARTY_ORGANIZATION.ID` 配置；公共 `AssessmentOrganizationPermission` 和 `AssessmentOrganizationPermissionMapper.xml` 复用 checkMapper/splicingSql，从当前会话取角色公式。独立方法 `selectYzbytsOrganizationIds`，与其他考核页分开配置。当前用户所有角色均未命中授权公式时返回零行数据（用户2026-11-04确认），不新增本人/部门/下级范围。
- Controller 显式传页面权限到 Service/DAO；列表、总数、详情一致，分页前过滤。后台收集、Provider、积分卡、考核规则和统一月度 DEPT_ID 权限不变。
- 权限在锁源数据、计算和认定扣分之前生效；不可见组织/项目不因页面访问写永久标记。
- 本地编译部署并重启 Tomcat/Redis。新增真实 DM/MyBatis/原生平台公式专项 285 项、浏览器 77 项、正常管理员登录入口 7 项通过；原党委/一特色/党日/共建回归 1614/150/494/141 项和统一月度回归 143+77 项通过。前端 6 文件冲突扫描 0 警告。
- 专项与浏览器临时数据、方法、规则及授权均回滚/清理，临时 localhost 会话桥及令牌已删除；保留既有月度 MONTH_DEPT_LOCAL 配置和原业务演示数据，未修改正式角色成员关系/密码/授权。角色浏览器用已有账号测试会话，管理员另正常密码登录，不混称角色密码登录。
- 配置步骤、原生拦截器依赖与旧配置失效排查、测试细节见 `docs/assessment-organization-row-permission.md`；本次 28 应用文件清单 `docs/assessment-organization-deployment-files.txt`。无新表/字段/配置文件或业务迁移，未打内网包或发布。

- 2026-11-04 部署补核：16 个 Java 独立 JDK8 编译生成 23 个 class，与已验收运行版本逐个 SHA256 一致；6 个 Mapper 源/运行副本一致。实际拷贝清单现为 34 个位置（28 源码/页面 + 6 运行 Mapper），须一起编译并保留全部内部类、同步运行 Mapper、重启后按内网真实组织 ID 分配公式。未在内网实机验收，不能记录内网已通过。

- 2026-11-04 内网增量包已生成：`D:\pb-release\内网补丁-考核搜索与组织权限-20261104-101413.zip`；用户确认五页已安装，本次只交付搜索/组织权限。应用文件34个（16 Java+6源码Mapper+6运行Mapper+6前端），六个中文模块文件夹；包目录和ZIP覆盖34/34、缺失0，全部归档条目逐字节一致。包内16源码JDK8编译生成23类，与本地已验收版本SHA256一致。发布提交 `4e87d06b4aca676c28130786791e24b45fd71d00` 已推送 `codex/assessment-organization-permissions-20261104`，远端SHA核实一致。包不带class、环境配置、jar、SQL/测试数据；先按说明复制/编译/重启，再用内网组织ID逐页配置公式。ZIP SHA256 `043596382622da2b83f8424ae802853d0b51a1c3fba89c00e2fed814677f0d01`。尚未确认内网部署完成，未更新内网基线。

- 2026-11-04 用户追问“月度考核呢”后补齐遗漏：使用合并包 `D:\pb-release\内网补丁-五项考核及月度权限-20261104-102415.zip`，替代先前仅五页包。七个中文模块目录共42应用文件：原五页34文件逐字节不变，月度新增8位置（4Java、2源Mapper、2运行Mapper）；合并20Java编译28类通过，交付月度源码/Mapper真实DM原生规则77项通过并回滚，正常管理员月度入口/options/results GET200、61条原成绩保留。目录及ZIP覆盖42/42、缺失0，归档逐字节一致。提交 `af60ade7e0c741b50b4ab2a80dcd329f3bdc82b3` 已推送codex/assessment-all-permissions-20261104并核验远端SHA。月度权限使用PB_ASSESS_RESULT_DEPT.DEPT_ID/MonthlyAssessmentPermissionMapper.xml/selectVisibleResultIds。月度权限交付版从父版本隔离，仅权限增量，不混入本地尚未发布的2026-11团委起点/工会发现修复/原因展示；如内网已有手工月度修改，按包内月度权限专用差异.patch合并保留，不能直接覆盖已有规则。未更改本地工作区业务文件或本地运行规则。无class/环境配置/jar/SQL/临时授权；正式公式在内网按真实组织/部门ID配置。ZIP SHA256 03a9791a790822f948737fe9470b6570f8bf6ea84e8bcf1ba9e20b1c726bc51a。内网尚未验收、部署基线未更新。

## 2026-11-04 未授权用户返回零行（用户明确修正）

- 五项实时考核及统一月度考核：用户全部角色均未命中该页授权公式时不得看到任何行，不再回退为全部可见；本条替代此前“无公式不附加过滤”的行为。未命中也不增加管理员或其他角色的默认放行例外。
- 仅修改 `AssessmentOrganizationPermission.visibleOrganizationSql()` 和 `MonthlyAssessmentDataPermission.visibleResultSql()` 的 `rules.isEmpty()` 分支，分别返回组织 ID／成绩 RESULT_ID 的 `WHERE 1=0` 子查询。命中授权仍按原公式；后台收集、重算、BSC 接口不受页面授权影响。
- 本地两类已编译到运行目录，Tomcat/Redis已重启、登录页200；真实 DM/MyBatis/平台公式回归五页300项、月度82项通过，临时数据及授权回滚。日志 `logs/assessment-no-authorization-organization-test.log`、`logs/assessment-no-authorization-monthly-test.log`。
- 用户自行内网手改这两个 Java 分支，再编译到运行 classes 并重启；XML 和平台规则登记不需改。此次不生成补丁包，不更新已有发布包或内网部署基线。手改代码见 `docs/assessment-organization-row-permission.md` 文末。

## 2026-11-09 总结首次带入活动目标

- 用户要求总结也带入原申报的活动目标。SummaryService.sourceSql增加DYN_D_YZBYTS.D_HDMB的SOURCE_GOAL查询，enrichRow在尚无总结时预填ACTIVITY_GOAL，与主题、背景一致；已有总结读取保存内容（含历史空值），不覆盖。目标可编辑，保留70字上限及原必填规则，无表结构或数据迁移。
- 新增7项真实DM回归：原申报目标为空、首次带入、列表与Excel一致、保存后不随申报覆盖、可修改、历史空目标不回填。旧代码已复现预填失败；修改后159项DM/Spring回归通过，原业务记录指纹一致，日志logs/yzbyts-summary-goal-test.log。
- summary已用JDK8编译到运行classes，本地Tomcat/Redis已重启，登录页HTTP200。本轮未做登录后浏览器验收；未打内网包或发布。业务改动仅SummaryService三处，详情页已有ACTIVITY_GOAL绑定，无需修改JSP/JS。


## 2026-11-20 四模块内网交付

- 用户要求只打包对应聊天改动：6个源/页面文件及1个运行Mapper，共7文件；按已交付组织权限版af60ade7对照确认，仅纪委排除、已申报支部考核等待交付改动，无总结/共享权限文件/历史结果清理或重算。
- 交付目标：D:/pb-release/待更新四个模块（公开）.zip，按四个中文模块目录保留相对路径，书记胜任力及其他模块排除。18个业务Java独立JDK8编译生成63类，与本地已验收运行类逐字节一致；6个JS语法及HTTP200内容一致；本轮123项党费规则及35项阅知规则回归通过。现有185项考核、44项党委计划及86项阅知联调证据复核，路由/HTTP方法核对记录随包；内网仍须编译、同步Mapper并重启Tomcat。
- 本次为交付，未确认内网同步完成，不更新部署基线。发送微信结果见本次交付记录。
