<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref } from 'vue'
import { loadAMap, type Coordinates, type MapView, type Place } from '../amap'

const emit = defineEmits<{ select: [address: string] }>()
const canvas = ref<HTMLElement>()
const keyword = ref('')
const places = ref<Place[]>([])
const selected = ref('')
const loading = ref(true)
const searching = ref(false)
const locating = ref(false)
const ready = ref(false)
const message = ref('')
let disposed = false
let map: MapView | undefined
let placePin: ((position: Coordinates) => void) | undefined
let placeSearch: ((keyword: string) => Promise<Place[]>) | undefined
let addressAt: ((position: Coordinates) => Promise<string>) | undefined
let locateDevice: (() => Promise<Coordinates | undefined>) | undefined
let pinRequest = 0

function callMap<T>(start: (done: (value: T) => void) => void): Promise<T> {
  return new Promise((resolve, reject) => {
    const timer = window.setTimeout(() => reject(new Error('高德地图请求超时')), 8000)
    try {
      start(value => { window.clearTimeout(timer); resolve(value) })
    } catch (error) {
      window.clearTimeout(timer)
      reject(error)
    }
  })
}

async function initialize() {
  loading.value = true
  message.value = ''
  try {
    const sdk = await loadAMap()
    if (disposed || !canvas.value) return
    const searcher = new sdk.PlaceSearch({ pageSize: 6 })
    const geocoder = new sdk.Geocoder()
    // 显式设置初始视野，打开选址时无需等待高德按 IP 查找城市。
    const instance = new sdk.Map(canvas.value, { center: [104.06, 34.50], zoom: 5, resizeEnable: true })
    map = instance
    let marker: InstanceType<typeof sdk.Marker> | undefined
    placePin = position => {
      if (marker) marker.setPosition(position)
      else {
        marker = new sdk.Marker({ position })
        instance.add(marker)
      }
    }
    placeSearch = async query => {
      const result = await callMap<{ status: string; data: { poiList?: { pois: Place[] } } | string }>(done => {
        searcher.search(query, (status, data) => done({ status, data }))
      })
      if (result.status === 'error') throw new Error('地点搜索失败')
      return typeof result.data === 'string' ? [] : result.data.poiList?.pois ?? []
    }
    addressAt = position => callMap<string>(done => {
      geocoder.getAddress([position.lng, position.lat], (status, result) => done(
        status === 'complete' && typeof result !== 'string' ? result.regeocode?.formattedAddress ?? '' : '',
      ))
    })
    // 只有点击定位按钮才请求浏览器定位，并禁用高德的 IP 定位回退。
    locateDevice = () => callMap(done => {
      const geolocation = new sdk.Geolocation({ noIpLocate: 3, timeout: 6500, enableHighAccuracy: false })
      geolocation.getCurrentPosition((status, result) => done(
        status === 'complete' && typeof result !== 'string' ? result.position : undefined,
      ))
    })
    instance.on('click', ({ lnglat }) => void selectPoint(lnglat))
    ready.value = true
  } catch {
    map?.destroy()
    map = undefined
    if (!disposed) message.value = '高德地图加载失败，请重试或手动填写'
  } finally {
    if (!disposed) loading.value = false
  }
}

async function selectPoint(position: Coordinates) {
  const current = ++pinRequest
  placePin?.(position)
  selected.value = ''
  message.value = '正在查找这个位置的地址…'
  try {
    const address = await addressAt?.(position) ?? ''
    if (disposed || current !== pinRequest) return
    selected.value = address
    message.value = address ? '' : '未找到这个位置的地址，请换个位置或手动填写'
  } catch {
    if (!disposed && current === pinRequest) message.value = '地址查询失败，请重试或手动填写'
  }
}

async function locate() {
  if (!locateDevice || locating.value) return
  const current = ++pinRequest
  locating.value = true
  message.value = '正在获取设备位置…'
  try {
    const position = await locateDevice()
    if (disposed || current !== pinRequest) return
    if (!position) {
      message.value = '无法获取设备位置，请检查浏览器定位权限，或直接搜索地点'
      return
    }
    map?.setZoomAndCenter(17, position)
    await selectPoint(position)
  } catch {
    if (!disposed && current === pinRequest) message.value = '定位未完成，可以搜索地点或点击地图'
  } finally {
    if (!disposed) locating.value = false
  }
}

