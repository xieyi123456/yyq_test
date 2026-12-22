<script setup>
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { api, setToken, ApiError } from '../api'
import { setUser, toast } from '../store'

const router = useRouter()
const email = ref('')
const password = ref('')
const error = ref('')
const busy = ref(false)

async function submit() {
  error.value = ''
  if (!email.value.trim() || !password.value) { error.value = 'Please enter your email and password'; return }
  busy.value = true
  try {
    const res = await api.post('/api/auth/login', { email: email.value.trim(), password: password.value })
    setToken(res.token)
    setUser(res.user)
    toast(`Welcome back, ${res.user.displayName}!`, 'success')
    router.push(res.user.role === 'ADMIN' ? '/console/dashboard' : '/')
  } catch (e) {
    error.value = e instanceof ApiError ? e.message : 'Sign in failed. Please try again.'
  } finally { busy.value = false }
}
</script>

<template>
  <div class="page" style="display:flex;justify-content:center;padding-top:8vh">
    <div class="card" style="width:min(94vw,420px);padding:28px">
      <div class="logo" style="justify-content:center;font-size:26px;margin-bottom:4px">🍱 WeBox</div>
      <p class="hint" style="text-align:center;margin:0 0 18px">Corporate meal ordering platform</p>
      <form @submit.prevent="submit">
        <label class="label">Email</label>
        <input class="input" v-model="email" type="email" maxlength="200" placeholder="you@company.com" autocomplete="email" />
        <label class="label">Password</label>
        <input class="input" v-model="password" type="password" maxlength="100" placeholder="Your password" autocomplete="current-password" />
        <p class="error-text" v-if="error">{{ error }}</p>
        <button class="btn" style="width:100%;margin-top:16px" :disabled="busy">{{ busy ? 'Signing in…' : 'Sign In' }}</button>
      </form>
      <p class="hint" style="text-align:center;margin-top:14px">
        New here? <router-link to="/register" style="color:var(--brand);font-weight:700">Create an account</router-link>
      </p>
      <hr style="border:none;border-top:1px solid var(--line);margin:16px 0 10px" />
      <p class="hint" style="text-align:center">
        Demo: employee <b>emma@webox.com</b> / Password1 · admin <b>admin@webox.com</b> / Admin123
      </p>
    </div>
  </div>
</template>
