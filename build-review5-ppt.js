// 生成《第 5 次阶段性评审 · 讲述版》PPT（挑战 C：支付 / 配送 / 售后）
// 运行： node build-review5-ppt.js
const pptxgen = require("pptxgenjs");
const path = require("path");

const pres = new pptxgen();
pres.layout = "LAYOUT_16x9";
pres.author = "pingxixi 项目组";
pres.title = "第 5 次阶段性评审报告";

// ---------- 主题 ----------
const INK = "2B2622";
const CLAY = "B85042";
const SAND = "E7E8D1";
const CREAM = "FBF8F3";
const SAGE = "A7BEAE";
const MUTED = "8A8178";
const WHITE = "FFFFFF";
const DEEP = "4F6D7A";
const GOLD = "8A6F47";
const GREEN = "3F7A55";

const FT = "Microsoft YaHei";
const FB = "Microsoft YaHei";
const W = 10, H = 5.625;

const shadow = () => ({ type: "outer", color: "000000", blur: 8, offset: 2, angle: 135, opacity: 0.1 });
const img = (f) => path.join(__dirname, "docs", "wiki", "screenshots", "r5", f);

function pageNo(slide, n) {
  slide.addText(String(n), {
    x: 9.2, y: 5.05, w: 0.5, h: 0.28, fontFace: FB, fontSize: 9,
    color: MUTED, align: "right", valign: "middle", margin: 0,
  });
}

function header(slide, tag, title, sub, color = CLAY) {
  slide.background = { color: CREAM };
  slide.addShape(pres.shapes.RECTANGLE, { x: 0, y: 0, w: W, h: 0.09, fill: { color } });
  slide.addShape(pres.shapes.RECTANGLE, { x: 0.5, y: 0.34, w: 1.05, h: 0.3, fill: { color } });
  slide.addText(tag, {
    x: 0.5, y: 0.34, w: 1.05, h: 0.3, fontFace: FB, fontSize: 10, bold: true,
    color: WHITE, align: "center", valign: "middle", margin: 0,
  });
  slide.addText(title, {
    x: 1.68, y: 0.28, w: 7.4, h: 0.44, fontFace: FT, fontSize: 21, bold: true,
    color: INK, align: "left", valign: "middle", margin: 0,
  });
  if (sub) {
    slide.addText(sub, {
      x: 0.5, y: 0.76, w: 8.9, h: 0.3, fontFace: FB, fontSize: 10.5,
      color: MUTED, align: "left", valign: "middle", margin: 0,
    });
  }
}

function card(slide, x, y, w, h, color, title, lines, opt = {}) {
  slide.addShape(pres.shapes.RECTANGLE, {
    x, y, w, h, fill: { color: WHITE }, line: { color: "E3DDD4", width: 0.75 }, shadow: shadow(),
  });
  slide.addShape(pres.shapes.RECTANGLE, { x, y, w: 0.07, h, fill: { color } });
  slide.addText(title, {
    x: x + 0.2, y: y + 0.1, w: w - 0.32, h: 0.3, fontFace: FB,
    fontSize: opt.titleSize || 12, bold: true, color: INK, valign: "middle", margin: 0,
  });
  if (lines && lines.length) {
    slide.addText(
      lines.map((t, i) => ({ text: t, options: { breakLine: i < lines.length - 1, bullet: { code: "2022" }, paraSpaceAfter: 3 } })),
      {
        x: x + 0.2, y: y + 0.42, w: w - 0.32, h: h - 0.54, fontFace: FB,
        fontSize: opt.bodySize || 9.5, color: "4A423C", valign: "top", margin: 0, lineSpacingMultiple: 1.1,
      }
    );
  }
}

function stat(slide, x, y, w, h, num, label, color) {
  slide.addShape(pres.shapes.RECTANGLE, {
    x, y, w, h, fill: { color: WHITE }, line: { color: "E3DDD4", width: 0.75 }, shadow: shadow(),
  });
  slide.addText(num, {
    x, y: y + 0.05, w, h: 0.55, fontFace: FT, fontSize: 26, bold: true,
    color, align: "center", valign: "middle", margin: 0,
  });
  slide.addText(label, {
    x, y: y + 0.58, w, h: 0.28, fontFace: FB, fontSize: 9,
    color: MUTED, align: "center", valign: "middle", margin: 0,
  });
}

