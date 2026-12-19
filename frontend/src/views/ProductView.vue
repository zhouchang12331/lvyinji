<script setup lang="ts">
import ShopIcon from '../components/ShopIcon.vue'
import { computed, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { api, errorText, image, money, type Row } from '../api'
import { useAuth } from '../auth'

const route = useRoute()
const router = useRouter()
const auth = useAuth()
const product = ref<Row | null>(null)
const activeImage = ref('')
const skuId = ref<number | null>(null)
const quantity = ref(1)
const busy = ref(false)
const message = ref('')
const sku = computed(() => product.value?.skus.find((row: Row) => row.id === skuId.value))
watch(() => route.params.id, async id => {
  product.value = null
  message.value = ''
  try {
    const { data } = await api.get<Row>('/catalog/products/' + id)
    product.value = data
    activeImage.value = data.mainImageUrl
    skuId.value = (data.skus.find((row: Row) => row.stockQty > 0) ?? data.skus[0])?.id ?? null
    quantity.value = 1
  } catch (error) { message.value = errorText(error) }
}, { immediate: true })
async function buy(checkout: boolean) {
  if (!auth.user) { await router.push({ path:'/login',query:{next:route.fullPath} }); return }
  if (auth.isAdmin) { ElMessage.warning('请使用顾客账号选购'); return }
  if (!sku.value?.stockQty || busy.value) return
  busy.value = true
  try {
    await api.post('/customer/cart', { skuId:skuId.value, quantity:quantity.value })
    if (checkout) await router.push('/cart')
    else ElMessage.success('已加入购物袋')
  } catch (error) { ElMessage.error(errorText(error)) }
  finally { busy.value = false }
}
</script>

<template>
  <main class="container page-space">
    <RouterLink to="/" class="back-link">← 返回商店</RouterLink>
    <p v-if="message" class="notice error">{{ message }}</p>
    <p v-else-if="!product" class="empty">正在载入商品…</p>
    <article v-else class="detail-grid">
      <div>
        <div class="detail-photo"><img :src="image(activeImage)" :alt="product.productName"></div>
        <div class="thumb-row" v-if="product.images?.length">
          <button v-for="(pic,index) in [{ imageUrl: product.mainImageUrl }, ...product.images]" :key="index"
            :class="{ selected:pic.imageUrl===activeImage }" @click="activeImage=pic.imageUrl"
            :aria-label="'切换至商品图片 '+(index+1)"><img :src="image(pic.imageUrl)" alt=""></button>
        </div>
      </div>
      <div class="detail-copy">
        <p class="eyebrow">{{ product.teamName || product.categoryName }}</p>
        <h1>{{ product.productName }}</h1>
        <p class="display-price">{{ sku ? money(sku.unitPrice) : '暂无可购规格' }}</p>
        <p class="muted">{{ product.description }}</p>
        <h2 class="small-heading">选择规格</h2>
        <div class="category-chips variant-row">
          <button v-for="option in product.skus" :key="option.id" :class="{selected:option.id===skuId}"
            @click="skuId=option.id; quantity=1">{{ option.skuName }}<small v-if="!option.stockQty">已售罄</small></button>
        </div>
        <p v-if="sku" class="meta">{{ sku.stockQty ? '库存 ' + sku.stockQty + ' 件' : '已售罄' }}</p>
        <div v-if="sku" class="quantity-field">数量<div class="stepper"><button aria-label="减少数量" :disabled="quantity <= 1" @click="quantity--"><ShopIcon name="minus"/></button><input aria-label="购买数量" v-model.number="quantity" type="number" min="1" :max="Math.min(sku.stockQty,999)"><button aria-label="增加数量" :disabled="quantity >= Math.min(sku.stockQty,999)" @click="quantity++"><ShopIcon name="plus"/></button></div></div>
        <div class="hero-actions">
          <button class="button" :disabled="busy || !sku?.stockQty || !Number.isInteger(quantity) || quantity<1 || quantity>Math.min(sku.stockQty,999)" @click="buy(false)">加入购物袋</button>
          <button class="button secondary" :disabled="busy || !sku?.stockQty || !Number.isInteger(quantity) || quantity<1 || quantity>Math.min(sku.stockQty,999)" @click="buy(true)">去结算</button>
        </div>
        <p class="meta detail-note">全场包邮。结算时可填写球衣印字等备注。</p>
      </div>
    </article>
  </main>
</template>


