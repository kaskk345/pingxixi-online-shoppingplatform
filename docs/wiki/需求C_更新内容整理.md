# 需求 C 升级 · 更新内容整理

> 本文按挑战需求 C 的 12 条需求逐项整理「需求 → 实现 → 接口 → 实测 → 代码落点」，与《第 5 次阶段性评审报告》配套使用。

## 0. 总览

| 组 | 主题 | 条目 | 新增表 | 新增接口 |
| --- | --- | --- | --- | --- |
| C.1 | 支付升级 | 4 | `payment`、`refund` | 7 |
| C.2 | 配送升级 | 4 | `address`、`logistics_trace`（订单扩展物流字段） | 8 |
| C.3 | 售后服务升级 | 4 | `after_sale`、`after_sale_log` | 13 |

验证方式：

```bash
# 1. 启动后端（H2 内存库，自动建表 + 种子数据）
cd backend && mvn spring-boot:run

# 2. 启动前端
cd frontend && npm install && npm run dev

# 3. 接口自检（多商品 + 挑战 A 口径，27 项断言）
powershell -ExecutionPolicy Bypass -File scripts/verify-api.ps1

# 4. 挑战 C 接口联调（支付 / 配送 / 售后，45 项断言）
powershell -ExecutionPolicy Bypass -File scripts/test_challenge_c.ps1
```

---

## 1. C.1 支付升级

### C.1.1 系统支持订单的线上支付

- **实现**：下单落库为 `PLACED`（客户下单），不创建支付单；客户在订单列表点「去支付」，选择渠道后调用支付接口创建 `CREATED` 支付单，订单转 `PENDING_PAY`；模拟网关确认后支付单 `SUCCESS`、订单 `PAID`。
- **接口**：
  - `POST /api/customer/payments`（body：`{orderId, channel}`，创建支付单）
  - `GET /api/customer/payments/{paymentNo}`（查支付单）
  - `GET /api/customer/payments?orderId={orderId}`（按订单查流水）
  - `POST /api/customer/payments/{paymentNo}/confirm`（模拟支付成功）
  - `POST /api/customer/payments/{paymentNo}/fail`（body：`{reason}`，模拟支付失败）
- **实测**：下单后订单为 `PLACED`；创建支付单后订单转 `PENDING_PAY`、支付单 `CREATED`；模拟确认后支付单 `SUCCESS`、订单 `PAID`；已支付订单再次发起支付返回「订单已支付，请勿重复支付」。
- **代码落点**：`entity/Payment`、`repository/PaymentRepository`、`service/PaymentService#create/confirmMock`、`controller/PaymentController`、`frontend/src/views/CustomerOrders.vue`。

### C.1.2 支持银行卡、信用卡支付

- **实现**：`PaymentChannel` 枚举含 `BANK_CARD`（银行卡）、`CREDIT_CARD`（信用卡），支付单记录渠道与金额快照。
- **接口**：与 C.1.1 共用支付接口，`channel` 传 `BANK_CARD` / `CREDIT_CARD`。
- **实测**：两类渠道均可完成支付，支付单 `channel`、`channelLabel` 正确回显。
- **代码落点**：`entity/enums/PaymentChannel`、`PaymentService#create/confirmMock`、`frontend/src/utils/status.js`（渠道文案）。

### C.1.3 支持第三方支付：支付宝、微信

- **实现**：`ALIPAY`、`WECHAT` 与银行卡共用同一支付单与订单状态机，仅渠道编码不同。
- **接口**：同 C.1.1。
- **实测**：支付宝 / 微信支付模拟确认后返回交易流水号（`MOCK` + 支付流水号），订单 `payChannel` 正确；默认走站内模拟网关，支付宝真实网关需配置 `mall.pay.alipay.enabled=true` 与密钥。
- **代码落点**：`entity/enums/PaymentChannel`、`PaymentService#create/confirmMock`、`PaymentController`、`pay/`（`MockPaymentGateway` / `AlipayGateway`）。

### C.1.4 订单流程增加「待支付」「已支付」两个状态

- **实现**：`OrderStatus` 由 6 个扩为 8 个：
  `PLACED → PENDING_PAY → PAID → CONFIRMED → PREPARED → SHIPPED → COMPLETED`，另有 `CANCELED`。
- **规则**：
  - 商家仅可确认「已支付」订单（接口与前端按钮双重限制）；
  - 客户在「已发货」之前均可取消；已支付订单取消时自动退款；
  - 每个节点写入时间（`paidAt`、`confirmedAt`、`preparedAt`、`shippedAt`、`completedAt`、`canceledAt`）。
- **接口**：`GET /api/customer/orders`、`GET /api/seller/orders`（`OrderView` 返回 `status`、`statusLabel`、`payable`、`payChannel`、`paidAt`、`shipping`）。
- **实测**：未支付订单调用确认接口被拒绝；完整流转到「已完成」后不可取消。
- **代码落点**：`entity/enums/OrderStatus`、`entity/Order`、`dto/OrderView`、`service/OrderService`、`frontend/src/utils/status.js`。