function shot(slide, file, x, y, w) {
  slide.addShape(pres.shapes.RECTANGLE, {
    x: x - 0.04, y: y - 0.04, w: w + 0.08, h: w * 0.5625 + 0.08,
    fill: { color: WHITE }, line: { color: "D9D2C8", width: 1 }, shadow: shadow(),
  });
  slide.addImage({ path: img(file), x, y, w, h: w * 0.5625 });
}

function stateBox(slide, x, y, w, title, code, color, filled = false) {
  slide.addShape(pres.shapes.ROUNDED_RECTANGLE, {
    x, y, w, h: 0.62, fill: { color: filled ? color : WHITE },
    line: { color, width: 1 }, rectRadius: 0.08, shadow: shadow(),
  });
  slide.addText(title, {
    x, y: y + 0.07, w, h: 0.26, fontFace: FB, fontSize: 10.5, bold: true,
    color: filled ? WHITE : INK, align: "center", valign: "middle", margin: 0,
  });
  slide.addText(code, {
    x, y: y + 0.32, w, h: 0.22, fontFace: FB, fontSize: 6.8,
    color: filled ? WHITE : MUTED, align: "center", valign: "middle", margin: 0,
  });
}

function arrow(slide, x, y, color = MUTED) {
  slide.addShape(pres.shapes.RIGHT_ARROW, {
    x, y: y + 0.24, w: 0.2, h: 0.14, fill: { color },
  });
}

// ================= P1 封面 =================
{
  const s = pres.addSlide();
  s.background = { color: INK };
  s.addShape(pres.shapes.RECTANGLE, { x: 0, y: 0, w: 0.16, h: H, fill: { color: CLAY } });

  s.addText("第 5 次阶段性评审", {
    x: 0.74, y: 0.62, w: 6, h: 0.32, fontFace: FB, fontSize: 12, color: CLAY, bold: true, charSpacing: 2, margin: 0,
  });
  s.addText("在线支付 · 快递配送 · 售后服务", {
    x: 0.74, y: 1.02, w: 8.6, h: 0.72, fontFace: FT, fontSize: 32, bold: true, color: WHITE, margin: 0,
  });
  s.addText("挑战需求 C 全面落地：12 条需求 · 26 个接口 · 13 项实测", {
    x: 0.76, y: 1.82, w: 8.4, h: 0.3, fontFace: FB, fontSize: 12, color: "D9D2C8", margin: 0,
  });

  s.addShape(pres.shapes.RECTANGLE, { x: 0.76, y: 2.42, w: 8.4, h: 0.02, fill: { color: "4A423C" } });

  const facts = [
    ["订单七状态", "待支付 → 已支付 → 确认 → 备货 → 发货 → 完成"],
    ["四类支付渠道", "银行卡 / 信用卡 / 支付宝 / 微信支付"],
    ["配送与物流", "顺丰等 6 家承运商 · 多地址 · 轨迹查询"],
    ["售后闭环", "按件申请 · 图片申请单 · 协商 · 退货/退款"],
  ];
  facts.forEach((f, i) => {
    const y = 2.66 + i * 0.52;
    s.addText(f[0], { x: 0.78, y, w: 2.2, h: 0.3, fontFace: FB, fontSize: 10.5, bold: true, color: SAND, margin: 0 });
    s.addText(f[1], { x: 3.0, y, w: 6.1, h: 0.3, fontFace: FB, fontSize: 9.5, color: "B9B0A6", margin: 0 });
  });

  s.addText("第 4 组 · 2026-11-30 · 何易 / 丁月诚 / 王则凯 / 方浩昱 / 戴英杰", {
    x: 0.78, y: 4.96, w: 8.4, h: 0.26, fontFace: FB, fontSize: 8.5, color: "8A8178", margin: 0,
  });
}

