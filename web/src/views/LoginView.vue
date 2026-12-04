<script setup lang="ts">
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { login, setToken } from '../api/http'

const router = useRouter()
const username = ref('')
const password = ref('')
const loading = ref(false)

async function submit(): Promise<void> {
  if (!username.value || !password.value) {
    ElMessage.warning('请输入用户名和密码')
    return
  }
  loading.value = true
  try {
    const result = await login(username.value, password.value)
    setToken(result.token)
    await router.push('/')
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '登录失败')
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <div class="login">
    <section class="brand-panel">
      <div class="brand-top">
        <span class="mark"><span class="mark-glyph">存</span><span class="mark-dot" aria-hidden="true"></span></span>
        <span class="brand-words">
          <strong class="wordmark">轻量进销存</strong>
          <small class="wordmark-sub">STOCK LEDGER · 台账</small>
        </span>
      </div>

      <div class="brand-copy enter">
        <p class="lede">把每一笔货，<br />记清楚。</p>
        <p class="desc">采购、销售、审核、库存，一条台账走到底。<br />草稿不改库存，审核才让数字生效。</p>
      </div>

      <div class="ledger-art" aria-hidden="true">
        <div class="art-rule"><span>单据</span></div>
        <div class="art-rule"><span>审核</span></div>
        <div class="art-rule"><span>库存</span></div>
        <div class="art-seal"></div>
      </div>

      <p class="brand-foot">软件工程专业综合实习 · 课堂实训项目</p>
    </section>

    <section class="form-panel">
      <div class="form-wrap">
        <h1 class="form-title">进入工作台</h1>
        <p class="form-desc">使用预置账号登录，按角色进入对应功能。</p>

        <form @submit.prevent="submit">
          <div class="field">
            <label for="username">用户名</label>
            <el-input id="username" v-model="username" autocomplete="username"
                      placeholder="请输入用户名" size="large" />
          </div>
          <div class="field">
            <label for="password">密码</label>
            <el-input id="password" v-model="password" type="password" show-password
                      autocomplete="current-password" placeholder="请输入密码" size="large" />
          </div>
          <el-button type="primary" native-type="submit" :loading="loading" class="submit" size="large">
            进入工作台
          </el-button>
        </form>

        <p class="accounts">
          预置账号：<span class="num">admin</span>（管理员）、<span class="num">operator</span>（操作员）
        </p>
      </div>
    </section>
  </div>
</template>

<style scoped>
.login { display: flex; min-height: 100vh; background: var(--surface); }

.brand-panel {
  flex: 0 0 52%;
  background: var(--brand-deep);
  color: #e8f0eb;
  padding: 40px 56px 32px;
  display: flex;
  flex-direction: column;
  position: relative;
  overflow: hidden;
}

.brand-top { display: flex; align-items: center; gap: 12px; }

.mark {
  position: relative;
  width: 38px;
  height: 38px;
  flex: 0 0 38px;
  border: 1px solid rgba(255, 255, 255, .5);
  border-radius: 10px 4px 10px 4px;
  background: rgba(255, 255, 255, .06);
  display: grid;
  place-items: center;
}
.mark-glyph {
  font-family: var(--font-serif);
  font-size: 21px;
  font-weight: 600;
  color: #fff;
  line-height: 1;
}
.mark-dot {
  position: absolute;
  right: -3px;
  top: -3px;
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: #d9a441;
  border: 1px solid var(--brand-deep);
}
.brand-words { display: flex; flex-direction: column; gap: 1px; }
.wordmark {
  font-family: var(--font-serif);
  font-size: 18px;
  font-weight: 600;
  letter-spacing: .08em;
  color: #fff;
  line-height: 1.3;
}
.wordmark-sub {
  font-family: var(--font-num);
  font-size: 10px;
  letter-spacing: .12em;
  color: rgba(232, 240, 235, .55);
}

.brand-copy { margin-top: auto; }

.lede {
  margin: 0 0 20px;
  font-family: var(--font-serif);
  font-size: clamp(38px, 4vw, 58px);
  font-weight: 600;
  line-height: 1.28;
  letter-spacing: .02em;
  color: #fff;
}

.desc {
  margin: 0;
  font-size: 15px;
  line-height: 1.9;
  color: rgba(232, 240, 235, .72);
  max-width: 34ch;
}

.ledger-art { margin: 48px 0 40px; position: relative; max-width: 420px; }

.art-rule {
  display: flex;
  align-items: center;
  justify-content: space-between;
  border-top: 1px solid rgba(232, 240, 235, .28);
  padding: 14px 2px;
  font-size: 13px;
  color: rgba(232, 240, 235, .62);
}

.art-rule:last-of-type { border-bottom: 1px solid rgba(232, 240, 235, .28); }

.art-rule::after {
  content: '';
  display: block;
  width: 42%;
  height: 1px;
  background: rgba(232, 240, 235, .18);
}

.art-seal {
  position: absolute;
  right: 6px;
  bottom: -18px;
  width: 46px;
  height: 46px;
  border: 1px solid rgba(232, 240, 235, .55);
  border-radius: 4px;
  transform: rotate(-8deg);
}

.brand-foot {
  margin: auto 0 0;
  font-size: 12px;
  color: rgba(232, 240, 235, .45);
}

.form-panel {
  flex: 1;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 40px 32px;
  background: var(--surface);
}

.form-wrap { width: 100%; max-width: 360px; }

.form-title {
  margin: 0 0 8px;
  font-family: var(--font-serif);
  font-size: 30px;
  font-weight: 600;
  letter-spacing: .02em;
}

.form-desc { margin: 0 0 36px; font-size: 14px; color: var(--muted); }

.field { margin-bottom: 20px; }

.field label {
  display: block;
  margin-bottom: 8px;
  font-size: 13px;
  font-weight: 500;
  color: var(--ink-soft);
}

.form-wrap :deep(.el-input__wrapper) { min-height: 46px; }

.submit {
  width: 100%;
  height: 46px;
  margin-top: 8px;
  font-size: 15px;
}

.accounts {
  margin: 28px 0 0;
  padding-top: 20px;
  border-top: 1px solid var(--line-soft);
  font-size: 12px;
  color: var(--muted);
  line-height: 1.8;
}

@media (max-width: 900px) {
  .login { flex-direction: column; }
  .brand-panel { flex: 0 0 auto; padding: 20px 24px 26px; }
  .brand-copy { margin-top: 28px; }
  .lede { font-size: 32px; }
  .ledger-art, .brand-foot { display: none; }
  .form-panel { padding: 36px 24px 48px; }
}
</style>
