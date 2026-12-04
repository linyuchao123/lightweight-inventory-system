<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { clearToken, fetchMe, logout, type CurrentUser } from '../api/http'
import { getProfile } from '../api/profile'

const route = useRoute()
const router = useRouter()
const me = ref<CurrentUser | null>(null)
const leaving = ref(false)
const avatarPath = ref('')

const LABELS: Record<string, string> = {
  orders: '单据录入',
  approval: '单据审核',
  stock: '库存查询',
  ledger: '库存流水',
  alerts: '库存预警',
  dashboard: '经营看板',
  catalog: '档案维护',
  catalogView: '档案查看',
  users: '用户管理',
  audit: '操作留痕',
}

const ROUTES: Record<string, string> = {
  orders: '/orders',
  approval: '/approval',
  stock: '/stock',
  ledger: '/ledger',
  alerts: '/alerts',
  dashboard: '/dashboard',
  audit: '/audit',
  catalog: '/catalog',
  catalogView: '/catalog',
  users: '/users',
}

const GROUPS = [
  { label: '单据作业', keys: ['orders', 'approval'] },
  { label: '库存', keys: ['stock', 'ledger', 'alerts'] },
  { label: '档案与账号', keys: ['catalog', 'catalogView', 'users'] },
  { label: '概览', keys: ['dashboard', 'audit'] },
]

const TITLES: Record<string, string> = {
  '/': '工作台',
  '/orders': '单据录入',
  '/approval': '单据审核',
  '/stock': '库存查询',
  '/ledger': '库存流水',
  '/alerts': '库存预警',
  '/dashboard': '经营看板',
  '/audit': '操作留痕',
  '/catalog': '档案',
  '/users': '用户管理',
  '/profile': '个人中心',
}

const pageTitle = computed(() => TITLES[route.path] ?? '轻量进销存系统')

const navGroups = computed(() => {
  if (!me.value) return []
  const keys = new Set<string>(me.value.menus)
  if (me.value.role === 'OPERATOR') keys.add('catalogView')
  return GROUPS
    .map((group) => ({ label: group.label, items: group.keys.filter((key) => keys.has(key)) }))
    .filter((group) => group.items.length > 0)
})

const today = new Intl.DateTimeFormat('zh-CN', {
  year: 'numeric', month: 'long', day: 'numeric', weekday: 'long',
}).format(new Date())

onMounted(async () => {
  try {
    me.value = await fetchMe()
    try {
      avatarPath.value = (await getProfile()).avatarPath
    } catch {
      // 头像读取失败不影响主导航
    }
  } catch {
    clearToken()
    await router.push('/login')
  }
})

function go(path: string): void {
  if (route.path !== path) router.push(path)
}

async function signOut(): Promise<void> {
  leaving.value = true
  try {
    await logout()
  } catch {
    // 服务端不可用时仍清除本地凭证
  } finally {
    clearToken()
    leaving.value = false
    await router.push('/login')
  }
}
</script>

