<script setup lang="ts">
/**
 * mem0 记忆台：共享作用域的显式事实与自动画像。
 * 左侧按日期时间线选择记录，右侧查看来源、状态、metadata 与注入预览；
 * 画像只读，显式可补录或软删。
 */
import { computed, onMounted, ref } from 'vue'
import { api } from '../api'
import type { Mem0MemoryItem } from '../api'
import { fmtDayParts, fmtDateTime } from '../utils/resourceFormat'
import PageHeader from './resource/PageHeader.vue'
import EmptyState from './resource/EmptyState.vue'

const emit = defineEmits<{ changed: [] }>()

type MemoryTab = 'timeline' | 'long-term' | 'facts'
type StatusFilter = 'all' | 'active' | 'expired' | 'deleted'

interface TimelineGroup {
  key: string
  label: string
  items: Mem0MemoryItem[]
}

const items = ref<Mem0MemoryItem[]>([])
const enabled = ref(true)
const reachable = ref(true)
const truncated = ref(false)
const limit = ref(200)
const loading = ref(false)
const error = ref('')
const note = ref('')
const busy = ref(false)
const lastLoadedAt = ref('—')

const activeTab = ref<MemoryTab>('timeline')
const statusFilter = ref<StatusFilter>('all')
const keyword = ref('')
const selectedId = ref<string | null>(null)
const pendingDelete = ref<string | null>(null)
const showAdd = ref(false)
const content = ref('')
const key = ref('')

const SOURCE_LABEL: Record<string, string> = {
  explicit: '显式',
  profile: '画像',
  auto: '自动',
}

const ORIGIN_LABEL: Record<string, string> = {
  user: '对话明示',
  manual: '手动补录',
  cli: '命令行',
  profile: '画像提炼',
  auto: '自动抽取',
}

const STATUS_LABEL: Record<string, string> = {
  ACTIVE: '生效',
  EXPIRED: '已过期',
  DELETED: '已删除',
}

const STATUS_OPTIONS: { id: StatusFilter; label: string }[] = [
  { id: 'all', label: '全部状态' },
  { id: 'active', label: '生效' },
  { id: 'expired', label: '已过期' },
  { id: 'deleted', label: '已删除' },
]

function errText(e: unknown): string {
  return e instanceof Error ? e.message : String(e)
}

function pad(n: number): string {
  return String(n).padStart(2, '0')
}

function parseDate(value: string | null | undefined): Date | null {
  if (!value) return null
  const normalized = value.includes(' ') ? value.replace(' ', 'T') : value
  const date = new Date(normalized)
  return Number.isNaN(date.getTime()) || value.startsWith('1970-01-01') ? null : date
}

function clockText(value: Date): string {
  return `${pad(value.getHours())}:${pad(value.getMinutes())}:${pad(value.getSeconds())}`
}

function fullDateTime(value: string | null | undefined): string {
  const date = parseDate(value)
  if (!date) return '时间未知'
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())} ${clockText(date).slice(0, 5)}`
}

function createdText(item: Mem0MemoryItem): string {
  return fullDateTime(item.createdAt)
}

function updatedText(item: Mem0MemoryItem): string {
  return fullDateTime(item.updatedAt ?? item.createdAt)
}

function itemTimeText(item: Mem0MemoryItem): string {
  const date = parseDate(item.createdAt)
  if (!date) return '时间未知'
  const now = new Date()
  const sameDay =
    date.getFullYear() === now.getFullYear() &&
    date.getMonth() === now.getMonth() &&
    date.getDate() === now.getDate()
  return sameDay ? `${pad(date.getHours())}:${pad(date.getMinutes())}` : fmtDateTime(item.createdAt)
}

function dayKey(item: Mem0MemoryItem): string {
  const date = parseDate(item.createdAt)
  if (!date) return 'unknown'
  const now = new Date()
  const oneDay = 24 * 60 * 60 * 1000
  const start = new Date(now.getFullYear(), now.getMonth(), now.getDate()).getTime()
  const itemStart = new Date(date.getFullYear(), date.getMonth(), date.getDate()).getTime()
  if (itemStart === start) return 'today'
  if (itemStart === start - oneDay) return 'yesterday'
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`
}

