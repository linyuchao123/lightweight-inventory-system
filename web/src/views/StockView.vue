<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { listProducts, listWarehouses, type Product, type Warehouse } from '../api/catalog'
import { listBalances, listLedgers, type StockBalance, type StockLedger } from '../api/stock'

const router = useRouter()
const products = ref<Product[]>([])
const warehouses = ref<Warehouse[]>([])
const productId = ref<number | null>(null)
const warehouseId = ref<number | null>(null)
const balances = ref<StockBalance[]>([])
const ledgers = ref<StockLedger[]>([])
const selectedProductId = ref<number | null>(null)
const loading = ref(false)
const ledgerLoading = ref(false)

const totalQuantity = computed(() =>
  balances.value.reduce((sum, row) => sum + Number(row.quantity), 0))

const ledgerAccumulated = computed(() => ledgers.value.reduce(
  (sum, row) => sum + (row.changeType === 'IN' ? Number(row.quantity) : -Number(row.quantity)), 0))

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

async function loadOptions(): Promise<void> {
  try {
    [products.value, warehouses.value] = await Promise.all([listProducts(), listWarehouses()])
  } catch (error) {
    showError(error)
  }
}

async function loadLedgers(): Promise<void> {
  ledgerLoading.value = true
  try {
    ledgers.value = await listLedgers({ productId: selectedProductId.value ?? undefined })
  } catch (error) {
    showError(error)
  } finally {
    ledgerLoading.value = false
  }
}

async function query(): Promise<void> {
  loading.value = true
  try {
    balances.value = await listBalances(productId.value ?? undefined, warehouseId.value ?? undefined)
    selectedProductId.value = productId.value
    await loadLedgers()
  } catch (error) {
    showError(error)
  } finally {
    loading.value = false
  }
}

async function reset(): Promise<void> {
  productId.value = null
  warehouseId.value = null
  selectedProductId.value = null
  await query()
}

onMounted(async () => {
  await loadOptions()
  await query()
})
</script>

<template>
  <el-container class="page">
    <el-header class="header">
      <div class="title-area">
        <el-button link @click="router.push('/')">← 返回首页</el-button>
        <span class="title">库存查询</span>
      </div>
    </el-header>
    <el-main>
      <el-card shadow="never" class="block">
        <template #header>按商品 / 仓库查询当前库存余额</template>
        <el-form :inline="true" label-width="70px">
          <el-form-item label="商品">
            <el-select v-model="productId" clearable filterable placeholder="全部商品" style="width: 240px">
              <el-option v-for="p in products" :key="p.id" :label="`${p.code} ${p.name}`" :value="p.id" />
            </el-select>
          </el-form-item>
          <el-form-item label="仓库">
            <el-select v-model="warehouseId" clearable placeholder="全部仓库" style="width: 200px">
              <el-option v-for="w in warehouses" :key="w.id" :label="w.name" :value="w.id" />
            </el-select>
          </el-form-item>
          <el-form-item>
            <el-button type="primary" :loading="loading" @click="query">查询</el-button>
            <el-button @click="reset">重置</el-button>
          </el-form-item>
        </el-form>

        <el-alert type="info" :closable="false" show-icon
                  :title="`当前筛选共 ${balances.length} 条余额记录，合计数量 ${totalQuantity}`"
                  style="margin-bottom: 16px" />
        <el-table v-loading="loading" :data="balances" border stripe>
          <el-table-column prop="productName" label="商品名称" min-width="180" />
          <el-table-column prop="warehouseName" label="所在仓库" min-width="160" />
          <el-table-column prop="quantity" label="当前数量" width="140" />
        </el-table>
        <el-empty v-if="!loading && balances.length === 0" description="暂无库存余额记录" />
      </el-card>

      <el-card shadow="never" class="block">
        <template #header>
          <div class="card-header">
            <span>库存流水{{ selectedProductId ? '（当前商品）' : '（全部商品）' }}</span>
            <span class="muted">入库 − 出库累计：{{ ledgerAccumulated }}</span>
          </div>
        </template>
        <p class="hint">每次审核产生一条流水，记录变动前后余额、关联单号与审核人；选定商品后累计值应与该商品余额一致。</p>
        <el-table v-loading="ledgerLoading" :data="ledgers" border stripe max-height="360">
          <el-table-column label="类型" width="100">
            <template #default="scope">
              <el-tag v-if="(scope.row as StockLedger).changeType === 'IN'" type="success" effect="plain">入库</el-tag>
              <el-tag v-else type="warning" effect="plain">出库</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="quantity" label="数量" width="100" />
          <el-table-column prop="beforeQty" label="变动前" width="100" />
          <el-table-column prop="afterQty" label="变动后" width="100" />
          <el-table-column prop="docNo" label="关联单号" width="180" />
          <el-table-column prop="approvedBy" label="审核人" min-width="120" />
          <el-table-column label="时间" min-width="180">
            <template #default="scope">{{ formatTime((scope.row as StockLedger).createdAt) }}</template>
          </el-table-column>
        </el-table>
        <el-empty v-if="!ledgerLoading && ledgers.length === 0" description="暂无库存流水" />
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
.hint { color: #909399; font-size: 13px; margin: 0 0 16px; }
.muted { color: #606266; font-size: 13px; }
</style>