// ================= P2 总览 =================
{
  const s = pres.addSlide();
  header(s, "总览", "挑战 C：三组 12 条需求一次交付", "支付、配送、售后三条链路打通，A / B 两轮能力零回归");
  stat(s, 0.5, 1.24, 2.0, 0.92, "12", "条需求全部落地", CLAY);
  stat(s, 2.66, 1.24, 2.0, 0.92, "26", "个新增接口", DEEP);
  stat(s, 4.82, 1.24, 2.0, 0.92, "3", "张新增业务表", GREEN);
  stat(s, 6.98, 1.24, 2.0, 0.92, "13", "项实测全部通过", GOLD);

  card(s, 0.5, 2.42, 2.95, 2.5, CLAY, "C.1 支付升级", [
    "线上支付：下单即生成支付单",
    "银行卡 / 信用卡支付",
    "支付宝 / 微信第三方支付",
    "新增待支付、已支付状态",
  ]);
  card(s, 3.55, 2.42, 2.95, 2.5, DEEP, "C.2 配送升级", [
    "订单商品线下配送",
    "顺丰等 6 家优质承运商",
    "多收货地址 + 默认地址",
    "发货后物流状态查询",
  ]);
  card(s, 6.6, 2.42, 2.9, 2.5, GREEN, "C.3 售后服务升级", [
    "按订单中某件商品申请",
    "标题 / 描述 / 图片申请单",
    "商家线下协商并留痕",
    "处理结果：退货 / 退款",
  ]);
  pageNo(s, 2);
}

// ================= P3 订单七状态 =================
{
  const s = pres.addSlide();
  header(s, "C.1", "订单七状态：支付前置于履约", "新增待支付、已支付；商家只能确认已支付订单", CLAY);

  const states = [
    ["待支付", "PENDING_PAYMENT", CLAY],
    ["已支付", "PAID", CLAY],
    ["商家确认", "CONFIRMED", GOLD],
    ["备货完成", "PREPARED", GOLD],
    ["已发货", "SHIPPED", DEEP],
    ["已完成", "COMPLETED", GREEN],
  ];
  const w = 1.3, gap = 0.24;
  states.forEach((st, i) => {
    const x = 0.5 + i * (w + gap);
    stateBox(s, x, 1.46, w, st[0], st[1], st[2], i < 2);
    if (i < states.length - 1) arrow(s, x + w + 0.02, 1.46);
  });

  card(s, 0.5, 2.46, 4.45, 2.4, CLAY, "状态规则", [
    "下单即待支付，支付成功进入已支付",
    "未支付订单商家无法确认（接口 + 按钮双重限制）",
    "客户在已发货之前均可取消订单",
    "已支付订单取消：库存回滚 + 支付单自动退款",
  ], { bodySize: 9.2 });

  card(s, 5.05, 2.46, 4.45, 2.4, GOLD, "时间与追溯", [
    "paidAt / confirmedAt / preparedAt",
    "shippedAt / completedAt / canceledAt",
    "取消方与取消原因落库，区分客户 / 商家",
    "卖家列表按状态筛选，客户列表按状态分栏",
  ], { bodySize: 9.2 });

  s.addText("说明：CANCELED 为终态，可源自待支付至已发货之间的任一状态；完成后仅可发起售后。", {
    x: 0.5, y: 4.98, w: 9, h: 0.24, fontFace: FB, fontSize: 8, color: MUTED, margin: 0,
  });
  pageNo(s, 3);
}

