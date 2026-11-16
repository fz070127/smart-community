"""短信验证码端到端验收：发送、一次性、场景隔离、重发间隔，以及注册与改密的真实接入。

跑在独立测试实例上（scripts/prepare_acceptance.py + 已构建 jar），不接触真实业务库。
未配置阿里云签名/模板时验证码走演示通道，脚本据此取回明文完成断言。
注册接口有 5 次/分钟的硬限流，为留出余量本套件只发起 2 次注册。
"""
import argparse, json, os, subprocess, time, urllib.error, urllib.request
from pathlib import Path

parser = argparse.ArgumentParser()
parser.add_argument('--base-url', default='http://127.0.0.1:18080')
parser.add_argument('--mysql-bin', default=r'C:\Program Files\MySQL\MySQL Server 8.0\bin')
parser.add_argument('--defaults-file', default='target/acceptance-client.cnf')
parser.add_argument('--databases', default='target/acceptance-databases.json')
parser.add_argument('--sessions', default='target/acceptance-sessions.json')
args = parser.parse_args()

BASE = args.base_url.rstrip('/')
MYSQL = str(Path(args.mysql_bin) / 'mysql.exe')
DEFAULTS = str(Path(args.defaults_file).resolve())
RESIDENT_DB = json.loads(Path(args.databases).read_text(encoding='utf-8'))['resident']
sessions = json.loads(Path(args.sessions).read_text(encoding='utf-8'))
stamp = str(int(time.time()))[-8:]
PASSWORD = 'GradTest!2026'
NEW_PASSWORD = 'SmsAcc!2026'
checks = []


def sql(query):
    result = subprocess.run([MYSQL, '--defaults-extra-file=' + DEFAULTS, '--batch', '--skip-column-names', RESIDENT_DB],
                            input=query, text=True, capture_output=True, check=True)
    return result.stdout.strip()


def raw(path, method='GET', body=None, token=None, community=None):
    headers = {'Content-Type': 'application/json'}
    if token:
        headers['Authorization'] = 'Bearer ' + token
    if community:
        headers['X-Community-Id'] = str(community)
    request = urllib.request.Request(BASE + path, data=None if body is None else json.dumps(body).encode(),
                                     headers=headers, method=method)
    try:
        with urllib.request.urlopen(request, timeout=20) as response:
            return json.load(response)
    except urllib.error.HTTPError as error:
        return json.loads(error.read())


def call(path, method='GET', body=None, token=None, community=None, expect='ok'):
    data = raw(path, method, body, token, community)
    if expect == 'ok':
        assert data.get('code') == 200, (path, data)
        return data['data']
    assert data.get('code') == 500, (path, 'expected a business failure, got', data)
    return data


def demo_code(phone, scene):
    data = call('/api/resident/sms-code/send', 'POST', {'phone': phone, 'scene': scene})
    assert data.get('channel') == 'demo', ('演示通道未生效', data)
    assert data.get('scene') == scene and data.get('expireSeconds') == 300, data
    assert data['maskedPhone'] != phone and '****' in data['maskedPhone'], data
    assert data.get('demoCode') and len(data['demoCode']) == 6, data
    return data['demoCode']


def passed(name):
    checks.append(name)
    print('PASS ' + name, flush=True)


def register_body(code=None):
    body = {'username': username, 'password': PASSWORD, 'houseId': sessions['resident']['houseId'], 'relation': 'OWNER',
            'buildingOwner': '短信验收', 'buildingNo': '1号楼', 'unit': '1', 'roomNum': '101', 'phone': phone,
            'emergencyPhone': '13900000000', 'email': username + '@example.test', 'checkInTime': '2026-10-01',
            'area': 100, 'ownerName': '短信业主', 'idCard': '123456789012345678901'}
    if code is not None:
        body['code'] = code
    return body


ca = sessions['resident']['communityId']
property_token = sessions['property']['token']
phone = '13' + stamp + '5'
username = 'sms' + stamp

