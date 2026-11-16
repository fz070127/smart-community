"""Create legacy fixtures ONLY in new test databases, then launch the built app on port 18081."""
from pathlib import Path
import argparse,json,os,re,subprocess,time,urllib.request,urllib.error
parser=argparse.ArgumentParser();parser.add_argument('--defaults-file',required=True);parser.add_argument('--mysql-bin',required=True);args=parser.parse_args()
defaults=str(Path(args.defaults_file).resolve());mysql=str(Path(args.mysql_bin)/'mysql.exe');prefix='codex_legacy_'+time.strftime('%m%d%H%M%S');dbs={role:prefix+'_'+role for role in ['admin','property','resident']}
def sql(text,db=None):
 command=[mysql,'--defaults-extra-file='+defaults,'--default-character-set=utf8mb4','--batch','--skip-column-names']
 if db:command.append(db)
 return subprocess.run(command,input=text.encode(),stdout=subprocess.PIPE,stderr=subprocess.PIPE,check=True).stdout.decode().strip()
for role,db in dbs.items():
 sql('CREATE DATABASE `'+db+'` CHARACTER SET utf8mb4');sql(Path('src/main/resources/schema-'+role+'.sql').read_text(encoding='utf-8'),db)
sql("INSERT INTO sys_user(username,password,role_id,status) VALUES('legacy_admin','LegacyPass!2026',1,1)",dbs['admin'])
sql("INSERT INTO sys_user(id,username,password,role_id,status) VALUES(1,'legacy_property','LegacyPass!2026',2,1);INSERT INTO property_grant(user_id,can_process_resident,account_password) VALUES(1,1,'LegacyPass!2026');INSERT INTO notice(title,content) VALUES('历史公告','保留原公告');",dbs['property'])
sql("INSERT INTO sys_user(id,username,password,role_id,status) VALUES(1,'legacy_resident_a','LegacyPass!2026',3,1),(2,'legacy_resident_b','LegacyPass!2026',3,1);INSERT INTO house(id,unit,room_num,area) VALUES(10,'1','101',100),(20,'1','101',100);INSERT INTO resident_profile(user_id,house_id,building_no,unit,room_num,profile_completed) VALUES(1,10,'1号楼','1','101',1),(2,20,'1号楼','1','101',1);INSERT INTO fee_bill(house_id,fee_type,money,`year_month`) VALUES(20,'历史物业费',99,'2026-08');INSERT INTO repair(user_id,house_id,repair_type,description,status) VALUES(2,20,'水电维修','历史报修',2);",dbs['resident'])
config=Path('target/acceptance.yml').read_text(encoding='utf-8');current=json.loads(Path('target/acceptance-databases.json').read_text())
for role in dbs:config=config.replace(current[role],dbs[role])
config=config.replace('port: 18080','port: 18081').replace('target/acceptance-uploads','target/legacy-uploads').replace('dev-login: false','dev-login: true');Path('target/legacy-acceptance.yml').write_text(config,encoding='utf-8')
settings=subprocess.run(['java','-XshowSettings:properties','-version'],capture_output=True,text=True).stderr;home=re.search(r'java.home = (.+)',settings).group(1).strip();java=str(Path(home)/'bin/java.exe')
process=subprocess.Popen([java,'-jar','target/smart-community-1.0.0.jar','--spring.config.additional-location=file:target/legacy-acceptance.yml'],stdin=subprocess.DEVNULL,stdout=Path('target/legacy-server.log').open('wb'),stderr=subprocess.STDOUT)
try:
 for _ in range(40):
  try:
   with urllib.request.urlopen('http://127.0.0.1:18081/api/health',timeout=2) as r:
    if json.load(r)['data']['ok']:break
  except (urllib.error.URLError,TimeoutError):time.sleep(1)
 else:raise AssertionError('Legacy fixture server did not become ready')
 assert sql('SELECT COUNT(*) FROM house',dbs['resident'])=='2'
 assert sql('SELECT COUNT(*) FROM house WHERE status=1',dbs['resident'])=='1'
 assert sql('SELECT COUNT(*) FROM resident_profile WHERE house_id=10',dbs['resident'])=='2'
 assert sql('SELECT COUNT(*) FROM fee_bill WHERE house_id=10 AND money=99',dbs['resident'])=='1'
 assert sql('SELECT COUNT(*) FROM repair WHERE house_id=10 AND status=3',dbs['resident'])=='1'
 assert sql('SELECT COUNT(*) FROM house_membership WHERE status=1 AND house_id=10',dbs['resident'])=='2'
 assert sql('SELECT COUNT(*) FROM sys_user WHERE username=\'legacy_admin\'',dbs['admin'])=='1'
 assert sql('SELECT COUNT(*) FROM property_scope WHERE property_user_id=1 AND community_id=1',dbs['resident'])=='1'
 assert sql('SELECT COUNT(*) FROM property_grant WHERE account_password IS NOT NULL',dbs['property'])=='0'
 req=urllib.request.Request('http://127.0.0.1:18081/api/admin/login',data=json.dumps({'username':'legacy_admin','password':'LegacyPass!2026'}).encode(),headers={'Content-Type':'application/json'})
 with urllib.request.urlopen(req) as r:assert json.load(r)['code']==200
 def wxpost(endpoint,body):
  request=urllib.request.Request('http://127.0.0.1:18081/api/mp/wx/'+endpoint,data=json.dumps(body).encode(),headers={'Content-Type':'application/json'})
  with urllib.request.urlopen(request) as response:value=json.load(response);assert value['code']==200;return value['data']
 identity=wxpost('login',{'code':'legacy-dev-code','openid':'legacy-dev-identity'})
 assert identity['needBind'] and identity['sessionId']
 bound=wxpost('bind',{'sessionId':identity['sessionId'],'username':'legacy_resident_a','password':'LegacyPass!2026'})
 assert bound['bound'] and bound['token']
 assert wxpost('login',{'code':'legacy-dev-code','openid':'legacy-dev-identity'})['bound']
 Path('target/legacy-results.json').write_text(json.dumps({'passed':12,'checks':['legacy rows preserved','duplicate address archived','profiles canonicalized','bills canonicalized','completed work status upgraded','memberships migrated','legacy administrators preserved','property scope migrated','plaintext grant password erased','legacy account login preserved','development WeChat identity binding','bound development WeChat login'],'prefix':prefix},indent=2),encoding='utf-8')
 print('12 legacy migration/development login checks passed. Original application databases were not touched.')
finally:process.terminate();process.wait(timeout=20)