<template>
  <div class="shell">
    <aside class="sidebar">
      <div class="brand" @click="go('/')">
        <span class="brand-seal">
          <span class="seal-glyph">存</span>
          <span class="seal-dot" aria-hidden="true"></span>
        </span>
        <span class="brand-words">
          <strong class="brand-name">轻量进销存</strong>
          <small class="brand-sub">STOCK LEDGER · 台账</small>
        </span>
      </div>

      <nav class="nav" aria-label="主导航">
        <div class="nav-group">
          <div class="nav-item" :class="{ active: route.path === '/' }" @click="go('/')">
            <span class="nav-dot" aria-hidden="true"></span>工作台
          </div>
        </div>
        <div v-for="group in navGroups" :key="group.label" class="nav-group">
          <p class="nav-label">{{ group.label }}</p>
          <template v-for="key in group.items" :key="key">
            <router-link v-if="ROUTES[key]" :to="ROUTES[key]" class="nav-item"
                         :class="{ active: route.path === ROUTES[key] }">
              <span class="nav-dot" aria-hidden="true"></span>{{ LABELS[key] }}
            </router-link>
            <span v-else class="nav-item disabled" aria-disabled="true">
              <span class="nav-dot" aria-hidden="true"></span>{{ LABELS[key] }}
              <small>待开放</small>
            </span>
          </template>
        </div>
      </nav>

      <div class="sidebar-foot">
        <button class="who" type="button" @click="go('/profile')" aria-label="进入个人中心">
          <span class="who-avatar">
            <img v-if="avatarPath" :src="avatarPath" alt="个人头像" />
            <span v-else>{{ (me?.username ?? '?').slice(0, 1).toUpperCase() }}</span>
          </span>
          <span class="who-text">
            <strong class="who-name">{{ me?.username ?? '—' }}</strong>
            <small class="who-role">{{ me?.role === 'ADMIN' ? '管理员' : '操作员' }} · 个人中心</small>
          </span>
        </button>
        <button class="signout" type="button" :disabled="leaving" @click="signOut">
          {{ leaving ? '退出中' : '退出登录' }}
        </button>
      </div>
    </aside>

    <div class="shell-right">
      <header class="topbar">
        <h1 class="page-title">{{ pageTitle }}</h1>
        <div class="topbar-meta">
          <span class="today">{{ today }}</span>
          <span class="meta-rule" aria-hidden="true"></span>
          <span class="topbar-role">{{ me?.role === 'ADMIN' ? '管理员' : '操作员' }}</span>
        </div>
      </header>
      <main class="shell-content">
        <div class="shell-inner"><slot /></div>
      </main>
    </div>
  </div>
</template>

<style scoped>
.shell { display: flex; min-height: 100vh; background: var(--paper); }

.sidebar {
  width: 236px;
  flex: 0 0 236px;
  background: var(--brand-deep);
  color: #e8f0eb;
  display: flex;
  flex-direction: column;
  position: sticky;
  top: 0;
  height: 100vh;
}

.brand {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 18px 20px;
  cursor: pointer;
  border-bottom: 1px solid rgba(255, 255, 255, .12);
  transition: background-color var(--m-in) var(--ease);
}

.brand:hover { background: rgba(255, 255, 255, .05); }

.brand-seal {
  position: relative;
  width: 38px;
  height: 38px;
  flex: 0 0 38px;
  border: 1px solid rgba(255, 255, 255, .5);
  border-radius: 10px 4px 10px 4px;
  display: grid;
  place-items: center;
  background: rgba(255, 255, 255, .06);
}

.seal-glyph {
  font-family: var(--font-serif);
  font-size: 21px;
  font-weight: 600;
  color: #fff;
  line-height: 1;
}

.seal-dot {
  position: absolute;
  right: -3px;
  top: -3px;
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: #d9a441;
  border: 1px solid var(--brand-deep);
}

.brand-words { display: flex; flex-direction: column; gap: 1px; }

.brand-name {
  font-family: var(--font-serif);
  font-size: 18px;
  font-weight: 600;
  letter-spacing: .08em;
  color: #fff;
  line-height: 1.3;
}

.brand-sub {
  font-family: var(--font-num);
  font-size: 10px;
  letter-spacing: .12em;
  color: rgba(232, 240, 235, .55);
}

.nav { flex: 1; overflow: auto; padding: 20px 12px; }
.nav-group { margin-bottom: 22px; }

.nav-label {
  margin: 0 0 8px 12px;
  font-size: 12px;
  color: rgba(232, 240, 235, .5);
}

.nav-item {
  position: relative;
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 9px 12px;
  margin: 2px 0;
  border-radius: 7px;
  color: rgba(232, 240, 235, .82);
  font-size: 14px;
  cursor: pointer;
  text-decoration: none;
  transition: background-color var(--m-in) var(--ease), color var(--m-in) var(--ease);
}

