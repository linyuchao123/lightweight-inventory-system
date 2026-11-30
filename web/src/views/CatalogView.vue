<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { fetchMe } from '../api/http'
import {
  createProduct, deleteProduct, listProducts, updateProduct,
  type Product, type ProductPayload,
} from '../api/catalog'
import PartyPanel from './PartyPanel.vue'
import WarehousePanel from './WarehousePanel.vue'

const router = useRouter()
const products = ref<Product[]>([])
const keyword = ref('')
const loading = ref(false)
const isAdmin = ref(false)
const dialogVisible = ref(false)
const editingId = ref<number | null>(null)
const submitting = ref(false)
const form = ref<ProductPayload>({
  code: '', name: '', spec: '', unit: '', referencePrice: 0, safetyStock: 0,
})

function showError(error: unknown): void {
  ElMessage.error((error as Error).message)
}

async function load(): Promise<void> {
  loading.value = true
  try {
    products.value = await listProducts(keyword.value)
  } catch (error) {
    showError(error)
  } finally {
    loading.value = false
  }
}

onMounted(async () => {
  try {
    const me = await fetchMe()
    isAdmin.value = me.role === 'ADMIN'
  } catch {
    await router.push('/login')
    return
  }
  await load()
})

function openCreate(): void {
  editingId.value = null
  form.value = { code: '', name: '', spec: '', unit: '', referencePrice: 0, safetyStock: 0 }
  dialogVisible.value = true
}

function openEdit(row: Product): void {
  editingId.value = row.id
  form.value = {
    code: row.code, name: row.name, spec: row.spec, unit: row.unit,
    referencePrice: row.referencePrice, safetyStock: row.safetyStock,
  }
  dialogVisible.value = true
}

async function submit(): Promise<void> {
  if (!form.value.name || (editingId.value === null && !form.value.code)) {
    ElMessage.warning('请填写商品编码和名称')
    return
  }
  submitting.value = true
  try {
    if (editingId.value === null) {
      await createProduct(form.value)
    } else {
      await updateProduct(editingId.value, form.value)
    }
    ElMessage.success('已保存')
    dialogVisible.value = false
    await load()
  } catch (error) {
    showError(error)
  } finally {
    submitting.value = false
  }
}

async function remove(row: Product): Promise<void> {
  try {
    await deleteProduct(row.id)
    ElMessage.success('已删除')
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
        <span class="title">档案维护</span>
      </div>
    </el-header>
    <el-main>
      <el-card shadow="never">
        <el-tabs>
          <el-tab-pane label="商品">
            <div class="toolbar">
              <el-input v-model="keyword" placeholder="按名称查询" clearable style="width: 220px"
                        @keyup.enter="load" />
              <el-button @click="load">查询</el-button>
              <el-button v-if="isAdmin" type="primary" @click="openCreate">新增商品</el-button>
            </div>
            <el-table v-loading="loading" :data="products" border stripe>
              <el-table-column prop="code" label="编码" width="130" />
              <el-table-column prop="name" label="名称" />
              <el-table-column prop="spec" label="规格" width="130" />
              <el-table-column prop="unit" label="单位" width="90" />
              <el-table-column prop="referencePrice" label="参考单价" width="110" />
              <el-table-column prop="safetyStock" label="安全库存" width="110" />
              <el-table-column v-if="isAdmin" label="操作" width="160">
                <template #default="scope">
                  <el-button size="small" @click="openEdit(scope.row as Product)">编辑</el-button>
                  <el-button size="small" type="danger" @click="remove(scope.row as Product)">删除</el-button>
                </template>
              </el-table-column>
            </el-table>
          </el-tab-pane>
          <el-tab-pane label="供应商">
            <PartyPanel type="SUPPLIER" label="供应商" :is-admin="isAdmin" />
          </el-tab-pane>
          <el-tab-pane label="客户">
            <PartyPanel type="CUSTOMER" label="客户" :is-admin="isAdmin" />
          </el-tab-pane>
          <el-tab-pane label="仓库">
            <WarehousePanel :is-admin="isAdmin" />
          </el-tab-pane>
        </el-tabs>
      </el-card>
    </el-main>

    <el-dialog v-model="dialogVisible" :title="editingId === null ? '新增商品' : '编辑商品'" width="460px">
      <el-form label-width="90px">
        <el-form-item v-if="editingId === null" label="编码"><el-input v-model="form.code" /></el-form-item>
        <el-form-item label="名称"><el-input v-model="form.name" /></el-form-item>
        <el-form-item label="规格"><el-input v-model="form.spec" /></el-form-item>
        <el-form-item label="单位"><el-input v-model="form.unit" /></el-form-item>
        <el-form-item label="参考单价">
          <el-input-number v-model="form.referencePrice" :min="0" :precision="2" />
        </el-form-item>
        <el-form-item label="安全库存">
          <el-input-number v-model="form.safetyStock" :min="0" />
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
.toolbar {
  display: flex;
  gap: 10px;
  margin-bottom: 16px;
}
</style>
