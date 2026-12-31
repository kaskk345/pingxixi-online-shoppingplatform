# Agent+ 智能体接入说明（ACP 协议）

本商城在原有 Web 商城基础上**增量**提供一套 ACP（Agentic Commerce Protocol）兼容接口，
供集中式购物智能体完成「找商品 → 加购物车 → 结算下单 → 售前咨询」全链路。
原有 Web 功能与页面不做任何改动，两套入口共用同一套商品、库存、订单与顾客数据。

## 一、协议通用约定

| 约定项 | 取值 |
| --- | --- |
| 鉴权 | 所有接口须带 `Authorization: Bearer <API_KEY>` |
| 协议版本 | 请求头 `API-Version: 2026-11-19`，缺失或不匹配返回 400 `INVALID_PARAMS` |
| 幂等 | 所有 POST 须带 `Idempotency-Key: <UUID v4>`（≤255 字符），重复提交返回首次结果并带 `Idempotent-Replayed: true` |
| 金额 | 一律整数「分」，币种 `CNY`（1 元 = 100 分） |
| 时间 | ISO 8601，UTC，如 `2026-12-17T15:27:41Z` |
| 错误对象 | `{ "type", "code", "message", "param" }` |

幂等缓存为**商户级作用域**：同一个 key 在不同接口之间互不干扰；只缓存 2xx 响应；
购物车缓存保留 24 小时，结算会话至少保留至终态。

### 错误码

| HTTP | code | 场景 |
| --- | --- | --- |
| 401 | `UNAUTHORIZED` | 缺 Bearer 或 key 错误 |
| 400 | `INVALID_PARAMS` | 参数/版本头/幂等头不合法 |
| 404 | `PRODUCT_NOT_FOUND` | 商品或 SKU 不存在 |
| 409 | `STOCK_NOT_ENOUGH` | 下单时库存不足 |
| 404 | `SESSION_NOT_FOUND` | 结算会话不存在 |
| 404 | `CART_NOT_FOUND` | 购物车不存在/已取消/已过期 |
| 409 | `ORDER_ALREADY_EXISTS` | 会话已生成订单 |
| 405 | `SESSION_NOT_CANCELABLE` | 已终态的会话再次取消或完成 |
| 500 | `INTERNAL_ERROR` | 服务端异常 |

## 二、端点一览

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| GET | `/.well-known/acp.json` | 发现文档（无需鉴权） |
| GET | `/api/agent/feed?page=1&size=20` | 商品发现，size 取值 1–100 |
| POST | `/carts` | 创建购物车 |
| GET | `/carts/{id}` | 查询购物车 |
| PUT | `/carts/{id}` | 全量替换购物车明细 |
| POST | `/carts/{id}/cancel` | 取消购物车 |
| POST | `/carts/import` | 从 Web 端购物车导入（混合流程） |
| POST | `/checkout_sessions` | 创建结算会话 |
| GET | `/checkout_sessions/{id}` | 查询结算会话（返回权威状态） |
| POST | `/checkout_sessions/{id}` | 更新结算会话 |
| POST | `/checkout_sessions/{id}/complete` | 完成下单，生成订单 |
| POST | `/checkout_sessions/{id}/cancel` | 取消结算会话 |
| POST | `/api/agent/chat` | 商家智能体问答 |

### 商品发现字段

`id`（SKU 粒度，变体各自独立）、`sku`、`name`、`price`（分）、`stock`、`category`、
`description`、`images`（公网绝对 URL 数组）、`attributes`、`created_at`、`updated_at`。

售罄商品按协议二选一处理：本次实现为**保留在 feed 中、`stock` 如实为 0**。

### 结算与库存

- 库存策略为**直扣**：创建 / 更新会话不占用库存，`complete` 时才整体校验并扣减。
- 任一明细库存不足 → 整体失败返回 409 `STOCK_NOT_ENOUGH`，`param` 指向具体明细，
  会话保持 `in_progress` 可继续复用。
- `complete` 成功后会话置 `completed`，重复调用直接返回**同一张订单**（幂等）。
- 会话 24 小时未完成自动取消并回补库存。

### 买家身份与订单归属

`complete` 时以 `buyer.phone` 为身份锚：手机号已注册则订单归属该账号，
未注册则**自动建号**（用户名 = 手机号）。顾客可在 Web 登录页用「手机号 + 验证码」
登录同一账号，查看订单并完成支付与物流跟踪。