// ================= P4 支付设计 =================
{
  const s = pres.addSlide();
  header(s, "C.1", "支付单模型与退款联动", "一订单一张有效支付单；取消与售后退款复用同一幂等逻辑", CLAY);

  card(s, 0.5, 1.24, 4.3, 3.7, CLAY, "支付单 payment", [
    "paymentNo：PY + 时间 + 随机数",
    "amount：下单金额快照",
    "channel：银行卡 / 信用卡 / 支付宝 / 微信",
    "status：待支付 / 支付成功 / 失败 / 已退款",
    "tradeNo：模拟网关交易流水号",
    "paidAt / refundedAt / refundRemark 全留痕",
  ], { bodySize: 9.2 });

  const rows = [
    [{ text: "环节", options: { bold: true, color: WHITE, fill: { color: CLAY } } }, { text: "动作", options: { bold: true, color: WHITE, fill: { color: CLAY } } }, { text: "订单", options: { bold: true, color: WHITE, fill: { color: CLAY } } }, { text: "支付单", options: { bold: true, color: WHITE, fill: { color: CLAY } } }],
    ["下单", "创建待支付单", "待支付", "待支付"],
    ["付款", "选择渠道支付", "已支付", "支付成功"],
    ["完成", "交易完成", "已完成", "支付成功"],
    ["取消", "客户/商家取消", "已取消", "已退款"],
    ["售后退款", "商家登记退款", "已完成", "已退款"],
  ];
  s.addTable(rows, {
    x: 5.0, y: 1.34, w: 4.5, colW: [0.95, 1.55, 1.0, 1.0], fontFace: FB, fontSize: 8,
    color: "4A423C", border: { type: "solid", color: "D9D2C8", pt: 0.75 },
    fill: { color: WHITE }, rowH: 0.34, valign: "middle",
  });

  card(s, 5.0, 3.4, 4.5, 1.54, GOLD, "一致性约束", [
    "支付成功与订单状态在同一事务提交",
    "重复支付、非本人订单、非待支付状态均拒绝",
    "退款幂等：无成功支付单时直接跳过",
  ], { bodySize: 8.6, titleSize: 11 });
  pageNo(s, 4);
}

// ================= P5 支付接口与实测 =================
{
  const s = pres.addSlide();
  header(s, "C.1", "支付接口与边界实测", "5 个接口 + 4 项支付相关负向用例", CLAY);

  const rows = [
    [{ text: "方法", options: { bold: true, color: WHITE, fill: { color: CLAY } } }, { text: "路径", options: { bold: true, color: WHITE, fill: { color: CLAY } } }, { text: "说明", options: { bold: true, color: WHITE, fill: { color: CLAY } } }],
    ["GET", "/api/customer/payments/channels", "可选支付渠道"],
    ["GET", "/api/customer/payments/orders/{id}", "查询订单支付单"],
    ["POST", "/api/customer/payments/orders/{id}/pay", "发起支付（模拟网关）"],
    ["GET", "/api/seller/payments", "支付流水（分页/筛选）"],
    ["GET", "/api/seller/payments/orders/{id}", "订单支付明细"],
  ];
  s.addTable(rows, {
    x: 0.5, y: 1.3, w: 5.55, colW: [0.7, 3.05, 1.8], fontFace: FB, fontSize: 8,
    color: "4A423C", border: { type: "solid", color: "D9D2C8", pt: 0.75 },
    fill: { color: WHITE }, rowH: 0.42, valign: "middle",
  });

  card(s, 6.25, 1.24, 3.25, 3.7, GOLD, "负向用例", [
    "未支付订单执行「确认订单」→ 拒绝",
    "同一订单重复支付 → 拒绝",
    "取消已支付订单 → 支付单自动退款",
    "支付金额与订单金额一致性校验",
  ], { bodySize: 9 });

  s.addText("实测输出：支付单 SUCCESS → 订单 PAID → 发货 → 完成 → 售后退款 → 支付单 REFUNDED", {
    x: 0.5, y: 4.9, w: 9, h: 0.26, fontFace: FB, fontSize: 8.5, color: MUTED, margin: 0,
  });
  pageNo(s, 5);
}

// ================= P6 支付实拍 =================
{
  const s = pres.addSlide();
  header(s, "C.1", "客户订单页：去支付与支付弹窗", "订单列表按状态给出可执行动作；四类渠道一目了然");
  shot(s, "03-pay-dialog.png", 0.5, 1.28, 5.6);

  card(s, 6.35, 1.28, 3.15, 3.6, CLAY, "交互要点", [
    "待支付订单高亮「去支付」",
    "已支付显示渠道与支付时间",
    "已发货 / 已完成给出物流、售后入口",
    "已付款订单取消时提示自动退款",
    "支付弹窗展示订单号与应付金额",
  ], { bodySize: 8.8 });
  pageNo(s, 6);
}