---

## 2. C.2 配送升级

### C.2.1 系统支持订单商品的线下配送

- **实现**：「已发货」为独立履约节点；发货写入 `shippedAt`，此后客户取消被拒绝。
- **接口**：`POST /api/seller/orders/{id}/ship`（body：`{expressCompany, trackingNo}`，body 可省略）。
- **实测**：状态 `PREPARED` 时才可发货；发货后客户取消返回「订单已开始发货，无法取消」。
- **代码落点**：`OrderService#ship`、`SellerOrderController`、`OrderManage.vue`（发货弹窗）。

### C.2.2 线下配送支持顺丰等优质快递

- **实现**：`ExpressCompany` 枚举共 9 家：顺丰速运 SF、京东物流 JD、中通快递 ZTO、圆通速递 YTO、韵达速递 YUNDA、申通快递 STO、极兔速递 JTSD、德邦快递 DBL、中国邮政 EMS；前端发货弹窗须选择承运商（默认选中顺丰），后端在未传来承运商时按顺丰兜底；运单号留空则由系统按「承运商前缀 + 时间 + 随机数」生成。
- **接口**：承运商字典内置于前端 `utils/status.js`（`expressCompanies`），服务端无独立元数据接口；发货复用 `POST /api/seller/orders/{id}/ship`。
- **实测**：未选承运商时发货被拒绝；运单号留空时按规则自动生成并写入订单，物流页正常显示。
- **代码落点**：`entity/enums/ExpressCompany`、`OrderService#ship`、`OrderManage.vue`。

### C.2.3 多个收货地址，支持默认地址

- **实现**：支持维护多个收货地址（当前未设置数量上限）；首个地址自动默认；设置默认时清除其他默认；删除默认地址（或取消默认）后，由剩余地址中最早创建的一条自动补位；注册时填写的「默认交易地点」在注册时转为第一条地址，后续地址簿变更不同步回客户档案的 `defaultAddress`。
- **接口**：`GET /api/customer/addresses`、`POST /api/customer/addresses`、`PUT /api/customer/addresses/{id}`、`DELETE /api/customer/addresses/{id}`、`POST /api/customer/addresses/{id}/default`；下单 `POST /api/customer/cart/checkout` 支持 `addressId`。
- **实测**：种子数据含 1 条默认地址；新增第二条非默认地址并设为默认后仅一条默认；删除当前默认后剩余地址自动恢复默认；结算弹窗默认选中默认地址并可切换。
- **代码落点**：`entity/Address`、`repository/AddressRepository`、`service/AddressService`、`controller/AddressController`、`CustomerAddress.vue`、`Cart.vue`。

### C.2.4 查询发货后的物流状态

- **实现**：`LogisticsService` 返回承运商、运单号、当前状态与轨迹节点（已揽收 → 运输中 → 派送中 → 已签收）；客户与卖家均可查询。
- **接口**：`GET /api/customer/orders/{id}/logistics`、`GET /api/seller/orders/{id}/logistics`、`POST /api/seller/orders/{id}/logistics/advance`（逐档推进轨迹）。
- **实测**：刚发货返回「已揽收」；交易完成后返回四个节点与「已签收」；未发货订单返回明确提示。
- **代码落点**：`service/LogisticsService`、`dto/LogisticsView`、`CustomerOrders.vue`、`OrderManage.vue`。
- **说明**：课程环境不接真实快递网关，轨迹由卖家调用 `logistics/advance` 逐档推进时生成并落库，未接定时自动推进；接入点已在代码注释标出。

---

## 3. C.3 售后服务升级

### C.3.1 发起某件商品的售后申请

- **实现**：售后单关联 `orderId + orderItemId`；仅订单处于开始发货 / 交易完成时（交易完成后 7 天内）可申请；同一明细不允许同时存在多条进行中申请，已完成过的明细不可再次申请；售后数量取该订单明细的购买数量。
- **接口**：`POST /api/customer/after-sales`（body：`{orderItemId, type, title, description, images}`）；查询侧 `GET /api/customer/after-sales`、`GET /api/customer/after-sales/order/{orderId}`、`GET /api/customer/after-sales/{id}`。
- **实测**：非本人订单、非本单明细、重复申请、未发货 / 已取消订单申请均被拒绝；正常申请生成 `AS` 开头售后单号。
- **代码落点**：`entity/AfterSale`、`repository/AfterSaleRepository`、`service/AfterSaleService#submit`、`CustomerAfterSaleController`。

### C.3.2 提交含标题、描述、图片的申请单

- **实现**：前端表单要求标题（≤100 字）、描述（≤500 字）并支持上传多张凭证图片；后端校验售后类型与标题必填，描述选填，图片通过客户上传接口写入 `/uploads`，以逗号分隔存表；后端未限制图片张数。
- **接口**：`POST /api/customer/upload`（multipart）、`POST /api/customer/after-sales`。
- **实测**：上传返回 `/uploads/xxx.png`，售后详情可回看图片；标题为空时被后端拒绝。
- **代码落点**：`service/FileStorageService`、`CustomerUploadController`、`AfterSaleApplyDialog.vue`、`CustomerAfterSale.vue`。

