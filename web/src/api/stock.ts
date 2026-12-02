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
  warehouseId: number
  changeType: 'IN' | 'OUT'
  quantity: number
  beforeQty: number
  afterQty: number
  docNo: string
  approvedBy: string
  createdAt: string | number | number[]
}

export function listBalances(productId?: number, warehouseId?: number): Promise<StockBalance[]> {
  const params = new URLSearchParams()
  if (productId) params.set('productId', String(productId))
  if (warehouseId) params.set('warehouseId', String(warehouseId))
  const query = params.toString() ? `?${params}` : ''
  return request<StockBalance[]>(`/api/stock/balances${query}`)
}

export function listLedgers(docNo?: string, productId?: number): Promise<StockLedger[]> {
  const params = new URLSearchParams()
  if (docNo) params.set('docNo', docNo)
  if (productId) params.set('productId', String(productId))
  const query = params.toString() ? `?${params}` : ''
  return request<StockLedger[]>(`/api/stock/ledgers${query}`)
}
