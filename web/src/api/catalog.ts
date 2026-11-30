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
