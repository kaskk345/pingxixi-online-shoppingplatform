# Agent+ 智能体架构升级 · 更新内容整理

> 本文按 ACP 四个阶段逐项整理「要求 → 实现 → 接口 → 实测 → 代码落点」，与《第 6 次阶段性评审报告》配套使用。

## 0. 总览

| 阶段 | 主题 | 端点 | 新增表 |
| --- | --- | --- | --- |
| 通用层 | 鉴权 / 版本 / 幂等 / 错误对象 | 贯穿全部端点 | — |
| 阶段一 | 商品发现 | 2 | — |
| 阶段二 | 购物车 | 5（含 `/carts/import`） | `acp_cart` |
| 阶段三 | 结算会话 | 5 | `acp_checkout_session` |
| 阶段四 | 商家智能体 | 1 | — |

另配套 3 个 Web 端接口：`POST /api/customer/send-code`、`POST /api/customer/login-by-phone`、`POST /api/customer/cart/sync-from-agent`。

验证方式：

```powershell
# 1. 启动后端（H2 内存库，自动建表 + 种子数据）
cd backend; mvn spring-boot:run

# 2. 一键自测（7 组 52 项断言）
powershell -NoProfile -ExecutionPolicy Bypass -File scripts\verify-acp.ps1
# 末行输出：通过 52 项，失败 0 项
```

---

## 1. 协议通用约定

| 约定项 | 取值 | 实现说明 |
| --- | --- | --- |
| 鉴权 | `Authorization: Bearer <API_KEY>` | 缺头或 key 错返回 401 `UNAUTHORIZED`；发现文档免鉴权 |
| 版本 | 请求头 `API-Version: 2026-11-19` | 缺失或不匹配返回 400 `INVALID_PARAMS`，`param=$.headers.API-Version` |
| 幂等 | 所有 POST 带 `Idempotency-Key`（≤255 字符） | 缺头或超长返回 400；重放带 `Idempotent-Replayed: true` |
| 金额 | 整数「分」，币种 CNY | `toMinorUnits` 四舍五入 |
| 时间 | ISO 8601 UTC | 形如 `2026-12-17T15:27:41Z` |
| 错误对象 | `{ type, code, message, param }` | `AcpError` + `AcpExceptionHandler` |

幂等过滤器三条关键规则：

1. 缓存键 = `请求路径 + "|" + Idempotency-Key`，商户级作用域，同一 key 跨接口互不干扰；
2. 只缓存 2xx 响应，4xx / 5xx 不缓存，便于客户端修正后重试；
3. 内存缓存 TTL 24 小时；仅对 `/carts`、`/checkout_sessions`、`/api/agent/chat` 的 POST 生效。

错误码：

| HTTP | code | 场景 |
| --- | --- | --- |
| 401 | `UNAUTHORIZED` | 缺 Bearer 或 key 错误 |
| 400 | `INVALID_PARAMS` | 参数 / 版本头 / 幂等头 / 分页 / 空问题不合法 |
| 404 | `PRODUCT_NOT_FOUND` | 商品或 SKU 不存在 |
| 409 | `STOCK_NOT_ENOUGH` | 下单时库存不足或不可售 |
| 404 | `SESSION_NOT_FOUND` | 结算会话不存在 |
| 404 | `CART_NOT_FOUND` | 购物车不存在 / 已取消 / 已过期 |
| 405 | `SESSION_NOT_CANCELABLE` | 终态会话再次取消或修改 |
| 500 | `INTERNAL_ERROR` | 服务端异常兜底 |

**代码落点**：`AcpProtocolInterceptor`、`AcpIdempotencyFilter`、`AcpProperties`、`AcpError`、`AcpException`、`AcpExceptionHandler`、`WebConfig`（拦截 `/api/agent/**`、`/carts/**`、`/checkout_sessions/**`）。

---

## 2. 阶段一：商品发现

### 2.1 发现文档 `GET /.well-known/acp.json`

- **实现**：免鉴权直出；入口地址由 `public-base-url` 拼装。
- **返回**：`name`（小组3·商城）、`protocol`（`acp` / `2026-11-19`）、`transports: ["rest"]`、`capabilities.services`（`product_feed`、`carts`、`checkout`、`agent_chat`）、`endpoints`（四个入口绝对地址）。
- **实测**：免鉴权 200；协议名 `acp`、支持版本 `2026-11-19` 校验通过。
- **代码落点**：`AcpDiscoveryController#discovery`。

