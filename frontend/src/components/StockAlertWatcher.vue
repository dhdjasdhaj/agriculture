<template>
  <el-dialog v-model="visible" width="470px" align-center append-to-body :close-on-click-modal="false" class="stock-alert-dialog" @closed="next">
    <template #header>
      <div class="sa-head"><span class="sa-dot"></span><strong>库存预警</strong><el-tag size="small" :type="tagType" effect="light">{{levelText}}</el-tag><span v-if="queue.length" class="sa-rest">还有 {{ queue.length }} 条待查看</span></div>
    </template>
    <div v-if="current" class="sa-body">
      <h3>{{ current.roomName }} · {{ current.grainName }}</h3>
      <p class="sa-detail">{{ current.detail }}</p>
      <dl>
        <div><dt>所属粮库</dt><dd>{{ current.nodeName || '-' }}</dd></div>
        <div><dt>告警编号</dt><dd>{{ current.code }}</dd></div>
        <div><dt>触发时间</dt><dd>{{ fmt(current.alarmTime) }}</dd></div>
        <div><dt>处理建议</dt><dd>{{ current.suggestion }}</dd></div>
      </dl>
    </div>
    <template #footer>
      <el-button @click="visible = false">知道了</el-button>
      <el-button type="primary" @click="go">去库存台账</el-button>
    </template>
  </el-dialog>
</template>

<script setup>
import { onBeforeUnmount, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import api from '../api/client'

const STORAGE_KEY = 'grain_stock_alert_seen'
const router = useRouter()
const visible = ref(false)
const current = ref(null)
const queue = ref([])
const levelText = ref('')
const tagType = ref('warning')
let timer

const LEVEL = {
  CRITICAL: ['Ⅰ级 · 特别重大', 'danger'],
  HIGH: ['Ⅱ级 · 重大', 'warning'],
  MEDIUM: ['Ⅲ级 · 较大', 'warning'],
  LOW: ['Ⅳ级 · 一般', 'info']
}

function seen() {
  try { return new Set(JSON.parse(localStorage.getItem(STORAGE_KEY) || '[]')) } catch { return new Set() }
}

function mark(codes) {
  const set = seen()
  codes.forEach((c) => set.add(c))
  // 只保留最近 300 条，避免本地存储无限增长
  localStorage.setItem(STORAGE_KEY, JSON.stringify([...set].slice(-300)))
}

function fmt(value) {
  return value ? String(value).replace('T', ' ').slice(0, 19) : '-'
}

function next() {
  const item = queue.value.shift()
  if (!item) {
    visible.value = false
    current.value = null
    return
  }
  current.value = item
  const [text, type] = LEVEL[item.level] || LEVEL.MEDIUM
  levelText.value = text
  tagType.value = type
  visible.value = true
}

async function poll() {
  try {
    const rows = await api.get('/alerts', { params: { riskType: 'WAREHOUSE_STOCK', status: 'NEW' } })
    if (!Array.isArray(rows) || !rows.length) return
    const known = seen()
    const fresh = rows.filter((r) => r.code && !known.has(r.code)).slice(0, 5)
    if (!fresh.length) return
    // 先登记再展示，保证每条告警只弹一次
    mark(fresh.map((r) => r.code))
    queue.value.push(...fresh)
    if (!visible.value) next()
  } catch {
    // 轮询失败不打扰用户，下一轮重试
  }
}

function go() {
  const target = current.value
  queue.value = []
  visible.value = false
  router.push({ path: '/warehouse/inventory', query: { roomId: target?.roomId, grainId: target?.grainId } })
}

onMounted(() => {
  poll()
  timer = setInterval(poll, 15000)
})
onBeforeUnmount(() => clearInterval(timer))
</script>

<style scoped>
.sa-head{display:flex;align-items:center;gap:9px}
.sa-head strong{font-size:15px;color:#2d4250}
.sa-dot{width:9px;height:9px;border-radius:50%;background:#e0773f;box-shadow:0 0 0 4px rgba(224,119,63,.14);flex-shrink:0}
.sa-rest{margin-left:auto;font-size:12px;color:#8b9aa7}
.sa-body h3{margin:2px 0 12px;font-size:19px;color:#22333d;font-weight:600}
.sa-detail{margin:0 0 16px;padding:12px 14px;border-radius:6px;background:#fdf6f0;border-left:3px solid #e0773f;color:#6b5344;font-size:13px;line-height:1.75}
.sa-body dl{margin:0;display:grid;gap:9px}
.sa-body dl>div{display:grid;grid-template-columns:76px 1fr;gap:10px;font-size:12.5px;line-height:1.7}
.sa-body dt{color:#8b9aa7}
.sa-body dd{margin:0;color:#3c4f5b}
.sa-tip{margin:14px 0 0;font-size:12px;color:#8b9aa7}
</style>
