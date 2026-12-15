<script setup lang="ts">
// 工作区详情：成员管理（改角色/移除/转让）与邀请管理，按钮显隐只影响体验，权限仍由后端判定。
import { computed, reactive, ref, watch } from 'vue'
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
  updateWorkspace,
  type Invitation,
  type Member,
  type Workspace,
  type WorkspaceRole,
} from '@/api/workspaces'
import { apiErrorMessage, toApiError } from '@/api/errors'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const workspaceStore = useWorkspaceStore()

const workspaceId = computed(() => Number(route.params.workspaceId))
const workspace = ref<Workspace | null>(null)
const loadError = ref<string | null>(null)
const members = ref<Member[]>([])
const invitations = ref<Invitation[]>([])
const loading = ref(false)
const inviteVisible = ref(false)
const inviting = ref(false)
const inviteForm = reactive<{ email: string; role: WorkspaceRole }>({ email: '', role: 'MEMBER' })
const inviteLink = ref('')
const editVisible = ref(false)
const editSaving = ref(false)
const editForm = reactive({ name: '', description: '' })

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
  loadError.value = null
  try {
    const id = workspaceId.value
    const current = await getWorkspace(id)
    await workspaceStore.ensureLoaded(id)
    workspaceStore.upsert(current)
    workspace.value = current
    members.value = await listMembers(id)
    if (canManage(current.role)) {
      invitations.value = await listInvitations(id)
    }
  } catch (error) {
    const status = toApiError(error).status
    if (status === 404) {
      await router.replace({ name: 'not-found', query: { message: '工作区不存在或已不可见。' } })
    } else if (status === 403) {
      await router.replace({ name: 'forbidden', query: { message: '你没有权限查看该工作区。' } })
    } else {
      loadError.value = apiErrorMessage(error, '工作区加载失败，请稍后重试')
      ElMessage.error(loadError.value)
    }
  } finally {
    loading.value = false
  }
}

async function onRoleChange(member: Member, role: WorkspaceRole): Promise<void> {
  try {
    const updated = await changeMemberRole(workspaceId.value, member.userId, role)
    member.role = updated.role
    ElMessage.success('角色已更新')
  } catch (error) {
    ElMessage.error(apiErrorMessage(error, '角色更新失败'))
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
  } catch (error) {
    ElMessage.error(apiErrorMessage(error, '移除成员失败'))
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
  } catch (error) {
    ElMessage.error(apiErrorMessage(error, '转让失败'))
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
    inviteLink.value = `${window.location.origin}/invitations/accept#token=${encodeURIComponent(created.token)}`
    inviteForm.email = ''
    ElMessage.success('邀请已创建，复制链接发送给对方')
    invitations.value = await listInvitations(workspaceId.value)
  } catch (error) {
    ElMessage.error(apiErrorMessage(error, '创建邀请失败，可能已邀请过或该用户已是成员'))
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
  } catch (error) {
    ElMessage.error(apiErrorMessage(error, '撤销失败'))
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
  } catch (error) {
    ElMessage.error(apiErrorMessage(error, '删除失败'))
  }
}

function openEditDialog(): void {
  editForm.name = workspace.value?.name ?? ''
  editForm.description = workspace.value?.description ?? ''
  editVisible.value = true
}

async function saveWorkspace(): Promise<void> {
  if (!editForm.name.trim()) {
    ElMessage.warning('请输入工作区名称')
    return
  }
  editSaving.value = true
  try {
    const updated = await updateWorkspace(workspaceId.value, {
      name: editForm.name.trim(),
      description: editForm.description || undefined,
    })
    workspace.value = updated
    workspaceStore.upsert(updated)
    editVisible.value = false
    ElMessage.success('工作区资料已更新')
  } catch (error) {
    ElMessage.error(apiErrorMessage(error, '更新工作区失败'))
  } finally {
    editSaving.value = false
  }
}

watch(workspaceId, () => {
  workspace.value = null
  members.value = []
  invitations.value = []
  inviteLink.value = ''
  void load()
}, { immediate: true })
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
        <el-button v-if="manageable" @click="router.push({ name: 'audit', params: { workspaceId } })">
          审计日志
        </el-button>
        <el-button v-if="manageable" @click="openEditDialog">编辑资料</el-button>
        <el-button v-if="manageable" type="primary" @click="inviteVisible = true">邀请成员</el-button>
        <el-button v-if="owner" type="danger" plain @click="onDelete">删除工作区</el-button>
      </div>
    </div>

    <el-alert v-if="loadError" type="error" :closable="false" :title="loadError" />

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

    <el-dialog v-model="editVisible" title="编辑工作区" width="440px">
      <el-form label-position="top">
        <el-form-item label="名称">
          <el-input v-model="editForm.name" maxlength="120" placeholder="工作区名称" />
        </el-form-item>
        <el-form-item label="描述">
          <el-input v-model="editForm.description" type="textarea" :rows="3" maxlength="500" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="editVisible = false">取消</el-button>
        <el-button type="primary" :loading="editSaving" @click="saveWorkspace">保存</el-button>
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
  flex-wrap: wrap;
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
