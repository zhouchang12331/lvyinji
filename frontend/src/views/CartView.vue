<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { api, errorText, image, money, type Row } from '../api'
const router = useRouter()
const cart = ref<Row[]>([])
const addresses = ref<Row[]>([])
const selected = ref<number[]>([])
const address = ref<number>()
const note = ref('')
// 提交失败后保留结算标识，重试时后端可以识别已创建的订单。
const key = ref(crypto.randomUUID())
function renewKey() { key.value=crypto.randomUUID() }
const error = ref('')
const loading = ref(true)
const busy = ref(false)
const selectedItems = computed(() => cart.value.filter(item => selected.value.includes(item.id)))
const cents = computed(() => selectedItems.value.reduce((total, item) => total + Math.round(Number(item.unitPrice) * 100) * item.quantity, 0))

async function load(initial = false) {
  try {
    const [cartResponse,addressResponse] = await Promise.all([api.get<Row[]>('/customer/cart'),api.get<Row[]>('/customer/addresses')])
    cart.value = cartResponse.data
    addresses.value = addressResponse.data
    const validIds = cart.value.filter(item => Number(item.available) && item.stockQty >= item.quantity).map(item => item.id)
    selected.value = initial ? validIds : selected.value.filter(id => validIds.includes(id))
    if (!address.value) address.value = (addresses.value.find(entry => Number(entry.isDefault)) || addresses.value[0])?.id
  } catch (exception) { error.value = errorText(exception) }
  finally { loading.value = false }
}
async function update(item: Row, event: Event) {
  const quantity = Number((event.target as HTMLInputElement).value)
  try { await api.patch('/customer/cart/' + item.id, { quantity }); key.value=crypto.randomUUID(); await load() }
  catch (exception) { ElMessage.error(errorText(exception)); (event.target as HTMLInputElement).value=String(item.quantity) }
}
async function remove(id: number) {
  try { await api.delete('/customer/cart/' + id); key.value=crypto.randomUUID(); await load() }
  catch (exception) { ElMessage.error(errorText(exception)) }
}
async function checkout() {
  if (!address.value || !selected.value.length || busy.value) return
  busy.value = true
  error.value = ''
  try {
    const { data } = await api.post<Row>('/customer/orders',{addressId:address.value,cartIds:selected.value,
      expectedAmount:(cents.value/100).toFixed(2),checkoutKey:key.value,remark:note.value})
    await router.push('/orders/' + data.id)
  } catch (exception) { error.value=errorText(exception); await load() }
  finally { busy.value=false }
}
onMounted(() => load(true))
</script>
<template>
  <main class="container page-space">
    <div class="section-title"><h1>购物袋</h1><RouterLink to="/" class="back-link">继续选购</RouterLink></div>
    <p v-if="error" class="notice error">{{ error }}</p>
    <p v-if="loading" class="empty">正在载入…</p>
    <p v-else-if="!cart.length" class="empty">购物袋还是空的</p>
    <div v-else class="checkout-grid">
      <section class="panel stack">
        <article class="cart-line" v-for="item in cart" :key="item.id">
          <input type="checkbox" :value="item.id" v-model="selected" :disabled="!item.available || item.stockQty < item.quantity" :aria-label="'结算 '+item.productName" @change="renewKey()">
          <img :src="image(item.mainImageUrl)" :alt="item.productName">
          <div class="cart-copy"><RouterLink :to="'/product/'+item.productId"><strong>{{ item.productName }}</strong></RouterLink>
            <span class="meta">{{ item.skuName }} · {{ money(item.unitPrice) }}</span>
            <span v-if="!item.available || item.stockQty < item.quantity" class="error-text">下架或库存不足</span>
          </div>
          <input class="cart-qty" type="number" min="1" :max="item.stockQty" :value="item.quantity" aria-label="购买数量" @change="update(item,$event)">
          <button class="link" @click="remove(item.id)">移除</button>
        </article>
      </section>
      <aside class="panel stack">
        <h2>订单结算</h2>
        <label>收货地址<select v-model="address" @change="renewKey()">
          <option :value="undefined">请选择地址</option>
          <option v-for="entry in addresses" :key="entry.id" :value="entry.id">{{ entry.recipientName }} · {{ entry.fullAddress }}</option>
        </select></label>
        <RouterLink class="green" to="/profile/addresses">管理收货地址</RouterLink>
        <label>订单备注<textarea v-model="note" maxlength="200" placeholder="选填，可填写球衣印字要求"></textarea></label>
        <div class="summary-line"><span>运费</span><span>免运费</span></div>
        <div class="summary-line"><strong>合计</strong><strong class="price">{{ money(cents/100) }}</strong></div>
        <button class="button" :disabled="busy || !address || !selected.length" @click="checkout">{{ busy ? '正在提交…' : '提交订单' }}</button>
      </aside>
    </div>
  </main>
</template>
