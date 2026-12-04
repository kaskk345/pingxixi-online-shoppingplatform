# 需求 C 升级 · 更新内容整理

> 本文按挑战需求 C 的 12 条需求逐项整理「需求 → 实现 → 接口 → 实测 → 代码落点」，与《第 5 次阶段性评审报告》配套使用。

## 0. 总览

| 组 | 主题 | 条目 | 新增表 | 新增接口 |
| --- | --- | --- | --- | --- |
| C.1 | 支付升级 | 4 | `payment` | 5 |
| C.2 | 配送升级 | 4 | `customer_address`（订单扩展物流字段） | 9 |
| C.3 | 售后服务升级 | 4 | `after_sale_request` | 9 |

验证方式：

```bash
# 1. 启动后端（H2 内存库，自动建表 + 种子数据）
cd backend && mvn spring-boot:run

# 2. 启动前端
cd frontend && npm install && npm run dev

# 3. 端到端联调（13 项用例，含 4 项负向）
powershell -ExecutionPolicy Bypass -File scripts/test_challenge_c.ps1
# 预期输出：ALL CHECKS PASSED
```

---

## 1. C.1 支付升级

### C.1.1 系统支持订单的线上支付

- **实现**：下单事务内创建待支付支付单（`PaymentService.createPending`）；客户在订单列表点「去支付」，选择渠道后调用支付接口，模拟网关返回成功并推进订单。
- **接口**：
  - `GET /api/customer/payments/channels`
  - `GET /api/customer/payments/orders/{orderId}`
  - `POST /api/customer/payments/orders/{orderId}/pay`（body：`{channel}`）
- **实测**：下单 → 未支付时订单为 `PENDING_PAYMENT`；支付后支付单 `SUCCESS`、订单 `PAID`；再次支付返回「订单已支付，请勿重复付款」。
- **代码落点**：`entity/Payment`、`repository/PaymentRepository`、`service/PaymentService`、`controller/CustomerPaymentController`、`frontend/src/views/CustomerOrders.vue`。

### C.1.2 支持银行卡、信用卡支付

- **实现**：`PaymentChannel` 枚举含 `BANK_CARD`（银行卡）、`CREDIT_CARD`（信用卡），支付单记录渠道与金额快照。
- **接口**：与 C.1.1 共用支付接口，`channel` 传 `BANK_CARD` / `CREDIT_CARD`。
- **实测**：两类渠道均可完成支付，支付单 `channel`、`channelLabel` 正确回显。
- **代码落点**：`entity/enums/PaymentChannel`、`PaymentService#pay`、`frontend/src/utils/status.js`（渠道文案）。

### C.1.3 支持第三方支付：支付宝、微信

- **实现**：`ALIPAY`、`WECHAT` 与银行卡共用同一支付单与订单状态机，仅渠道编码不同。
- **接口**：同 C.1.1。
- **实测**：支付宝 / 微信支付均返回模拟交易流水号（`TRADE` + 时间 + 随机数），订单 `payChannel` 正确。
- **代码落点**：`entity/enums/PaymentChannel`、`PaymentService#pay`、`CustomerPaymentController`。

### C.1.4 订单流程增加「待支付」「已支付」两个状态

- **实现**：`OrderStatus` 由 6 个扩为 7 个：
  `PENDING_PAYMENT → PAID → CONFIRMED → PREPARED → SHIPPED → COMPLETED`，另有 `CANCELED`。
- **规则**：
  - 商家仅可确认「已支付」订单（接口与前端按钮双重限制）；
  - 客户在「已发货」之前均可取消；已支付订单取消时自动退款；
  - 每个节点写入时间（`paidAt`、`confirmedAt`、`preparedAt`、`shippedAt`、`completedAt`、`canceledAt`）。
- **接口**：`GET /api/customer/orders`、`GET /api/seller/orders`（返回 `status`、`statusLabel`、`payable`、`afterSaleAllowed`）。
- **实测**：未支付订单调用确认接口被拒绝；完整流转到「已完成」后不可取消。
- **代码落点**：`entity/enums/OrderStatus`、`entity/Order`、`dto/OrderView`、`service/OrderService`、`frontend/src/utils/status.js`。

---

## 2. C.2 配送升级

### C.2.1 系统支持订单商品的线下配送

- **实现**：「已发货」为独立履约节点；发货写入 `shippedAt`，此后客户取消被拒绝。
- **接口**：`POST /api/seller/orders/{id}/ship`（body：`{company, trackingNo}`）。
- **实测**：状态 `PREPARED` 时才可发货；发货后客户取消返回「订单已开始发货，无法取消」。
- **代码落点**：`OrderService#ship`、`SellerOrderController`、`OrderManage.vue`（发货弹窗）。

### C.2.2 线下配送支持顺丰等优质快递

- **实现**：`LogisticsCompany` 枚举：顺丰速运、京东物流、圆通速递、中通快递、韵达速递、EMS；发货必须选择承运商并填写运单号。
- **接口**：`GET /api/customer/orders/meta/logistics-companies`（承运商下拉数据）、`GET /api/seller/orders/meta/logistics-companies`。
- **实测**：未选承运商或运单号 < 6 位时拒绝发货；正常发货写入承运商与运单号。
- **代码落点**：`entity/enums/LogisticsCompany`、`OrderService#ship`、`OrderManage.vue`。

### C.2.3 多个收货地址，支持默认地址

