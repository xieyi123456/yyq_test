<script setup>
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { api, setToken, ApiError } from '../api'
import { setUser, toast } from '../store'

const router = useRouter()
const email = ref('')
const displayName = ref('')
const password = ref('')
const confirm = ref('')
const error = ref('')
const busy = ref(false)

// Mirrors the server rules: valid email, >=8 chars with letters AND numbers (PRD 3.1)
const EMAIL_RE = /^[\w.%+-]+@[\w.-]+\.[A-Za-z]{2,}$/
const PWD_RE = /^(?=.*[A-Za-z])(?=.*\d).{8,100}$/

async function submit() {
  error.value = ''
  if (!EMAIL_RE.test(email.value.trim())) { error.value = 'Please enter a valid email address'; return }
  if (!PWD_RE.test(password.value)) { error.value = 'Password must be at least 8 characters and contain both letters and numbers'; return }
  if (password.value !== confirm.value) { error.value = 'Passwords do not match'; return }
  busy.value = true
  try {
    const res = await api.post('/api/auth/register', {
      email: email.value.trim(), password: password.value, displayName: displayName.value.trim() || undefined
    })
    setToken(res.token)
    setUser(res.user)
    toast('Account created. Welcome to WeBox!', 'success')
    router.push('/')
  } catch (e) {
    error.value = e instanceof ApiError ? e.message : 'Registration failed. Please try again.'
  } finally { busy.value = false }
}
</script>

<template>
  <div class="page" style="display:flex;justify-content:center;padding-top:8vh">
    <div class="card" style="width:min(94vw,420px);padding:28px">
      <div class="logo" style="justify-content:center;font-size:26px;margin-bottom:4px">🍱 WeBox</div>
      <p class="hint" style="text-align:center;margin:0 0 18px">Create your employee account</p>
      <form @submit.prevent="submit">
        <label class="label">Email</label>
        <input class="input" v-model="email" type="email" maxlength="200" placeholder="you@company.com" autocomplete="email" />
        <label class="label">Display name <span class="hint">(optional)</span></label>
        <input class="input" v-model="displayName" maxlength="50" placeholder="How should we call you?" />
        <label class="label">Password</label>
        <input class="input" v-model="password" type="password" maxlength="100" placeholder="At least 8 characters, letters and numbers" autocomplete="new-password" />
        <label class="label">Confirm password</label>
        <input class="input" v-model="confirm" type="password" maxlength="100" placeholder="Repeat your password" autocomplete="new-password" />
        <p class="hint">Use your work email. Password: 8+ characters with letters and numbers.</p>
        <p class="error-text" v-if="error">{{ error }}</p>
        <button class="btn" style="width:100%;margin-top:16px" :disabled="busy">{{ busy ? 'Creating…' : 'Create Account' }}</button>
      </form>
      <p class="hint" style="text-align:center;margin-top:14px">
        Already registered? <router-link to="/login" style="color:var(--brand);font-weight:700">Sign in</router-link>
      </p>
    </div>
  </div>
</template>
