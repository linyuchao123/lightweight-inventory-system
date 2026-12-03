import { request } from './http'

export type DocumentType = 'PURCHASE' | 'SALES'

export interface DocumentLine {
  productId: number | null
  quantity: number
  unitPrice: number
}

export interface SaveDocumentPayload {
  type: DocumentType
  partyId: number
  warehouseId: number
  items: Array<{ productId: number; quantity: number; unitPrice: number }>
  requestId?: string
}

export interface DocumentItem {
  id: number
  productId: number
  quantity: number
  unitPrice: number
  subtotal: number
}

export interface DocumentRecord {
  id: number
  docNo: string
  type: DocumentType
  partyId: number
  warehouseId: number
  status: 'DRAFT' | 'APPROVED'
  totalAmount: number
  createdBy: string
  approvedBy?: string | null
  items?: DocumentItem[]
}

export function listDocuments(type?: DocumentType, status?: string, docNo?: string): Promise<DocumentRecord[]> {
  const params = new URLSearchParams()
  if (type) params.set('type', type)
  if (status) params.set('status', status)
  if (docNo) params.set('docNo', docNo)
  const query = params.toString() ? `?${params}` : ''
  return request<DocumentRecord[]>(`/api/documents${query}`)
}

export function getDocument(id: number): Promise<DocumentRecord> {
  return request<DocumentRecord>(`/api/documents/${id}`)
}

export function createDocument(payload: SaveDocumentPayload): Promise<DocumentRecord> {
  return request<DocumentRecord>('/api/documents', {
    method: 'POST',
    body: JSON.stringify(payload),
  })
}

export function updateDocument(id: number, payload: SaveDocumentPayload): Promise<DocumentRecord> {
  return request<DocumentRecord>(`/api/documents/${id}`, {
    method: 'PUT',
    body: JSON.stringify(payload),
  })
}

export function deleteDocument(id: number): Promise<{ id: number; message: string }> {
  return request<{ id: number; message: string }>(`/api/documents/${id}`, { method: 'DELETE' })
}

export interface ApprovalResult {
  id: number
  docNo: string
  type: DocumentType
  status: string
  approvedBy: string
}

export function approveDocument(id: number): Promise<ApprovalResult> {
  return request<ApprovalResult>(`/api/documents/${id}/approve`, {
    method: 'POST',
    body: '{}',
  })
}
