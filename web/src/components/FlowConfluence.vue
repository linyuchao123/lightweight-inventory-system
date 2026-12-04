<script setup lang="ts">
import { computed, ref } from 'vue'

export interface FlowSource {
  label: string
  value: number
  note: string
  detail: string
  direction: 'IN' | 'OUT'
  approved: boolean
}

export interface FlowTarget {
  label: string
  value: number
  note: string
  direction: 'IN' | 'OUT'
}

const props = defineProps<{
  sources: FlowSource[]
  targets: FlowTarget[]
}>()

const graphic = ref<HTMLElement | null>(null)
const activeSource = ref<number | null>(null)

const TOTAL_LINES = 72
const HEIGHT = 300
const GATE_X = 660
const MERGE_X = 830
const IN_CENTER = 94
const OUT_CENTER = 206

/** 确定性抖动：不用 Math.random，避免每次渲染线条位置跳动。 */
function noise(seed: number): number {
  const x = Math.sin(seed * 12.9898 + 78.233) * 43758.5453
  return x - Math.floor(x)
}

function centerOf(source: FlowSource): number {
  return source.direction === 'IN' ? IN_CENTER : OUT_CENTER
}

interface FlowGroup extends FlowSource {
  count: number
  index: number
  center: number
}

/** 固定总线数保证密度；每组先保底 8 条，其余按真实数值占比分配。 */
const groups = computed<FlowGroup[]>(() => {
  const values = props.sources.map((source) => Math.max(0, source.value))
  const sum = values.reduce((total, value) => total + value, 0)
  const base = 8
  const pool = Math.max(0, TOTAL_LINES - base * values.length)
  const weights = sum > 0
    ? values.map((value) => value / sum)
    : values.map(() => 1 / Math.max(1, values.length))
  const counts = weights.map((weight) => base + Math.round(pool * weight))
  const diff = TOTAL_LINES - counts.reduce((total, count) => total + count, 0)
  if (counts.length > 0) counts[0] += diff
  return props.sources.map((source, index) => ({
    ...source,
    count: counts[index],
    index,
    center: centerOf(source),
  }))
})

/** 组的分配打散到全高，同色线交织着汇向各自的方向中心，才有「汇流」感。 */
const assignment = computed(() => {
  const list: number[] = []
  groups.value.forEach((group, index) => {
    for (let k = 0; k < group.count; k++) list.push(index)
  })
  return list
})

interface FlowLine {
  d: string
  sourceIndex: number
  direction: 'IN' | 'OUT'
  approved: boolean
  y0: number
  gateY: number
  endY: number
  width: number
  index: number
}

const lines = computed<FlowLine[]>(() => {
  const result: FlowLine[] = []
  const assigned = assignment.value
  const seen = new Map<number, number>()
  for (let index = 0; index < TOTAL_LINES; index++) {
    const sourceIndex = assigned[(index * 37) % Math.max(1, assigned.length)] ?? 0
    const group = groups.value[sourceIndex]
    const k = seen.get(sourceIndex) ?? 0
    seen.set(sourceIndex, k + 1)
    const t = group && group.count > 1 ? k / (group.count - 1) : 0.5
    // 起始点铺满整个画布高度，而非挤在几条窄带里
    const y0 = 14 + (index / (TOTAL_LINES - 1)) * (HEIGHT - 28) + (noise(index + 1) - 0.5) * 5
    const wave = (noise(index + 91) - 0.5) * 20
    const c1x = 120 + noise(index + 171) * 70
    const c2x = 330 + noise(index + 251) * 90
    const direction = group?.direction ?? 'IN'
    const approved = group?.approved ?? false
    const center = group?.center ?? IN_CENTER
    // 草稿不改库存余额，在闸门左侧保持自身高度并渐隐；已审核单据才穿过闸门。
    const gateY = approved
      ? center + (t - 0.5) * 40
      : y0 + (noise(index + 333) - 0.5) * 12
    const endY = approved ? center + (t - 0.5) * 14 : gateY
    // 前段就开始缓慢靠拢，避免线在闸门处突然折成一个尖角。
    const midY = y0 + (gateY - y0) * 0.45
    const head = `M 0 ${y0.toFixed(1)} `
      + `C ${c1x.toFixed(1)} ${(y0 + wave).toFixed(1)}, ${c2x.toFixed(1)} ${(midY - wave * 0.2).toFixed(1)}, 520 ${midY.toFixed(1)} `
    const d = approved
      ? head
        + `C 585 ${(midY + (gateY - midY) * 0.4).toFixed(1)}, 622 ${(gateY - (gateY - midY) * 0.12).toFixed(1)}, ${GATE_X} ${gateY.toFixed(1)} `
        + `C 730 ${gateY.toFixed(1)}, 775 ${endY.toFixed(1)}, ${MERGE_X} ${endY.toFixed(1)}`
      : head
        + `C 585 ${(midY + (gateY - midY) * 0.5).toFixed(1)}, 620 ${gateY.toFixed(1)}, ${GATE_X + 6} ${gateY.toFixed(1)}`
    result.push({
      d, sourceIndex, direction, approved, y0, gateY, endY,
      width: 0.65 + noise(index + 7) * 0.4, index,
    })
  }
  return result
})

