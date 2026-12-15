/** 欢迎页展示文案与结构：只描述 TeamFlow 已实现的能力，示例数据仅用于界面示意。 */
import type { WelcomeIconName } from './icons'

export type FeatureKey = 'projects' | 'kanban' | 'realtime' | 'knowledge'

export interface FeatureContent {
  tab: string
  index: string
  title: string
  description: string
  points: string[]
}

export const FEATURE_ORDER: FeatureKey[] = ['projects', 'kanban', 'realtime', 'knowledge']

export const FEATURE_ICONS: Record<FeatureKey, WelcomeIconName> = {
  projects: 'projects',
  kanban: 'tasks',
  realtime: 'realtime',
  knowledge: 'knowledge',
}

export const FEATURES: Record<FeatureKey, FeatureContent> = {
  projects: {
    tab: '项目管理',
    index: '01',
    title: '项目，从立项到归档都有迹可循',
    description: '集中查看项目状态、负责人和任务分布，用筛选与分页快速定位目标项目。',
    points: [
      '创建、编辑、归档与删除项目，操作由服务端按角色校验',
      '按 ACTIVE / ARCHIVED 筛选，项目列表分页加载',
      '每个项目都有明确的负责人和创建者记录',
    ],
  },
  kanban: {
    tab: 'Kanban 看板',
    index: '02',
    title: '任务流向清晰，状态随时可追踪',
    description: '用看板承载待办、进行中、阻塞、完成与取消状态，拖拽即可更新任务位置与进度。',
    points: [
      '拖拽任务跨列流转，状态与顺序持久化保存',
      '优先级、负责人与截止时间集中在任务卡片上',
      '版本号乐观锁与状态机校验，避免并发变更互相覆盖',
    ],
  },
  realtime: {
    tab: '实时协作',
    index: '03',
    title: '变化实时抵达，协作无需刷新',
    description: '任务变更、评论与通知通过 WebSocket 推送，在线成员的看板与消息保持同步。',
    points: [
      '在任务下发表评论，并与相关文档建立关联',
      '任务状态变化、评论与指派触发实时通知',
      '断线自动重连，并通过 REST 快照补齐最新数据',
    ],
  },
  knowledge: {
    tab: '知识管理',
    index: '04',
    title: '把项目经验沉淀为可检索的知识',
    description: '用 Markdown 编写项目资料，在编辑与预览之间切换，并通过文档搜索快速定位内容。',
    points: [
      'Markdown 文档创建、编辑与版本冲突提示',
      '按标题与正文搜索文档，支持中文关键词',
      '任务可以关联文档，让知识跟随任务流转',
    ],
  },
}

export interface MegaMenuGroup {
  feature: FeatureKey
  title: string
  items: string[]
}

export const MEGA_MENU_GROUPS: MegaMenuGroup[] = [
  {
    feature: 'projects',
    title: '项目管理',
    items: ['项目创建', '项目管理', '项目进度'],
  },
  {
    feature: 'kanban',
    title: '任务协作',
    items: ['任务管理', 'Kanban 看板', '任务状态追踪'],
  },
  {
    feature: 'realtime',
    title: '实时协作',
    items: ['评论互动', '实时通知', 'WebSocket 实时更新'],
  },
  {
    feature: 'knowledge',
    title: '知识管理',
    items: ['Markdown 文档', '文档搜索', '知识沉淀'],
  },
]

export type GuideThumbnailKind = 'workspace' | 'invite' | 'project' | 'task' | 'collaborate' | 'knowledge'

export interface GuideStep {
  kicker: string
  title: string
  description: string
  thumbnail: GuideThumbnailKind
}

export const GUIDE_STEPS: GuideStep[] = [
  {
    kicker: 'STEP 01',
    title: '创建工作区',
    description: '注册并登录 TeamFlow，创建自己的团队工作区，开始组织协作空间。',
    thumbnail: 'workspace',
  },
  {
    kicker: 'STEP 02',
    title: '邀请成员',
    description: '通过邀请链接把团队成员加入工作区，并为他们分配对应角色。',
    thumbnail: 'invite',
  },
  {
    kicker: 'STEP 03',
    title: '创建项目',
    description: '在工作区中创建项目，填写名称与描述，由创建者担任项目负责人。',
    thumbnail: 'project',
  },
  {
    kicker: 'STEP 04',
    title: '分配任务',
    description: '创建任务并指定负责人、优先级与截止时间，任务自动进入待办列。',
    thumbnail: 'task',
  },
  {
    kicker: 'STEP 05',
    title: '开启协作',
    description: '通过 Kanban 看板跟踪任务进度，使用评论与实时通知完成协作。',
    thumbnail: 'collaborate',
  },
  {
    kicker: 'STEP 06',
    title: '沉淀知识',
    description: '在 Markdown 文档中心记录项目资料，用搜索快速找到需要的知识。',
    thumbnail: 'knowledge',
  },
]
