/* Shared business desk for the existing three Vue applications. */
const BusinessHub = {
  template: `
  <section class="business-desk">
    <div class="business-heading"><div><p class="kicker">社区服务工作台</p><h2>{{ current.title }}</h2><p class="hint">{{ current.description }}</p></div><span class="role-chip">虚拟缴费演示</span></div>
    <div class="business-scope">
      <label>当前小区 <select v-model="communityId" @change="changeCommunity"><option value="">请选择小区</option><option v-for="c in context.communities" :value="String(c.id)">{{ c.name }}</option></select></label>
      <label v-if="resident">当前房屋 <select v-model="houseId" @change="changeHouse"><option value="">未认证</option><option v-for="m in activeMemberships" :value="String(m.houseId)">{{ m.buildingNo }}-{{ m.unit }}-{{ m.roomNum }}</option></select></label>
    </div>
    <nav class="business-tabs" aria-label="服务模块"><button type="button" v-for="t in tabs" :class="{active:tab===t.key}" @click="select(t.key)">{{ t.title }}</button></nav>
    <p v-if="error" class="err" role="alert">{{ error }}</p><p v-if="notice" class="business-success" role="status">{{ notice }}</p><p v-if="loading" aria-live="polite">正在加载…</p>

    <form v-if="fields.length" class="business-form" @submit.prevent="submit">
      <h3>{{ editing ? '修改记录' : current.formTitle || '新增记录' }}</h3><div class="grid-2">
        <label v-for="f in fields" class="field">{{ f.label }}
          <select v-if="f.type==='select'" v-model="draft[f.key]" :required="f.required!==false"><option value="">请选择</option><option v-for="o in options(f)" :value="o.value">{{ o.label }}</option></select>
          <textarea v-else-if="f.type==='textarea'" v-model="draft[f.key]" :maxlength="f.max || 1000" :required="f.required!==false" rows="3"></textarea>
          <input v-else-if="f.type==='checkbox'" type="checkbox" v-model="draft[f.key]" />
          <input v-else-if="f.type==='file'" type="file" accept="image/*" @change="upload($event,f.key)" />
          <input v-else :type="f.type || 'text'" v-model="draft[f.key]" :maxlength="f.max || 200" :step="f.type==='number'?'0.01':undefined" :required="f.required!==false" />
        </label>
      </div><button class="btn btn-brand" :disabled="saving">{{ saving?'正在保存…':'保存' }}</button><button v-if="editing" type="button" class="btn btn-ghost" @click="resetDraft">取消修改</button>
    </form>
    <div v-if="tab==='password' && resident" class="field">
      <label>短信验证码</label>
      <div class="code-row">
        <input v-model="draft.code" maxlength="6" inputmode="numeric" placeholder="住户改密需要短信验证码" />
        <button type="button" class="btn btn-ghost" :disabled="codeCool > 0" @click="sendPasswordCode">{{ codeText }}</button>
      </div>
      <div class="field-pop-msg">点击右侧按钮，验证码会发送到你账号绑定的手机号</div>
    </div>

    <div v-if="tab==='billing'" class="panel">
      <h3>批量出账</h3><form class="toolbar" @submit.prevent="previewBills">
        <label>收费规则<select v-model="batch.ruleId" required><option value="">请选择</option><option v-for="r in feeRules" :value="r.id">{{ r.name }} · {{ r.price }} / {{ r.basis==='AREA'?'平方米':'户' }}</option></select></label>
        <label>账期<input type="month" v-model="batch.yearMonth" required /></label><label>截止日期<input type="date" v-model="batch.dueDate" required /></label>
        <button class="btn btn-ghost" :disabled="saving">预览账单</button><button type="button" class="btn btn-brand" :disabled="!preview.length || saving" @click="generateBills">确认生成</button>
      </form><p class="hint">按当前小区已建档房屋出账；同房屋、同项目、同账期不会重复生成。</p>
      <div class="business-table" v-if="preview.length"><table class="table"><thead><tr><th>房屋</th><th>项目</th><th>账期</th><th>金额（元）</th><th>结果</th></tr></thead><tbody><tr v-for="p in preview"><td>{{ address(p) }}</td><td>{{p.feeType}}</td><td>{{p.yearMonth}}</td><td>{{p.amount}}</td><td>{{p.exists?'已存在，将跳过':'待生成'}}</td></tr></tbody></table></div>
    </div>

    <div v-if="tab==='overview'" class="panel">
      <form class="toolbar" @submit.prevent="load"><label>开始日期<input type="date" v-model="filters.start" /></label><label>结束日期<input type="date" v-model="filters.end" /></label><button class="btn btn-brand">查询统计</button></form>
      <dl class="business-metrics"><div><dt>有效居民</dt><dd>{{ overview.residents }}</dd></div><div><dt>房屋数</dt><dd>{{ overview.houses }}</dd></div><div><dt>入住户数</dt><dd>{{ overview.occupiedHouses }}</dd></div><div><dt>应收金额（元）</dt><dd>{{overview.billing?.receivable}}</dd></div><div><dt>虚拟实收（元）</dt><dd>{{overview.billing?.virtualReceived}}</dd></div><div><dt>待缴金额（元）</dt><dd>{{overview.billing?.unpaid}}</dd></div></dl>
      <p>历史已缴（无新凭证）：{{overview.billing?.historicalPaid}} 元；逾期待缴：{{overview.billing?.overdue}} 元；报修已确认：{{overview.repairs?.closed}} / {{overview.repairs?.total}}；投诉已确认：{{overview.complaints?.closed}} / {{overview.complaints?.total}}</p>
      <p>平均报修处理时长：{{ metric(overview.repairs?.averageMinutes) }} 分钟；平均评分：{{metric(overview.repairs?.averageScore,'暂无评价')}}；已评价 {{overview.repairs?.ratedCount || 0}} 次。</p>
      <p class="hint">房屋与居民数量按当前有效关系计算；金额和工单按创建日期筛选。虚拟实收不涉及真实资金。</p>
    </div>

    <div v-if="pageModule" class="toolbar">
      <label>关键词<input v-model="filters.keyword" @keyup.enter="query" /></label><label v-if="tab!=='posts' && tab!=='audit'">楼栋<input v-model="filters.buildingNo" /></label>
      <label>状态<select v-model="filters.status"><option value="">全部</option><option v-for="s in statusOptions" :value="s.value">{{s.label}}</option></select></label>
      <label>开始日期<input type="date" v-model="filters.start" /></label><label>结束日期<input type="date" v-model="filters.end" /></label>
      <button class="btn btn-brand" @click="query">查询</button><button v-if="!resident && ['bills','repairs','complaints','residents','audit'].includes(tab)" class="btn btn-ghost" @click="download">导出 CSV</button>
    </div>

    <div v-if="tab!=='overview' && tab!=='password'" class="business-table">
      <table class="table"><thead><tr><th v-for="c in columns">{{c.label}}</th><th v-if="tab!=='audit' && tab!=='billing'">操作</th></tr></thead>
      <tbody><tr v-for="r in rows" :key="r.id || r.membershipId || r.userId"><td v-for="c in columns">{{cell(r,c)}}</td>
      <td v-if="tab!=='audit' && tab!=='billing'" class="business-actions">
        <template v-if="tab==='communities' || tab==='houses' || (!resident && tab==='notices')"><button class="btn btn-ghost" @click="edit(r)">编辑</button></template>
        <template v-if="tab==='memberships'"><button v-if="r.status===0" class="btn btn-brand" @click="review(r,1)">通过</button><button v-if="r.status===0" class="btn btn-ghost" @click="review(r,2)">驳回</button><button v-if="r.status===1" class="btn btn-ghost" @click="review(r,3)">办理迁出</button></template>
        <template v-if="tab==='housing'"><button v-if="r.status===1" class="btn btn-brand" @click="useHouse(r)">使用此房屋</button><button v-if="r.status===1" class="btn btn-ghost" @click="leave(r)">解绑</button></template>
        <template v-if="tab==='repairs' || tab==='complaints'"><button class="btn btn-ghost" @click="history(r)">过程记录</button>
          <button v-if="!resident && r.status===0" class="btn btn-brand" @click="handle(r,1)">受理</button><button v-if="!resident && r.status===1" class="btn btn-brand" @click="handle(r,2)">提交完成反馈</button>
          <button v-if="resident && r.status===2" class="btn btn-brand" @click="confirmOrder(r,true)">确认已解决</button><button v-if="resident && r.status===2" class="btn btn-ghost" @click="confirmOrder(r,false)">申请重新处理</button>
          <button v-if="resident && tab==='repairs' && r.status===3 && !r.evaluate" class="btn btn-ghost" @click="evaluate(r)">评分</button>
        </template>
        <template v-if="tab==='bills'"><button v-if="resident && r.payStatus===0" class="btn btn-brand" @click="pay(r)">虚拟缴费</button><span v-if="r.payStatus===1">已缴费</span></template>
        <button v-if="tab==='notices' && resident && !r.read" class="btn btn-ghost" @click="markNotice(r)">标记已读</button>
        <button v-if="tab==='messages' && !r.readAt" class="btn btn-ghost" @click="markMessage(r)">标记已读</button>
        <template v-if="tab==='posts' && resident"><button class="btn btn-ghost" @click="removePost(r)">撤回本人帖子</button><button class="btn btn-ghost" @click="reportPost(r)">举报</button></template>
        <button v-if="tab==='reports' && r.status===0" class="btn btn-brand" @click="resolveReport(r)">处理举报</button>
        <button v-if="tab==='inspections' && r.status===0" class="btn btn-brand" @click="finishInspection(r)">提交巡检结果</button>
        <button v-if="tab==='residents' && admin" class="btn btn-ghost" @click="residentState(r)">停用 / 恢复</button><button v-if="tab==='residents' && admin" class="btn btn-ghost" @click="resetResident(r)">重置密码</button>
      </td></tr><tr v-if="!rows.length && !loading"><td :colspan="columns.length+1">暂无符合条件的记录</td></tr></tbody></table>
    </div>
    <div v-if="pageModule" class="business-pager"><button class="btn btn-ghost" :disabled="page<=1 || loading" @click="turn(-1)">上一页</button><span>第 {{page}} 页 · 共 {{total}} 条</span><button class="btn btn-ghost" :disabled="page*20>=total || loading" @click="turn(1)">下一页</button></div>
    <div v-if="tab==='bills'" class="panel"><h3>虚拟缴费凭证</h3><p v-for="p in payments">{{p.receiptNo}} · {{p.amount}} 元 · {{p.paidAt}} · 虚拟缴费</p><p v-if="!payments.length" class="hint">当前房屋暂无虚拟缴费记录</p></div>
    <dialog ref="historyDialog"><h3>工单过程</h3><ol><li v-for="h in histories"><strong>{{h.action}}</strong> · {{h.actorRole}} {{h.actorId}} · {{h.createTime}}<p>{{h.content}}</p></li></ol><button class="btn btn-ghost" @click="historyDialog.close()">关闭</button></dialog>
  </section>`,
  setup() {
    const resident=APP_SCOPE==='resident',admin=APP_SCOPE==='admin',base=apiBase()+'/business';
    const definitions={
      communities:{title:'小区档案',description:'建立独立的小区档案，随后为物业账号授权管理范围。',fields:[['name','小区名称'],['address','地址'],['contact','联系方式','text',false]],columns:[['id','编号'],['name','小区'],['address','地址'],['contact','联系方式']]},
      houses:{title:'房屋档案',description:'维护当前小区的楼栋、单元和房屋，同址房屋不能重复建档。',fields:[['buildingNo','楼栋'],['unit','单元'],['roomNum','房号'],['area','面积（平方米）','number']],columns:[['id','房屋编号'],['buildingNo','楼栋'],['unit','单元'],['roomNum','房号'],['area','面积（平方米）']]},
      memberships:{title:'住户认证',description:'审核入住申请，办理驳回及迁出，保留关系历史。',columns:[['id','申请编号'],['username','账号'],['realName','住户'],['buildingNo','楼栋'],['roomNum','房号'],['relation','身份'],['status','认证状态'],['reason','审核理由']]},
      housing:{title:'房屋与家庭',description:'选择已建档房屋申请认证；业主、租户、家庭成员均需审核，可绑定多套房屋。',fields:[['houseId','申请房屋','select'],['relation','住户身份','select'],['expiresAt','关系有效期','datetime-local',false]],columns:[['communityName','小区'],['buildingNo','楼栋'],['unit','单元'],['roomNum','房号'],['relation','身份'],['status','认证状态'],['expiresAt','有效期'],['reason','审核说明']]},
      residents:{title:'住户查询',description:'仅查询当前授权小区的房屋关系。',columns:[['userId','住户编号'],['username','账号'],['realName','姓名'],['buildingNo','楼栋'],['roomNum','房号'],['relation','身份'],['status','认证状态']]},
      repairs:{title:'报修工单',description:'提交、受理、反馈、居民确认及评分；未解决事项可重新处理。',columns:[['id','编号'],['buildingNo','楼栋'],['roomNum','房号'],['repairType','类型'],['description','描述'],['status','处理状态'],['feedbackText','反馈'],['evaluate','评分'],['appointmentAt','预约时间']]},
      complaints:{title:'投诉处理',description:'按分类受理投诉，保留历次回复并由居民确认处理结果。',columns:[['id','编号'],['category','分类'],['content','投诉内容'],['status','处理状态'],['reply','回复'],['createTime','提交时间']]},
      billing:{title:'收费规则与批量出账',description:'按户或面积收费，先预览再出账。',fields:[['name','收费项目'],['price','单价（元）','number'],['basis','计费方式','select']],columns:[['name','项目'],['price','单价（元）'],['basis','方式']]},
      bills:{title:'虚拟缴费账单',description:'本系统仅进行虚拟缴费演示，不产生真实扣款。',columns:[['id','账单编号'],['buildingNo','楼栋'],['roomNum','房号'],['feeType','收费项目'],['yearMonth','账期'],['money','金额（元）'],['payStatus','缴费状态'],['dueDate','截止日期'],['overdue','是否逾期']]},
      notices:{title:'公告中心',description:'按小区或楼栋发布，支持置顶、有效期与个人阅读状态。',columns:[['id','编号'],['title','公告标题'],['content','正文'],['buildingNo','目标楼栋'],['pinned','置顶'],['expiresAt','有效期'],['read','已读']]},
      messages:{title:'消息通知',description:'查看本人认证结果、工单反馈、账单提醒及虚拟缴费通知。',columns:[['title','通知'],['content','内容'],['communityId','小区编号'],['createTime','时间'],['readAt','已读时间']]},
      posts:{title:'交流管理',description:'浏览当前小区交流内容，可撤回本人帖子或举报。',columns:[['id','帖子编号'],['authorName','作者'],['content','内容'],['likeCount','点赞数'],['createTime','发布时间']]},
      reports:{title:'内容举报',description:'审核举报并记录处理理由，下架内容保留历史。',columns:[['id','举报编号'],['kind','内容类型'],['objectId','内容编号'],['reason','举报理由'],['status','处置状态'],['resolution','处置说明']]},
      facilities:{title:'设施台账',description:'登记电梯、消防等公共设施，关联人工巡检任务。',fields:[['name','设施名称'],['location','位置'],['category','类别']],columns:[['id','设施编号'],['name','名称'],['location','位置'],['category','类别']]},
      inspections:{title:'巡检任务',description:'指派巡检、记录结果与照片，异常可转为维修工单。',fields:[['facilityId','设施','select'],['dueAt','巡检截止时间','datetime-local']],columns:[['id','任务编号'],['facilityName','设施'],['handlerUser','负责人编号'],['dueAt','截止时间'],['overdue','逾期'],['status','状态'],['resultText','检查结果'],['repairId','关联维修']]},
      overview:{title:'业务统计',description:'按当前小区统计有效居民、房屋、入住户和业务金额。'},
      audit:{title:'操作追溯',description:'追踪当前小区关键业务操作及对象。',columns:[['actorRole','角色'],['actorId','操作人'],['action','操作'],['objectType','对象'],['objectId','对象编号'],['detail','变更摘要'],['createTime','时间']]},
      password:{title:'修改密码',description:'修改后旧登录凭证失效，请重新登录。',fields:[['oldPassword','原密码','password'],['password','新密码（6～32位）','password']]}
    };
    if(resident){definitions.repairs.fields=[['repairType','报修类型','select'],['description','问题描述','textarea'],['appointmentAt','预约时间','datetime-local',false],['imgUrl','现场照片','file',false]];definitions.complaints.fields=[['category','投诉分类'],['content','投诉内容','textarea'],['attachments','附件图片','file',false]];}
    else definitions.notices.fields=[['title','标题'],['content','内容','textarea'],['buildingNo','目标楼栋（留空为全小区）','text',false],['expiresAt','有效期','datetime-local',false],['pinned','置顶','checkbox',false]];
    const keys=admin?['communities','houses','memberships','residents','overview','audit','password']:resident?['housing','repairs','complaints','bills','notices','messages','posts','password']:['houses','memberships','residents','repairs','complaints','billing','bills','notices','facilities','inspections','reports','overview','audit','password'];
    const tabs=computed(()=>keys.filter(key=>{if(admin||resident)return true;if(["houses","memberships","reports","audit","posts"].includes(key))return context.canProcessResident;if(key==="residents")return context.canViewResident;if(["repairs","complaints","facilities","inspections"].includes(key))return context.canHandleWork;if(["billing","bills"].includes(key))return context.canCharge;if(key==="notices")return context.canPublish;return true;}).map(key=>Object.assign({key},definitions[key])));
    const tab=ref(keys[0]),context=reactive({communities:[],memberships:[],catalog:[]}),communityId=ref(''),houseId=ref('');
    const rows=ref([]),error=ref(''),notice=ref(''),loading=ref(false),saving=ref(false),draft=reactive({}),editing=ref(false),filters=reactive({keyword:'',buildingNo:'',status:'',start:'',end:''}),page=ref(1),total=ref(0);
    const overview=ref({}),feeRules=ref([]),facilities=ref([]),payments=ref([]),preview=ref([]),histories=ref([]),historyDialog=ref(null),batch=reactive({ruleId:'',yearMonth:new Date().toISOString().slice(0,7),dueDate:new Date().toISOString().slice(0,10)});
    const current=computed(()=>definitions[tab.value]),fields=computed(()=>(current.value.fields||[]).map(f=>({key:f[0],label:f[1],type:f[2],required:f[3]}))),columns=computed(()=>(current.value.columns||[]).map(c=>({key:c[0],label:c[1]})));
    const pageModule=computed(()=>['houses','residents','repairs','complaints','bills','posts','audit'].includes(tab.value)?tab.value:'');
    const activeMemberships=computed(()=>context.memberships.filter(m=>m.status===1&&String(m.communityId)===communityId.value&&(!m.expiresAt||new Date(m.expiresAt)>new Date())));
    const statusOptions=computed(()=>tab.value==='bills'?[{value:0,label:'待虚拟缴费'},{value:1,label:'已虚拟缴费'}]:tab.value==='residents'?[{value:0,label:'待审核'},{value:1,label:'已认证'},{value:2,label:'已驳回'},{value:3,label:'已迁出'}]:[0,1,2,3].map(value=>({value,label:statusText(value)})));
    function options(f){if(f.key==='houseId')return context.catalog.map(h=>({value:h.id,label:h.communityName+' · '+address(h)}));if(f.key==='relation')return [{value:'OWNER',label:'业主'},{value:'TENANT',label:'租户'},{value:'FAMILY',label:'家庭成员'}];if(f.key==='basis')return [{value:'HOUSE',label:'按户'},{value:'AREA',label:'按面积'}];if(f.key==='facilityId')return facilities.value.map(x=>({value:x.id,label:x.name+' · '+x.location}));if(f.key==='repairType')return REPAIR_TYPES.map(value=>({value,label:value}));return [];}
    function address(r){return [r.buildingNo,r.unit,r.roomNum].filter(Boolean).join('-');}
    function metric(v,empty='暂无记录'){return v==null?empty:Number(v).toFixed(1);}
    function cell(r,c){const v=r[c.key];if(c.key==='status'){if(['housing','memberships','residents'].includes(tab.value))return ['待审核','已认证','已驳回','已迁出'][v];if(tab.value==='inspections')return v===1?'已完成':'待执行';if(tab.value==='reports')return ['待处理','已下架','不予下架'][v];return statusText(v);}if(c.key==='payStatus')return v===1?'已虚拟缴费':'待虚拟缴费';if(c.key==='relation')return {OWNER:'业主',TENANT:'租户',FAMILY:'家庭成员'}[v]||v;if(['overdue','pinned','read'].includes(c.key))return v?'是':'否';if(c.key==='basis')return v==='AREA'?'按面积':'按户';return v==null?'—':v;}
    function resetDraft(){Object.keys(draft).forEach(k=>delete draft[k]);editing.value=false;}
    function scope(){if(communityId.value)localStorage.setItem(sk('communityId'),communityId.value);else localStorage.removeItem(sk('communityId'));if(houseId.value)localStorage.setItem(sk('houseId'),houseId.value);else localStorage.removeItem(sk('houseId'));}
    async function refreshContext(){const data=await http.get(base+'/context');Object.assign(context,data);communityId.value=data.communityId?String(data.communityId):'';houseId.value=data.houseId?String(data.houseId):'';scope();if(!tabs.value.some(t=>t.key===tab.value))tab.value=tabs.value[0]?.key||"password";}
    async function changeCommunity(){houseId.value='';scope();page.value=1;await load();location.reload();}
    async function changeHouse(){scope();page.value=1;await load();}
    async function useHouse(m){communityId.value=String(m.communityId);houseId.value=String(m.houseId);scope();const me=await http.get(apiBase()+'/me');saveSession(me);location.reload();}
    async function select(key){tab.value=key;page.value=1;Object.assign(filters,{keyword:'',buildingNo:'',status:'',start:'',end:''});resetDraft();await load();}
    async function load(){loading.value=true;error.value='';try{
      if(pageModule.value){const data=await http.get(base+'/page/'+pageModule.value+queryString(Object.assign({page:page.value,size:20},filters)));rows.value=data.records;total.value=data.total;}
      else if(tab.value==='overview')overview.value=await http.get(base+'/overview'+queryString(filters));
      else if(tab.value==='communities')rows.value=context.communities;
      else if(['housing','memberships'].includes(tab.value)){rows.value=await http.get(base+'/memberships');if(resident)context.memberships=rows.value;}
      else if(tab.value==='billing'){feeRules.value=await http.get(base+'/fee-rules');rows.value=feeRules.value;}
      else if(['notices','messages','reports','facilities','inspections'].includes(tab.value))rows.value=await http.get(base+'/'+tab.value);
      else rows.value=[];
      if(tab.value==='inspections')facilities.value=await http.get(base+'/facilities');
      if(tab.value==='bills')payments.value=await http.get(base+'/payments');
    }catch(e){error.value=e.message;rows.value=[];}finally{loading.value=false;}}
    async function query(){page.value=1;await load();}async function turn(n){page.value+=n;await load();}
    async function run(action,message){if(saving.value)return;saving.value=true;error.value='';notice.value='';try{await action();notice.value=message;await load();}catch(e){error.value=e.message;}finally{saving.value=false;}}
    async function submit(){const endpoint={communities:'communities',houses:'houses',housing:'memberships',billing:'fee-rules',facilities:'facilities',inspections:'inspections',password:'password',notices:'notices'}[tab.value]||'work/'+(tab.value==='repairs'?'repair':'complaint');const body=Object.assign({},draft);if(body.area)body.area=Number(body.area);if(body.price)body.price=Number(body.price);await run(async()=>{await http.post(base+'/'+endpoint,body);if(tab.value==='password'){clearSession();router.replace('/login');}resetDraft();if(tab.value==='communities')await refreshContext();},tab.value==='housing'?'申请已提交，请等待物业审核':'保存成功');}
    function edit(r){resetDraft();Object.assign(draft,r);editing.value=true;window.scrollTo({top:0,behavior:'smooth'});}
    async function upload(e,key){const f=e.target.files[0];if(f)try{draft[key]=await http.upload(f);notice.value='图片已上传';}catch(err){error.value=err.message;}}
    async function review(r,status){const reason=prompt('填写审核或迁出理由');if(reason)await run(()=>http.post(base+'/memberships/'+r.id+'/review',{status,reason}),'认证结果已保存');}
    async function leave(r){if(confirm('解绑后不能继续访问该房屋的账单和服务，是否继续？'))await run(async()=>{await http.post(base+'/memberships/'+r.id+'/leave');localStorage.removeItem(sk('communityId'));localStorage.removeItem(sk('houseId'));await refreshContext();},'关系已终止');}
    const kind=()=>tab.value==='repairs'?'repair':'complaint';
    async function history(r){try{histories.value=await http.get(base+'/work/'+kind()+'/'+r.id+'/history');historyDialog.value.showModal();}catch(e){error.value=e.message;}}
    async function handle(r,status){const feedback=prompt(status===2?'填写完成反馈':'填写受理说明','');if(feedback===null)return;await run(()=>http.post(base+'/work/'+kind()+'/'+r.id+'/handle',{status,feedbackText:feedback,reply:feedback}),'处理记录已保存');}
    async function confirmOrder(r,resolved){const reason=resolved?'':prompt('填写未解决原因');if(!resolved&&!reason)return;await run(()=>http.post(base+'/work/'+kind()+'/'+r.id+'/confirm',{resolved,reason}),'确认结果已保存');}
    async function evaluate(r){const score=prompt('请填写 1 至 5 分');if(score)await run(()=>http.put(apiBase()+'/repairs/'+r.id+'/evaluate',{evaluate:score}),'评分已提交');}
    async function pay(r){if(confirm('确认虚拟缴费 '+r.money+' 元？本操作不会扣除真实资金。'))await run(async()=>{const p=await http.post(base+'/bills/'+r.id+'/pay');notice.value='虚拟缴费成功：'+p.receiptNo;},'虚拟缴费成功，请查看凭证');}
    async function previewBills(){await run(async()=>{preview.value=await http.post(base+'/bill-preview',batch);},'预览完成');}
    async function generateBills(){if(confirm('确认按预览结果生成当前小区账单？'))await run(async()=>{const n=await http.post(base+'/bill-generate',batch);preview.value=[];notice.value='新增 '+n+' 笔账单';},'账单已生成，重复记录已跳过');}
    async function markNotice(r){await run(()=>http.post(base+'/notices/'+r.id+'/read',{}),'已标记阅读');}async function markMessage(r){await run(()=>http.post(base+'/messages/'+r.id+'/read',{}),'已标记阅读');}
    async function removePost(r){if(confirm('只能撤回本人帖子，是否继续？'))await run(()=>http.del(base+'/content/post/'+r.id),'已撤回');}async function reportPost(r){const reason=prompt('填写举报理由');if(reason)await run(()=>http.post(base+'/content/post/'+r.id+'/report',{reason}),'举报已提交');}
    async function resolveReport(r){const reason=prompt('填写处置理由');if(reason)await run(()=>http.post(base+'/reports/'+r.id+'/handle',{hide:confirm('是否下架被举报内容？取消表示不予下架。'),reason}),'处置已记录');}
    async function finishInspection(r){const resultText=prompt('填写巡检结果');if(resultText)await run(()=>http.post(base+'/inspections/'+r.id+'/complete',{resultText,abnormal:confirm('是否发现异常并转维修工单？')}),'巡检结果已保存');}
    async function residentState(r){const enabled=confirm('确定恢复该住户？选择取消后将再次确认是否停用。');if(!enabled&&!confirm('确定停用该住户账号？'))return;await run(()=>http.post(base+'/resident-status/'+r.userId,{status:enabled?1:0}),'账号状态已更新');}
    async function resetResident(r){const password=prompt("设置住户新密码（6～32位），并请住户登录后自行修改");if(password)await run(()=>http.post(base+"/resident-password/"+r.userId,{password}),"密码已重置，旧登录凭证失效");}
    async function download(){try{const response=await fetch(base+'/export/'+tab.value+queryString(filters),{headers:{Authorization:'Bearer '+session().token,'X-Community-Id':communityId.value}});if(!response.ok)throw new Error('导出失败，请确认权限');const blob=await response.blob(),url=URL.createObjectURL(blob),a=document.createElement('a');a.href=url;a.download=tab.value+'.csv';a.click();URL.revokeObjectURL(url);}catch(e){error.value=e.message;}}
    const codeCool=ref(0);let codeTimer=null;
    const codeText=computed(()=>codeCool.value>0?codeCool.value+' 秒':'获取验证码');
    async function sendPasswordCode(){
      error.value='';notice.value='';
      try{
        const profile=await http.get(apiBase()+'/profile');
        const phone=profile&&profile.phone?String(profile.phone):'';
        if(!/^\d{11}$/.test(phone)){error.value='该账号未绑定 11 位手机号，无法发送验证码';return;}
        const data=await http.post('/api/resident/sms-code/send',{phone:phone,scene:'PASSWORD_CHANGE'});
        codeCool.value=60;
        if(codeTimer)clearInterval(codeTimer);
        codeTimer=setInterval(()=>{codeCool.value-=1;if(codeCool.value<=0){clearInterval(codeTimer);codeTimer=null;}},1000);
        if(data&&data.demoCode){draft.code=data.demoCode;notice.value='当前为演示发送（未接入短信），验证码已自动填入';}
        else notice.value='验证码已发送到 '+(data&&data.maskedPhone?data.maskedPhone:'绑定手机');
      }catch(e){error.value=e.message;}
    }
    onMounted(async()=>{try{await refreshContext();await load();}catch(e){error.value=e.message;}});
    return {resident,admin,tabs,tab,current,context,communityId,houseId,activeMemberships,rows,error,notice,loading,saving,draft,editing,filters,page,total,fields,columns,pageModule,statusOptions,overview,feeRules,payments,preview,histories,historyDialog,batch,options,address,metric,cell,resetDraft,select,changeCommunity,changeHouse,useHouse,load,query,turn,submit,edit,upload,review,leave,history,handle,confirmOrder,evaluate,pay,previewBills,generateBills,markNotice,markMessage,removePost,reportPost,resolveReport,finishInspection,residentState,resetResident,download,codeCool,codeText,sendPasswordCode};
  }
};