/** 流动光点：只有穿过闸门的已审核单据才「流动」。 */
const sparks = computed(() => lines.value
  .filter((line, i) => line.approved && i % 3 === 0)
  .map((line) => ({
    ...line,
    duration: 7 + noise(line.index + 41) * 4,
    delay: -noise(line.index + 61) * 12,
  })))

/** 闸门之后按方向汇成两股实心带，各自流向一个终点。 */
const ribbons = computed(() => ([
  { direction: 'IN' as const, center: IN_CENTER },
  { direction: 'OUT' as const, center: OUT_CENTER },
]).map(({ direction, center }) => {
  const d = `M ${GATE_X} ${center - 17} `
    + `C 730 ${center - 15}, 778 ${center - 5}, ${MERGE_X} ${center - 5} `
    + `L ${MERGE_X} ${center + 5} `
    + `C 778 ${center + 5}, 730 ${center + 15}, ${GATE_X} ${center + 17} Z`
  return { d, direction, center }
}))

const ribbonFlows = computed(() => ribbons.value.map((ribbon, i) => ({
  d: `M ${GATE_X} ${ribbon.center} C 730 ${ribbon.center}, 778 ${ribbon.center}, ${MERGE_X} ${ribbon.center}`,
  duration: 2.4 + i * 0.5,
})))

/** 稀疏的方向短划，像台账里的小箭头。 */
const ticks = computed(() => Array.from({ length: 22 }, (_, i) => ({
  x: 90 + noise(i + 301) * 420,
  y: 16 + noise(i + 601) * (HEIGHT - 32),
})))

function focus(index: number | null): void {
  activeSource.value = index
}

interface Tip {
  x: number
  y: number
  flip: boolean
  title: string
  meta: string
  detail: string
  direction: 'IN' | 'OUT'
}
const tip = ref<Tip | null>(null)

/** 近似求某条线在横坐标 x 处的高度，用于把鼠标位置映射到最近的业务来源。 */
function yAt(line: FlowLine, x: number): number {
  const midY = line.y0 + (line.gateY - line.y0) * 0.45
  if (x <= 520) return line.y0 + (midY - line.y0) * (x / 520)
  if (x <= GATE_X) return midY + (line.gateY - midY) * ((x - 520) / (GATE_X - 520))
  return line.gateY + (line.endY - line.gateY) * Math.min(1, (x - GATE_X) / (MERGE_X - GATE_X))
}

