<template><div class="app-layout">
<aside class="sidebar" :class="{collapsed}">
 <RouterLink to="/warehouse" class="admin-brand"><span>GS</span><b v-if="!collapsed">粮食仓储 ERP<small>业务管理</small></b></RouterLink>
 <el-scrollbar class="menu-scroll"><el-menu router :default-active="$route.path" :default-openeds="systemOpen" :collapse="collapsed" class="side-menu">
  <el-menu-item index="/warehouse"><el-icon><DataLine/></el-icon><template #title>工作台</template></el-menu-item>
  <el-menu-item index="/warehouse/documents"><el-icon><Document/></el-icon><template #title>业务单据</template></el-menu-item>
  <el-menu-item index="/warehouse/inventory"><el-icon><Coin/></el-icon><template #title>库存台账</template></el-menu-item>
  <el-menu-item index="/warehouse/batches"><el-icon><Box/></el-icon><template #title>批次与库龄</template></el-menu-item>
  <el-menu-item index="/warehouse/environment"><el-icon><Monitor/></el-icon><template #title>温湿度监测</template></el-menu-item>
  <el-menu-item index="/warehouse/reports"><el-icon><TrendCharts/></el-icon><template #title>统计报表</template></el-menu-item>
  <el-menu-item index="/prices"><el-icon><TrendCharts/></el-icon><template #title>粮价监测</template></el-menu-item>
  <el-menu-item v-if="auth.isAdmin" index="/warehouse/settings"><el-icon><SetUp/></el-icon><template #title>基础资料</template></el-menu-item>
<el-sub-menu index="network"><template #title><el-icon><Connection/></el-icon><span>供应链辅助</span></template><el-menu-item index="/basic-data">网络资料</el-menu-item><el-menu-item index="/alerts">网络告警</el-menu-item><el-menu-item v-if="auth.isDispatcher" index="/dispatch">调度建议</el-menu-item><el-menu-item v-if="auth.isAdmin||auth.user?.role==='NODE_MANAGER'" index="/state-data">网络状态</el-menu-item><el-menu-item v-if="auth.isAdmin" index="/rules">风险规则</el-menu-item></el-sub-menu>
  <el-sub-menu v-if="auth.isAdmin" index="system"><template #title><el-icon><Tools/></el-icon><span>系统管理</span></template><el-menu-item index="/users">用户权限</el-menu-item><el-menu-item index="/configs">系统配置</el-menu-item><el-menu-item index="/logs">操作日志</el-menu-item></el-sub-menu>
 </el-menu></el-scrollbar>
 <button class="collapse-btn" :aria-label="collapsed?'展开导航':'收起导航'" @click="collapsed=!collapsed"><el-icon><Expand v-if="collapsed"/><Fold v-else/></el-icon></button>
</aside>
<section class="main-area"><header class="topbar"><div class="crumb">仓储 ERP <span>/</span><strong>{{$route.meta.title}}</strong></div><div class="top-actions"><RouterLink class="back-screen" to="/screen/overview"><el-icon><Monitor/></el-icon>监测大屏</RouterLink><el-dropdown @command="logout"><button class="user-chip"><span class="avatar">{{auth.user?.realName?.slice(0,1)||'用'}}</span><span>{{auth.user?.realName||'用户'}}</span><el-icon><ArrowDown/></el-icon></button><template #dropdown><el-dropdown-menu><el-dropdown-item disabled>{{roleLabel}}</el-dropdown-item><el-dropdown-item command="logout">退出登录</el-dropdown-item></el-dropdown-menu></template></el-dropdown></div></header><main class="content"><router-view/></main></section><StockAlertWatcher/>
</div></template>
<script setup>
import {computed,ref} from 'vue'
import {useRouter,useRoute} from 'vue-router'
import {useAuthStore} from '../stores/auth'
import StockAlertWatcher from '../components/StockAlertWatcher.vue'
const auth=useAuthStore(),router=useRouter(),route=useRoute(),collapsed=ref(false)
const systemOpen=computed(()=>['/users','/configs','/logs'].includes(route.path)?['system']:[])
const roleLabel=computed(()=>({ADMIN:'系统管理员',DISPATCHER:'市级调度指挥员',NODE_MANAGER:'仓管员'})[auth.user?.role]||'用户')
function logout(command){if(command==='logout'){auth.logout();router.replace('/login')}}
</script>
<style scoped>
.app-layout{min-height:100vh;display:flex;background:#f4f6f8}.sidebar{width:212px;flex-shrink:0;display:flex;flex-direction:column;background:white;border-right:1px solid #e6ebef;position:sticky;top:0;height:100vh;transition:width .2s}.sidebar.collapsed{width:70px}.admin-brand{display:flex;gap:11px;align-items:center;height:77px;padding:20px;text-decoration:none;color:#1a3542;border-bottom:1px solid #eef1f3}.admin-brand>span{display:grid;place-items:center;width:33px;height:33px;border-radius:7px;background:#e9f4f5;color:#18798a;font-weight:700;flex-shrink:0}.admin-brand b{font-size:15px;font-weight:600}.admin-brand small{display:block;font-size:10px;font-weight:400;color:#87959e;margin-top:4px}.menu-scroll{flex:1}.side-menu{border:0;padding:14px 10px;--el-menu-active-color:#147f90;--el-menu-hover-bg-color:#f4f8fa}.side-menu:not(.el-menu--collapse){width:211px}.side-menu :deep(.el-menu-item),.side-menu :deep(.el-sub-menu__title){height:43px;border-radius:5px;font-size:13px;margin:3px 0}.side-menu :deep(.el-menu-item.is-active){background:#edf6f7}.side-menu :deep(.el-divider){margin:17px 0}.collapse-btn{border:0;border-top:1px solid #edf0f2;height:44px;background:white;color:#8b9ba5;cursor:pointer}.main-area{flex:1;min-width:0}.topbar{height:65px;background:rgba(255,255,255,.96);display:flex;align-items:center;justify-content:space-between;padding:0 28px;border-bottom:1px solid #e6ebef;position:sticky;top:0;z-index:20}.crumb{font-size:12px;color:#8c9aa4}.crumb span{margin:0 10px;color:#c1cbd1}.crumb strong{font-weight:500;color:#2d4250}.top-actions{display:flex;align-items:center;gap:25px}.back-screen{display:flex;align-items:center;gap:7px;color:#577481;text-decoration:none;font-size:12px}.user-chip{border:0;background:none;display:flex;align-items:center;gap:9px;font-size:12px;color:#425768;cursor:pointer}.avatar{height:29px;width:29px;display:grid;place-items:center;background:#edf4f5;color:#258093;border-radius:50%}.content{min-width:0}.collapsed .side-menu{padding:14px 4px}
@media(max-width:760px){.sidebar{width:70px}.admin-brand{padding:17px}.admin-brand b{display:none}.side-menu:not(.el-menu--collapse){width:69px}.side-menu{padding:14px 5px}.side-menu :deep(.el-menu-item),.side-menu :deep(.el-sub-menu__title){padding:0!important;justify-content:center}.side-menu :deep(.el-menu-item .el-icon),.side-menu :deep(.el-sub-menu__title .el-icon){margin-right:0}.side-menu :deep(.el-menu-item span),.side-menu :deep(.el-sub-menu__title>span),.side-menu :deep(.el-sub-menu__icon-arrow){display:none}.topbar{padding:0 13px}.crumb{font-size:11px}.crumb>span{margin:0 5px}.top-actions{gap:13px}.back-screen{font-size:11px}.user-chip>span:not(.avatar){display:none}}
</style>
