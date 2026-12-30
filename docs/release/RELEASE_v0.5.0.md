## v0.5.0 挑战 C 全面落地：线上支付、快递配送与售后服务

| 项目 | 内容 |
| --- | --- |
| 版本号 | `v0.5.0` |
| 需求范围 | 挑战 C 12 条（C.1 支付升级 4 条 + C.2 配送升级 4 条 + C.3 售后服务升级 4 条） |
| 交付基线 | `v0.4.0`（`c77d1c7`） |
| 验收功能提交 | `da58f87`（feat(挑战C): 实现C.1线上支付、C.2线下配送与物流、C.3售后服务） |
| 修复提交 | `9959f0f`（fix(挑战C): 售后退款回写支付单，修正联调脚本与文档口径） |
| 文档提交 | `de7bc04`（评审报告与代码对齐）· `15cd380`（文档链接统一）· `9bb6b5f`（镜像构建与容器验证记录，`v0.5.0` 标签指向）· `f539c46`（保留第 5 次评审手动测试文档入口） |
| 发布日期 | 2026-12-24（功能提交 2026-11-26，第 5 次阶段性评审 2026-11-30） |
| 变更规模 | 67 个文件，+4394 / −104；新增 28 个接口、6 张表、8 个状态枚举、4 个页面 + 1 个组件 |
| Docker 镜像 | `pingxixi:0.5.0`（方案 A 单镜像，ID `8e5fb17e2e44`，521 MB，`linux/amd64`） |
| 交付物 | 源码包 + `pingxixi-0.5.0.tar`（147.1 MB，GitHub Release 附件） |

> 标签 `v0.5.0` 指向 `9bb6b5f`（含挑战 C 功能、售后退款回写修复与 Docker 验收记录）；代码已合并入 `main` / `master` / `develop`：`main` 为 `121c4d8`，`master` 为合并提交 `3106c9c`（PR #1，2026-12-30），`develop` 为合并提交 `3493902`（PR #2，2026-12-30），原 `topic/fe-dingyuecheng` 分支已随 PR 合并删除；标签之后另有文档提交 `f539c46`、`121c4d8`；代码线另含挑战 D 阶段 1 提交 `6ecc113`（2026-12-10，Agent 商品 feed / 详情），属第 6 次迭代，不计入本版本；由于镜像按该代码线构建，镜像内同时包含挑战 D 阶段 1 接口。

---

## 一、需求对照

### C.1 支付升级

| 编号 | 需求原文 | 实现要点 | 落点 | 结论 |
| --- | --- | --- | --- | --- |
| C.1.1 | 系统支持订单的线上支付 | 下单落库为 `PLACED`；发起支付创建 `CREATED` 支付单后订单转 `PENDING_PAY`；模拟确认或支付宝回调后支付单 `SUCCESS`、订单 `PAID`（同事务） | `PaymentService`、`PaymentController`、`OrderStatus` | 满足 |
| C.1.2 | 支持银行卡、信用卡支付 | `PaymentChannel` 含 `BANK_CARD`、`CREDIT_CARD`，支付单记录渠道与金额快照 | `PaymentChannel`、`Payment` | 满足 |
| C.1.3 | 支持第三方支付：支付宝、微信 | `ALIPAY`、`WECHAT` 与银行卡共用支付单模型；默认站内模拟网关，支付宝真实网关需配置密钥 | `PaymentService`、`pay/`（`MockPaymentGateway`、`AlipayGateway`、`PayProperties`） | 满足 |
| C.1.4 | 订单流程增加待支付、已支付 2 个状态 | 状态机由 6 态扩展为 8 态（新增 `PENDING_PAY`、`PAID`）；未支付订单商家不可确认；各节点记录时间 | `OrderStatus`、`OrderService`、`PaymentService` | 满足 |

### C.2 配送升级