function onMove(event: MouseEvent): void {
  const el = graphic.value
  if (!el) return
  const rect = el.getBoundingClientRect()
  const x = ((event.clientX - rect.left) / rect.width) * 1000
  const y = ((event.clientY - rect.top) / rect.height) * HEIGHT
  let best = -1
  let bestDist = Infinity
  for (const line of lines.value) {
    if (!line.approved && x > GATE_X + 10) continue
    const dist = Math.abs(yAt(line, x) - y)
    if (dist < bestDist) { bestDist = dist; best = line.sourceIndex }
  }
  if (best < 0 || bestDist > 24) {
    tip.value = null
    activeSource.value = null
    return
  }
  const source = props.sources[best]
  activeSource.value = best
  tip.value = {
    x: event.clientX - rect.left,
    y: event.clientY - rect.top,
    flip: event.clientX - rect.left > rect.width - 210,
    title: source.label,
    meta: `${source.value} 条 · ${source.note}`,
    detail: source.detail,
    direction: source.direction,
  }
}

function onLeave(): void {
  tip.value = null
  activeSource.value = null
}
</script>

<template>
  <section class="flow" aria-label="单据汇流示意">
    <div class="flow-head">
      <h2>一进一出，各归其流。</h2>
      <p>采购入库单与销售出库单经审核后，分别汇入各自的库存流水。</p>
    </div>

    <div ref="graphic" class="flow-graphic"
         @mousemove="onMove" @mouseleave="onLeave">
      <svg class="flow-svg" :viewBox="`0 0 1000 ${HEIGHT}`" preserveAspectRatio="none"
           role="img" aria-hidden="true">
        <defs>
          <linearGradient id="draft-in" gradientUnits="userSpaceOnUse" x1="0" y1="0" :x2="GATE_X" y2="0">
            <stop offset="0" stop-color="#cddcd1" stop-opacity="1" />
            <stop offset=".68" stop-color="#cddcd1" stop-opacity=".8" />
            <stop offset="1" stop-color="#cddcd1" stop-opacity="0" />
          </linearGradient>
          <linearGradient id="draft-out" gradientUnits="userSpaceOnUse" x1="0" y1="0" :x2="GATE_X" y2="0">
            <stop offset="0" stop-color="#e7d8c9" stop-opacity="1" />
            <stop offset=".68" stop-color="#e7d8c9" stop-opacity=".8" />
            <stop offset="1" stop-color="#e7d8c9" stop-opacity="0" />
          </linearGradient>
          <linearGradient id="ribbon-in" gradientUnits="userSpaceOnUse" :x1="GATE_X" y1="0" :x2="MERGE_X" y2="0">
            <stop offset="0" stop-color="#1e5a43" stop-opacity=".34" />
            <stop offset="1" stop-color="#1e5a43" stop-opacity=".92" />
          </linearGradient>
          <linearGradient id="ribbon-out" gradientUnits="userSpaceOnUse" :x1="GATE_X" y1="0" :x2="MERGE_X" y2="0">
            <stop offset="0" stop-color="#a45f38" stop-opacity=".34" />
            <stop offset="1" stop-color="#a45f38" stop-opacity=".92" />
          </linearGradient>
        </defs>

        <g class="lines">
          <path v-for="line in lines" :key="line.index"
                class="flow-line" :class="[
                  line.direction === 'IN' ? 'in' : 'out',
                  line.approved ? 'approved' : 'draft',
                  {
                    lit: activeSource === line.sourceIndex,
                    dim: activeSource !== null && activeSource !== line.sourceIndex,
                  },
                ]"
                :d="line.d" :stroke-width="line.width" pathLength="1"
                :stroke="line.approved ? undefined : (line.direction === 'IN' ? 'url(#draft-in)' : 'url(#draft-out)')"
                :style="{ '--i': line.index }" vector-effect="non-scaling-stroke" />
        </g>

        <g class="sparks">
          <path v-for="spark in sparks" :key="`spark-${spark.index}`"
                class="flow-spark" :class="[
                  spark.direction === 'IN' ? 'in' : 'out',
                  {
                    lit: activeSource === spark.sourceIndex,
                    dim: activeSource !== null && activeSource !== spark.sourceIndex,
                  },
                ]"
                :d="spark.d" stroke-width="1.7" pathLength="1"
                :style="{
                  '--dur': `${spark.duration.toFixed(2)}s`,
                  '--delay': `${spark.delay.toFixed(2)}s`,
                }" vector-effect="non-scaling-stroke" />
        </g>

        <g class="ticks">
          <path v-for="(tick, i) in ticks" :key="i"
                :d="`M ${tick.x.toFixed(1)} ${tick.y.toFixed(1)} l 7 0`" />
        </g>

        <line class="gate" :x1="GATE_X" y1="8" :x2="GATE_X" :y2="HEIGHT - 8" />

        <g class="ribbons">
          <path v-for="ribbon in ribbons" :key="ribbon.direction"
                :class="ribbon.direction === 'IN' ? 'in' : 'out'" :d="ribbon.d" />
        </g>
        <g class="ribbon-flows">
          <path v-for="(flow, i) in ribbonFlows" :key="`rf-${i}`" class="ribbon-flow"
                :class="i === 0 ? 'in' : 'out'" :d="flow.d" pathLength="1"
                :style="{ '--dur': `${flow.duration.toFixed(2)}s` }"
                vector-effect="non-scaling-stroke" />
        </g>
        <path v-for="ribbon in ribbons" :key="`trunk-${ribbon.direction}`"
              class="trunk" :class="ribbon.direction === 'IN' ? 'in' : 'out'"
              :d="`M ${MERGE_X} ${ribbon.center - 5} L 846 ${ribbon.center - 5} L 846 ${ribbon.center + 5} L ${MERGE_X} ${ribbon.center + 5} Z`" />
      </svg>

      <div class="flow-nodes">
        <div v-for="target in targets" :key="target.label" class="flow-node"
             :class="target.direction === 'IN' ? 'in' : 'out'"
             tabindex="0"
             @focus="focus(target.direction === 'IN' ? 1 : 3)"
             @blur="focus(null)">
          <span class="node-mark" aria-hidden="true">{{ target.direction === 'IN' ? '入' : '出' }}</span>
          <strong class="node-value num">{{ target.value }}</strong>
          <span class="node-label">{{ target.label }}</span>
          <span class="node-note">{{ target.note }}</span>
        </div>
      </div>

      <div v-if="tip" class="flow-tip" :class="[tip.direction === 'IN' ? 'in' : 'out', { flip: tip.flip }]"
           :style="{ left: `${tip.x}px`, top: `${tip.y}px` }" role="status">
        <span class="tip-title">{{ tip.title }}</span>
        <span class="tip-meta num">{{ tip.meta }}</span>
        <span class="tip-detail">{{ tip.detail }}</span>
      </div>
    </div>

    <div class="flow-stats">
      <div v-for="(source, index) in sources" :key="source.label" class="flow-stat"
           :class="[source.direction === 'IN' ? 'in' : 'out', { split: index === 2, active: activeSource === index }]"
           tabindex="0"
           @mouseenter="focus(index)" @mouseleave="focus(null)"
           @focus="focus(index)" @blur="focus(null)">
        <span class="stat-label">{{ source.label }}</span>
        <strong class="stat-value num">{{ source.value }}</strong>
        <span class="stat-note">{{ source.note }}</span>
      </div>
    </div>

    <p class="flow-legend">
      <span class="legend-item in">入库方向</span>
      <span class="legend-item out">出库方向</span>
      <span class="legend-note">虚线为审核；草稿未汇入流水，数字按当前账号可见范围统计。</span>
    </p>
  </section>