function dayLabel(key: string, item: Mem0MemoryItem): string {
  if (key === 'unknown') return '时间未知'
  if (key === 'today') return `今天 · ${fmtDayParts(item.createdAt).day}`
  if (key === 'yesterday') return `昨天 · ${fmtDayParts(item.createdAt).day}`
  return `${fmtDayParts(item.createdAt).day} · 更早`
}

function shortId(id: string): string {
  return id.length > 18 ? `${id.slice(0, 10)}…${id.slice(-4)}` : id
}

function sourceText(item: Mem0MemoryItem): string {
  return SOURCE_LABEL[item.source ?? ''] ?? item.source ?? '未知'
}

function originText(item: Mem0MemoryItem): string {
  return ORIGIN_LABEL[item.origin ?? ''] ?? item.origin ?? '—'
}

function statusText(item: Mem0MemoryItem): string {
  return STATUS_LABEL[item.status] ?? item.status
}

function sourceClass(item: Mem0MemoryItem): string {
  return item.source === 'profile' ? 'mem0-chip-profile' : 'res-chip-accent'
}

function statusClass(item: Mem0MemoryItem): string {
  if (item.status === 'ACTIVE') return 'res-chip-ok'
  if (item.status === 'EXPIRED') return 'res-chip-warn'
  return 'mem0-chip-del'
}

function canDelete(item: Mem0MemoryItem): boolean {
  return item.source === 'explicit' && item.status !== 'DELETED'
}

function selectEntry(item: Mem0MemoryItem): void {
  selectedId.value = item.id
  pendingDelete.value = null
}

function setTab(tab: MemoryTab): void {
  activeTab.value = tab
  selectedId.value = null
  pendingDelete.value = null
}

function openProfile(id: string): void {
  activeTab.value = 'facts'
  statusFilter.value = 'all'
  keyword.value = ''
  selectedId.value = id
  pendingDelete.value = null
}

function showAllProfiles(): void {
  activeTab.value = 'facts'
  statusFilter.value = 'all'
  keyword.value = ''
  selectedId.value = null
  pendingDelete.value = null
}

async function load(): Promise<void> {
  loading.value = true
  error.value = ''
  try {
    const view = await api.listPluginMemories(200)
    enabled.value = view.enabled
    reachable.value = view.reachable
    truncated.value = view.truncated
    limit.value = view.limit
    items.value = view.items
    lastLoadedAt.value = clockText(new Date())
    if (!view.enabled) {
      error.value = 'mem0 插件未启用：记忆页只显示插件数据，不回退本地存储。'
    } else if (!view.reachable) {
      error.value = 'mem0 插件暂不可达：请检查 8888 端口服务是否在运行。'
    }
  } catch (e) {
    error.value = `读取 mem0 插件失败：${errText(e)}`
    items.value = []
  } finally {
    loading.value = false
  }
}

async function refresh(): Promise<void> {
  note.value = ''
  await load()
}

onMounted(() => {
  void load()
})

const activeItems = computed(() => items.value.filter((item) => item.status === 'ACTIVE'))
const explicitCount = computed(() => items.value.filter((item) => item.source === 'explicit').length)
const profileCount = computed(() => items.value.filter((item) => item.source === 'profile').length)

const stats = computed(() => [
  { label: '总记录', value: String(items.value.length), caption: '全部来源', tone: 'blue' },
  { label: '显式', value: String(explicitCount.value), caption: '手动与对话', tone: 'blue' },
  { label: '画像', value: String(profileCount.value), caption: '自动提炼', tone: 'cyan' },
  { label: '生效', value: String(activeItems.value.length), caption: '当前注入', tone: 'green' },
])

const tabs = computed(() => [
  { id: 'timeline' as const, label: '记忆时间线', count: items.value.length },
  { id: 'long-term' as const, label: '长期记忆', count: explicitCount.value },
  { id: 'facts' as const, label: '事实库', count: profileCount.value },
])

const tabSubtitle = computed(() => {
  if (activeTab.value === 'long-term') return '显式记忆'
  if (activeTab.value === 'facts') return '画像事实'
  return '全部来源'
})

const tabItems = computed(() => {
  if (activeTab.value === 'long-term') {
    return items.value.filter((item) => item.source === 'explicit')
  }
  if (activeTab.value === 'facts') {
    return items.value.filter((item) => item.source === 'profile')
  }
  return items.value
})

