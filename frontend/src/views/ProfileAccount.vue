<script setup lang="ts">
import { reactive } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { api, errorText, resetCsrf } from '../api'
import { useAuth } from '../auth'
const auth = useAuth()
const router = useRouter()
const passwords = reactive({oldPassword:'',password:'',confirmPassword:''})
async function changePassword() {
  if (passwords.password !== passwords.confirmPassword) return ElMessage.error('两次输入的新密码不一致')
  try {
    await api.put('/auth/password',passwords)
    resetCsrf(); await auth.refresh(); await router.push('/login'); ElMessage.success('密码已修改，请重新登录')
  } catch (exception) { ElMessage.error(errorText(exception)) }
}
</script>

<template>
  <form class="panel stack" @submit.prevent="changePassword">
    <p class="meta">登录账号 · {{ auth.user?.username }}</p>
    <h2>修改密码</h2>
    <label>原密码<input v-model="passwords.oldPassword" type="password" required autocomplete="current-password"></label>
    <label>新密码<input v-model="passwords.password" type="password" required minlength="8" autocomplete="new-password"></label>
    <label>确认新密码<input v-model="passwords.confirmPassword" type="password" required autocomplete="new-password"></label>
    <button class="button">修改密码</button>
  </form>
</template>
