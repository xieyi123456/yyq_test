<script setup>
import { useRouter } from 'vue-router'
import { store, setUser, toast } from './store'
import { setToken } from './api'

const router = useRouter()

function logout() {
  setToken('')
  setUser(null)
  toast('Signed out. See you tomorrow!', 'info')
  router.push('/login')
}
</script>

<template>
  <div>
    <header class="topbar" v-if="store.user">
      <div class="topbar-inner">
        <a href="/" class="logo">🍱 WeBox</a>
        <nav class="nav-links" v-if="store.user.role === 'ADMIN'">
          <a href="/console/dashboard" @click.prevent="router.push('/console/dashboard')">Console</a>
          <a href="/" @click.prevent="router.push('/')">Menu</a>
        </nav>
        <nav class="nav-links" v-else>
          <router-link to="/">Menu</router-link>
          <router-link to="/orders">My Orders</router-link>
          <router-link to="/settings">Settings</router-link>
        </nav>
        <div class="nav-right">
          <router-link v-if="store.user.role !== 'ADMIN'" to="/cart" class="cart-btn">
            🛒 Cart
            <span class="cart-badge" v-if="store.cartCount > 0">{{ store.cartCount }}</span>
          </router-link>
          <span class="avatar" :title="store.user.email">{{ (store.user.displayName || 'U').slice(0, 1).toUpperCase() }}</span>
          <button class="btn secondary small" @click="logout">Sign out</button>
        </div>
      </div>
    </header>

    <router-view />

    <div class="toasts">
      <div v-for="t in store.toasts" :key="t.id" class="toast" :class="t.type">{{ t.message }}</div>
    </div>
  </div>
</template>
