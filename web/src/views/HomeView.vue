<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { clearToken, fetchMe, logout, type CurrentUser } from '../api/http'

const router = useRouter()
const me = ref<CurrentUser | null>(null)
const leaving = ref(false)

const MENU_LABELS: Record<string, string> = {
  dashboard: '经营看板',
  catalog: '档案维护',
  catalogView: '档案查看',
  approval: '单据审核',
  users: '用户管理',
  audit: '操作留痕',
  stock: '库存查询',
  ledger: '库存流水',
  orders: '单据录入',
  alerts: '库存预警',
}

const ROLE_LABELS: Record<string, string> = {
  ADMIN: '管理员',
  OPERATOR: '操作员',
}

const MENU_ROUTES: Record<string, string> = {
  users: '/users',
  catalog: '/catalog',
  catalogView: '/catalog',
  orders: '/orders',
  approval: '/approval',
  stock: '/stock',
}

// 操作员没有「档案维护」（增/改/删）入口，但按 2.3 权限矩阵对档案只读可用，
// 因此补一个指向同一 /catalog 只读页的「档案查看」入口；页面内按角色隐藏维护按钮。
const displayMenus = computed<string[]>(() => {
  if (!me.value) return []
  return me.value.role === 'OPERATOR'
    ? [...me.value.menus, 'catalogView']
    : me.value.menus
})

onMounted(async () => {
  try {
    me.value = await fetchMe()
  } catch {
    clearToken()
    await router.push('/login')
  }
})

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

function roleLabel(): string {
  return me.value ? ROLE_LABELS[me.value.role] ?? me.value.role : ''
}
</script>

<template>
  <el-container class="home">
    <el-header class="header">
      <span class="title">轻量进销存系统</span>
      <div class="user-area">
        <span v-if="me">{{ me.username }}（{{ roleLabel() }}）</span>
        <el-button size="small" :loading="leaving" @click="signOut">退出登录</el-button>
      </div>
    </el-header>
    <el-main>
      <el-card shadow="never">
        <template #header>当前可用功能入口</template>
        <p class="hint">按角色显示；已实现的功能入口可点击进入，其余页面由后续工单实现。</p>
        <el-space v-if="me" wrap>
          <template v-for="item in displayMenus" :key="item">
            <router-link v-if="MENU_ROUTES[item]" :to="MENU_ROUTES[item]" class="menu-link">
              <el-tag type="success" effect="plain">{{ MENU_LABELS[item] ?? item }} →</el-tag>
            </router-link>
            <el-tag v-else type="info" effect="plain">{{ MENU_LABELS[item] ?? item }}</el-tag>
          </template>
        </el-space>
        <el-skeleton v-else :rows="2" animated />
      </el-card>
    </el-main>
  </el-container>
</template>

<style scoped>
.home {
  min-height: 100vh;
}
.header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  background: #fff;
  border-bottom: 1px solid #ebeef5;
}
.title {
  font-size: 18px;
  font-weight: 600;
}
.user-area {
  display: flex;
  align-items: center;
  gap: 12px;
  font-size: 14px;
  color: #606266;
}
.hint {
  color: #909399;
  font-size: 13px;
  margin: 0 0 16px;
}
.menu-link {
  text-decoration: none;
}
</style>