### 2.2 商品 feed `GET /api/agent/feed?page&size`

- **字段**：`id`（SKU 粒度）、`sku`（`SKU-<id>`，带变体追加 `-<变体>`）、`name`、`price`（整数分）、`stock`、`category`（两级用 `/` 拼接）、`description`（追加库存与分类说明）、`images`（公网绝对 URL 数组）、`attributes`（材质、容量等规格属性）、`created_at` / `updated_at`（ISO UTC）。
- **分页**：`page` 从 1 起，`size` 取值 1–100，越界返回 400 `INVALID_PARAMS`；响应 `{ page, size, total, products }`。
- **过滤**：仅「在售」「恢复上线」「库存归零自动下架」进入 feed；售罄商品保留并如实 `stock=0`。
- **实测**：feed 200、返回 `total`、价格为正整数分、图片为绝对地址、含 SKU 与描述字段、`page` / `size` 越界 400（7 项通过）。
- **代码落点**：`AcpDiscoveryController#feed`、`AcpFeedService`、`AcpDtos.FeedProduct` / `FeedResponse`。

---

## 3. 阶段二：购物车

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| POST | `/carts` | 创建购物车，201，返回 `id`、`currency`、`totals`、`continue_url`、`expires_at` |
| GET | `/carts/{id}` | 查询当前明细，不存在 / 已取消 / 已过期返回 404 `CART_NOT_FOUND` |
| PUT | `/carts/{id}` | 全量替换明细，改数量即整体覆盖 |
| POST | `/carts/{id}/cancel` | 取消购物车 |
| POST | `/carts/import` | 把 Web 端已有购物车内容映射为 Cart 资源（混合流程） |

- **实现**：金额统一整数「分」，`totals` 末项为 `type=total`；`continue_url` 指回 Web 购物车页（`…/cart?acp_cart=cart_xxx`）；创建即写入 24 小时后 `expires_at`，读取时校验过期；`quantity<=0` 的条目规整时剔除。
- **实测**：创建 201、币种 CNY、含 total 汇总、含 continue_url、含 expires_at、查询 200、全量替换后数量为 2、不存在返回 404 `CART_NOT_FOUND`（10 项通过）。
- **代码落点**：`AcpCart`、`AcpCartRepository`、`AcpCartController`、`AcpCartService`；表 `acp_cart`。

---

## 4. 阶段三：结算会话

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| POST | `/checkout_sessions` | 创建会话，201，初始 `status=in_progress` |
| GET | `/checkout_sessions/{id}` | 查询权威状态，不存在返回 404 `SESSION_NOT_FOUND` |
| POST | `/checkout_sessions/{id}` | 更新收货人、手机号与明细 |
| POST | `/checkout_sessions/{id}/complete` | 完成下单：校验并扣减库存、生成待支付订单，会话置 `completed` |
| POST | `/checkout_sessions/{id}/cancel` | 取消会话，终态再操作返回 405 `SESSION_NOT_CANCELABLE` |

规则要点：

1. **库存直扣**：创建、更新都不占库存，只在 `complete` 时整体校验并扣减；任一明细不足或不可售则整体失败返回 409 `STOCK_NOT_ENOUGH`，`param` 指向具体明细，会话保持 `in_progress` 可继续复用；
2. 已完成会话再次 `complete` 返回同一张订单；`order` 含 `id`、`checkout_session_id`、`permalink_url`；
3. `links` 含 `rel=complete` 的绝对链接；
4. **买家身份**：以 `buyer.phone`（缺失退取收货地址手机号）为锚——已注册归属该账号；未注册自动建号（用户名=手机号、随机初始密码）；无手机号落匿名客户 `agent_guest`；
5. 会话创建写入 24 小时后 `expires_at`，但当前读取未校验、无定时回收任务（见第 7 节限制）。

