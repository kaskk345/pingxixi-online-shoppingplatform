# 在线购物系统（挑战升级）

> 一个小众定制商品的直销系统。**基线**为「单品单卖」：全站在售商品**有且仅有一件**，卖出后再制作下一件；只有一个卖家；买家**无需注册**，购买时才填写用户信息；交易在**线下**完成；交易前商品**冻结**，成功则撤下、失败则恢复上线。
>
> **当前版本已完成挑战需求 A、B、C**：A 组支持多商品同时发布、两级分类、库存与库存归零自动下架、浏览 + 搜索、客户注册与历史下单；B 组实现订单五节点履约流转与购物车/收藏预选；C 组新增**在线支付**（银行卡 / 信用卡 / 支付宝 / 微信支付）、**快递配送**（顺丰等承运商、多收货地址、物流轨迹查询）与**售后服务**（按单件商品申请、问题图片、协商、退货 / 退款）。

## 项目概览

- 项目类型：软件工程课程设计（Scrum 迭代式增量开发）
- 开发方式：Scrum，2 周一个 Sprint
- 基线需求（MVP）：单品单卖、单一卖家、无注册、线下交易、交易前冻结（成功撤下 / 失败恢复）、卖家后台
- 升级方向：商品 / 价格 / 营销 / 客户 / 订单 / 评价 / 库存 / 商家 / 配送 / 权限 / 支付管理，以及微信小程序端

## 业务特色（本项目挑战点）

| 特色 | 设计挑战 |
| --- | --- |
| 单品单卖（在售商品恒为 0 或 1 件） | 商品状态机（在售/冻结/售出/制作中）严格唯一 |
| 无注册，购买时才填信息 | 无账号体系下的身份识别与防刷单 |
| 线下交易 | 无在线支付流水，交易结果依赖卖家登记，需可追溯 |
| 交易前冻结商品 | 冻结/恢复的并发控制与超时自动释放 |

## Agent+ 智能体接入（ACP 协议）

在原有 Web 商城之上**增量**提供一套 ACP（Agentic Commerce Protocol）兼容接口，
让人和 AI 助手都能在同一套商品、库存、订单上完成购物。原有页面与业务逻辑不做改动。

| 阶段 | 能力 | 端点 |
| --- | --- | --- |
| 1 | 商品发现 | `GET /api/agent/feed`、`GET /.well-known/acp.json` |
| 2 | 购物车 | `POST /carts`、`GET/PUT /carts/{id}`、`POST /carts/{id}/cancel`、`POST /carts/import` |
| 3 | 结算下单 | `POST /checkout_sessions`、`GET/POST /checkout_sessions/{id}`、`POST /{id}/complete`、`POST /{id}/cancel` |
| 4 | 商家智能体 | `POST /api/agent/chat`（接入 DeepSeek，未配密钥时自动降级为规则回答） |

统一约定：`Authorization: Bearer <key>`、`API-Version: 2026-11-19`、POST 均带 `Idempotency-Key`、
金额一律整数「分」、错误对象 `{type,code,message,param}`。

- 详细协议说明与配置项见 [docs/ACP-智能体接入说明.md](docs/ACP-智能体接入说明.md)
- 一键自测：`powershell -NoProfile -ExecutionPolicy Bypass -File scripts\verify-acp.ps1`
- 顾客户口：手机号 + 验证码登录（`/api/customer/send-code`、`/api/customer/login-by-phone`），
  智能体对话下单时用手机号隐形建号，顾客登录同一号码即可看到订单并完成支付

## 本轮升级（C.1 支付 / C.2 配送 / C.3 售后服务）

### C.1 支付升级

- 订单状态机新增 **待支付、已支付**：`待支付 → 已支付 → 商家确认 → 备货完成 → 已发货 → 已完成`，另有「已取消」终态；
- 下单即生成待支付支付单，客户在订单列表选择渠道完成付款；**未支付订单商家不可确认**；
- 支付渠道覆盖**银行卡、信用卡**与第三方支付**支付宝、微信支付**（演示环境为模拟支付网关，返回模拟交易流水号）；
- 卖家可查看支付流水；订单取消或售后退款时，支付单自动置为「已退款」，流水保留可追溯。

### C.2 配送升级

