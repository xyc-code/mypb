# 统一月度考核模块对接说明（工会版）

## 1. 对接目的

工会系统继续负责工会考核的填报、计算和明细展示；统一月度考核系统负责收集、保存和展示各模块的月度结果。

本次对接只需要工会系统提供“按自然月查询考核结果”的只读接口。工会系统不直接写统一月度考核数据库。

如果工会模块与统一月度考核部署在同一个 PB 应用中，工会方也可以将这个接口实现为应用内部的数据源服务，由统一月度模块直接调用，不需要额外配置网络地址。

统一平台已经提供工会数据源适配器。工会接口部署完成后，在内网环境开启配置即可：

```properties
pb.monthly.assessment.trade-union.enabled=true
pb.monthly.assessment.trade-union.base-url=http://127.0.0.1:8080/pb
pb.monthly.assessment.trade-union.path=/integration/monthly-assessment/results
```

默认地址就是本文第 2 节的接口；如果部署端口或上下文路径不同，只修改 `base-url`。双方约定为同一应用内部直接访问时不需要额外认证头。

内网配置已默认开启；如果工会接口尚未上线，临时改为 `enabled=false` 可暂停调用。统一平台只会使用工会接口返回的真实结果，本地联调的假接口不会进入生产回退逻辑。

同应用内部调用时，实现以下接口即可：

```java
public interface ExternalMonthlyAssessmentSource {
    String getModuleCode();
    String getCategoryCode();
    List<String> listOrgIdentities();
    ExternalMonthlyAssessmentPayload fetch(String orgIdentity, YearMonth month);
}
```

工会模块返回的 `ExternalMonthlyAssessmentPayload` 按本文第 3 节格式组织；统一平台会自动完成校验、转换和月度结果保存。

## 2. 推荐接口

```http
GET /integration/monthly-assessment/results?moduleCode=TRADE_UNION&orgIdentity=ORG_ROOT&year=2026&month=9
```

参数说明：

| 参数 | 必填 | 说明 |
|---|---|---|
| `moduleCode` | 是 | 固定为 `TRADE_UNION` |
| `orgIdentity` | 是 | 本次查询的组织域标识 |
| `year` | 是 | 4 位自然年，例如 `2026` |
| `month` | 是 | 自然月，取值 `1`—`12` |

统一平台只查询已经结束的自然月，例如 10 月 1 日查询 9 月结果。

## 3. 返回格式

```json
{
  "flag": "success",
  "moduleCode": "TRADE_UNION",
  "moduleName": "工会考核",
  "categoryCode": "UNION",
  "year": 2026,
  "month": 9,
  "data": [
    {
      "orgIdentity": "ORG_ROOT",
      "assessmentOrgId": "GH001",
      "assessmentOrgName": "第一工会",
      "departments": [
        {
          "id": "D001",
          "name": "第一部门"
        }
      ],
      "resultKind": "ADJUSTMENT",
      "resultScore": -0.2,
      "ruleVersion": "1",
      "reasons": [
        {
          "itemCode": "ITEM_01",
          "itemName": "月度考核项",
          "scoreChange": -0.2,
          "reason": "未按要求完成"
        }
      ]
    }
  ]
}
```

## 4. 字段说明

### 4.1 模块字段

| 字段 | 说明 |
|---|---|
| `moduleCode` | 模块编码，工会固定为 `TRADE_UNION` |
| `moduleName` | 模块名称，固定为“工会考核”或双方确认的名称 |
| `categoryCode` | 板块编码，工会固定为 `UNION` |
| `year`、`month` | 本次返回结果对应的自然年月 |

### 4.2 结果字段

| 字段 | 说明 |
|---|---|
| `orgIdentity` | 组织域标识，必须使用统一平台认可的组织域标识 |
| `assessmentOrgId` | 被考核工会组织的稳定 ID |
| `assessmentOrgName` | 被考核工会组织名称 |
| `departments` | 关联部门，可为空数组；多部门全部返回 |
| `resultKind` | 当前使用 `ADJUSTMENT`，表示月度加扣分调整值 |
| `resultScore` | 结果分值；扣分用负数，例如扣 0.2 分传 `-0.2`，无扣分传 `0` |
| `ruleVersion` | 考核规则版本，首次使用 `1` |
| `reasons` | 扣分原因数组；无扣分时返回空数组 |

### 4.3 原因字段

| 字段 | 说明 |
|---|---|
| `itemCode` | 考核项编码，工会系统内稳定即可 |
| `itemName` | 考核项名称 |
| `scoreChange` | 本原因对应的分值变化，扣分用负数 |
| `reason` | 具体原因说明 |

## 5. 必须遵守的业务规则

1. 每个“工会组织＋自然年月”返回一条结果。
2. 当月没有扣分的工会组织也必须返回，`resultScore` 为 `0`，`reasons` 为空数组。
3. `reasons` 中所有 `scoreChange` 的合计应等于 `resultScore`。
4. 只返回工会现有考核规则计算出的结果，不返回年度总分。
5. 不把年度总分平均拆分到 12 个月。
6. 工会组织 ID、组织域标识和部门 ID 应保持稳定，名称变化不应产生新 ID。
7. 工会补录或更正数据后，同一年月再次查询应返回最新结果。
8. 查询结果不分页，必须返回该月份全部应考核工会组织。
9. 接口无数据时返回成功和空数组，不要把“无数据”当成扣 0 分。

## 6. 双方职责

### 工会系统负责

- 保留现有工会考核页面和考核规则；
- 提供上述只读接口；
- 按指定年月返回完整结果；
- 保证组织 ID、部门 ID 和结果字段稳定；
- 补录或更正后能够重新查询到最新结果。

### 统一月度考核系统负责

- 调用工会接口；
- 将工会数据源适配为统一月度考核模块；
- 将结果转换为统一月度考核格式；
- 保存月度结果、扣分原因和部门快照；
- 提供统一查询和展示；
- 在需要时对指定年月重新收集。

## 7. 对接验收标准

使用至少一个已结束月份进行核对，满足以下条件即可认为对接通过：

- 工会页面与统一月度页面的组织数量一致；
- 每个工会组织的月度分值一致；
- 扣分原因和扣分明细一致；
- 无扣分组织在统一月度中显示 `0`；
- 同一个年月重复收集不会产生重复记录或重复扣分；
- 工会补录后重新收集，统一月度结果能够同步更新；
- 单部门、多部门和无部门关联情况均能正常返回。

## 8. 需要工会方确认的信息

开始开发前，请工会方确认以下内容：

1. 工会考核数据的实际来源表或接口；
2. 被考核工会组织 ID 与名称字段；
3. 组织域标识的对应关系；
4. 部门 ID、部门名称及多部门关联方式；
5. 各考核项的自然月归属规则；
6. 补录或更正后，历史月份是否允许恢复扣分；
7. 用一个已结束月份提供可核对的测试结果。

接口路径、参数、返回格式和同应用内部访问方式已按本文固定；如部署上下文不是 `/pb`，只需在统一平台修改 `base-url`。