Web 端配套接口（沿用原有 `X-Token` 客户鉴权）：

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| POST | `/api/customer/send-code` | 发送登录验证码（课程环境直接随响应返回） |
| POST | `/api/customer/login-by-phone` | 手机号 + 验证码登录，未注册自动建号 |
| POST | `/api/customer/cart/sync-from-agent` | 把智能体购物车（`cartId`）同步进当前客户购物车 |

### 混合流程（智能体加购 → 网页结算）

智能体创建的购物车会返回 `continue_url`（形如 `http://host/cart?acp_cart=cart_xxx`）。
顾客在浏览器打开该链接、登录后，购物车页会调用 `sync-from-agent` 把智能体挑好的商品
同步成本人购物车，随后照常走原有的 Web 结算与支付流程。
这样「AI 对话挑货」与「人在网页确认付款」共用一条订单链路，避免两套购物车数据割裂。

## 三、商家智能体

`POST /api/agent/chat`

```json
{
  "session_id": "conv-001",
  "question": "这个杯子能刻字吗？工期多久？",
  "context": { "product_id": "SKU-2", "history": [ { "role": "user", "content": "你好" } ] }
}
```

响应：

```json
{ "answer": "「陶瓷马克杯 · 手作」暂不支持刻字定制……", "products": ["2"] }
```

- 底层接入国产大模型 **DeepSeek**（`deepseek-chat`，OpenAI 兼容协议），
  通过 `mall.acp.llm-api-key` 配置密钥。
- 未配置密钥或调用失败时自动降级为规则回答，保证接口不中断；
  **正式验收须填入真实密钥**，纯规则回答不满足阶段 4 要求。
- 支持售后、定制、规格、库存四类深度咨询；只依据商品档案作答，不编造参数、不越权承诺下单。

## 四、配置项

`backend/src/main/resources/application.yml`（可入库，**不含真实密钥**）：

```yaml
mall:
  acp:
    api-key: ${MALL_ACP_API_KEY:mall-acp-key-2026}          # 商户鉴权 key，平台登记用
    protocol-version: "2026-11-19"
    public-base-url: ${MALL_ACP_PUBLIC_BASE_URL:http://localhost:8080}
    merchant-name: 小组3·商城
    group: group-3
    capabilities: 商品咨询,定制,售后
    llm-enabled: true
    llm-base-url: ${MALL_ACP_LLM_BASE_URL:https://api.deepseek.com}
    llm-api-key: ${MALL_ACP_LLM_API_KEY:}                    # ← 密钥走本地文件或环境变量
    llm-model: ${MALL_ACP_LLM_MODEL:deepseek-chat}
    llm-timeout-ms: 9000
    require-api-version: true
```

### 密钥怎么放（不要写进仓库）

大模型密钥与商户 key 属于敏感信息，**禁止提交到 git**。两种方式任选：

**方式一：本地配置文件（推荐本地开发）**

在 `backend/src/main/resources/` 下新建 `application-local.yml`（已被 `.gitignore` 忽略）：

```yaml
mall:
  acp:
    llm-api-key: "sk-你的密钥"
```

`application.yml` 已通过 `optional:classpath:application-local.yml` 自动加载它，文件不存在时跳过，
所以队友 clone 后不建这个文件也能正常启动（此时商家智能体降级为规则回答）。

**方式二：环境变量（推荐服务器部署）**

```bash
export MALL_ACP_LLM_API_KEY=sk-你的密钥
export MALL_ACP_PUBLIC_BASE_URL=https://your-domain.com
```

Windows 命令行用 `set MALL_ACP_LLM_API_KEY=sk-你的密钥`，
或在 IDEA 的 Run Configuration → Environment variables 中配置。

公网部署时 `public-base-url` 必须改为对外的 HTTPS 域名，否则 feed 中的图片地址与
订单 `permalink_url` 会指向 localhost，平台侧无法访问。

> 若密钥曾被提交或外泄，请立即到 DeepSeek 控制台吊销并重新生成，改配置无法追回已泄露的密钥。

## 五、平台接入

1. 启动后端（默认 8080）与前端（默认 5173）。
2. 打开平台接入页 `https://near-literacy-dts-forum.trycloudflare.com/merchant.html`
   填写小组编号、商城名称、feed 地址、结算地址、API Key、商家智能体地址、能力标签。
3. 点「测试连接」通过后提交接入。
4. 在体验入口 `https://near-literacy-dts-forum.trycloudflare.com/` 用沉浸式对话验证全链路。

四个接口共用同一把 API Key。

## 六、自测

见仓库根目录 `scripts/verify-acp.ps1`，覆盖协议层校验、四阶段全链路与错误码。
