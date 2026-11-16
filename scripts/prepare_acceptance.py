"""Create isolated test databases and a matching Spring config file.

Nothing here touches the real application databases: it only creates new
`codex_community_test_*` schemas and writes generated files under `target/`.
"""
from pathlib import Path
import json, os, subprocess, time

MYSQL = r'C:\Program Files\MySQL\MySQL Server 8.0\bin\mysql.exe'
PORT = 18080

Path('target').mkdir(exist_ok=True)

config = Path('target/acceptance-client.cnf')
password = os.environ.get('MYSQL_PASSWORD')
if not password:
    raise SystemExit('Set MYSQL_PASSWORD before running acceptance tests.')
config.write_text('[client]\nuser=root\npassword=' + password + '\nhost=127.0.0.1\nport=3306\n', encoding='utf-8')

args = [MYSQL, '--defaults-extra-file=' + str(config.resolve()), '--default-character-set=utf8mb4', '--batch']
check = subprocess.run(args, input='SELECT 1;', text=True, capture_output=True)
if check.returncode:
    raise SystemExit('Local MySQL connection failed; no application databases were changed.')

prefix = 'codex_community_test_' + time.strftime('%m%d%H%M%S')
dbs = {role: prefix + '_' + role for role in ['admin', 'property', 'resident']}
subprocess.run(args, input=';'.join('CREATE DATABASE IF NOT EXISTS ' + db + ' CHARACTER SET utf8mb4' for db in dbs.values()) + ';',
               text=True, check=True, capture_output=True)

lines = ['server:', '  port: ' + str(PORT), 'spring:', '  datasource:', '    dynamic:', '      datasource:']
for role, db in dbs.items():
    lines.extend([
        '        ' + role + ':',
        '          url: jdbc:mysql://127.0.0.1:3306/' + db + '?useUnicode=true&characterEncoding=utf8&useSSL=false&serverTimezone=Asia/Shanghai&allowPublicKeyRetrieval=true',
        '          username: root',
        '          password: "' + password + '"'
    ])
lines.extend(['community:', '  db:', '    legacy-url: ""', '  wechat:', '    dev-login: false',
              '  sms:', '    enabled: false', '  upload-dir: target/acceptance-uploads'])
Path('target/acceptance.yml').write_text('\n'.join(lines) + '\n', encoding='utf-8')
Path('target/acceptance-databases.json').write_text(json.dumps(dbs), encoding='utf-8')
print('Isolated acceptance databases ready: ' + prefix)
