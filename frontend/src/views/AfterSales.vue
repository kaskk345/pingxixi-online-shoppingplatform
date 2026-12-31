<template>
  <div class="page">
    <header class="header">
      <span class="logo">我的售后</span>
      <div>
        <el-button link @click="$router.push('/')">返回首页</el-button>
        <el-button link @click="$router.push('/customer/orders')">我的订单</el-button>
        <el-button link @click="$router.push('/customer/addresses')">收货地址</el-button>
      </div>
    </header>

    <div class="main">
      <div class="toolbar">
        <el-radio-group v-model="statusFilter" size="small">
          <el-radio-button value="">全部</el-radio-button>
          <el-radio-button v-for="(label, key) in afterSaleStatus" :key="key" :value="key">{{ label }}</el-radio-button>
        </el-radio-group>
        <el-button size="small" @click="load">刷新</el-button>
      </div>

      <el-table :data="filtered" border empty-text="暂无售后申请" row-key="id">
        <el-table-column label="售后单号" width="200">
          <template #default="{ row }">
            <el-button link type="primary" @click="openDetail(row)">{{ row.requestNo }}</el-button>
          </template>
        </el-table-column>
        <el-table-column label="商品" min-width="220">
          <template #default="{ row }">
            <div class="item">
              <el-image v-if="row.productImage" :src="row.productImage" class="thumb" fit="cover" />
              <div>
                <div>{{ row.productName }}</div>
                <div class="sub">数量 {{ row.quantity }}</div>
              </div>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="类型" width="90">
          <template #default="{ row }">
            <el-tag size="small" :type="row.type === 'RETURN' ? 'warning' : 'danger'" effect="plain">{{ row.typeLabel }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="title" label="问题标题" min-width="180" show-overflow-tooltip />
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <el-tag :type="afterSaleStatusType[row.status]">{{ row.statusLabel }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="申请时间" width="170">
          <template #default="{ row }">{{ fmt(row.createdAt) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="140">
          <template #default="{ row }">
            <el-button size="small" link @click="openDetail(row)">详情</el-button>
            <el-button v-if="row.closable" size="small" link type="danger" @click="cancel(row)">撤销</el-button>
          </template>
        </el-table-column>
      </el-table>

      <p class="note">规则：商家收到申请后会在线上回复协商结果，处理结果包括退货、退款；退款成功后原支付渠道自动退回。</p>
    </div>

    <el-dialog v-model="visible" title="售后详情" width="620px">
      <template v-if="current">
        <el-descriptions :column="2" border size="small" class="desc">
          <el-descriptions-item label="售后单号">{{ current.requestNo }}</el-descriptions-item>
          <el-descriptions-item label="订单号">{{ current.orderNo }}</el-descriptions-item>
          <el-descriptions-item label="商品">{{ current.productName }}</el-descriptions-item>
          <el-descriptions-item label="售后类型">{{ current.typeLabel }} × {{ current.quantity }}</el-descriptions-item>
          <el-descriptions-item label="状态">
            <el-tag :type="afterSaleStatusType[current.status]" size="small">{{ current.statusLabel }}</el-tag>
          </el-descriptions-item>
          <el-descriptions-item label="申请时间">{{ fmt(current.createdAt) }}</el-descriptions-item>
          <el-descriptions-item label="问题标题" :span="2">{{ current.title }}</el-descriptions-item>
          <el-descriptions-item label="问题描述" :span="2">{{ current.description }}</el-descriptions-item>
          <el-descriptions-item v-if="current.resultTypeLabel" label="处理结果" :span="2">
            <el-tag type="success" size="small">{{ current.resultTypeLabel }}</el-tag>
            <span class="remark">{{ current.resultRemark || '' }}</span>
          </el-descriptions-item>
          <el-descriptions-item v-if="!current.resultTypeLabel && current.resultRemark" label="商家说明" :span="2">
            {{ current.resultRemark }}
          </el-descriptions-item>
        </el-descriptions>

        <div v-if="current.images.length" class="images">
          <div class="label">问题图片</div>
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
          <div class="label">商家协商记录</div>
          <pre v-if="current.sellerReply" class="reply-text">{{ current.sellerReply }}</pre>
          <p v-else class="muted">商家尚未回复，请耐心等待（线下协商后会在此留痕）。</p>
        </div>

        <el-button v-if="current.closable" type="danger" plain @click="cancel(current)">撤销售后申请</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import http from '../api'
import { afterSaleStatus, afterSaleStatusType } from '../utils/status'

const list = ref([])
const statusFilter = ref('')
const visible = ref(false)
const current = ref(null)

const filtered = computed(() =>
  statusFilter.value ? list.value.filter((i) => i.status === statusFilter.value) : list.value
)

function fmt(v) {
  return v ? String(v).replace('T', ' ').slice(0, 19) : ''
}

async function load() {
  list.value = await http.get('/customer/after-sales')
}

function openDetail(row) {
  current.value = row
  visible.value = true
}

async function cancel(row) {
  await ElMessageBox.confirm(`确认撤销售后申请 ${row.requestNo}？`, '提示', { type: 'warning' })
  await http.post(`/customer/after-sales/${row.id}/cancel`)
  ElMessage.success('已撤销')
  visible.value = false
  await load()
}

onMounted(load)
</script>

<style scoped>
.page { min-height: 100vh; background: #fbf8f3; }
.header { display: flex; align-items: center; justify-content: space-between; padding: 14px 28px; background: #fff; border-bottom: 1px solid #eee; }
.logo { font-size: 20px; font-weight: 700; color: #b85042; }
.main { max-width: 1180px; margin: 0 auto; padding: 24px 20px 60px; }
.toolbar { display: flex; align-items: center; justify-content: space-between; margin-bottom: 14px; gap: 12px; flex-wrap: wrap; }
.item { display: flex; align-items: center; gap: 10px; }
.thumb { width: 44px; height: 44px; border-radius: 6px; flex: none; }
.sub { font-size: 12px; color: #8a8178; margin-top: 4px; }
.note { margin-top: 14px; font-size: 12px; color: #8a8178; }
.desc { margin-bottom: 14px; }
.images { margin-bottom: 14px; }
.images .label, .reply .label { font-size: 13px; color: #8a8178; margin-bottom: 8px; }
.proof { width: 90px; height: 90px; border-radius: 8px; margin-right: 10px; }
.reply-text { white-space: pre-wrap; background: #fdfbf8; border: 1px solid #f0e7dc; border-radius: 8px; padding: 12px; font-size: 13px; color: #5c534c; font-family: inherit; line-height: 1.7; }
.muted { font-size: 13px; color: #8a8178; }
.remark { margin-left: 8px; color: #5c534c; }
</style>
