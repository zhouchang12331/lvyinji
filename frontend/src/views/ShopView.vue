<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import ShopIcon from '../components/ShopIcon.vue'
import { useRoute } from 'vue-router'
import { api, errorText, type Page, type Row } from '../api'
import Pager from '../components/Pager.vue'
import ProductCard from '../components/ProductCard.vue'

const route = useRoute()

const categories = ref<Row[]>([])
const teams = ref<Row[]>([])
const products = ref<Row[]>([])
const message = ref('')
const loading = ref(true)
const total = ref(0)
const page = ref(1)
const size = 12
const filters = reactive({ keyword: '', categoryId: '', teamType: '', teamId: '', min: '', max: '', sort: 'newest' })
const visibleTeams = computed(() => teams.value.filter(team => !filters.teamType || team.type === filters.teamType))
let lastRequest = 0

async function find(next = 1) {
  page.value = next
  const id = ++lastRequest
  loading.value = true
  message.value = ''
  try {
    const params = Object.fromEntries(Object.entries({ ...filters, page: next, size }).filter(([, value]) => value !== ''))
    const { data } = await api.get<Page>('/catalog/products', { params })
    if (id === lastRequest) { products.value = data.items; total.value = data.total }
  } catch (error) {
    if (id === lastRequest) { message.value = errorText(error); products.value = []; total.value = 0 }
  } finally { if (id === lastRequest) loading.value = false }
}
function pickCategory(id: string) {
  filters.categoryId = id
  void find()
  document.querySelector('#catalog')?.scrollIntoView({ behavior: 'smooth' })
}
const expanded = ref(false)
const slide = ref(0)
const activeFilters = computed(() => [filters.teamType, filters.teamId, filters.min, filters.max, filters.sort === 'newest' ? '' : filters.sort].filter(v => v !== '').length)
function reset() {
  Object.assign(filters, {keyword:'',categoryId:'',teamType:'',teamId:'',min:'',max:'',sort:'newest'})
  void find()
}
function changePage(index: number) {
  void find(index)
  document.querySelector('#catalog')?.scrollIntoView()
}
function explore() {
  Object.assign(filters, {keyword:'', teamId:'', teamType:'', min:'', max:'', sort:'newest'})
  const category = categories.value.find(c => c.name === (slide.value ? '足球' : '球衣'))
  pickCategory(category ? String(category.id) : '')
}
watch(() => route.query.type, type => {
  filters.teamType = type === 'CLUB' || type === 'NATIONAL' ? type : ''
  filters.teamId = ''
  expanded.value = !!filters.teamType
  void find()
}, { immediate: true })
onMounted(async () => {
  try {
    const [categoryData, teamData] = await Promise.all([api.get<Row[]>('/catalog/categories'), api.get<Row[]>('/catalog/teams')])
    categories.value = categoryData.data
    teams.value = teamData.data
  } catch (error) { message.value = errorText(error) }
})
</script>

<template>
  <main>
    <section class="container hero" :class="{ball:slide}" aria-label="本期精选">
      <div class="hero-copy" aria-live="polite">
        <span class="hero-tag">{{ slide ? 'TRAINING ESSENTIALS' : 'MATCHDAY COLLECTION' }}</span>
        <h1>{{ slide ? '下一场，见真章。' : '把主场，穿上身。' }}</h1>
        <p>{{ slide ? '从日常训练到周末比赛，选一颗趁脚的足球。' : '精选俱乐部与国家队球衣，为你的球队而穿。' }}</p>
        <button class="button light" @click="explore">{{ slide ? '选购足球' : '选购球衣' }}<ShopIcon name="arrow"/></button>
      </div>
      <div class="hero-switch">
        <button aria-label="上一张" @click="slide=1-slide"><ShopIcon name="chevron"/></button>
        <span>0{{ slide+1 }} <i></i> 02</span>
        <button aria-label="下一张" @click="slide=1-slide"><ShopIcon name="chevron"/></button>
      </div>
    </section>
    <section class="container catalog-section" id="catalog">
      <form @submit.prevent="find()">
        <div class="catalog-heading">
          <h2>探索装备 <small>{{ total }} 件商品</small></h2>
          <div class="tools">
            <div class="search-box">
              <button type="submit" aria-label="搜索"><ShopIcon name="search"/></button>
              <input v-model="filters.keyword" aria-label="搜索商品" placeholder="搜索球队、球衣或装备">
              <button v-if="filters.keyword" type="button" aria-label="清空搜索" @click="filters.keyword='';find()"><ShopIcon name="close"/></button>
            </div>
            <button class="filter-toggle" type="button" aria-controls="more-options" :aria-expanded="expanded" @click="expanded=!expanded"><ShopIcon name="filter"/>筛选{{ activeFilters ? ' ('+activeFilters+')' : '' }}</button>
          </div>
        </div>
        <div class="category-chips catalog-tabs" aria-label="商品分类">
          <button type="button" :aria-pressed="!filters.categoryId" @click="pickCategory('')">全部商品</button>
          <button type="button" v-for="category in categories" :key="category.id" :aria-pressed="String(category.id) === String(filters.categoryId)" @click="pickCategory(String(category.id))">{{ category.name }}</button>
        </div>
        <div v-show="expanded" id="more-options" class="filters">
        <select v-model="filters.teamType" aria-label="球队类型" @change="filters.teamId = ''; find()">
          <option value="">全部球队类型</option><option value="CLUB">俱乐部</option><option value="NATIONAL">国家队</option>
        </select>
        <select v-model="filters.teamId" aria-label="球队" @change="find()">
          <option value="">全部球队</option><option v-for="team in visibleTeams" :key="team.id" :value="team.id">{{ team.name }}</option>
        </select>
        <select v-model="filters.sort" aria-label="排序" @change="find()">
          <option value="newest">最新上架</option><option value="priceAsc">价格由低到高</option><option value="priceDesc">价格由高到低</option>
        </select>
        <div class="price-filter"><input v-model="filters.min" type="number" min="0" step=".01" aria-label="最低价格" placeholder="最低价"><span>–</span><input v-model="filters.max" type="number" min="0" step=".01" aria-label="最高价格" placeholder="最高价"></div>
        <button class="button secondary" type="button" @click="reset">重置</button><button class="button" type="submit">应用筛选</button></div>
      </form>
      <p v-if="message" class="notice error" role="alert">{{ message }}</p>
      <p v-if="loading" class="empty">正在载入商品…</p>
      <p v-else-if="!products.length && !message" class="empty">没有符合条件的商品　<button class="link green" @click="reset">清空筛选</button></p>
      <div v-else class="product-grid"><ProductCard v-for="product in products" :key="product.id" :product="product" /></div>
      <Pager :page="page" :size="size" :total="total" @change="changePage" />
    </section>
  </main>
</template>


