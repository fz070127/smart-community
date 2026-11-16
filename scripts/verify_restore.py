"""Restore a backup into brand-new databases and compare against the manifest.

The manifest records each table's row count at backup time, so the check proves the
backup artifact itself is complete and restorable. It deliberately does not compare
against the source databases, which may still be receiving writes.
"""
from pathlib import Path
import argparse, json, subprocess, sys, time

parser = argparse.ArgumentParser()
parser.add_argument('--backup-directory', default='target/backup-acceptance')
parser.add_argument('--defaults-file', default='target/acceptance-client.cnf')
parser.add_argument('--mysql-bin', default=r'C:\Program Files\MySQL\MySQL Server 8.0\bin')
parser.add_argument('--uploads', default='target/restored-uploads')
args = parser.parse_args()

mysql = str(Path(args.mysql_bin) / 'mysql.exe')
defaults = str(Path(args.defaults_file).resolve())
manifest = json.loads(Path(args.backup_directory, 'manifest.json').read_text(encoding='utf-8'))
prefix = 'codex_restore_' + time.strftime('%H%M%S')

for db, entry in manifest['databases'].items():
    if 'tables' not in entry:
        raise SystemExit('Backup manifest has no row counts for ' + db + '; create a fresh backup instead.')

subprocess.run([sys.executable, 'scripts/backup_restore.py', 'restore',
                '--mysql-bin', args.mysql_bin,
                '--defaults-file', defaults,
                '--directory', args.backup_directory,
                '--to-prefix', prefix,
                '--uploads', args.uploads], check=True)


def query(sql):
    return subprocess.run([mysql, '--defaults-extra-file=' + defaults, '--batch', '--skip-column-names'],
                          input=sql, text=True, capture_output=True, check=True).stdout.strip()


checks = 0
for db, entry in manifest['databases'].items():
    target = prefix + '_' + db
    restored_tables = set(query("SELECT table_name FROM information_schema.tables WHERE table_schema='" + target + "'").split())
    assert restored_tables == set(entry['tables']), db + ' table list differs from the backup'
    for table, expected in entry['tables'].items():
        actual = int(query('SELECT COUNT(*) FROM `' + target + '`.`' + table + '`') or 0)
        assert actual == int(expected), table + ': backup ' + str(expected) + ' vs restored ' + str(actual)
        checks += 1

Path('target/restore-results.json').write_text(json.dumps({'tableCountsMatched': checks, 'newDatabasePrefix': prefix}), encoding='utf-8')
print(str(checks) + ' restored tables match the backup record counts; existing databases untouched.')
