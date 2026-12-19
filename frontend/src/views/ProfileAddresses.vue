<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { api, errorText, type Row } from '../api'

const error = ref('')
const addresses = ref<Row[]>([])
const form = reactive({id:0,recipientName:'',recipientMobile:'',fullAddress:'',defaultAddress:false})

const editing = ref(false)
const loaded = ref(false)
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
    recipientMobile:entry?.recipientMobile ?? '', fullAddress:entry?.fullAddress ?? '',
    defaultAddress:Boolean(entry?.isDefault),
  })
  editing.value=true
}
async function saveAddress() {
  try {
    if (form.id) await api.put('/customer/addresses/'+form.id,form)
    else await api.post('/customer/addresses',form)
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
      <label>完整地址<textarea v-model="form.fullAddress" required maxlength="320"></textarea></label>
      <label class="checkbox"><input v-model="form.defaultAddress" type="checkbox">设为默认地址</label>
      <div class="inline"><button class="button">保存地址</button><button type="button" class="button secondary" @click="editing=false">取消</button></div>
    </form>
  </section>
</template>

<style scoped>
.address-entry { padding-block:6px 16px; overflow-wrap:anywhere; flex-wrap:wrap }
.address-entry .inline { gap:18px }
.address-entry button { min-height:36px }
</style>
