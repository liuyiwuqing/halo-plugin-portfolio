<script setup lang="ts">
import {
  Dialog,
  Toast,
  VButton,
  VCard,
  VEmpty,
  VLoading,
  VModal,
  VPageHeader,
  VPagination,
  VSpace,
} from '@halo-dev/components'
import { computed, onMounted, ref } from 'vue'
import RiAddLine from '~icons/ri/add-line'
import RiCodeBoxLine from '~icons/ri/code-box-line'
import RiDeleteBinLine from '~icons/ri/delete-bin-line'
import RiEditLine from '~icons/ri/edit-line'
import RiExternalLinkLine from '~icons/ri/external-link-line'
import RiImageAddLine from '~icons/ri/image-add-line'
import RiGithubFill from '~icons/ri/github-fill'
import RiRefreshLine from '~icons/ri/refresh-line'
import RiSearchLine from '~icons/ri/search-line'
import RiGridFill from '~icons/ri/grid-fill'
import RiListCheck from '~icons/ri/list-check'
import RiFilter3Line from '~icons/ri/filter-3-line'
import { utils, type AttachmentLike, type AttachmentSimple } from '@halo-dev/ui-shared'
import {
  portfolioApi,
  type OptionItem,
  type Project,
  type ProjectOptions,
  type ProjectStatus,
} from '@/api/portfolio'

import { useProjectList } from '@/composables/useProjectList'
import { repositoryErrorMessage } from '@/composables/useRepositoryImport'
import RepositoryImportModal from '@/components/RepositoryImportModal.vue'

const PROJECT_API_VERSION = 'portfolio.muyin.site/v1alpha1'
const PROJECT_KIND = 'Project'

type ProjectForm = Partial<Project> & Pick<Project, 'title' | 'slug'>

const statusOptions: Array<{ label: string; value: ProjectStatus | '' }> = [
  { label: '全部', value: '' },
  { label: '草稿', value: 'draft' },
  { label: '已发布', value: 'published' },
  { label: '已归档', value: 'archived' },
]

const {
  projects,
  total,
  page,
  size,
  loading,
  error: listError,
  filters,
  refresh: fetchProjects,
  search,
  resetFilters: clearFilters,
} = useProjectList(portfolioApi.list)
const searchKeyword = ref('')
const searchTag = ref('')
const saving = ref(false)
const importVisible = ref(false)
const syncing = ref(new Set<string>())
const syncErrors = ref<Record<string, string>>({})
const optionsError = ref(false)
const optionsLoading = ref(false)
const modalVisible = ref(false)
const coverPickerVisible = ref(false)
const editing = ref(false)
const projectOptions = ref<ProjectOptions>({
  platformOptions: [],
  typeOptions: [],
})
const viewMode = ref<'grid' | 'list'>('grid')

const form = ref<ProjectForm>({ title: '', slug: '' })

const techStacksText = ref('')
const tagsText = ref('')

const hasProjects = computed(() => projects.value.length > 0)
const platformOptions = computed(() => projectOptions.value.platformOptions || [])
const typeOptions = computed(() => projectOptions.value.typeOptions || [])
const isEmpty = computed(() => !loading.value && !listError.value && !hasProjects.value)
const editStatusOptions = computed(() => statusOptions.filter((item) => item.value))

function optionLabel(options: OptionItem[], value?: string) {
  return options.find((item) => item.value === value)?.label || '其他'
}

function statusClass(status?: ProjectStatus) {
  return `status-${status || 'draft'}`
}

function statusLabel(status?: ProjectStatus) {
  return statusOptions.find((item) => item.value === status)?.label || '草稿'
}

function projectExternalUrl(project: Project) {
  return project.demoUrl || project.repoUrl || project.docsUrl || ''
}

function repositoryLabel(project: Project) {
  const source = `${project.sourceProvider || project.platform || ''} ${project.repoUrl || ''}`
  if (/github/i.test(source)) return 'GitHub'
  if (/gitee/i.test(source)) return 'Gitee'
  if (project.repoUrl) return '代码仓库'
  if (project.demoUrl) return '演示站点'
  if (project.docsUrl) return '文档'
  return optionLabel(platformOptions.value, project.platform)
}

function isGithubRepository(project: Project) {
  return /github/i.test(repositoryLabel(project))
}

function handleCoverSelect(attachments: AttachmentLike[]) {
  const items = attachments
    .map((attachment) => utils.attachment.convertToSimple(attachment))
    .filter(Boolean) as AttachmentSimple[]

  if (!items.length) {
    Toast.warning('请选择一张图片')
    return
  }

  form.value.cover = items[0].url || ''
  coverPickerVisible.value = false
}

function createProjectForm(): ProjectForm {
  return {
    title: '',
    slug: '',
    summary: '',
    content: '',
    cover: '',
    platform: platformOptions.value[0]?.value || '',
    type: typeOptions.value[0]?.value || '',
    techStacks: [],
    tags: [],
    repoUrl: '',
    demoUrl: '',
    docsUrl: '',
    sourceProvider: '',
    repoOwner: '',
    repoName: '',
    priority: 0,
    featured: false,
    status: 'draft',
  }
}

function resetForm() {
  form.value = createProjectForm()
  techStacksText.value = ''
  tagsText.value = ''
}

function openCreateModal() {
  if (saving.value) return
  editing.value = false
  resetForm()
  modalVisible.value = true
}

function openEditModal(project: Project) {
  if (saving.value) return
  editing.value = true
  form.value = { ...createProjectForm(), ...JSON.parse(JSON.stringify(project)) }
  techStacksText.value = project.techStacks?.join(', ') || ''
  tagsText.value = project.tags?.join(', ') || ''
  modalVisible.value = true
}

function splitText(value: string) {
  return value
    .split(',')
    .map((item) => item.trim())
    .filter(Boolean)
}

function validateForm() {
  if (!form.value.title?.trim()) {
    Toast.warning('请输入项目标题')
    return false
  }
  if (!form.value.slug?.trim()) {
    Toast.warning('请输入项目 slug')
    return false
  }
  return true
}

function buildProjectPayload(): Project {
  const slug = form.value.slug.trim()
  return {
    apiVersion: form.value.apiVersion || PROJECT_API_VERSION,
    kind: form.value.kind || PROJECT_KIND,
    metadata: {
      ...form.value.metadata,
      name: form.value.metadata?.name || `project-${slug}`,
    },
    title: form.value.title.trim(),
    slug,
    summary: form.value.summary,
    content: form.value.content,
    cover: form.value.cover,
    platform: form.value.platform,
    type: form.value.type,
    techStacks: splitText(techStacksText.value),
    tags: splitText(tagsText.value),
    repoUrl: form.value.repoUrl,
    demoUrl: form.value.demoUrl,
    docsUrl: form.value.docsUrl,
    sourceProvider: form.value.sourceProvider,
    repoOwner: form.value.repoOwner,
    repoName: form.value.repoName,
    priority: form.value.priority ?? 0,
    featured: form.value.featured ?? false,
    status: form.value.status || 'draft',
    createTime: form.value.createTime,
    updateTime: form.value.updateTime,
  }
}

async function fetchOptions() {
  optionsLoading.value = true
  optionsError.value = false
  try {
    const { data } = await portfolioApi.options()
    projectOptions.value = {
      platformOptions: data.platformOptions || [],
      typeOptions: data.typeOptions || [],
    }
    if (!form.value.platform) {
      form.value.platform = data.platformOptions?.[0]?.value || 'other'
    }
    if (!form.value.type) {
      form.value.type = data.typeOptions?.[0]?.value || 'other'
    }
  } catch {
    optionsError.value = true
  } finally {
    optionsLoading.value = false
  }
}

async function submitForm() {
  if (saving.value || !validateForm()) return
  saving.value = true
  const isEditing = editing.value
  const payload = buildProjectPayload()
  try {
    if (isEditing) {
      await portfolioApi.update(payload)
      Toast.success('更新成功')
    } else {
      await portfolioApi.create(payload)
      Toast.success('创建成功')
    }
    modalVisible.value = false
    await fetchProjects(true)
  } catch {
    Toast.error(isEditing ? '更新失败，请重试' : '创建失败，请重试')
  } finally {
    saving.value = false
  }
}

function deleteProject(project: Project) {
  if (!project.slug) return
  Dialog.warning({
    title: '删除项目',
    description: `确定删除「${project.title || project.slug}」吗？此操作不可恢复。`,
    confirmType: 'danger',
    confirmText: '删除',
    cancelText: '取消',
    onConfirm: async () => {
      await portfolioApi.delete(project.slug)
      Toast.success('删除成功')
      await fetchProjects(true)
    },
  })
}

