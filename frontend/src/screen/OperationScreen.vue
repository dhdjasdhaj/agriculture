<template>
<div class="ops-screen" :class="{'is-dispatch':dispatch}">
 <header class="ops-header">
  <div class="ops-brand"><b>GS</b><span>GRAIN SHIELD<small>武汉 · 粮食供应链</small></span></div>
  <div class="ops-heading"><h1>武汉市粮食{{dispatch?'应急调度':'风险预警'}}中心</h1><nav aria-label="核心板块导航"><RouterLink to="/screen/overview">数据中心</RouterLink><RouterLink to="/screen/alerts" :class="{active:!dispatch}">风险预警</RouterLink><RouterLink to="/screen/dispatch" :class="{active:dispatch}">应急调度</RouterLink><RouterLink to="/warehouse">管理后台</RouterLink></nav></div>
  <div class="ops-clock">{{clock.toLocaleTimeString('zh-CN',{hour12:false})}}<small>{{clock.toLocaleDateString('zh-CN',{year:'numeric',month:'2-digit',day:'2-digit',weekday:'long'})}}</small></div>
 </header>
 <div class="ops-toolbar"><span class="ops-source" :class="{offline:error}"><i></i>{{error?'连接待恢复':'供应链业务台账'}}<small>{{dispatch?'资源统筹 · 路径协同':'风险感知 · 分级处置'}}</small></span><div class="ops-filter"><label>状态 <select v-model="status" aria-label="筛选状态"><option value="">全部状态</option><option v-for="(v,k) in statusLabels" :key="k" :value="k">{{v}}</option></select></label><label v-if="!dispatch">等级 <select v-model="level" aria-label="筛选风险等级"><option value="">全部等级</option><option v-for="(v,k) in LABEL.levelFull" :key="k" :value="k">{{v}}</option></select></label><label v-else>品种 <select v-model="grain" aria-label="筛选粮食品种"><option value="">全部品种</option><option v-for="g in grains" :key="g">{{g}}</option></select></label></div><div class="ops-tools"><span>{{loading?'连接中…':updated?'更新 '+updated:'等待连接'}}</span><button @click="load">刷新</button><button @click="fullScreen">全屏</button></div></div>
 <div v-if="error" class="ops-error" role="status">{{error}} <RouterLink v-if="!hasToken" to="/login">登录 →</RouterLink><button v-else @click="load">重试</button></div>
 <main class="ops-layout">
  <aside class="ops-left">
   <section class="ops-panel"><header><i>▥</i><h2>{{dispatch?'库存缺口排名':'待处置风险等级'}}</h2><small>{{dispatch?'供应链台账 · 吨':'未关闭 / 未忽略'}}</small></header><div class="ops-chart"><BaseChart :option="primaryChart"/><span v-if="dispatch&&!shortages.length" class="ops-chart-empty">当前无库存缺口</span></div></section>
   <section class="ops-panel"><header><i>◉</i><h2>{{dispatch?'方案状态分布':'风险类型构成'}}</h2><small>当前筛选范围</small></header><div class="ops-chart"><BaseChart :option="distribution"/></div></section>
   <section class="ops-panel ops-resource" v-if="dispatch"><header><i>▣</i><h2>可用资源</h2><small>供应链台账</small></header><div class="ops-resource-body"><div><span>可用库存</span><b>{{number(stock)}}</b><small>吨</small></div><div><span>可调度车辆</span><b class="mint">{{availableVehicles.length}}</b><small>辆</small></div><div><span>正常线路</span><b>{{normalRoutes}}</b><small>条</small></div><p>库存与运力分别展示；方案须经人工确认后执行。</p></div></section>
   <section class="ops-panel" v-else><header><i>⌁</i><h2>近七日告警趋势</h2><small>按发生日期</small></header><div class="ops-chart"><BaseChart :option="historyChart"/></div></section>
  </aside>
  <section class="ops-center">
  <section class="ops-kpis"><div v-for="m in metrics" :key="m.label"><span>{{m.label}}</span><strong :class="m.tone">{{number(m.value)}}</strong><small>{{m.unit}}</small></div></section>
   <section class="ops-panel ops-map-panel"><header><i>⌖</i><h2>{{dispatch?'调拨路径与资源分布':'区域风险态势'}}</h2><small>WUHAN {{dispatch?'DISPATCH':'RISK'}} NETWORK</small><button @click="focusId=null;mapRef?.reset()">全域视野</button></header>
    <div class="ops-map-area"><TransportMap ref="mapRef" :snapshot="snapshot" business :focus-node-id="focusId" :risk-node-ids="riskNodeIds" :highlight-road-codes="highlightCodes" :layers="{vehicles:false}" @select-node="selectNode"/><div class="ops-map-caption"><i :class="{gold:dispatch}"></i>{{dispatch?(current?'已选 '+current.sourceNodeName+' → '+current.targetNodeName:'选择方案查看关联路径'):'红色光环标记待处置告警节点'}}<small v-if="dispatch&&current">{{routeCoverage}}</small></div></div>
   </section>
   <section class="ops-panel ops-lower" v-if="dispatch"><header><i>⇄</i><h2>当前方案协同链路</h2><small>{{current?.code||'等待选择'}}</small></header><div v-if="current" class="ops-chain"><div><small>起运节点</small><b>{{current.sourceNodeName}}</b><span>可用 {{number(nodeStock(current.sourceNodeId,current.grainType))}} 吨</span></div><div class="ops-chain-transfer"><strong>{{number(current.suggestedQuantity)}}<small> 吨</small></strong><span>⟶ {{current.grainType}} ⟶</span><small>{{number(current.distanceKm)}} km · {{current.plateNumber||'运力待协调'}}</small></div><div><small>接收节点</small><b>{{current.targetNodeName}}</b><span>缺口 {{number(nodeGap(current.targetNodeId,current.grainType))}} 吨</span></div></div><div v-else class="ops-empty">暂无调度方案</div></section>
   <section class="ops-panel ops-lower" v-else><header><i>▤</i><h2>重点风险节点</h2><small>按待处置告警数排序</small></header><div class="ops-hotspots"><button v-for="(n,i) in hotspots" :key="n.id" @click="selectNode(n.id)"><em>{{i+1}}</em><span>{{n.name}}<small>{{n.region||'关联节点'}}</small></span><b>{{n.count}}<small> 条</small></b></button><div v-if="!hotspots.length" class="ops-empty">当前筛选范围无待处置节点告警</div></div></section>
  </section>
  <aside class="ops-right">
   <section class="ops-panel ops-queue"><header><i>≡</i><h2>{{dispatch?'调度方案队列':'风险告警队列'}}</h2><small>{{filtered.length}} 条</small><label class="ops-scroll"><input v-model="autoScroll" type="checkbox">轮播</label></header>
    <ScreenTable :columns="columns" :rows="filtered" :selected-id="current?.id" auto-scroll :label="dispatch?'调度方案滚动列表':'风险告警滚动列表'">
     <template #code="{row}"><button class="ops-record" @click="select(row)"><b>{{dispatch?(row.sourceNodeName+' → '+row.targetNodeName):(row.nodeName||row.routeName||'区域告警')}}</b><small>{{row.code}}</small><span v-if="dispatch">{{row.grainType}} · {{number(row.suggestedQuantity)}} 吨</span><span v-else>{{LABEL.riskType[row.riskType]||row.riskType}} · {{stamp(row.alarmTime)}}</span></button></template>
     <template #status="{row}"><span class="ops-badge" :class="!dispatch?(TONE[row.level]||'blue'):row.status==='COMPLETED'?'green':'gold'">{{dispatch?(LABEL.planStatus[row.status]||row.status):(LABEL.level[row.level]||row.level)}}</span><small class="ops-status" v-if="!dispatch">{{LABEL.alertStatus[row.status]||row.status}}</small></template>
    </ScreenTable>
   </section>
   <section class="ops-panel ops-detail"><header><i>◈</i><h2>{{dispatch?'方案决策摘要':'告警处置详情'}}</h2><small>{{current?'已联动':'待选择'}}</small></header><div class="ops-detail-body" v-if="current">
    <div class="ops-detail-title"><span class="ops-badge" :class="dispatch?'gold':TONE[current.level]">{{dispatch?LABEL.planStatus[current.status]:LABEL.riskType[current.riskType]}}</span><small>{{stamp(dispatch?current.createdAt:current.alarmTime)}}</small></div>
    <template v-if="dispatch"><h3>{{current.grainType}} · {{number(current.suggestedQuantity)}} 吨</h3><dl><div><dt>参考路径</dt><dd>{{current.routePath||'待补充'}}</dd></div><div><dt>关联告警</dt><dd>{{current.alertCode||'—'}}</dd></div></dl><h4>推荐依据</h4><p>{{current.recommendReason||'暂无推荐说明'}}</p></template>
    <template v-else><h3>{{current.nodeName||current.routeName||'区域风险'}}</h3><p>{{current.detail||'暂无详细描述'}}</p><h4>处置建议</h4><p>{{current.suggestion||'请进入管理后台查看关联规则。'}}</p><dl><div><dt>当前状态</dt><dd>{{LABEL.alertStatus[current.status]}}</dd></div><div v-if="current.handledBy"><dt>处理人</dt><dd>{{current.handledBy}}</dd></div></dl></template>

   </div><div v-else class="ops-empty">暂无{{dispatch?'方案':'告警'}}记录</div>    <RouterLink v-if="current" class="ops-action ops-detail-action" :to="dispatch?'/dispatch':'/alerts'">{{dispatch?'进入方案确认与执行':'进入告警处理'}} →</RouterLink></section>
  </aside>
 </main>
 <footer class="ops-footer"><span>{{dispatch?'应急调度 · 库存 / 运力 / 路径协同':'风险预警 · 发现 / 研判 / 处置'}}</span><span>业务记录实时读取 · 每 30 秒刷新</span></footer>
