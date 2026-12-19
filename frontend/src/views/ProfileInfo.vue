<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { api, errorText, type Row } from '../api'

const error = ref('')
const profile = reactive({nickname:'',mobile:''})

const loaded = ref(false)
onMounted(async () => {
  try {
    const { data } = await api.get<Row>('/customer/profile')
    profile.nickname=data.nickname || ''
    profile.mobile=data.mobile || ''
    loaded.value=true
  } catch (exception) { error.value=errorText(exception) }
})
async function saveProfile() {
  try { await api.put('/customer/profile',profile); ElMessage.success('资料已保存') }
  catch (exception) { ElMessage.error(errorText(exception)) }
}
</script>

<template>
  <p v-if="error" class="notice error">{{ error }}</p>
  <p v-else-if="!loaded" class="meta">正在加载资料…</p>
  <form v-else class="panel stack" @submit.prevent="saveProfile">
    <label>昵称<input v-model="profile.nickname" maxlength="48"></label>
    <label>手机号<input v-model="profile.mobile" maxlength="24" type="tel"></label>
    <button class="button">保存资料</button>
  </form>
</template>
