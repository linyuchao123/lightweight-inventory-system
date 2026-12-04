import { createRouter, createWebHistory } from 'vue-router'
import { clearToken, fetchMe, getToken } from '../api/http'
import LoginView from '../views/LoginView.vue'
import HomeView from '../views/HomeView.vue'
import UsersView from '../views/UsersView.vue'
import CatalogView from '../views/CatalogView.vue'
import OrdersView from '../views/OrdersView.vue'
import ApprovalView from '../views/ApprovalView.vue'
import StockView from '../views/StockView.vue'
import LedgerView from '../views/LedgerView.vue'
import AlertsView from '../views/AlertsView.vue'
import DashboardView from '../views/DashboardView.vue'
import AuditView from '../views/AuditView.vue'
import ProfileView from '../views/ProfileView.vue'

const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/login', component: LoginView },
    { path: '/', component: HomeView, meta: { requiresAuth: true } },
    { path: '/users', component: UsersView, meta: { requiresAuth: true, requiresAdmin: true } },
    { path: '/catalog', component: CatalogView, meta: { requiresAuth: true } },
    { path: '/orders', component: OrdersView, meta: { requiresAuth: true } },
    { path: '/approval', component: ApprovalView, meta: { requiresAuth: true, requiresAdmin: true } },
    { path: '/stock', component: StockView, meta: { requiresAuth: true } },
    { path: '/ledger', component: LedgerView, meta: { requiresAuth: true } },
    { path: '/alerts', component: AlertsView, meta: { requiresAuth: true } },
    { path: '/dashboard', component: DashboardView, meta: { requiresAuth: true, requiresAdmin: true } },
    { path: '/audit', component: AuditView, meta: { requiresAuth: true, requiresAdmin: true } },
    { path: '/profile', component: ProfileView, meta: { requiresAuth: true } },
    { path: '/:pathMatch(.*)*', redirect: '/' },
  ],
})

router.beforeEach(async (to) => {
  if (to.meta.requiresAuth && !getToken()) {
    return '/login'
  }
  if (to.path === '/login' && getToken()) {
    return '/'
  }
  if (to.meta.requiresAdmin) {
    try {
      const me = await fetchMe()
      if (me.role !== 'ADMIN') return '/'
    } catch {
      clearToken()
      return '/login'
    }
  }
  return true
})

export default router
