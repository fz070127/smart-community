import fs from 'node:fs';
import path from 'node:path';
import {createRequire} from 'node:module';
import assert from 'node:assert/strict';
import {spawnSync} from 'node:child_process';
const base=process.env.TEST_BASE_URL||'http://127.0.0.1:18080',root=process.cwd(),mini=path.join(root,'miniprogram');
// The compiled artifacts and the session file live under target/, which is a build
// directory and may not exist in a fresh checkout.
fs.mkdirSync(path.join(root,'target'),{recursive:true});
const sessions=JSON.parse(fs.readFileSync('target/acceptance-sessions.json','utf8'));
const files=(dir,ext)=>fs.readdirSync(dir,{withFileTypes:true}).flatMap(e=>e.isDirectory()?files(path.join(dir,e.name),ext):e.name.endsWith(ext)?[path.join(dir,e.name)]:[]);
const compiler='E:/微信web开发者工具/resources/app.asar.unpacked/node_modules/wcc-exec';
// stdio:'inherit' keeps children off piped handles (a confined sandbox blocks those),
// and the WeChat compilers write their result to the -o file, so the exit code plus a
// non-empty artifact still proves every template and stylesheet compiled.
for(const [name,extension,out] of [['wcc.exe','.wxml','compiled-wxml.js'],['wcsc.exe','.wxss','compiled-wxss.js']]){
 const target=path.join(root,'target',out),sources=files(mini,extension);
 const result=spawnSync(path.join(compiler,name),['-o',target,...sources.map(f=>path.relative(mini,f).replaceAll('\\','/'))],{cwd:mini,stdio:'inherit'});
 assert.equal(result.status,0,name+' compilation exited with '+(result.error?result.error.code:result.status));
 assert.ok(fs.existsSync(target)&&fs.statSync(target).size>0,name+' produced no compiled output');
 console.log('PASS '+sources.length+' '+extension+' files compiled by WeChat compiler');
}
for(const file of files(mini,'.js'))assert.equal(spawnSync(process.execPath,['--check',file],{stdio:'inherit'}).status,0,file);
const config=JSON.parse(fs.readFileSync(path.join(mini,'app.json'),'utf8'));for(const p of config.pages)for(const ext of ['.js','.json','.wxml'])assert(fs.existsSync(path.join(mini,p+ext)),p+ext);
let pageDefinition;const storage=new Map();const redirected=[];
for(const [key,value] of Object.entries(sessions.resident))storage.set('resident:'+key,typeof value==='boolean'?(value?'1':'0'):String(value));
global.getCurrentPages=()=>[{route:'pages/services/index'}];
global.Page=definition=>{pageDefinition=definition;};
global.wx={getStorageSync:key=>storage.get(key),setStorageSync:(key,value)=>storage.set(key,value),removeStorageSync:key=>storage.delete(key),reLaunch:args=>redirected.push(args.url),redirectTo:args=>redirected.push(args.url),switchTab:args=>redirected.push(args.url),showModal:args=>args.success({confirm:true,content:'小程序验收操作'}),showActionSheet:args=>args.success({tapIndex:4}),showToast:()=>{},request:async options=>{
 const u=new URL(options.url),method=options.method||'GET';try{const response=await fetch(base+u.pathname+u.search,{method,headers:options.header,body:method==='GET'?undefined:JSON.stringify(options.data||{})});options.success({data:await response.json()});}catch(e){options.fail({errMsg:e.message});}
}};
const require=createRequire(import.meta.url);require('../miniprogram/pages/services/index.js');
const page=Object.assign({},pageDefinition,{data:structuredClone(pageDefinition.data),setData(patch){Object.assign(this.data,patch);}});
const pause=ms=>new Promise(r=>setTimeout(r,ms));async function wait(condition){for(let i=0;i<100;i++){if(condition())return;await pause(50);}throw new Error('Mini-program state condition failed: '+page.data.error);}
async function api(role,url,method='GET',body,community=sessions.resident.communityId,house=sessions.resident.houseId){const response=await fetch(base+'/api/'+role+url,{method,headers:{'Content-Type':'application/json',Authorization:'Bearer '+sessions[role].token,'X-Community-Id':String(community),'X-House-Id':String(house)},body:method==='GET'?undefined:JSON.stringify(body||{})});const value=await response.json();assert.equal(value.code,200,url+': '+value.msg);return value.data;}
const checks=[];function pass(label){checks.push(label);console.log('PASS '+label);}
page.onShow();await wait(()=>!page.data.loading&&page.data.context.catalog.length>0);assert.equal(page.data.error,'');pass('context, authorized community and room selection');
for(const tab of [0,1,2,3,4,5,6,7]){page.select({currentTarget:{dataset:{tab}}});await pause(100);await wait(()=>!page.data.loading);assert.equal(page.data.error,'');}pass('all eight service tabs load against running backend');
page.select({currentTarget:{dataset:{tab:1}}});await wait(()=>!page.data.loading);page.data.form={description:'小程序运行验收报修'};await page.run(()=>Promise.resolve(),'');page.data.form={description:'小程序运行验收报修'};page.submitWork();await wait(()=>!page.data.saving);assert.equal(page.data.error,'');assert(page.data.rows.some(r=>r.description==='小程序运行验收报修'));pass('repair submit through page method and live API');
const repair=page.data.rows.find(r=>r.description==='小程序运行验收报修');page.history({currentTarget:{dataset:{id:repair.id}}});await wait(()=>page.data.showHistory);assert(page.data.histories.length>0);page.closeHistory();pass('work-order history display');
page.select({currentTarget:{dataset:{tab:2}}});await wait(()=>!page.data.loading);page.data.form={category:'环境卫生',content:'小程序验收投诉'};page.submitWork();await wait(()=>!page.data.saving);assert.equal(page.data.error,'');pass('complaint classification and submit');
const bill=await api('property','/bills','POST',{houseId:sessions.resident.houseId,feeType:'小程序虚拟缴费'+Date.now(),money:3,yearMonth:'2026-10'});
page.select({currentTarget:{dataset:{tab:3}}});await wait(()=>!page.data.loading);page.pay({currentTarget:{dataset:{id:bill}}});await wait(()=>!page.data.saving);assert.equal(page.data.error,'');assert(page.data.payments.some(p=>p.billId===bill&&p.method==='VIRTUAL'));pass('virtual payment confirmation and receipt display');
const notice=await api('property','/business/notices','POST',{title:'小程序阅读验收',content:'阅读记录独立保存'});page.select({currentTarget:{dataset:{tab:4}}});await wait(()=>!page.data.loading);page.markRead({currentTarget:{dataset:{id:notice}}});await wait(()=>!page.data.saving);assert(page.data.rows.find(r=>r.id===notice).read);pass('notice read action');
page.select({currentTarget:{dataset:{tab:5}}});await wait(()=>!page.data.loading);const message=page.data.rows.find(r=>!r.readAt);assert(message);page.markRead({currentTarget:{dataset:{id:message.id}}});await wait(()=>!page.data.saving);assert(page.data.rows.find(r=>r.id===message.id).readAt);pass('message read action');
for(const file of files(mini,'.wxml')){
 const script=file.replace('.wxml','.js');if(!fs.existsSync(script))continue;const source=fs.readFileSync(script,'utf8');const markup=fs.readFileSync(file,'utf8');for(const [,method] of markup.matchAll(/(?:bind|catch)(?:tap|input|change|submit|blur)="([A-Za-z_]\w*)"/g))assert(new RegExp('(?:'+method+'\\s*:\\s*function|'+method+'\\s*\\()').test(source),file+' missing '+method);
}pass('registered pages, JavaScript syntax and event bindings');
fs.writeFileSync('target/miniprogram-results.json',JSON.stringify({passed:checks.length,checks,compiledPages:config.pages.length},null,2));
console.log(checks.length+' mini-program runtime-adapter scenario groups passed. No production endpoint was contacted.');
