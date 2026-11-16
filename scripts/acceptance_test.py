"""Run against an isolated, running test instance. Uses only Python's standard library."""
import argparse, concurrent.futures, json, os, re, time, urllib.request, urllib.error, urllib.parse
from pathlib import Path
parser=argparse.ArgumentParser();parser.add_argument('--base-url',default='http://127.0.0.1:18080');args=parser.parse_args()
BASE=args.base_url.rstrip('/'); checks=[]; stamp=str(int(time.time()))[-8:]; PASSWORD='GradTest!2026'
def call(path,method='GET',body=None,token=None,community=None,house=None,ok=True,retry=0):
 headers={'Content-Type':'application/json'}
 if token:headers['Authorization']='Bearer '+token
 if community:headers['X-Community-Id']=str(community)
 if house:headers['X-House-Id']=str(house)
 req=urllib.request.Request(BASE+urllib.parse.quote(path,safe='/?=&%'),data=None if body is None else json.dumps(body,ensure_ascii=False).encode(),headers=headers,method=method)
 try:
  with urllib.request.urlopen(req,timeout=20) as response:data=json.load(response)
 except urllib.error.HTTPError as error:data=json.loads(error.read())
 if data.get('code')==429 and retry<4:
  time.sleep(15);return call(path,method,body,token,community,house,ok,retry+1)
 if ok:assert data.get('code')==200,(path,data)
 else:assert data.get('code') not in (200,429),(path,'unexpected success or rate-limit masking')
 return data.get('data') if ok else data
def passed(name):checks.append(name);print('PASS '+name,flush=True)
def login(role,user,password=PASSWORD):return call('/api/'+role+'/login','POST',{'username':user,'password':password})['token']
def business(role,path,method='GET',body=None,token=None,c=None,h=None,ok=True):return call('/api/'+role+'/business'+path,method,body,token,c,h,ok)
admin_name=re.search(r'SUPER_ADMIN_USERNAME = "([^"]+)"',Path('src/main/java/com/community/common/Constants.java').read_text(encoding='utf-8')).group(1)
admin_password = os.environ.get('TEST_ADMIN_PASSWORD') or os.environ['SUPER_ADMIN_PASSWORD']
admin=login('admin',admin_name,admin_password);passed('administrator login')
call('/api/admin/property-account-limit','PUT',{'limit':99},admin)
ca=business('admin','/communities','POST',{'name':'验收甲'+stamp,'address':'测试甲小区','contact':'物业甲'},admin)
cb=business('admin','/communities','POST',{'name':'验收乙'+stamp,'address':'测试乙小区'},admin);passed('two independent communities')
def property_user(label,c):
 username='p'+label+stamp
 result=call('/api/admin/property-users','POST',{'username':username,'password':PASSWORD,'realName':'物业'+label},admin)
 assert result.get('password','')==''
 business('admin','/property-scopes/'+str(result['userId']),'POST',[c],admin)
 return username,result['userId'],login('property',username)
pa_name,pa_id,pa=property_user('a',ca);pb_name,pb_id,pb=property_user('b',cb);passed('property accounts and scope grants')
ha=business('property','/houses','POST',{'buildingNo':'1号楼','unit':'1','roomNum':'101','area':100},pa,ca)
hb=business('property','/houses','POST',{'buildingNo':'1号楼','unit':'1','roomNum':'101','area':80},pb,cb)
business('property','/houses','POST',{'buildingNo':'1号楼','unit':'1','roomNum':'101','area':100},pa,ca,ok=False);passed('same address across communities; duplicate archive blocked')
business('property','/context',token=pa,c=cb,ok=False)
business('property','/houses','POST',{'id':hb,'buildingNo':'2号楼','unit':'1','roomNum':'102','area':80},pa,ca,ok=False);passed('cross-community header and detail mutation blocked')
def sms_code(phone,scene):
 return call('/api/resident/sms-code/send','POST',{'phone':phone,'scene':scene})['demoCode']
