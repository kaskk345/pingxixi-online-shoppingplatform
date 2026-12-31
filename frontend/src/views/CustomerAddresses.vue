<template>
  <div class="page">
    <header class="header">
      <span class="logo">收货地址</span>
      <div>
        <el-button link @click="$router.push('/')">返回首页</el-button>
        <el-button link @click="$router.push('/cart')">购物车</el-button>
        <el-button link @click="$router.push('/customer/orders')">我的订单</el-button>
      </div>
    </header>

    <div class="main">
      <el-alert
        class="tip"
        type="info"
        :closable="false"
        title="可保存多个收货地址，下单结算时默认选中「默认地址」，也可在结算时临时切换。"
      />

      <div class="grid">
        <div v-for="addr in addresses" :key="addr.id" class="card" :class="{ primary: addr.defaultFlag }">
          <div class="card-head">
            <span class="receiver">{{ addr.receiverName }}</span>
            <el-tag size="small" effect="plain">{{ addr.phone }}</el-tag>
            <el-tag v-if="addr.tag" size="small" type="info">{{ addr.tag }}</el-tag>
            <el-tag v-if="addr.defaultFlag" size="small" type="warning">默认</el-tag>
          </div>
          <div class="text">{{ addr.address }}</div>
          <div class="actions">
            <el-button v-if="!addr.defaultFlag" link type="primary" @click="setDefault(addr)">设为默认</el-button>
            <el-button link @click="openEdit(addr)">编辑</el-button>
            <el-button link type="danger" @click="remove(addr)">删除</el-button>
          </div>
        </div>

        <div class="card add" @click="openCreate">
          <div class="plus">+</div>
          <div>新增收货地址</div>
        </div>
      </div>

      <el-empty v-if="!addresses.length" description="还没有收货地址，点击上方卡片新增" />
    </div>

    <el-dialog v-model="visible" :title="form.id ? '编辑收货地址' : '新增收货地址'" width="480px">
      <el-form :model="form" label-width="80px">
        <el-form-item label="收货人">
          <el-input v-model="form.receiverName" maxlength="50" placeholder="请输入收货人姓名" />
        </el-form-item>
        <el-form-item label="手机号">
          <el-input v-model="form.phone" maxlength="11" placeholder="请输入 11 位手机号" />
        </el-form-item>
        <el-form-item label="详细地址">
          <el-input v-model="form.address" type="textarea" :rows="2" maxlength="255" placeholder="省市区 + 街道门牌号" />
        </el-form-item>
        <el-form-item label="标签">
          <el-radio-group v-model="form.tag">
            <el-radio-button value="家">家</el-radio-button>
            <el-radio-button value="公司">公司</el-radio-button>
            <el-radio-button value="学校">学校</el-radio-button>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="默认地址">
          <el-switch v-model="form.defaultFlag" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="visible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submit">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import http from '../api'

const addresses = ref([])
const visible = ref(false)
const submitting = ref(false)
const form = ref({ id: null, receiverName: '', phone: '', address: '', tag: '家', defaultFlag: false })

async function load() {
  addresses.value = await http.get('/customer/addresses')
}

function openCreate() {
  form.value = { id: null, receiverName: '', phone: '', address: '', tag: '家', defaultFlag: !addresses.value.length }
  visible.value = true
}

function openEdit(addr) {
  form.value = {
    id: addr.id,
    receiverName: addr.receiverName,
    phone: addr.phone,
    address: addr.address,
    tag: addr.tag || '家',
    defaultFlag: addr.defaultFlag
  }
  visible.value = true
}

async function submit() {
  const f = form.value
  if (!f.receiverName.trim()) return ElMessage.warning('请填写收货人')
  if (!/^1\d{10}$/.test(f.phone)) return ElMessage.warning('请填写正确的 11 位手机号')
  if (!f.address.trim()) return ElMessage.warning('请填写详细地址')
  submitting.value = true
  try {
    const payload = {
      receiverName: f.receiverName.trim(),
      phone: f.phone,
      address: f.address.trim(),
      tag: f.tag,
      defaultFlag: f.defaultFlag
    }
    if (f.id) {
      await http.put(`/customer/addresses/${f.id}`, payload)
      ElMessage.success('地址已更新')
    } else {
      await http.post('/customer/addresses', payload)
      ElMessage.success('地址已新增')
    }
    visible.value = false
    await load()
  } catch (e) {
    /* 拦截器已提示错误 */
  } finally {
    submitting.value = false
  }
}

async function setDefault(addr) {
  await http.post(`/customer/addresses/${addr.id}/default`)
  ElMessage.success('已设为默认地址')
  await load()
}

async function remove(addr) {
  await ElMessageBox.confirm(`确认删除「${addr.receiverName} ${addr.address}」？`, '提示', { type: 'warning' })
  await http.delete(`/customer/addresses/${addr.id}`)
  ElMessage.success('已删除')
  await load()
}

onMounted(load)
</script>

<style scoped>
.page { min-height: 100vh; background: #fbf8f3; }
.header { display: flex; align-items: center; justify-content: space-between; padding: 14px 28px; background: #fff; border-bottom: 1px solid #eee; }
.logo { font-size: 20px; font-weight: 700; color: #b85042; }
.main { max-width: 1080px; margin: 0 auto; padding: 24px 20px 60px; }
.tip { margin-bottom: 16px; }
.grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(320px, 1fr)); gap: 16px; }
.card { background: #fff; border: 1px solid #eee; border-radius: 12px; padding: 18px; box-shadow: 0 4px 14px rgba(0, 0, 0, 0.04); display: flex; flex-direction: column; gap: 12px; }
.card.primary { border-color: #e3b7ad; }
.card-head { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
.receiver { font-weight: 700; color: #2b2622; font-size: 16px; }
.text { color: #5c534c; font-size: 14px; line-height: 1.6; }
.actions { display: flex; gap: 10px; margin-top: auto; }
.add { align-items: center; justify-content: center; color: #8a8178; cursor: pointer; border-style: dashed; min-height: 130px; }
.add:hover { border-color: #b85042; color: #b85042; }
.plus { font-size: 30px; line-height: 1; }
</style>