const filtered = computed(() => {
  const term = keyword.value.trim().toLowerCase()
  return tabItems.value.filter((item) => {
    if (statusFilter.value !== 'all' && item.status.toLowerCase() !== statusFilter.value) return false
    if (!term) return true
    return (
      item.content.toLowerCase().includes(term) ||
      (item.key ?? '').toLowerCase().includes(term) ||
      (item.sessionId ?? '').toLowerCase().includes(term)
    )
  })
})

const timelineGroups = computed<TimelineGroup[]>(() => {
  const groups = new Map<string, Mem0MemoryItem[]>()
  for (const item of filtered.value) {
    const key = dayKey(item)
    const bucket = groups.get(key)
    if (bucket) {
      bucket.push(item)
    } else {
      groups.set(key, [item])
    }
  }
  return Array.from(groups, ([key, groupItems]) => ({
    key,
    label: dayLabel(key, groupItems[0]),
    items: groupItems,
  }))
})

const selected = computed(
  () => filtered.value.find((item) => item.id === selectedId.value) ?? filtered.value[0] ?? null,
)

const metadataText = computed(() =>
  selected.value ? JSON.stringify(selected.value.metadata ?? {}, null, 2) : '',
)

const metadataCount = computed(() => Object.keys(selected.value?.metadata ?? {}).length)

const injectedItems = computed(() =>
  activeItems.value.filter((item) => item.source === 'explicit').slice(0, 4),
)

const relatedProfiles = computed(() =>
  items.value
    .filter(
      (item) =>
        item.source === 'profile' && item.status === 'ACTIVE' && item.id !== selected.value?.id,
    )
    .slice(0, 3),
)

function relatedLabel(item: Mem0MemoryItem): string {
  if (item.key) return item.key
  const first = item.content.trim().split(/\s+/)[0] ?? item.content
  return first.length > 10 ? `${first.slice(0, 10)}…` : first
}

const pluginStateText = computed(() => {
  if (!enabled.value) return '未启用'
  if (!reachable.value) return '不可达'
  return '正常'
})

const pluginStateClass = computed(() => {
  if (!enabled.value || !reachable.value) return 'mem0-state-warn'
  return 'mem0-state-ok'
})

async function add(): Promise<void> {
  const text = content.value.trim()
  if (!text || busy.value || !enabled.value || !reachable.value) return
  busy.value = true
  error.value = ''
  note.value = ''
  try {
    const created = await api.createMemory(text, key.value)
    content.value = ''
    key.value = ''
    showAdd.value = false
    selectedId.value = created.id
    activeTab.value = 'timeline'
    statusFilter.value = 'all'
    keyword.value = ''
    note.value = '已写入显式记忆；同 key 的旧记录已软删。'
    await load()
    selectedId.value = created.id
    emit('changed')
  } catch (e) {
    error.value = `写入失败：${errText(e)}`
  } finally {
    busy.value = false
  }
}

async function removeSelected(): Promise<void> {
  const item = selected.value
  if (!item || busy.value || !enabled.value || !reachable.value || !canDelete(item)) return
  busy.value = true
  error.value = ''
  note.value = ''
  try {
    await api.deleteMemory(item.id)
    pendingDelete.value = null
    selectedId.value = null
    note.value = '已软删该显式记忆；不再注入上下文，可在「已删除」状态中查看。'
    await load()
    emit('changed')
  } catch (e) {
    error.value = `删除失败：${errText(e)}`
  } finally {
    busy.value = false
  }
}

async function copySelected(): Promise<void> {
  if (!selected.value) return
  try {
    await navigator.clipboard.writeText(selected.value.content)
    note.value = '已复制这条记忆的正文。'
  } catch {
    error.value = '复制失败：当前浏览器不允许访问剪贴板。'
  }
}
</script>

