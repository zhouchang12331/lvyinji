<script setup lang="ts">
import { useRoute } from 'vue-router'
import ShopIcon from '../components/ShopIcon.vue'
import { useAuth } from '../auth'

const auth = useAuth()
const route = useRoute()
const sections = [
  { path:'info', icon:'user', title:'个人资料', hint:'修改昵称和手机号' },
  { path:'addresses', icon:'pin', title:'我的地址', hint:'管理收货地址和默认地址' },
  { path:'account', icon:'lock', title:'账户管理', hint:'查看登录账号和修改密码' },
] as const
</script>

<template>
  <main class="container page-space profile">
    <template v-if="!route.meta.title">
      <header class="profile-banner">
        <h1>个人中心</h1>
        <p>{{ auth.user?.username }}</p>
      </header>
      <nav aria-label="个人中心" class="panel profile-menu">
        <RouterLink v-for="section in sections" :key="section.path" :to="'/profile/'+section.path">
          <span class="profile-icon"><ShopIcon :name="section.icon" /></span>
          <span class="profile-label"><strong>{{ section.title }}</strong><span class="meta">{{ section.hint }}</span></span>
          <ShopIcon name="chevron" />
        </RouterLink>
      </nav>
    </template>
    <template v-else>
      <RouterLink class="profile-back" to="/profile"><ShopIcon name="chevron" />返回个人中心</RouterLink>
      <div class="section-title"><h1>{{ route.meta.title }}</h1></div>
      <RouterView />
    </template>
  </main>
</template>

<style scoped>
.profile { max-width:680px }
.profile-banner {
  padding:clamp(24px,5vw,40px); border-radius:20px; color:white; overflow-wrap:anywhere;
  background:linear-gradient(90deg,#032d22f5,transparent 95%),url('/images/stadium.webp') center 55% / cover;
}
.profile-banner h1 { font-size:clamp(26px,4vw,34px) }
.profile-banner p { color:var(--lime); margin-top:8px; font-weight:600 }
.profile-menu { margin-top:20px; padding:0 }
.profile-menu a { display:flex; align-items:center; gap:16px; padding:24px; color:var(--muted) }
.profile-menu a + a { border-top:1px solid #edf0ee }
.profile-icon { display:grid; place-items:center; width:46px; height:46px; flex:none; border-radius:15px; background:#eef6f1; color:var(--green) }
.profile-icon svg { width:24px; height:24px }
.profile-label { flex:1; display:grid; gap:5px; color:var(--text); font-size:18px }
.profile-back { display:inline-flex; align-items:center; gap:4px; color:var(--green); margin-bottom:16px; min-height:36px }
.profile-back svg { transform:rotate(180deg) }
.profile-menu a:hover strong { color:var(--green) }
.profile-menu a:hover .profile-icon { background:var(--deep); color:var(--lime) }
@media (prefers-reduced-motion:no-preference) {
  .profile-icon,.profile-menu a > svg { transition:transform .2s,background .2s,color .2s }
  .profile-menu a:hover > svg { transform:translateX(4px) }
  .profile-menu a:hover .profile-icon { transform:translateY(-2px) }
}
@media (max-width:500px) {
  .profile-menu a { padding:18px 14px; gap:12px }
  .profile-label { font-size:16px }
  .profile-label .meta { font-size:13px }
}
</style>