function resetFilters() {
  searchKeyword.value = ''
  searchTag.value = ''
  clearFilters()
}

function submitSearch() {
  search(searchKeyword.value, searchTag.value)
}

function filterByTag(tag: string) {
  searchTag.value = tag
  submitSearch()
}

function canSync(project: Project) {
  try {
    const url = new URL(project.repoUrl || '')
    return ['github.com', 'gitee.com'].includes(url.hostname) && url.protocol === 'https:'
  } catch {
    return false
  }
}

function syncTime(value: string) {
  const date = new Date(value)
  return Number.isNaN(date.getTime()) ? '时间未知' : date.toLocaleString('zh-CN')
}

async function syncRepository(project: Project) {
  if (syncing.value.has(project.slug)) return
  syncing.value.add(project.slug)
  delete syncErrors.value[project.slug]
  try {
    await portfolioApi.syncRepository(project.slug)
    Toast.success('仓库数据已同步，手工编辑的内容已保留')
    await fetchProjects(true)
  } catch (cause) {
    syncErrors.value[project.slug] = repositoryErrorMessage(cause)
  } finally {
    syncing.value.delete(project.slug)
  }
}

async function handleImported(project: Project) {
  await fetchProjects(true)
  openEditModal(project)
}

function handleRouteToFront() {
  window.open('/portfolio', '_blank', 'noopener,noreferrer')
}

function preventCloseWhileSaving(event: KeyboardEvent) {
  if (saving.value && event.key === 'Escape') event.stopImmediatePropagation()
}

onMounted(fetchOptions)
</script>

