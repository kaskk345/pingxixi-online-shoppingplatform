<template>
  <div>
    <div class="toolbar">
      <el-select v-model="status" placeholder="全部状态" clearable style="width: 160px" @change="reload">
        <el-option v-for="(label, key) in afterSaleStatus" :key="key" :label="label" :value="key" />
      </el-select>
      <el-button @click="load">刷新</el-button>
      <el-tag type="warning" style="margin-left: 12px">
        流程：客户提交 → 商家线下协商并回复 → 登记处理结果（退货 / 退款）或驳回
      </el-tag>
    </div>

    <el-table :data="list" border empty-text="暂无售后申请">
      <el-table-column label="售后单号" width="190">
        <template #default="{ row }">
          <el-button link type="primary" @click="open(row)">{{ row.requestNo }}</el-button>
        </template>
      </el-table-column>
      <el-table-column label="商品" min-width="180">
        <template #default="{ row }">
          <div>{{ row.productName }}</div>
          <span class="sub">数量 {{ row.quantity }} · 订单 {{ row.orderNo }}</span>
        </template>
      </el-table-column>
      <el-table-column label="客户" width="130">
        <template #default="{ row }">
          <div>{{ row.buyerName }}</div>
          <span class="sub">{{ row.buyerPhone }}</span>
        </template>
      </el-table-column>
      <el-table-column label="类型" width="80">
        <template #default="{ row }">
          <el-tag size="small" :type="row.type === 'RETURN' ? 'warning' : 'danger'" effect="plain">{{ row.typeLabel }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="title" label="问题标题" min-width="160" show-overflow-tooltip />
      <el-table-column label="状态" width="95">
        <template #default="{ row }">
          <el-tag :type="afterSaleStatusType[row.status]">{{ row.statusLabel }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="申请时间" width="165">
        <template #default="{ row }">{{ fmt(row.createdAt) }}</template>
      </el-table-column>
      <el-table-column label="操作" width="90">
        <template #default="{ row }">
          <el-button size="small" link type="primary" @click="open(row)">处理</el-button>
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

    <el-dialog v-model="visible" title="售后处理" width="680px">
      <template v-if="current">
        <el-descriptions :column="2" border size="small" class="desc">
          <el-descriptions-item label="售后单号">{{ current.requestNo }}</el-descriptions-item>
          <el-descriptions-item label="状态">
            <el-tag :type="afterSaleStatusType[current.status]" size="small">{{ current.statusLabel }}</el-tag>
          </el-descriptions-item>
          <el-descriptions-item label="订单号">{{ current.orderNo }}</el-descriptions-item>
          <el-descriptions-item label="申请类型">{{ current.typeLabel }} × {{ current.quantity }}</el-descriptions-item>
          <el-descriptions-item label="客户">{{ current.buyerName }}</el-descriptions-item>
          <el-descriptions-item label="联系电话">{{ current.buyerPhone }}</el-descriptions-item>
          <el-descriptions-item label="商品" :span="2">{{ current.productName }}</el-descriptions-item>
          <el-descriptions-item label="问题标题" :span="2">{{ current.title }}</el-descriptions-item>
          <el-descriptions-item label="问题描述" :span="2">{{ current.description }}</el-descriptions-item>
          <el-descriptions-item v-if="current.resultTypeLabel" label="处理结果" :span="2">
            <el-tag type="success" size="small">{{ current.resultTypeLabel }}</el-tag>
            <span class="remark">{{ current.resultRemark || '' }}</span>
          </el-descriptions-item>
        </el-descriptions>

        <div v-if="current.images.length" class="images">
          <div class="label">客户上传的问题图片</div>
          <el-image
            v-for="(img, idx) in current.images"
            :key="idx"
            :src="img"
            :preview-src-list="current.images"
            :initial-index="idx"
            class="proof"
            fit="cover"
          />
        </div>

        <div class="reply">
          <div class="label">协商记录</div>
          <pre v-if="current.sellerReply" class="reply-text">{{ current.sellerReply }}</pre>
          <p v-else class="sub">暂无协商记录。</p>
        </div>

        <template v-if="current.closable">
          <el-divider content-position="left">线下协商后回复客户</el-divider>
          <el-input
            v-model="replyContent"
            type="textarea"
            :rows="2"
            maxlength="300"
            show-word-limit
            placeholder="如：已与客户电话协商，同意退货，请寄回后为您退款"
          />
          <div class="row">
            <el-button type="primary" :loading="submitting" @click="submitReply">发送协商回复</el-button>
          </div>

          <el-divider content-position="left">登记处理结果</el-divider>
          <div class="row">
            <el-radio-group v-model="resultType">
              <el-radio value="RETURN">退货</el-radio>
              <el-radio value="REFUND">退款（自动退回支付渠道）</el-radio>
            </el-radio-group>
          </div>
          <el-input
            v-model="resultRemark"
            type="textarea"
            :rows="2"
            maxlength="300"
            placeholder="处理说明（可选）"
            class="remark-input"
          />
          <div class="row">
            <el-button type="success" :loading="submitting" @click="submitResolve">确认处理结果</el-button>
            <el-button type="danger" plain :loading="submitting" @click="submitReject">驳回申请</el-button>
          </div>
        </template>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import http from '../../api'
import { afterSaleStatus, afterSaleStatusType } from '../../utils/status'

const list = ref([])
const status = ref('')
const page = ref(1)
const size = ref(20)
const total = ref(0)

const visible = ref(false)
const current = ref(null)
const submitting = ref(false)
const replyContent = ref('')
const resultType = ref('REFUND')
const resultRemark = ref('')

function fmt(v) {
  return v ? String(v).replace('T', ' ').slice(0, 19) : ''
}

async function load() {
  const params = { page: page.value - 1, size: size.value }
  if (status.value) params.status = status.value
  const res = await http.get('/seller/after-sales', { params })
  list.value = res.content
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

function open(row) {
  current.value = row
  replyContent.value = ''
  resultType.value = row.type || 'REFUND'
  resultRemark.value = ''
  visible.value = true
}

async function refreshCurrent(res) {
  current.value = res
  await load()
}

async function submitReply() {
  if (!replyContent.value.trim()) return ElMessage.warning('请填写协商内容')
  submitting.value = true
  try {
    const res = await http.post(`/seller/after-sales/${current.value.id}/reply`, {
      content: replyContent.value.trim()
    })
    ElMessage.success('回复已发送，客户可在「我的售后」查看')
    replyContent.value = ''
    await refreshCurrent(res)
  } catch (e) {
    /* 拦截器已提示错误 */
  } finally {
    submitting.value = false
  }
}

async function submitResolve() {
  const label = resultType.value === 'RETURN' ? '退货' : '退款'
  await ElMessageBox.confirm(
    resultType.value === 'REFUND'
      ? '确认按「退款」处理？系统会把对应支付单置为已退款。'
      : '确认按「退货」处理？',
    '处理结果确认',
    { type: 'warning' }
  )
  submitting.value = true
  try {
    const res = await http.post(`/seller/after-sales/${current.value.id}/resolve`, {
      resultType: resultType.value,
      remark: resultRemark.value.trim()
    })
    ElMessage.success(`已登记处理结果：${label}`)
    await refreshCurrent(res)
  } catch (e) {
    /* 拦截器已提示错误 */
  } finally {
    submitting.value = false
  }
}

async function submitReject() {
  const { value } = await ElMessageBox.prompt('请填写驳回原因（可选）', '驳回售后申请', {
    inputPlaceholder: '如：商品已超出售后时效',
    confirmButtonText: '确认驳回',
    cancelButtonText: '返回',
    type: 'warning'
  })
  submitting.value = true
  try {
    const res = await http.post(`/seller/after-sales/${current.value.id}/reject`, {
      remark: value || ''
    })
    ElMessage.success('已驳回该售后申请')
    await refreshCurrent(res)
  } catch (e) {
    /* 拦截器已提示错误 */
  } finally {
    submitting.value = false
  }
}

onMounted(load)
</script>

<style scoped>
.toolbar { display: flex; align-items: center; gap: 12px; margin-bottom: 16px; flex-wrap: wrap; }
.sub { display: block; font-size: 12px; color: #8a8178; margin-top: 4px; }
.pager { margin-top: 16px; justify-content: center; }
.desc { margin-bottom: 14px; }
.images .label, .reply .label { font-size: 13px; color: #8a8178; margin-bottom: 8px; }
.proof { width: 96px; height: 96px; border-radius: 8px; margin-right: 10px; }
.reply-text { white-space: pre-wrap; background: #fdfbf8; border: 1px solid #f0e7dc; border-radius: 8px; padding: 12px; font-size: 13px; color: #5c534c; font-family: inherit; line-height: 1.7; margin: 0 0 8px; }
.row { display: flex; align-items: center; gap: 10px; margin-top: 10px; }
.remark-input { margin-top: 10px; }
.remark { margin-left: 8px; color: #5c534c; }
</style>