- 发货时必须选择**快递物流服务商**（顺丰速运 / 京东物流 / 圆通 / 中通 / 韵达 / EMS）并填写运单号；
- 客户可维护**多个收货地址**并指定默认地址，结算时默认选中、也可切换或手填；
- 发货后客户/卖家均可查询**物流轨迹**（已揽收 → 运输中 → 派送中 → 已签收）；
  > 课程环境不接真实快递网关，轨迹依据「发货时间 + 订单状态」模拟生成；接入顺丰丰桥 / 快递100 时仅需替换 `LogisticsService.build` 的节点生成逻辑。

### C.3 售后服务升级

- 客户可针对订单中的**某一件商品**发起售后申请，填写标题、描述并可上传问题图片（最多 3 张）；
- 同一订单明细不允许存在多条处理中的申请；商家线上回复协商记录（可多次）；
- 处理结果支持**退货 / 退款 / 驳回**；退款自动将支付单置为已退款，全流程时间可追溯。

## 历次升级（B.1 订单 / B.2 商品预选）

### B.1 订单升级

- 订单状态机：`客户下单 → 商家确认 → 备货完成 → 开始发货 → 交易完成`（已被 C.1 的「待支付 / 已支付」扩展）；
- 在「开始发货」之前，客户可自行取消订单，取消后库存自动回滚；
- 在「交易完成」之前，商家可取消订单（需填写/可不填取消原因），取消后库存自动回滚；
- 下单即扣减库存并保存价格快照，交易完成时累计销量，全流程记录各节点时间，可追溯。

### B.2 商品预选升级

- 收藏：客户可收藏/取消收藏商品，在「我的收藏」中查看并一键加入购物车；
- 购物车：同一商品重复加入自动累加数量，数量受库存约束；
- 多件下单：勾选购物车中多件商品合并生成一个订单（订单明细逐条快照）；
- 批量转收藏：勾选购物车中多件商品可一次性转为收藏并从购物车移除。

> 预选相关能力需要客户登录（接口位于 `/api/customer/**`，由客户 token 鉴权）。

## 技术栈

| 层 | 技术 | 版本 |
| --- | --- | --- |
| 后端 | Java + Spring Boot | 3.x |
| ORM | Spring Data JPA / MyBatis-Plus | — |
| 数据库 | MySQL | 8.x |
| 前端 | Vue 3 + Vite | 3.x |
| UI 组件库 | Element Plus | — |
| HTTP 客户端 | Axios | — |
| 缓存 | Redis（可选，用于超时释放与限流） | 6.x |

## 项目结构

```
.
├── backend/                    # 后端（Spring Boot，Maven 多模块或单模块）
│   ├── src/main/java/com/xxx/mall/
│   │   ├── controller/         # 控制器层
│   │   ├── service/            # 业务层
│   │   ├── mapper/             # 数据访问层
│   │   ├── entity/             # 实体
│   │   ├── dto/                # 数据传输对象
│   │   └── common/             # 统一返回、异常、工具
│   ├── src/main/resources/
│   │   ├── application.yml     # 配置
│   │   └── db/init.sql         # 数据库初始化脚本
│   └── pom.xml
├── frontend/                   # 前端（Vue 3 + Vite）
│   ├── src/
│   │   ├── api/                # 接口封装
│   │   ├── views/              # 页面
│   │   ├── router/             # 路由
│   │   ├── store/              # 状态管理（Pinia）
│   │   └── components/         # 公共组件
│   └── package.json
├── docs/                       # 项目文档
│   ├── 产品订单_ProductBacklog.md
│   ├── 图1_在线购物系统功能结构图.png
│   ├── 图2_在线购物系统用例图.png
│   └── 图3_买家购买商品业务流程图.png
└── README.md
```

## 环境要求

- JDK 17+、Maven 3.8+
- MySQL 8.x
- Node.js 18+、npm 9+
- （可选）Redis 6.x

## 快速开始

> 默认使用 H2 内存数据库，**无需安装 MySQL**，clone 后即可运行；切换 MySQL 见下文「切换数据库」。

### 1. 启动后端

```bash
cd backend
mvn spring-boot:run
# 后端默认地址 http://localhost:8080
# 启动时自动初始化默认卖家账号与示例商品
```

### 2. 启动前端

```bash
cd frontend
npm install
npm run dev
# 前端默认地址 http://localhost:5173
```

浏览器访问 `http://localhost:5173` 即可体验买家端；卖家后台入口在页面右上角。

### 默认账号

| 角色 | 账号 | 密码 |
| --- | --- | --- |
| 卖家（店主） | `admin` | `admin123` |
| 客户（演示） | `buyer1` | `123456` |