<template>
  <VPageHeader title="作品管理">
    <template #icon>
      <RiCodeBoxLine />
    </template>
    <template #actions>
      <VSpace>
        <button type="button" class="portfolio-header-action-button" @click="handleRouteToFront">
          <RiExternalLinkLine />
          <span>查看前台</span>
        </button>
        <VButton
 v-permission="['plugin:portfolio:project:manage']"
 color="neutral" variant="solid"
 size="sm"
 @click="importVisible = true"
 >
          从仓库导入
        </VButton>
        <VButton
 v-permission="['plugin:portfolio:project:manage']"
 color="primary"
 size="sm"
 class="portfolio-header-primary-button"
 @click="openCreateModal"
 >
          <template #icon>
            <RiAddLine />
          </template>
          新增项目
        </VButton>
      </VSpace>
    </template>
  </VPageHeader>

  <div class="portfolio-manager-container">
    <div v-if="optionsError" class="portfolio-options-error" role="alert">
      分类选项加载失败。
      <VButton color="neutral" variant="solid" size="sm" :loading="optionsLoading" @click="fetchOptions"
 >重试</VButton
      >
    </div>
    <!-- 状态页签 -->
    <div class="portfolio-status-tabs">
      <button
        v-for="option in statusOptions"
        :key="option.value"
        type="button"
        class="status-tab-item"
        :aria-pressed="filters.status === option.value"
        :class="{ active: filters.status === option.value }"
        @click="filters.status = option.value"
      >
        {{ option.label }}
      </button>
    </div>

    <VCard class="portfolio-project-card" :body-class="['!p-0']">
      <template #header>
        <div class="portfolio-toolbar">
          <div class="toolbar-left">
            <div class="search-input-wrapper">
              <RiSearchLine class="search-icon" />
              <input
                v-model="searchKeyword"
                type="text"
                placeholder="搜索项目..."
                aria-label="搜索项目"
                @keyup.enter="submitSearch"
              />
            </div>
          </div>
          <div class="toolbar-right">
            <VSpace spacing="lg">
              <div class="filter-dropdown-group">
                <div class="filter-select-wrapper">
                  <RiFilter3Line class="filter-icon" />
                  <select v-model="filters.platform" aria-label="筛选平台">
                    <option value="">所有平台</option>
                    <option v-for="item in platformOptions" :key="item.value" :value="item.value">
                      {{ item.label }}
                    </option>
                  </select>
                </div>
                <div class="filter-select-wrapper">
                  <select v-model="filters.type" aria-label="筛选类型">
                    <option value="">所有类型</option>
                    <option v-for="item in typeOptions" :key="item.value" :value="item.value">
                      {{ item.label }}
                    </option>
                  </select>
                </div>
              </div>

              <div class="view-mode-switcher">
                <button
                  :class="{ active: viewMode === 'grid' }"
                  class="view-mode-button"
                  title="网格视图"
                  @click="viewMode = 'grid'"
                >
                  <RiGridFill />
                </button>
                <button
                  :class="{ active: viewMode === 'list' }"
                  class="view-mode-button"
                  title="列表视图"
                  @click="viewMode = 'list'"
                >
                  <RiListCheck />
                </button>
              </div>

              <button
                type="button"
                class="toolbar-icon-button is-refresh"
                title="刷新数据"
                aria-label="刷新项目列表"
                @click="fetchProjects()"
              >
                <RiRefreshLine :class="{ 'animate-spin': loading }" />
              </button>
            </VSpace>
          </div>
        </div>
        <div class="portfolio-extra-filters">
          <div class="search-input-wrapper">
            <input
              v-model="searchTag"
              aria-label="筛选标签或技术栈"
              placeholder="标签或技术栈"
              @keyup.enter="submitSearch"
            />
          </div>
          <VButton color="neutral" variant="outline" class="portfolio-filter-button" @click="submitSearch"
 >搜索</VButton
          >
          <div class="filter-select-wrapper">
            <select v-model="filters.featured" aria-label="筛选推荐项目">
              <option value="">全部推荐状态</option>
              <option value="true">已推荐</option>
              <option value="false">未推荐</option>
            </select>
          </div>
          <div class="filter-select-wrapper">
            <select v-model="filters.sort" aria-label="项目排序">
              <option value="">默认排序</option>
              <option value="metadata.creationTimestamp,desc">最新创建</option>
              <option value="metadata.creationTimestamp,asc">最早创建</option>
            </select>
          </div>
          <VButton color="neutral" variant="outline" class="portfolio-filter-button" @click="resetFilters"
 >重置筛选</VButton
          >
        </div>
      </template>

      <div class="portfolio-content-area">
        <VLoading v-if="loading" class="py-20" />

        <VEmpty v-else-if="listError" title="加载失败" :message="listError">
          <template #actions>
            <VButton color="neutral" variant="solid" @click="fetchProjects()">重试</VButton>
          </template>
        </VEmpty>

        <VEmpty
          v-else-if="isEmpty"
          title="空空如也"
          message="没有找到匹配的项目，试着换个搜索词或筛选条件。"
        >
          <template #actions>
            <VButton color="neutral" variant="solid" @click="resetFilters">清空筛选</VButton>
          </template>
        </VEmpty>

        <div v-else :class="['project-view', `view-${viewMode}`]">
          <div
            v-for="project in projects"
            :key="project.slug"
            :class="['project-item-card', statusClass(project.status)]"
          >
            <!-- 封面图区域 -->
            <div class="project-cover-box">
              <img
                v-if="project.cover"
                :src="project.cover"
                :alt="project.title"
                class="project-cover-img"
              />
              <div v-else class="project-cover-fallback">
                <RiCodeBoxLine />
              </div>
              <div v-if="project.featured && viewMode === 'grid'" class="project-featured-tag">
                推荐
              </div>
              <div class="project-item-overlay">
                <div class="project-overlay-actions">
                  <button
                    type="button"
                    v-permission="['plugin:portfolio:project:manage']"
                    class="project-overlay-action is-edit"
                    :aria-label="`编辑 ${project.title || '项目'}`"
                    @click="openEditModal(project)"
                  >
                    <RiEditLine />
                    <span>编辑</span>
                  </button>
                  <button
                    type="button"
                    v-permission="['plugin:portfolio:project:manage']"
                    class="project-overlay-action is-danger"
                    :aria-label="`删除 ${project.title || '项目'}`"
                    @click="deleteProject(project)"
                  >
                    <RiDeleteBinLine />
                    <span>删除</span>
                  </button>
                </div>
              </div>
            </div>

            <!-- 信息区域 -->
            <div class="project-info-box">
              <div class="project-info-header">
                <div class="project-title-line">
                  <div class="project-title-group">
                    <h3 class="project-title" :title="project.title">{{ project.title }}</h3>
                    <span v-if="viewMode === 'list' && project.slug" class="project-slug">
                      /{{ project.slug }}
                    </span>
                  </div>
                  <div v-if="viewMode === 'list'" class="project-list-badges">
                    <span :class="['project-status-badge', statusClass(project.status)]">
                      <span class="status-badge-dot"></span>
                      {{ statusLabel(project.status) }}
                    </span>
                    <span v-if="project.featured" class="project-featured-badge">推荐</span>
                  </div>
                  <span v-else :class="['status-dot', statusClass(project.status)]"></span>
                </div>
                <p class="project-summary" :title="project.summary">
                  {{ project.summary || '暂无简介' }}
                </p>
              </div>

              <div v-if="canSync(project) || project.repository" class="project-repository-meta">
                <div v-if="project.repository" class="repository-statistics">
                  <span>★ {{ project.repository.stars ?? 0 }}</span>
                  <span>Forks {{ project.repository.forks ?? 0 }}</span>
                  <span v-if="project.repository.language">{{ project.repository.language }}</span>
                  <span v-if="project.repository.archived">已归档仓库</span>
                </div>
                <div class="repository-sync-row">
                  <span :title="project.repository?.syncedAt">{{
                    project.repository?.syncedAt
                      ? '同步于 ' + syncTime(project.repository.syncedAt)
                      : '尚未同步仓库数据'
                  }}</span>
                  <VButton
 v-if="canSync(project)"
 v-permission="['plugin:portfolio:project:manage']"
 color="neutral" variant="solid"
 size="sm"
 :loading="syncing.has(project.slug)"
 :disabled="syncing.has(project.slug)"
 @click="syncRepository(project)"
 >同步</VButton
                  >
                </div>
                <p v-if="syncErrors[project.slug]" class="repository-sync-error" role="alert">
                  {{ syncErrors[project.slug] }}
                </p>
              </div>
              <div v-if="viewMode === 'grid'" class="project-info-footer">
                <div class="project-meta-line">
                  <span class="meta-tag">{{ optionLabel(platformOptions, project.platform) }}</span>
                  <span class="meta-divider">·</span>
                  <span class="meta-tag">{{ optionLabel(typeOptions, project.type) }}</span>
                </div>
                <div v-if="project.techStacks?.length" class="project-stacks">
                  <button
                    v-for="stack in project.techStacks.slice(0, 3)"
                    :key="stack"
                    type="button"
                    class="stack-filter"
                    :aria-label="`筛选技术栈 ${stack}`"
                    @click="filterByTag(stack)"
                  >
                    {{ stack }}
                  </button>
                  <span v-if="project.techStacks.length > 3" class="more-stacks">...</span>
                </div>
              </div>

              <div v-else class="project-list-detail-panel">
                <div class="project-list-meta-grid">
                  <div class="project-list-meta-block">
                    <span class="project-list-meta-label">平台</span>
                    <span class="project-list-pill is-platform">
                      {{ optionLabel(platformOptions, project.platform) }}
                    </span>
                  </div>
                  <div class="project-list-meta-block">
                    <span class="project-list-meta-label">分类</span>
                    <span class="project-list-pill is-type">
                      {{ optionLabel(typeOptions, project.type) }}
                    </span>
                  </div>
                  <div class="project-list-meta-block">
                    <span class="project-list-meta-label">来源</span>
                    <span class="project-list-source">
                      <RiGithubFill v-if="isGithubRepository(project)" />
                      {{ repositoryLabel(project) }}
                    </span>
                  </div>
                  <div class="project-list-meta-block">
                    <span class="project-list-meta-label">优先级</span>
                    <span class="project-list-priority">{{ project.priority ?? 0 }}</span>
                  </div>
                </div>

                <div
                  v-if="project.techStacks?.length || project.tags?.length"
                  class="project-list-chip-rows"
                >
                  <div v-if="project.techStacks?.length" class="project-list-chip-row">
                    <span class="project-list-chip-label">技术栈</span>
                    <div class="project-list-chips">
                      <button
                        v-for="stack in project.techStacks.slice(0, 5)"
                        :key="stack"
                        class="project-list-chip is-stack"
                        type="button"
                        :aria-label="`筛选 ${stack}`"
                        @click="filterByTag(stack)"
                      >
                        {{ stack }}
                      </button>
                      <span v-if="project.techStacks.length > 5" class="project-list-chip is-more">
                        +{{ project.techStacks.length - 5 }}
                      </span>
                    </div>
                  </div>
                  <div v-if="project.tags?.length" class="project-list-chip-row">
                    <span class="project-list-chip-label">标签</span>
                    <div class="project-list-chips">
                      <button
                        v-for="tag in project.tags.slice(0, 5)"
                        :key="tag"
                        class="project-list-chip is-tag"
                        type="button"
                        :aria-label="`筛选 ${tag}`"
                        @click="filterByTag(tag)"
                      >
                        {{ tag }}
                      </button>
                      <span v-if="project.tags.length > 5" class="project-list-chip is-more">
                        +{{ project.tags.length - 5 }}
                      </span>
                    </div>
                  </div>
                </div>
              </div>
            </div>

            <!-- 列表视图下的操作按钮 -->
            <div v-if="viewMode === 'list'" class="project-list-actions">
              <a
                v-if="projectExternalUrl(project)"
                :href="projectExternalUrl(project)"
                class="project-list-action-button is-link"
                target="_blank"
                rel="noopener noreferrer"
              >
                <RiExternalLinkLine />
                访问
              </a>
              <button
                type="button"
                v-permission="['plugin:portfolio:project:manage']"
                class="project-list-action-button is-edit"
                @click="openEditModal(project)"
              >
                <RiEditLine />
                编辑
              </button>
              <button
                type="button"
                v-permission="['plugin:portfolio:project:manage']"
                class="project-list-action-button is-danger"
                @click="deleteProject(project)"
              >
                <RiDeleteBinLine />
                删除
              </button>
            </div>
          </div>
        </div>
      </div>

      <template #footer>
        <VPagination
          v-model:page="page"
          v-model:size="size"
          :total="total"
          :size-options="[12, 24, 48, 96]"
        />
      </template>
    </VCard>
  </div>

  <VModal
    :visible="modalVisible"
    :layer-closable="!saving"
    @keyup.capture="preventCloseWhileSaving"
    @update:visible="
      (visible) => {
        if (!saving) modalVisible = visible
      }
    "
    :title="editing ? '编辑项目' : '新增项目'"
    :width="860"
    :mount-to-body="true"
  >
    <template #header>
      <div class="portfolio-modal-header">
        <strong>{{ editing ? '编辑项目' : '新增项目' }}</strong>
        <VButton color="neutral" variant="solid" size="sm" :disabled="saving" @click="modalVisible = false"
 >关闭</VButton
        >
      </div>
    </template>
    <fieldset class="portfolio-admin-form" :disabled="saving">
      <!-- 基本信息 -->
      <div class="portfolio-admin-form-section">
        <h3 class="section-title">核心信息</h3>
        <div class="section-grid">
          <label class="is-required">
            <span>项目标题</span>
            <input
              v-model="form.title"
              class="portfolio-admin-input"
              placeholder="例如：Halo Portfolio"
            />
          </label>
          <label class="is-required">
            <span>Slug (唯一标识)</span>
            <input
              v-model="form.slug"
              class="portfolio-admin-input"
              placeholder="例如：halo-portfolio"
              :disabled="editing"
            />
          </label>
          <label class="portfolio-admin-form-wide">
            <span>项目摘要</span>
            <textarea
              v-model="form.summary"
              class="portfolio-admin-textarea"
              rows="2"
              placeholder="一句话说明这个项目解决什么问题"
            />
          </label>
          <label class="portfolio-admin-form-wide">
            <span>详情内容 (Markdown)</span>
            <textarea
              v-model="form.content"
              class="portfolio-admin-textarea is-content"
              rows="5"
              placeholder="支持 Markdown，前台详情页会渲染排版内容"
            />
          </label>
        </div>
      </div>

      <!-- 展示与分类 -->
      <div class="portfolio-admin-form-section">
        <h3 class="section-title">展示与分类</h3>
        <div class="section-grid">
          <label class="portfolio-admin-form-wide">
            <span>封面地址</span>
            <div class="portfolio-admin-cover-field">
              <div class="portfolio-admin-cover-preview">
                <img v-if="form.cover" :src="form.cover" alt="封面预览" />
                <RiCodeBoxLine v-else />
              </div>
              <div class="portfolio-admin-cover-control">
                <input
                  v-model="form.cover"
                  class="portfolio-admin-input"
                  placeholder="https://example.com/cover.png"
                />
                <div class="portfolio-admin-cover-actions">
                  <VButton color="neutral" variant="solid" size="sm" @click="coverPickerVisible = true">
                    <template #icon>
                      <RiImageAddLine />
                    </template>
                    从附件选择
                  </VButton>
                  <VButton
 v-if="form.cover"
 color="neutral" variant="outline"
 size="sm"
 class="portfolio-admin-cover-clear"
 @click="form.cover = ''"
 >
                    清空
                  </VButton>
                </div>
              </div>
            </div>
          </label>
          <label>
            <span>平台</span>
            <select v-model="form.platform" class="portfolio-admin-select">
              <option v-if="optionsLoading" value="">加载中...</option>
              <option v-for="item in platformOptions" :key="item.value" :value="item.value">
                {{ item.label }}
              </option>
            </select>
          </label>
          <label>
            <span>类型</span>
            <select v-model="form.type" class="portfolio-admin-select">
              <option v-if="optionsLoading" value="">加载中...</option>
              <option v-for="item in typeOptions" :key="item.value" :value="item.value">
                {{ item.label }}
              </option>
            </select>
          </label>
          <label>
            <span>状态</span>
            <select v-model="form.status" class="portfolio-admin-select">
              <option v-for="item in editStatusOptions" :key="item.value" :value="item.value">
                {{ item.label }}
              </option>
            </select>
          </label>
          <label>
            <span>排序优先级</span>
            <input v-model.number="form.priority" class="portfolio-admin-input" type="number" />
          </label>
          <label class="portfolio-admin-form-wide">
            <span>技术栈 (英文逗号分隔)</span>
            <input
              v-model="techStacksText"
              class="portfolio-admin-input"
              placeholder="Java, Vue, Halo"
            />
          </label>
          <label class="portfolio-admin-form-wide">
            <span>标签 (英文逗号分隔)</span>
            <input v-model="tagsText" class="portfolio-admin-input" placeholder="开源, 插件" />
          </label>
        </div>
      </div>

      <!-- 链接与同步 -->
      <div class="portfolio-admin-form-section">
        <h3 class="section-title">链接与同步</h3>
        <div class="section-grid">
          <label>
            <span>演示地址</span>
            <input v-model="form.demoUrl" class="portfolio-admin-input" placeholder="https://..." />
          </label>
          <label>
            <span>文档地址</span>
            <input v-model="form.docsUrl" class="portfolio-admin-input" placeholder="https://..." />
          </label>
          <label class="portfolio-admin-form-wide">
            <span>代码仓库</span>
            <input
              v-model="form.repoUrl"
              class="portfolio-admin-input"
              placeholder="https://github.com/username/repo"
            />
          </label>
          <label>
            <span>仓库所有者</span>
            <input
              v-model="form.repoOwner"
              class="portfolio-admin-input"
              placeholder="例如：halo-dev"
            />
          </label>
          <label>
            <span>仓库名称</span>
            <input
              v-model="form.repoName"
              class="portfolio-admin-input"
              placeholder="例如：halo-portfolio"
            />
          </label>
        </div>
      </div>

      <!-- 附加选项 -->
      <div class="portfolio-admin-form-section is-last">
        <div class="portfolio-admin-checkbox-group">
          <label class="portfolio-admin-checkbox">
            <input v-model="form.featured" type="checkbox" />
            <div class="checkbox-content">
              <span class="checkbox-label">推荐展示</span>
              <span class="checkbox-desc">勾选后该项目将在首页“推荐”位置优先展示。</span>
            </div>
          </label>
        </div>
      </div>
    </fieldset>
    <template #footer>
      <div class="portfolio-admin-modal-actions">
        <VButton color="neutral" variant="solid" :disabled="saving" @click="modalVisible = false">
          <span class="portfolio-admin-button-content">取消</span>
        </VButton>
        <VButton
 v-permission="['plugin:portfolio:project:manage']"
 color="primary"
 :loading="saving"
 :disabled="saving"
 @click="submitForm"
 >
          <span class="portfolio-admin-button-content">保存</span>
        </VButton>
      </div>
    </template>
  </VModal>

  <RepositoryImportModal
    v-if="importVisible"
    @close="importVisible = false"
    @imported="handleImported"
  />

  <AttachmentSelectorModal
    v-if="coverPickerVisible"
    :accepts="['image/*']"
    :min="1"
    :max="1"
    @close="coverPickerVisible = false"
    @select="handleCoverSelect"
  />
