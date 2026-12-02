<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  approveDocument, getDocument, listDocuments,
  type DocumentRecord, type DocumentType,
} from '../api/documents'

const router = useRouter()
const typeFilter = ref<DocumentType | ''>('')
const rows = ref<DocumentRecord[]>([])
const loading = ref(false)
const approvingId = ref<number | null>(null)
const detail = ref<DocumentRecord | null>(null)
const detailVisible = ref(false)

const TYPE_LABELS: Record<string, string> = {
  PURCHASE: '采购入库单',
  SALES: '销售出库单',
}

function showError(error: unknown): void {
  ElMessage.error((error as Error).message)
}

async function load(): Promise<void> {
  loading.value = true
  try {
    rows.value = await listDocuments(typeFilter.value || undefined, 'DRAFT')
  } catch (error) {
    showError(error)
  } finally {
    loading.value = false
  }
}

onMounted(load)

async function showDetail(row: DocumentRecord): Promise<void> {
  try {
    detail.value = await getDocument(row.id)
    detailVisible.value = true
  } catch (error) {
    showError(error)
  }
}

async function approve(row: DocumentRecord): Promise<void> {
  try {
    await ElMessageBox.confirm(
      `确认审核 ${row.docNo}？审核后库存将立即变动、单据变为终态且不可撤销。`,
      '审核确认',
      { type: 'warning', confirmButtonText: '确认审核', cancelButtonText: '取消' },
    )
  } catch {
    return
  }
  approvingId.value = row.id
  try {
    await approveDocument(row.id)
    ElMessage.success(`${row.docNo} 已审核，库存已更新`)
    await load()
  } catch (error) {
    showError(error)
  } finally {
    approvingId.value = null
  }
}
</script>

<template>
  <el-container class="page">
    <el-header class="header">
      <div class="title-area">
        <el-button link @click="router.push('/')">← 返回首页</el-button>
        <span class="title">单据审核</span>
      </div>
    </el-header>
    <el-main>
      <el-alert type="info" :closable="false" show-icon
                title="仅显示待审核的草稿。审核会同时改库存并写流水，是不可撤销的终态操作。"
                style="margin-bottom: 16px" />
      <el-card shadow="never">
        <template #header>
          <div class="card-header">
            <span>待审核单据</span>
            <div class="tools">
              <el-select v-model="typeFilter" clearable placeholder="全部类型" style="width: 160px" @change="load">
                <el-option label="采购入库单" value="PURCHASE" />
                <el-option label="销售出库单" value="SALES" />
              </el-select>
              <el-button @click="load">刷新</el-button>
            </div>
          </div>
        </template>
        <el-table v-loading="loading" :data="rows" border stripe>
          <el-table-column prop="docNo" label="单号" width="180" />
          <el-table-column label="类型" width="130">
            <template #default="scope">{{ TYPE_LABELS[(scope.row as DocumentRecord).type] }}</template>
          </el-table-column>
          <el-table-column prop="totalAmount" label="总额" width="120" />
          <el-table-column prop="createdBy" label="创建人" />
          <el-table-column prop="status" label="状态" width="100" />
          <el-table-column label="操作" width="200">
            <template #default="scope">
              <el-button size="small" @click="showDetail(scope.row as DocumentRecord)">明细</el-button>
              <el-button size="small" type="primary"
                         :loading="approvingId === (scope.row as DocumentRecord).id"
                         @click="approve(scope.row as DocumentRecord)">审核</el-button>
            </template>
          </el-table-column>
        </el-table>
        <el-empty v-if="!loading && rows.length === 0" description="暂无待审核单据" />
      </el-card>

      <el-dialog v-model="detailVisible" title="单据明细" width="640px">
        <template v-if="detail">
          <el-descriptions :column="2" border>
            <el-descriptions-item label="单号">{{ detail.docNo }}</el-descriptions-item>
            <el-descriptions-item label="类型">{{ TYPE_LABELS[detail.type] }}</el-descriptions-item>
            <el-descriptions-item label="总额">¥ {{ Number(detail.totalAmount).toFixed(2) }}</el-descriptions-item>
            <el-descriptions-item label="状态">{{ detail.status }}</el-descriptions-item>
          </el-descriptions>
          <el-table :data="detail.items ?? []" border style="margin-top: 16px">
            <el-table-column prop="productId" label="商品 ID" width="120" />
            <el-table-column prop="quantity" label="数量" width="100" />
            <el-table-column prop="unitPrice" label="单价" width="120" />
            <el-table-column prop="subtotal" label="小计" />
          </el-table>
        </template>
      </el-dialog>
    </el-main>
  </el-container>
</template>

<style scoped>
.page { min-height: 100vh; }
.header { display: flex; align-items: center; background: #fff; border-bottom: 1px solid #ebeef5; }
.title-area { display: flex; align-items: center; gap: 12px; }
.title { font-size: 18px; font-weight: 600; }
.card-header { display: flex; align-items: center; justify-content: space-between; }
.tools { display: flex; gap: 12px; }
</style>
