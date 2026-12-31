<template>
  <div class="login-wrap">
    <el-card class="login-card">
      <h2>客户登录</h2>
      <el-tabs v-model="tab">
        <el-tab-pane label="密码登录" name="pwd">
          <el-form @submit.prevent>
            <el-form-item>
              <el-input v-model="form.username" placeholder="用户名" />
            </el-form-item>
            <el-form-item>
              <el-input v-model="form.password" type="password" placeholder="密码" show-password @keyup.enter="login" />
            </el-form-item>
            <el-button type="primary" style="width: 100%" @click="login">登录</el-button>
          </el-form>
        </el-tab-pane>

        <el-tab-pane label="手机号登录" name="phone">
          <p class="tip">智能体对话下单时用手机号登记过，可在此直接登录查看订单</p>
          <el-form @submit.prevent>
            <el-form-item>
              <el-input v-model="phoneForm.phone" placeholder="手机号" maxlength="11" />
            </el-form-item>
            <el-form-item>
              <div class="code-row">
                <el-input v-model="phoneForm.code" placeholder="验证码" maxlength="6" @keyup.enter="loginByPhone" />
                <el-button :disabled="counting > 0" @click="sendCode">
                  {{ counting > 0 ? counting + 's' : '获取验证码' }}
                </el-button>
              </div>
            </el-form-item>
            <el-button type="primary" style="width: 100%" @click="loginByPhone">登录</el-button>
          </el-form>
        </el-tab-pane>
      </el-tabs>

      <p class="hint">还没有账号？<router-link to="/customer/register">立即注册</router-link></p>
      <p class="hint">默认测试账号 buyer1 / 123456</p>
      <router-link to="/" class="back">← 返回首页</router-link>
    </el-card>
  </div>
</template>

<script setup>
import { ref } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'
import http from '../api'

const form = ref({ username: '', password: '' })
const phoneForm = ref({ phone: '', code: '' })
const tab = ref('pwd')
const counting = ref(0)
const router = useRouter()
const route = useRoute()

function afterLogin(token) {
  localStorage.setItem('customerToken', token)
  ElMessage.success('登录成功')
  // 智能体带过来的订单号，登录后直接落到订单页
  const orderNo = route.query.orderNo
  router.push(orderNo ? { path: '/customer/orders', query: { orderNo } } : '/customer/orders')
}

async function login() {
  const r = await http.post('/customer/login', form.value)
  afterLogin(r.token)
}

async function sendCode() {
  if (!/^1[3-9]\d{9}$/.test(phoneForm.value.phone)) {
    ElMessage.warning('请输入正确的手机号')
    return
  }
  const r = await http.post('/customer/send-code', { phone: phoneForm.value.phone })
  ElMessage.success('验证码已生成：' + r.code)
  phoneForm.value.code = r.code
  counting.value = 60
  const timer = setInterval(() => {
    counting.value -= 1
    if (counting.value <= 0) clearInterval(timer)
  }, 1000)
}

async function loginByPhone() {
  if (!phoneForm.value.phone || !phoneForm.value.code) {
    ElMessage.warning('请填写手机号和验证码')
    return
  }
  const r = await http.post('/customer/login-by-phone', phoneForm.value)
  afterLogin(r.token)
}
</script>

<style scoped>
.login-wrap { height: 100vh; display: flex; align-items: center; justify-content: center; background: #fbf8f3; }
.login-card { width: 380px; }
.login-card h2 { text-align: center; margin-bottom: 20px; color: #2b2622; }
.hint { text-align: center; color: #999; font-size: 13px; margin: 10px 0; }
.back { display: block; text-align: center; color: #b85042; font-size: 13px; }
.tip { color: #999; font-size: 12px; margin: 0 0 12px; line-height: 1.5; }
.code-row { display: flex; gap: 8px; width: 100%; }
</style>
