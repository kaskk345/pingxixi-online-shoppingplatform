<template>
  <div>
    <div class="toolbar">
      <el-select v-model="status" placeholder="全部状态" clearable style="width: 160px" @change="reload">
        <el-option v-for="(label, key) in orderStatus" :key="key" :label="label" :value="key" />
      </el-select>
      <el-button @click="load">刷新</el-button>
      <el-tag type="warning" style="margin-left: 12px">
        流程：待支付 → 已支付 → 商家确认 → 备货完成 → 已发货 → 已完成
      </el-tag>
    </div>

    <el-table :data="orders" border>
      <el-table-column prop="orderNo" label="订单号" width="200" />
      <el-table-column label="客户" width="140">
        <template #default="{ row }">
          <div>{{ row.buyerName }}</div>
          <div class="sub">{{ row.buyerPhone }}</div>
        </template>
      </el-table-column>
      <el-table-column label="商品" min-width="200">
        <template #default="{ row }">
          <span class="names">{{ row.items.map((i) => i.productName).join('、') }}</span>
          <span class="sub">共 {{ row.itemCount }} 件</span>
        </template>
      </el-table-column>
      <el-table-column label="金额" width="105">
        <template #default="{ row }"><span class="amount">¥ {{ row.totalAmount }}</span></template>
      </el-table-column>
      <el-table-column label="支付" width="100">
        <template #default="{ row }">
          <span v-if="row.payChannelLabel" class="pay">{{ row.payChannelLabel }}</span>
          <span v-else class="sub">未支付</span>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="100">
        <template #default="{ row }">
          <el-tag :type="orderStatusType[row.status]">{{ row.statusLabel }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="物流" width="150">
        <template #default="{ row }">
          <span v-if="row.trackingNo" class="logi">{{ row.logisticsCompanyLabel }}<br />{{ row.trackingNo }}</span>
          <span v-else class="sub">—</span>
        </template>
      </el-table-column>
      <el-table-column label="下单时间" width="160">
        <template #default="{ row }">{{ fmt(row.createdAt) }}</template>
      </el-table-column>
      <el-table-column label="操作" width="250">
        <template #default="{ row }">
          <div class="ops">
            <el-button v-if="row.status === 'PAID'" size="small" type="primary" @click="advance('confirm', row)">确认订单</el-button>
            <el-button v-if="row.status === 'CONFIRMED'" size="small" type="primary" @click="advance('prepare', row)">备货完成</el-button>
            <el-button v-if="row.status === 'PREPARED'" size="small" type="success" @click="openShip(row)">发货</el-button>
            <el-button v-if="row.status === 'SHIPPED'" size="small" type="success" @click="advance('complete', row)">交易完成</el-button>
            <el-button v-if="row.cancellableBySeller" size="small" type="danger" plain @click="cancel(row)">取消</el-button>
            <el-button size="small" link @click="openDetail(row)">详情</el-button>
          </div>
        </template>
      </el-table-column>
    </el-table>

    <el-pagination
      class="pager"
      layout="total, prev, pager, next"
      :total="total"
      :page-size="size"
      :current-page="page"
      @current-change="handlePageChange"
    />

    <el-dialog v-model="detailVisible" title="订单详情" width="760px">
      <template v-if="current">
        <el-steps :active="stepActive(current)" finish-status="success" align-center class="steps">
          <el-step title="待支付" :description="fmt(current.createdAt)" />
          <el-step title="已支付" :description="fmt(current.paidAt)" />
          <el-step title="商家确认" :description="fmt(current.confirmedAt)" />
          <el-step title="备货完成" :description="fmt(current.preparedAt)" />
          <el-step title="已发货" :description="fmt(current.shippedAt)" />
          <el-step title="已完成" :description="fmt(current.completedAt)" />
        </el-steps>

        <el-alert
          v-if="current.status === 'CANCELED'"
          type="info"
          :closable="false"
          class="cancel-alert"
          :title="`订单已由${current.canceledBy === 'SELLER' ? '商家' : '客户'}取消${current.cancelReason ? '：' + current.cancelReason : ''}`"
        />

        <el-descriptions :column="2" border size="small" class="desc">
          <el-descriptions-item label="订单号">{{ current.orderNo }}</el-descriptions-item>
          <el-descriptions-item label="状态">{{ current.statusLabel }}</el-descriptions-item>
          <el-descriptions-item label="收货人">{{ current.buyerName }}</el-descriptions-item>
          <el-descriptions-item label="联系电话">{{ current.buyerPhone }}</el-descriptions-item>
          <el-descriptions-item label="收货地址" :span="2">{{ current.address || '—' }}</el-descriptions-item>
          <el-descriptions-item label="买家备注" :span="2">{{ current.remark || '—' }}</el-descriptions-item>
          <el-descriptions-item label="支付方式">{{ current.payChannelLabel || '未支付' }}</el-descriptions-item>
          <el-descriptions-item label="支付时间">{{ fmt(current.paidAt) || '—' }}</el-descriptions-item>
          <el-descriptions-item label="承运商">{{ current.logisticsCompanyLabel || '—' }}</el-descriptions-item>
          <el-descriptions-item label="运单号">
            <span>{{ current.trackingNo || '—' }}</span>
            <el-button v-if="current.trackingNo" link type="primary" @click="openLogistics(current)">查看轨迹</el-button>
          </el-descriptions-item>
        </el-descriptions>

        <el-table :data="current.items" border size="small" class="items">
          <el-table-column prop="productName" label="商品" min-width="200" />
          <el-table-column label="单价" width="100">
            <template #default="{ row }">¥ {{ row.price }}</template>
          </el-table-column>
          <el-table-column prop="quantity" label="数量" width="80" />
          <el-table-column label="小计" width="110">
            <template #default="{ row }">¥ {{ row.subtotal }}</template>
          </el-table-column>
        </el-table>
        <div class="total">合计：<b>¥ {{ current.totalAmount }}</b></div>

        <div class="after-sales">
          <div class="label">售后申请</div>
          <el-table v-if="afterSales.length" :data="afterSales" border size="small">
            <el-table-column prop="requestNo" label="售后单号" width="180" />
            <el-table-column prop="productName" label="商品" min-width="140" />
            <el-table-column prop="typeLabel" label="类型" width="80" />
            <el-table-column prop="statusLabel" label="状态" width="90" />
            <el-table-column label="操作" width="90">
              <template #default>
                <el-button link type="primary" @click="$router.push('/seller/after-sales')">去处理</el-button>
              </template>
            </el-table-column>
          </el-table>
          <p v-else class="sub">该订单暂无售后申请。</p>
        </div>
      </template>
    </el-dialog>

    <!-- 发货弹窗 -->
    <el-dialog v-model="shipVisible" title="发货登记" width="460px">
      <el-form :model="shipForm" label-width="90px">
        <el-form-item label="订单号">
          <span>{{ shipOrder?.orderNo }}</span>
        </el-form-item>
        <el-form-item label="快递公司">
          <el-select v-model="shipForm.company" placeholder="请选择物流服务商" style="width: 100%">
            <el-option v-for="(label, key) in logisticsCompany" :key="key" :value="key" :label="label" />
          </el-select>
        </el-form-item>
        <el-form-item label="运单号">
          <el-input v-model="shipForm.trackingNo" maxlength="40" placeholder="请输入快递运单号，客户可据此查询物流" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="shipVisible = false">取消</el-button>
        <el-button type="success" :loading="shipping" @click="submitShip">确认发货</el-button>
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
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import http from '../../api'
import { orderStatus, orderStatusType, ORDER_FLOW, logisticsCompany } from '../../utils/status'

const orders = ref([])
const status = ref('')
const page = ref(1)
const size = ref(20)
const total = ref(0)
const detailVisible = ref(false)
const current = ref(null)
const afterSales = ref([])

const shipVisible = ref(false)
const shipping = ref(false)
const shipOrder = ref(null)
const shipForm = ref({ company: 'SF', trackingNo: '' })

const logisticsVisible = ref(false)
const logistics = ref(null)

const reversedTraces = computed(() =>
  logistics.value ? [...logistics.value.traces].reverse() : []
)

const actionText = {
  confirm: '确认该订单',
  prepare: '标记备货完成',
  complete: '标记交易完成（不可再取消）'
}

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
  const params = { page: page.value - 1, size: size.value }
  if (status.value) params.status = status.value
  const res = await http.get('/seller/orders', { params })
  orders.value = res.content
  total.value = res.totalElements
}

