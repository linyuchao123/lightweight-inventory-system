<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { getDashboard, type DashboardSummary } from '../api/dashboard'

const data = ref<DashboardSummary | null>(null)
const loading = ref(false)

function money(value: number | null | undefined): string {
  return value === null || value === undefined ? '—' : `¥${Number(value).toFixed(2)}`
}

function count(value: number | null | undefined): string {
  return value === null || value === undefined ? '—' : String(value)
}

async function load(): Promise<void> {
  loading.value = true
  try {
    data.value = await getDashboard()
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
        <h2 class="intro-title">今天的进、出、存，一眼看完。</h2>
        <p class="intro-desc hint">
          经营看板按审核时间统计当日已审核的业务，草稿不计入。库存总金额是实时值，
          预警商品数量与库存预警列表共用同一口径。
        </p>
      </section>

      <section v-loading="loading" class="metrics">
        <div class="metric">
          <span class="metric-label">今日入库金额</span>
          <strong class="metric-value num">{{ money(data?.todayInboundAmount) }}</strong>
          <span class="metric-note">当日审核的采购入库单明细金额之和</span>
        </div>
        <div class="metric">
          <span class="metric-label">今日出库金额</span>
          <strong class="metric-value num">{{ money(data?.todayOutboundAmount) }}</strong>
          <span class="metric-note">当日审核的销售出库单明细金额之和</span>
        </div>
        <div class="metric">
          <span class="metric-label">库存总金额</span>
          <strong class="metric-value num">{{ money(data?.stockTotalAmount) }}</strong>
          <span class="metric-note">各商品库存余额 × 参考单价，按全部仓库汇总</span>
        </div>
        <div class="metric">
          <span class="metric-label">预警商品数量</span>
          <strong class="metric-value num">{{ count(data?.alertProductCount) }}</strong>
          <span class="metric-note">库存余额低于安全库存的商品数</span>
        </div>
      </section>

      <section class="section">
        <div class="section-head">
          <h3>统计口径</h3>
          <p>四项数字都可直接与单据、库存余额、库存流水核对。</p>
        </div>
        <dl class="rules">
          <div class="rule">
            <dt>今日入库金额 / 今日出库金额</dt>
            <dd>按审核时间归属当日的已审核采购入库单 / 销售出库单明细金额之和；草稿不计入。</dd>
          </div>
          <div class="rule">
            <dt>库存总金额</dt>
            <dd>各商品当前库存余额与其参考单价乘积之和，实时值。</dd>
          </div>
          <div class="rule">
            <dt>预警商品数量</dt>
            <dd>库存余额低于安全库存的商品数，与库存预警列表完全一致。</dd>
          </div>
        </dl>
      </section>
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

.metrics {
  display: flex;
  border-top: 1px solid var(--line);
  border-bottom: 1px solid var(--line);
  margin-bottom: 36px;
}
.metric {
  flex: 1;
  min-width: 0;
  padding: 22px 24px;
  border-right: 1px solid var(--line);
  display: flex;
  flex-direction: column;
  gap: 5px;
}
.metric:last-child { border-right: none; }
.metric-label { font-size: 13px; color: var(--muted); }
.metric-value { font-size: 30px; line-height: 1.2; font-weight: 500; letter-spacing: -.02em; }
.metric-note { font-size: 12px; color: var(--muted); line-height: 1.5; }
.num { font-family: var(--font-num); font-variant-numeric: tabular-nums; }

.section { margin-bottom: 40px; }
.section-head { display: flex; align-items: baseline; gap: 16px; margin-bottom: 16px; }
.section-head h3 { margin: 0; font-size: 18px; font-weight: 600; }
.section-head p { margin: 0; font-size: 13px; color: var(--muted); }

.rules {
  margin: 0;
  border: 1px solid var(--line);
  border-radius: var(--r-card);
  background: var(--surface);
  overflow: hidden;
}
.rule {
  display: grid;
  grid-template-columns: 220px 1fr;
  gap: 20px;
  padding: 16px 20px;
  border-bottom: 1px solid var(--line-soft);
  font-size: 13px;
}
.rule:last-child { border-bottom: none; }
.rule dt { margin: 0; font-weight: 600; }
.rule dd { margin: 0; color: var(--muted); line-height: 1.7; }

@media (max-width: 900px) {
  .metrics { flex-wrap: wrap; }
  .metric { flex: 0 0 50%; border-bottom: 1px solid var(--line); }
  .rule { grid-template-columns: 1fr; gap: 4px; }
}
@media (max-width: 720px) {
  .metric { flex: 0 0 100%; border-right: none; }
  .section-head { flex-direction: column; gap: 4px; }
}
</style>
