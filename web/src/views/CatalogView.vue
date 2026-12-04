<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { fetchMe } from '../api/http'
import { recognizeProductImage } from '../api/ocr'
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
const recognizing = ref(false)
const recognizedText = ref('')
const fileInput = ref<HTMLInputElement | null>(null)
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

async function onImagePicked(event: Event): Promise<void> {
  const input = event.target as HTMLInputElement
  const file = input.files?.[0]
  if (!file) return
  recognizing.value = true
  try {
    const result = await recognizeProductImage(file)
    recognizedText.value = result.raw
    if (result.name) form.value.name = result.name
    if (result.spec) form.value.spec = result.spec
    if (result.unit) form.value.unit = result.unit
    if (result.referencePrice > 0) form.value.referencePrice = result.referencePrice
    ElMessage.success('识别完成，请核对并补全字段')
  } catch (error) {
    showError(error)
  } finally {
    recognizing.value = false
    input.value = ''
  }
}

function nextProductCode(products: Product[]): string {
  let max = 0
  for (const product of products) {
    const match = /^SP(\d+)$/.exec(product.code)
    if (match) max = Math.max(max, Number(match[1]))
  }
  return `SP${String(max + 1).padStart(4, '0')}`
}

async function openCreate(): Promise<void> {
  editingId.value = null
  recognizedText.value = ''
  let all: Product[] = []
  try {
    all = await listProducts()
  } catch (error) {
    showError(error)
  }
  form.value = {
    code: nextProductCode(all), name: '', spec: '', unit: '', referencePrice: 0, safetyStock: 0,
  }
  dialogVisible.value = true
}

function openEdit(row: Product): void {
  editingId.value = row.id
  recognizedText.value = ''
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

    <el-dialog v-model="dialogVisible" :title="editingId === null ? '新增商品' : '编辑商品'" width="520px">
      <div class="ocr-bar">
        <div>
          <span class="ocr-title">拍照识别</span>
          <span class="ocr-hint">本地识别，图片不上传；识别结果请核对</span>
        </div>
        <button class="ocr-button" type="button" :disabled="recognizing" @click="fileInput?.click()">
          {{ recognizing ? '识别中…' : '选择图片' }}
        </button>
        <input ref="fileInput" type="file" accept="image/*" capture="environment" hidden
               @change="onImagePicked" />
      </div>
      <p v-if="recognizedText" class="ocr-raw">识别文本：{{ recognizedText.slice(0, 160) }}</p>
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

.ocr-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  padding: 12px 14px;
  margin-bottom: 18px;
  border: 1px dashed var(--line);
  border-radius: var(--r-ctrl);
  background: #f8faf7;
}
.ocr-title { display: block; font-size: 13px; font-weight: 600; color: var(--ink); }
.ocr-hint { display: block; font-size: 12px; color: var(--muted); }
.ocr-button {
  flex: 0 0 auto;
  padding: 7px 14px;
  border: 1px solid var(--brand);
  border-radius: var(--r-ctrl);
  background: var(--surface);
  color: var(--brand);
  font-family: inherit;
  font-size: 13px;
  cursor: pointer;
}
.ocr-button:hover:not(:disabled) { background: var(--brand-tint); }
.ocr-button:disabled { opacity: .6; cursor: wait; }
.ocr-raw {
  margin: -6px 0 16px;
  padding: 8px 10px;
  border-radius: var(--r-ctrl);
  background: var(--brand-tint);
  color: var(--ink-soft);
  font-size: 12px;
  line-height: 1.6;
  word-break: break-all;
}
</style>