function reload() {
  page.value = 1
  load()
}

function handlePageChange(p) {
  page.value = p
  load()
}

async function advance(action, row) {
  await ElMessageBox.confirm(`确认${actionText[action]}？`, '提示', { type: 'warning' })
  await http.post(`/seller/orders/${row.id}/${action}`)
  ElMessage.success('操作成功')
  await load()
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
    await http.post(`/seller/orders/${row.id}/cancel`, { reason: value || '' })
    ElMessage.success('订单已取消')
    await load()
  } catch (e) {
    /* 拦截器已提示错误 */
  }
}

function openShip(row) {
  shipOrder.value = row
  shipForm.value = { company: 'SF', trackingNo: '' }
  shipVisible.value = true
}

async function submitShip() {
  if (!shipForm.value.company) return ElMessage.warning('请选择快递公司')
  if (!shipForm.value.trackingNo.trim()) return ElMessage.warning('请填写运单号')
  shipping.value = true
  try {
    await http.post(`/seller/orders/${shipOrder.value.id}/ship`, {
      company: shipForm.value.company,
      trackingNo: shipForm.value.trackingNo.trim()
    })
    shipVisible.value = false
    ElMessage.success('发货成功，客户可查询物流')
    await load()
  } catch (e) {
    /* 拦截器已提示错误 */
  } finally {
    shipping.value = false
  }
}

async function openDetail(row) {
  current.value = row
  detailVisible.value = true
  try {
    afterSales.value = await http.get(`/seller/after-sales/orders/${row.id}`)
  } catch (e) {
    afterSales.value = []
  }
}

async function openLogistics(row) {
  try {
    logistics.value = await http.get(`/seller/orders/${row.id}/logistics`)
    logisticsVisible.value = true
  } catch (e) {
    /* 拦截器已提示错误 */
  }
}

onMounted(load)
</script>

<style scoped>
.toolbar { display: flex; align-items: center; gap: 12px; margin-bottom: 16px; flex-wrap: wrap; }
.sub { display: block; font-size: 12px; color: #8a8178; margin-top: 4px; }
.names { color: #2b2622; }
.amount { color: #b85042; font-weight: 700; }
.pay { font-size: 13px; color: #4a7c59; }
.logi { font-size: 12px; color: #5c534c; line-height: 1.5; }
.ops { display: flex; flex-wrap: wrap; gap: 6px; }
.ops :deep(.el-button + .el-button) { margin-left: 0; }
.pager { margin-top: 16px; justify-content: center; }
.steps { margin-bottom: 16px; }
.cancel-alert { margin-bottom: 14px; }
.desc { margin-bottom: 14px; }
.total { margin-top: 10px; text-align: right; }
.after-sales { margin-top: 18px; }
.after-sales .label { font-size: 13px; color: #8a8178; margin-bottom: 8px; }
</style>