<template>
  <section class="res-page mem0-page" aria-label="mem0 记忆">
    <div class="res-inner mem0-inner">
      <PageHeader
        eyebrow="MEMORY / PLUGIN MEMORY"
        title="mem0 记忆"
        badge="shared 作用域"
        sub="直接读取 mem0 插件的用户级记录，显式事实与自动画像在同一处检查；画像只读，显式可补录或软删。"
      >
        <template #actions>
          <button class="res-btn mem0-refresh" type="button" :disabled="loading" @click="refresh">
            <svg viewBox="0 0 24 24" aria-hidden="true">
              <path d="M20 11a8 8 0 1 0 2 5M20 5v6h-6" />
            </svg>
            {{ loading ? '读取中' : '刷新' }}
          </button>
          <button
            class="res-btn res-btn-primary"
            type="button"
            :aria-expanded="showAdd"
            @click="showAdd = !showAdd"
          >
            {{ showAdd ? '收起新增' : '+ 新增显式记忆' }}
          </button>
        </template>
      </PageHeader>

      <p v-if="error" class="res-alert" role="alert">{{ error }}</p>
      <p v-else-if="note" class="res-note" role="status">{{ note }}</p>

      <section v-if="showAdd" class="res-panel mem0-add-panel" aria-label="新增显式记忆">
        <div class="res-panel-head">
          <div>
            <h2 class="res-panel-title">新增显式记忆</h2>
            <p class="res-panel-sub">
              写入 mem0 插件；同 key 会软删旧记录后写入新值。画像由系统维护，不在这里编辑。
            </p>
          </div>
          <span class="mem0-add-scope">shared / explicit</span>
        </div>
        <form class="res-form mem0-add-form" @submit.prevent="add">
          <textarea
            v-model="content"
            class="res-textarea"
            rows="2"
            maxlength="1000"
            placeholder="例如：这个仓库的后端测试用 MySQL 空库跑全量 Flyway 迁移"
            aria-label="记忆内容"
          ></textarea>
          <div class="res-form-row">
            <input
              v-model="key"
              class="res-input res-input-key"
              type="text"
              maxlength="64"
              placeholder="key（可选）"
              aria-label="记忆标签"
            />
            <div class="res-form-foot">
              <span class="res-form-hint">对话里说「记住…」也会写入同一作用域</span>
              <button
                class="res-btn res-btn-primary"
                type="submit"
                :disabled="busy || !content.trim() || !enabled || !reachable"
              >
                写入插件
              </button>
            </div>
          </div>
        </form>
      </section>

      <div class="mem0-tabbar">
        <div class="mem0-tabs" role="tablist" aria-label="记忆视图">
          <button
            v-for="tab in tabs"
            :id="`mem0-tab-${tab.id}`"
            :key="tab.id"
            class="mem0-tab"
            :class="[`mem0-tab-${tab.id}`, { 'mem0-tab-active': activeTab === tab.id }]"
            type="button"
            role="tab"
            :aria-selected="activeTab === tab.id"
            :data-testid="`mem0-tab-${tab.id}`"
            @click="setTab(tab.id)"
          >
            {{ tab.label }}
            <span class="mem0-tab-count">{{ tab.count }}</span>
          </button>
        </div>
        <div class="mem0-query">
          <label class="res-search mem0-search">
            <svg viewBox="0 0 24 24" aria-hidden="true">
              <circle cx="11" cy="11" r="6" />
              <path d="m15.5 15.5 4 4" />
            </svg>
            <input
              v-model="keyword"
              type="search"
              placeholder="搜索内容、key 或会话…"
              aria-label="搜索记忆"
            />
          </label>
          <label class="mem0-status">
            <span>状态</span>
            <select v-model="statusFilter" aria-label="状态筛选" data-testid="mem0-status">
              <option v-for="option in STATUS_OPTIONS" :key="option.id" :value="option.id">
                {{ option.label }}
              </option>
            </select>
          </label>
        </div>
      </div>

      <div class="mem0-layout">
        <aside class="mem0-timeline" aria-label="记忆时间线">
          <div class="mem0-panel-head">
            <div>
              <h2 class="mem0-panel-title">记忆时间线</h2>
              <p class="mem0-panel-sub">
                {{ filtered.length }} 条记录 · {{ tabSubtitle }}
                <span v-if="filtered.length !== tabItems.length"> · 共 {{ tabItems.length }} 条</span>
              </p>
            </div>
            <span class="mem0-order">按写入时间倒序</span>
          </div>

          <p v-if="loading && items.length === 0" class="res-loading mem0-loading">
            正在读取 mem0 插件…
          </p>
          <div v-else-if="items.length === 0" class="mem0-timeline-empty">
            <EmptyState
              icon="sparkle"
              title="插件里还没有用户级记忆"
              desc="在对话里说「记住…」，或在上方补录一条显式事实。画像会随对话提炼出现。"
            />
          </div>
          <div v-else-if="filtered.length === 0" class="mem0-timeline-empty">
            <EmptyState
              icon="sparkle"
              title="没有符合筛选条件的记录"
              desc="切换视图或状态，或清空搜索词。"
            />
          </div>
          <div v-else class="mem0-timeline-scroll">
            <section v-for="group in timelineGroups" :key="group.key" class="mem0-day">
              <div class="mem0-day-head">
                <span class="mem0-day-dot" aria-hidden="true"></span>
                {{ group.label }}
              </div>
              <ul class="mem0-day-list">
                <li v-for="item in group.items" :key="item.id">
                  <button
                    class="mem0-entry"
                    :class="{ 'mem0-entry-active': selected?.id === item.id }"
                    type="button"
                    :aria-pressed="selected?.id === item.id"
                    @click="selectEntry(item)"
                  >
                    <span
                      class="mem0-entry-node"
                      :class="item.source === 'profile' ? 'mem0-entry-node-profile' : ''"
                      aria-hidden="true"
                    ></span>
                    <span class="mem0-entry-copy">
                      <span class="mem0-entry-text">{{ item.content }}</span>
                      <span class="mem0-entry-meta">
                        <span class="mem0-chip" :class="sourceClass(item)">{{ sourceText(item) }}</span>
                        <span v-if="item.key" class="mem0-chip mem0-chip-key">{{ item.key }}</span>
                        <span class="mem0-chip" :class="statusClass(item)">{{ statusText(item) }}</span>
                        <span class="mem0-entry-time">{{ itemTimeText(item) }}</span>
                      </span>
                    </span>
                  </button>
                </li>
              </ul>
            </section>
          </div>
          <footer class="mem0-timeline-foot">
            读取上限 {{ limit }} 条 · 当前 {{ items.length }} 条
            <span v-if="truncated" class="mem0-truncated">已截断，请到 mem0 侧清理</span>
          </footer>
        </aside>

        <div class="mem0-main">
          <section class="mem0-stats" aria-label="记忆概览">
            <div v-for="stat in stats" :key="stat.label" class="mem0-stat" :class="`mem0-stat-${stat.tone}`">
              <span class="mem0-stat-label">{{ stat.label }}</span>
              <div class="mem0-stat-line">
                <strong class="mem0-stat-value">{{ stat.value }}</strong>
                <span class="mem0-stat-caption">{{ stat.caption }}</span>
              </div>
              <span class="mem0-stat-track" aria-hidden="true"></span>
            </div>
          </section>

          <section v-if="selected" class="mem0-detail" aria-label="记忆详情">
            <header class="mem0-detail-head">
              <div class="mem0-detail-heading">
                <h2 class="mem0-panel-title">记忆详情</h2>
                <span class="mem0-detail-id" :title="selected.id">{{ shortId(selected.id) }}</span>
                <span class="mem0-chip" :class="sourceClass(selected)">{{ sourceText(selected) }}</span>
                <span class="mem0-chip" :class="statusClass(selected)">{{ statusText(selected) }}</span>
              </div>
              <div class="mem0-detail-actions">
                <button class="mem0-ghost-btn" type="button" @click="copySelected">
                  <svg viewBox="0 0 24 24" aria-hidden="true">
                    <rect x="8" y="8" width="11" height="11" rx="2" />
                    <path d="M16 8V6a2 2 0 0 0-2-2H6a2 2 0 0 0-2 2v8a2 2 0 0 0 2 2h2" />
                  </svg>
                  复制
                </button>
                <template v-if="canDelete(selected)">
                  <button
                    v-if="pendingDelete !== selected.id"
                    class="mem0-ghost-btn mem0-detail-delete"
                    type="button"
                    :disabled="busy"
                    @click="pendingDelete = selected.id"
                  >
                    <svg viewBox="0 0 24 24" aria-hidden="true">
                      <path d="M4 7h16M9 7V4h6v3M6 7l1 14h10l1-14M10 11v6M14 11v6" />
                    </svg>
                    软删
                  </button>
                  <span v-else class="mem0-confirm">
                    <button class="mem0-confirm-yes" type="button" :disabled="busy" @click="removeSelected">
                      确认删除
                    </button>
                    <button class="mem0-confirm-no" type="button" @click="pendingDelete = null">取消</button>
                  </span>
                </template>
                <span v-else class="mem0-readonly">画像只读</span>
              </div>
            </header>

            <p class="mem0-detail-content">{{ selected.content }}</p>
            <p class="mem0-detail-sub">
              来自 {{ originText(selected) }} · 最近更新 {{ updatedText(selected) }}
            </p>

            <dl class="mem0-fields">
              <div>
                <dt>来源</dt>
                <dd>{{ selected.origin ?? '—' }}</dd>
              </div>
              <div>
                <dt>key</dt>
                <dd>{{ selected.key || '—' }}</dd>
              </div>
              <div>
                <dt>创建时间</dt>
                <dd>{{ createdText(selected) }}</dd>
              </div>
              <div>
                <dt>优先级</dt>
                <dd>{{ selected.priority ?? '—' }}</dd>
              </div>
            </dl>

            <div class="mem0-detail-tags">
              <span v-if="selected.sessionId" class="mem0-chip mem0-chip-quiet">会话 #{{ selected.sessionId }}</span>
              <span class="mem0-chip mem0-chip-quiet">shared</span>
              <span class="mem0-chip mem0-chip-quiet">mem0</span>
              <span v-if="selected.expiresAt" class="mem0-chip mem0-chip-warn">
                到期 {{ fullDateTime(selected.expiresAt) }}
              </span>
            </div>

            <div class="mem0-detail-grid">
              <section class="mem0-meta-panel" aria-label="原始 metadata">
                <div class="mem0-subhead">
                  <span>原始 metadata</span>
                  <span>只读 · {{ metadataCount }} 个字段</span>
                </div>
                <pre class="mem0-metadata">{{ metadataText }}</pre>
              </section>
              <section class="mem0-inject-panel" aria-label="上下文注入预览">
                <div class="mem0-subhead">
                  <span>注入预览</span>
                  <span>示意</span>
                </div>
                <div class="mem0-inject-box">
                  <span class="mem0-inject-title">[用户长期记忆]</span>
                  <ul v-if="injectedItems.length">
                    <li v-for="item in injectedItems" :key="item.id">{{ item.content }}</li>
                  </ul>
                  <p v-else class="mem0-inject-empty">暂无生效的显式记忆</p>
                </div>
                <p class="mem0-inject-note">显式事实按生效状态注入；画像由画像段单独组装。</p>
              </section>
            </div>

            <footer class="mem0-related">
              <span class="mem0-related-label">关联画像</span>
              <div class="mem0-related-chips">
                <button
                  v-for="profile in relatedProfiles"
                  :key="profile.id"
                  class="mem0-related-chip"
                  type="button"
                  :title="profile.content"
                  @click="openProfile(profile.id)"
                >
                  {{ relatedLabel(profile) }}
                </button>
                <span v-if="relatedProfiles.length === 0" class="mem0-related-empty">暂无其他画像</span>
              </div>
              <button
                v-if="profileCount > 0"
                class="mem0-related-more"
                type="button"
                @click="showAllProfiles"
              >
                查看全部画像 <span aria-hidden="true">→</span>
              </button>
            </footer>
          </section>

          <section v-else class="mem0-detail-empty" aria-label="记忆详情空态">
            <span class="mem0-empty-mark" aria-hidden="true">
              <svg viewBox="0 0 24 24">
                <path d="M12 3.5 14 9l5.5 2-5.5 2-2 5.5-2-5.5L4.5 11 10 9z" />
              </svg>
            </span>
            <h2>选择一条记忆查看详情</h2>
            <p>左侧时间线会显示来源、状态和写入时间；选中后可查看 metadata 与注入预览。</p>
          </section>

          <section class="mem0-runtime" aria-label="mem0 插件状态">
            <div class="mem0-runtime-head">
              <span>插件状态</span>
              <span class="mem0-state" :class="pluginStateClass">
                <i aria-hidden="true"></i>
                {{ pluginStateText }}
              </span>
            </div>
            <div class="mem0-runtime-grid">
              <div>
                <span>作用域</span>
                <strong>default / shared</strong>
              </div>
              <div>
                <span>读取上限</span>
                <strong>{{ limit }} 条</strong>
              </div>
              <div>
                <span>最近刷新</span>
                <strong>{{ lastLoadedAt }}</strong>
              </div>
            </div>
          </section>
        </div>
      </div>
    </div>
  </section>
</template>