async function search() {
  const query = keyword.value.trim()
  if (!placeSearch || !query || searching.value) return
  searching.value = true
  places.value = []
  message.value = ''
  try {
    const result = await placeSearch(query)
    if (disposed) return
    places.value = result.filter(place => place.name && Number.isFinite(place.location?.lng) && Number.isFinite(place.location?.lat))
    if (!places.value.length) message.value = '未找到地点，可以加上城市名再搜'
  } catch {
    if (!disposed) message.value = '地点搜索失败，请重试或手动填写'
  } finally {
    if (!disposed) searching.value = false
  }
}

function placeAddress(place: Place) {
  const district = [...new Set([place.pname, place.cityname, place.adname].filter(Boolean))].join('')
  const street = place.address?.trim() ?? ''
  return (district && !street.startsWith(district) ? district : '') + street
}

async function choose(place: Place) {
  if (!place.location) return
  const current = ++pinRequest
  map?.setZoomAndCenter(17, place.location)
  placePin?.(place.location)
  selected.value = ''
  message.value = '正在补全所选地点的地址…'
  const fallback = placeAddress(place)
  // 搜索结果可能只有门牌号，用坐标补全省市区，查询失败时仍可用原结果。
  const full = await addressAt?.(place.location).catch(() => '') ?? ''
  if (disposed || current !== pinRequest) return
  const address = full || fallback
  selected.value = address.includes(place.name) ? address : [address, place.name].filter(Boolean).join(' ')
  message.value = ''
}

onMounted(initialize)
onBeforeUnmount(() => {
  disposed = true
  map?.destroy()
})
</script>

<template>
  <div class="stack">
    <div class="map-search">
      <input v-model="keyword" aria-label="地点关键词" placeholder="搜索城市、街道或小区" maxlength="100"
             :disabled="!ready" @keydown.enter.prevent="search">
      <button class="button" type="button" :disabled="!ready || searching || !keyword.trim()" @click="search">
        {{ searching ? '搜索中…' : '搜索' }}
      </button>
    </div>
    <div class="map-tools">
      <button class="link green" type="button" :disabled="!ready || locating" @click="locate">
        {{ locating ? '定位中…' : '定位到我' }}
      </button>
    </div>
    <div ref="canvas" class="map-canvas" aria-label="高德地图，可点击地图选址"></div>
    <ul v-if="places.length" class="place-results" aria-label="地点搜索结果">
      <li v-for="(place, index) in places" :key="place.id || index">
        <button type="button" @click="choose(place)">
          <strong>{{ place.name }}</strong>
          <span v-if="placeAddress(place)" class="meta">{{ placeAddress(place) }}</span>
        </button>
      </li>
    </ul>
    <p v-if="loading || message" class="meta" role="status">{{ loading ? '正在加载高德地图…' : message }}</p>
    <button v-if="!loading && !ready" type="button" class="button secondary" @click="initialize">重新加载地图</button>
    <div v-if="selected" class="map-selection"><strong>已选地址</strong><span>{{ selected }}</span></div>
    <button class="button" type="button" :disabled="!selected" @click="emit('select', selected)">使用这个地址</button>
  </div>
</template>

<style scoped>
.map-search { display:grid; grid-template-columns:minmax(0,1fr) auto; gap:8px }
.map-tools { display:flex; justify-content:flex-end }
.map-canvas { width:100%; height:clamp(200px,36vh,310px); background:#eff3ef; border-radius:12px; overflow:hidden }
.place-results { margin:0; padding:0; list-style:none; max-height:150px; overflow:auto }
.place-results li + li { border-top:1px solid var(--line) }
.place-results button { display:grid; gap:3px; border:0; width:100%; padding:9px; text-align:left; background:white; color:var(--text) }
.place-results button:hover { background:#eef6f1 }
.map-selection { display:grid; gap:4px; padding:10px 12px; background:#eef6f1; color:var(--deep); border-radius:10px; overflow-wrap:anywhere }
</style>
