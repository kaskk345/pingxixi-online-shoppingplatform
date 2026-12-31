export const productStatus = {
  ON_SALE: '在售',
  FROZEN: '已冻结',
  OFF_SHELF: '已下架',
  RESTORED: '已恢复在售'
}

export const intentStatus = {
  WAITING: '等候中',
  TRADING: '交易中',
  SUCCEEDED: '交易成功',
  FAILED: '交易失败',
  VOID: '已作废',
  CANCELED: '已撤销'
}

/** 商品是否可被购买 / 可提交意向 */
export function buyable(status) {
  return status === 'ON_SALE' || status === 'RESTORED'
}

/** 订单七状态：待支付 -> 已支付 -> 商家确认 -> 备货完成 -> 已发货 -> 已完成，另有取消终态 */
export const orderStatus = {
  PENDING_PAYMENT: '待支付',
  PAID: '已支付',
  CONFIRMED: '商家确认',
  PREPARED: '备货完成',
  SHIPPED: '已发货',
  COMPLETED: '已完成',
  CANCELED: '已取消'
}

export const orderStatusType = {
  PENDING_PAYMENT: 'warning',
  PAID: 'success',
  CONFIRMED: 'primary',
  PREPARED: 'primary',
  SHIPPED: 'success',
  COMPLETED: 'success',
  CANCELED: 'info'
}

/** 订单流程节点顺序，用于进度展示 */
export const ORDER_FLOW = ['PENDING_PAYMENT', 'PAID', 'CONFIRMED', 'PREPARED', 'SHIPPED', 'COMPLETED']

/** 支付渠道 */
export const paymentChannel = {
  BANK_CARD: '银行卡',
  CREDIT_CARD: '信用卡',
  ALIPAY: '支付宝',
  WECHAT: '微信支付'
}

/** 支付单状态 */
export const paymentStatus = {
  PENDING: '待支付',
  SUCCESS: '支付成功',
  FAILED: '支付失败',
  REFUNDED: '已退款'
}

export const paymentStatusType = {
  PENDING: 'warning',
  SUCCESS: 'success',
  FAILED: 'danger',
  REFUNDED: 'info'
}

/** 快递物流服务商 */
export const logisticsCompany = {
  SF: '顺丰速运',
  JD: '京东物流',
  YTO: '圆通速递',
  ZTO: '中通快递',
  YUNDA: '韵达速递',
  EMS: 'EMS'
}

/** 售后申请类型 */
export const afterSaleType = {
  RETURN: '退货',
  REFUND: '退款'
}

/** 售后处理状态 */
export const afterSaleStatus = {
  PENDING: '待处理',
  NEGOTIATING: '协商中',
  RESOLVED: '已解决',
  REJECTED: '已驳回',
  CANCELED: '已撤销'
}

export const afterSaleStatusType = {
  PENDING: 'warning',
  NEGOTIATING: 'primary',
  RESOLVED: 'success',
  REJECTED: 'danger',
  CANCELED: 'info'
}

/** 客户可取消：开始发货前 */
export function cancellableByCustomer(row) {
  return row?.cancellableByCustomer === true
}

/** 商家可取消：交易完成前 */
export function cancellableBySeller(row) {
  return row?.cancellableBySeller === true
}
