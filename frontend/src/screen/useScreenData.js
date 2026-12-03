import {ref} from 'vue'
import axios from 'axios'
import * as demo from './demoData'
const keys=['nodes','routes','alerts','plans','vehicles','inventories','iot','weather','traffic']
const paths=['/nodes','/routes','/alerts','/dispatch','/vehicles','/inventories','/state/iot','/state/weather','/state/traffic']
const examples=[demo.demoNodes,demo.demoRoutes,demo.demoAlerts,demo.demoDispatchPlans,demo.demoVehicles,demo.demoInventories,demo.demoIot,demo.demoWeather,demo.demoTraffic]
const S=Object.fromEntries(keys.map(k=>[k,ref([])]))
Object.assign(S,{loading:ref(false),loaded:ref(false),online:ref(false),source:ref('示例数据'),updatedAt:ref(null),errors:ref([])})
let pending,tokenAtLoad
export async function loadScreenData(force=false){
 const token=localStorage.getItem('grain_token')||''
 if(pending)return pending
 if(S.loaded.value&&token===tokenAtLoad&&!force)return
 S.loading.value=true
 pending=(async()=>{try{
  if(!token){keys.forEach((k,i)=>S[k].value=examples[i]||[]);S.online.value=false;S.source.value='示例数据';S.errors.value=[]}
  else{
   const results=await Promise.allSettled(paths.map(path=>axios.get('/api'+path,{timeout:8000,headers:{Authorization:'Bearer '+token}}).then(r=>{
    const b=r.data;if(b?.success===false)throw new Error(b.message)
    const rows=b&&Object.hasOwn(b,'success')?b.data:b
    if(!Array.isArray(rows))throw new Error('数据格式异常')
    return rows
   })))
   results.forEach((r,i)=>S[keys[i]].value=r.status==='fulfilled'?r.value:[])
   S.errors.value=results.flatMap((r,i)=>r.status==='rejected'?[keys[i]]:[])
   S.online.value=results.some(r=>r.status==='fulfilled')
   S.source.value=S.errors.value.length?'数据暂不完整':'系统数据'
  }
  tokenAtLoad=token;S.loaded.value=true;S.updatedAt.value=new Date()
 }finally{S.loading.value=false}})()
 pending=pending.finally(()=>{pending=undefined})
 return pending
}
export function useScreenData(){return S}
export const LABEL={
 nodeType:{WAREHOUSE:'粮库',PROCESSING:'加工企业',DISTRIBUTION:'配送点',LOGISTICS:'物流中心'},
 riskType:{INVENTORY:'库存不足',TEMPERATURE:'温度异常',HUMIDITY:'湿度异常',TRAFFIC:'道路阻断',WEATHER:'气象灾害',REGIONAL_SUPPLY:'区域供应',WAREHOUSE_STOCK:'仓储库存不足'},
 level:{CRITICAL:'Ⅰ级',HIGH:'Ⅱ级',MEDIUM:'Ⅲ级',LOW:'Ⅳ级'},levelFull:{CRITICAL:'Ⅰ级 · 重大',HIGH:'Ⅱ级 · 较大',MEDIUM:'Ⅲ级 · 一般',LOW:'Ⅳ级 · 低'},
 alertStatus:{NEW:'待处理',CONFIRMED:'已确认',ANALYZING:'分析中',CLOSED:'已关闭',IGNORED:'已忽略'},
 routeStatus:{NORMAL:'正常',CONGESTED:'拥堵',CLOSED:'封闭'},
 vehicleStatus:{AVAILABLE:'可调度',IN_TRANSIT:'在途',MAINTENANCE:'检修',OFFLINE:'离线'},
 planStatus:{DRAFT:'待确认',CONFIRMED:'已确认',ADJUSTED:'已调整',REJECTED:'已驳回',COMPLETED:'已完成'},
 role:{ADMIN:'系统管理员',DISPATCHER:'市级调度指挥员',NODE_MANAGER:'节点管理员'}
}
export const TONE={CRITICAL:'red',HIGH:'orange',MEDIUM:'gold',LOW:'blue'}
export function countBy(rows,key){const m=new Map();rows.forEach(r=>m.set(r[key],(m.get(r[key])||0)+1));return m}
export function sumBy(rows,key){return rows.reduce((a,r)=>a+(Number(r[key])||0),0)}

