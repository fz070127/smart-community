var api=require('../../utils/api');
var auth=require('../../utils/auth');
var util=require('../../utils/util');
var BASE='/api/resident/business';
Page({
 data:{tabs:['房屋与家庭','报修','投诉','虚拟缴费','公告','消息','交流管理','修改密码'],tab:0,context:{communities:[],memberships:[],catalog:[]},communities:[],houses:[],catalog:[],communityIndex:0,houseIndex:0,catalogIndex:0,relations:['业主','租户','家庭成员'],relationIndex:0,repairTypes:util.REPAIR_TYPES,typeIndex:0,form:{},rows:[],payments:[],histories:[],showHistory:false,page:1,total:0,keyword:'',loading:false,saving:false,error:'',notice:'',cool:0,sendText:'获取验证码'},
 onShow:function(){if(!auth.requireLogin())return;this.initialize();},
 initialize:function(){var that=this;this.setData({loading:true,error:''});api.get(BASE+'/context').then(function(ctx){
  var current=String(ctx.communityId||'');if(current)wx.setStorageSync('resident:communityId',current);else wx.removeStorageSync('resident:communityId');if(ctx.houseId)wx.setStorageSync('resident:houseId',String(ctx.houseId));else wx.removeStorageSync('resident:houseId');
  var houses=(ctx.memberships||[]).map(function(m){m.houseLabel=util.houseLabel(m);return m;}).filter(function(m){return m.status===1&&String(m.communityId)===current&&(!m.expiresAt||new Date(m.expiresAt)>new Date());});
  that.setData({context:ctx,communities:ctx.communities.map(function(c){return c.name;}),houses:houses,catalog:ctx.catalog.map(function(h){return h.communityName+' · '+util.houseLabel(h);}),communityIndex:Math.max(0,ctx.communities.findIndex(function(c){return String(c.id)===current;})),houseIndex:Math.max(0,houses.findIndex(function(h){return h.houseId===ctx.houseId;}))});return that.load();
 }).catch(function(e){that.setData({error:e.message,loading:false});});},
 select:function(e){this.setData({tab:Number(e.currentTarget.dataset.tab),rows:[],form:{},page:1,keyword:'',error:'',notice:''});this.load();},
 community:function(e){var c=this.data.context.communities[Number(e.detail.value)];wx.setStorageSync('resident:communityId',String(c.id));wx.removeStorageSync('resident:houseId');this.initialize();},
 house:function(e){var h=this.data.houses[Number(e.detail.value)];wx.setStorageSync('resident:houseId',String(h.houseId));this.initialize();},
 catalog:function(e){this.setData({catalogIndex:Number(e.detail.value)});},relation:function(e){this.setData({relationIndex:Number(e.detail.value)});},repairType:function(e){this.setData({typeIndex:Number(e.detail.value)});},
 input:function(e){var key=e.currentTarget.dataset.key;if(key==='keyword'){this.setData({keyword:e.detail.value});return;}var form=this.data.form;form[key]=e.detail.value;this.setData({form:form});},
 load:function(){var that=this,tab=this.data.tab;this.setData({loading:true,error:''});var endpoint=['memberships','page/repairs','page/complaints','page/bills','notices','messages','page/posts',''][tab];if(!endpoint){this.setData({loading:false});return Promise.resolve();}
  if([1,2,3,6].indexOf(tab)>=0)endpoint+=api.qs({page:this.data.page,size:20,keyword:this.data.keyword});
  return api.get(BASE+'/'+endpoint).then(function(data){var rows=Array.isArray(data)?data:data.records;rows=rows.map(function(r){r.statusLabel=tab===0?['待审核','已认证','已驳回','已迁出'][r.status]:util.statusText(r.status);r.houseLabel=util.houseLabel(r);return r;});that.setData({rows:rows,total:Array.isArray(data)?rows.length:data.total,loading:false});if(tab===3)return api.get(BASE+'/payments').then(function(p){that.setData({payments:p});});}).catch(function(e){that.setData({loading:false,error:e.message});});
 },
 query:function(){this.setData({page:1});this.load();},next:function(){if(this.data.page*20<this.data.total){this.setData({page:this.data.page+1});this.load();}},previous:function(){if(this.data.page>1){this.setData({page:this.data.page-1});this.load();}},
 run:function(action,message){if(this.data.saving)return;var that=this;this.setData({saving:true,error:'',notice:''});return action().then(function(){that.setData({notice:message,form:{}});return that.load();}).catch(function(e){that.setData({error:e.message});}).then(function(){that.setData({saving:false});});},
 apply:function(){var that=this,h=this.data.context.catalog[this.data.catalogIndex];if(!h){this.setData({error:'请先由物业建立房屋档案'});return;}this.run(function(){return api.post(BASE+'/memberships',{houseId:h.id,relation:['OWNER','TENANT','FAMILY'][that.data.relationIndex],expiresAt:that.data.form.expiresAt||null});},'申请已提交，请等待物业审核');},
 useHouse:function(e){var h=this.data.rows[Number(e.currentTarget.dataset.index)];wx.setStorageSync('resident:communityId',String(h.communityId));wx.setStorageSync('resident:houseId',String(h.houseId));var that=this;api.get('/api/resident/me').then(function(me){auth.saveSession(me);that.initialize();});},
 leave:function(e){var that=this,id=e.currentTarget.dataset.id;wx.showModal({title:'解绑房屋',content:'解绑后不能继续访问该房屋账单与服务。',success:function(r){if(r.confirm)that.run(function(){return api.post(BASE+'/memberships/'+id+'/leave',{}).then(function(){wx.removeStorageSync('resident:communityId');wx.removeStorageSync('resident:houseId');return that.initialize();});},'关系已终止');}});},
 submitWork:function(){var that=this,body=Object.assign({},this.data.form),kind=this.data.tab===1?'repair':'complaint';if(kind==='repair')body.repairType=this.data.repairTypes[this.data.typeIndex];this.run(function(){return api.post(BASE+'/work/'+kind,body);},'工单已提交');},
 upload:function(){var that=this;wx.chooseMedia({count:1,mediaType:['image'],success:function(res){api.upload(res.tempFiles[0].tempFilePath).then(function(url){var form=that.data.form;form[that.data.tab===1?'imgUrl':'attachments']=url;that.setData({form:form,notice:'图片已上传'});}).catch(function(e){that.setData({error:e.message});});}});},
 history:function(e){var that=this,kind=this.data.tab===1?'repair':'complaint';api.get(BASE+'/work/'+kind+'/'+e.currentTarget.dataset.id+'/history').then(function(rows){that.setData({histories:rows,showHistory:true});}).catch(function(e){that.setData({error:e.message});});},closeHistory:function(){this.setData({showHistory:false});},
 confirmOrder:function(e){var that=this,id=e.currentTarget.dataset.id,resolved=e.currentTarget.dataset.resolved==='yes',kind=this.data.tab===1?'repair':'complaint';wx.showModal({title:resolved?'确认已解决':'申请重新处理',content:resolved?'确认该问题已解决？':'请填写未解决原因',editable:!resolved,success:function(r){if(r.confirm)that.run(function(){return api.post(BASE+'/work/'+kind+'/'+id+'/confirm',{resolved:resolved,reason:r.content||''});},'确认结果已保存');}});},
 evaluate:function(e){var that=this,id=e.currentTarget.dataset.id;wx.showActionSheet({itemList:['1分','2分','3分','4分','5分'],success:function(r){that.run(function(){return api.put('/api/resident/repairs/'+id+'/evaluate',{evaluate:String(r.tapIndex+1)});},'评分已提交');}});},
 pay:function(e){var that=this,id=e.currentTarget.dataset.id;wx.showModal({title:'虚拟缴费',content:'本操作不会扣除真实资金，是否确认？',success:function(r){if(r.confirm)that.run(function(){return api.post(BASE+'/bills/'+id+'/pay',{});},'虚拟缴费成功，可查看凭证');}});},
 markRead:function(e){var that=this,type=this.data.tab===4?'notices':'messages';this.run(function(){return api.post(BASE+'/'+type+'/'+e.currentTarget.dataset.id+'/read',{});},'已标记阅读');},
 report:function(e){var that=this,id=e.currentTarget.dataset.id;wx.showModal({title:'举报内容',editable:true,placeholderText:'填写举报理由',success:function(r){if(r.confirm)that.run(function(){return api.post(BASE+'/content/post/'+id+'/report',{reason:r.content});},'举报已提交');}});},
 remove:function(e){var that=this,id=e.currentTarget.dataset.id;wx.showModal({title:'撤回帖子',content:'只能撤回本人帖子，是否继续？',success:function(r){if(r.confirm)that.run(function(){return api.del(BASE+'/content/post/'+id);},'已撤回');}});},
 password:function(){var that=this;this.run(function(){return api.post(BASE+'/password',that.data.form).then(function(){auth.clearSession();wx.reLaunch({url:'/pages/login/index'});});},'密码已更新，请重新登录');},
 sendPasswordCode:function(){
  var that=this;
  if(this.data.cool>0)return;
  api.get('/api/resident/profile').then(function(profile){
   var phone=profile&&profile.phone?String(profile.phone):'';
   if(!/^\d{11}$/.test(phone))throw new Error('该账号未绑定 11 位手机号，无法发送验证码');
   return api.post('/api/resident/sms-code/send',{phone:phone,scene:'PASSWORD_CHANGE'});
  }).then(function(data){
   var patch={error:'',notice:data&&data.maskedPhone?('验证码已发送到 '+data.maskedPhone):'验证码已发送'};
   if(data&&data.demoCode){var form=that.data.form;form.code=data.demoCode;patch.form=form;patch.notice='当前为演示发送（未接入短信），验证码已自动填入';}
   that.setData(patch);that.startCool();
  }).catch(function(e){that.setData({error:e.message});});
 },
 startCool:function(){
  var that=this;
  if(this.coolTimer)clearInterval(this.coolTimer);
  this.setData({cool:60,sendText:'60 秒'});
  this.coolTimer=setInterval(function(){var next=that.data.cool-1;if(next<=0){clearInterval(that.coolTimer);that.coolTimer=null;that.setData({cool:0,sendText:'获取验证码'});}else{that.setData({cool:next,sendText:next+' 秒'});}},1000);
 },
 onUnload:function(){if(this.coolTimer){clearInterval(this.coolTimer);this.coolTimer=null;}}
});
