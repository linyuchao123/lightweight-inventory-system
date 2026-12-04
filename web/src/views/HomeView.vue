<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { fetchMe, type CurrentUser } from '../api/http'
import { listDocuments } from '../api/documents'
import { listBalances, listLedgers, type StockLedger } from '../api/stock'
import { getDashboard, type DashboardSummary } from '../api/dashboard'
import FlowConfluence from '../components/FlowConfluence.vue'

const router = useRouter()
const me = ref<CurrentUser | null>(null)
const drafts = ref<number | null>(null)
const balanceRows = ref<number | null>(null)
const ledgerCount = ref<number | null>(null)
const recent = ref<StockLedger[]>([])
const dashboard = ref<DashboardSummary | null>(null)
const loading = ref(true)
const purchaseDrafts = ref(0)
const purchaseApproved = ref(0)
const salesDrafts = ref(0)
const salesApproved = ref(0)
const inLedgers = ref(0)
const outLedgers = ref(0)

const SHORTCUTS = [
  { key: 'orders', label: '单据录入', mark: '录', desc: '新建采购或销售草稿', path: '/orders' },
  { key: 'approval', label: '单据审核', mark: '审', desc: '审核草稿，库存即时生效', path: '/approval' },
  { key: 'stock', label: '库存查询', mark: '存', desc: '按商品或仓库查当前余额', path: '/stock' },
  { key: 'catalog', label: '档案维护', mark: '档', desc: '商品、往来单位与仓库', path: '/catalog' },
  { key: 'catalogView', label: '档案查看', mark: '档', desc: '只读查看商品、往来单位与仓库', path: '/catalog' },
  { key: 'users', label: '用户管理', mark: '户', desc: '新增与停用账号', path: '/users' },
  { key: 'dashboard', label: '经营看板', mark: '看', desc: '今日进出、库存与预警总览', path: '/dashboard' },
  { key: 'audit', label: '操作留痕', mark: '痕', desc: '查询登录、审核与档案变更记录', path: '/audit' },
]

const visibleShortcuts = computed(() => {
  if (!me.value) return []
  const keys = new Set<string>(me.value.menus)
  if (me.value.role === 'OPERATOR') keys.add('catalogView')
  return SHORTCUTS.filter((item) => keys.has(item.key))
})

const greeting = computed(() => {
  const hour = new Date().getHours()
  if (hour < 6) return '夜深了'
  if (hour < 12) return '早上好'
  if (hour < 18) return '下午好'
  return '晚上好'
})

function format(value: number | null | undefined): string {
  return value === null || value === undefined ? '—' : String(value)
}

function money(value: number | null | undefined): string {
  return value === null || value === undefined ? '—' : `¥${Number(value).toFixed(2)}`
}

onMounted(async () => {
  try {
    const user = await fetchMe()
    me.value = user
    const [draftList, approvedList, balances, ledgers] = await Promise.all([
      listDocuments(undefined, 'DRAFT'),
      listDocuments(undefined, 'APPROVED'),
      listBalances(),
      listLedgers(),
    ])
    drafts.value = draftList.length
    balanceRows.value = balances.length
    ledgerCount.value = ledgers.length
    recent.value = ledgers.slice(-5).reverse()
    // 汇流的四个来源与两个终点都取自业务记录，不引入估算值。
    purchaseDrafts.value = draftList.filter((doc) => doc.type === 'PURCHASE').length
    salesDrafts.value = draftList.filter((doc) => doc.type === 'SALES').length
    purchaseApproved.value = approvedList.filter((doc) => doc.type === 'PURCHASE').length
    salesApproved.value = approvedList.filter((doc) => doc.type === 'SALES').length
    inLedgers.value = ledgers.filter((row) => row.changeType === 'IN').length
    outLedgers.value = ledgers.filter((row) => row.changeType === 'OUT').length
    // 经营看板仅管理员可用；操作员不请求该接口，也不展示这四项数字。
    if (user.role === 'ADMIN') {
      dashboard.value = await getDashboard()
    }
  } catch (error) {
    ElMessage.error((error as Error).message)
  } finally {
    loading.value = false
  }
})
</script>