// ================= P7 配送设计 =================
{
  const s = pres.addSlide();
  header(s, "C.2", "地址簿、承运商与物流轨迹", "发货即登记运单号，客户随时可查轨迹", DEEP);

  card(s, 0.5, 1.24, 2.95, 2.2, DEEP, "多收货地址", [
    "单客户最多 10 条地址",
    "唯一默认地址，设置即切换",
    "删除默认自动顺延",
    "下单默认选中，可临时切换",
  ], { bodySize: 8.8 });

  card(s, 3.55, 1.24, 2.95, 2.2, GOLD, "优质承运商", [
    "顺丰速运 / 京东物流",
    "圆通 / 中通 / 韵达 / EMS",
    "发货必填承运商与运单号",
    "单号长度非法直接拒绝",
  ], { bodySize: 8.8 });

  card(s, 6.6, 1.24, 2.9, 2.2, GREEN, "物流轨迹", [
    "已揽收 → 运输中",
    "派送中 → 已签收",
    "客户与卖家双端可查",
    "预留真实快递网关接入点",
  ], { bodySize: 8.8 });

  // 轨迹节点示意
  const nodes = [
    ["已揽收", "发货即刻", DEEP],
    ["运输中", "发往收货城市", DEEP],
    ["派送中", "快递员派送", GOLD],
    ["已签收", "交易完成", GREEN],
  ];
  nodes.forEach((n, i) => {
    const x = 0.66 + i * 2.35;
    s.addShape(pres.shapes.OVAL, { x, y: 3.72, w: 0.28, h: 0.28, fill: { color: n[2] } });
    if (i < 3) s.addShape(pres.shapes.RECTANGLE, { x: x + 0.28, y: 3.84, w: 2.07, h: 0.04, fill: { color: "D9D2C8" } });
    s.addText(n[0], { x: x - 0.3, y: 4.06, w: 1.1, h: 0.26, fontFace: FB, fontSize: 10, bold: true, color: INK, margin: 0 });
    s.addText(n[1], { x: x - 0.4, y: 4.32, w: 1.35, h: 0.24, fontFace: FB, fontSize: 7.6, color: MUTED, margin: 0 });
  });
  s.addText("轨迹按「发货时间 + 订单状态」生成，接入顺丰丰桥 / 快递 100 时只替换 LogisticsService 的节点生成逻辑。", {
    x: 0.5, y: 4.86, w: 9, h: 0.26, fontFace: FB, fontSize: 8, color: MUTED, margin: 0,
  });
  pageNo(s, 7);
}

// ================= P8 地址实拍 =================
{
  const s = pres.addSlide();
  header(s, "C.2", "地址管理与会话内选择", "结算默认带出默认地址，也可一键切换到其他地址", DEEP);
  shot(s, "01-cart-address.png", 0.42, 1.34, 4.5);
  s.addText("结算弹窗：地址簿下拉 + 收货信息自动带出", {
    x: 0.42, y: 3.98, w: 4.5, h: 0.24, fontFace: FB, fontSize: 8, color: MUTED, margin: 0,
  });
  shot(s, "05-addresses.png", 5.08, 1.34, 4.5);
  s.addText("地址管理：多地址卡片、默认标记、编辑与删除", {
    x: 5.08, y: 3.98, w: 4.5, h: 0.24, fontFace: FB, fontSize: 8, color: MUTED, margin: 0,
  });
  pageNo(s, 8);
}

// ================= P9 物流实拍 =================
{
  const s = pres.addSlide();
  header(s, "C.2", "物流轨迹：承运商、运单号与节点时间", "客户端与卖家端复用同一份轨迹数据", DEEP);
  shot(s, "04-logistics.png", 0.5, 1.28, 5.6);

  card(s, 6.35, 1.28, 3.15, 3.6, DEEP, "查询口径", [
    "未发货：明确提示「尚无物流信息」",
    "已发货：至少返回揽收节点",
    "已完成：补充签收节点与时间",
    "卖家订单详情同页可查",
    "订单号 + 运单号双向可追溯",
  ], { bodySize: 8.8 });
  pageNo(s, 9);
}

