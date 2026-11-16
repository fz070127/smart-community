import fs from 'node:fs';
import assert from 'node:assert/strict';
const base=process.env.TEST_BASE_URL||'http://127.0.0.1:18080';
const sessions=JSON.parse(fs.readFileSync('target/acceptance-sessions.json','utf8'));
const targets=await (await fetch('http://127.0.0.1:19222/json/new?about:blank',{method:'PUT'})).json();
const ws=new WebSocket(targets.webSocketDebuggerUrl);
await new Promise((resolve,reject)=>{ws.onopen=resolve;ws.onerror=reject;});
let sequence=0;const waiting=new Map();const errors=[];const dialogAnswers=[];
ws.onmessage=e=>{const m=JSON.parse(e.data);if(m.id){const p=waiting.get(m.id);if(p){waiting.delete(m.id);m.error?p.reject(new Error(JSON.stringify(m.error))):p.resolve(m.result);}}else if(m.method==='Runtime.exceptionThrown')errors.push(m.params.exceptionDetails.text+' '+(m.params.exceptionDetails.exception?.description||''));else if(m.method==='Page.javascriptDialogOpening'){const answer=dialogAnswers.shift();if(answer==null){errors.push('Unexpected dialog: '+m.params.message);command('Page.handleJavaScriptDialog',{accept:false});}else command('Page.handleJavaScriptDialog',{accept:true,promptText:answer});}};
function command(method,params={}){const id=++sequence;return new Promise((resolve,reject)=>{waiting.set(id,{resolve,reject});ws.send(JSON.stringify({id,method,params}));});}
async function evaluate(expression){const r=await command('Runtime.evaluate',{expression,returnByValue:true,awaitPromise:true});if(r.exceptionDetails)throw new Error(r.exceptionDetails.exception?.description||r.exceptionDetails.text);return r.result.value;}
const pause=ms=>new Promise(resolve=>setTimeout(resolve,ms));
async function until(expression){for(let i=0;i<80;i++){if(await evaluate(expression))return;await pause(100);}throw new Error('Browser condition failed: '+expression);}
async function click(label,selector='.business-tabs button'){await evaluate(`Array.from(document.querySelectorAll(${JSON.stringify(selector)})).find(x=>x.textContent.trim()===${JSON.stringify(label)}).click()`);await pause(180);await until(`!document.querySelector('.business-desk')?.__vueParentComponent?.setupState.loading`);}
async function shot(name){const r=await command('Page.captureScreenshot',{format:'png',captureBeyondViewport:false});fs.writeFileSync('target/'+name+'.png',Buffer.from(r.data,'base64'));}
await command('Runtime.enable');await command('Page.enable');
await command('Emulation.setDeviceMetricsOverride',{width:1440,height:1050,deviceScaleFactor:1,mobile:false});
const results=[];
for(const role of ['admin','property','resident']){
 await command('Page.navigate',{url:base+'/'+role+'/#/login'});await until(`document.querySelector('.auth-form input')!=null`);
 await evaluate(`(()=>{const s=${JSON.stringify(sessions[role])};for(const [k,v] of Object.entries(s))localStorage.setItem(${JSON.stringify(role+':')}+k,typeof v==='boolean'?(v?'1':'0'):String(v));router.replace('/services');})()`);
 await until(`document.querySelector('.business-desk')!=null`);await pause(600);
 assert.equal(await evaluate(`document.querySelector('.business-desk .err')?.textContent||''`),'',role+' initial desk error');
 const labels=await evaluate(`Array.from(document.querySelectorAll('.business-tabs button')).map(x=>x.textContent.trim())`);
 for(const label of labels){await click(label);const error=await evaluate(`document.querySelector('.business-desk .err')?.textContent||''`);assert.equal(error,'',role+' / '+label);assert(await evaluate(`document.querySelector('.business-heading h2').textContent.length>0`));results.push(role+' / '+label);}
 if(role==='admin'){
  await click('小区档案');const name='浏览器验收'+Date.now();
  await evaluate(`(()=>{const form=document.querySelector('.business-form');const inputs=form.querySelectorAll('input');for(const [i,v] of [[0,${JSON.stringify(name)}],[1,'浏览器操作测试地址']]){inputs[i].value=v;inputs[i].dispatchEvent(new Event('input',{bubbles:true}));}form.dispatchEvent(new Event('submit',{bubbles:true,cancelable:true}));})()`);
  await until(`document.querySelector('.business-table')?.textContent.includes(${JSON.stringify(name)})`);results.push('administrator creates community through visible form');
 }
 if(role==='property')await click('业务统计');
 if(role==='resident')await click('虚拟缴费账单');
 await shot('browser-'+role);
 await command('Emulation.setDeviceMetricsOverride',{width:390,height:844,deviceScaleFactor:1,mobile:true});await pause(200);
 assert(await evaluate(`document.documentElement.scrollWidth<=document.documentElement.clientWidth+2`),role+' page overflows mobile viewport');await shot('browser-'+role+'-mobile');
 await command('Emulation.setDeviceMetricsOverride',{width:1440,height:1050,deviceScaleFactor:1,mobile:false});
}
assert.deepEqual(errors,[],'Browser JavaScript runtime exceptions');
async function desk(role,label){await command('Page.navigate',{url:base+'/'+role+'/?acceptance='+Date.now()+'#/login'});await until(`document.querySelector('.auth-form input')!=null`);await evaluate(`(()=>{const s=${JSON.stringify(sessions[role])};for(const [k,v] of Object.entries(s))localStorage.setItem(${JSON.stringify(role+':')}+k,typeof v==='boolean'?(v?'1':'0'):String(v));router.replace('/services');})()`);await until(`document.querySelector('.business-desk')!=null`);await pause(250);await click(label);}
async function form(values){await evaluate(`(()=>{const root=document.querySelector('.business-form');for(const [label,value] of Object.entries(${JSON.stringify(values)})){const field=Array.from(root.querySelectorAll('label')).find(x=>x.textContent.trim().startsWith(label));const input=field.querySelector('input,select,textarea');input.value=value;input.dispatchEvent(new Event(input.tagName==='SELECT'?'change':'input',{bubbles:true}));}root.requestSubmit();})()`);await until(`document.querySelector('.business-success')!=null || document.querySelector('.business-desk .err')!=null`);assert.equal(await evaluate(`document.querySelector('.business-desk .err')?.textContent||''`),'');}
await desk('resident','报修工单');await form({'报修类型':'水电维修','问题描述':'浏览器完整流程报修'});
await until(`document.querySelector('.business-table').textContent.includes('浏览器完整流程报修')`);results.push('resident submits repair through form');
await desk('property','报修工单');
async function orderButton(text,answer){dialogAnswers.push(answer);await evaluate(`(()=>{const row=Array.from(document.querySelectorAll('tbody tr')).find(x=>x.textContent.includes('浏览器完整流程报修'));Array.from(row.querySelectorAll('button')).find(x=>x.textContent.trim()===${JSON.stringify(text)}).click();})()`);await pause(100);await until(`document.querySelector('.business-success')!=null || document.querySelector('.business-desk .err')!=null`);assert.equal(await evaluate(`document.querySelector('.business-desk .err')?.textContent||''`),'');}
await orderButton('受理','浏览器受理');await orderButton('提交完成反馈','浏览器维修完成');results.push('property accepts and completes repair through visible actions');
await desk('resident','报修工单');await orderButton('确认已解决','');await orderButton('评分','4');results.push('resident confirms and evaluates repair through visible actions');
await desk('property','收费规则与批量出账');const ruleName='浏览器物业费'+Date.now();await form({'收费项目':ruleName,'单价（元）':'2.00','计费方式':'HOUSE'});
await evaluate(`(()=>{const section=Array.from(document.querySelectorAll('.panel')).find(x=>x.textContent.includes('批量出账'));const select=section.querySelector('select');const option=Array.from(select.options).find(x=>x.textContent.includes(${JSON.stringify(ruleName)}));select.value=option.value;select.dispatchEvent(new Event('change',{bubbles:true}));section.querySelector('form').requestSubmit();})()`);
await until(`document.querySelector('.panel .business-table')!=null`);dialogAnswers.push('');await evaluate(`Array.from(document.querySelectorAll('button')).find(x=>x.textContent.trim()==='确认生成').click()`);await pause(100);await until(`document.querySelector('.business-success')?.textContent.includes('账单已生成')`);results.push('property previews and generates bills through forms');
await desk('resident','虚拟缴费账单');dialogAnswers.push('');await evaluate(`(()=>{const row=Array.from(document.querySelectorAll('tbody tr')).find(x=>x.textContent.includes(${JSON.stringify(ruleName)}));Array.from(row.querySelectorAll('button')).find(x=>x.textContent.trim()==='虚拟缴费').click();})()`);await until(`document.querySelector('.business-success')?.textContent.includes('虚拟缴费成功')`);await pause(200);assert(await evaluate(`Array.from(document.querySelectorAll('.panel p')).filter(x=>x.textContent.includes('VIRTUAL-')).length>=2`));results.push('resident performs virtual payment and views receipt');
assert.deepEqual(errors,[],'Browser action exceptions');
fs.writeFileSync('target/browser-results.json',JSON.stringify({passed:results.length,checks:results,exceptions:errors},null,2));
console.log(results.length+' browser page/action checks passed across three roles and mobile layouts.');
await command('Page.close');ws.close();