<template>
  <div class="workbench">
    <section class="hero enter">
      <p class="hello">{{ greeting }}，{{ me?.username ?? '' }}</p>
      <h2 class="hero-title">今天的账，从这里开始。</h2>
    </section>

    <section v-loading="loading" class="metrics">
      <div class="metric">
        <span class="metric-label">草稿</span>
        <strong class="metric-value num">{{ format(drafts) }}</strong>
        <span class="metric-note">草稿不改库存余额，需审核</span>
      </div>
      <div class="metric">
        <span class="metric-label">库存余额记录</span>
        <strong class="metric-value num">{{ format(balanceRows) }}</strong>
        <span class="metric-note">按商品与仓库维度</span>
      </div>
      <div class="metric">
        <span class="metric-label">库存流水</span>
        <strong class="metric-value num">{{ format(ledgerCount) }}</strong>
        <span class="metric-note">每次审核产生一条</span>
      </div>
    </section>

    <FlowConfluence
      :sources="[
        { label: '采购入库单草稿', value: purchaseDrafts, note: '进货单据', detail: '审核后库存余额增加', direction: 'IN', approved: false },
        { label: '采购入库单已审核', value: purchaseApproved, note: '审核通过', detail: '生成入库流水，余额增加', direction: 'IN', approved: true },
        { label: '销售出库单草稿', value: salesDrafts, note: '卖货单据', detail: '审核时校验库存余额', direction: 'OUT', approved: false },
        { label: '销售出库单已审核', value: salesApproved, note: '审核通过', detail: '生成出库流水，余额减少', direction: 'OUT', approved: true },
      ]"
      :targets="[
        { label: '入库流水', value: inLedgers, note: '余额增加的库存流水', direction: 'IN' },
        { label: '出库流水', value: outLedgers, note: '余额减少的库存流水', direction: 'OUT' },
      ]"
    />

    <section v-if="me?.role === 'ADMIN'" class="board">
      <div class="board-head">
        <h3>经营看板</h3>
        <button class="board-link" type="button" @click="router.push('/dashboard')">
          查看完整看板 →
        </button>
      </div>
      <div class="board-metrics">
        <div class="board-metric">
          <span class="board-label">今日入库金额</span>
          <strong class="board-value num">{{ money(dashboard?.todayInboundAmount) }}</strong>
        </div>
        <div class="board-metric">
          <span class="board-label">今日出库金额</span>
          <strong class="board-value num">{{ money(dashboard?.todayOutboundAmount) }}</strong>
        </div>
        <div class="board-metric">
          <span class="board-label">库存总金额</span>
          <strong class="board-value num">{{ money(dashboard?.stockTotalAmount) }}</strong>
        </div>
        <div class="board-metric">
          <span class="board-label">预警商品数量</span>
          <strong class="board-value num">{{ format(dashboard?.alertProductCount) }}</strong>
        </div>
      </div>
      <p class="board-note hint">
        按审核时间统计当日已审核单据，草稿不计入；库存总金额为实时值。
      </p>
    </section>

    <section class="section">
      <div class="section-head">
        <h3>快捷作业</h3>
        <p>已开放的功能入口，按当前角色显示。</p>
      </div>
      <div class="shortcuts">
        <button v-for="item in visibleShortcuts" :key="item.key" class="shortcut" type="button"
                @click="router.push(item.path)">
          <span class="shortcut-mark">{{ item.mark }}</span>
          <span class="shortcut-label">{{ item.label }}</span>
          <span class="shortcut-desc">{{ item.desc }}</span>
        </button>
      </div>
    </section>

    <section class="section">
      <div class="section-head">
        <h3>最近库存变动</h3>
        <p>来自库存流水的真实记录，最多显示最近 5 条。</p>
      </div>
      <div class="ledger-list">
        <div v-for="row in recent" :key="row.id" class="ledger-row">
          <span class="ledger-kind" :class="{ out: row.changeType === 'OUT' }" aria-hidden="true"></span>
          <span class="ledger-type">{{ row.changeType === 'IN' ? '入库' : '出库' }}</span>
          <span class="ledger-doc num">{{ row.docNo }}</span>
          <span class="ledger-qty num">{{ row.changeType === 'IN' ? '+' : '−' }}{{ row.quantity }}</span>
          <span class="ledger-after num">余额 {{ row.afterQty }}</span>
          <span class="ledger-by">{{ row.approvedBy }}</span>
        </div>
        <p v-if="!loading && recent.length === 0" class="empty">
          还没有库存流水。录入单据并由管理员审核后，这里会出现记录。
        </p>
      </div>
    </section>
  </div>
</template>

<style scoped>
.workbench { padding: 28px 32px 56px; }

.hero { margin-bottom: 36px; }
.hello { margin: 0 0 6px; font-size: 14px; color: var(--muted); }

.hero-title {
  margin: 0 0 8px;
  font-family: var(--font-serif);
  font-size: 34px;
  font-weight: 600;
  letter-spacing: .02em;
  line-height: 1.35;
}

.metrics {
  display: flex;
  border-top: 1px solid var(--line);
  border-bottom: 1px solid var(--line);
  margin-bottom: 40px;
}