- **实现**：地址簿最多 10 条；首个地址自动默认；设置默认时清除其他默认；删除默认地址后最新一条自动顺延；默认地址同步到客户档案的 `defaultAddress`。
- **接口**：地址 CRUD + `POST /api/customer/addresses/{id}/default`；下单 `POST /api/customer/cart/checkout` 支持 `addressId`。
- **实测**：地址列表 2 条（1 条默认）；删除默认后另一条自动变默认；结算弹窗默认选中默认地址并可切换。
- **代码落点**：`entity/CustomerAddress`、`repository/CustomerAddressRepository`、`service/AddressService`、`controller/CustomerAddressController`、`CustomerAddresses.vue`、`Cart.vue`。

### C.2.4 查询发货后的物流状态

- **实现**：`LogisticsService` 返回承运商、运单号、当前状态与轨迹节点（已揽收 → 运输中 → 派送中 → 已签收）；客户与卖家均可查询。
- **接口**：`GET /api/customer/orders/{id}/logistics`、`GET /api/seller/orders/{id}/logistics`。
- **实测**：刚发货返回「已揽收」；交易完成后返回四个节点与「已签收」；未发货订单返回明确提示。
- **代码落点**：`service/LogisticsService`、`dto/LogisticsView`、`CustomerOrders.vue`、`OrderManage.vue`。
- **说明**：课程环境不接真实快递网关，轨迹按「发货时间 + 订单状态」模拟生成，接入点已在代码注释标出。

---

## 3. C.3 售后服务升级

### C.3.1 发起某件商品的售后申请

- **实现**：售后单关联 `orderId + orderItemId`；仅已支付且未取消的订单可申请；同一明细不允许同时存在多条处理中申请；数量不得超过购买数量。
- **接口**：`POST /api/customer/after-sales`（body：`orderId`、`orderItemId`、`type`、`quantity`、`title`、`description`、`images`）。
- **实测**：非本人订单、非本单明细、重复申请、数量超限均被拒绝；正常申请生成 `AS` 开头售后单号。
- **代码落点**：`entity/AfterSaleRequest`、`repository/AfterSaleRequestRepository`、`service/AfterSaleService#create`、`CustomerAfterSaleController`。

### C.3.2 提交含标题、描述、图片的申请单

- **实现**：标题必填（≤100 字）、描述必填（≤1000 字）、最多 3 张图片；图片通过客户上传接口写入 `/uploads`，以逗号分隔存表。
- **接口**：`POST /api/customer/upload`（multipart）、`POST /api/customer/after-sales`。
- **实测**：上传返回 `/uploads/xxx.png`，售后详情可回看图片；超出限制时前端阻止提交。
- **代码落点**：`service/FileStorageService`、`CustomerController#upload`、`CustomerOrders.vue`（售后弹窗）、`AfterSales.vue`。

### C.3.3 商家收到申请后线下协商

- **实现**：商家可多次回复协商内容，状态进入「协商中」；记录按 `[时间] 内容` 追加，不可覆盖；`repliedAt` 记录最近回复时间。
- **接口**：`POST /api/seller/after-sales/{id}/reply`（body：`{content}`）、`GET /api/seller/after-sales/{id}`。
- **实测**：回复后状态 `NEGOTIATING`，客户「我的售后」可见完整协商记录；已处理完成的申请不可再回复。
- **代码落点**：`AfterSaleService#reply`、`SellerAfterSaleController`、`AfterSaleManage.vue`、`AfterSales.vue`。

### C.3.4 售后服务结果为退货、退款

- **实现**：商家登记处理结果 `RETURN`（退货）/ `REFUND`（退款），或驳回；退款时自动把对应支付单置为「已退款」（幂等）；客户可在处理完成前撤销。
- **接口**：`POST /api/seller/after-sales/{id}/resolve`（body：`{resultType, remark}`）、`POST /api/seller/after-sales/{id}/reject`、`POST /api/customer/after-sales/{id}/cancel`。
- **实测**：登记退款后售后单 `RESOLVED`、结果「退款」，支付单状态变为 `REFUNDED` 且退款说明含售后单号；驳回后客户不可撤销。
- **代码落点**：`entity/enums/AfterSaleType`、`AfterSaleStatus`、`AfterSaleService#resolve/reject/cancel`、`PaymentService#refundIfPaid`。

---

## 4. 数据模型索引

| 表 | 关键字段 | 说明 |
| --- | --- | --- |
| `payment` | `paymentNo`、`orderId`、`amount`、`channel`、`status`、`tradeNo`、`paidAt`、`refundedAt` | 一个订单一张有效支付单，退款保留流水 |
| `customer_address` | `customerId`、`receiverName`、`phone`、`address`、`tag`、`defaultFlag` | 单客户最多 10 条，唯一默认地址 |
| `after_sale_request` | `requestNo`、`orderId`、`orderItemId`、`apply_type`、`title`、`description`、`images`、`status`、`resultType`、`sellerReply` | 售后申请、协商与结果全留痕 |
| `mall_order`（扩展） | `payChannel`、`paidAt`、`logisticsCompany`、`trackingNo` | 支付与物流信息冗余到订单，便于列表展示 |

## 5. 回归与已知限制

- **回归**：挑战 A（多商品、分类、意向排队）与挑战 B（购物车、收藏、订单取消）接口与页面均可用；
- **已知限制**：
  1. 支付为模拟网关，无真实商户号、异步回调与对账；
  2. 物流轨迹为模拟生成，未接快递 100 / 顺丰丰桥；
  3. 待支付订单无超时自动关闭；
  4. 售后协商无短信 / 订阅消息通知；
  5. 退款仅改支付单状态，无真实资金流；
  6. 地址为单行文本，无省市区级联。
