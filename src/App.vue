<template>
  <div id="app" class="bg-light" style="min-height:100vh;">
    <router-view :key="`${$i18n.locale}:${$route.fullPath}`" />
  </div>
</template>

<script>
export default {
  name: 'App'
}
</script>

<style>
/* Import style admin dùng chung */
@import '@/assets/css/admin.css';
</style>