</template>

<style scoped>
.flow {
  border: 1px solid var(--line);
  border-radius: var(--r-card);
  background: var(--surface);
  padding: 28px 32px 18px;
  margin-bottom: 40px;
}

.flow-head { margin-bottom: 4px; }
.flow-head h2 {
  margin: 0 0 6px;
  font-family: var(--font-serif);
  font-size: 26px;
  font-weight: 600;
  letter-spacing: .03em;
  line-height: 1.4;
}
.flow-head p {
  margin: 0;
  font-size: 13px;
  color: var(--ink-soft);
}

.flow-graphic { position: relative; height: 300px; }
.flow-svg { display: block; width: 100%; height: 100%; overflow: visible; }

.flow-line {
  fill: none;
  stroke-linecap: round;
  stroke-dasharray: 1;
  stroke-dashoffset: 1;
  animation: draw 1.5s var(--ease) both;
  animation-delay: calc(var(--i) * 9ms);
  transition: opacity 260ms var(--ease), stroke-width 260ms var(--ease);
}
.flow-line.in.approved { stroke: #9db8a8; }
.flow-line.out.approved { stroke: #c9a78c; }
.flow-line.lit { stroke-width: 1.6; opacity: 1; }
.flow-line.dim { opacity: .4; }

.flow-spark {
  fill: none;
  stroke-linecap: round;
  stroke-dasharray: 0.045 0.955;
  opacity: 0;
  animation: spark-run var(--dur, 8s) linear var(--delay, 0s) infinite,
    spark-in 500ms var(--ease) 1400ms both;
}
.flow-spark.in { stroke: #1e5a43; }
.flow-spark.out { stroke: #a45f38; }
.flow-spark.lit { stroke-width: 2.1; }
.flow-spark.dim { filter: opacity(.25); }

.ticks path {
  fill: none;
  stroke: #9aa89e;
  stroke-width: .9;
  opacity: .55;
  vector-effect: non-scaling-stroke;
}

.gate {
  stroke: #c3cdc4;
  stroke-width: 1;
  stroke-dasharray: 2 6;
  vector-effect: non-scaling-stroke;
}
.ribbons path {
  opacity: 0;
  animation: band-in 900ms var(--ease) 900ms both;
}
.ribbons path.in { fill: url(#ribbon-in); }
.ribbons path.out { fill: url(#ribbon-out); }
.trunk { opacity: 0; animation: band-in 700ms var(--ease) 1300ms both; }
.trunk.in { fill: #1e5a43; }
.trunk.out { fill: #a45f38; }
.ribbon-flow {
  fill: none;
  stroke-width: 2;
  stroke-linecap: round;
  stroke-dasharray: 0.05 0.95;
  opacity: .5;
  animation: spark-run var(--dur, 3s) linear infinite;
}
.ribbon-flow.in { stroke: #edf4ed; }
.ribbon-flow.out { stroke: #fbf1e9; }

.flow-nodes {
  position: absolute;
  right: 0;
  top: 0;
  height: 100%;
  width: 16%;
  min-width: 122px;
  pointer-events: none;
}
.flow-node {
  position: absolute;
  right: 0;
  width: 100%;
  transform: translateY(-50%);
  pointer-events: auto;
  padding: 12px 14px 12px 16px;
  border: 1px solid var(--line);
  border-left: 3px solid;
  border-radius: 8px;
  background: #fdfefc;
  display: flex;
  flex-direction: column;
  gap: 2px;
  outline: none;
  transition: box-shadow 200ms var(--ease);
}
.flow-node.in { border-left-color: #1e5a43; top: 31.33%; }
.flow-node.out { border-left-color: #a45f38; top: 68.67%; }
.flow-node:focus-visible { box-shadow: 0 0 0 2px var(--brand-tint); }
.node-mark {
  position: absolute;
  right: 12px;
  top: 12px;
  font-family: var(--font-serif);
  font-size: 13px;
  color: var(--muted);
}
.node-value {
  font-size: 28px;
  font-weight: 500;
  line-height: 1.1;
  letter-spacing: -.02em;
  color: var(--ink);
}
.node-label { font-size: 12px; color: var(--ink-soft); }
.node-note { margin-top: 4px; font-size: 11px; color: var(--muted); }

.flow-tip {
  position: absolute;
  z-index: 2;
  min-width: 150px;
  max-width: 196px;
  padding: 10px 12px;
  border: 1px solid var(--line);
  border-left: 3px solid;
  border-radius: 6px;
  background: #fff;
  box-shadow: 0 6px 20px rgba(22, 36, 31, .12);
  transform: translate(14px, -50%);
  pointer-events: none;
  display: flex;
  flex-direction: column;
  gap: 3px;
}
.flow-tip.in { border-left-color: #1e5a43; }
.flow-tip.out { border-left-color: #a45f38; }
.flow-tip.flip { transform: translate(calc(-100% - 14px), -50%); }
.tip-title { font-size: 13px; font-weight: 600; color: var(--ink); }
.tip-meta { font-size: 11px; color: var(--brand); }
.flow-tip.out .tip-meta { color: #a45f38; }
.tip-detail { font-size: 11px; color: var(--muted); line-height: 1.45; }

.flow-stats {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  border-top: 1px solid var(--line);
  margin-top: 8px;
}
.flow-stat {
  position: relative;
  padding: 20px 20px 18px;
  border-right: 1px solid var(--line-soft);
  display: flex;
  flex-direction: column;
  gap: 3px;
  cursor: default;
  outline: none;
  transition: background-color 200ms var(--ease);
}
.flow-stat::before {
  content: '';
  position: absolute;
  left: 0;
  top: -1px;
  width: 100%;
  height: 2px;
  opacity: .8;
}
.flow-stat.in::before { background: #1e5a43; }
.flow-stat.out::before { background: #a45f38; }
.flow-stat:first-child { padding-left: 0; }
.flow-stat:last-child { border-right: none; }
.flow-stat.split { border-left: 1px solid var(--line); }
.flow-stat.active, .flow-stat:focus-visible { background: #f6f9f6; }
.stat-label { font-size: 13px; font-weight: 500; color: var(--ink-soft); }
.stat-value {
  font-size: 26px;
  font-weight: 500;
  line-height: 1.25;
  letter-spacing: -.02em;
}
.flow-stat.in .stat-value { color: #1e5a43; }
.flow-stat.out .stat-value { color: #a45f38; }
.stat-note { font-size: 11px; color: var(--muted); }

.flow-legend {
  display: flex;
  align-items: center;
  gap: 16px;
  margin: 14px 0 0;
  font-size: 11px;
  color: var(--muted);
}
.legend-item { display: inline-flex; align-items: center; gap: 6px; }
.legend-item::before {
  content: '';
  width: 14px;
  height: 2px;
  border-radius: 1px;
}
.legend-item.in::before { background: #1e5a43; }
.legend-item.out::before { background: #a45f38; }
.legend-note { margin-left: auto; }

@keyframes draw { to { stroke-dashoffset: 0; } }
@keyframes band-in { to { opacity: 1; } }
@keyframes spark-run {
  from { stroke-dashoffset: 1; }
  to { stroke-dashoffset: 0; }
}
@keyframes spark-in { to { opacity: .85; } }

@media (max-width: 720px) {
  .flow { padding: 20px 16px 14px; }
  .flow-head h2 { font-size: 21px; }
  .flow-graphic { height: 240px; }
  .flow-nodes { min-width: 100px; }
  .flow-node { padding: 8px 10px 8px 12px; }
  .node-value { font-size: 21px; }
  .node-note, .node-mark { display: none; }
  .flow-stats { grid-template-columns: repeat(2, 1fr); }
  .flow-stat:nth-child(2) { border-right: none; }
  .flow-stat:nth-child(3), .flow-stat:nth-child(4) { border-top: 1px solid var(--line-soft); }
  .flow-stat.split { border-left: none; }
  .flow-stat:nth-child(3) { padding-left: 0; }
  .legend-note { display: none; }
}

@media (prefers-reduced-motion: reduce) {
  .flow-line { animation: none; stroke-dashoffset: 0; }
  .ribbons path, .trunk { animation: none; opacity: 1; }
  .flow-spark, .ribbon-flow { animation: none; opacity: 0; }
}
</style>