| 编号 | 需求原文 | 实现要点 | 落点 | 结论 |
| --- | --- | --- | --- | --- |
| C.2.1 | 系统支持订单商品的线下配送 | `PREPARED` 订单登记发货后转 `SHIPPED` 并写入 `shippedAt`；发货后客户不可取消 | `OrderService#ship`、`LogisticsService` | 满足 |
| C.2.2 | 线下配送支持顺丰等优质快递 | 承运商 9 家（顺丰 / 京东 / 中通 / 圆通 / 韵达 / 申通 / 极兔 / 德邦 / EMS）；前端默认顺丰、后端未传时按顺丰兜底；运单号可留空自动生成 | `ExpressCompany`、`LogisticsService`、`OrderManage.vue` | 满足 |
| C.2.3 | 多个收货地址，支持默认地址 | 地址列表 / 新增 / 编辑 / 删除 / 设为默认；首个自动默认；唯一默认；删除或取消默认后由最早创建的一条补位；结算支持 `addressId` 并兼容手填 | `Address`、`AddressService`、`AddressController`、`Cart.vue`、`CustomerAddress.vue` | 满足 |
| C.2.4 | 查询发货后的物流状态 | 客户与卖家均可查询承运商、运单号、物流状态与轨迹；发货写「已揽收」，后续由卖家 `advance` 逐档推进 | `LogisticsTrace`、`LogisticsStatus`、`Logistics.vue` | 满足 |

### C.3 售后服务升级

| 编号 | 需求原文 | 实现要点 | 落点 | 结论 |
| --- | --- | --- | --- | --- |
| C.3.1 | 发起某件商品的售后申请 | 以 `orderItemId` 为粒度；订单须处于 `SHIPPED` 或 `COMPLETED`（完成后 7 天内）；同一明细不允许并行处理中申请，已完成过的明细不可再次申请 | `AfterSale`、`AfterSaleService#apply`、`AfterSaleType` | 满足 |
| C.3.2 | 提交含标题、描述、图片的申请单 | 前端标题 ≤100 字、描述 ≤500 字、支持多张凭证图；后端校验类型与标题必填，图片存 `/uploads` 并以逗号分隔存表、可回看 | `AfterSale`、`CustomerUploadController`、`FileStorageService`、`AfterSaleApplyDialog.vue` | 满足 |
| C.3.3 | 商家收到后线下协商 | 商家可多次回复协商内容，状态由 `PENDING` 进入 `NEGOTIATING`；记录带时间戳追加不可覆盖；无短信 / 订阅消息通知 | `AfterSaleLog`、`AfterSaleService#reply`、`AfterSaleService#message` | 满足 |
| C.3.4 | 售后结果为退货、退款 | 处理结果含退货退款 / 仅退款 / 换货 / 维修 / 驳回；仅退款立即写 `refund` 流水并回写支付单，退货退款在商家确认收货后执行退款 | `AfterSaleService#resolve`、`#receive`、`#doRefund`、`Refund` | 满足 |

---

## 二、C.1 支付升级

### 2.1 订单八状态流转

| 状态 | 含义 | 可流转到 / 可执行动作 |
| --- | --- | --- |
| `PLACED` | 客户下单，库存已扣减 | 发起支付（转 `PENDING_PAY`）/ 客户取消 / 商家取消 |
| `PENDING_PAY` | 待支付 | 支付成功（转 `PAID`）/ 客户取消 / 商家取消 |
| `PAID` | 已支付 | 商家确认（转 `CONFIRMED`）/ 客户或商家取消（支付单自动 `REFUNDED`） |
| `CONFIRMED` | 商家确认 | 备货完成（转 `PREPARED`）/ 双向取消（已支付自动退款） |
| `PREPARED` | 备货完成 | 登记发货（转 `SHIPPED`，写承运商与运单号）/ 双向取消（已支付自动退款） |
| `SHIPPED` | 已发货，客户不可再取消 | 交易完成（转 `COMPLETED`）/ 商家取消（已支付自动退款） |
| `COMPLETED` | 交易完成（终态，累计销量） | 无（可申请售后） |
| `CANCELED` | 已取消（终态，库存回滚） | 无 |

规则要点：

- 商家只能确认「已支付」订单，未支付订单在卖家端不显示「确认订单」按钮，接口层同样拒绝（「买家尚未完成支付，无法确认订单」）；
- 客户在「已发货」之前均可取消；已支付订单取消时 `PaymentService.refundByCancel` 将支付单置为 `REFUNDED`，未支付订单取消时 `CREATED` 支付单置为 `CLOSED`；
- 已支付订单再次发起支付直接拒绝（「订单已支付，请勿重复支付」）。

### 2.2 支付单模型与渠道

| 项目 | 内容 |
| --- | --- |
| 支付渠道 `PaymentChannel` | `ALIPAY`（支付宝）、`WECHAT`（微信支付）、`BANK_CARD`（银行卡）、`CREDIT_CARD`（信用卡） |
| 支付单状态 `PaymentStatus` | `CREATED` → `SUCCESS` / `FAILED` / `CLOSED` / `REFUNDED` |
| 支付单关键字段 | `paymentNo`（唯一）、`orderId / orderNo`、`customerId`、`channel`、`amount`（金额快照）、`status`、`tradeNo`、`payUrl`、`mock`、`failReason`、`paidAt`、`createdAt / updatedAt` |

