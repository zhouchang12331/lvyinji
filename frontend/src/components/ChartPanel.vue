<script setup lang="ts">
import { nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { init, use, type EChartsCoreOption } from 'echarts/core'
import { BarChart, LineChart, PieChart } from 'echarts/charts'
import { GridComponent, TooltipComponent, LegendComponent } from 'echarts/components'
import { CanvasRenderer } from 'echarts/renderers'

use([BarChart, LineChart, PieChart, GridComponent, TooltipComponent, LegendComponent, CanvasRenderer])
const props = defineProps<{ title:string; option:EChartsCoreOption; empty?:boolean }>()
const element = ref<HTMLDivElement>()
let chart: ReturnType<typeof init> | undefined
let observer: ResizeObserver | undefined
onMounted(async () => {
  await nextTick()
  if (!element.value) return
  chart = init(element.value)
  chart.setOption(props.option)
  observer = new ResizeObserver(() => chart?.resize())
  observer.observe(element.value)
})
watch(() => props.option, next => chart?.setOption(next, true))
onBeforeUnmount(() => { observer?.disconnect(); chart?.dispose() })
</script>
<template>
  <section class="panel chart-panel">
    <h2>{{ title }}</h2>
    <div class="chart-area" ref="element" :aria-label="title" role="img"></div>
    <p v-if="empty" class="chart-empty">当前时段暂无数据</p>
  </section>
</template>

