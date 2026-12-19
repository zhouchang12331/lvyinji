<script setup lang="ts">
defineProps<{ page: number; total: number; size: number }>()
defineEmits<{ change: [page: number] }>()
</script>
<template>
  <div v-if="total > size" class="pager" aria-label="分页">
    <button class="button small secondary" :disabled="page <= 1" @click="$emit('change', page - 1)">上一页</button>
    <span>第 {{ page }} 页 / 共 {{ Math.ceil(total / size) }} 页</span>
    <button class="button small secondary" :disabled="page * size >= total" @click="$emit('change', page + 1)">下一页</button>
  </div>
</template>