// ================= P10 售后设计 =================
{
  const s = pres.addSlide();
  header(s, "C.3", "售后状态机与处理结果", "按单件商品申请；线下协商线上留痕，结果退货或退款", GREEN);

  const flow = [
    ["待处理", "PENDING", GOLD],
    ["协商中", "NEGOTIATING", DEEP],
    ["已解决", "RESOLVED", GREEN],
  ];
  flow.forEach((f, i) => {
    const x = 0.6 + i * 1.9;
    stateBox(s, x, 1.4, 1.5, f[0], f[1], f[2], i === 0);
    if (i < flow.length - 1) arrow(s, x + 1.52, 1.4);
  });
  stateBox(s, 2.5, 2.28, 1.5, "已驳回", "REJECTED", CLAY);
  stateBox(s, 0.6, 2.28, 1.5, "已撤销", "CANCELED", MUTED);

  const rows = [
    [{ text: "角色", options: { bold: true, color: WHITE, fill: { color: GREEN } } }, { text: "动作", options: { bold: true, color: WHITE, fill: { color: GREEN } } }, { text: "接口", options: { bold: true, color: WHITE, fill: { color: GREEN } } }],
    ["客户", "提交申请（含图片）", "POST /api/customer/after-sales"],
    ["客户", "撤销申请", "POST /api/customer/after-sales/{id}/cancel"],
    ["商家", "协商回复（可多次）", "POST /api/seller/after-sales/{id}/reply"],
    ["商家", "登记结果：退货/退款", "POST /api/seller/after-sales/{id}/resolve"],
    ["商家", "驳回申请", "POST /api/seller/after-sales/{id}/reject"],
  ];
  s.addTable(rows, {
    x: 4.35, y: 1.3, w: 5.15, colW: [0.8, 1.85, 2.5], fontFace: FB, fontSize: 7.8,
    color: "4A423C", border: { type: "solid", color: "D9D2C8", pt: 0.75 },
    fill: { color: WHITE }, rowH: 0.44, valign: "middle",
  });

  card(s, 0.5, 3.1, 3.6, 1.75, GREEN, "业务约束", [
    "仅已支付且未取消的订单可申请",
    "同一明细不可重复申请",
    "数量不超过购买数量",
    "退款自动把支付单置为已退款",
  ], { bodySize: 8.6, titleSize: 11 });

  pageNo(s, 10);
}

// ================= P11 售后实拍 =================
{
  const s = pres.addSlide();
  header(s, "C.3", "售后申请与商家处理实拍", "客户提交 → 商家协商 → 登记退款，全程留痕", GREEN);
  shot(s, "06-after-sales.png", 0.42, 1.34, 4.5);
  s.addText("我的售后：售后单号、商品、类型、状态与撤销", {
    x: 0.42, y: 3.98, w: 4.5, h: 0.24, fontFace: FB, fontSize: 8, color: MUTED, margin: 0,
  });
  shot(s, "10-seller-after-sale-handle.png", 5.08, 1.34, 4.5);
  s.addText("商家处理：协商记录、回复客户、登记退货/退款或驳回", {
    x: 5.08, y: 3.98, w: 4.5, h: 0.24, fontFace: FB, fontSize: 8, color: MUTED, margin: 0,
  });
  pageNo(s, 11);
}

// ================= P12 验证证据 =================
{
  const s = pres.addSlide();
  header(s, "验证", "13 项端到端实测：9 项正向 + 4 项负向", "scripts/test_challenge_c.ps1 · ALL CHECKS PASSED", GOLD);

  const rows = [
    [{ text: "用例", options: { bold: true, color: WHITE, fill: { color: GOLD } } }, { text: "预期", options: { bold: true, color: WHITE, fill: { color: GOLD } } }, { text: "结果", options: { bold: true, color: WHITE, fill: { color: GOLD } } }],
    ["下单 → 支付（支付宝）", "订单已支付，支付单成功并返回流水号", "通过"],
    ["确认 → 备货 → 发货（顺丰）", "已发货，承运商与运单号写入", "通过"],
    ["查询物流轨迹", "返回状态与揽收/运输节点", "通过"],
    ["交易完成", "已完成，销量累计", "通过"],
    ["提交售后（单件商品）", "生成售后单，状态待处理", "通过"],
    ["协商回复 → 登记退款", "协商中 → 已解决，结果退款", "通过"],
    ["校验支付单", "支付单已退款，退款说明含售后单号", "通过"],
    ["未支付订单确认", "拒绝，仅已支付可确认", "通过"],
    ["重复支付", "拒绝，提示请勿重复付款", "通过"],
    ["取消已支付订单", "订单已取消，支付单自动退款", "通过"],
    ["运单号非法", "拒绝发货", "通过"],
  ];
  s.addTable(rows, {
    x: 0.5, y: 1.24, w: 6.2, colW: [2.15, 3.25, 0.8], fontFace: FB, fontSize: 7.2,
    color: "4A423C", border: { type: "solid", color: "D9D2C8", pt: 0.6 },
    fill: { color: WHITE }, rowH: 0.316, valign: "middle",
  });

  card(s, 6.9, 1.24, 2.6, 1.72, GOLD, "构建", [
    "后端 mvn compile 通过",
    "后端启动 + 自动建表通过",
    "前端 npm run build 通过",
    "ESLint 0 error",
  ], { bodySize: 8.2, titleSize: 11 });

  card(s, 6.9, 3.1, 2.6, 1.72, GREEN, "回归", [
    "挑战 A 商品/分类/意向",
    "挑战 B 购物车/收藏/订单",
    "支付与物流页面无控制台报错",
  ], { bodySize: 8.2, titleSize: 11 });

  pageNo(s, 12);
}