</template>

<style scoped lang="scss">
.portfolio-modal-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  width: 100%;
}
.portfolio-extra-filters {
  display: flex;
  flex: 1 1 100%;
  flex-wrap: wrap;
  gap: 0.5rem;
  padding: 0 1.25rem 1rem;
  align-items: center;
}
.portfolio-project-card :deep(.card-header) {
  flex-wrap: wrap;
}
.portfolio-extra-filters .search-input-wrapper {
  max-width: 220px;
}
.portfolio-filter-button {
  height: 2.25rem;
  padding: 0 0.875rem;
  border-radius: var(--portfolio-radius-sm);
  font-size: 0.875rem;
}
.portfolio-options-error {
  display: flex;
  gap: 0.5rem;
  align-items: center;
  margin-bottom: 1rem;
  color: var(--ui-color-danger);
}
.project-repository-meta {
  margin-top: 0.75rem;
  font-size: 0.75rem;
  color: var(--ui-color-foreground-muted);
}
.repository-statistics,
.repository-sync-row {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 0.625rem;
}
.repository-sync-row {
  margin-top: 0.5rem;
  justify-content: space-between;
}
.repository-sync-error {
  color: var(--ui-color-danger);
  margin-top: 0.5rem;
}
.stack-filter {
  border: none;
  border-radius: 4px;
  background: color-mix(in oklab, var(--ui-color-info) 12%, transparent);
  padding: 2px 6px;
  font: inherit;
  cursor: pointer;
}
button.project-list-chip {
  cursor: pointer;
}
fieldset.portfolio-admin-form {
  border: none;
  margin: 0;
  padding: 0;
  min-width: 0;
}

.portfolio-header-action-button {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 0.375rem;
  height: 2rem;
  padding: 0 0.75rem;
  border: 1px solid var(--ui-color-info);
  border-radius: 6px;
  background: linear-gradient(180deg, color-mix(in oklab, var(--ui-color-surface) 98%, transparent), color-mix(in oklab, var(--ui-color-surface-subtle) 96%, transparent)), var(--ui-color-surface);
  color: var(--ui-color-info);
  cursor: pointer;
  font-size: 0.8125rem;
  font-weight: 600;
  line-height: 1;
  box-shadow:
    0 1px 2px color-mix(in oklab, var(--ui-color-info) 5%, transparent),
    inset 0 1px 0 color-mix(in oklab, var(--ui-color-surface) 76%, transparent);
  transition:
    border-color 0.18s ease,
    background-color 0.18s ease,
    box-shadow 0.18s ease,
    color 0.18s ease,
    transform 0.18s ease;

  svg {
    width: 0.875rem;
    height: 0.875rem;
    color: var(--ui-color-info);
  }

  &:hover {
    border-color: color-mix(in srgb, var(--halo-primary-color, var(--ui-color-info)), var(--ui-color-info) 58%);
    background: var(--ui-color-surface);
    color: var(--ui-color-info);
    box-shadow:
      0 6px 14px color-mix(in oklab, var(--ui-color-foreground) 8%, transparent),
      0 0 0 2px color-mix(in srgb, var(--halo-primary-color, var(--ui-color-info)), transparent 88%);

    svg {
      color: var(--halo-primary-color, var(--ui-color-info));
    }
  }

  &:active {
    transform: translateY(1px);
    box-shadow:
      0 1px 2px color-mix(in oklab, var(--ui-color-info) 6%, transparent),
      inset 0 1px 0 color-mix(in oklab, var(--ui-color-surface) 70%, transparent);
  }

  &:focus-visible {
    outline: none;
    border-color: var(--halo-primary-color, var(--ui-color-info));
    box-shadow: 0 0 0 3px color-mix(in srgb, var(--halo-primary-color, var(--ui-color-info)), transparent 82%);
  }
}

.portfolio-header-primary-button {
  height: 2rem;
  border-radius: 6px;
  font-weight: 600;
  box-shadow:
    0 6px 14px color-mix(in srgb, var(--halo-primary-color, var(--ui-color-info)), transparent 82%),
    inset 0 1px 0 color-mix(in oklab, var(--ui-color-surface) 22%, transparent);
}