### 切换数据库（可选，MySQL 8.x）

1. 取消 `backend/pom.xml` 中 `mysql-connector-j` 依赖的注释；
2. 新建数据库并修改 `backend/src/main/resources/application.yml` 的 `spring.datasource` 为 MySQL 连接串；
3. 将 `spring.jpa.hibernate.ddl-auto` 改为 `update`（首次运行后建表）。

## 核心接口一览

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| GET | `/api/products` | 买家浏览在售商品列表 |
| GET | `/api/products/on-sale` | 兼容旧接口：当前第一件可购买商品 |
| GET | `/api/products/{id}` | 商品详情 |
| GET | `/api/products/search` | 商品搜索（关键词 / 一级 / 二级分类） |
| GET | `/api/categories` | 两级分类树 |
| POST | `/api/intents` | 买家提交购买意向 |
| GET | `/api/intents/track?code=xxx` | 买家凭口令码查询意向进度 |
| POST | `/api/customer/register` | 客户注册 |
| POST | `/api/customer/login` | 客户登录，返回 token |
| GET | `/api/customer/orders` | 客户查看自己的历史下单 |
| POST | `/api/seller/login` | 卖家登录（返回 token） |
| GET | `/api/seller/products` | 卖家商品列表（含历史） |
| POST | `/api/seller/products` | 发布商品（支持多商品） |
| PUT | `/api/seller/products/{id}` | 编辑商品 |
| GET | `/api/seller/products/{id}/history` | 卖家按商品查看交易历史 |
| POST | `/api/seller/products/{id}/freeze` | 冻结商品 |
| POST | `/api/seller/products/{id}/unfreeze` | 解冻商品，恢复在售 |
| POST | `/api/seller/products/{id}/off-shelf` | 下架商品 |
| GET | `/api/seller/intents` | 意向购买人列表 |
| POST | `/api/seller/intents/{id}/start` | 与队首开始交易（自动冻结） |
| POST | `/api/seller/intents/{id}/succeed` | 成交登记（撤下商品） |
| POST | `/api/seller/intents/{id}/fail` | 失败登记（恢复上线） |
| GET | `/api/seller/customers` | 卖家查看注册客户 |
| POST | `/api/seller/categories` | 新增商品分类 |
| PUT | `/api/seller/categories/{id}` | 编辑商品分类（名称 / 排序） |
| PUT | `/api/seller/password` | 修改密码 |
| POST | `/api/seller/upload` | 上传商品图片 |

### 订单（B.1）

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| GET | `/api/customer/orders` | 客户订单列表（含明细与可取消标记） |
| GET | `/api/customer/orders/{id}` | 客户订单详情 |
| POST | `/api/customer/orders/{id}/cancel` | 客户取消订单（开始发货前） |
| GET | `/api/seller/orders` | 卖家订单列表（按状态筛选、分页） |
| GET | `/api/seller/orders/{id}` | 卖家订单详情 |
| POST | `/api/seller/orders/{id}/confirm` | 商家确认 |
| POST | `/api/seller/orders/{id}/prepare` | 备货完成 |
| POST | `/api/seller/orders/{id}/ship` | 发货（C.2 起需登记快递公司与运单号） |
| POST | `/api/seller/orders/{id}/complete` | 交易完成 |
| POST | `/api/seller/orders/{id}/cancel` | 商家取消订单（交易完成前） |

### 购物车与收藏（B.2）

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| GET | `/api/customer/cart` | 购物车列表 |
| GET | `/api/customer/cart/count` | 购物车条目数 |
| POST | `/api/customer/cart` | 加入购物车（同一商品累加） |
| PUT | `/api/customer/cart/{id}` | 修改数量 |
| DELETE | `/api/customer/cart/{id}` | 删除条目 |
| DELETE | `/api/customer/cart` | 清空购物车 |
| POST | `/api/customer/cart/checkout` | 勾选多件商品下单 |
| POST | `/api/customer/cart/to-favorites` | 勾选多件商品转为收藏 |
| GET | `/api/customer/favorites` | 收藏列表 |
| GET | `/api/customer/favorites/count` | 收藏数量 |
| GET | `/api/customer/favorites/check?productId=` | 是否已收藏 |
| POST | `/api/customer/favorites` | 收藏商品 |
| DELETE | `/api/customer/favorites/{productId}` | 取消收藏 |