- **创建支付单**：订单须属于当前客户且处于 `PLACED` / `PENDING_PAY`；创建 `CREATED` 支付单后订单由 `PLACED` 转 `PENDING_PAY`；同一订单重复发起支付时关闭旧的 `CREATED` 支付单并新建一张；
- **模拟确认**：支付单 `SUCCESS` + 交易流水号（`MOCK...`），订单转 `PAID` 并写入 `payChannel`、`paidAt`，同一事务提交；
- **模拟失败**：支付单 `FAILED` 并记录 `failReason`，订单保持待支付；
- **真实支付宝网关**：需 `mall.pay.alipay.enabled=true` 并配置商户密钥，异步通知入口 `POST /api/customer/payments/alipay/notify`（返回纯文本 `success`）；
- **两条退款路径**：
  1. 订单取消 → `PaymentService.refundByCancel`：`SUCCESS` 支付单置 `REFUNDED`，`CREATED` 支付单置 `CLOSED`；
  2. 售后退款 → `AfterSaleService.doRefund`：写 `refund` 流水后按 `refundRepository.sumAmountByOrder(orderId, SUCCESS)` 累计退款——达到支付金额时支付单置 `REFUNDED`；部分退款保留 `SUCCESS`，并在 `payment.failReason` 记录「售后退款 ¥X（售后单 AS…），累计已退 ¥… / 已付 ¥…，剩余可退 ¥…」。

### 2.3 支付主链路示例

```http
POST /api/customer/payments
Body: { "orderId": 12, "channel": "ALIPAY" }
→ paymentNo = PAY…, status = CREATED, mock = true, amount = 199.00, 订单转 PENDING_PAY

POST /api/customer/payments/{paymentNo}/confirm
→ status = SUCCESS, tradeNo = MOCK…, 订单转 PAID（payChannel=ALIPAY, paidAt 写入）
```

---

## 三、C.2 配送升级

### 3.1 收货地址簿

- 入口：`/api/customer/addresses`（列表 / 新增 / 编辑 / 删除 / 设为默认）；前端页面 `/customer/addresses`；
- 当前未设置地址数量上限；首个地址自动设为默认；设置默认时先清除其他默认；删除默认地址（或取消默认）后自动把剩余地址中最早创建的一条补位为默认；
- 注册时填写的「默认交易地点」在注册时转成第一条地址（`AddressService#initFromRegister`）；地址簿后续变更不同步回 `customer.defaultAddress`；
- 结算弹窗默认带出默认地址，可切换地址簿或手动填写；`POST /api/customer/cart/checkout` 支持 `addressId`（未传时兼容旧的手填字段），订单记录 `addressId` 与地址快照。

### 3.2 承运商与运单号

- 承运商 9 家：顺丰、京东、中通、圆通、韵达、申通、极兔、德邦、EMS（`ExpressCompany`）；
- 发货弹窗：前端默认选中顺丰，运单号可留空由系统按「承运商前缀 + 时间 + 随机数」生成（如 `JD…`、`SF…`）；
- 后端未传 `expressCompany` 时按顺丰（`SF`）兜底；
- 发货接口 `POST /api/seller/orders/{id}/ship` 接收 `{expressCompany, trackingNo}`（body 可省略）；仅 `PREPARED` 订单可发货，发货后转 `SHIPPED` 并写 `shippedAt`。

### 3.3 物流轨迹

| 物流状态 `LogisticsStatus` | 说明 |
| --- | --- |
| `COLLECTED` | 已揽收（发货时写入首条轨迹） |
| `IN_TRANSIT` | 运输中 |
| `DELIVERING` | 派送中 |
| `SIGNED` | 已签收（写入 `signedAt`） |
| `EXCEPTION` | 物流异常（预留枚举） |

- 轨迹写入 `logistics_trace` 表（`orderId`、`status`、`description`、`location`、`occurredAt`）；
- 发货即生成「已揽收」1 条轨迹，后续由卖家调用 `POST /api/seller/orders/{id}/logistics/advance` 逐档推进并追加轨迹（共 4 条到已签收）；不依赖时间自动生成，接入真实快递网关时只需替换节点生成逻辑；
- 客户 `GET /api/customer/orders/{id}/logistics`、卖家 `GET /api/seller/orders/{id}/logistics` 均可查询承运商、运单号、当前状态与轨迹；前端页面 `/logistics/:orderId`。