.portfolio-manager-container {
  --portfolio-primary: var(--halo-primary-color, var(--ui-color-info));
  --portfolio-ink: var(--ui-color-foreground);
  --portfolio-muted: var(--ui-color-foreground-muted);
  --portfolio-subtle: var(--ui-color-foreground-subtle);
  --portfolio-line: var(--ui-color-border);
  --portfolio-soft: var(--ui-color-surface-subtle);
  --portfolio-bg: var(--ui-color-surface);
  --portfolio-focus: color-mix(in srgb, var(--portfolio-primary), transparent 84%);
  --portfolio-success: var(--ui-color-success);
  --portfolio-warning: var(--ui-color-warning);
  --portfolio-archived: var(--ui-color-foreground-muted);
  --portfolio-danger: var(--ui-color-danger);

  --portfolio-radius-sm: 6px;
  --portfolio-radius-md: 10px;
  --portfolio-radius-lg: 14px;

  --portfolio-shadow-sm: 0 1px 2px color-mix(in oklab, var(--ui-color-info) 6%, transparent);
  --portfolio-shadow-md: 0 4px 12px color-mix(in oklab, var(--ui-color-info) 8%, transparent);

  display: flex;
  flex-direction: column;
  padding: 1rem 1.5rem;
  background-color: var(--portfolio-bg);
  min-height: 100%;
}

/* 状态页签 */
.portfolio-status-tabs {
  display: flex;
  gap: 1.5rem;
  margin-bottom: 1.25rem;
  border-bottom: 1px solid var(--portfolio-line);
}

.status-tab-item {
  border: none;
  background: transparent;
  position: relative;
  padding: 0.75rem 0.25rem;
  color: var(--portfolio-muted);
  font-size: 0.9375rem;
  font-weight: 500;
  cursor: pointer;
  transition: color 0.2s;

  &:hover {
    color: var(--portfolio-ink);
  }

  &.active {
    color: var(--portfolio-ink);
    font-weight: 600;

    &::after {
      content: '';
      position: absolute;
      bottom: -1px;
      left: 0;
      width: 100%;
      height: 2px;
      background-color: var(--portfolio-primary);
      border-radius: 2px 2px 0 0;
    }
  }
}

/* 工具栏 */
.portfolio-toolbar {
  display: flex;
  flex: 1 1 100%;
  flex-wrap: wrap;
  justify-content: space-between;
  align-items: center;
  gap: 1rem;
  width: 100%;
  box-sizing: border-box;
  padding: 1rem 1.25rem;
  background: transparent;
}

.toolbar-left {
  flex: 1;
  min-width: 240px;
}

.search-input-wrapper {
  display: flex;
  align-items: center;
  background: var(--ui-color-surface);
  border: 1px solid var(--portfolio-line);
  border-radius: var(--portfolio-radius-sm);
  padding: 0 0.75rem;
  height: 2.25rem;
  width: 100%;
  max-width: 320px;
  transition: border-color 0.2s;

  &:focus-within {
    border-color: var(--portfolio-primary);
  }

  .search-icon {
    color: var(--portfolio-subtle);
    margin-right: 0.5rem;
  }

  input {
    border: none;
    outline: none;
    width: 100%;
    font-size: 0.875rem;
    color: var(--portfolio-ink);

    &::placeholder {
      color: var(--portfolio-subtle);
    }
  }
}

.toolbar-right {
  display: flex;
  align-items: center;
}

.filter-dropdown-group {
  display: flex;
  flex-wrap: wrap;
  gap: 0.5rem;
}

.filter-select-wrapper {
  display: flex;
  align-items: center;
  background: var(--ui-color-surface);
  border: 1px solid var(--portfolio-line);
  border-radius: var(--portfolio-radius-sm);
  height: 2.25rem;
  padding: 0 0.5rem;
  transition: border-color 0.2s;

  &:hover {
    border-color: var(--portfolio-subtle);
  }

  .filter-icon {
    color: var(--portfolio-subtle);
    margin-right: 0.25rem;
  }

  select {
    border: none;
    outline: none;
    background: transparent;
    font-size: 0.875rem;
    color: var(--portfolio-ink);
    cursor: pointer;
    appearance: none;
    padding-right: 0.25rem;
  }
}

.view-mode-switcher {
  display: flex;
  gap: 0.375rem;

  .view-mode-button {
    display: flex;
    align-items: center;
    justify-content: center;
    width: 2.125rem;
    height: 2rem;
    border: 1px solid var(--portfolio-line);
    border-radius: var(--portfolio-radius-sm);
    background: var(--ui-color-surface);
    color: var(--portfolio-subtle);
    cursor: pointer;
    transition:
      border-color 0.18s ease,
      color 0.18s ease,
      background-color 0.18s ease,
      box-shadow 0.18s ease;

    &:hover {
      border-color: var(--ui-color-info);
      color: var(--portfolio-ink);
    }

    &.active {
      border-color: var(--portfolio-primary);
      background: color-mix(in oklab, var(--ui-color-info) 12%, transparent);
      color: var(--portfolio-ink);
      box-shadow: 0 0 0 2px color-mix(in srgb, var(--portfolio-primary), transparent 86%);
    }
  }
}

.toolbar-icon-button {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 2.125rem;
  height: 2rem;
  border: 1px solid var(--portfolio-line);
  border-radius: var(--portfolio-radius-sm);
  background: var(--ui-color-surface);
  color: var(--ui-color-foreground-muted);
  cursor: pointer;
  box-shadow:
    0 1px 2px color-mix(in oklab, var(--ui-color-info) 4%, transparent),
    inset 0 1px 0 color-mix(in oklab, var(--ui-color-surface) 74%, transparent);
  transition:
    border-color 0.18s ease,
    background-color 0.18s ease,
    box-shadow 0.18s ease,
    color 0.18s ease,
    transform 0.18s ease;

  svg {
    width: 0.875rem;
    height: 0.875rem;
  }

  &:hover {
    border-color: color-mix(in srgb, var(--portfolio-primary), var(--ui-color-info) 68%);
    background: color-mix(in oklab, var(--ui-color-info) 12%, transparent);
    color: var(--portfolio-primary);
    box-shadow:
      0 4px 10px color-mix(in oklab, var(--ui-color-info) 8%, transparent),
      0 0 0 2px color-mix(in srgb, var(--portfolio-primary), transparent 88%);
  }

  &:active {
    transform: translateY(1px);
    box-shadow:
      0 1px 2px color-mix(in oklab, var(--ui-color-info) 5%, transparent),
      inset 0 1px 0 color-mix(in oklab, var(--ui-color-surface) 70%, transparent);
  }

  &:focus-visible {
    outline: none;
    border-color: var(--portfolio-primary);
    box-shadow: 0 0 0 3px var(--portfolio-focus);
  }
}

/* 内容区 */
.portfolio-content-area {
  padding: 1.5rem;
  background: var(--ui-color-surface);
}

/* 视图模式: 网格 (Grid) */
.project-view.view-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(280px, 1fr));
  gap: 1.5rem;
}

/* 视图模式: 列表 (List) */
.project-view.view-list {
  display: grid;
  gap: 0.875rem;

  .project-item-card {
    position: relative;
    display: grid;
    grid-template-columns: 4.75rem minmax(0, 1fr) 7.5rem;
    align-items: stretch;
    gap: 1rem;
    overflow: hidden;
    padding: 1rem;
    border: 1px solid color-mix(in oklab, var(--ui-color-info) 12%, transparent);
    border-radius: var(--portfolio-radius-md);
    background: linear-gradient(180deg, color-mix(in oklab, var(--ui-color-surface) 96%, transparent), color-mix(in oklab, var(--ui-color-surface-subtle) 92%, transparent)), var(--ui-color-surface);
    box-shadow: 0 1px 2px color-mix(in oklab, var(--ui-color-info) 4%, transparent);

    &::before {
      position: absolute;
      top: 0;
      bottom: 0;
      left: 0;
      width: 3px;
      background: var(--portfolio-warning);
      content: '';
    }

    &.status-published::before {
      background: var(--portfolio-success);
    }

    &.status-archived::before {
      background: var(--portfolio-archived);
    }

    &:last-child {
      border-bottom: none;
    }

    &:hover {
      border-color: color-mix(in srgb, var(--portfolio-primary), color-mix(in oklab, var(--ui-color-info) 12%, transparent) 74%);
      background:
        linear-gradient(180deg, color-mix(in oklab, var(--ui-color-surface) 98%, transparent), color-mix(in oklab, var(--ui-color-info) 12%, transparent)), var(--ui-color-surface);
      transform: none;
      box-shadow:
        0 10px 24px color-mix(in oklab, var(--ui-color-info) 8%, transparent),
        0 1px 2px color-mix(in oklab, var(--ui-color-info) 4%, transparent);
    }

    .project-cover-box {
      width: 4.75rem;
      aspect-ratio: 1;
      border-radius: var(--portfolio-radius-sm);
      align-self: start;
      border: 1px solid color-mix(in oklab, var(--ui-color-info) 12%, transparent);
      box-shadow: inset 0 1px 0 color-mix(in oklab, var(--ui-color-surface) 72%, transparent);
    }

    .project-item-overlay {
      display: none;
    }

    .project-info-box {
      display: grid;
      gap: 0.875rem;
      min-width: 0;
      padding: 0.0625rem 0;
    }

    .project-info-header {
      display: grid;
      gap: 0.4rem;
      min-width: 0;
    }

    .project-title-line {
      align-items: flex-start;
      gap: 0.75rem;
    }

    .project-summary {
      min-height: 0;
      max-width: 72ch;
      -webkit-line-clamp: 2;
    }
  }
}

