import { getToken, request } from './http'

export interface Profile {
  username: string
  role: 'ADMIN' | 'OPERATOR'
  realName: string
  phone: string
  email: string
  note: string
  avatarPath: string
}

export type ProfilePayload = Pick<Profile, 'realName' | 'phone' | 'email' | 'note'>

export function getProfile(): Promise<Profile> {
  return request<Profile>('/api/profile')
}

export function updateProfile(payload: ProfilePayload): Promise<Profile> {
  return request<Profile>('/api/profile', {
    method: 'PUT',
    body: JSON.stringify(payload),
  })
}

/** 头像上传不能用 JSON 请求头，单独走 multipart。 */
export async function uploadAvatar(file: File): Promise<Profile> {
  const body = new FormData()
  body.append('file', file)
  const token = getToken()
  const response = await fetch('/api/profile/avatar', {
    method: 'POST',
    headers: token ? { Authorization: `Bearer ${token}` } : {},
    body,
  })
  if (!response.ok) {
    let message = `上传失败 (${response.status})`
    try {
      const data = (await response.json()) as { message?: string }
      if (data.message) message = data.message
    } catch {
      // 非 JSON 响应保留默认提示
    }
    throw new Error(message)
  }
  return (await response.json()) as Profile
}