---

## 四、C.3 售后服务升级

### 4.1 售后类型与状态机

| 项目 | 取值 |
| --- | --- |
| 售后类型 `AfterSaleType` | `RETURN_REFUND`（退货退款）、`REFUND_ONLY`（仅退款）、`EXCHANGE`（换货）、`REPAIR`（维修） |
| 处理结果 `AfterSaleResult` | `RETURN_REFUND`、`REFUND_ONLY`、`EXCHANGE`、`REPAIR`、`REJECT`（驳回） |
| 售后状态 `AfterSaleStatus` | `PENDING`（待处理）→ `NEGOTIATING`（协商中）→ `RETURNING`（退货中）→ `COMPLETED`（已完成）；另有 `REJECTED`（已拒绝）、`CANCELED`（已撤销） |

```
待处理 ──商家回复──> 协商中 ──┬──仅退款 / 换货 / 维修──> 已完成
   │                    │      ├──退货退款──> 退货中 ──商家确认收货──> 已完成
   │                    │      └──驳回──> 已拒绝
   └──客户撤销──> 已撤销  └──客户撤销──> 已撤销
```

### 4.2 申请与协商

- 申请校验：订单必须处于 `SHIPPED` 或 `COMPLETED`；`COMPLETED` 需在交易完成后 7 天内；同一明细不允许存在并行的处理中申请，已完成过的明细不可再次申请；售后数量取订单项购买数量；
- 申请单字段：标题（前端 ≤100 字）、描述（前端 ≤500 字）、凭证图片（多张，后端未限制张数），后端校验类型与标题必填，图片以逗号分隔存表；
- 协商：商家可多次回复（`POST /api/seller/after-sales/{id}/reply`），状态由 `PENDING` 进入 `NEGOTIATING`；客户可留言（`POST /api/customer/after-sales/{id}/message`）；双方记录（角色、内容、时间）追加写入 `after_sale_log` 不可覆盖；无短信 / 订阅消息通知；
- 撤销：客户可在「待处理 / 协商中」撤销（`POST /api/customer/after-sales/{id}/cancel`），商家给出处理结果后不可撤销；退货中由商家确认收货完成。

### 4.3 处理结果与退款

- 商家登记结果 `POST /api/seller/after-sales/{id}/resolve`：`{result, refundAmount, reply}`；
- `REFUND_ONLY`（仅退款）：立即写 `refund` 流水（`SUCCESS`），回滚库存并扣减销量，回写支付单；
- `RETURN_REFUND`（退货退款）：客户先 `ship-back`（登记退货承运商与运单号），商家 `receive` 确认收货后执行退款；
- `EXCHANGE` / `REPAIR` 不产生退款；`REJECT` 状态转 `REJECTED`；
- 累计退款金额不得超过订单已付金额；每次退款按累计金额回写支付单：达到已付金额置 `REFUNDED`，部分退款保留 `SUCCESS` 并记录退款说明（含售后单号、已退金额、剩余可退金额）。

---

## 五、数据模型

| 实体 | 表名 | 关键字段 |
| --- | --- | --- |
| `Payment` | `payment` | `paymentNo`（唯一）、`orderId`、`orderNo`、`customerId`、`channel`、`amount`、`status`、`tradeNo`、`payUrl`、`mock`、`failReason`、`paidAt`、`createdAt`、`updatedAt` |
| `Refund` | `refund` | `refundNo`（唯一）、`afterSaleId`、`orderId`、`paymentNo`、`channel`、`amount`、`status`、`remark`、`refundedAt`、`createdAt` |
| `Address` | `address` | `customerId`、`receiverName`、`receiverPhone`、`region`、`detail`、`isDefault`、`createdAt`、`updatedAt` |
| `LogisticsTrace` | `logistics_trace` | `orderId`、`status`、`description`、`location`、`occurredAt` |
| `AfterSale` | `after_sale` | `afterSaleNo`（唯一）、`orderId / orderNo`、`orderItemId`、`customerId`、`productId / productName / productImage`、`itemAmount`、`quantity`、`type`、`title`、`description`、`images`、`status`、`result`、`refundAmount`、`sellerReply`、`returnExpressCompany / returnTrackingNo`、`returnShippedAt`、`appliedAt / handledAt / completedAt` |
| `AfterSaleLog` | `after_sale_log` | `afterSaleId`、`role`、`content`、`createdAt` |