### 在线支付（C.1）

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| GET | `/api/customer/payments/channels` | 可选支付渠道（银行卡 / 信用卡 / 支付宝 / 微信） |
| GET | `/api/customer/payments/orders/{orderId}` | 查询订单支付单 |
| POST | `/api/customer/payments/orders/{orderId}/pay` | 发起在线支付（模拟网关） |
| GET | `/api/seller/payments` | 卖家支付流水（分页、按状态筛选） |
| GET | `/api/seller/payments/orders/{orderId}` | 订单支付明细 |

### 收货地址与物流（C.2）

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| GET | `/api/customer/addresses` | 收货地址列表 |
| GET | `/api/customer/addresses/default` | 默认收货地址 |
| POST | `/api/customer/addresses` | 新增地址（首个地址自动默认） |
| PUT | `/api/customer/addresses/{id}` | 编辑地址 |
| DELETE | `/api/customer/addresses/{id}` | 删除地址 |
| POST | `/api/customer/addresses/{id}/default` | 设为默认地址 |
| GET | `/api/customer/orders/meta/logistics-companies` | 可选快递物流服务商 |
| GET | `/api/customer/orders/{id}/logistics` | 客户查询物流轨迹 |
| GET | `/api/seller/orders/{id}/logistics` | 卖家查询物流轨迹 |
| POST | `/api/seller/orders/{id}/ship` | 发货（快递公司 + 运单号，body：`{company, trackingNo}`） |

### 售后服务（C.3）

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| POST | `/api/customer/after-sales` | 提交售后申请（订单 + 单件商品 + 标题/描述/图片） |
| GET | `/api/customer/after-sales` | 我的售后列表 |
| GET | `/api/customer/after-sales/{id}` | 售后详情 |
| POST | `/api/customer/after-sales/{id}/cancel` | 撤销申请 |
| POST | `/api/customer/upload` | 上传问题图片（返回 `/uploads/xxx`） |
| GET | `/api/seller/after-sales` | 卖家售后列表（分页、按状态筛选） |
| GET | `/api/seller/after-sales/{id}` | 售后详情 |
| GET | `/api/seller/after-sales/orders/{orderId}` | 某订单的售后记录 |
| POST | `/api/seller/after-sales/{id}/reply` | 协商回复（可多次） |
| POST | `/api/seller/after-sales/{id}/resolve` | 登记处理结果（`RETURN` 退货 / `REFUND` 退款） |
| POST | `/api/seller/after-sales/{id}/reject` | 驳回申请 |

## Git 协作规范

### 分支规范

| 分支 | 用途 |
| --- | --- |
| `main` | 稳定分支，可随时演示/发布 |
| `develop` | 集成开发分支 |
| `feature/<需求编号>` | 功能分支，如 `feature/US-01-01` |
| `bugfix/<编号>` | 缺陷修复分支 |
| `release/<版本号>` | 发布准备分支 |

### 提交规范（Conventional Commits）

```
feat(商品): 新增商品发布接口
fix(订单): 修复冻结超时未释放问题
docs: 更新产品订单
chore: 调整 .gitignore
```

提交信息格式：`<type>(<scope>): <subject>`，type 取 `feat / fix / docs / refactor / test / chore`。

### 协作流程

1. 从 `develop` 拉取最新代码，切出 `feature/<需求编号>` 分支
2. 本地开发并自测通过
3. 提交后推送，发起 Pull Request 到 `develop`
4. 至少 1 名成员 Code Review 通过后合并
5. Sprint 结束时 `develop` 合并到 `main`，打 tag 作为版本

## 项目成员

| 姓名 | 角色 | 邮箱 |
| --- | --- | --- |
| 何易 | 组长 / UI·文档 | 待补充 |
| 丁月诚 | 前端 | 3396556354@qq.com |
| 王则凯 | 后端① | 待补充 |
| 方浩昱 | 后端② | 15068078068@qq.com |
| 戴英杰 | 测试 | 待补充 |

## 相关文档

- [产品订单（Product Backlog）](docs/产品订单_ProductBacklog.md)
- [第 4 次阶段性评审报告](docs/wiki/第4次阶段性评审报告.md)（挑战 B 首批：订单闭环与商品预选）
- [第 4 次评审讲述版 PPT](docs/media/第四周_第四次评审_讲述版.pptx) ｜ [PDF 版](docs/media/第四周_第四次评审_讲述版.pdf)
- 图 1 功能结构图、图 2 用例图、图 3 业务流程图（见 `docs/`）