.metric {
  flex: 1;
  padding: 22px 24px;
  border-right: 1px solid var(--line);
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.metric:last-child { border-right: none; }
.metric-label { font-size: 13px; color: var(--muted); }
.metric-value { font-size: 34px; line-height: 1.2; font-weight: 500; letter-spacing: -.02em; }
.metric-note { font-size: 12px; color: var(--muted); }
.num { font-family: var(--font-num); font-variant-numeric: tabular-nums; }

.board {
  border: 1px solid var(--line);
  border-radius: var(--r-card);
  background: var(--surface);
  padding: 20px 24px 22px;
  margin-bottom: 40px;
}
.board-head { display: flex; align-items: baseline; justify-content: space-between; margin-bottom: 18px; }
.board-head h3 { margin: 0; font-size: 18px; font-weight: 600; }
.board-link {
  background: none;
  border: none;
  padding: 0;
  color: var(--brand);
  font-family: inherit;
  font-size: 13px;
  cursor: pointer;
}
.board-link:hover { text-decoration: underline; }
.board-metrics {
  display: flex;
  border-top: 1px solid var(--line);
  border-bottom: 1px solid var(--line);
}
.board-metric {
  flex: 1;
  min-width: 0;
  padding: 16px 18px;
  border-right: 1px solid var(--line);
  display: flex;
  flex-direction: column;
  gap: 4px;
}
.board-metric:last-child { border-right: none; }
.board-label { font-size: 12px; color: var(--muted); }
.board-value { font-size: 24px; line-height: 1.2; font-weight: 500; letter-spacing: -.02em; }
.board-note { margin: 14px 0 0; font-size: 12px; }

.section { margin-bottom: 40px; }
.section-head { display: flex; align-items: baseline; gap: 16px; margin-bottom: 16px; }
.section-head h3 { margin: 0; font-size: 18px; font-weight: 600; }
.section-head p { margin: 0; font-size: 13px; color: var(--muted); }

.shortcuts { display: grid; grid-template-columns: repeat(auto-fill, minmax(210px, 1fr)); gap: 16px; }

.shortcut {
  text-align: left;
  background: var(--surface);
  border: 1px solid var(--line);
  border-radius: var(--r-card);
  padding: 20px;
  cursor: pointer;
  font-family: inherit;
  color: var(--ink);
  display: flex;
  flex-direction: column;
  gap: 6px;
  transition: transform var(--m-in) var(--ease),
    border-color var(--m-in) var(--ease),
    box-shadow var(--m-in) var(--ease);
}

.shortcut:hover {
  transform: translateY(-2px);
  border-color: var(--brand);
  box-shadow: 0 8px 24px rgba(22, 36, 31, .08);
}

.shortcut:active { transform: translateY(0) scale(.99); }

.shortcut-mark {
  width: 32px;
  height: 32px;
  border: 1px solid var(--brand);
  color: var(--brand);
  border-radius: 6px;
  display: grid;
  place-items: center;
  font-family: var(--font-serif);
  font-size: 17px;
  margin-bottom: 6px;
}

.shortcut-label { font-size: 15px; font-weight: 600; }
.shortcut-desc { font-size: 12px; color: var(--muted); line-height: 1.5; }

.ledger-list {
  border: 1px solid var(--line);
  border-radius: var(--r-card);
  background: var(--surface);
  overflow: hidden;
}

.ledger-row {
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 12px 20px;
  border-bottom: 1px solid var(--line-soft);
  font-size: 13px;
}

.ledger-row:last-child { border-bottom: none; }
.ledger-kind { width: 8px; height: 8px; border-radius: 50%; background: var(--brand); flex: 0 0 8px; }
.ledger-kind.out { background: transparent; border: 1.5px solid var(--brand); }
.ledger-type { width: 36px; flex: 0 0 36px; }
.ledger-doc { flex: 1; color: var(--muted); }
.ledger-qty { width: 60px; text-align: right; }
.ledger-after { width: 90px; text-align: right; color: var(--muted); }
.ledger-by { width: 100px; text-align: right; color: var(--muted); }
.empty { padding: 24px; margin: 0; color: var(--muted); font-size: 13px; }

@media (max-width: 900px) {
  .board-metrics { flex-wrap: wrap; }
  .board-metric { flex: 0 0 50%; border-bottom: 1px solid var(--line); }
}
@media (max-width: 720px) {
  .metrics { flex-direction: column; }
  .metric { border-right: none; border-bottom: 1px solid var(--line); }
  .metric:last-child { border-bottom: none; }
  .board-metric { flex: 0 0 100%; border-right: none; border-bottom: 1px solid var(--line); }
  .board-metric:last-child { border-bottom: none; }
  .hero-title { font-size: 26px; }
  .section-head { flex-direction: column; gap: 4px; }
  .ledger-after, .ledger-by { display: none; }
}
</style>
