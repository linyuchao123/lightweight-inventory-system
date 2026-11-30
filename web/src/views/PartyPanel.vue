<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import {
  createParty, deleteParty, listParties, updateParty,
  type Party, type PartyPayload, type PartyType,
} from '../api/catalog'

const props = defineProps<{
  type: PartyType
  label: string
  isAdmin: boolean
}>()

const rows = ref<Party[]>([])
const keyword = ref('')
const loading = ref(false)
const dialogVisible = ref(false)
const editingId = ref<number | null>(null)
const submitting = ref(false)
const form = ref<PartyPayload>({ name: '', contact: '', phone: '' })

function showError(error: unknown): void {
  ElMessage.error((error as Error).message)
}

async function load(): Promise<void> {
  loading.value = true
  try {
    rows.value = await listParties(props.type, keyword.value)
  } catch (error) {
    showError(error)
  } finally {
    loading.value = false
  }
}

onMounted(load)

function openCreate(): void {
  editingId.value = null
  form.value = { name: '', contact: '', phone: '' }
  dialogVisible.value = true
}

function openEdit(row: Party): void {
  editingId.value = row.id
  form.value = { name: row.name, contact: row.contact, phone: row.phone }
  dialogVisible.value = true
}

async function submit(): Promise<void> {
  if (!form.value.name) {
    ElMessage.warning(`请填写${props.label}名称`)
    return
  }
  submitting.value = true
  try {
    if (editingId.value === null) {
      await createParty({ type: props.type, ...form.value })
    } else {
      await updateParty(editingId.value, form.value)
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

async function remove(row: Party): Promise<void> {
  try {
    await deleteParty(row.id)
    ElMessage.success('已删除')
    await load()
  } catch (error) {
    showError(error)
  }
}
</script>

<template>
  <div>
    <div class="toolbar">
      <el-input v-model="keyword" placeholder="按名称查询" clearable style="width: 220px"
                @keyup.enter="load" />
      <el-button @click="load">查询</el-button>
      <el-button v-if="isAdmin" type="primary" @click="openCreate">新增{{ label }}</el-button>
    </div>
    <el-table v-loading="loading" :data="rows" border stripe>
      <el-table-column prop="name" label="名称" />
      <el-table-column prop="contact" label="联系人" width="160" />
      <el-table-column prop="phone" label="电话" width="160" />
      <el-table-column v-if="isAdmin" label="操作" width="160">
        <template #default="scope">
          <el-button size="small" @click="openEdit(scope.row as Party)">编辑</el-button>
          <el-button size="small" type="danger" @click="remove(scope.row as Party)">删除</el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-dialog v-model="dialogVisible" :title="editingId === null ? `新增${label}` : `编辑${label}`"
               width="440px">
      <el-form label-width="80px">
        <el-form-item label="名称"><el-input v-model="form.name" /></el-form-item>
        <el-form-item label="联系人"><el-input v-model="form.contact" /></el-form-item>
        <el-form-item label="电话"><el-input v-model="form.phone" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submit">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.toolbar {
  display: flex;
  gap: 10px;
  margin-bottom: 16px;
}
</style>