def register(label,house,phone):
 user='r'+label+stamp
 body={'username':user,'password':PASSWORD,'houseId':house,'relation':'OWNER','buildingOwner':'测试住户','buildingNo':'1号楼','unit':'1','roomNum':'101','phone':phone,'emergencyPhone':'13900000000','email':user+'@example.test','checkInTime':'2026-10-01','area':100,'ownerName':'测试业主','idCard':'123456789012345678901','code':sms_code(phone,'REGISTER')}
 call('/api/resident/register','POST',body);return user,login('resident',user)
phone_a='13'+stamp+'1';phone_b='13'+stamp+'2'
ra_name,ra=register('a',ha,phone_a);rb_name,rb=register('b',hb,phone_b)
assert not call('/api/resident/me',token=ra)['profileCompleted']
business('resident','/page/bills',token=ra,ok=False);passed('registration requests require approval before service access')
ma=business('property','/memberships',token=pa,c=ca)[0];mb=business('property','/memberships',token=pb,c=cb)[0]
business('property','/memberships/'+str(ma['id'])+'/review','POST',{'status':1,'reason':'资料核验通过'},pa,ca)
business('property','/memberships/'+str(mb['id'])+'/review','POST',{'status':1,'reason':'资料核验通过'},pb,cb)
assert call('/api/resident/me',token=ra,community=ca,house=ha)['profileCompleted'];passed('approval enables authenticated room access')
business('resident','/context',token=ra,c=cb,ok=False)
business('resident','/context',token=ra,c=ca,h=hb,ok=False);passed('resident cross-community and cross-house access blocked')
repair=business('resident','/work/repair','POST',{'repairType':'水电维修','description':'水管漏水','appointmentAt':'2030-01-01T10:00:00'},ra,ca,ha)
business('property',f'/work/repair/{repair}/handle','POST',{'status':2,'feedbackText':'未受理直接完成'},pa,ca,ok=False)
business('property',f'/work/repair/{repair}/handle','POST',{'status':1,'feedbackText':'预约已确认'},pa,ca)
business('property',f'/work/repair/{repair}/handle','POST',{'status':2,'feedbackText':'更换水管，等待确认'},pa,ca)
business('resident',f'/work/repair/{repair}/confirm','POST',{'resolved':False,'reason':'仍有漏水'},ra,ca,ha)
business('property',f'/work/repair/{repair}/handle','POST',{'status':2,'feedbackText':'再次维修完成'},pa,ca)
business('resident',f'/work/repair/{repair}/confirm','POST',{'resolved':True},ra,ca,ha)
call(f'/api/resident/repairs/{repair}/evaluate','PUT',{'evaluate':'5'},ra,ca,ha)
call(f'/api/resident/repairs/{repair}/evaluate','PUT',{'evaluate':'4'},ra,ca,ha,False)
assert len(business('resident',f'/work/repair/{repair}/history',token=ra,c=ca,h=ha))==6
business('property',f'/work/repair/{repair}/history',token=pb,c=cb,ok=False);passed('repair lifecycle, reopening, history, single evaluation and detail isolation')
complaint=call('/api/resident/complaints','POST',{'category':'环境卫生','content':'楼道需要清洁'},ra,ca,ha)
call(f'/api/property/complaints/{complaint}/handle','PUT',{'status':1,'reply':'已安排保洁'},pa,ca)
call(f'/api/property/complaints/{complaint}/handle','PUT',{'status':2,'reply':'已完成清洁'},pa,ca)
business('resident',f'/work/complaint/{complaint}/confirm','POST',{'resolved':True},ra,ca,ha);passed('complaint classification, replies and resident confirmation')
rule=business('property','/fee-rules','POST',{'name':'物业费','price':'2.50','basis':'AREA'},pa,ca)
batch={'ruleId':rule,'yearMonth':'2026-10','dueDate':'2026-10-01'}
preview=business('property','/bill-preview','POST',batch,pa,ca);assert float(preview[0]['amount'])==250
assert business('property','/bill-generate','POST',batch,pa,ca)==1
assert business('property','/bill-generate','POST',batch,pa,ca)==0;passed('area-based preview and idempotent batch billing')
bill=business('resident','/page/bills',token=ra,c=ca,h=ha)['records'][0]
assert business('resident','/page/bills',token=rb,c=cb,h=hb)['total']==0
call(f'/api/resident/bills/{bill["id"]}/pay','PUT',{},rb,cb,hb,False)
def pay():return business('resident',f'/bills/{bill["id"]}/pay','POST',{},ra,ca,ha)
with concurrent.futures.ThreadPoolExecutor(max_workers=3) as pool:receipts=list(pool.map(lambda _:pay(),range(3)))
assert len({p['receiptNo'] for p in receipts})==1 and receipts[0]['method']=='VIRTUAL'
assert len(business('resident','/payments',token=ra,c=ca,h=ha))==1;passed('virtual receipt, concurrent duplicate payment and bill ownership')
notice=business('property','/notices','POST',{'title':'停水通知','content':'明日检修','buildingNo':'1号楼','pinned':True,'expiresAt':'2030-01-01T10:00:00'},pa,ca)
assert len(business('resident','/notices',token=ra,c=ca,h=ha))==1
assert not business('resident','/notices',token=rb,c=cb,h=hb)
business('resident',f'/notices/{notice}/read','POST',{},ra,ca,ha)
assert business('resident','/notices',token=ra,c=ca,h=ha)[0]['read'];passed('scoped notice targeting and personal read status')
message=business('resident','/messages',token=ra,c=ca,h=ha)[0]
business('resident',f'/messages/{message["id"]}/read','POST',{},rb,cb,hb,False)
business('resident',f'/messages/{message["id"]}/read','POST',{},ra,ca,ha);passed('notifications and message ownership')
call('/api/resident/posts','POST',{'content':'邻里交流测试'},ra,ca,ha)
post=business('resident','/page/posts',token=ra,c=ca,h=ha)['records'][0]
business('resident',f'/content/post/{post["id"]}/report','POST',{'reason':'演示举报流程'},ra,ca,ha)
report=business('property','/reports',token=pa,c=ca)[0]
business('property',f'/reports/{report["id"]}/handle','POST',{'hide':True,'reason':'演示下架'},pa,ca)
assert business('resident','/page/posts',token=ra,c=ca,h=ha)['total']==0
call(f'/api/resident/posts/{post["id"]}/like','POST',{},ra,ca,ha,False);passed('content reporting, moderation and hidden-content access blocked')
facility=business('property','/facilities','POST',{'name':'一号电梯','location':'1号楼','category':'电梯'},pa,ca)
task=business('property','/inspections','POST',{'facilityId':facility,'dueAt':'2030-01-01T10:00:00'},pa,ca)
business('property',f'/inspections/{task}/complete','POST',{'resultText':'异常噪音，需要维修','abnormal':True},pa,ca)
inspected=business('property','/inspections',token=pa,c=ca)[0];assert inspected['repairId']
facility_repair=inspected['repairId'];business('property',f'/work/repair/{facility_repair}/handle','POST',{'status':2,'feedbackText':'检修完成'},pa,ca)
assert business('property','/page/repairs',token=pa,c=ca)['total']==2;passed('facility archive, inspection and abnormal-to-repair link')
more=business('resident','/memberships','POST',{'houseId':hb,'relation':'TENANT','expiresAt':'2030-01-01T10:00:00'},ra,ca,ha)
business('property',f'/memberships/{more}/review','POST',{'status':1,'reason':'租户入住核验通过'},pb,cb)
assert len(business('resident','/context',token=ra,c=cb,h=hb)['communities'])==2
business('resident',f'/memberships/{more}/leave','POST',{},ra,cb,hb)
business('resident','/context',token=ra,c=cb,h=hb,ok=False);passed('multiple houses, tenant relationship, switch and immediate revocation')
overview=business('property','/overview',token=pa,c=ca)
assert overview['residents']==1 and overview['houses']==1 and overview['occupiedHouses']==1
assert float(overview['billing']['virtualReceived'])==250
assert float(overview['repairs']['averageScore'])==5;passed('reconciled residents/houses/occupancy, virtual finance and satisfaction')
page=business('property','/page/repairs?size=1',token=pa,c=ca);assert len(page['records'])==1 and page['total']==2
assert business('property','/page/repairs?keyword=不存在',token=pa,c=ca)['total']==0
assert business('property','/page/audit',token=pa,c=ca)['total']>0;passed('pagination, filtering and scoped audit trail')
ha2=business('property','/houses','POST',{'buildingNo':'2号楼','unit':'1','roomNum':'101','area':60},pa,ca)
same_site=business('resident','/memberships','POST',{'houseId':ha2,'relation':'FAMILY'},ra,ca,ha)
business('property',f'/memberships/{same_site}/review','POST',{'status':1,'reason':'家庭成员认证通过'},pa,ca)
second_order=business('resident','/work/repair','POST',{'repairType':'水电维修','description':'另一套房屋报修'},ra,ca,ha2)
assert not any(r['id']==second_order for r in call('/api/resident/repairs',token=ra,community=ca,house=ha))
business('resident',f'/memberships/{same_site}/leave','POST',{},ra,ca,ha2)
business('resident',f'/work/repair/{second_order}/history',token=ra,c=ca,h=ha,ok=False)
passed('same-community multiple houses and terminated-room work access blocked')
call('/api/admin/grants/'+str(pa_id),'PUT',{'canProcessResident':1,'canEditPage':0,'canCharge':0,'canPublish':0},admin)
business('property','/fee-rules','POST',{'name':'越权收费','price':1,'basis':'HOUSE'},pa,ca,ok=False)
business('property','/notices','POST',{'title':'越权公告','content':'不应发布'},pa,ca,ok=False)
call('/api/admin/grants/'+str(pa_id),'PUT',{'canProcessResident':1,'canEditPage':0,'canCharge':1,'canPublish':1,'canViewResident':0,'canHandleWork':1},admin)
call('/api/property/residents',token=pa,community=ca,ok=False)
assert business('property','/page/repairs',token=pa,c=ca)['total']>=2
call('/api/admin/grants/'+str(pa_id),'PUT',{'canProcessResident':1,'canEditPage':0,'canCharge':1,'canPublish':1,'canViewResident':1,'canHandleWork':1},admin);passed('independent view/work/charge/publish permissions enforced on existing sessions')
res_uid=ma['userId'];business('admin',f'/resident-status/{res_uid}','POST',{'status':0},admin,ca)
call('/api/resident/me',token=ra,ok=False)
business('admin',f'/resident-status/{res_uid}','POST',{'status':1},admin,ca)
ra=login('resident',ra_name);passed('resident disable/restore and session invalidation')
business('resident','/password','POST',{'oldPassword':PASSWORD,'password':'GradChanged!2026','code':sms_code(phone_a,'PASSWORD_CHANGE')},ra,ca,ha)
call('/api/resident/me',token=ra,ok=False)
ra=login('resident',ra_name,'GradChanged!2026');passed('self password change and old-token revocation')
business('admin',f'/resident-password/{res_uid}','POST',{'password':'GradAdminReset!2026'},admin,ca)
call('/api/resident/me',token=ra,ok=False);ra=login('resident',ra_name,'GradAdminReset!2026');passed('administrator resident password reset and token revocation')
phone=phone_b;code=call('/api/resident/forgot/send','POST',{'phone':phone})['demoCode']
call('/api/resident/forgot/reset','POST',{'phone':phone,'code':code,'password':'GradReset!2026'})
call('/api/resident/me',token=rb,ok=False);rb=login('resident',rb_name,'GradReset!2026');passed('demo password recovery and session invalidation')
sessions={'admin':{'token':admin,'username':admin_name,'roleCode':'SUPER_ADMIN'},'property':{'token':pa,'username':pa_name,'roleCode':'PROPERTY','canProcessResident':True,'canCharge':True,'canPublish':True,'communityId':ca},'resident':{'token':ra,'username':ra_name,'roleCode':'RESIDENT','profileCompleted':True,'communityId':ca,'houseId':ha}}
Path('target/acceptance-sessions.json').write_text(json.dumps(sessions),encoding='utf-8')
Path('target/acceptance-results.json').write_text(json.dumps({'passed':len(checks),'checks':checks,'baseUrl':BASE},ensure_ascii=False,indent=2),encoding='utf-8')
print(f'{len(checks)} scenario groups passed. Isolated test data retained for browser validation.')
