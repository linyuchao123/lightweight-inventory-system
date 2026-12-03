import { request } from './http'

export interface StockBalance {
  productId: number
  productName: string
  warehouseId: number
  warehouseName: string
  quantity: number
}

export interface StockLedger {
  id: number
  productId: number
  productName?: string
  warehouseId: number
  warehouseName?: string
  changeType: 'IN' | 'OUT'
  quantity: number
  beforeQty: number
  afterQty: number
  docNo: string
  approvedBy: string
  createdAt: string | number | number[]
}

export interface StockAlert {
  productId: number
  productCode: string
  productName: string
  safetyStock: number
  quantity: number
}

export function listAlerts(): Promise<StockAlert[]> {
  return request<StockAlert[]>('/api/stock/alerts')
}

export interface LedgerQuery {
  docNo?: string
  productId?: number
  warehouseId?: number
  changeType?: 'IN' | 'OUT' | ''
  startDate?: string
  endDate?: string
}

export function listBalances(productId?: number, warehouseId?: number): Promise<StockBalance[]> {
  const params = new URLSearchParams()
  if (productId) params.set('productId', String(productId))
  if (warehouseId) params.set('warehouseId', String(warehouseId))
  const query = params.toString() ? `?${params}` : ''
  return request<StockBalance[]>(`/api/stock/balances${query}`)
}

export function listLedgers(query: LedgerQuery = {}): Promise<StockLedger[]> {
  const params = new URLSearchParams()
  if (query.docNo) params.set('docNo', query.docNo)
  if (query.productId) params.set('productId', String(query.productId))
  if (query.warehouseId) params.set('warehouseId', String(query.warehouseId))
  if (query.changeType) params.set('changeType', query.changeType)
  if (query.startDate) params.set('startDate', query.startDate)
  if (query.endDate) params.set('endDate', query.endDate)
  const suffix = params.toString() ? `?${params}` : ''
  return request<StockLedger[]>(`/api/stock/ledgers${suffix}`)
}