</div>
</template>
<script setup>
import {computed,onMounted,onBeforeUnmount,provide,ref,watch} from 'vue'
import {useRoute} from 'vue-router'
import BaseChart from './components/BaseChart.vue'
import ScreenTable from './components/ScreenTable.vue'
import TransportMap from './components/TransportMap.vue'
import {LABEL,TONE} from './useScreenData'
import {number,stamp,activeAlert,waitingPlan,gap,useOperationData,bars,donut,trend,planRouteCodes,makeMapSnapshot,affectedNodes} from './operationsData'
import './operations-screen.css'
const props=defineProps({mode:{type:String,default:'alerts'}})
const dispatch=computed(()=>props.mode==='dispatch')
const {data,loading,error,updated,load,dispose}=useOperationData()
const route=useRoute(),selectedId=ref(route.query.id||null),focusId=ref(null),mapRef=ref(),status=ref(''),level=ref(''),grain=ref(''),autoScroll=ref(true),clock=ref(new Date()),cached=ref({features:[]})
provide('screenAutoScroll',autoScroll)
const hasToken=computed(()=>Boolean(localStorage.getItem('grain_token')))
const statusLabels=computed(()=>dispatch.value?LABEL.planStatus:LABEL.alertStatus)
const grains=computed(()=>[...new Set(data.value.inventories.map(i=>i.grainType))].sort())
const filtered=computed(()=>(dispatch.value?data.value.plans:data.value.alerts).filter(r=>(!status.value||r.status===status.value)&&(!level.value||r.level===level.value)&&(!grain.value||r.grainType===grain.value)).sort((a,b)=>dispatch.value?stamp(b.createdAt).localeCompare(stamp(a.createdAt)):Number(activeAlert(b))-Number(activeAlert(a))||['CRITICAL','HIGH','MEDIUM','LOW'].indexOf(a.level)-['CRITICAL','HIGH','MEDIUM','LOW'].indexOf(b.level)||stamp(b.alarmTime).localeCompare(stamp(a.alarmTime))))
const current=computed(()=>filtered.value.find(r=>String(r.id)===String(selectedId.value))||filtered.value[0]||null)
const alerts=computed(()=>(dispatch.value?data.value.alerts:filtered.value).filter(activeAlert))
const riskNodeIds=computed(()=>affectedNodes(alerts.value,data.value.routes))
const shortages=computed(()=>data.value.inventories.filter(i=>(!grain.value||i.grainType===grain.value)&&gap(i)>0).map(i=>({...i,shortage:gap(i)})).sort((a,b)=>b.shortage-a.shortage))
const stock=computed(()=>data.value.inventories.reduce((s,i)=>s+Number(i.availableStock||0),0))
const availableVehicles=computed(()=>data.value.vehicles.filter(v=>v.status==='AVAILABLE'&&!String(v.plateNumber).startsWith('SIM-')))
const normalRoutes=computed(()=>data.value.routes.filter(r=>r.status==='NORMAL').length)
const waiting=computed(()=>filtered.value.filter(waitingPlan))
const metrics=computed(()=>dispatch.value?[
 {label:'待确认方案',value:waiting.value.length,unit:'条',tone:'gold'},
 {label:'待确认调拨量',value:waiting.value.reduce((s,p)=>s+Number(p.suggestedQuantity||0),0),unit:'吨'},
 {label:'供应链库存缺口',value:shortages.value.reduce((s,i)=>s+i.shortage,0),unit:'吨',tone:'coral'},
 {label:'已完成方案',value:filtered.value.filter(p=>p.status==='COMPLETED').length,unit:'条',tone:'mint'}
]:[
 {label:'待处置告警',value:alerts.value.length,unit:'条',tone:'coral'},
 {label:'Ⅰ / Ⅱ级告警',value:alerts.value.filter(a=>['CRITICAL','HIGH'].includes(a.level)).length,unit:'条',tone:'gold'},
 {label:'受影响节点',value:riskNodeIds.value.length,unit:'个'},
 {label:'已关闭告警',value:filtered.value.filter(a=>a.status==='CLOSED').length,unit:'条',tone:'mint'}
])
const primaryChart=computed(()=>dispatch.value?bars(shortages.value.slice(0,5).map(i=>(i.nodeName||'节点')+' · '+i.grainType),shortages.value.slice(0,5).map(i=>i.shortage),'#efbd68'):bars(['Ⅰ级 · 特别重大','Ⅱ级 · 重大','Ⅲ级 · 较大','Ⅳ级 · 一般'],['CRITICAL','HIGH','MEDIUM','LOW'].map(l=>alerts.value.filter(a=>a.level===l).length),['#ff7388','#ed9f69','#efcd72','#4bbbe6']))
const distribution=computed(()=>donut(Object.entries(dispatch.value?LABEL.planStatus:LABEL.riskType).map(([key,name])=>({name,value:filtered.value.filter(r=>(dispatch.value?r.status:r.riskType)===key).length})).filter(r=>r.value)))
const historyChart=computed(()=>trend(filtered.value,'alarmTime'))
const hotspots=computed(()=>data.value.nodes.map(n=>({...n,count:alerts.value.filter(a=>affectedNodes([a],data.value.routes).some(id=>String(id)===String(n.id))).length})).filter(n=>n.count).sort((a,b)=>b.count-a.count).slice(0,3))
const columns=[{prop:'code',label:props.mode==='dispatch'?'调拨任务 / 编号':'影响对象 / 告警',width:'74%'},{prop:'status',label:props.mode==='dispatch'?'状态':'等级 / 状态',width:'26%'}]
const snapshot=computed(()=>makeMapSnapshot(data.value,cached.value,alerts.value))
const highlightCodes=computed(()=>dispatch.value?planRouteCodes(current.value,data.value.routes):data.value.routes.filter(r=>String(r.id)===String(current.value?.routeId)).map(r=>r.code))
const routeCoverage=computed(()=>{
 const codes=highlightCodes.value,available=snapshot.value.roads.map(r=>r.code)
 const count=codes.filter(c=>available.includes(c)).length
 return codes.length?(count===codes.length?'路径含 '+count+' 段道路缓存':'路径 '+codes.length+' 段 / 已有道路缓存 '+count+' 段，其余见路径文字'):'路径以方案文字为准'
})
function nodeStock(id,g){return data.value.inventories.filter(i=>String(i.nodeId)===String(id)&&i.grainType===g).reduce((s,i)=>s+Number(i.availableStock||0),0)}
function nodeGap(id,g){return data.value.inventories.filter(i=>String(i.nodeId)===String(id)&&i.grainType===g).reduce((s,i)=>s+gap(i),0)}
function select(row){selectedId.value=row.id;focusId.value=dispatch.value?row.targetNodeId:row.nodeId}
function selectNode(id){
 focusId.value=id
 const rows=filtered.value.filter(r=>dispatch.value?String(r.sourceNodeId)===String(id)||String(r.targetNodeId)===String(id):String(r.nodeId)===String(id))
 if(rows.length)selectedId.value=rows[0].id
}
async function fullScreen(){try{if(document.fullscreenElement)await document.exitFullscreen();else await document.documentElement.requestFullscreen()}catch{error.value='浏览器未能进入全屏，请使用 F11'}}
watch(()=>route.query.id,id=>selectedId.value=id||null)
watch([status,level,grain],()=>{selectedId.value=null;focusId.value=null})
let timer,clockTimer,disposed=false
onMounted(async()=>{
 load()
 timer=setInterval(()=>{if(!document.hidden)load()},10000)
 clockTimer=setInterval(()=>clock.value=new Date(),1000)
 try{const r=await fetch('/maps/road-cache.geojson');if(!r.ok)throw Error();const body=await r.json();if(!disposed)cached.value=body}catch{if(!disposed)error.value='道路缓存暂不可用，业务记录仍可查看'}
})
onBeforeUnmount(()=>{disposed=true;dispose();clearInterval(timer);clearInterval(clockTimer)})
</script>
