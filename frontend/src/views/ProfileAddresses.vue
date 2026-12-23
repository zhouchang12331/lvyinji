<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElDialog, ElMessage, ElMessageBox } from 'element-plus'
import { api, errorText, type Row } from '../api'
import { amapConfigured } from '../amap'
import AddressMapPicker from '../components/AddressMapPicker.vue'
import { provinces, regionPrefix, splitAddress } from '../addressRegions'

const error = ref('')
const addresses = ref<Row[]>([])
const form = reactive({id:0,recipientName:'',recipientMobile:'',province:'',city:'',district:'',detail:'',defaultAddress:false})

const editing = ref(false)
const loaded = ref(false)
const mapOpen = ref(false)
const addressInput = ref<HTMLTextAreaElement>()
const province = computed(() => provinces.find(region => region.value === form.province))
const cities = computed(() => province.value?.children ?? [])
const city = computed(() => cities.value.find(region => region.value === form.city))
const districts = computed(() => city.value?.children ?? [])
const district = computed(() => districts.value.find(region => region.value === form.district))
const addressPrefix = computed(() => regionPrefix(province.value, city.value, district.value))
const needsRegion = computed(() => !form.id || Boolean(form.province))

function changeProvince() {
  form.city = cities.value.length === 1 ? cities.value[0].value : ''
  form.district = ''
}

function openMap() {
  if (!amapConfigured) {
    ElMessage.info('地图服务暂未配置，可以手动填写完整地址')
    return
  }
  mapOpen.value = true
}

function useMapAddress(address: string) {
  Object.assign(form, splitAddress(address.slice(0, 320)))
  mapOpen.value = false
}
async function load() {
  error.value=''
  try {
    addresses.value=(await api.get<Row[]>('/customer/addresses')).data
    loaded.value=true
  } catch (exception) { error.value=errorText(exception) }
}
function edit(entry?:Row) {
  Object.assign(form, {
    id:entry?.id ?? 0, recipientName:entry?.recipientName ?? '',
    recipientMobile:entry?.recipientMobile ?? '', ...splitAddress(entry?.fullAddress ?? ''),
    defaultAddress:Boolean(entry?.isDefault),
  })
  editing.value=true
}
async function saveAddress() {
  if (needsRegion.value && !district.value) {
    ElMessage.warning('请选择完整的省、市和区县')
    return
  }
  const detail = form.detail.trim()
  if (!detail) {
    ElMessage.warning('请填写详细地址')
    return
  }
  const fullAddress = addressPrefix.value + detail
  if (fullAddress.length > 320) {
    ElMessage.warning('完整地址不能超过 320 个字符')
    return
  }
  const payload = { recipientName: form.recipientName, recipientMobile: form.recipientMobile,
    defaultAddress: form.defaultAddress, fullAddress }
  try {
    if (form.id) await api.put('/customer/addresses/'+form.id,payload)
    else await api.post('/customer/addresses',payload)
    editing.value=false; await load(); ElMessage.success('地址已保存')
  } catch (exception) { ElMessage.error(errorText(exception)) }
}
async function deleteAddress(id:number) {
  try {
    await ElMessageBox.confirm('确定移除这条收货地址？','移除地址',{confirmButtonText:'移除',cancelButtonText:'取消'})
  } catch { return }
  try { await api.delete('/customer/addresses/'+id); editing.value=false; await load() }
  catch (exception) { ElMessage.error(errorText(exception)) }
}
onMounted(load)
</script>

<template>
  <section class="panel stack">
    <p v-if="error" class="notice error">{{ error }}</p>
    <p v-else-if="!loaded" class="meta">正在加载地址…</p>
    <template v-else-if="!editing">
      <p v-if="!addresses.length" class="meta">还没有收货地址</p>
      <article class="address-entry" v-for="entry in addresses" :key="entry.id">
        <div><strong>{{ entry.recipientName }}</strong> {{ entry.recipientMobile }} <span v-if="entry.isDefault" class="pill">默认</span>
          <p>{{ entry.fullAddress }}</p></div>
        <div class="inline"><button class="link green" @click="edit(entry)">编辑</button><button class="link" @click="deleteAddress(entry.id)">移除</button></div>
      </article>
      <button class="button" @click="edit()">新增地址</button>
    </template>
    <form v-else class="stack" @submit.prevent="saveAddress">
      <h3>{{ form.id ? '修改地址' : '添加地址' }}</h3>
      <label>收货人<input v-model="form.recipientName" required maxlength="64"></label>
      <label>手机号<input v-model="form.recipientMobile" required maxlength="24" type="tel"></label>
      <div class="address-heading">
        <strong>所在地区</strong>
        <button type="button" class="link green" @click="openMap">地图选址</button>
      </div>
      <div class="address-region" role="group" aria-label="所在地区">
        <select v-model="form.province" aria-label="省" :required="needsRegion" @change="changeProvince">
          <option value="">请选择省</option>
          <option v-for="item in provinces" :key="item.value" :value="item.value">{{ item.label }}</option>
        </select>
        <select v-model="form.city" aria-label="市" :required="needsRegion" :disabled="!cities.length" @change="form.district=''">
          <option value="">请选择市</option>
          <option v-for="item in cities" :key="item.value" :value="item.value">{{ item.label }}</option>
        </select>
        <select v-model="form.district" aria-label="区县" :required="needsRegion" :disabled="!districts.length">
          <option value="">请选择区县</option>
          <option v-for="item in districts" :key="item.value" :value="item.value">{{ item.label }}</option>
        </select>
      </div>
      <label for="shipping-address">详细地址</label>
      <textarea id="shipping-address" ref="addressInput" v-model="form.detail" required
                :maxlength="320 - addressPrefix.length" placeholder="门牌号，街区等"></textarea>
      <label class="checkbox"><input v-model="form.defaultAddress" type="checkbox">设为默认地址</label>
      <div class="inline"><button class="button">保存地址</button><button type="button" class="button secondary" @click="editing=false">取消</button></div>
    </form>
    <ElDialog v-model="mapOpen" title="地图选址" width="min(640px, calc(100vw - 24px))"
              top="5vh" append-to-body destroy-on-close @closed="addressInput?.focus()">
      <AddressMapPicker v-if="mapOpen" @select="useMapAddress" />
    </ElDialog>
  </section>
</template>

<style scoped>
.address-entry { padding-block:6px 16px; overflow-wrap:anywhere; flex-wrap:wrap }
.address-entry .inline { gap:18px }
.address-entry button { min-height:36px }
.address-heading { display:flex; align-items:center; justify-content:space-between; gap:12px }
.address-region { display:grid; grid-template-columns:repeat(3,minmax(0,1fr)); gap:8px }
@media (max-width:400px) {
  .address-region { grid-template-columns:1fr }
}
</style>