- **实测**：创建 201、初始状态 in_progress、含 complete 链接、库存不足 409 `STOCK_NOT_ENOUGH`、缺货会话仍可复用、完成下单 200、会话 completed、生成 `ORD-` 订单号、重复下单返回同一订单、会话不存在 404（11 项通过）。
- **代码落点**：`AcpCheckoutSession`、`AcpCheckoutSessionRepository`、`AcpCheckoutController`、`AcpCheckoutService`；表 `acp_checkout_session`。

---

## 5. 阶段四：商家智能体

`POST /api/agent/chat`，入参 `session_id`、`question`、`context`（`product_id`、`history`），返回 `answer` + `products`。

| 要点 | 实现 |
| --- | --- |
| 模型 | DeepSeek `deepseek-chat`，OpenAI 兼容协议，地址 / 模型可配置 |
| 超时 | 9000 ms，超时即降级 |
| 降级 | 未配密钥、超时、异常或空回答自动回退规则回答，接口不中断 |
| 上下文 | `context.history` + 当前问题一并送模型，支持多轮指代 |
| 商品识别 | `product_id` 支持纯数字 id 与 `SKU-<id>-<变体>`；商品不存在 404 `PRODUCT_NOT_FOUND`；问题为空 400 |
| 约束 | 系统提示词只注入该商品档案，要求只依据档案作答、不编造、不越权承诺下单 |

四类真实模型实测：

| 类型 | 提问 | 实测表现 |
| --- | --- | --- |
| 定制类 | 这个杯子能刻字吗？工期多久？ | 说明不支持刻字并给出工期口径，未编造收费项 |
| 售后类 | 质量问题退货谁承担运费？ | 给出退货流程，明确质量问题运费由商家承担 |
| 规格类 | 容量多大、能进洗碗机吗？ | 只答档案里的材质，容量与洗碗机回复档案未写 |
| 多轮追问 | 上次说的那个能便宜点吗？ | 结合 history 指代前文，明确无议价权限 |

- **实测**：问答 200、回答非空、商品不存在 404、空问题 400（4 项通过）。
- **代码落点**：`AcpChatController`、`AcpChatService`、`AcpLlmClient`。

> 降级规则回答只保证接口可用，不满足阶段四验收；正式验收须配置真实密钥。

---

## 6. Web 配套与混合流程

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| POST | `/api/customer/send-code` | 发送登录验证码（课程演示口径：不接短信网关，验证码随响应返回） |
| POST | `/api/customer/login-by-phone` | 手机号 + 验证码登录，未注册自动建号 |
| POST | `/api/customer/cart/sync-from-agent` | 把智能体购物车（`cartId`）并入当前客户购物车，需 `X-Token` |

混合流程：智能体创建购物车 → 返回 `continue_url` → 顾客浏览器打开并用「手机号 + 验证码」登录 → 购物车页调用 `sync-from-agent` 并入本人购物车 → 照常走原有 Web 结算与支付。

- **实测**：发送验证码 200、返回 6 位验证码、手机号登录 200、返回登录令牌、同步购物车 200、Web 购物车出现该商品、未登录同步 401（7 项通过）。
- **代码落点**：`CustomerController`、`CustomerService`、`CartController`、`CustomerRepository`、`CustomerLogin.vue`、`Cart.vue`。

---

## 7. 回归与限制

- **两套入口共用数据**：订单、明细、库存仍写原有业务表；ACP 侧仅新增 `acp_cart`、`acp_checkout_session` 两张表；
- **零侵入**：原有 Web 页面、登录、购物车、下单入口保留，未删除或重命名既有接口；
- **限制与待办**：
  - `public-base-url` 默认 `http://localhost:8080`，公网部署须改真实 HTTPS 域名，否则 feed 图片与订单链接指向 localhost；
  - 演示经由临时隧道，重启即变；
  - 手机号验证码为演示码（无记录时放行固定演示码 000000），正式环境须接短信服务商；
  - 结算会话 `expires_at` 仅写入不校验、无定时回收任务，「自动取消并回补库存」尚未落地；
  - 幂等缓存为单机内存 Map，重启即清空，多实例需改共享存储；
  - 接入说明中 `409 ORDER_ALREADY_EXISTS` 为文档预留口径，当前重复 `complete` 直接返回同一订单；
  - 纯规则回答不算完成阶段四，正式验收必须配置真实模型密钥。
