<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { createUser, disableUser, listUsers, type UserAccount } from '../api/users'

const router = useRouter()
const accounts = ref<UserAccount[]>([])
const loading = ref(false)
const dialogVisible = ref(false)
const submitting = ref(false)
const form = ref({ username: '', password: '', role: 'OPERATOR' })

function showError(error: unknown): void {
  ElMessage.error((error as Error).message)
}

function isEnabled(account: UserAccount): boolean {
  return account.enabled === 1
}

async function load(): Promise<void> {
  loading.value = true
  try {
    accounts.value = await listUsers()
  } catch (error) {
    showError(error)
    await router.push('/')
  } finally {
    loading.value = false
  }
}

onMounted(load)

async function submit(): Promise<void> {
  if (!form.value.username || !form.value.password) {
    ElMessage.warning('请填写用户名和密码')
    return
  }
  submitting.value = true
  try {
    await createUser({ ...form.value })
    ElMessage.success('账号已创建')
    dialogVisible.value = false
    form.value = { username: '', password: '', role: 'OPERATOR' }
    await load()
  } catch (error) {
    showError(error)
  } finally {
    submitting.value = false
  }
}

async function disable(account: UserAccount): Promise<void> {
  try {
    await disableUser(account.id)
    ElMessage.success('账号已停用')
    await load()
  } catch (error) {
    showError(error)
  }
}
</script>

<template>
  <el-container class="page">
    <el-header class="header">
      <div class="title-area">
        <el-button link @click="router.push('/')">← 返回首页</el-button>
        <span class="title">用户管理</span>
      </div>
    </el-header>
    <el-main>
      <el-card shadow="never">
        <template #header>
          <div class="card-header">
            <span>账号列表</span>
            <el-button type="primary" size="small" @click="dialogVisible = true">新增账号</el-button>
          </div>
        </template>
        <el-table v-loading="loading" :data="accounts" border stripe>
          <el-table-column prop="username" label="用户名" />
          <el-table-column label="角色" width="120">
            <template #default="scope">
              {{ (scope.row as UserAccount).role === 'ADMIN' ? '管理员' : '操作员' }}
            </template>
          </el-table-column>
          <el-table-column label="状态" width="120">
            <template #default="scope">
              <el-tag :type="isEnabled(scope.row as UserAccount) ? 'success' : 'info'" effect="plain">
                {{ isEnabled(scope.row as UserAccount) ? '启用' : '已停用' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="140">
            <template #default="scope">
              <el-button v-if="isEnabled(scope.row as UserAccount)" size="small" type="danger"
                         @click="disable(scope.row as UserAccount)">停用</el-button>
              <span v-else class="muted">—</span>
            </template>
          </el-table-column>
        </el-table>
      </el-card>
    </el-main>

    <el-dialog v-model="dialogVisible" title="新增账号" width="420px">
      <el-form label-width="80px">
        <el-form-item label="用户名"><el-input v-model="form.username" /></el-form-item>
        <el-form-item label="密码"><el-input v-model="form.password" type="password" show-password /></el-form-item>
        <el-form-item label="角色">
          <el-select v-model="form.role" style="width: 100%">
            <el-option label="操作员" value="OPERATOR" />
            <el-option label="管理员" value="ADMIN" />
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submit">保存</el-button>
      </template>
    </el-dialog>
  </el-container>
</template>

<style scoped>
.page {
  min-height: 100vh;
}
.header {
  display: flex;
  align-items: center;
  background: #fff;
  border-bottom: 1px solid #ebeef5;
}
.title-area {
  display: flex;
  align-items: center;
  gap: 12px;
}
.title {
  font-size: 18px;
  font-weight: 600;
}
.card-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
}
.muted {
  color: #909399;
}
</style>
