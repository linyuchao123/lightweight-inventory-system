<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import {
  getProfile, updateProfile, uploadAvatar,
  type Profile, type ProfilePayload,
} from '../api/profile'

const router = useRouter()
const profile = ref<Profile | null>(null)
const form = ref<ProfilePayload>({ realName: '', phone: '', email: '', note: '' })
const saving = ref(false)
const uploading = ref(false)
const fileInput = ref<HTMLInputElement | null>(null)

onMounted(async () => {
  try {
    profile.value = await getProfile()
    form.value = {
      realName: profile.value.realName,
      phone: profile.value.phone,
      email: profile.value.email,
      note: profile.value.note,
    }
  } catch (error) {
    ElMessage.error((error as Error).message)
  }
})

async function save(): Promise<void> {
  saving.value = true
  try {
    profile.value = await updateProfile(form.value)
    ElMessage.success('资料已保存')
  } catch (error) {
    ElMessage.error((error as Error).message)
  } finally {
    saving.value = false
  }
}

async function onFilePicked(event: Event): Promise<void> {
  const input = event.target as HTMLInputElement
  const file = input.files?.[0]
  if (!file) return
  uploading.value = true
  try {
    profile.value = await uploadAvatar(file)
    ElMessage.success('头像已更新')
  } catch (error) {
    ElMessage.error((error as Error).message)
  } finally {
    uploading.value = false
    input.value = ''
  }
}

function avatarUrl(): string {
  return profile.value?.avatarPath || ''
}
</script>

<template>
  <div class="profile-page">
    <section class="intro">
      <p class="eyebrow">个人中心</p>
      <h2>把你的名片，<br />留在这本台账里。</h2>
      <p class="intro-note">这里只改你自己的资料。角色由管理员在「用户管理」维护，个人中心不提供修改入口。</p>
    </section>

    <div class="profile-grid">
      <section class="card avatar-card">
        <div class="avatar-frame">
          <img v-if="avatarUrl()" :src="avatarUrl()" alt="个人头像" />
          <span v-else class="avatar-initial">{{ (profile?.realName || profile?.username || '?').slice(0, 1) }}</span>
        </div>
        <p class="avatar-name">{{ profile?.realName || profile?.username || '—' }}</p>
        <p class="avatar-user num">{{ profile?.username || '—' }}</p>
        <span class="role-tag">{{ profile?.role === 'ADMIN' ? '管理员' : '操作员' }}</span>
        <button class="upload-button" type="button" :disabled="uploading"
                @click="fileInput?.click()">
          {{ uploading ? '上传中…' : '更换头像' }}
        </button>
        <input ref="fileInput" type="file" accept="image/png,image/jpeg,image/webp,image/gif" hidden
               @change="onFilePicked" />
        <p class="avatar-hint">支持 PNG / JPEG / WebP / GIF，不超过 5 MB</p>
      </section>

      <section class="card form-card">
        <h3>个人信息</h3>
        <el-form label-width="88px" class="profile-form">
          <el-form-item label="姓名">
            <el-input v-model="form.realName" maxlength="64" placeholder="真实姓名" />
          </el-form-item>
          <el-form-item label="手机">
            <el-input v-model="form.phone" maxlength="32" placeholder="联系电话" />
          </el-form-item>
          <el-form-item label="邮箱">
            <el-input v-model="form.email" maxlength="128" placeholder="电子邮箱" />
          </el-form-item>
          <el-form-item label="备注">
            <el-input v-model="form.note" type="textarea" :rows="3" maxlength="255"
                      placeholder="岗位、职责等补充说明" />
          </el-form-item>
          <div class="form-actions">
            <el-button @click="router.push('/')">返回工作台</el-button>
            <el-button type="primary" :loading="saving" @click="save">保存资料</el-button>
          </div>
        </el-form>
      </section>
    </div>
  </div>
</template>

<style scoped>
.profile-page { padding: 28px 32px 56px; }
.intro { margin-bottom: 30px; }
.eyebrow {
  margin: 0 0 8px;
  font-family: var(--font-num);
  font-size: 11px;
  letter-spacing: .16em;
  color: var(--brand);
}
.intro h2 {
  margin: 0 0 10px;
  font-family: var(--font-serif);
  font-size: 32px;
  font-weight: 600;
  line-height: 1.35;
}
.intro-note { margin: 0; color: var(--muted); font-size: 13px; }

.profile-grid {
  display: grid;
  grid-template-columns: 260px minmax(0, 1fr);
  gap: 20px;
  align-items: start;
}
.card {
  border: 1px solid var(--line);
  border-radius: var(--r-card);
  background: var(--surface);
  padding: 24px;
}
.avatar-card { text-align: center; }
.avatar-frame {
  width: 108px;
  height: 108px;
  margin: 0 auto 16px;
  border-radius: 14px 5px 14px 5px;
  overflow: hidden;
  border: 1px solid var(--line);
  background: var(--brand-tint);
  display: grid;
  place-items: center;
}
.avatar-frame img { width: 100%; height: 100%; object-fit: cover; }
.avatar-initial {
  font-family: var(--font-serif);
  font-size: 44px;
  color: var(--brand);
}
.avatar-name { margin: 0 0 2px; font-size: 17px; font-weight: 600; }
.avatar-user { margin: 0 0 10px; font-size: 12px; color: var(--muted); }
.role-tag {
  display: inline-block;
  padding: 2px 10px;
  border: 1px solid var(--line);
  border-radius: 999px;
  font-size: 12px;
  color: var(--ink-soft);
  margin-bottom: 20px;
}
.upload-button {
  display: block;
  width: 100%;
  padding: 9px 12px;
  border: 1px solid var(--brand);
  border-radius: var(--r-ctrl);
  background: var(--surface);
  color: var(--brand);
  font-family: inherit;
  font-size: 13px;
  cursor: pointer;
}
.upload-button:hover:not(:disabled) { background: var(--brand-tint); }
.upload-button:disabled { opacity: .6; cursor: wait; }
.avatar-hint { margin: 10px 0 0; font-size: 11px; color: var(--muted); line-height: 1.5; }

.form-card h3 { margin: 0 0 22px; font-size: 17px; font-weight: 600; }
.profile-form { max-width: 560px; }
.form-actions {
  display: flex;
  justify-content: flex-end;
  gap: 10px;
  padding-top: 8px;
  border-top: 1px solid var(--line-soft);
}

@media (max-width: 860px) {
  .profile-grid { grid-template-columns: 1fr; }
  .profile-page { padding: 20px 16px 40px; }
}
</style>
