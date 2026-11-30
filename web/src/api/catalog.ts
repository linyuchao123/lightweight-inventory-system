import { request } from './http'

export interface Product {
  id: number
  code: string
  name: string
  spec: string
  unit: string
  referencePrice: number
  safetyStock: number
}

export interface ProductPayload {
  code: string
  name: string
  spec: string
  unit: string
  referencePrice: number
  safetyStock: number
}

export function listProducts(keyword = ''): Promise<Product[]> {
  const query = keyword ? `?keyword=${encodeURIComponent(keyword)}` : ''
  return request<Product[]>(`/api/products${query}`)
}

export function createProduct(payload: ProductPayload): Promise<Product> {
  return request<Product>('/api/products', {
    method: 'POST',
    body: JSON.stringify(payload),
  })
}

export function updateProduct(id: number, payload: ProductPayload): Promise<Product> {
  return request<Product>(`/api/products/${id}`, {
    method: 'PUT',
    body: JSON.stringify(payload),
  })
}

export function deleteProduct(id: number): Promise<{ id: number; message: string }> {
  return request<{ id: number; message: string }>(`/api/products/${id}`, { method: 'DELETE' })
}

export type PartyType = 'SUPPLIER' | 'CUSTOMER'

export interface Party {
  id: number
  type: PartyType
  name: string
  contact: string
  phone: string
}

export interface PartyPayload {
  name: string
  contact: string
  phone: string
}

export function listParties(type?: PartyType, keyword = ''): Promise<Party[]> {
  const params = new URLSearchParams()
  if (type) params.set('type', type)
  if (keyword) params.set('keyword', keyword)
  const query = params.toString() ? `?${params}` : ''
  return request<Party[]>(`/api/parties${query}`)
}

export function createParty(payload: PartyPayload & { type: PartyType }): Promise<Party> {
  return request<Party>('/api/parties', {
    method: 'POST',
    body: JSON.stringify(payload),
  })
}

export function updateParty(id: number, payload: PartyPayload): Promise<Party> {
  return request<Party>(`/api/parties/${id}`, {
    method: 'PUT',
    body: JSON.stringify(payload),
  })
}

export function deleteParty(id: number): Promise<{ id: number; message: string }> {
  return request<{ id: number; message: string }>(`/api/parties/${id}`, { method: 'DELETE' })
}

export interface Warehouse {
  id: number
  code: string
  name: string
  location: string
  isDefault: number
}

export interface WarehousePayload {
  code: string
  name: string
  location: string
}

export function listWarehouses(keyword = ''): Promise<Warehouse[]> {
  const query = keyword ? `?keyword=${encodeURIComponent(keyword)}` : ''
  return request<Warehouse[]>(`/api/warehouses${query}`)
}

export function createWarehouse(payload: WarehousePayload): Promise<Warehouse> {
  return request<Warehouse>('/api/warehouses', {
    method: 'POST',
    body: JSON.stringify(payload),
  })
}
