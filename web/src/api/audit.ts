import { request } from './http'

export interface AuditRecord {
  id: number
  actionType: string
  operator: string
  detail: string
  createdAt: string | number | number[]
}

export interface AuditQuery {
  actionType?: string
  startDate?: string
  endDate?: string
}

export const AUDIT_TYPES: { value: string; label: string }[] = [
  { value: 'LOGIN', label: '登录' },
  { value: 'LOGIN_FAILED', label: '登录失败' },
  { value: 'APPROVE', label: '审核' },
  { value: 'PRODUCT_CREATE', label: '新增商品' },
  { value: 'PRODUCT_UPDATE', label: '修改商品' },
  { value: 'PRODUCT_DELETE', label: '删除商品' },
  { value: 'PARTY_CREATE', label: '新增档案' },
  { value: 'PARTY_UPDATE', label: '修改档案' },
  { value: 'PARTY_DELETE', label: '删除档案' },
  { value: 'WAREHOUSE_CREATE', label: '新增仓库' },
  { value: 'USER_CREATE', label: '新增账号' },
  { value: 'USER_DISABLE', label: '停用账号' },
]

export function listAudits(query: AuditQuery = {}): Promise<AuditRecord[]> {
  const params = new URLSearchParams()
  if (query.actionType) params.set('actionType', query.actionType)
  if (query.startDate) params.set('startDate', query.startDate)
  if (query.endDate) params.set('endDate', query.endDate)
  const suffix = params.toString() ? `?${params}` : ''
  return request<AuditRecord[]>(`/api/audits${suffix}`)
}
