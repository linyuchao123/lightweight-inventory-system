<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import {
  createWarehouse, listWarehouses,
  type Warehouse, type WarehousePayload,
} from '../api/catalog'

const props = defineProps<{ isAdmin: boolean }>()

const rows = ref<Warehouse[]>([])
const keyword = ref('')
const loading = ref(false)
const dialogVisible = ref(false)
const submitting = ref(false)
const form = ref<WarehousePayload>({ code: '', name: '', location: '' })

function showError(error: unknown): void {
  ElMessage.error((error as Error).message)
}

async function load(): Promise<void> {
  loading.value = true
  try {
    rows.value = await listWarehouses(keyword.value)
  } catch (error) {
    showError(error)
  } finally {
    loading.value = false
  }
}

onMounted(load)

function openCreate(): void {
  form.value = { code: '', name: '', location: '' }
  dialogVisible.value = true
}

async function submit(): Promise<void> {
  if (!form.value.code || !form.value.name) {
    ElMessage.warning('请填写仓库编码和名称')
    return
  }
  submitting.value = true
  try {
    await createWarehouse(form.value)
    ElMessage.success('已保存')
    dialogVisible.value = false
    await load()
  } catch (error) {
    showError(error)
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <div>
    <el-alert type="info" :closable="false" show-icon
              title="本项目默认只设一个主仓库，不提供仓间调拨；新增仓库仅用于录单时选择存放位置。"
              style="margin-bottom: 16px" />
    <div class="toolbar">
      <el-input v-model="keyword" placeholder="按名称查询" clearable style="width: 220px"
                @keyup.enter="load" />
      <el-button @click="load">查询</el-button>
      <el-button v-if="isAdmin" type="primary" @click="openCreate">新增仓库</el-button>
    </div>
    <el-table v-loading="loading" :data="rows" border stripe>
      <el-table-column prop="code" label="编码" width="140" />
      <el-table-column prop="name" label="名称" />
      <el-table-column prop="location" label="位置" width="180" />
      <el-table-column label="默认" width="110">
        <template #default="scope">
          <el-tag v-if="(scope.row as Warehouse).isDefault === 1" type="success" size="small">主仓库</el-tag>
          <span v-else class="muted">—</span>
        </template>
      </el-table-column>
    </el-table>

    <el-dialog v-model="dialogVisible" title="新增仓库" width="440px">
      <el-form label-width="80px">
        <el-form-item label="编码"><el-input v-model="form.code" /></el-form-item>
        <el-form-item label="名称"><el-input v-model="form.name" /></el-form-item>
        <el-form-item label="位置"><el-input v-model="form.location" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submit">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.toolbar {
  display: flex;
  gap: 10px;
  margin-bottom: 16px;
}
.muted {
  color: #909399;
}
</style>
