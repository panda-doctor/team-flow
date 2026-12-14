<script setup lang="ts">
// 工作区详情：成员管理（改角色/移除/转让）与邀请管理，按钮显隐只影响体验，权限仍由后端判定。
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { useAuthStore } from '@/stores/auth'
import { useWorkspaceStore } from '@/stores/workspace'
import {
  canManage,
  changeMemberRole,
  createInvitation,
  deleteWorkspace,
  getWorkspace,
  isOwner,
  listInvitations,
  listMembers,
  removeMember,
  revokeInvitation,
  transferOwnership,
  type Invitation,
  type Member,
  type Workspace,
  type WorkspaceRole,
} from '@/api/workspaces'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const workspaceStore = useWorkspaceStore()

const workspaceId = computed(() => Number(route.params.workspaceId))
const workspace = ref<Workspace | null>(null)
const members = ref<Member[]>([])
const invitations = ref<Invitation[]>([])
const loading = ref(false)
const inviteVisible = ref(false)
const inviting = ref(false)
const inviteForm = reactive<{ email: string; role: WorkspaceRole }>({ email: '', role: 'MEMBER' })
const inviteLink = ref('')

const manageable = computed(() => canManage(workspace.value?.role))
const owner = computed(() => isOwner(workspace.value?.role))
const roleOptions: WorkspaceRole[] = ['ADMIN', 'MANAGER', 'MEMBER', 'VIEWER']

function isSelf(member: Member): boolean {
  return member.userId === auth.currentUser?.id
}

function canEditMember(member: Member): boolean {
  if (!manageable.value || member.role === 'OWNER' || isSelf(member)) {
    return false
  }
  // ADMIN 不能管理其他 ADMIN
  return !(workspace.value?.role === 'ADMIN' && member.role === 'ADMIN')
}

async function load(): Promise<void> {
  loading.value = true
  try {
    workspace.value = await getWorkspace(workspaceId.value)
    workspaceStore.select(workspaceId.value)
    if (workspaceStore.workspaces.length === 0) {
      await workspaceStore.load()
    }
    members.value = await listMembers(workspaceId.value)
    if (canManage(workspace.value.role)) {
      invitations.value = await listInvitations(workspaceId.value)
    }
  } catch {
    ElMessage.error('工作区不存在或你没有访问权限')
    await router.replace({ name: 'workspaces' })
  } finally {
    loading.value = false
  }
}

async function onRoleChange(member: Member, role: WorkspaceRole): Promise<void> {
  try {
    const updated = await changeMemberRole(workspaceId.value, member.userId, role)
    member.role = updated.role
    ElMessage.success('角色已更新')
  } catch {
    ElMessage.error('角色更新失败')
    await load()
  }
}

async function onRemove(member: Member): Promise<void> {
  try {
    await ElMessageBox.confirm(`确认移除成员 ${member.displayName}？`, '移除成员', { type: 'warning' })
  } catch {
    return
  }
  try {
    await removeMember(workspaceId.value, member.userId)
    ElMessage.success('成员已移除')
    await load()
  } catch {
    ElMessage.error('移除成员失败')
  }
}

async function onTransfer(member: Member): Promise<void> {
  try {
    await ElMessageBox.confirm(
      `确认把所有权转让给 ${member.displayName}？转让后你将成为 ADMIN。`,
      '转让所有权',
      { type: 'warning' },
    )
  } catch {
    return
  }
  try {
    workspace.value = await transferOwnership(workspaceId.value, member.userId)
    ElMessage.success('所有权已转让')
    await load()
  } catch {
    ElMessage.error('转让失败')
  }
}

async function onInvite(): Promise<void> {
  if (!inviteForm.email.trim()) {
    ElMessage.warning('请输入邮箱')
    return
  }
  inviting.value = true
  try {
    const created = await createInvitation(workspaceId.value, {
      email: inviteForm.email.trim(),
      role: inviteForm.role,
    })
    inviteLink.value = `${window.location.origin}/invitations/${created.token}/accept`
    inviteForm.email = ''
    ElMessage.success('邀请已创建，复制链接发送给对方')
    invitations.value = await listInvitations(workspaceId.value)
  } catch {
    ElMessage.error('创建邀请失败，可能已邀请过或该用户已是成员')
  } finally {
    inviting.value = false
  }
}

async function copyInviteLink(): Promise<void> {
  try {
    await navigator.clipboard.writeText(inviteLink.value)
    ElMessage.success('邀请链接已复制')
  } catch {
    ElMessage.warning('复制失败，请手动选择链接复制')
  }
}

async function onRevoke(invitation: Invitation): Promise<void> {
  try {
    await revokeInvitation(workspaceId.value, invitation.id)
    invitations.value = await listInvitations(workspaceId.value)
    ElMessage.success('邀请已撤销')
  } catch {
    ElMessage.error('撤销失败')
  }
}

