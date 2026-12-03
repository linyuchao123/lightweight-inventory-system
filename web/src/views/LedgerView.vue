<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { listProducts, listWarehouses, type Product, type Warehouse } from '../api/catalog'
import { listLedgers, type LedgerQuery, type StockLedger } from '../api/stock'
import { getDocument, listDocuments, type DocumentItem, type DocumentRecord } from '../api/documents'

const products = ref<Product[]>([])
const warehouses = ref<Warehouse[]>([])
const rows = ref<StockLedger[]>([])
const loading = ref(false)

const filters = ref<{
  productId: number | null
  warehouseId: number | null
  changeType: 'IN' | 'OUT' | ''
  dateRange: [string, string] | null
  docNo: string
}>({ productId: null, warehouseId: null, changeType: '', dateRange: null, docNo: '' })

function showError(error: unknown): void {
  ElMessage.error((error as Error).message)
}

function formatTime(value: unknown): string {
  if (typeof value === 'number') return new Date(value).toLocaleString('zh-CN')
  if (Array.isArray(value)) {
    const [y, m, d, h, mi, s] = value as number[]
    const pad = (n: number): string => String(n ?? 0).padStart(2, '0')
    return `${y}-${pad(m)}-${pad(d)} ${pad(h)}:${pad(mi)}:${pad(s)}`
  }
  if (typeof value === 'string') return value.replace('T', ' ').slice(0, 19)
  return ''
}

const inboundCount = computed(() => rows.value.filter((r) => r.changeType === 'IN').length)
const outboundCount = computed(() => rows.value.filter((r) => r.changeType === 'OUT').length)

function buildQuery(): LedgerQuery {
  return {
    productId: filters.value.productId ?? undefined,
    warehouseId: filters.value.warehouseId ?? undefined,
    changeType: filters.value.changeType || undefined,
    docNo: filters.value.docNo.trim() || undefined,
    startDate: filters.value.dateRange?.[0] || undefined,
    endDate: filters.value.dateRange?.[1] || undefined,
  }
}

async function query(): Promise<void> {
  loading.value = true
  try {
    rows.value = await listLedgers(buildQuery())
  } catch (error) {
    showError(error)
  } finally {
    loading.value = false
  }
}

async function reset(): Promise<void> {
  filters.value = { productId: null, warehouseId: null, changeType: '', dateRange: null, docNo: '' }
  await query()
}

// 点流水上的单号，精确查出造成这次变动的单据，完成追溯闭环
const traceVisible = ref(false)
const traceLoading = ref(false)
const traceDocument = ref<DocumentRecord | null>(null)
const traceDocNo = ref('')
const traceMissing = ref(false)

function productNameOf(productId: number): string {
  const product = products.value.find((p) => p.id === productId)
  return product ? `${product.code} ${product.name}` : `商品 #${productId}`
}

async function traceToDocument(docNo: string): Promise<void> {
  traceVisible.value = true
  traceLoading.value = true
  traceDocument.value = null
  traceDocNo.value = docNo
  traceMissing.value = false
  try {
    const matched = await listDocuments(undefined, undefined, docNo)
    if (matched.length === 0) {
      traceMissing.value = true
      return
    }
    traceDocument.value = await getDocument(matched[0].id)
  } catch (error) {
    showError(error)
  } finally {
    traceLoading.value = false
  }
}

onMounted(async () => {
  try {
    [products.value, warehouses.value] = await Promise.all([listProducts(), listWarehouses()])
  } catch (error) {
    showError(error)
  }
  await query()
})
</script>

