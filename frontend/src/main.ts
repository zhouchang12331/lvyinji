import { createApp } from 'vue'
import { createPinia } from 'pinia'
import { createRouter, createWebHistory } from 'vue-router'
import { ElButton, ElDialog, ElTable, ElTableColumn, ElTag } from 'element-plus'
import 'element-plus/dist/index.css'
import './style.css'
import App from './App.vue'
import { useAuth } from './auth'

const pinia = createPinia()
const router = createRouter({
  history: createWebHistory(),
  scrollBehavior: () => ({ top: 0 }),
  routes: [
    { path: '/', component: () => import('./views/ShopView.vue') },
    { path: '/product/:id', component: () => import('./views/ProductView.vue') },
    { path: '/login', component: () => import('./views/LoginView.vue') },
    { path: '/cart', component: () => import('./views/CartView.vue'), meta: { customer: true } },
    { path: '/orders', component: () => import('./views/OrdersView.vue'), meta: { customer: true } },
    { path: '/orders/:id', component: () => import('./views/OrdersView.vue'), meta: { customer: true } },
    {
      path: '/profile', component: () => import('./views/ProfileView.vue'), meta: { customer: true },
      children: [
        { path: 'info', component: () => import('./views/ProfileInfo.vue'), meta: { title: '个人资料' } },
        { path: 'addresses', component: () => import('./views/ProfileAddresses.vue'), meta: { title: '我的地址' } },
        { path: 'account', component: () => import('./views/ProfileAccount.vue'), meta: { title: '账户管理' } },
      ],
    },
    { path: '/admin/:section?', component: () => import('./views/AdminView.vue'), meta: { admin: true } },
    { path: '/:rest(.*)*', redirect: '/' },
  ],
})
router.beforeEach(async to => {
  const auth = useAuth(pinia)
  if (!auth.loaded) await auth.refresh()
  if ((to.meta.admin || to.meta.customer) && !auth.user) {
    return { path: '/login', query: { next: to.fullPath } }
  }
  if (to.meta.admin && !auth.isAdmin) return '/'
  if (to.meta.customer && auth.isAdmin) return '/admin'
})
const app = createApp(App).use(pinia).use(router)
for (const component of [ElButton, ElDialog, ElTable, ElTableColumn, ElTag]) {
  app.component(component.name!, component)
}
app.mount('#app')