订单扩展（`mall_order` 新增字段）：`addressId`、`payChannel`、`paidAt`、`expressCompany`、`trackingNo`、`logisticsStatus`、`signedAt`。`OrderView` 新增 `payable`、`payChannel`、`paidAt`、`shipping`。

---

## 六、接口清单（本版本新增 28 个）

### 6.1 支付（7 个）

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| POST | `/api/customer/payments` | 创建支付单（`{orderId, channel}`） |
| GET | `/api/customer/payments/{paymentNo}` | 查支付单 |
| GET | `/api/customer/payments?orderId={orderId}` | 按订单查流水 |
| POST | `/api/customer/payments/{paymentNo}/confirm` | 模拟支付成功 |
| POST | `/api/customer/payments/{paymentNo}/fail` | 模拟支付失败（`{reason}`） |
| POST | `/api/customer/payments/alipay/notify` | 支付宝异步通知（公共回调） |
| GET | `/api/seller/orders/{id}/payments` | 卖家查订单支付明细 |

### 6.2 地址（5 个）

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| GET | `/api/customer/addresses` | 地址列表 |
| POST | `/api/customer/addresses` | 新增地址 |
| PUT | `/api/customer/addresses/{id}` | 编辑地址 |
| DELETE | `/api/customer/addresses/{id}` | 删除地址 |
| POST | `/api/customer/addresses/{id}/default` | 设为默认 |

### 6.3 物流（3 个）

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| GET | `/api/customer/orders/{id}/logistics` | 客户查轨迹 |
| GET | `/api/seller/orders/{id}/logistics` | 卖家查轨迹 |
| POST | `/api/seller/orders/{id}/logistics/advance` | 推进物流节点 |

### 6.4 售后（13 个）

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| POST | `/api/customer/after-sales` | 提交申请（`{orderItemId, type, title, description, images}`） |
| GET | `/api/customer/after-sales` | 我的售后列表 |
| GET | `/api/customer/after-sales/order/{orderId}` | 按订单查售后 |
| GET | `/api/customer/after-sales/{id}` | 售后详情 |
| POST | `/api/customer/after-sales/{id}/message` | 留言协商 |
| POST | `/api/customer/after-sales/{id}/ship-back` | 退货寄回（`{expressCompany, trackingNo}`） |
| POST | `/api/customer/after-sales/{id}/cancel` | 撤销售后 |
| POST | `/api/customer/upload` | 上传凭证图 |
| GET | `/api/seller/after-sales` | 售后列表（分页 / 状态筛选） |
| GET | `/api/seller/after-sales/{id}` | 售后详情 |
| POST | `/api/seller/after-sales/{id}/reply` | 协商回复 |
| POST | `/api/seller/after-sales/{id}/resolve` | 登记结果（`{result, refundAmount, reply}`） |
| POST | `/api/seller/after-sales/{id}/receive` | 退货收货确认 |

订单接口变化：`POST /api/seller/orders/{id}/ship` 改为可接收 `{expressCompany, trackingNo}`（body 可省略，运单号留空自动生成）；`POST /api/customer/cart/checkout` 支持 `addressId`；`OrderView` 增加 `payable`、`payChannel`、`paidAt`、`shipping`。

鉴权沿用现有拦截器：`/api/customer/**` 校验客户 token，`/api/seller/**` 校验卖家 token，未携带返回 HTTP 401；支付宝异步通知为公共回调。

---

## 七、页面与交互

| 页面 | 路由 | 要点 |
| --- | --- | --- |
| 客户订单 | `/customer/orders` | 8 状态展示与筛选；按状态给出「去支付 / 查看物流 / 申请售后 / 取消订单」入口；售后明细入口 |
| 收银台 | `/pay/:paymentNo` | 支付宝 / 微信 / 银行卡 / 信用卡 4 类渠道；演示环境为模拟网关，可模拟支付成功与失败 |
| 收货地址 | `/customer/addresses` | 多地址卡片、默认标记、设为默认 / 编辑 / 删除；删除默认后自动补位 |
| 物流轨迹 | `/logistics/:orderId` | 承运商、运单号、当前状态与轨迹节点时间轴 |
| 我的售后 | `/customer/after-sales` | 售后单列表、状态与类型、详情（标题 / 描述 / 凭证图 / 协商记录）、撤销入口 |
| 卖家订单管理 | `/seller/orders` | 七节点进度（客户下单 → 待支付 → 已支付 → 商家确认 → 备货完成 → 开始发货 → 交易完成）；发货弹窗选承运商（默认顺丰）并填运单号；更新物流 / 取消订单 |
| 卖家售后管理 | `/seller/after-sales` | 按状态筛选；协商记录、回复客户、登记退货 / 退款结果、驳回、退货收货确认 |

