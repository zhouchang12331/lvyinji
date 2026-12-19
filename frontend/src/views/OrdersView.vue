<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { api, errorText, image, money, orderStates, paymentStates, reviewStates, time, type Page, type Row } from '../api'
import ShopIcon from '../components/ShopIcon.vue'
import Pager from '../components/Pager.vue'
const route = useRoute()
const orders = ref<Row[]>([])
const detail = ref<Row | null>(null)
const page = ref(1)
const total = ref(0)
const status = ref('')
const message = ref('')
const busy = ref(false)
const pendingReview = computed(() => detail.value?.cancellations?.some((row:Row) => row.reviewStatus==='PENDING'))
async function load(next = 1) {
  page.value=next
  message.value=''
  try {
    if (route.params.id) detail.value=(await api.get<Row>('/customer/orders/'+route.params.id)).data
    else {
      detail.value=null
      const { data }=await api.get<Page>('/customer/orders',{params:{status:status.value,page:next}})
      orders.value=data.items; total.value=data.total
    }
  } catch (exception) { detail.value=null; message.value=errorText(exception) }
}
async function action(name:string) {
  if (!detail.value || busy.value) return
  const body: Row = {}
  if (name==='cancellations') {
    try {
      if (detail.value.orderStatus==='PENDING_PAYMENT') await ElMessageBox.confirm('确定要取消此订单？','取消订单')
      else body.reason=(await ElMessageBox.prompt('可选填取消原因','申请取消',{inputPlaceholder:'取消原因'})).value
    } catch { return }
  }
  busy.value=true
  try { await api.post('/customer/orders/'+detail.value.id+'/'+name,body); await load(); ElMessage.success('订单已更新') }
  catch (exception) { ElMessage.error(errorText(exception)) }
  finally { busy.value=false }
}
watch(() => route.params.id, () => load(), {immediate:true})
</script>
<template>
  <main class="container page-space">
    <div class="section-title"><h1>{{ route.params.id ? '订单详情' : '我的订单' }}</h1><RouterLink v-if="route.params.id" to="/orders" class="back-link">返回我的订单</RouterLink></div>
    <p v-if="message" class="notice error">{{ message }}</p>
    <section v-if="detail" class="order-detail panel stack">
      <div class="section-title"><div><span class="meta">{{ detail.orderNo }}</span><h2>{{ orderStates[detail.orderStatus] }}</h2></div><strong class="display-price">{{ money(detail.totalAmount) }}</strong></div>
      <div class="order-info">
        <p>下单时间 {{ time(detail.createdAt) }}</p><p>支付状态 {{ paymentStates[detail.paymentStatus] }}</p>
        <p v-if="detail.orderStatus==='PENDING_PAYMENT'">支付截止 {{ time(detail.paymentDeadline) }}</p>
        <p>收货信息 {{ detail.recipientName }} · {{ detail.recipientMobile }} · {{ detail.shippingAddress }}</p>
        <p v-if="detail.logisticsCompany">物流 {{ detail.logisticsCompany }} · {{ detail.trackingNo }}</p>
        <p v-if="detail.customerRemark">备注 {{ detail.customerRemark }}</p>
      </div>
      <div class="item-line" v-for="entry in detail.items" :key="entry.id">
        <strong>{{ entry.productNameSnapshot }}</strong><span>{{ entry.skuNameSnapshot }} × {{ entry.quantity }}</span><span>{{ money(entry.unitPrice) }}</span>
      </div>
      <div class="notice" v-for="entry in detail.cancellations" :key="entry.id">取消申请 · {{ reviewStates[entry.reviewStatus] }}<span v-if="entry.reviewNote"> · {{ entry.reviewNote }}</span></div>
      <div class="hero-actions">
        <button v-if="detail.orderStatus==='PENDING_PAYMENT'" class="button" :disabled="busy" @click="action('payments')">模拟支付</button>
        <button v-if="['PENDING_PAYMENT','PENDING_SHIPMENT'].includes(detail.orderStatus) && !pendingReview" class="button secondary" :disabled="busy" @click="action('cancellations')">{{ detail.orderStatus==='PENDING_PAYMENT' ? '取消订单' : '申请取消' }}</button>
        <button v-if="detail.orderStatus==='SHIPPED'" class="button" :disabled="busy" @click="action('receipt')">确认收货</button>
      </div>
    </section>
    <template v-else-if="!route.params.id">
      <select class="order-filter" v-model="status" aria-label="订单状态" @change="load()"><option value="">全部订单</option>
        <option v-for="(label,value) in orderStates" :key="value" :value="value">{{ label }}</option>
      </select>
      <p v-if="!orders.length && !message" class="empty">暂无订单</p>
      <RouterLink class="panel order-row" v-for="entry in orders" :key="entry.id" :to="'/orders/'+entry.id">
        <div class="order-summary">
          <div class="order-images" v-if="entry.previews?.length">
            <span class="order-thumb" v-for="item in entry.previews" :key="item.productId">
              <img v-if="item.mainImageUrl" :src="image(item.mainImageUrl)" :alt="item.productNameSnapshot"
                   loading="lazy" @error="item.mainImageUrl=null" />
              <span v-else role="img" :aria-label="item.productNameSnapshot"><ShopIcon name="bag" /></span>
            </span>
            <span v-if="entry.hasMoreProducts" class="order-more" role="img" aria-label="还有更多商品"><ShopIcon name="plus" /></span>
          </div>
          <strong v-else>查看订单详情</strong>
          <span class="meta">{{ time(entry.createdAt) }}<span v-if="entry.itemCount"> · 共 {{ entry.itemCount }} 件</span></span>
        </div>
        <div><span class="pill">{{ entry.pendingReview ? '取消审核中' : orderStates[entry.orderStatus] }}</span><strong>{{ money(entry.totalAmount) }}</strong></div>
      </RouterLink>
      <Pager :page="page" :size="10" :total="total" @change="load" />
    </template>
  </main>
</template>

<style scoped>
.order-row > .order-summary { min-width:0; gap:10px }
.order-images { display:flex; align-items:center; gap:clamp(4px,1.5vw,10px) }
.order-thumb,.order-more { display:grid; place-items:center; color:var(--green); background:#f2f5f3; border-radius:12px }
.order-thumb { width:clamp(44px,14vw,80px); aspect-ratio:1; min-width:0; overflow:hidden }
.order-thumb img { width:100%; height:100%; object-fit:contain; mix-blend-mode:multiply }
.order-more { flex:none; width:32px; height:32px; border-radius:50% }
.order-row > div:last-child { flex:none; gap:9px }
@media (max-width:420px) {
  .order-row { flex-direction:column; align-items:stretch }
  .order-row > div:last-child { display:flex; justify-content:space-between; align-items:center }
  .order-thumb { width:19vw }
}
</style>