### C.3.3 商家收到申请后线下协商

- **实现**：商家可多次回复协商内容，状态进入「协商中」；协商记录追加写入 `after_sale_log`（角色、内容、时间），不可覆盖。
- **接口**：`POST /api/seller/after-sales/{id}/reply`（body：`{content}`）、`GET /api/seller/after-sales/{id}`；客户侧留言 `POST /api/customer/after-sales/{id}/message`（body：`{content}`）。
- **实测**：回复后状态 `NEGOTIATING`，客户「我的售后」可见完整协商记录；已结束的申请不可再回复。
- **代码落点**：`AfterSaleService#replyBySeller`、`SellerAfterSaleController`、`AfterSaleManage.vue`、`CustomerAfterSale.vue`。

### C.3.4 售后服务结果为退货、退款

- **实现**：商家登记处理结果 `AfterSaleResult`：`RETURN_REFUND` 退货退款、`REFUND_ONLY` 仅退款、`EXCHANGE` 换货、`REPAIR` 维修、`REJECT` 驳回；仅退款立即写 `refund` 流水并回写支付单，退货退款转入 `RETURNING` 等客户寄回、商家确认收货后执行退款；换货 / 维修不产生退款；客户可在「待处理 / 协商中」撤销。
- **支付单回写**：`AfterSaleService.doRefund` 按订单累计成功退款金额判断——达到支付金额时支付单置 `REFUNDED`，部分退款保留 `SUCCESS` 并在 `failReason` 记录已退 / 剩余金额与售后单号；退款同时回滚库存、扣减销量。
- **接口**：`POST /api/seller/after-sales/{id}/resolve`（body：`{result, refundAmount, reply}`）、`POST /api/seller/after-sales/{id}/receive`（退货收货确认）、`POST /api/customer/after-sales/{id}/cancel`、`POST /api/customer/after-sales/{id}/ship-back`（body：`{expressCompany, trackingNo}`）。
- **实测**：仅退款登记后售后单 `COMPLETED`、新增 `refund` 流水、累计退满时支付单 `REFUNDED` 且 `failReason` 含售后单号；多商品订单先退其中一件时支付单保持 `SUCCESS` 并记录剩余可退金额，第二件退完后转 `REFUNDED`；退货退款转入 `RETURNING`；驳回后售后单 `REJECTED` 且客户不可撤销。
- **代码落点**：`entity/enums/AfterSaleType`、`AfterSaleStatus`、`AfterSaleResult`、`AfterSaleService#resolveBySeller/receiveBySeller/doRefund`、`PaymentService#refundByCancel`。

---

## 4. 数据模型索引

| 表 | 关键字段 | 说明 |
| --- | --- | --- |
| `payment` | `paymentNo`、`orderId`、`orderNo`、`customerId`、`channel`、`amount`、`status`、`tradeNo`、`payUrl`、`mock`、`failReason`、`paidAt`、`createdAt`、`updatedAt` | 一个订单可多次发起支付（旧 `CREATED` 自动关闭）；售后部分退款保留 `SUCCESS` 并在 `failReason` 记录说明，累计退满置 `REFUNDED` |
| `refund` | `refundNo`、`afterSaleId`、`orderId`、`paymentNo`、`channel`、`amount`、`status`、`remark`、`refundedAt` | 每次售后退款写一条独立流水，与取消订单整单退款区分 |
| `address` | `customerId`、`receiverName`、`receiverPhone`、`region`、`detail`、`isDefault` | 可维护多个地址（未设上限），唯一默认地址，删除默认后由最早一条补位 |
| `after_sale` | `afterSaleNo`、`orderId`、`orderNo`、`orderItemId`、`type`、`title`、`description`、`images`、`status`、`result`、`refundAmount`、`sellerReply`、`returnExpressCompany`、`returnTrackingNo` | 售后申请、协商、寄回与结果全留痕 |
| `after_sale_log` | `afterSaleId`、`role`、`content`、`createdAt` | 协商与操作日志按时间追加 |
| `logistics_trace` | `orderId`、`status`、`description`、`location`、`occurredAt` | 物流轨迹节点，按时间正序 |
| `mall_order`（扩展） | `payChannel`、`paidAt`、`expressCompany`、`trackingNo`、`logisticsStatus`、`signedAt` | 支付与物流信息冗余到订单，便于列表展示 |

## 5. 回归与已知限制

- **回归**：挑战 A（多商品、分类、意向排队）与挑战 B（购物车、收藏、订单取消）接口与页面均可用；
- **已知限制**：
  1. 支付为模拟网关，无真实商户号、异步回调与对账；
  2. 物流轨迹为模拟生成，未接快递 100 / 顺丰丰桥；
  3. 待支付订单无超时自动关闭；
  4. 售后协商无短信 / 订阅消息通知；
  5. 退款仅写 `refund` 流水并回写支付单状态，无真实资金流；
  6. 地址为单行文本，无省市区级联。