改造页面 / 组件：`Cart.vue`（结算选择地址）、`CustomerOrders.vue`、`seller/OrderManage.vue`、`seller/AfterSaleManage.vue`、`SellerLayout.vue`、`router/index.js`、`utils/status.js`；新增组件 `AfterSaleApplyDialog.vue`。

页面截图见仓库 `docs/wiki/screenshots/r5/`：`01-cart-address.png` ~ `10-seller-after-sale-handle.png`（共 10 张）。

---

## 八、边界与一致性验证

| 验证项 | 实测输入 | 结果 |
| --- | --- | --- |
| 未支付订单商家确认 | `PLACED` 订单执行 `confirm` | 拒绝「买家尚未完成支付，无法确认订单」 |
| 已支付订单重复发起支付 | `PAID` 订单再次 `POST /api/customer/payments` | 拒绝「订单已支付，请勿重复支付」 |
| 取消已支付订单 | `PAID` 订单客户取消 | 订单 `CANCELED`，支付单自动 `REFUNDED` |
| 取消后发货 | `CANCELED` 订单执行 `ship` | 拒绝「仅「备货完成」的订单可开始发货」 |
| 取消后申请售后 | `CANCELED` 订单提交售后 | 拒绝「订单发货后才能申请售后」 |
| 第二个地址默认值 | 新增第二条地址 | `isDefault=false`，默认地址不变 |
| 默认地址切换 | 第二条设为默认 | 原默认取消，仅剩 1 条默认地址 |
| 删除默认地址 | 删除当前默认地址 | 剩余地址中最早创建的一条自动补位为默认 |
| 运单号留空发货 | 不传 `trackingNo` | 自动生成承运商前缀运单号（如 `JD…`） |
| 物流轨迹推进 | 发货后卖家调用 3 次 `advance` | 轨迹 1 条 `COLLECTED` → 4 条 `SIGNED`，写入 `signedAt` |
| 售后退款回写支付单 | 单件商品全额仅退款 | 支付单 `REFUNDED`，`failReason` 含售后单号 |
| 多商品部分退款 | 258 元订单先退 199 元、再退 59 元 | 首笔后支付单保留 `SUCCESS` 且记录已退 / 剩余金额；第二笔后转 `REFUNDED` |

端到端复测（2026-12-24）：`scripts/test_challenge_c.ps1` 共 45 项断言，宿主机 8081 端口与容器 18080 端口均 **45 passed / 0 failed**。

主链路实测记录：

```text
POST /api/customer/cart/checkout  { addressId:1, ... }
→ orderNo = SO…   status = PLACED   totalAmount = 199.00
POST /api/customer/payments        { orderId, channel:"ALIPAY" }
→ status = CREATED, mock = true；订单 PENDING_PAY
POST /api/customer/payments/{paymentNo}/confirm
→ status = SUCCESS, tradeNo = MOCK…；订单 PAID, payChannel = ALIPAY
POST /api/seller/orders/{id}/confirm → CONFIRMED
POST /api/seller/orders/{id}/prepare → PREPARED
POST /api/seller/orders/{id}/ship    { expressCompany:"SF", trackingNo:"SF1234567890123" }
→ SHIPPED, shipping.expressCompany = SF
GET  /api/customer/orders/{id}/logistics → COLLECTED, 1 trace
POST /api/seller/orders/{id}/logistics/advance ×3 → SIGNED, 4 traces, signedAt 写入
POST /api/seller/orders/{id}/complete → COMPLETED
POST /api/customer/after-sales { orderItemId, type:"REFUND_ONLY", title, description }
→ afterSaleNo = AS…, status = PENDING
POST /api/seller/after-sales/{id}/reply   → NEGOTIATING
POST /api/seller/after-sales/{id}/resolve { result:"REFUND_ONLY", refundAmount:199.00 }
→ COMPLETED, refund 流水 RF… 199.00, 支付单 REFUNDED（failReason 含售后单号）
```

---

## 九、构建与容器验证

