<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { listParties, listProducts, listWarehouses, type Party, type Product, type Warehouse } from '../api/catalog'
import {
  createDocument, deleteDocument, getDocument, listDocuments, updateDocument,
  type DocumentLine, type DocumentRecord, type DocumentType,
} from '../api/documents'

const router = useRouter()
const type = ref<DocumentType>('PURCHASE')
const parties = ref<Party[]>([])
const warehouses = ref<Warehouse[]>([])
const products = ref<Product[]>([])
const partyId = ref<number | null>(null)
const warehouseId = ref<number | null>(null)
const lines = ref<DocumentLine[]>([{ productId: null, quantity: 1, unitPrice: 0 }])
const editingId = ref<number | null>(null)
const requestId = ref('')
const records = ref<DocumentRecord[]>([])
const loading = ref(false)
const submitting = ref(false)

const partyLabel = computed(() => (type.value === 'PURCHASE' ? '供应商' : '客户'))
const partyType = computed(() => (type.value === 'PURCHASE' ? 'SUPPLIER' : 'CUSTOMER'))

const subtotalOf = (line: DocumentLine): number =>
  Number(((line.quantity || 0) * (line.unitPrice || 0)).toFixed(2))

const total = computed(() =>
  Number(lines.value.reduce((sum, line) => sum + subtotalOf(line), 0).toFixed(2)))

function showError(error: unknown): void {
  ElMessage.error((error as Error).message)
}

async function loadOptions(): Promise<void> {
  try {
    [parties.value, warehouses.value, products.value] = await Promise.all([
      listParties(partyType.value), listWarehouses(), listProducts(),
    ])
  } catch (error) {
    showError(error)
  }
}

async function loadRecords(): Promise<void> {
  loading.value = true
  try {
    records.value = await listDocuments(type.value)
  } catch (error) {
    showError(error)
  } finally {
    loading.value = false
  }
}

onMounted(async () => {
  await loadOptions()
  await loadRecords()
})

async function changeType(): Promise<void> {
  partyId.value = null
  editingId.value = null
  requestId.value = ''
  lines.value = [{ productId: null, quantity: 1, unitPrice: 0 }]
  await loadOptions()
  await loadRecords()
}

function addLine(): void {
  lines.value.push({ productId: null, quantity: 1, unitPrice: 0 })
}

function removeLine(index: number): void {
  lines.value.splice(index, 1)
  if (lines.value.length === 0) addLine()
}

function resetForm(): void {
  editingId.value = null
  requestId.value = ''
  partyId.value = null
  warehouseId.value = null
  lines.value = [{ productId: null, quantity: 1, unitPrice: 0 }]
}

async function save(): Promise<void> {
  if (partyId.value === null || warehouseId.value === null) {
    ElMessage.warning(`请选择${partyLabel.value}和仓库`)
    return
  }
  if (lines.value.some((line) => line.productId === null || line.quantity <= 0 || line.unitPrice < 0)) {
    ElMessage.warning('请完整填写商品、数量（大于 0）与单价（不小于 0）')
    return
  }
  const payload = {
    type: type.value,
    partyId: partyId.value,
    warehouseId: warehouseId.value,
    items: lines.value.map((line) => ({
      productId: line.productId as number,
      quantity: line.quantity,
      unitPrice: line.unitPrice,
    })),
    requestId: requestId.value || undefined,
  }
  submitting.value = true
  try {
    if (editingId.value === null) {
      await createDocument(payload)
      ElMessage.success('草稿已保存，库存不变')
    } else {
      await updateDocument(editingId.value, payload)
      ElMessage.success('草稿已更新')
    }
    resetForm()
    await loadRecords()
  } catch (error) {
    showError(error)
  } finally {
    submitting.value = false
  }
}

async function edit(row: DocumentRecord): Promise<void> {
  try {
    const detail = await getDocument(row.id)
    editingId.value = row.id
    partyId.value = detail.partyId
    warehouseId.value = detail.warehouseId
    lines.value = (detail.items ?? []).map((item) => ({
      productId: item.productId, quantity: item.quantity, unitPrice: Number(item.unitPrice),
    }))
    if (lines.value.length === 0) addLine()
  } catch (error) {
    showError(error)
  }
}