.nav-item:hover { background: rgba(255, 255, 255, .08); color: #fff; }
.nav-item.active { background: rgba(255, 255, 255, .13); color: #fff; font-weight: 600; }

.nav-item.active::before {
  content: '';
  position: absolute;
  left: 0;
  top: 9px;
  bottom: 9px;
  width: 2px;
  background: #cfe3d6;
  border-radius: 2px;
}

.nav-dot {
  width: 6px;
  height: 6px;
  border: 1px solid currentColor;
  border-radius: 50%;
  opacity: .7;
  flex: 0 0 6px;
}

.nav-item.active .nav-dot { background: #cfe3d6; border-color: #cfe3d6; opacity: 1; }
.nav-item.disabled { cursor: default; color: rgba(232, 240, 235, .38); }
.nav-item.disabled:hover { background: transparent; }
.nav-item small { margin-left: auto; font-size: 11px; opacity: .7; }

.sidebar-foot { padding: 16px 20px 20px; border-top: 1px solid rgba(255, 255, 255, .12); }
.who {
  display: flex;
  align-items: center;
  gap: 10px;
  width: 100%;
  padding: 6px;
  margin-bottom: 10px;
  border: 1px solid transparent;
  border-radius: var(--r-ctrl);
  background: none;
  color: inherit;
  font-family: inherit;
  text-align: left;
  cursor: pointer;
  transition: background-color var(--m-in) var(--ease), border-color var(--m-in) var(--ease);
}
.who:hover { background: rgba(255, 255, 255, .08); border-color: rgba(255, 255, 255, .14); }
.who-avatar {
  width: 34px;
  height: 34px;
  flex: 0 0 34px;
  border-radius: 10px 3px 10px 3px;
  overflow: hidden;
  border: 1px solid rgba(255, 255, 255, .3);
  background: rgba(255, 255, 255, .1);
  display: grid;
  place-items: center;
  font-family: var(--font-serif);
  font-size: 15px;
  color: #fff;
}
.who-avatar img { width: 100%; height: 100%; object-fit: cover; }
.who-text { display: flex; flex-direction: column; min-width: 0; }
.who-name { font-size: 14px; color: #fff; line-height: 1.3; }
.who-role { font-size: 11px; color: rgba(232, 240, 235, .6); }

.signout {
  background: none;
  border: 1px solid rgba(255, 255, 255, .28);
  color: #e8f0eb;
  border-radius: 6px;
  padding: 6px 12px;
  font-size: 13px;
  cursor: pointer;
  font-family: inherit;
}

.signout:hover { background: rgba(255, 255, 255, .1); }

.shell-right { flex: 1; min-width: 0; display: flex; flex-direction: column; }

.topbar {
  height: 64px;
  flex: 0 0 64px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0 32px;
  background: var(--surface);
  border-bottom: 1px solid var(--line);
  position: sticky;
  top: 0;
  z-index: 5;
}

.page-title {
  margin: 0;
  font-family: var(--font-serif);
  font-size: 21px;
  font-weight: 600;
  letter-spacing: .02em;
}

.topbar-meta { display: flex; align-items: center; gap: 14px; font-size: 13px; color: var(--muted); }
.meta-rule { width: 1px; height: 14px; background: var(--line); }
.topbar-role { border: 1px solid var(--line); border-radius: 999px; padding: 2px 10px; }
.shell-content { flex: 1; min-width: 0; }
.shell-inner { max-width: 1200px; margin: 0 auto; }

@media (max-width: 900px) {
  .shell { flex-direction: column; }
  .sidebar { width: 100%; flex: 0 0 auto; height: auto; position: static; }
  .brand { padding: 14px 16px; }
  .nav { display: flex; gap: 16px; overflow-x: auto; padding: 10px 12px; }
  .nav-group { margin: 0; display: flex; gap: 4px; align-items: center; flex: 0 0 auto; }
  .nav-label { display: none; }
  .nav-item { white-space: nowrap; padding: 6px 10px; }
  .nav-item.active::before { display: none; }
  .sidebar-foot { display: flex; align-items: center; justify-content: space-between; padding: 8px 16px; }
  .who { margin: 0; }
  .topbar { padding: 0 16px; }
  .today { display: none; }
}
</style>
