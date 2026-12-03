<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { listProducts, listWarehouses, type Product, type Warehouse } from '../api/catalog'
import { listLedgers, type LedgerQuery, type StockLedger } from '../api/stock'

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
          <el-table-column label="变动时间" width="180">
            <template #default="scope">{{ formatTime((scope.row as StockLedger).createdAt) }}</template>
          </el-table-column>
          <el-table-column prop="productName" label="商品" min-width="130" />
          <el-table-column prop="warehouseName" label="仓库" min-width="110" />
          <el-table-column label="变动类型" width="100">
            <template #default="scope">
              <el-tag v-if="(scope.row as StockLedger).changeType === 'IN'" type="success" effect="plain">入库</el-tag>
              <el-tag v-else type="warning" effect="plain">出库</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="变动数量" width="110" align="right">
            <template #default="scope">
              <span class="num" :class="{ out: (scope.row as StockLedger).changeType === 'OUT' }">
                {{ (scope.row as StockLedger).changeType === 'IN' ? '+' : '−' }}{{ (scope.row as StockLedger).quantity }}
              </span>
            </template>
          </el-table-column>
          <el-table-column label="变动前余额" width="120" align="right">
            <template #default="scope"><span class="num">{{ (scope.row as StockLedger).beforeQty }}</span></template>
          </el-table-column>
          <el-table-column label="变动后余额" width="120" align="right">
            <template #default="scope"><span class="num">{{ (scope.row as StockLedger).afterQty }}</span></template>
          </el-table-column>
          <el-table-column prop="docNo" label="关联单号" width="180">
            <template #default="scope"><span class="num">{{ (scope.row as StockLedger).docNo }}</span></template>
          </el-table-column>
          <el-table-column prop="approvedBy" label="审核人" width="120" />
        </el-table>
        <p v-if="!loading && rows.length === 0" class="empty hint">
          没有符合条件的库存流水。审核一张草稿后，这里会出现对应记录。
        </p>
      </el-card>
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
.num.out { color: var(--el-color-danger); }
.empty { margin: 16px 0 0; text-align: center; }
</style>