async function remove(row: DocumentRecord): Promise<void> {
  try {
    await deleteDocument(row.id)
    ElMessage.success('已删除草稿')
    await loadRecords()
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
        <span class="title">单据录入</span>
      </div>
    </el-header>
    <el-main>
      <el-card shadow="never" class="block">
        <template #header>
          <div class="card-header">
            <span>{{ editingId === null ? '新建草稿' : '编辑草稿' }}</span>
            <el-radio-group v-model="type" :disabled="editingId !== null" @change="changeType">
              <el-radio-button value="PURCHASE">采购入库单</el-radio-button>
              <el-radio-button value="SALES">销售出库单</el-radio-button>
            </el-radio-group>
          </div>
        </template>

        <el-form label-width="90px" class="head-form">
          <div class="head-grid">
            <el-form-item :label="partyLabel">
              <el-select v-model="partyId" :placeholder="`选择${partyLabel}`" class="control">
                <el-option v-for="p in parties" :key="p.id" :label="p.name" :value="p.id" />
              </el-select>
            </el-form-item>
            <el-form-item label="仓库">
              <el-select v-model="warehouseId" placeholder="选择仓库" class="control">
                <el-option v-for="w in warehouses" :key="w.id" :label="w.name" :value="w.id" />
              </el-select>
            </el-form-item>
            <el-form-item label="幂等键">
              <el-input v-model="requestId" placeholder="可选，重复提交同一键不会生成两张单" class="control" />
            </el-form-item>
          </div>
          <p class="form-note">草稿只记录内容，不影响库存余额；审核通过后才产生库存流水。</p>
        </el-form>

        <el-table :data="lines" border>
          <el-table-column label="商品" min-width="240">
            <template #default="scope">
              <el-select v-model="(scope.row as DocumentLine).productId" placeholder="选择商品" class="line-control">
                <el-option v-for="p in products" :key="p.id" :label="`${p.code} ${p.name}`" :value="p.id" />
              </el-select>
            </template>
          </el-table-column>
          <el-table-column label="数量" width="180">
            <template #default="scope">
              <el-input-number v-model="(scope.row as DocumentLine).quantity" :min="1" :step="1" class="line-number" />
            </template>
          </el-table-column>
          <el-table-column :label="type === 'PURCHASE' ? '采购单价' : '销售单价'" width="180">
            <template #default="scope">
              <el-input-number v-model="(scope.row as DocumentLine).unitPrice" :min="0" :precision="2" class="line-number" />
            </template>
          </el-table-column>
          <el-table-column label="小计" width="120">
            <template #default="scope">{{ subtotalOf(scope.row as DocumentLine).toFixed(2) }}</template>
          </el-table-column>
          <el-table-column label="操作" width="90">
            <template #default="scope">
              <el-button size="small" type="danger" link @click="removeLine(scope.$index)">移除</el-button>
            </template>
          </el-table-column>
        </el-table>

        <div class="footer-bar">
          <el-button @click="addLine">添加一行</el-button>
          <div class="total">总额：<strong>¥ {{ total.toFixed(2) }}</strong></div>
          <el-button type="primary" :loading="submitting" @click="save">保存草稿</el-button>
          <el-button v-if="editingId !== null" @click="resetForm">取消编辑</el-button>
        </div>
      </el-card>

      <el-card shadow="never" class="block">
        <template #header>单据列表（草稿可编辑 / 删除；已审核为终态，库存仅在审核时变动）</template>
        <el-table v-loading="loading" :data="records" border stripe>
          <el-table-column prop="docNo" label="单号" width="180" />
          <el-table-column label="状态" width="100">
            <template #default="scope">
              <el-tag v-if="(scope.row as DocumentRecord).status === 'DRAFT'" type="warning" effect="plain">草稿</el-tag>
              <el-tag v-else type="success" effect="plain">已审核</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="totalAmount" label="总额" width="120" />
          <el-table-column prop="createdBy" label="创建人" />
          <el-table-column label="操作" width="180">
            <template #default="scope">
              <template v-if="(scope.row as DocumentRecord).status === 'DRAFT'">
                <el-button size="small" @click="edit(scope.row as DocumentRecord)">编辑</el-button>
                <el-button size="small" type="danger" @click="remove(scope.row as DocumentRecord)">删除</el-button>
              </template>
              <span v-else class="muted">已审核</span>
            </template>
          </el-table-column>
        </el-table>
      </el-card>
    </el-main>
  </el-container>
</template>

<style scoped>
.page { min-height: 100vh; }
.header { display: flex; align-items: center; background: #fff; border-bottom: 1px solid #ebeef5; }
.title-area { display: flex; align-items: center; gap: 12px; }
.title { font-size: 18px; font-weight: 600; }
.block { margin-bottom: 16px; }
.card-header { display: flex; align-items: center; justify-content: space-between; }
.head-form { padding: 4px 0 2px; }
.head-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(260px, 1fr));
  column-gap: 28px;
  row-gap: 4px;
}
.head-grid :deep(.el-form-item) { margin-bottom: 18px; }
.control { width: 100%; }
.form-note {
  margin: 0 0 4px 90px;
  color: var(--muted);
  font-size: 12px;
}
.line-control { width: 100%; }
.line-number { width: 100%; max-width: 150px; }
:deep(.el-table .el-table__cell) { padding: 12px 0; }
.footer-bar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 12px;
  margin-top: 22px;
  padding-top: 20px;
  border-top: 1px solid var(--line-soft);
}
.total { margin-left: auto; font-size: 15px; }
.muted { color: var(--muted); }

@media (max-width: 720px) {
  .form-note { margin-left: 0; }
  .total { margin-left: 0; width: 100%; }
}
</style>
