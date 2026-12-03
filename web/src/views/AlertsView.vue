<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { listAlerts, type StockAlert } from '../api/stock'

const rows = ref<StockAlert[]>([])
const loading = ref(false)

const largestGap = computed(() => rows.value.reduce((max, row) => {
  const gap = row.safetyStock - row.quantity
  return Math.max(max, gap)
}, 0))

async function load(): Promise<void> {
  loading.value = true
  try {
    rows.value = await listAlerts()
  } catch (error) {
    ElMessage.error((error as Error).message)
  } finally {
    loading.value = false
  }
}

onMounted(load)
</script>

<template>
  <el-container class="page">
    <el-main>
      <section class="intro enter">
        <h2 class="intro-title">该补货了。</h2>
        <p class="intro-desc hint">
          库存余额低于安全库存的商品会出现在这里。草稿不改库存，只有审核生效后
          余额回升到安全库存及以上，商品才自动移出。
        </p>
      </section>

      <section v-loading="loading" class="summary">
        <div class="summary-item">
          <span class="summary-label">预警商品</span>
          <strong class="summary-value num">{{ rows.length }}</strong>
        </div>
        <div class="summary-item">
          <span class="summary-label">最大缺口</span>
          <strong class="summary-value num">{{ largestGap }}</strong>
          <span class="summary-note">安全库存与当前余额之差</span>
        </div>
      </section>

      <el-card shadow="never" class="block">
        <template #header>
          <div class="card-header">
            <span>库存预警</span>
            <span class="hint">按全部仓库汇总当前余额</span>
          </div>
        </template>
        <el-table :data="rows" border stripe>
          <el-table-column prop="productCode" label="编码" width="150">
            <template #default="scope"><span class="num">{{ (scope.row as StockAlert).productCode }}</span></template>
          </el-table-column>
          <el-table-column prop="productName" label="商品" min-width="160" />
          <el-table-column label="当前数量" width="130" align="right">
            <template #default="scope">
              <span class="num low">{{ (scope.row as StockAlert).quantity }}</span>
            </template>
          </el-table-column>
          <el-table-column label="安全库存" width="130" align="right">
            <template #default="scope">
              <span class="num">{{ (scope.row as StockAlert).safetyStock }}</span>
            </template>
          </el-table-column>
          <el-table-column label="缺口" width="120" align="right">
            <template #default="scope">
              <span class="num">
                {{ (scope.row as StockAlert).safetyStock - (scope.row as StockAlert).quantity }}
              </span>
            </template>
          </el-table-column>
        </el-table>
        <p v-if="!loading && rows.length === 0" class="empty hint">
          当前没有低于安全库存的商品，库存充足。
        </p>
      </el-card>
    </el-main>
  </el-container>
</template>

<style scoped>
.intro { margin-bottom: 28px; }
.intro-title {
  margin: 0 0 6px;
  font-family: var(--font-serif);
  font-size: 26px;
  font-weight: 600;
  letter-spacing: .02em;
}
.intro-desc { margin: 0; font-size: 13px; line-height: 1.8; max-width: 68ch; }

.summary {
  display: flex;
  border-top: 1px solid var(--line);
  border-bottom: 1px solid var(--line);
  margin-bottom: 32px;
}
.summary-item {
  flex: 1;
  padding: 20px 24px;
  border-right: 1px solid var(--line);
  display: flex;
  flex-direction: column;
  gap: 4px;
}
.summary-item:last-child { border-right: none; }
.summary-label { font-size: 13px; color: var(--muted); }
.summary-value { font-size: 32px; line-height: 1.2; font-weight: 500; letter-spacing: -.02em; }
.summary-note { font-size: 12px; color: var(--muted); }

.card-header { display: flex; align-items: center; justify-content: space-between; }
.num { font-family: var(--font-num); font-variant-numeric: tabular-nums; }
.num.low { color: var(--el-color-danger); }
.empty { margin: 16px 0 0; text-align: center; }

@media (max-width: 720px) {
  .summary { flex-direction: column; }
  .summary-item { border-right: none; border-bottom: 1px solid var(--line); }
  .summary-item:last-child { border-bottom: none; }
}
</style>