async function onDelete(): Promise<void> {
  try {
    await ElMessageBox.confirm('删除后工作区及其下资源将不可见，确认继续？', '删除工作区', { type: 'error' })
  } catch {
    return
  }
  try {
    await deleteWorkspace(workspaceId.value)
    ElMessage.success('工作区已删除')
    await router.replace({ name: 'workspaces' })
  } catch {
    ElMessage.error('删除失败')
  }
}

onMounted(load)
</script>

<template>
  <section v-loading="loading" class="page">
    <div class="page-head">
      <div>
        <el-button link @click="router.push({ name: 'workspaces' })">← 返回工作区列表</el-button>
        <h1>{{ workspace?.name ?? '工作区' }}</h1>
        <p class="muted">
          {{ workspace?.description || '暂无描述' }} · 我的角色：{{ workspace?.role }}
        </p>
      </div>
      <div class="actions">
        <el-button @click="router.push({ name: 'projects', params: { workspaceId: workspaceId } })">项目</el-button>
        <el-button @click="router.push({ name: 'documents', params: { workspaceId: workspaceId } })">文档</el-button>
        <el-button @click="router.push({ name: 'search', params: { workspaceId: workspaceId } })">检索</el-button>
        <el-button v-if="manageable" type="primary" @click="inviteVisible = true">邀请成员</el-button>
        <el-button v-if="owner" type="danger" plain @click="onDelete">删除工作区</el-button>
      </div>
    </div>

    <el-card shadow="never">
      <template #header>成员（{{ members.length }}）</template>
      <el-table :data="members">
        <el-table-column prop="displayName" label="姓名" min-width="120" />
        <el-table-column prop="email" label="邮箱" min-width="200" />
        <el-table-column label="角色" width="180">
          <template #default="{ row }">
            <el-select
              v-if="canEditMember(row)"
              :model-value="row.role"
              size="small"
              @change="(value: WorkspaceRole) => onRoleChange(row, value)"
            >
              <el-option v-for="role in roleOptions" :key="role" :label="role" :value="role" />
            </el-select>
            <el-tag v-else :type="row.role === 'OWNER' ? 'warning' : 'info'">{{ row.role }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="220">
          <template #default="{ row }">
            <el-button v-if="canEditMember(row)" link type="danger" @click="onRemove(row)">移除</el-button>
            <el-button
              v-if="owner && !isSelf(row) && row.role !== 'OWNER'"
              link
              type="primary"
              @click="onTransfer(row)"
            >
              转让所有权
            </el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>

    <el-card v-if="manageable" shadow="never" class="invite-card">
      <template #header>待处理邀请（{{ invitations.length }}）</template>
      <el-table :data="invitations" empty-text="暂无待处理邀请">
        <el-table-column prop="email" label="邮箱" min-width="200" />
        <el-table-column prop="role" label="角色" width="120" />
        <el-table-column prop="expiresAt" label="过期时间" min-width="180" />
        <el-table-column label="操作" width="100">
          <template #default="{ row }">
            <el-button link type="danger" @click="onRevoke(row)">撤销</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>

    <el-dialog v-model="inviteVisible" title="邀请成员" width="440px">
      <el-form label-position="top">
        <el-form-item label="邮箱">
          <el-input v-model="inviteForm.email" placeholder="member@example.com" />
        </el-form-item>
        <el-form-item label="角色">
          <el-select v-model="inviteForm.role">
            <el-option v-for="role in roleOptions" :key="role" :label="role" :value="role" />
          </el-select>
        </el-form-item>
      </el-form>
      <el-alert v-if="inviteLink" type="success" :closable="false" class="invite-link">
        <div class="invite-link-row">
          <span class="link">{{ inviteLink }}</span>
          <el-button size="small" @click="copyInviteLink">复制</el-button>
        </div>
      </el-alert>
      <template #footer>
        <el-button @click="inviteVisible = false">关闭</el-button>
        <el-button type="primary" :loading="inviting" @click="onInvite">生成邀请</el-button>
      </template>
    </el-dialog>
  </section>
</template>

<style scoped>
.page-head {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 16px;
  margin-bottom: 16px;
}

.muted {
  color: var(--tf-muted);
  margin: 4px 0 0;
}

.actions {
  display: flex;
  gap: 8px;
}

.invite-card {
  margin-top: 16px;
}

.invite-link {
  margin-top: 8px;
}

.invite-link-row {
  display: flex;
  gap: 12px;
  align-items: center;
  justify-content: space-between;
}

.link {
  word-break: break-all;
  font-size: 12px;
}
</style>