/* 卡片通用样式 */
.project-item-card {
  display: flex;
  flex-direction: column;
  background: var(--ui-color-surface);
  border: 1px solid var(--portfolio-line);
  border-radius: var(--portfolio-radius-md);
  overflow: hidden;
  transition:
    transform 0.2s,
    box-shadow 0.2s;

  &:hover {
    transform: translateY(-2px);
    box-shadow: var(--portfolio-shadow-md);

    .project-item-overlay {
      opacity: 1;
      pointer-events: auto;
    }

    .project-overlay-actions {
      opacity: 1;
      transform: translateY(0) scale(1);
    }
  }
}

.project-cover-box {
  position: relative;
  aspect-ratio: 16 / 10;
  background: var(--portfolio-soft);
  overflow: hidden;
  border-bottom: 1px solid var(--portfolio-line);
}

.project-cover-img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  transition:
    filter 0.28s ease,
    transform 0.4s;
}

.project-view.view-grid .project-item-card:hover .project-cover-img {
  filter: saturate(0.96) brightness(0.82);
  transform: scale(1.05);
}

.project-cover-fallback {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 100%;
  height: 100%;
  color: var(--portfolio-subtle);
  font-size: 2rem;
}

.project-featured-tag {
  position: absolute;
  top: 0.75rem;
  left: 0.75rem;
  background: color-mix(in oklab, var(--ui-color-foreground) 60%, transparent);
  color: var(--ui-color-primary-foreground);
  padding: 2px 8px;
  border-radius: 4px;
  font-size: 0.75rem;
  font-weight: 500;
  backdrop-filter: blur(4px);
}

.project-item-overlay {
  position: absolute;
  inset: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 1rem;
  background:
    radial-gradient(circle at 50% 35%, color-mix(in oklab, var(--ui-color-foreground) 18%, transparent), color-mix(in oklab, var(--ui-color-foreground) 62%, transparent)),
    linear-gradient(180deg, color-mix(in oklab, var(--ui-color-foreground) 8%, transparent), color-mix(in oklab, var(--ui-color-foreground) 44%, transparent));
  opacity: 0;
  pointer-events: none;
  transition: opacity 0.22s ease;
  backdrop-filter: blur(2px) saturate(112%);
}

.project-cover-box:focus-within {
  .project-item-overlay {
    opacity: 1;
    pointer-events: auto;
  }

  .project-overlay-actions {
    opacity: 1;
    transform: translateY(0) scale(1);
  }
}

.project-overlay-actions {
  display: flex;
  gap: 0.5rem;
  padding: 0.45rem;
  border: 1px solid color-mix(in oklab, var(--ui-color-surface) 24%, transparent);
  border-radius: var(--portfolio-radius-md);
  background: color-mix(in oklab, var(--ui-color-foreground) 58%, transparent);
  box-shadow:
    0 14px 32px color-mix(in oklab, var(--ui-color-foreground) 28%, transparent),
    inset 0 1px 0 color-mix(in oklab, var(--ui-color-surface) 20%, transparent);
  opacity: 0;
  transform: translateY(0.5rem) scale(0.98);
  transition:
    opacity 0.22s ease,
    transform 0.22s ease;
}

.project-overlay-action {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 0.375rem;
  min-width: 4.875rem;
  height: 2.125rem;
  padding: 0 0.75rem;
  border: 1px solid color-mix(in oklab, var(--ui-color-surface) 28%, transparent);
  border-radius: var(--portfolio-radius-sm);
  background: color-mix(in oklab, var(--ui-color-surface) 92%, transparent);
  color: var(--ui-color-info);
  cursor: pointer;
  font-size: 0.8125rem;
  font-weight: 600;
  line-height: 1;
  box-shadow:
    0 1px 2px color-mix(in oklab, var(--ui-color-foreground) 10%, transparent),
    inset 0 1px 0 color-mix(in oklab, var(--ui-color-surface) 75%, transparent);
  transition:
    background-color 0.18s ease,
    border-color 0.18s ease,
    color 0.18s ease,
    transform 0.18s ease,
    box-shadow 0.18s ease;

  svg {
    width: 0.875rem;
    height: 0.875rem;
    flex-shrink: 0;
  }

  &:hover {
    border-color: color-mix(in oklab, var(--ui-color-surface) 66%, transparent);
    background: var(--ui-color-surface);
    color: var(--ui-color-info);
    transform: translateY(-1px);
    box-shadow:
      0 8px 18px color-mix(in oklab, var(--ui-color-foreground) 18%, transparent),
      inset 0 1px 0 color-mix(in oklab, var(--ui-color-surface) 82%, transparent);
  }

  &:active {
    transform: translateY(0);
    box-shadow:
      0 1px 2px color-mix(in oklab, var(--ui-color-foreground) 14%, transparent),
      inset 0 1px 0 color-mix(in oklab, var(--ui-color-surface) 65%, transparent);
  }

  &:focus-visible {
    outline: none;
    border-color: var(--ui-color-surface);
    box-shadow:
      0 0 0 3px color-mix(in oklab, var(--ui-color-surface) 38%, transparent),
      0 0 0 5px color-mix(in srgb, var(--portfolio-primary), transparent 30%);
  }

  &.is-edit {
    color: var(--ui-color-info);
  }

  &.is-danger {
    color: var(--ui-color-danger);

    &:hover {
      border-color: color-mix(in oklab, var(--ui-color-danger) 12%, transparent);
      background: color-mix(in oklab, var(--ui-color-danger) 12%, transparent);
      color: var(--ui-color-danger);
    }
  }
}

.project-info-box {
  padding: 1.25rem;
  display: flex;
  flex-direction: column;
  gap: 0.75rem;
}

.project-title-line {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.5rem;
}

.project-title-group {
  display: flex;
  flex: 1 1 auto;
  flex-wrap: wrap;
  align-items: baseline;
  gap: 0.35rem 0.5rem;
  min-width: 0;
}

.project-title {
  margin: 0;
  font-size: 1rem;
  font-weight: 600;
  color: var(--portfolio-ink);
  min-width: 0;
  max-width: 100%;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.project-slug {
  overflow: hidden;
  max-width: min(22rem, 100%);
  color: var(--ui-color-foreground-muted);
  font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
  font-size: 0.75rem;
  font-weight: 500;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.status-dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  flex-shrink: 0;

  &.status-published {
    background-color: var(--portfolio-success);
  }
  &.status-draft {
    background-color: var(--portfolio-warning);
  }
  &.status-archived {
    background-color: var(--portfolio-archived);
  }
}

.project-list-badges {
  display: flex;
  flex-wrap: wrap;
  justify-content: flex-end;
  gap: 0.375rem;
  flex-shrink: 0;
}

.project-status-badge,
.project-featured-badge {
  display: inline-flex;
  align-items: center;
  gap: 0.35rem;
  height: 1.5rem;
  padding: 0 0.5rem;
  border: 1px solid transparent;
  border-radius: var(--portfolio-radius-sm);
  font-size: 0.75rem;
  font-weight: 600;
  line-height: 1;
  white-space: nowrap;
}

.project-status-badge {
  color: var(--ui-color-warning);
  background: color-mix(in oklab, var(--ui-color-warning) 12%, transparent);
  border-color: var(--ui-color-warning);

  &.status-published {
    color: var(--ui-color-success);
    background: color-mix(in oklab, var(--ui-color-success) 12%, transparent);
    border-color: var(--ui-color-success);
  }

  &.status-archived {
    color: var(--ui-color-info);
    background: color-mix(in oklab, var(--ui-color-info) 12%, transparent);
    border-color: var(--ui-color-info);
  }
}

.status-badge-dot {
  width: 0.425rem;
  height: 0.425rem;
  border-radius: 999px;
  background: var(--portfolio-warning);
  box-shadow: 0 0 0 2px color-mix(in oklab, var(--ui-color-warning) 14%, transparent);
}

.project-status-badge.status-published .status-badge-dot {
  background: var(--portfolio-success);
  box-shadow: 0 0 0 2px color-mix(in oklab, var(--ui-color-success) 14%, transparent);
}

.project-status-badge.status-archived .status-badge-dot {
  background: var(--portfolio-archived);
  box-shadow: 0 0 0 2px color-mix(in oklab, var(--ui-color-foreground-muted) 14%, transparent);
}

.project-featured-badge {
  color: var(--ui-color-danger);
  background: color-mix(in oklab, var(--ui-color-warning) 12%, transparent);
  border-color: color-mix(in oklab, var(--ui-color-warning) 12%, transparent);
}

.project-summary {
  margin: 0;
  font-size: 0.875rem;
  color: var(--ui-color-info);
  line-height: 1.6;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
  min-height: 2.8rem;
}

.project-meta-line {
  display: flex;
  align-items: center;
  gap: 0.5rem;
  font-size: 0.75rem;
  color: var(--portfolio-muted);
}

.meta-divider {
  color: var(--portfolio-line);
}

.project-stacks {
  display: flex;
  flex-wrap: wrap;
  gap: 0.375rem;
  margin-top: 0.25rem;

  span {
    background: var(--portfolio-soft);
    color: var(--portfolio-muted);
    font-size: 0.6875rem;
    padding: 2px 6px;
    border-radius: 4px;
    border: 1px solid var(--portfolio-line);
    white-space: nowrap;

    &.more-stacks {
      background: transparent;
      border: none;
      padding: 2px 0;
    }
  }
}

.project-list-detail-panel {
  display: grid;
  gap: 0.75rem;
  min-width: 0;
}

.project-list-meta-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  overflow: hidden;
  border: 1px solid color-mix(in oklab, var(--ui-color-info) 12%, transparent);
  border-radius: var(--portfolio-radius-sm);
  background: var(--ui-color-surface-subtle);
}

