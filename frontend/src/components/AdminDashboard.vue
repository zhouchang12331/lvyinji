<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { api, errorText, money, type Row } from '../api'
import ChartPanel from './ChartPanel.vue'

const today = new Date()
function dateString(date: Date) {
  const month=String(date.getMonth()+1).padStart(2,'0'), day=String(date.getDate()).padStart(2,'0')
  return date.getFullYear()+'-'+month+'-'+day
}
const filters = reactive({from:'',to:'',grain:'day'})
const report = ref<Row | null>(null)
const error = ref('')
const loading = ref(false)
function range(days:number) {
  const start=new Date(today)
  if (days===0) start.setDate(1)
  else start.setDate(start.getDate()-days+1)
  filters.from=dateString(start); filters.to=dateString(today); void load()
}
async function load() {
  error.value=''; loading.value=true
  try { report.value=(await api.get<Row>('/admin/reports',{params:filters})).data }
  catch (exception) { error.value=errorText(exception) }
  finally { loading.value=false }
}
onMounted(() => range(7))
const trend = computed(() => {
  const series=report.value?.trend || {}
  return {animation:false,tooltip:{trigger:'axis'},grid:{left:54,right:18,top:16,bottom:38},
    xAxis:{type:'category',boundaryGap:false,data:Object.keys(series).map(day=>day.slice(5))},
    yAxis:{type:'value',min:0},series:[{type:'line',smooth:true,data:Object.values(series),areaStyle:{opacity:.13},itemStyle:{color:'#18745b'}}]}
})
const bars = computed(() => {
  const rows=(report.value?.ranking || []).slice().reverse()
  return {animation:false,tooltip:{trigger:'axis'},grid:{left:124,right:20,top:12,bottom:30},
    xAxis:{type:'value',minInterval:1},yAxis:{type:'category',axisLabel:{width:102,overflow:'truncate'},data:rows.map((r:Row)=>r.name)},
    series:[{type:'bar',data:rows.map((r:Row)=>r.quantity),barMaxWidth:24,itemStyle:{color:'#27815f',borderRadius:[0,5,5,0]}}]}
})
const donut = computed(() => ({animation:false,tooltip:{trigger:'item'},legend:{bottom:0},color:['#207456','#89bf8a','#cbdb8b','#467094','#c59257'],
  series:[{type:'pie',radius:['42%','68%'],center:['50%','44%'],label:{show:false},
    data:(report.value?.categoryShare || []).map((r:Row)=>({name:r.name,value:r.amount}))}]}))
</script>
<template>
  <form class="panel admin-filters" @submit.prevent="load">
    <div class="category-chips"><button type="button" @click="range(1)">今天</button><button type="button" @click="range(7)">近 7 天</button>
      <button type="button" @click="range(30)">近 30 天</button><button type="button" @click="range(0)">本月</button></div>
    <label>开始日期<input type="date" v-model="filters.from" required></label>
    <label>结束日期<input type="date" v-model="filters.to" required></label>
    <label>分组<select v-model="filters.grain"><option value="day">按日</option><option value="week">按周</option><option value="month">按月</option></select></label>
    <button class="button small" :disabled="loading">查询</button>
  </form>
  <p v-if="error" class="notice error">{{ error }}</p>
  <template v-if="report">
    <div class="metric-grid">
      <article v-for="metric in [{name:'订单总数',value:report.cards.orderCount},{name:'已完成',value:report.cards.completedCount},{name:'已取消',value:report.cards.cancelledCount},
      {name:'待发货 · 实时',value:report.cards.pendingShipment},{name:'待审核 · 实时',value:report.cards.pendingReview},{name:'已完成销售额',value:money(report.cards.salesAmount)}]" :key="metric.name" class="panel metric">
        <p>{{ metric.name }}</p><strong>{{ metric.value }}</strong>
      </article>
    </div>
    <div class="charts-grid">
      <ChartPanel title="销售额趋势" :option="trend" />
      <ChartPanel title="商品销量排行" :option="bars" :empty="!report.ranking.length" />
      <ChartPanel title="分类销售额占比" :option="donut" :empty="!report.categoryShare.length" />
    </div>
    <div class="admin-pair">
      <section class="panel"><h2>热销商品</h2><el-table :data="report.ranking" empty-text="暂无已完成订单"><el-table-column label="商品" prop="name"/><el-table-column label="销量" prop="quantity" width="85"/></el-table></section>
      <section class="panel"><h2>滞销商品</h2><el-table :data="report.slow"><el-table-column label="商品" prop="name"/><el-table-column label="销量" prop="quantity" width="85"/></el-table></section>
      <section class="panel"><h2>顾客消费次数</h2><el-table :data="report.customers" empty-text="暂无已完成订单"><el-table-column label="顾客" prop="name"/><el-table-column label="次数" prop="quantity" width="85"/></el-table></section>
    </div>
  </template>
</template>
