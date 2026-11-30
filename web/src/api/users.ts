import { request } from './http'

export interface UserAccount {
  id: number
  username: string
  role: 'ADMIN' | 'OPERATOR'
  enabled: number
}

export interface CreateUserPayload {
  username: string
  password: string
  role: string
}

export function listUsers(): Promise<UserAccount[]> {
  return request<UserAccount[]>('/api/users')
}

export function createUser(payload: CreateUserPayload): Promise<UserAccount> {
  return request<UserAccount>('/api/users', {
    method: 'POST',
    body: JSON.stringify(payload),
  })
}

export function disableUser(id: number): Promise<{ id: number; enabled: number }> {
  return request<{ id: number; enabled: number }>(`/api/users/${id}/enabled`, {
    method: 'PATCH',
    body: JSON.stringify({ enabled: false }),
  })
}
