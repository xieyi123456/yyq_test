<script setup>
</script>

<template>
  <div class="console-wrap">
    <nav class="card console-nav">
      <router-link to="/console/dashboard">📊 Dashboard</router-link>
      <router-link to="/console/dishes">🍽 Dishes</router-link>
      <router-link to="/console/dailymenu">📅 Daily Menu</router-link>
    </nav>
    <div class="console-main">
      <router-view />
    </div>
  </div>
</template>
