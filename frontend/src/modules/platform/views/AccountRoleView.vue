<script setup lang="ts">
import { onMounted, ref } from 'vue';
import { ElMessage } from 'element-plus';
import {
  fetchAccounts,
  fetchClassScope,
  fetchMenus,
  fetchRoles,
  updateAccountRoles,
  updateRoleMenus,
} from '../api/admin';
import type { AccountView, ClassScopeView, MenuItem, RoleView } from '../types';

const accounts = ref<AccountView[]>([]);
const roles = ref<RoleView[]>([]);
const menus = ref<MenuItem[]>([]);
const scope = ref<ClassScopeView | null>(null);
const loading = ref(false);
const errorMessage = ref('');

const roleDialogVisible = ref(false);
const editingAccount = ref<AccountView | null>(null);
const selectedRoles = ref<string[]>([]);
const savingRoles = ref(false);

const menuDialogVisible = ref(false);
const editingRole = ref<RoleView | null>(null);
const selectedMenuIds = ref<string[]>([]);
const savingMenus = ref(false);

function roleName(code: string): string {
  return roles.value.find((role) => role.code === code)?.name ?? code;
}

function menuName(id: string): string {
  return menus.value.find((menu) => menu.id === id)?.name ?? id;
}

async function loadAll(): Promise<void> {
  loading.value = true;
  errorMessage.value = '';
  try {
    const [accountList, roleList, menuList, classScope] = await Promise.all([
      fetchAccounts(),
      fetchRoles(),
      fetchMenus(),
      fetchClassScope(),
    ]);
    accounts.value = accountList;
    roles.value = roleList;
    menus.value = menuList;
    scope.value = classScope;
  } catch (error) {
    errorMessage.value = error instanceof Error ? error.message : '加载账号角色失败';
  } finally {
    loading.value = false;
  }
}

function openRoleDialog(account: AccountView): void {
  editingAccount.value = account;
  selectedRoles.value = [...account.roles];
  roleDialogVisible.value = true;
}

async function saveRoles(): Promise<void> {
  if (!editingAccount.value) {
    return;
  }
  savingRoles.value = true;
  try {
    const updated = await updateAccountRoles(editingAccount.value.accountId, selectedRoles.value);
    accounts.value = accounts.value.map((account) =>
      account.accountId === updated.accountId ? updated : account,
    );
    roleDialogVisible.value = false;
    ElMessage.success('账号角色已保存');
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '保存失败');
  } finally {
    savingRoles.value = false;
  }
}

function openMenuDialog(role: RoleView): void {
  editingRole.value = role;
  selectedMenuIds.value = [...role.menuIds];
  menuDialogVisible.value = true;
}

async function saveMenus(): Promise<void> {
  if (!editingRole.value) {
    return;
  }
  savingMenus.value = true;
  try {
    const updated = await updateRoleMenus(editingRole.value.code, selectedMenuIds.value);
    roles.value = roles.value.map((role) => (role.code === updated.code ? updated : role));
    menuDialogVisible.value = false;
    ElMessage.success('角色菜单已保存，相关账号需重新登录或切换角色后生效');
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '保存失败');
  } finally {
    savingMenus.value = false;
  }
}

onMounted(loadAll);
</script>

<template>
  <header class="page__head">
    <h1 class="page__title">账号与角色授权</h1>
    <p class="page__lede">平台账号、角色与可见菜单；授权变更即时生效并记录审计。</p>
  </header>


  <section class="platform-admin">
    <h2>账号与角色</h2>
    <p class="admin-tip">
      当前活动角色：
      <strong>{{ scope?.allClasses ? '全部班级' : (scope?.classIds.join('、') || '无班级范围') }}</strong>
    </p>
    <el-alert v-if="errorMessage" :title="errorMessage" type="error" :closable="false" show-icon />

    <el-table v-loading="loading" :data="accounts" border class="admin-table">
      <el-table-column prop="accountId" label="账号 ID" width="110" />
      <el-table-column prop="username" label="登录账号" width="140" />
      <el-table-column prop="displayName" label="姓名" width="140" />
      <el-table-column prop="status" label="状态" width="100" />
      <el-table-column label="角色">
        <template #default="{ row }">
          <el-tag v-for="code in row.roles" :key="code" class="role-tag">{{ roleName(code) }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="120">
        <template #default="{ row }">
          <el-button size="small" @click="openRoleDialog(row)">编辑角色</el-button>
        </template>
      </el-table-column>
    </el-table>

    <h3>角色菜单</h3>
    <el-table :data="roles" border class="admin-table">
      <el-table-column prop="code" label="角色编码" width="120" />
      <el-table-column prop="name" label="角色名称" width="140" />
      <el-table-column label="可见菜单">
        <template #default="{ row }">
          <el-tag v-for="id in row.menuIds" :key="id" type="info" class="role-tag">{{ menuName(id) }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="120">
        <template #default="{ row }">
          <el-button size="small" @click="openMenuDialog(row)">编辑菜单</el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-dialog v-model="roleDialogVisible" title="编辑账号角色" width="420px">
      <p class="dialog-tip">{{ editingAccount?.displayName }}（{{ editingAccount?.username }}）</p>
      <el-checkbox-group v-model="selectedRoles" class="check-group">
        <el-checkbox v-for="role in roles" :key="role.code" :value="role.code">{{ role.name }}</el-checkbox>
      </el-checkbox-group>
      <template #footer>
        <el-button @click="roleDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="savingRoles" @click="saveRoles">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="menuDialogVisible" title="编辑角色菜单" width="480px">
      <p class="dialog-tip">{{ editingRole?.name }}（{{ editingRole?.code }}）</p>
      <el-checkbox-group v-model="selectedMenuIds" class="check-group">
        <el-checkbox v-for="menu in menus" :key="menu.id" :value="menu.id">{{ menu.name }}</el-checkbox>
      </el-checkbox-group>
      <template #footer>
        <el-button @click="menuDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="savingMenus" @click="saveMenus">保存</el-button>
      </template>
    </el-dialog>
  </section>
</template>

<style scoped>
.platform-admin h2 {
  margin: 0 0 8px;
  font-size: 20px;
}

.platform-admin h3 {
  margin: 24px 0 12px;
  font-size: 16px;
}

.admin-tip {
  margin: 0 0 16px;
  color: var(--zx-soft);
}

.admin-table {
  margin-top: 12px;
}

.role-tag {
  margin: 2px 4px 2px 0;
}

.dialog-tip {
  margin: 0 0 12px;
  color: var(--zx-soft);
}

.check-group {
  display: flex;
  flex-wrap: wrap;
  gap: 8px 18px;
}
</style>