# ── 1. 发送：掩码手机号、有效期、演示通道；库里只有摘要 ─────────
code = demo_code(phone, 'REGISTER')
digest = sql("select code_hash from sms_verify_code where phone='" + phone + "' and scene='REGISTER'")
assert len(digest) == 64 and digest != code, digest
passed('发送验证码：返回掩码手机号与有效期，数据库只存 64 位摘要，不含明文')

# ── 2. 重发间隔 ────────────────────────────────────────────────
resend = call('/api/resident/sms-code/send', 'POST', {'phone': phone, 'scene': 'REGISTER'}, expect='fail')
assert '稍后再试' in resend['msg'], resend
passed('同一手机号重发间隔生效')

# ── 3. 场景隔离与空验证码 ──────────────────────────────────────
crossed = call('/api/resident/login-by-code', 'POST', {'phone': phone, 'code': code}, expect='fail')
assert crossed['msg'] == '请先获取验证码', crossed
blank = call('/api/resident/login-by-code', 'POST', {'phone': phone, 'code': ''}, expect='fail')
assert blank['msg'] == '请输入验证码', blank
passed('场景隔离：注册验证码不能用于登录；空验证码被拒绝')

# ── 4. 注册必须携带验证码 ──────────────────────────────────────
missing = call('/api/resident/register', 'POST', register_body(), expect='fail')
assert '验证码' in missing['msg'], missing
passed('注册缺少验证码被拒绝（不是可选开关，而是场景要求）')

# ── 5. 正确验证码注册成功并立即失效 ────────────────────────────
call('/api/resident/register', 'POST', register_body(code))
assert sql("select count(*) from sms_verify_code where phone='" + phone + "' and scene='REGISTER'") == '0'
passed('注册成功，验证码记录随即删除')

# ── 6. 验证码登录：错误拒绝、正确通过、同一验证码不可复用 ──────
user_id = sql("select id from sys_user where username='" + username + "'")
membership = sql("select id from house_membership where user_id=" + user_id + " order by id desc limit 1")
call('/api/property/business/memberships/' + membership + '/review', 'POST',
     {'status': 1, 'reason': '短信验收审核'}, token=property_token, community=ca)
login_code = demo_code(phone, 'LOGIN')
wrong = call('/api/resident/login-by-code', 'POST',
             {'phone': phone, 'code': '000000' if login_code != '000000' else '111111'}, expect='fail')
assert wrong['msg'] == '验证码不正确', wrong
token = call('/api/resident/login-by-code', 'POST', {'phone': phone, 'code': login_code})['token']
assert token
reuse = call('/api/resident/login-by-code', 'POST', {'phone': phone, 'code': login_code}, expect='fail')
assert reuse['msg'] == '请先获取验证码', reuse
passed('验证码登录：错误被拒、正确签发 token、同一验证码无法复用')

# ── 7. 住户改密需要短信二次验证，改密后旧 token 失效 ───────────
without = call('/api/resident/business/password', 'POST',
               {'oldPassword': PASSWORD, 'password': NEW_PASSWORD}, token=token, community=ca, expect='fail')
assert '验证码' in without['msg'], without
call('/api/resident/business/password', 'POST',
     {'oldPassword': PASSWORD, 'password': NEW_PASSWORD, 'code': demo_code(phone, 'PASSWORD_CHANGE')},
     token=token, community=ca)
stale = raw('/api/resident/me', token=token)
assert stale.get('code') == 401, stale
fresh = call('/api/resident/login', 'POST', {'username': username, 'password': NEW_PASSWORD})['token']
assert fresh
passed('住户改密需短信验证码；改密后旧 token 失效、新密码可登录')

# ── 8. 管理员登录与既有流程不受短信校验影响 ────────────────────
admin_password = os.environ.get('TEST_ADMIN_PASSWORD') or os.environ['SUPER_ADMIN_PASSWORD']
assert call('/api/admin/login', 'POST', {'username': 'WNeoa', 'password': admin_password})['token']
passed('短信校验只作用于住户场景，管理员登录不受影响')

Path('target/sms-results.json').write_text(
    json.dumps({'passed': len(checks), 'checks': checks, 'baseUrl': BASE}, ensure_ascii=False, indent=2), encoding='utf-8')
print(str(len(checks)) + ' SMS verification-code scenario groups passed.')
