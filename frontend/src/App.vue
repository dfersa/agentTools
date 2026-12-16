<script setup>
import TicketsView from './views/TicketsView.vue';
</script>

<template>
  <el-container class="layout">
    <el-header class="header" height="56px">
      <span class="title">HermesTools 工单台</span>
      <span class="subtitle">Agent 派单平台 · M1 工单 CRUD</span>
    </el-header>
    <el-main class="main">
      <TicketsView />
    </el-main>
  </el-container>
</template>

<style scoped>
.layout {
  min-height: 100vh;
}
.header {
  display: flex;
  align-items: baseline;
  gap: 12px;
  border-bottom: 1px solid var(--el-border-color-light);
  background: var(--el-bg-color);
}
.title {
  font-size: 18px;
  font-weight: 600;
}
.subtitle {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
.main {
  max-width: 1200px;
  width: 100%;
  margin: 0 auto;
}
</style>