| 项目 | 命令 | 结果 |
| --- | --- | --- |
| 后端 | `cd backend && mvn -o -q -DskipTests package` | 通过（退出码 0，`mall-backend-0.0.1-SNAPSHOT.jar` 48,719,578 字节） |
| 前端 | `cd frontend && npm run build` | 通过（vite 构建 9.05s，产出 `dist/`） |
| 镜像 | `docker build -t pingxixi:0.5.0 .` | 成功，镜像 ID `8e5fb17e2e44`，大小 520,876,654 字节（内容 154 MB），构建时间 2026-12-24 09:36:02 +0800 |
| 导出 | `docker save -o "D:\\pingxixi-0.5.0.tar" pingxixi:0.5.0` | `pingxixi-0.5.0.tar`，154,276,352 字节 |

镜像方案 A（单镜像）：前端 `dist` 并入后端 jar 的 `static` 目录，由 Spring Boot 统一托管，页面与 API 同端口 8080。三阶段构建：`node:22-alpine`（前端，npm 走 `registry.npmmirror.com`）→ `maven:3.9-eclipse-temurin-17`（后端，Maven 走 `maven.aliyun.com`，并入 dist 后 package）→ `eclipse-temurin:17-jre`（运行，仅拷贝 jar）。

容器验证（映射 `18080:8080` 避免与本机开发服务冲突）：

| 验证项 | 操作 | 结果 |
| --- | --- | --- |
| 容器状态 | `docker ps` | `Up`，`0.0.0.0:18080->8080/tcp` |
| 前端首页 | `GET http://localhost:18080/` | HTTP 200 |
| 商品接口 | `GET http://localhost:18080/api/products` | HTTP 200，`code=0` |
| 挑战 C 全链路 | `scripts/test_challenge_c.ps1 -base http://localhost:18080/api` | **45 passed, 0 failed** |
| 挑战 D 阶段 1 | `GET /api/agent/feed?page=1&size=1` + Bearer | HTTP 200，返回商品 feed JSON |
| 清理 | `docker rm -f pingxixi-test-050` | 测试容器已删除，镜像保留 |

---

## 十、交付物

