# 挑战 D · Agent+（ACP 兼容）阶段 1 接入契约

> 适用范围：阶段 1（商品 feed + 商品详情）。
> 对端不是同组同学，而是外部平台，**口头约定无效，一切以本文与代码为准**。
> 对应代码：`backend/src/main/java/com/mall/agent/`。

---

## 1. 能力与入口

| 能力 | 方法 | 路径 | 鉴权 |
| --- | --- | --- | --- |
| 发现文档 | GET | `/.well-known/acp.json` | 不需要 |
| `product_feed` | GET | `/api/agent/feed?page=1&size=50` | Bearer |
| `product_detail` | GET | `/api/agent/products/{id}` | Bearer |

**协议硬约束**：智能体接口一律返回**裸 JSON**，不使用 Web 端的 `{code,message,data}` 包装。
平台按 ACP 解析，套一层包装会导致解析失败。

发现文档中 `capabilities.services` 与 `endpoints` 必须与实际接口**同一天更新**——
改了接口不改发现文档，等于接口没有上线。

---

## 2. 鉴权、限流与版本

```
Authorization: Bearer <api-key>
```

| 项 | 说明 |
| --- | --- |
| `api-key` | 由我方签发，配置在 `mall.agent.api-key`；当前默认 `agent-demo-key-2026` |
| 失败响应 | `401` + ACP 错误对象，`code=UNAUTHORIZED` |
| 限流 | 按 api-key 每分钟计数，超出返回 `429` + `Retry-After`（秒），`code=RATE_LIMITED` |
| 额度 | `mall.agent.rate-limit-per-minute`，默认 120；`<=0` 表示不限流 |
| 版本 | 所有鉴权通过的响应带 `API-Version` 头，值即协议版本 `2026-11-19` |
| 审计 | 每次调用输出 `agent-call method=... uri=... status=... cost=...ms ip=...` |

限流当前是**单实例内存实现**，多实例部署前必须换成集中式计数。

---

## 3. `product_feed` 响应字段

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `page` | int | 实际生效页码，**从 1 开始**（非法值回落 1） |
| `size` | int | 实际生效条数，**上限 100**（非法值回落 50） |
| `total` | long | 可购买商品总数 |
| `products` | array | 商品视图数组，结构见第 4 节 |

**可购买口径**（feed 与 detail 完全一致）：商品状态 ∈ {`ON_SALE`, `RESTORED`} 且 `stock > 0`。
不满足的商品**不会出现在 feed**，detail 也一律 404。

---

## 4. 商品视图字段（feed 单条 = detail 整体）

| 字段 | 类型 | 空值/边界行为 | 前端/平台易错点 |
| --- | --- | --- | --- |
| `id` | string | 不会为空 | 用字符串，**不要转 Number**（Long 精度） |
| `sku` | string | 恒为 `SKU-{id}` | 当前无变体，不能按 sku 反推规格 |
| `name` | string | 不会为空 | — |
| `price` | long | 不会为空，单位 **分** | 元要 ×100；不可当元直接用 |
| `stock` | int | `null` 时输出 0 | — |
| `category` | string | 可能为 `null` | 只有一级分类，二级在 `attributes` |
| `description` | string | 可能为 `null` | — |
| `images` | string[] | 可能为空数组 | **已补全为绝对 URL**，平台不要再拼 base |
| `attributes` | object | 键为中文：`分类`/`二级分类`/`评分`/`销量`，值为空时不写入 | 不是数组，不能按数组遍历 |
| `created_at` | string | UTC ISO 8601，带 `Z` | 本地时间需自行换算时区 |
| `updated_at` | string | 同上 | — |

**静默兜底清单**（只有这两处，均为有意为之）：
1. `stock == null` → 输出 0；
2. `baseUrl` 为空时，`images` 保持原相对路径（仅本地未配置公网地址时出现）。

其余字段**不做兜底**：库内是 null 就输出 null，不做字符串替换。

---

## 5. 错误码

| HTTP | `code` | 触发条件 |
| --- | --- | --- |
| 401 | `UNAUTHORIZED` | 缺少/格式错误/密钥不匹配的 `Authorization` |
| 400 | `INVALID_PARAMS` | 业务参数非法；路径参数类型错误（如 `/products/abc`）；缺必填参数；请求体校验失败 |
| 404 | `PRODUCT_NOT_FOUND` | 商品不存在，或存在但当前不可购买（状态/库存不满足） |
| 429 | `RATE_LIMITED` | 超过每分钟额度，响应带 `Retry-After` |
| 500 | `INTERNAL_ERROR` | 未预期异常，**平台不应据此重试** |

错误体固定为：

```json
{ "type": "...", "code": "...", "message": "...", "param": "..." }
```

`type` 取值：`invalid_request` / `processing_error`（`param` 无值时可为 null）。

**错误分层原则**：参数/资源类问题必须是 4xx。落成 500 会让平台重试并掩盖真实原因。
框架层异常（类型转换、缺参、反序列化）已单独接管，不会走 500。

---

## 6. 配置项（建议全部走环境变量）

| 环境变量 | 配置项 | 默认值 | 说明 |
| --- | --- | --- | --- |
| `MALL_AGENT_API_KEY` | `mall.agent.api-key` | `agent-demo-key-2026` | 生产必须替换 |
| `MALL_AGENT_PUBLIC_BASE_URL` | `mall.agent.public-base-url` | `http://localhost:8080` | **平台服务器必须能访问到**，影响发现文档与图片绝对地址 |
| `MALL_AGENT_RATE_LIMIT` | `mall.agent.rate-limit-per-minute` | `120` | `<=0` 关闭限流 |

---

## 7. 验证方式

```powershell
# 后端启动后（默认 http://localhost:8080）
powershell -File scripts/agent-smoke.ps1

# 换主机/密钥
powershell -File scripts/agent-smoke.ps1 -BaseUrl http://192.168.1.10:8080 -ApiKey my-key

# 额外验证 429（会连发 140 次请求）
powershell -File scripts/agent-smoke.ps1 -IncludeRateLimit
```

脚本覆盖 9 类断言：未鉴权、错误密钥、发现文档、feed 结构、`price` 单位、`images` 绝对化、
分页收敛、详情一致、404/400 语义；失败时退出码为 1，可直接接入 CI。

---

## 8. 阶段 1 的边界（明确不做）

- 不做购物车、下单、支付（阶段 2/3）。**Agent 当前没有身份模型**，购物车挂不到客户账号上。
- 不做大模型对话（阶段 4）。
- feed 只读，不提供搜索/筛选参数；需要筛选时由智能体在客户端过滤（数据量小）。

## 9. 已知限制

| 限制 | 影响 | 处理时点 |
| --- | --- | --- |
| H2 内存库，重启即清空 | 商品/订单数据不持久，数据靠 `DataInitializer` 重建 | 换 MySQL 时统一处理 |
| 限流为单实例内存计数 | 多实例部署额度不准 | 阶段 3 之前改造 |
| 无 HTTPS | 仅内网/本地联调可用 | 公网接入前由网关或反代补 |
| `uploads` 为相对路径 | 必须在 `backend/` 目录启动，否则图片 404 | 部署文档已注明 |