.project-list-meta-block {
  display: grid;
  gap: 0.325rem;
  min-width: 0;
  padding: 0.625rem 0.75rem;
  border-right: 1px solid color-mix(in oklab, var(--ui-color-info) 12%, transparent);

  &:last-child {
    border-right: 0;
  }
}

.project-list-meta-label,
.project-list-chip-label {
  color: var(--ui-color-foreground-muted);
  font-size: 0.6875rem;
  font-weight: 600;
  line-height: 1;
}

.project-list-pill,
.project-list-source,
.project-list-priority {
  display: inline-flex;
  align-items: center;
  width: fit-content;
  max-width: 100%;
  min-height: 1.5rem;
  min-width: 0;
  overflow: hidden;
  border-radius: 5px;
  font-size: 0.75rem;
  font-weight: 600;
  line-height: 1;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.project-list-pill {
  padding: 0 0.5rem;
  border: 1px solid var(--ui-color-info);
  color: var(--ui-color-info);
  background: color-mix(in oklab, var(--ui-color-info) 12%, transparent);

  &.is-type {
    border-color: color-mix(in oklab, var(--ui-color-info) 12%, transparent);
    color: var(--ui-color-info);
    background: color-mix(in oklab, var(--ui-color-info) 12%, transparent);
  }
}

.project-list-source {
  gap: 0.35rem;
  color: var(--ui-color-info);

  svg {
    width: 0.875rem;
    height: 0.875rem;
    color: var(--ui-color-foreground);
  }
}

.project-list-priority {
  color: var(--ui-color-info);
  font-variant-numeric: tabular-nums;
}

.project-list-chip-rows {
  display: grid;
  gap: 0.5rem;
}

.project-list-chip-row {
  display: grid;
  grid-template-columns: 3rem minmax(0, 1fr);
  align-items: start;
  gap: 0.625rem;
}

.project-list-chips {
  display: flex;
  flex-wrap: wrap;
  gap: 0.375rem;
  min-width: 0;
}

.project-list-chip {
  display: inline-flex;
  align-items: center;
  max-width: 11rem;
  min-height: 1.375rem;
  overflow: hidden;
  padding: 0 0.45rem;
  border: 1px solid color-mix(in oklab, var(--ui-color-info) 12%, transparent);
  border-radius: 5px;
  background: var(--ui-color-surface);
  color: var(--ui-color-info);
  font-size: 0.6875rem;
  font-weight: 500;
  line-height: 1;
  text-overflow: ellipsis;
  white-space: nowrap;

  &.is-stack {
    border-color: var(--ui-color-info);
    color: var(--ui-color-info);
    background: color-mix(in oklab, var(--ui-color-info) 12%, transparent);
  }

  &.is-tag {
    border-color: color-mix(in oklab, var(--ui-color-success) 12%, transparent);
    color: var(--ui-color-success);
    background: color-mix(in oklab, var(--ui-color-success) 12%, transparent);
  }

  &.is-more {
    border-color: var(--ui-color-info);
    color: var(--ui-color-foreground-muted);
    background: var(--ui-color-surface-subtle);
  }
}

.project-list-actions {
  display: grid;
  align-content: start;
  gap: 0.5rem;
  min-width: 7.5rem;
}

.project-list-action-button {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 0.4rem;
  width: 100%;
  height: 2.125rem;
  padding: 0 0.75rem;
  border: 1px solid var(--ui-color-info);
  border-radius: var(--portfolio-radius-sm);
  background: var(--ui-color-surface);
  color: var(--ui-color-info);
  cursor: pointer;
  font-size: 0.8125rem;
  font-weight: 600;
  line-height: 1;
  text-decoration: none;
  box-shadow: none;
  transition:
    border-color 0.18s ease,
    background-color 0.18s ease,
    color 0.18s ease,
    transform 0.18s ease;

  svg {
    width: 0.875rem;
    height: 0.875rem;
    flex-shrink: 0;
  }

  &:hover {
    border-color: var(--ui-color-foreground-subtle);
    background: var(--ui-color-surface-subtle);
    color: var(--ui-color-info);
  }

  &:active {
    transform: translateY(1px);
  }

  &:focus-visible {
    outline: none;
    box-shadow: 0 0 0 3px var(--portfolio-focus);
  }

  &.is-link {
    border-color: var(--ui-color-info);
    color: var(--ui-color-info);
    background: color-mix(in oklab, var(--ui-color-info) 12%, transparent);

    &:hover {
      border-color: var(--ui-color-primary);
      background: color-mix(in oklab, var(--ui-color-info) 12%, transparent);
      color: var(--ui-color-info);
    }
  }

  &.is-edit {
    border-color: color-mix(in oklab, var(--ui-color-info) 12%, transparent);
    color: var(--ui-color-info);
    background: color-mix(in oklab, var(--ui-color-info) 12%, transparent);

    &:hover {
      border-color: var(--ui-color-info);
      background: color-mix(in oklab, var(--ui-color-info) 12%, transparent);
      color: var(--ui-color-info);
    }
  }

  &.is-danger {
    border-color: color-mix(in oklab, var(--ui-color-danger) 12%, transparent);
    color: var(--portfolio-danger);
    background: color-mix(in oklab, var(--ui-color-danger) 12%, transparent);

    &:hover {
      border-color: var(--ui-color-danger);
      background: color-mix(in oklab, var(--ui-color-danger) 12%, transparent);
      color: var(--ui-color-danger);
    }
  }
}

/* Modal Form Styles */
.portfolio-admin-form {
  --portfolio-primary: var(--halo-primary-color, var(--ui-color-info));
  --portfolio-ink: var(--ui-color-foreground);
  --portfolio-muted: var(--ui-color-foreground-muted);
  --portfolio-subtle: var(--ui-color-foreground-subtle);
  --portfolio-line: var(--ui-color-border);
  --portfolio-soft: var(--ui-color-surface-subtle);
  --portfolio-panel: var(--ui-color-surface);
  --portfolio-focus: color-mix(in srgb, var(--portfolio-primary), transparent 84%);
  --portfolio-radius-sm: 6px;
  --portfolio-radius-md: 10px;

  display: flex;
  flex-direction: column;
  gap: 1rem;
  padding: 0.25rem 0.25rem 0;
  color: var(--portfolio-ink);
}

.portfolio-admin-form-section {
  display: flex;
  flex-direction: column;
  gap: 0.875rem;
  padding: 1rem;
  border: 1px solid color-mix(in oklab, var(--ui-color-info) 12%, transparent);
  border-radius: var(--portfolio-radius-md);
  background: color-mix(in oklab, var(--ui-color-info) 12%, transparent);

  &.is-last {
    padding: 0;
    border: 0;
    background: transparent;
  }
}

.section-title {
  display: flex;
  align-items: center;
  gap: 0.5rem;
  margin: 0;
  font-size: 0.9375rem;
  font-weight: 600;
  color: var(--portfolio-ink);

  &::before {
    width: 3px;
    height: 1rem;
    border-radius: 999px;
    background: var(--portfolio-primary);
    content: '';
  }
}

.section-grid {
  display: grid;
  grid-template-columns: repeat(2, 1fr);
  gap: 1rem;

  label {
    display: flex;
    flex-direction: column;
    gap: 0.5rem;
    min-width: 0;
    font-size: 0.8125rem;
    color: var(--portfolio-ink);
    font-weight: 600;

    &.is-required span::after {
      content: ' *';
      color: var(--ui-color-danger);
    }

    > span {
      line-height: 1.25;
    }
  }
}

.portfolio-admin-form-wide {
  grid-column: 1 / -1;
}

.portfolio-admin-cover-field {
  display: grid;
  grid-template-columns: 7rem minmax(0, 1fr);
  gap: 0.875rem;
  align-items: start;
}

.portfolio-admin-cover-preview {
  display: grid;
  place-items: center;
  width: 7rem;
  aspect-ratio: 16 / 10;
  overflow: hidden;
  border: 1px solid var(--portfolio-line);
  border-radius: var(--portfolio-radius-md);
  background: linear-gradient(180deg, var(--ui-color-surface-subtle) 0%, color-mix(in oklab, var(--ui-color-info) 12%, transparent) 100%);
  color: var(--portfolio-subtle);
  box-shadow: inset 0 1px 0 color-mix(in oklab, var(--ui-color-surface) 80%, transparent);

  img {
    width: 100%;
    height: 100%;
    object-fit: cover;
  }

  svg {
    width: 1.5rem;
    height: 1.5rem;
  }
}

.portfolio-admin-cover-control {
  display: grid;
  gap: 0.625rem;
}

.portfolio-admin-cover-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 0.5rem;
}

