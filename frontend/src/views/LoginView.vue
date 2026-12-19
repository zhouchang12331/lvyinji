<script setup lang="ts">
import { ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { api, errorText } from '../api'
import { useAuth } from '../auth'

const route = useRoute()
const router = useRouter()
const auth = useAuth()
const registering = ref(false)
const username = ref('')
const password = ref('')
const confirmation = ref('')
const busy = ref(false)
const error = ref('')
async function submit() {
  busy.value = true
  error.value = ''
  try {
    if (registering.value) {
      await api.post('/auth/register', { username: username.value, password: password.value, confirmPassword: confirmation.value })
    }
    await auth.login(username.value, password.value)
    const next = typeof route.query.next === 'string' && route.query.next.startsWith('/') && !route.query.next.startsWith('//')
      ? route.query.next : auth.isAdmin ? '/admin' : '/'
    await router.replace(next)
  } catch (exception) { error.value = errorText(exception) }
  finally { busy.value = false }
}
</script>
<template>
  <main class="container narrow page-space">
    <div class="panel auth-panel">
      <h1>{{ registering ? '创建账号' : '登录绿茵集' }}</h1>
      <form class="stack" @submit.prevent="submit">
        <label>用户名<input v-model="username" required autocomplete="username" placeholder="输入用户名"></label>
        <label>密码<input v-model="password" required :autocomplete="registering ? 'new-password' : 'current-password'" type="password" placeholder="输入密码"></label>
        <label v-if="registering">确认密码<input v-model="confirmation" required type="password" autocomplete="new-password" placeholder="再次输入密码"></label>
        <p v-if="error" class="notice error" role="alert">{{ error }}</p>
        <button class="button" :disabled="busy">{{ busy ? '处理中…' : registering ? '注册并登录' : '登录' }}</button>
      </form>
      <button class="link green" @click="registering = !registering; error = ''">{{ registering ? '已有账号，去登录' : '还没有账号？注册顾客账号' }}</button>
    </div>
  </main>
</template>

