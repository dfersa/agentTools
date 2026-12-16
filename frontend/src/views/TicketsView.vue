<script setup>
import { onMounted, reactive, ref } from 'vue';
import { ElMessage, ElMessageBox } from 'element-plus';
import { createTicket, deleteTicket, listTickets, updateTicket } from '../api/ticket';
import { BOT_WHITELIST, STATUS_FILTER_OPTIONS, STATUS_LABEL, STATUS_TAG_TYPE } from '../constants';

const loading = ref(false);
const tickets = ref([]);
const statusFilter = ref('');

/** ISO-8601 UTC 时间串 → 本地可读时间。 */
function formatTime(iso) {
  if (!iso) return '-';
  return new Date(iso).toLocaleString('zh-CN', { hour12: false });
}

/** 拉取工单列表(按当前状态过滤)。 */
async function load() {
  loading.value = true;
  try {
    tickets.value = await listTickets(statusFilter.value);
  } catch {
    // 错误提示已由 http 拦截器统一弹出
  } finally {
    loading.value = false;
  }
}

// ---------- 新建 / 编辑对话框 ----------
const dialogVisible = ref(false);
const editingId = ref(null); // null=新建
const submitting = ref(false);
const formRef = ref(null);
const form = reactive({ bot: '', title: '', content: '' });

const rules = {
  bot: [{ required: true, message: '请选择目标 bot', trigger: 'change' }],
  title: [
    { required: true, message: '请输入标题', trigger: 'blur' },
    { max: 100, message: '标题不超过 100 字', trigger: 'blur' },
  ],
  content: [
    { required: true, message: '请输入工单正文(自包含任务书)', trigger: 'blur' },
    { max: 20000, message: '正文不超过 20000 字', trigger: 'blur' },
  ],
};

function openCreate() {
  editingId.value = null;
  form.bot = '';
  form.title = '';
  form.content = '';
  dialogVisible.value = true;
}

function openEdit(row) {
  editingId.value = row.id;
  form.bot = row.bot;
  form.title = row.title;
  form.content = row.content;
  dialogVisible.value = true;
}

async function submitForm() {
  await formRef.value.validate();
  submitting.value = true;
  try {
    if (editingId.value) {
      await updateTicket(editingId.value, { ...form });
      ElMessage.success('工单已更新');
    } else {
      await createTicket({ ...form });
      ElMessage.success('工单已创建');
    }
    dialogVisible.value = false;
    await load();
  } catch {
    // 校验失败或接口错误,提示已统一处理
  } finally {
    submitting.value = false;
  }
}

// ---------- 删除 ----------
async function remove(row) {
  try {
    await ElMessageBox.confirm(`确定删除工单「${row.title}」吗?`, '删除确认', {
      type: 'warning',
      confirmButtonText: '删除',
      cancelButtonText: '取消',
    });
  } catch {
    return; // 用户取消
  }
  await deleteTicket(row.id);
  ElMessage.success('已删除');
  await load();
}

onMounted(load);
</script>

<template>
  <div>
    <div class="toolbar">
      <el-select v-model="statusFilter" placeholder="状态过滤" style="width: 140px" @change="load">
        <el-option v-for="opt in STATUS_FILTER_OPTIONS" :key="opt.value" :value="opt.value" :label="opt.label" />
      </el-select>
      <el-button :icon="undefined" @click="load">刷新</el-button>
      <div class="spacer" />
      <el-button type="primary" @click="openCreate">新建工单</el-button>
    </div>

    <el-table v-loading="loading" :data="tickets" row-key="id" border stripe>
      <el-table-column type="expand">
        <template #default="{ row }">
          <pre class="content-pre">{{ row.content }}</pre>
        </template>
      </el-table-column>
      <el-table-column prop="title" label="标题" min-width="220" show-overflow-tooltip />
      <el-table-column label="目标 bot" width="110">
        <template #default="{ row }">
          <el-tag effect="plain">{{ row.bot }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="100">
        <template #default="{ row }">
          <el-tag :type="STATUS_TAG_TYPE[row.status] || 'info'">
            {{ STATUS_LABEL[row.status] || row.status }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="创建时间" width="180">
        <template #default="{ row }">{{ formatTime(row.createdAt) }}</template>
      </el-table-column>
      <el-table-column label="更新时间" width="180">
        <template #default="{ row }">{{ formatTime(row.updatedAt) }}</template>
      </el-table-column>
      <el-table-column label="操作" width="150" fixed="right">
        <template #default="{ row }">
          <el-button size="small" :disabled="row.status === 'running'" @click="openEdit(row)">编辑</el-button>
          <el-button size="small" type="danger" :disabled="row.status === 'running'" @click="remove(row)">删除</el-button>
        </template>
      </el-table-column>
      <template #empty>
        <el-empty description="暂无工单,点击右上角新建" :image-size="80" />
      </template>
    </el-table>

    <el-dialog
      v-model="dialogVisible"
      :title="editingId ? '编辑工单' : '新建工单'"
      width="640px"
      :close-on-click-modal="false"
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-width="80px">
        <el-form-item label="目标 bot" prop="bot">
          <el-select v-model="form.bot" placeholder="选择子 bot" style="width: 100%">
            <el-option v-for="bot in BOT_WHITELIST" :key="bot" :value="bot" :label="bot" />
          </el-select>
        </el-form-item>
        <el-form-item label="标题" prop="title">
          <el-input v-model="form.title" maxlength="100" show-word-limit placeholder="一句话说明任务" />
        </el-form-item>
        <el-form-item label="正文" prop="content">
          <el-input
            v-model="form.content"
            type="textarea"
            :rows="10"
            maxlength="20000"
            show-word-limit
            placeholder="自包含任务书:环境、红线、步骤、验收标准"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitForm">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.toolbar {
  display: flex;
  gap: 8px;
  margin-bottom: 16px;
}
.spacer {
  flex: 1;
}
.content-pre {
  margin: 8px 16px 16px;
  padding: 12px;
  white-space: pre-wrap;
  word-break: break-all;
  background: var(--el-fill-color-light);
  border-radius: 4px;
  font-size: 13px;
}
</style>
