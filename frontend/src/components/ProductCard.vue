<script setup lang="ts">
import ShopIcon from './ShopIcon.vue'
import { image, money, type Row } from '../api'
defineProps<{ product: Row }>()
</script>
<template>
  <RouterLink class="product-card" :to="'/product/' + product.id">
    <div class="product-photo"><img :src="image(product.mainImageUrl)" :alt="product.productName" loading="lazy"><span class="open-product"><ShopIcon name="arrow"/></span></div>
    <div class="product-copy">
      <span class="meta">{{ product.categoryName }}</span>
      <h3>{{ product.productName }}</h3>
      <div class="price">{{ product.startPrice == null ? '暂无可购规格' : money(product.startPrice) }}<small v-if="product.startPrice != null"> 起</small></div>
    </div>
  </RouterLink>
</template>