// ================= P13 分工与结论 =================
{
  const s = pres.addSlide();
  s.background = { color: INK };
  s.addShape(pres.shapes.RECTANGLE, { x: 0, y: 0, w: 0.16, h: H, fill: { color: CLAY } });
  s.addText("分工与评审结论", { x: 0.74, y: 0.36, w: 6, h: 0.46, fontFace: FT, fontSize: 23, bold: true, color: WHITE, margin: 0 });
  s.addText("第 5 次阶段性评审 · 2026-11-30 · 挑战 C", { x: 0.76, y: 0.86, w: 6, h: 0.28, fontFace: FB, fontSize: 10, color: "A79E96", margin: 0 });

  const rows = [
    [{ text: "成员", options: { bold: true, color: WHITE } }, { text: "本轮承担（每人 4 项 · 20%）", options: { bold: true, color: WHITE } }],
    ["王则凯（后端①）", "支付单模型与流水、渠道枚举与状态机改造、退款联动、支付边界联调"],
    ["方浩昱（后端②）", "地址簿与默认规则、发货与物流轨迹、售后单与状态流转、接口实测"],
    ["丁月诚（前端）", "订单支付/物流/售后入口、地址页与结算选择、我的售后、卖家售后页"],
    ["戴英杰（测试）", "支付边界、地址默认切换、发货校验与物流节点、售后边界与回归"],
    ["何易（文档/组长）", "需求与验收对齐、评审报告与 PPT、Wiki 与 README 同步、回归与结论"],
  ];
  s.addTable(rows, {
    x: 0.74, y: 1.24, w: 8.5, colW: [1.62, 6.88], fontFace: FB, fontSize: 7.7,
    color: "D9D2C8", border: { type: "solid", color: "4A423C", pt: 0.75 },
    fill: { color: "3A332E" }, rowH: 0.34, valign: "middle",
  });

  const items = [
    ["挑战 C 的 12 条需求全部落地", "支付四渠道、七状态订单、配送与物流、售后协商与退货退款均有接口与页面。"],
    ["关键规则可验证", "未支付不可确认、重复支付拒绝、已支付取消自动退款、发货必填运单号。"],
    ["下一迭代", "待支付超时关闭、真实支付与物流网关、售后消息通知、地址省市区级联。"],
  ];
  items.forEach((it, i) => {
    const y = 3.5 + i * 0.58;
    s.addText(String(i + 1), { x: 0.76, y, w: 0.35, h: 0.32, fontFace: FT, fontSize: 15, bold: true, color: CLAY, margin: 0 });
    s.addText(it[0], { x: 1.15, y: y - 0.02, w: 7.9, h: 0.26, fontFace: FB, fontSize: 10.5, bold: true, color: WHITE, margin: 0 });
    s.addText(it[1], { x: 1.15, y: y + 0.22, w: 7.9, h: 0.3, fontFace: FB, fontSize: 8.2, color: "B9B0A6", margin: 0 });
  });
}

const out = path.join(__dirname, "docs", "media", "第五周_第五次评审_讲述版.pptx");
pres.writeFile({ fileName: out }).then(() => {
  console.log("PPT 已生成：" + out);
});
