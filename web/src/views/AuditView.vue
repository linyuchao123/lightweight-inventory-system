<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { AUDIT_TYPES, listAudits, type AuditRecord } from '../api/audit'

const rows = ref<AuditRecord[]>([])
const loading = ref(false)
const actionType = ref('')
const dateRange = ref<[string, string] | null>(null)

const TYPE_LABELS: Record<string, string> = Object.fromEntries(
  AUDIT_TYPES.map((item) => [item.value, item.label]),
)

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

function typeLabel(value: string): string {
  return TYPE_LABELS[value] ?? value
}

async function query(): Promise<void> {
  loading.value = true
  try {
    rows.value = await listAudits({
      actionType: actionType.value || undefined,
      startDate: dateRange.value?.[0],
      endDate: dateRange.value?.[1],
    })
  } catch (error) {
    ElMessage.error((error as Error).message)
  } finally {
    loading.value = false
  }
}

function reset(): void {
  actionType.value = ''
  dateRange.value = null
  void query()
}

onMounted(query)
</script>

<template>
  <el-container class="page">
    <el-main>
      <section class="intro enter">
        <h2 class="intro-title">谁在什么时候，动过系统。</h2>
        <p class="intro-desc hint">
          操作留痕记录登录、审核与档案变更等系统操作，含操作人与时间。它与库存流水不同：
          库存流水只记录每一次库存余额变动，可按单号追溯到单据；两者在数据与界面上都不混用。
        </p>
      </section>

      <el-card shadow="never" class="block">
        <template #header>筛选条件</template>
        <el-form :inline="true" label-width="88px" class="filter-form">
          <el-form-item label="操作类型">
            <el-select v-model="actionType" clearable placeholder="全部类型" style="width: 190px">
              <el-option v-for="item in AUDIT_TYPES" :key="item.value"
                         :label="item.label" :value="item.value" />
            </el-select>
          </el-form-item>
          <el-form-item label="操作日期">
            <el-date-picker v-model="dateRange" type="daterange" value-format="YYYY-MM-DD"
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
            <span>操作留痕</span>
            <span class="hint num">共 {{ rows.length }} 条</span>
          </div>
        </template>
        <el-table v-loading="loading" :data="rows" border stripe>
          <el-table-column label="操作时间" width="176">
            <template #default="scope">
              <span class="nowrap">{{ formatTime((scope.row as AuditRecord).createdAt) }}</span>
            </template>
          </el-table-column>
          <el-table-column label="操作类型" width="130">
            <template #default="scope">
              <span class="tag">{{ typeLabel((scope.row as AuditRecord).actionType) }}</span>
            </template>
          </el-table-column>
          <el-table-column label="操作人" width="150" prop="operator" />
          <el-table-column label="操作说明" min-width="240" prop="detail" />
        </el-table>
        <p v-if="!loading && rows.length === 0" class="empty hint">当前条件下没有操作留痕。</p>
      </el-card>

      <section class="distinction">
        <h3>与库存流水的区别</h3>
        <p class="hint">
          操作留痕是审计概念，记录系统操作；库存流水是库存概念，记录库存余额变动。
          两者分别使用独立的数据表、查询接口与页面，字段也不同，不混用术语。
        </p>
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
.intro-desc { margin: 0; font-size: 13px; line-height: 1.8; max-width: 72ch; }

.block { margin-bottom: 20px; }
.card-header { display: flex; align-items: center; justify-content: space-between; }
.nowrap { white-space: nowrap; }
.num { font-family: var(--font-num); font-variant-numeric: tabular-nums; }
.tag {
  display: inline-block;
  border: 1px solid var(--line);
  border-radius: 999px;
  padding: 2px 10px;
  font-size: 12px;
  color: var(--brand);
}
.empty { margin: 16px 0 0; text-align: center; }

.distinction { border-top: 1px solid var(--line); padding-top: 24px; margin-top: 28px; }
.distinction h3 { margin: 0 0 8px; font-size: 17px; font-weight: 600; }
.distinction p { margin: 0; font-size: 13px; line-height: 1.8; max-width: 72ch; }
</style>
