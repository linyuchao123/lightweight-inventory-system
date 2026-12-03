import { request } from './http'

export interface DashboardSummary {
  todayInboundAmount: number
  todayOutboundAmount: number
  stockTotalAmount: number
  alertProductCount: number
}

export function getDashboard(): Promise<DashboardSummary> {
  return request<DashboardSummary>('/api/dashboard')
}