.portfolio-admin-cover-clear {
  border-color: var(--ui-color-info) !important;
  background: var(--ui-color-surface) !important;
  color: var(--ui-color-foreground-secondary) !important;
  box-shadow:
    0 1px 2px color-mix(in oklab, var(--ui-color-info) 5%, transparent),
    inset 0 1px 0 color-mix(in oklab, var(--ui-color-surface) 70%, transparent);

  &:hover {
    border-color: var(--ui-color-foreground-subtle) !important;
    background: var(--ui-color-surface-subtle) !important;
    color: var(--ui-color-info) !important;
  }

  &:active {
    transform: translateY(1px);
  }
}

.portfolio-admin-input,
.portfolio-admin-select,
.portfolio-admin-textarea {
  width: 100%;
  border: 1px solid var(--portfolio-line);
  border-radius: var(--portfolio-radius-sm);
  background: var(--portfolio-panel);
  color: var(--portfolio-ink);
  font-size: 0.875rem;
  line-height: 1.5;
  outline: none;
  box-shadow:
    0 1px 2px color-mix(in oklab, var(--ui-color-info) 5%, transparent),
    inset 0 1px 0 color-mix(in oklab, var(--ui-color-surface) 70%, transparent);
  transition:
    border-color 0.18s ease,
    box-shadow 0.18s ease,
    background-color 0.18s ease;

  &::placeholder {
    color: var(--ui-color-info);
  }

  &:hover {
    border-color: var(--ui-color-foreground-subtle);
  }

  &:focus {
    border-color: var(--portfolio-primary);
    background: var(--ui-color-surface);
    box-shadow:
      0 0 0 3px var(--portfolio-focus),
      0 1px 2px color-mix(in oklab, var(--ui-color-info) 5%, transparent);
  }

  &:disabled {
    border-color: color-mix(in oklab, var(--ui-color-info) 12%, transparent);
    background: color-mix(in oklab, var(--ui-color-info) 12%, transparent);
    color: var(--ui-color-foreground-subtle);
    cursor: not-allowed;
  }
}

.portfolio-admin-input,
.portfolio-admin-select {
  height: 2.5rem;
  padding: 0 0.75rem;
}

.portfolio-admin-select {
  cursor: pointer;
}

.portfolio-admin-textarea {
  padding: 0.625rem 0.75rem;
  resize: vertical;
  min-height: 5rem;

  &.is-content {
    min-height: 8.5rem;
    font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, monospace;
    font-size: 0.8125rem;
  }
}

.portfolio-admin-checkbox {
  display: flex;
  align-items: flex-start;
  gap: 0.75rem;
  padding: 0.875rem 1rem;
  border: 1px solid color-mix(in oklab, var(--ui-color-info) 12%, transparent);
  border-radius: var(--portfolio-radius-md);
  background: var(--ui-color-surface);
  cursor: pointer;
  transition:
    border-color 0.18s ease,
    background-color 0.18s ease;

  &:hover {
    border-color: var(--portfolio-line);
    background: color-mix(in oklab, var(--ui-color-info) 12%, transparent);
  }

  input[type='checkbox'] {
    margin-top: 0.25rem;
    cursor: pointer;
    accent-color: var(--portfolio-primary);
  }

  .checkbox-content {
    display: flex;
    flex-direction: column;
  }

  .checkbox-label {
    font-weight: 500;
    font-size: 0.875rem;
    color: var(--portfolio-ink);
  }

  .checkbox-desc {
    font-size: 0.75rem;
    color: var(--portfolio-muted);
    margin-top: 0.25rem;
  }
}

.portfolio-project-card :deep(.card__header) {
  padding: 0;
  border-bottom: 1px solid var(--portfolio-line);
  border-radius: var(--portfolio-radius-md) var(--portfolio-radius-md) 0 0;
  background:
    linear-gradient(180deg, color-mix(in oklab, var(--ui-color-surface-subtle) 98%, transparent), color-mix(in oklab, var(--ui-color-info) 12%, transparent)), var(--ui-color-surface-subtle);
  box-shadow: inset 0 1px 0 color-mix(in oklab, var(--ui-color-surface) 72%, transparent);
}

.portfolio-project-card :deep(.card__footer) {
  padding: 1rem 1.25rem;
  border-top: 1px solid var(--portfolio-line);
  background: var(--ui-color-surface);
}

:deep(.modal-footer) {
  padding: 1rem 1.25rem;
}

.portfolio-admin-modal-actions {
  display: flex;
  justify-content: flex-end;
  align-items: center;
  gap: 0.875rem;
  width: 100%;
}

.portfolio-admin-modal-actions :deep(.btn) {
  min-width: 4.875rem;
  height: 2.5rem;
}

.portfolio-admin-modal-actions :deep(.btn-secondary) {
  background: var(--ui-color-surface);
}

.portfolio-admin-modal-actions :deep(.btn-primary) {
  box-shadow:
    0 1px 2px color-mix(in oklab, var(--ui-color-info) 8%, transparent),
    inset 0 1px 0 color-mix(in oklab, var(--ui-color-surface) 20%, transparent);
}

@media (max-width: 768px) {
  .portfolio-manager-container {
    padding: 0.75rem;
  }

  .toolbar-left,
  .toolbar-right {
    width: 100%;
  }

  .search-input-wrapper {
    max-width: none;
  }

  .filter-dropdown-group {
    width: 100%;
  }

  .filter-select-wrapper {
    flex: 1 1 0;
  }

  .project-view.view-list {
    .project-item-card {
      grid-template-columns: 4rem minmax(0, 1fr);
      gap: 0.875rem;
      padding: 0.875rem;

      .project-cover-box {
        width: 4rem;
      }
    }
  }

  .project-list-actions {
    grid-column: 1 / -1;
    grid-template-columns: repeat(3, minmax(0, 1fr));
    min-width: 0;
  }

  .project-list-meta-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .project-list-meta-block:nth-child(2n) {
    border-right: 0;
  }

  .section-grid {
    grid-template-columns: 1fr;
  }

  .portfolio-admin-cover-field {
    grid-template-columns: 1fr;
  }

  .portfolio-admin-cover-preview {
    width: 100%;
  }
}

@media (max-width: 520px) {
  .project-view.view-list {
    .project-item-card {
      grid-template-columns: 1fr;
    }

    .project-cover-box {
      width: 100% !important;
      aspect-ratio: 16 / 9;
    }
  }

  .project-title-line,
  .project-list-badges {
    justify-content: flex-start;
  }

  .project-list-meta-grid,
  .project-list-actions {
    grid-template-columns: 1fr;
  }

  .project-list-meta-block {
    border-right: 0;
    border-bottom: 1px solid color-mix(in oklab, var(--ui-color-info) 12%, transparent);

    &:last-child {
      border-bottom: 0;
    }
  }

  .project-list-chip-row {
    grid-template-columns: 1fr;
  }
}
</style>
