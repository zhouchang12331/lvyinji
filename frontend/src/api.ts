import axios from 'axios'

export type Row = Record<string, any>
export interface Page<T = Row> { items: T[]; total: number }
export interface Profile { username: string; role: string; permissions: string[] }

export const api = axios.create({ baseURL: '/api', withCredentials: true })
let csrf: { headerName: string; token: string } | undefined

export function resetCsrf() {
  csrf = undefined
}

api.interceptors.request.use(async config => {
  if (!['get', 'head', 'options'].includes((config.method || 'get').toLowerCase())) {
    if (!csrf) csrf = (await api.get('/auth/csrf')).data
    if (csrf) config.headers.set(csrf.headerName, csrf.token)
  }
  return config
})

export function errorText(error: unknown) {
  if (axios.isAxiosError(error)) {
    const status = error.response?.status
    return error.response?.data?.detail || (status === 401 ? '请登录后继续' :
      status === 403 ? '操作未获授权，请刷新页面后重试' :
      status === 404 ? '记录不存在或已下架' : '操作未完成，请稍后再试')
  }
  return '操作未完成，请稍后再试'
}

export const money = (amount: number | string | null | undefined) =>
  '¥' + Number(amount ?? 0).toLocaleString('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })

export const time = (value: string | null | undefined) => value ? value.replace('T', ' ').slice(0, 16) : '—'

export const orderStates: Record<string, string> = {
  PENDING_PAYMENT: '待支付', PENDING_SHIPMENT: '待发货', SHIPPED: '已发货',
  COMPLETED: '已完成', CANCELLED: '已取消',
}
export const paymentStates: Record<string, string> = { UNPAID: '未支付', PAID: '已支付', REFUNDED: '已退款' }
export const reviewStates: Record<string, string> = { PENDING: '审核中', APPROVED: '已通过', REJECTED: '已拒绝' }

export const image = (value: string | null | undefined) =>
  value && (/^\/images\//.test(value) || /^https?:\/\//.test(value)) ? value : '/images/demo/football.png'

