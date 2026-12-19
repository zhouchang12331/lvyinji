<script setup lang="ts">
import ShopIcon from './components/ShopIcon.vue'
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useAuth } from './auth'
import { errorText } from './api'

const auth = useAuth()
const route = useRoute()
const router = useRouter()
const admin = computed(() => route.path.startsWith('/admin'))
async function logout() {
  try { await auth.logout(); await router.push('/') }
  catch (error) { ElMessage.error(errorText(error)) }
}
</script>

<template>
  <header class="topbar">
    <div class="nav-wrap">
      <RouterLink to="/" class="brand" aria-label="绿茵集首页"><svg class="crest" viewBox="0 0 40 40" aria-hidden="true"><path fill="#105b43" d="M2 6 20 1l18 5-2 18-16 15L4 24Z"/><path fill="#d8ff73" d="m6 19 11-13 5-1-15 19zm4 7L28 6l5 2-19 21zm7 5 16-17-1 8-12 12z"/></svg>绿茵集</RouterLink>
      <nav class="navigation" aria-label="主导航">
        <RouterLink to="/">商店</RouterLink>
      </nav>
      <nav class="navigation user-nav" aria-label="账户导航">
        <template v-if="auth.isAdmin"><RouterLink to="/admin">管理台</RouterLink></template>
        <template v-else><RouterLink to="/cart" aria-label="购物袋"><ShopIcon name="bag"/><span>购物袋</span></RouterLink><RouterLink v-if="auth.user" to="/orders" aria-label="历史订单"><ShopIcon name="orders"/><span>历史订单</span></RouterLink></template>
        <RouterLink v-if="auth.user && !auth.isAdmin" to="/profile" :aria-label="auth.user.username"><ShopIcon name="user"/><span>{{ auth.user.username }}</span></RouterLink>
        <button v-if="auth.user" class="link" @click="logout">退出</button>
        <RouterLink v-else class="nav-login" to="/login"><ShopIcon name="user"/>登录</RouterLink>
      </nav>
    </div>
  </header>
  <RouterView />
  <footer v-if="!admin" class="footer">
    <div class="container footer-inner"><span class="brand">绿茵集</span><span>足球装备与球迷周边</span></div>
  </footer>
</template>