| 成果物 | 位置 |
| --- | --- |
| 源码包 | Source code (zip / tar.gz)，本页底部自动生成 |
| 验收基线源码 zip | `https://github.com/kaskk345/pingxixi-online-shoppingplatform/archive/refs/tags/v0.5.0.zip`（标签 `v0.5.0` 指向 `9bb6b5f`） |
| Docker 镜像 tar | [`pingxixi-0.5.0.tar`](https://github.com/kaskk345/pingxixi-online-shoppingplatform/releases/download/v0.5.0/pingxixi-0.5.0.tar)，147.1 MB（Release v0.5.0 附件） |
| 镜像 ID | `sha256:8e5fb17e2e44f036ce538e72384d51356b3ba3f97316761784921a9369458f8a` |
| tar SHA-256 | `EDFB63D58C68B1EDDE66E26B8783DAA91E3F3726E30157B8B65E1CDA5EF665F2` |
| 镜像平台 / 大小 | `linux/amd64` / 520,876,654 字节（约 521 MB 磁盘占用，内容 154 MB） |
| Release 页 | `https://github.com/kaskk345/pingxixi-online-shoppingplatform/releases/tag/v0.5.0` |

导入运行：

```bash
docker load -i pingxixi-0.5.0.tar
docker run -p 8080:8080 pingxixi:0.5.0
# 访问 http://localhost:8080（买家端 / 卖家后台 / API 同端口）
```

> 注意：镜像由已合并入 `main` / `master` / `develop` 的代码线构建（源码基线 `9959f0f`，与标签 `v0.5.0` 指向的 `9bb6b5f` 源码一致，后者仅多一条验收文档记录），除挑战 C 外还包含挑战 D 阶段 1 提交 `6ecc113`（Agent 商品 feed / 详情接口），该提交已随分支合并进入 `main` / `master` / `develop`。

---

## 十一、已知待完善与后续计划

| 类别 | 内容 | 计划 |
| --- | --- | --- |
| 支付网关 | 默认站内模拟支付，未接真实支付宝 / 微信商户号，无异步对账 | 课程环境满足演示；后续接沙箱并补回调验签 |
| 物流网关 | 轨迹由卖家逐档推进生成，未接真实快递网关 | 已预留替换点，接真实接口后改为订阅推送 |
| 未支付超时 | 待支付订单不会自动超时关闭 | 下一迭代加定时任务（默认 30 分钟）自动取消并释放库存 |
| 售后通知 | 协商回复仅站内留痕，无短信 / 订阅消息触达 | 与后续通知能力合并实现 |
| 资金流 | 退款仅写 `refund` 流水并回写支付单状态，无真实资金流水 | 与支付网关对账一并补齐 |
| 地址粒度 | 详细地址为单行文本，无省市区级联与地址校验；地址数量未设上限；后端承运商缺失时按 `SF` 兜底 | 引入行政区划数据与地址标准化，补强参数校验 |
| 自动化覆盖 | 挑战 C 已由 `scripts/test_challenge_c.ps1` 覆盖（45 项）；`verify-api.ps1` 仍为 27 项（基线 / 挑战 A 口径），挑战 B 无独立断言脚本 | 统一回归脚本，补充挑战 B / D 断言 |
| 录屏 | 本版本未录制演示视频 | 下一迭代补 |

---

## 十二、分工

| 成员 | 承担工作 | 主要产物 |
| --- | --- | --- |
| 王则凯（后端①） | 支付单模型 / Repository 与支付流水查询；支付渠道枚举与订单状态机（待支付 / 已支付）改造；取消订单 / 售后退款的支付联动；支付边界用例联调 | `Payment`、`PaymentRepository`、`PaymentService`、`PaymentChannel`、`PaymentStatus`、`OrderStatus` |
| 方浩昱（后端②） | 收货地址簿与默认地址规则；发货登记（承运商 / 运单号）与物流轨迹生成；售后申请单模型与状态流转；C 组接口实测与缺陷修复 | `Address`、`AddressService`、`LogisticsService`、`AfterSale`、`AfterSaleService` |
| 丁月诚（前端） | 客户订单页支付 / 物流 / 售后入口；收货地址管理页与购物车结算选择；我的售后页；卖家发货弹窗与售后管理页 | `CustomerOrders.vue`、`CustomerAddress.vue`、`CustomerAfterSale.vue`、`Cart.vue`、`OrderManage.vue`、`AfterSaleManage.vue`、`status.js` |
| 戴英杰（测试） | 支付边界（未支付不可确认、重复支付、取消退款）；地址默认切换与删除顺延；发货校验与物流节点；售后状态边界、退款到账与 A/B 回归；`test_challenge_c.ps1` | 评审报告第四章实测表、回归用例清单、`scripts/test_challenge_c.ps1` |
| 何易（文档 / 组长） | C 组 12 条需求拆解与验收标准对齐；第 5 次评审报告与讲述版 PPT；Wiki 首页 / 需求 C 整理稿 / README 同步；回归口径确认与评审结论汇总 | 评审报告、`docs/media/第五周_第五次评审_讲述版.pptx/.pdf`、Wiki 首页、`需求C_更新内容整理.md` |

---

## 十三、相关文档

- 第 5 次成果验收：https://github.com/kaskk345/pingxixi-online-shoppingplatform/wiki/第5次成果验收
- 第 5 次阶段性评审报告：https://github.com/kaskk345/pingxixi-online-shoppingplatform/wiki/第5次阶段性评审报告
- 第 5 次评审手动测试文档：https://github.com/kaskk345/pingxixi-online-shoppingplatform/wiki/第5次评审手动测试文档
- 需求 C 升级 · 更新内容整理：https://github.com/kaskk345/pingxixi-online-shoppingplatform/wiki/需求C_更新内容整理
- 需求规格说明书：https://github.com/kaskk345/pingxixi-online-shoppingplatform/blob/main/docs/wiki/需求规格说明书.md
- 测试用例与运行说明：https://github.com/kaskk345/pingxixi-online-shoppingplatform/blob/main/docs/wiki/测试用例与运行说明.md
- 产品订单（Product Backlog）：https://github.com/kaskk345/pingxixi-online-shoppingplatform/blob/main/产品订单_ProductBacklog.md
- 冲刺订单（Sprint Backlog）：https://github.com/kaskk345/pingxixi-online-shoppingplatform/blob/main/冲刺订单_SprintBacklog.md
- 构建部署与接入说明：https://github.com/kaskk345/pingxixi-online-shoppingplatform/blob/main/docs/wiki/构建部署与接入说明.md
- 讲述版 PPT（13 页）：https://github.com/kaskk345/pingxixi-online-shoppingplatform/blob/main/docs/media/第五周_第五次评审_讲述版.pptx
- 上一版本发布说明：`docs/release/RELEASE_v0.4.0.md`
