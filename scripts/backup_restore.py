"""Local MySQL backup and restore to NEW databases; never restores over existing tables."""
import argparse, hashlib, json, re, subprocess, sys, zipfile
from datetime import datetime, timezone
from pathlib import Path
parser=argparse.ArgumentParser();parser.add_argument('action',choices=['backup','restore']);parser.add_argument('--mysql-bin',required=True);parser.add_argument('--defaults-file',required=True);parser.add_argument('--directory',required=True);parser.add_argument('--databases',nargs='+');parser.add_argument('--uploads');parser.add_argument('--to-prefix');args=parser.parse_args()
bin_path=Path(args.mysql_bin);directory=Path(args.directory).resolve();defaults=Path(args.defaults_file).resolve()
def executable(name):return str(bin_path/(name+('.exe' if sys.platform=='win32' else '')))
def mysql(sql,database=None):
 command=[executable('mysql'),'--defaults-extra-file='+str(defaults),'--default-character-set=utf8mb4','--batch','--skip-column-names']
 if database:command.append(database)
 return subprocess.run(command,input=sql.encode('utf-8'),stdout=subprocess.PIPE,stderr=subprocess.PIPE,check=True).stdout.decode('utf-8')
def identifier(value):
 if not re.fullmatch(r'[A-Za-z0-9_]{1,64}',value):raise ValueError('Invalid database identifier')
 return value
def digest(path):return hashlib.sha256(path.read_bytes()).hexdigest()
if args.action=='backup':
 if not args.databases:parser.error('--databases required for backup')
 directory.mkdir(parents=True,exist_ok=True)
 if (directory/'manifest.json').exists():raise SystemExit('Backup directory already contains a manifest; choose a new directory.')
 manifest={'createdAt':datetime.now(timezone.utc).isoformat(),'databases':{},'uploads':False}
 for db in args.databases:
  db=identifier(db);output=directory/(db+'.sql')
  command=[executable('mysqldump'),'--defaults-extra-file='+str(defaults),'--default-character-set=utf8mb4','--single-transaction','--routines','--triggers','--no-tablespaces','--set-gtid-purged=OFF','--skip-add-drop-table',db]
  with output.open('wb') as f:subprocess.run(command,stdout=f,stderr=subprocess.PIPE,check=True)
  # Record what the backup contains so a restore can be verified on its own, without
  # comparing against the (possibly still changing) source database.
  tables={}
  for table in mysql("SELECT table_name FROM information_schema.tables WHERE table_schema='"+db+"' ORDER BY table_name").split():
   tables[table]=int(mysql('SELECT COUNT(*) FROM `'+db+'`.`'+table+'`').strip() or 0)
  manifest['databases'][db]={'file':output.name,'sha256':digest(output),'tables':tables}
 if args.uploads:
  upload=Path(args.uploads).resolve()
  if upload.exists():
   with zipfile.ZipFile(directory/'uploads.zip','w',zipfile.ZIP_DEFLATED) as z:
    for f in upload.rglob('*'):
     if f.is_file():z.write(f,f.relative_to(upload))
   manifest['uploads']=True;manifest['uploadsSha256']=digest(directory/'uploads.zip')
 (directory/'manifest.json').write_text(json.dumps(manifest,ensure_ascii=False,indent=2),encoding='utf-8')
 print('Backup completed: '+str(directory))
else:
 if not args.to_prefix:parser.error('--to-prefix required; restore always creates new databases')
 prefix=identifier(args.to_prefix);manifest=json.loads((directory/'manifest.json').read_text(encoding='utf-8'));targets={}
 for db,entry in manifest['databases'].items():
  target=identifier(prefix+'_'+identifier(db));dump=(directory/entry['file']).resolve()
  if dump.parent!=directory or digest(dump)!=entry['sha256']:raise ValueError('Backup path or checksum mismatch')
  if mysql("SELECT COUNT(*) FROM information_schema.schemata WHERE schema_name='"+target+"'").strip()!='0':raise ValueError('Restore target already exists: '+target)
  targets[db]=target
 if manifest.get('uploads'):
  if not args.uploads:parser.error('--uploads required to restore attachment files')
  output=Path(args.uploads).resolve()
  if output.exists() and any(output.iterdir()):raise ValueError('Upload restore target must be empty')
  if digest(directory/'uploads.zip')!=manifest['uploadsSha256']:raise ValueError('Upload archive checksum mismatch')
  with zipfile.ZipFile(directory/'uploads.zip') as z:
   for name in z.namelist():
    if not (output/name).resolve().is_relative_to(output):raise ValueError('Unsafe archive path')
 for db,target in targets.items():
  mysql('CREATE DATABASE `'+target+'` CHARACTER SET utf8mb4')
  command=[executable('mysql'),'--defaults-extra-file='+str(defaults),'--default-character-set=utf8mb4',target]
  with (directory/manifest['databases'][db]['file']).open('rb') as f:subprocess.run(command,stdin=f,stdout=subprocess.PIPE,stderr=subprocess.PIPE,check=True)
 if manifest.get('uploads'):
  output.mkdir(parents=True,exist_ok=True)
  with zipfile.ZipFile(directory/'uploads.zip') as z:z.extractall(output)
 print('Restore completed into new databases: '+', '.join(targets.values()))
