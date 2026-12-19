<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { api, errorText, money, orderStates, paymentStates, resetCsrf, reviewStates, time, type Page, type Row } from '../api'
import { useAuth } from '../auth'
import AdminDashboard from '../components/AdminDashboard.vue'
import Pager from '../components/Pager.vue'

const route=useRoute()
const router=useRouter()
const auth=useAuth()
const links=[
  ['overview','经营概览','REPORT_READ'],['products','商品与库存','CATALOG_MANAGE'],['taxonomy','分类与球队','CATALOG_MANAGE'],
  ['orders','订单管理','ORDER_MANAGE'],['customers','顾客查询','CUSTOMER_READ'],['accounts','账号管理','ACCOUNT_MANAGE'],['roles','角色权限','ROLE_MANAGE'],['security','修改密码','PROFILE_SELF'],
]
const available=computed(()=>links.filter(link=>auth.user?.permissions.includes(link[2])))
const section=computed(()=>String(route.params.section || available.value[0]?.[0] || 'overview'))
const title=computed(()=>links.find(link=>link[0]===section.value)?.[1] || '管理台')
const page=ref(1), total=ref(0)
const table=ref<Row[]>([]), categories=ref<Row[]>([]), teams=ref<Row[]>([])
const access=ref<Row | null>(null)
const stockLog=ref<Row[]>([]), current=ref<Row | null>(null)
const filters=reactive({keyword:'',number:'',buyer:'',status:'',payment:'',from:'',to:'',categoryId:''})
const error=ref(''), dialog=ref(''), form=ref<Row>({})
const canStock=computed(()=>auth.user?.permissions.includes('STOCK_MANAGE'))
const pending=computed(()=>current.value?.cancellations?.find((row:Row)=>row.reviewStatus==='PENDING'))
let requestId=0
const passwordForm=reactive({oldPassword:'',password:'',confirmPassword:''})
async function updatePassword() {
  try {
    await api.put('/auth/password',passwordForm)
    resetCsrf(); await auth.refresh(); await router.push('/login'); ElMessage.success('密码已修改，请重新登录')
  } catch (exception) { actionError(exception) }
}
async function referenceData() {
  const [cs,ts]=await Promise.all([api.get<Row[]>('/catalog/categories'),api.get<Row[]>('/catalog/teams')])
  categories.value=cs.data; teams.value=ts.data
}
async function load(next=1) {
  const id=++requestId
  page.value=next; error.value=''
  try {
    if (section.value==='overview') return
    if (section.value==='roles') { const {data}=await api.get<Row>('/admin/roles'); if(id===requestId) access.value=data; return }
    if (section.value==='taxonomy') { await referenceData(); return }
    if (!['products','orders','customers','accounts'].includes(section.value)) return
    if (section.value==='products' && !categories.value.length) await referenceData()
    const allowed = section.value==='orders' ? ['number','buyer','status','payment','from','to'] : section.value==='products' ? ['keyword','categoryId'] : ['keyword']
    const params=Object.fromEntries(Object.entries({...filters,page:next,size:15}).filter(([key,value])=>value!=='' && (allowed.includes(key)|| ['page','size'].includes(key))))
    const {data}=await api.get<Page>('/admin/'+section.value,{params})
    if (id===requestId) { table.value=data.items; total.value=data.total }
  } catch (exception) { if (id===requestId) error.value=errorText(exception) }
}
watch(section,()=>{table.value=[];total.value=0;dialog.value='';Object.assign(filters,{keyword:'',number:'',buyer:'',status:'',payment:'',from:'',to:'',categoryId:''});void load()},{immediate:true})
function open(name:string, values:Row) { form.value={...values}; dialog.value=name }
function actionError(error:unknown) { ElMessage.error(errorText(error)) }
async function write(path:string, input:Row, id?:number) {
  if(id) await api.put(path+'/'+id,input)
  else await api.post(path,input)
}
async function showProduct(id:number) {
  try {
    current.value=(await api.get<Row>('/admin/products/'+id)).data
    open('product',{...current.value,number:current.value.productNo,name:current.value.productName,imageUrl:current.value.mainImageUrl,
      status:current.value.saleStatus,imagesText:current.value.images.map((image:Row)=>image.imageUrl).join('\n')})
  } catch (exception) { actionError(exception) }
}
function newProduct() { current.value=null;open('product',{number:'',name:'',categoryId:categories.value[0]?.id,teamId:null,description:'',imageUrl:'/images/demo/football.png',status:'OFF_SALE',imagesText:''}) }
async function saveProduct() {
  try {
    const data={...form.value,images:form.value.imagesText.split(/\r?\n/).map((line:string)=>line.trim()).filter(Boolean)}
    const id=form.value.id
    if (id) await api.put('/admin/products/'+id,data)
    else {
      const response=await api.post<Row>('/admin/products',data)
      await showProduct(response.data.id);await load(page.value);ElMessage.success('商品已创建，可以添加规格');return
    }
    dialog.value='';await load(page.value);ElMessage.success('商品已保存')
  } catch(exception){actionError(exception)}
}
async function remove(path:string, label:string) {
  try { await ElMessageBox.confirm('确定删除'+label+'？','确认删除',{type:'warning'}) }
  catch { return }
  try { await api.delete(path); await load(); ElMessage.success('已删除') }
  catch(exception){actionError(exception)}
}
function setSku(sku?:Row) {
  open('sku',sku ? {id:sku.id,name:sku.skuName,price:sku.unitPrice,enabled:Boolean(sku.enabled)} : {name:'',price:0,initialStock:999,enabled:true})
}
async function saveSku() {
  try { const id=current.value?.id;await write('/admin/products/'+id+'/skus',form.value,form.value.id);await showProduct(id);await load(page.value) }
  catch(exception){actionError(exception)}
}
async function showStock(sku:Row) {
  try {
    stockLog.value=(await api.get<Row[]>('/admin/stock/'+sku.id+'/logs')).data
    open('stock',{id:sku.id,quantity:sku.stockQty,reason:''})
  } catch(exception){actionError(exception)}
}
async function saveStock() {
  try {await api.put('/admin/stock/'+form.value.id,form.value);await showProduct(current.value?.id);ElMessage.success('库存已调整')}
  catch(exception){actionError(exception)}
}
async function saveTaxonomy() {
  try {await write('/admin/'+(dialog.value==='category'?'categories':'teams'),form.value,form.value.id);dialog.value='';await load()}
  catch(exception){actionError(exception)}
}
async function showOrder(id:number) {
  try {current.value=(await api.get<Row>('/admin/orders/'+id)).data;open('order',{logisticsCompany:'',trackingNo:'',note:''})}
  catch(exception){actionError(exception)}
}
async function handleOrder(decision?:boolean) {
  const id=current.value?.id
  try {
    if (decision===undefined) await api.post('/admin/orders/'+id+'/shipment',form.value)
    else await api.put('/admin/orders/'+id+'/cancellations/'+pending.value.id,{approved:decision,note:form.value.note})
    await showOrder(id);await load(page.value);ElMessage.success('订单已更新')
  } catch(exception){actionError(exception)}
}
async function saveAccount() {
  try {await write('/admin/accounts',form.value,form.value.id);dialog.value='';await load(page.value);await auth.refresh()}
  catch(exception){actionError(exception)}
}
function editRole(role:Row) {
  open('role',{id:role.id,roleCode:role.roleCode,codes:access.value?.grants.filter((grant:Row)=>grant.roleId===role.id).map((grant:Row)=>grant.permissionCode)||[]})
}
async function saveRole() {
  try {await api.put('/admin/roles/'+form.value.id+'/permissions',form.value);dialog.value='';await load();ElMessage.success('权限已保存')}
  catch(exception){actionError(exception)}
}
</script>
<template>
  <main class="admin-layout">
    <aside class="admin-sidebar"><p class="eyebrow">绿茵集管理台</p>
      <nav aria-label="管理菜单"><RouterLink v-for="link in available" :key="link[0]" :to="'/admin/'+link[0]" :class="{active:section===link[0]}">{{ link[1] }}</RouterLink></nav>
      <RouterLink to="/" class="back-link">返回商店</RouterLink>
    </aside>
    <section class="admin-main stack">
      <div class="section-title"><div><p class="eyebrow">管理台</p><h1>{{ title }}</h1></div><span class="pill">{{ auth.user?.role==='SUPER_ADMIN' ? '超级管理员' : '普通管理员' }}</span></div>
      <p v-if="error" class="notice error">{{ error }}</p>
      <AdminDashboard v-if="section==='overview'" />
      <section v-else-if="section==='products'" class="panel stack">
        <form class="admin-filters" @submit.prevent="load()">
          <input v-model="filters.keyword" placeholder="商品名或编号" aria-label="商品名或编号">
          <select v-model="filters.categoryId" aria-label="商品分类"><option value="">全部分类</option><option v-for="c in categories" :key="c.id" :value="c.id">{{ c.name }}</option></select>
          <button class="button secondary small">筛选</button><button type="button" class="button small" @click="newProduct">新增商品</button>
        </form>
        <el-table :data="table" empty-text="没有符合条件的商品">
          <el-table-column prop="productNo" label="编号" min-width="95"/>
          <el-table-column prop="productName" label="商品" min-width="180"/>
          <el-table-column prop="categoryName" label="分类" min-width="90"/>
          <el-table-column label="状态" width="92"><template #default="{row}"><el-tag :type="row.saleStatus==='ON_SALE'?'success':'info'">{{ row.saleStatus==='ON_SALE'?'在售':'已下架' }}</el-tag></template></el-table-column>
          <el-table-column label="操作" width="170"><template #default="{row}"><el-button link type="primary" @click="showProduct(row.id)">编辑及规格</el-button><el-button link type="danger" @click="remove('/admin/products/'+row.id,'商品')">删除</el-button></template></el-table-column>
        </el-table>
        <Pager :page="page" :size="15" :total="total" @change="load" />
      </section>
      <div v-else-if="section==='taxonomy'" class="admin-pair">
        <section class="panel stack"><div class="section-title"><h2>商品分类</h2><button class="button small" @click="open('category',{name:'',sortOrder:0})">新增分类</button></div>
          <el-table :data="categories"><el-table-column prop="name" label="分类"/><el-table-column prop="sortOrder" label="顺序" width="65"/>
            <el-table-column label="操作" width="115"><template #default="{row}"><el-button link type="primary" @click="open('category',row)">编辑</el-button><el-button link type="danger" @click="remove('/admin/categories/'+row.id,'分类')">删除</el-button></template></el-table-column>
          </el-table>
        </section>
        <section class="panel stack"><div class="section-title"><h2>球队</h2><button class="button small" @click="open('team',{name:'',type:'CLUB'})">新增球队</button></div>
          <el-table :data="teams" max-height="590"><el-table-column prop="name" label="球队"/><el-table-column label="类型" width="78"><template #default="{row}">{{ row.type==='CLUB'?'俱乐部':'国家队' }}</template></el-table-column>
            <el-table-column label="操作" width="115"><template #default="{row}"><el-button link type="primary" @click="open('team',row)">编辑</el-button><el-button link type="danger" @click="remove('/admin/teams/'+row.id,'球队')">删除</el-button></template></el-table-column>
          </el-table>
        </section>
      </div>
      <section v-else-if="section==='orders'" class="panel stack">
        <form class="admin-filters" @submit.prevent="load()">
          <input v-model="filters.number" placeholder="订单编号" aria-label="订单编号"><input v-model="filters.buyer" placeholder="顾客或手机号" aria-label="顾客或手机号">
          <select v-model="filters.status" aria-label="订单状态"><option value="">全部订单状态</option><option v-for="(label,key) in orderStates" :key="key" :value="key">{{ label }}</option></select>
          <select v-model="filters.payment" aria-label="支付状态"><option value="">全部支付状态</option><option v-for="(label,key) in paymentStates" :key="key" :value="key">{{ label }}</option></select>
          <label>起始日期<input type="date" v-model="filters.from"></label><label>截止日期<input type="date" v-model="filters.to"></label><button class="button small">筛选</button>
        </form>
        <el-table :data="table" empty-text="暂无订单"><el-table-column prop="orderNo" label="订单编号" min-width="205" show-overflow-tooltip/>
          <el-table-column prop="username" label="顾客" min-width="90" />
          <el-table-column label="状态" min-width="96"><template #default="{row}">{{ row.pendingReview ? '取消审核中' : orderStates[row.orderStatus] }}</template></el-table-column>
          <el-table-column label="金额" min-width="88"><template #default="{row}">{{money(row.totalAmount)}}</template></el-table-column>
          <el-table-column label="下单时间" min-width="145"><template #default="{row}">{{time(row.createdAt)}}</template></el-table-column>
          <el-table-column label="操作" width="80"><template #default="{row}"><el-button type="primary" link @click="showOrder(row.id)">详情</el-button></template></el-table-column>
        </el-table>
        <Pager :page="page" :size="15" :total="total" @change="load" />
      </section>
      <section v-else-if="['customers','accounts'].includes(section)" class="panel stack">
        <form class="admin-filters" @submit.prevent="load()"><input v-model="filters.keyword" placeholder="用户名、昵称或手机号" aria-label="顾客关键词">
          <button class="button small secondary">搜索</button><button v-if="section==='accounts'" type="button" class="button small" @click="open('account',{username:'',role:'ADMIN',password:''})">创建管理员</button></form>
        <el-table :data="table"><el-table-column prop="username" label="用户名"/><el-table-column prop="nickname" label="昵称"/><el-table-column prop="mobile" label="手机号"/>
          <el-table-column label="角色" min-width="85"><template #default="{row}">{{ ({ADMIN:'普通管理员',SUPER_ADMIN:'超级管理员',CUSTOMER:'顾客'} as Row)[row.roleCode] }}</template></el-table-column>
          <el-table-column label="状态" width="78"><template #default="{row}">{{ row.enabled ? '启用' : '禁用' }}</template></el-table-column>
          <el-table-column v-if="section==='accounts'" label="操作" width="90"><template #default="{row}"><el-button link type="primary" @click="open('account',{...row,role:row.roleCode,enabled:Boolean(row.enabled)})">设置</el-button></template></el-table-column>
        </el-table>
        <Pager :page="page" :size="15" :total="total" @change="load" />
      </section>
      <section v-else-if="section==='roles' && access" class="panel stack">
        <el-table :data="access.roles"><el-table-column prop="roleName" label="角色"/><el-table-column label="权限" min-width="350">
          <template #default="{row}"><span v-for="grant in access.grants.filter((g:Row)=>g.roleId===row.id)" :key="grant.permissionCode" class="pill permission-pill">{{ access.permissions.find((p:Row)=>p.permissionCode===grant.permissionCode)?.permissionName }}</span></template>
        </el-table-column><el-table-column label="操作" width="110"><template #default="{row}"><el-button v-if="row.roleCode!=='SUPER_ADMIN'" link type="primary" @click="editRole(row)">配置权限</el-button></template></el-table-column></el-table>
      </section>

      <form v-else-if="section==='security'" class="panel stack admin-password" @submit.prevent="updatePassword">
        <label>原密码<input v-model="passwordForm.oldPassword" required type="password" autocomplete="current-password"></label>
        <label>新密码<input v-model="passwordForm.password" required minlength="8" type="password" autocomplete="new-password"></label>
        <label>确认新密码<input v-model="passwordForm.confirmPassword" required type="password" autocomplete="new-password"></label>
        <button class="button small">修改密码</button>
      </form>

      <el-dialog :model-value="!!dialog" @close="dialog=''" :title="({product:'商品资料',sku:'编辑规格',stock:'库存调整与流水',category:'分类资料',team:'球队资料',order:'订单详情',account:'账号设置',role:'配置权限'} as Row)[dialog]" width="min(720px, 94vw)">
        <form v-if="dialog==='product'" class="stack" @submit.prevent="saveProduct">
          <div class="form-grid"><label>商品编号<input v-model="form.number" required></label><label>商品名称<input v-model="form.name" required></label>
            <label>分类<select v-model="form.categoryId" required><option v-for="c in categories" :key="c.id" :value="c.id">{{c.name}}</option></select></label>
            <label>球队<select v-model="form.teamId"><option :value="null">无关联球队</option><option v-for="t in teams" :key="t.id" :value="t.id">{{t.name}}</option></select></label>
            <label>状态<select v-model="form.status"><option value="OFF_SALE">下架</option><option value="ON_SALE" :disabled="!form.id">上架</option></select></label><label>主图地址<input v-model="form.imageUrl" required></label></div>
          <label>描述<textarea v-model="form.description"></textarea></label><label>详情图片地址（每行一张）<textarea v-model="form.imagesText"></textarea></label>
          <button class="button small">保存商品</button>
          <template v-if="current?.id"><div class="section-title"><h3>商品规格</h3><button type="button" class="button secondary small" @click="setSku()">新增规格</button></div>
            <el-table :data="current.skus"><el-table-column prop="skuName" label="规格"/><el-table-column prop="unitPrice" label="单价"/><el-table-column prop="stockQty" label="库存"/>
              <el-table-column label="操作" width="125"><template #default="{row}"><el-button link type="primary" @click="setSku(row)">编辑</el-button><el-button v-if="canStock" link type="primary" @click="showStock(row)">库存</el-button></template></el-table-column>
            </el-table></template>
        </form>
        <form v-else-if="dialog==='sku'" class="stack" @submit.prevent="saveSku">
          <label>规格名<input v-model="form.name" required></label><label>单价<input v-model.number="form.price" type="number" min="0" step=".01" required></label>
          <label v-if="!form.id">初始库存<input v-model.number="form.initialStock" type="number" min="0" required></label>
          <label class="checkbox"><input type="checkbox" v-model="form.enabled">启用规格</label><button class="button small">保存规格</button>
        </form>
        <form v-else-if="dialog==='stock'" class="stack" @submit.prevent="saveStock">
          <label>调整后的库存<input v-model.number="form.quantity" type="number" min="0" required></label><label>调整原因<input v-model="form.reason" maxlength="200" required></label>
          <button class="button small">保存调整</button><h3>最近库存流水</h3><el-table :data="stockLog" empty-text="暂无变更">
            <el-table-column prop="qtyDelta" label="变化" width="65"/><el-table-column prop="qtyAfter" label="变更后" width="80"/><el-table-column prop="changeReason" label="原因"/><el-table-column prop="username" label="操作人"/>
            <el-table-column label="时间" width="145"><template #default="{row}">{{ time(row.createdAt) }}</template></el-table-column></el-table>
        </form>
        <form v-else-if="dialog==='category'||dialog==='team'" class="stack" @submit.prevent="saveTaxonomy">
          <label>名称<input v-model="form.name" required></label><label v-if="dialog==='category'">显示顺序<input v-model.number="form.sortOrder" type="number" min="0" required></label>
          <label v-else>球队类型<select v-model="form.type"><option value="CLUB">俱乐部</option><option value="NATIONAL">国家队</option></select></label><button class="button small">保存</button>
        </form>
        <div v-else-if="dialog==='order' && current" class="stack">
          <div class="section-title"><div><p class="meta">{{ current.orderNo }}</p><h3>{{ orderStates[current.orderStatus] }} · {{ paymentStates[current.paymentStatus] }}</h3></div><strong>{{ money(current.totalAmount) }}</strong></div>
          <div class="order-info"><p>顾客 {{ current.username }}，下单 {{ time(current.createdAt) }}</p><p>收件 {{ current.recipientName }} · {{ current.recipientMobile }} · {{ current.shippingAddress }}</p>
            <p v-if="current.customerRemark">备注 {{ current.customerRemark }}</p><p v-if="current.trackingNo">物流 {{ current.logisticsCompany }} · {{ current.trackingNo }}</p></div>
          <div class="item-line" v-for="item in current.items" :key="item.id"><strong>{{ item.productNameSnapshot }}</strong><span>{{item.skuNameSnapshot}} × {{item.quantity}}</span><span>{{money(item.unitPrice)}}</span></div>
          <div v-for="request in current.cancellations" :key="request.id" class="notice">取消申请 · {{ reviewStates[request.reviewStatus] }} <span>{{ request.requestReason || '' }} {{ request.reviewNote || '' }}</span></div>
          <div v-if="pending" class="stack"><label>审核意见<input v-model="form.note" placeholder="拒绝时必填"></label><div class="inline"><button class="button small" @click="handleOrder(true)">同意取消并退款</button><button class="button secondary small" @click="handleOrder(false)">拒绝取消</button></div></div>
          <form v-else-if="current.orderStatus==='PENDING_SHIPMENT'" class="stack" @submit.prevent="handleOrder()">
            <div class="form-grid"><label>物流公司<input v-model="form.logisticsCompany" required></label><label>运单号<input v-model="form.trackingNo" required></label></div><button class="button small">确认发货</button>
          </form>
        </div>
        <form v-else-if="dialog==='account'" class="stack" @submit.prevent="saveAccount">
          <label>用户名<input v-model="form.username" required :disabled="!!form.id"></label><label v-if="!form.id">初始密码<input v-model="form.password" type="password" required minlength="8"></label>
          <label>角色<select v-model="form.role"><option v-if="form.id" value="CUSTOMER">顾客</option><option value="ADMIN">普通管理员</option><option value="SUPER_ADMIN">超级管理员</option></select></label>
          <label v-if="form.id" class="checkbox"><input type="checkbox" v-model="form.enabled">启用账号</label><button class="button small">保存</button>
        </form>
        <form v-else-if="dialog==='role' && access" class="stack" @submit.prevent="saveRole">
          <label v-for="permission in access.permissions.filter((p:Row)=>form.roleCode!=='CUSTOMER'||['PROFILE_SELF','CHECKOUT_SELF','CATALOG_READ'].includes(p.permissionCode))" :key="permission.permissionCode" class="checkbox">
            <input type="checkbox" v-model="form.codes" :value="permission.permissionCode">{{permission.permissionName}}
          </label><button class="button small">保存权限</button>
        </form>
      </el-dialog>
    </section>
  </main>
</template>