<template>
  <el-container class="page">
    <el-main>
      <section class="intro enter">
        <h2 class="intro-title">每一笔库存变动，都能追到单据。</h2>
        <p class="intro-desc hint">
          库存流水只由审核产生。按商品、仓库、变动类型、日期或单号筛选，
          对照变动前后余额核对来龙去脉。
        </p>
      </section>

      <el-card shadow="never" class="block">
        <template #header>筛选条件</template>
        <el-form :inline="true" label-width="72px" class="filter-form">
          <el-form-item label="商品">
            <el-select v-model="filters.productId" clearable filterable placeholder="全部商品" style="width: 210px">
              <el-option v-for="p in products" :key="p.id" :label="`${p.code} ${p.name}`" :value="p.id" />
            </el-select>
          </el-form-item>
          <el-form-item label="仓库">
            <el-select v-model="filters.warehouseId" clearable filterable placeholder="全部仓库" style="width: 170px">
              <el-option v-for="w in warehouses" :key="w.id" :label="w.name" :value="w.id" />
            </el-select>
          </el-form-item>
          <el-form-item label="变动类型">
            <el-select v-model="filters.changeType" clearable placeholder="全部类型" style="width: 140px">
              <el-option label="入库" value="IN" />
              <el-option label="出库" value="OUT" />
            </el-select>
          </el-form-item>
          <el-form-item label="单据号">
            <el-input v-model="filters.docNo" clearable placeholder="精确单号" style="width: 180px" />
          </el-form-item>
          <el-form-item label="变动日期">
            <el-date-picker v-model="filters.dateRange" type="daterange" value-format="YYYY-MM-DD"
                            start-placeholder="开始日" end-placeholder="结束日" range-separator="至"
                            style="width: 260px" />
          </el-form-item>
          <el-form-item>
            <el-button type="primary" @click="query">查询</el-button>
            <el-button @click="reset">重置</el-button>
          </el-form-item>
        </el-form>
      </el-card>

      <el-card shadow="never" class="block">
        <template #header>
          <div class="card-header">
            <span>库存流水</span>
            <span class="hint num">
              共 {{ rows.length }} 条 · 入库 {{ inboundCount }} · 出库 {{ outboundCount }}
            </span>
          </div>
        </template>
        <el-table v-loading="loading" :data="rows" border stripe>
          <el-table-column label="变动时间" width="176">
            <template #default="scope">
              <span class="nowrap">{{ formatTime((scope.row as StockLedger).createdAt) }}</span>
            </template>
          </el-table-column>
          <el-table-column label="商品" min-width="120">
            <template #default="scope">
              {{ (scope.row as StockLedger).productName || `已清理 #${(scope.row as StockLedger).productId}` }}
            </template>
          </el-table-column>
          <el-table-column label="仓库" min-width="104">
            <template #default="scope">
              {{ (scope.row as StockLedger).warehouseName || `已清理 #${(scope.row as StockLedger).warehouseId}` }}
            </template>
          </el-table-column>
          <el-table-column label="变动类型" width="90">
            <template #default="scope">
              <el-tag v-if="(scope.row as StockLedger).changeType === 'IN'" type="success" effect="plain">入库</el-tag>
              <el-tag v-else type="warning" effect="plain">出库</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="变动数量" width="96" align="right">
            <template #default="scope">
              <span class="num" :class="{ out: (scope.row as StockLedger).changeType === 'OUT' }">
                {{ (scope.row as StockLedger).changeType === 'IN' ? '+' : '−' }}{{ (scope.row as StockLedger).quantity }}
              </span>
            </template>
          </el-table-column>
          <el-table-column label="变动前余额" width="106" align="right">
            <template #default="scope"><span class="num">{{ (scope.row as StockLedger).beforeQty }}</span></template>
          </el-table-column>
          <el-table-column label="变动后余额" width="106" align="right">
            <template #default="scope"><span class="num">{{ (scope.row as StockLedger).afterQty }}</span></template>
          </el-table-column>
          <el-table-column label="关联单号" width="172">
            <template #default="scope">
              <button class="doc-link num" type="button"
                      @click="traceToDocument((scope.row as StockLedger).docNo)">
                {{ (scope.row as StockLedger).docNo }}
              </button>
            </template>
          </el-table-column>
          <el-table-column prop="approvedBy" label="审核人" width="116" />
        </el-table>
        <p v-if="!loading && rows.length === 0" class="empty hint">
          没有符合条件的库存流水。审核一张草稿后，这里会出现对应记录。
        </p>
      </el-card>

      <el-dialog v-model="traceVisible" title="关联单据" width="560px">
        <div v-loading="traceLoading">
          <p v-if="traceMissing && !traceLoading" class="trace-missing hint">
            单号 <span class="num">{{ traceDocNo }}</span> 对应的单据已不存在，无法追溯。
            这条库存流水仍保留变动前后的余额记录。
          </p>
          <template v-if="traceDocument">
            <el-descriptions :column="2" border class="trace-meta">
              <el-descriptions-item label="单号">
                <span class="num">{{ traceDocument.docNo }}</span>
              </el-descriptions-item>
              <el-descriptions-item label="类型">
                {{ traceDocument.type === 'PURCHASE' ? '采购入库单' : '销售出库单' }}
              </el-descriptions-item>
              <el-descriptions-item label="状态">
                {{ traceDocument.status === 'DRAFT' ? '草稿' : '已审核' }}
              </el-descriptions-item>
              <el-descriptions-item label="总额">
                <span class="num">¥ {{ Number(traceDocument.totalAmount).toFixed(2) }}</span>
              </el-descriptions-item>
              <el-descriptions-item label="创建人">{{ traceDocument.createdBy }}</el-descriptions-item>
              <el-descriptions-item label="审核人">{{ traceDocument.approvedBy || '—' }}</el-descriptions-item>
            </el-descriptions>
            <h4 class="trace-subtitle">单据明细</h4>
            <el-table :data="traceDocument.items ?? []" size="small" border>
              <el-table-column label="商品" min-width="160">
                <template #default="scope">{{ productNameOf((scope.row as DocumentItem).productId) }}</template>
              </el-table-column>
              <el-table-column prop="quantity" label="数量" width="80" align="right" />
              <el-table-column label="单价" width="100" align="right">
                <template #default="scope">
                  <span class="num">{{ Number((scope.row as DocumentItem).unitPrice).toFixed(2) }}</span>
                </template>
              </el-table-column>
              <el-table-column label="小计" width="100" align="right">
                <template #default="scope">
                  <span class="num">{{ Number((scope.row as DocumentItem).subtotal).toFixed(2) }}</span>
                </template>
              </el-table-column>
            </el-table>
          </template>
        </div>
      </el-dialog>
    </el-main>
  </el-container>
</template>

<style scoped>
.intro { margin-bottom: 24px; }
.intro-title {
  margin: 0 0 6px;
  font-family: var(--font-serif);
  font-size: 26px;
  font-weight: 600;
  letter-spacing: .02em;
}
.intro-desc { margin: 0; font-size: 13px; line-height: 1.8; }
.filter-form { margin-bottom: -18px; }
.card-header { display: flex; align-items: center; justify-content: space-between; }
.num { font-family: var(--font-num); font-variant-numeric: tabular-nums; }
.nowrap { white-space: nowrap; }
.num.out { color: var(--el-color-danger); }
.empty { margin: 16px 0 0; text-align: center; }

.doc-link {
  background: none;
  border: none;
  padding: 0;
  color: var(--brand);
  cursor: pointer;
  font-size: 13px;
  border-bottom: 1px solid transparent;
}
.doc-link:hover { border-bottom-color: var(--brand); }
.trace-meta { margin-bottom: 20px; }
.trace-subtitle { margin: 0 0 10px; font-size: 14px; font-weight: 600; }
.trace-missing { margin: 0; line-height: 1.9; padding: 8px 0 4px; }
</style>
