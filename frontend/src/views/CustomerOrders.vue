<template>
  <div class="page">
    <header class="header">
      <span class="logo">我的订单</span>
      <div>
        <el-button link @click="$router.push('/')">返回首页</el-button>
        <el-button link @click="$router.push('/cart')">购物车</el-button>
        <el-button link @click="$router.push('/favorites')">我的收藏</el-button>
        <el-button link @click="$router.push('/customer/addresses')">收货地址</el-button>
        <el-button link @click="$router.push('/customer/after-sales')">我的售后</el-button>
        <el-button link type="primary" @click="logout">退出</el-button>
      </div>
    </header>

    <div class="main">
      <div class="toolbar">
        <el-radio-group v-model="statusFilter" size="small">
          <el-radio-button value="">全部</el-radio-button>
          <el-radio-button v-for="(label, key) in orderStatus" :key="key" :value="key">{{ label }}</el-radio-button>
        </el-radio-group>
        <el-button size="small" @click="load">刷新</el-button>
      </div>

      <el-table :data="filtered" border empty-text="暂无订单" row-key="id">
        <el-table-column type="expand">
          <template #default="{ row }">
            <div class="expand">
              <el-steps :active="stepActive(row)" finish-status="success" align-center class="steps">
                <el-step title="待支付" :description="fmt(row.createdAt)" />
                <el-step title="已支付" :description="fmt(row.paidAt)" />
                <el-step title="商家确认" :description="fmt(row.confirmedAt)" />
                <el-step title="备货完成" :description="fmt(row.preparedAt)" />
                <el-step title="已发货" :description="fmt(row.shippedAt)" />
                <el-step title="已完成" :description="fmt(row.completedAt)" />
              </el-steps>

              <el-alert
                v-if="row.status === 'CANCELED'"
                type="info"
                :closable="false"
                class="cancel-alert"
                :title="`订单已由${row.canceledBy === 'SELLER' ? '商家' : '客户'}取消${row.cancelReason ? '：' + row.cancelReason : ''}`"
              />

              <el-table :data="row.items" size="small" border>
                <el-table-column label="商品" min-width="220">
                  <template #default="{ row: item }">
                    <div class="item">
                      <el-image v-if="item.productImage" :src="item.productImage" class="thumb" fit="cover" />
                      <span>{{ item.productName }}</span>
                    </div>
                  </template>
                </el-table-column>
                <el-table-column label="单价" width="110">
                  <template #default="{ row: item }">¥ {{ item.price }}</template>
                </el-table-column>
                <el-table-column prop="quantity" label="数量" width="80" />
                <el-table-column label="小计" width="120">
                  <template #default="{ row: item }">¥ {{ item.subtotal }}</template>
                </el-table-column>
              </el-table>

              <div class="delivery">
                <span>收货人：{{ row.buyerName }}</span>
                <span>电话：{{ row.buyerPhone }}</span>
                <span>收货地址：{{ row.address || '—' }}</span>
                <span>备注：{{ row.remark || '—' }}</span>
              </div>
              <div class="delivery">
                <span>支付方式：{{ row.payChannelLabel || '未支付' }}</span>
                <span>支付时间：{{ fmt(row.paidAt) || '—' }}</span>
                <span v-if="row.trackingNo">物流：{{ row.logisticsCompanyLabel }} {{ row.trackingNo }}</span>
              </div>
            </div>
          </template>
        </el-table-column>
        <el-table-column prop="orderNo" label="订单号" width="200" />
        <el-table-column label="商品" min-width="200">
          <template #default="{ row }">
            <span class="names">{{ row.items.map((i) => i.productName).join('、') }}</span>
            <span class="count">共 {{ row.itemCount }} 件</span>
          </template>
        </el-table-column>
        <el-table-column label="金额" width="110">
          <template #default="{ row }"><span class="amount">¥ {{ row.totalAmount }}</span></template>
        </el-table-column>
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <el-tag :type="orderStatusType[row.status]">{{ row.statusLabel }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="支付" width="100">
          <template #default="{ row }">
            <span v-if="row.payChannelLabel" class="pay">{{ row.payChannelLabel }}</span>
            <span v-else class="muted">未支付</span>
          </template>
        </el-table-column>
        <el-table-column label="下单时间" width="165">
          <template #default="{ row }">{{ fmt(row.createdAt) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="210">
          <template #default="{ row }">
            <div class="ops">
              <el-button v-if="row.payable" size="small" type="warning" @click="openPay(row)">去支付</el-button>
              <el-button
                v-if="row.trackingNo"
                size="small"
                type="primary"
                plain
                @click="openLogistics(row)"
              >物流</el-button>
              <el-button
                v-if="row.afterSaleAllowed"
                size="small"
                plain
                @click="openAfterSale(row)"
              >申请售后</el-button>
              <el-button
                v-if="row.cancellableByCustomer"
                size="small"
                type="danger"
                plain
                @click="cancel(row)"
              >取消订单</el-button>
            </div>
          </template>
        </el-table-column>
      </el-table>

      <p class="note">
        规则：下单后订单为「待支付」，完成在线支付后商家方可确认；「已发货」之前客户可取消订单（已付款将自动退款）；
        已支付订单可对单件商品发起售后申请。
      </p>
    </div>

    <!-- 支付弹窗 -->
    <el-dialog v-model="payVisible" title="订单支付" width="440px">
      <div v-if="payOrder" class="pay-box">
        <div class="pay-line"><span>订单号</span><b>{{ payOrder.orderNo }}</b></div>
        <div class="pay-line"><span>应付金额</span><b class="amount">¥ {{ payOrder.totalAmount }}</b></div>
        <el-radio-group v-model="payChannelValue" class="channels">
          <el-radio v-for="(label, key) in paymentChannel" :key="key" :value="key" border>{{ label }}</el-radio>
        </el-radio-group>
        <el-alert
          type="info"
          :closable="false"
          title="演示环境为模拟支付网关，点击「确认支付」即视为支付成功。"
        />
      </div>
      <template #footer>
        <el-button @click="payVisible = false">取消</el-button>
        <el-button type="warning" :loading="paying" @click="submitPay">确认支付</el-button>
      </template>
    </el-dialog>

    <!-- 物流弹窗 -->
    <el-dialog v-model="logisticsVisible" title="物流轨迹" width="520px">
      <template v-if="logistics">
        <el-descriptions :column="2" border size="small" class="desc">
          <el-descriptions-item label="承运商">{{ logistics.companyLabel }}</el-descriptions-item>
          <el-descriptions-item label="运单号">{{ logistics.trackingNo }}</el-descriptions-item>
          <el-descriptions-item label="当前状态">{{ logistics.statusLabel }}</el-descriptions-item>
          <el-descriptions-item label="订单号">{{ logistics.orderNo }}</el-descriptions-item>
        </el-descriptions>
        <el-timeline>
          <el-timeline-item
            v-for="(trace, idx) in reversedTraces"
            :key="idx"
            :timestamp="fmt(trace.time)"
            :type="idx === 0 ? 'success' : 'primary'"
          >
            {{ trace.description }}
          </el-timeline-item>
        </el-timeline>
      </template>
    </el-dialog>

    <!-- 售后申请弹窗 -->
    <el-dialog v-model="afterVisible" title="申请售后" width="560px">
      <el-form v-if="afterOrder" :model="afterForm" label-width="90px">
        <el-form-item label="订单号">
          <span>{{ afterOrder.orderNo }}</span>
        </el-form-item>
        <el-form-item label="售后商品">
          <el-select v-model="afterForm.orderItemId" placeholder="选择要售后的商品" style="width: 100%">
            <el-option
              v-for="item in afterOrder.items"
              :key="item.id"
              :value="item.id"
              :label="`${item.productName}（购买 ${item.quantity} 件）`"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="售后类型">
          <el-radio-group v-model="afterForm.type">
            <el-radio value="RETURN">退货</el-radio>
            <el-radio value="REFUND">退款</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="数量">
          <el-input-number v-model="afterForm.quantity" :min="1" :max="afterMaxQuantity" />
        </el-form-item>
        <el-form-item label="问题标题">
          <el-input v-model="afterForm.title" maxlength="100" show-word-limit placeholder="如：收到的杯口有缺口" />
        </el-form-item>
        <el-form-item label="问题描述">
          <el-input
            v-model="afterForm.description"
            type="textarea"
            :rows="3"
            maxlength="1000"
            show-word-limit
            placeholder="请描述商品问题、期望的处理方式"
          />
        </el-form-item>
        <el-form-item label="问题图片">
          <el-upload
            ref="afterUploadRef"
            list-type="picture-card"
            :limit="3"
            :http-request="uploadImage"
            :on-remove="syncImages"
            :on-success="syncImages"
          >
            <span class="plus">+</span>
          </el-upload>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="afterVisible = false">取消</el-button>
        <el-button type="warning" :loading="afterSubmitting" @click="submitAfterSale">提交申请</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import http from '../api'
import {
  orderStatus,
  orderStatusType,
  ORDER_FLOW,
  paymentChannel
} from '../utils/status'

const router = useRouter()
const orders = ref([])
const statusFilter = ref('')

const payVisible = ref(false)
const paying = ref(false)
const payOrder = ref(null)
const payChannelValue = ref('ALIPAY')

const logisticsVisible = ref(false)
const logistics = ref(null)

const afterVisible = ref(false)
const afterOrder = ref(null)
const afterSubmitting = ref(false)
const afterUploadRef = ref()
const afterForm = ref({
  orderItemId: null,
  type: 'REFUND',
  quantity: 1,
  title: '',
  description: '',
  images: []
})

const filtered = computed(() =>
  statusFilter.value ? orders.value.filter((o) => o.status === statusFilter.value) : orders.value
)

const reversedTraces = computed(() =>
  logistics.value ? [...logistics.value.traces].reverse() : []
)

const afterMaxQuantity = computed(() => {
  if (!afterOrder.value) return 1
  const item = afterOrder.value.items.find((i) => i.id === afterForm.value.orderItemId)
  return item ? item.quantity : 1
})

function fmt(v) {
  return v ? String(v).replace('T', ' ').slice(0, 19) : ''
}

function stepActive(row) {
  if (row.status === 'CANCELED') {
    if (row.shippedAt) return 5
    if (row.preparedAt) return 4
    if (row.confirmedAt) return 3
    if (row.paidAt) return 2
    return 1
  }
  const idx = ORDER_FLOW.indexOf(row.status)
  return idx < 0 ? 0 : idx + 1
}

async function load() {
  orders.value = await http.get('/customer/orders')
}

async function cancel(row) {
  const { value } = await ElMessageBox.prompt(
    `确认取消订单 ${row.orderNo}？取消后库存将恢复，已付款将自动退款。`,
    '取消订单',
    {
      inputPlaceholder: '取消原因（可选）',
      confirmButtonText: '确认取消',
      cancelButtonText: '返回',
      type: 'warning'
    }
  )
  try {
    await http.post(`/customer/orders/${row.id}/cancel`, { reason: value || '' })
    ElMessage.success('订单已取消')
    await load()
  } catch (e) {
    /* 拦截器已提示错误 */
  }
}

function openPay(row) {
  payOrder.value = row
  payChannelValue.value = 'ALIPAY'
  payVisible.value = true
}

async function submitPay() {
  if (!payChannelValue.value) return ElMessage.warning('请选择支付方式')
  paying.value = true
  try {
    await http.post(`/customer/payments/orders/${payOrder.value.id}/pay`, {
      channel: payChannelValue.value
    })
    payVisible.value = false
    ElMessage.success('支付成功')
    await load()
  } catch (e) {
    /* 拦截器已提示错误 */
  } finally {
    paying.value = false
  }
}

async function openLogistics(row) {
  try {
    logistics.value = await http.get(`/customer/orders/${row.id}/logistics`)
    logisticsVisible.value = true
  } catch (e) {
    /* 拦截器已提示错误 */
  }
}

function openAfterSale(row) {
  afterOrder.value = row
  afterForm.value = {
    orderItemId: row.items.length ? row.items[0].id : null,
    type: 'REFUND',
    quantity: 1,
    title: '',
    description: '',
    images: []
  }
  afterUploadRef.value?.clearFiles()
  afterVisible.value = true
}

/** 从上传组件当前文件列表同步图片地址（仅保留已上传成功的） */
function syncImages() {
  afterForm.value.images = (afterUploadRef.value?.uploadFiles || [])
    .map((f) => f.response?.url || f.url)
    .filter((u) => u && !u.startsWith('blob:'))
}

async function uploadImage(options) {
  const formData = new FormData()
  formData.append('file', options.file)
  const url = await http.post('/customer/upload', formData)
  options.onSuccess({ url })
  return url
}

async function submitAfterSale() {
  const f = afterForm.value
  if (!f.orderItemId) return ElMessage.warning('请选择售后商品')
  if (!f.title.trim()) return ElMessage.warning('请填写问题标题')
  if (!f.description.trim()) return ElMessage.warning('请描述商品问题')
  syncImages()
  afterSubmitting.value = true
  try {
    await http.post('/customer/after-sales', {
      orderId: afterOrder.value.id,
      orderItemId: f.orderItemId,
      type: f.type,
      quantity: f.quantity,
      title: f.title.trim(),
      description: f.description.trim(),
      images: f.images.join(',')
    })
    afterVisible.value = false
    ElMessage.success('售后申请已提交，商家将尽快与您联系')
    router.push('/customer/after-sales')
  } catch (e) {
    /* 拦截器已提示错误 */
  } finally {
    afterSubmitting.value = false
  }
}

function logout() {
  localStorage.removeItem('customerToken')
  router.push('/')
}

onMounted(load)
</script>

<style scoped>
.page { min-height: 100vh; background: #fbf8f3; }
.header { display: flex; align-items: center; justify-content: space-between; padding: 14px 28px; background: #fff; border-bottom: 1px solid #eee; }
.logo { font-size: 20px; font-weight: 700; color: #b85042; }
.main { max-width: 1240px; margin: 0 auto; padding: 24px 20px 60px; }
.toolbar { display: flex; align-items: center; justify-content: space-between; margin-bottom: 14px; gap: 12px; flex-wrap: wrap; }
.names { color: #2b2622; }
.count { display: block; font-size: 12px; color: #8a8178; margin-top: 4px; }
.amount { color: #b85042; font-weight: 700; }
.pay { font-size: 13px; color: #4a7c59; }
.expand { padding: 12px 20px 20px; background: #fdfbf8; }
.steps { margin-bottom: 16px; }
.cancel-alert { margin-bottom: 14px; }
.item { display: flex; align-items: center; gap: 10px; }
.thumb { width: 46px; height: 46px; border-radius: 6px; flex: none; }
.delivery { display: flex; flex-wrap: wrap; gap: 18px; margin-top: 12px; font-size: 13px; color: #6b625b; }
.muted { color: #b9b1a8; }
.note { margin-top: 14px; font-size: 12px; color: #8a8178; line-height: 1.8; }
.ops { display: flex; flex-wrap: wrap; gap: 6px; }
.ops :deep(.el-button + .el-button) { margin-left: 0; }
.pay-box { display: flex; flex-direction: column; gap: 14px; }
.pay-line { display: flex; justify-content: space-between; font-size: 14px; color: #5c534c; }
.channels { display: flex; flex-wrap: wrap; gap: 10px; }
.channels :deep(.el-radio) { margin-right: 0; }
.desc { margin-bottom: 16px; }
.plus { font-size: 22px; color: #8a8178; }
</style>
