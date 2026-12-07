#!/usr/bin/env python3
"""Conservative public-source guard. Reports filenames/rules, never matching values.
Default: tracked + nonignored untracked working files. --staged: exact index blobs.
This is a defense against common mistakes, not a guarantee of anonymity.
"""
import argparse
import fnmatch
import hashlib
import json
import re
import subprocess
import sys
from pathlib import Path

WRAPPER = 'gradle/wrapper/gradle-wrapper.jar'
WRAPPER_SHA = '2db75c40782f5e8ba1fc278a5574bab070adccb2d21ca5a6e5ed840888448046'
PRIVATE_DIRS = {'.private', 'private', 'backups', 'exports', 'photos', '.tooling', '.gradle', '.kotlin', '.aws', '.ssh', '.idea', '.vscode', 'build', 'dist', '__pycache__', '.venv', 'venv'}
PRIVATE_PATTERNS = ['*.db', '*.db-*', '*.sqlite*', '*.jks', '*.keystore', '*.pem', '*.p12', '*.pfx', '*.zip', '*.apk', '*.aab', '*.log', '*.hprof', '*.png', '*.jpg', '*.jpeg', '*.webp', '*.heic', '*.pdf', '*.docx', '*.xlsx']
PRIVATE_NAMES = {'gym_training_plan.json', 'local.properties', 'keystore.properties', 'key.properties', 'signing.properties', '.DS_Store'}
PATTERNS = {
    'private key': re.compile(r'-----BEGIN (?:RSA |EC |OPENSSH |DSA )?PRIVATE KEY-----'),
    'GitHub token': re.compile(r'\b(?:gh[pousr]_[A-Za-z0-9]{20,}|github_pat_[A-Za-z0-9_]{20,})\b'),
    'cloud access key': re.compile(r'\b(?:AKIA|ASIA)[A-Z0-9]{16}\b'),
    'API token': re.compile(r'\bsk-(?:proj-|svcacct-)?[A-Za-z0-9_-]{20,}\b'),
    'home directory': re.compile(r'/(?:Users|home)/[^/\s]+|[A-Z]:\\Users\\[^\\\s]+'),
    'email address': re.compile(r'\b[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}\b'),
    'embedded URL credentials': re.compile(r'https?://[^/\s:@]+:[^/\s@]+@'),
    'credential assignment': re.compile(r'''(?i)\b(?:api_key|access_token|client_secret|password)\s*["']?\s*[:=]\s*["'][A-Za-z0-9_+/=-]{12,}["']'''),
}


def git(*args):
    return subprocess.check_output(['git', *args])


def inspect(name, data):
    path = Path(name)
    problems = []
    if set(path.parts) & PRIVATE_DIRS or path.name in PRIVATE_NAMES or any(fnmatch.fnmatch(path.name.lower(), pattern) for pattern in PRIVATE_PATTERNS):
        problems.append('private/generated file type or location')
    if name.startswith('docs/screenshots/') or re.fullmatch(r'docs/(?:android|timer|legacy-backups|process-recovery|upgrade)-.*\.txt', name):
        problems.append('local verification artifact')
    if path.name.startswith('.env') and path.name not in {'.env.example', '.env.sample'}:
        problems.append('environment file')
    if name == WRAPPER:
        if hashlib.sha256(data).hexdigest() != WRAPPER_SHA:
            problems.append('unreviewed Gradle wrapper binary')
        return problems
    try:
        text = data.decode('utf-8')
    except UnicodeError:
        return problems + ['unreviewed binary file']
    if '\0' in text:
        problems.append('binary content')
    for rule, pattern in PATTERNS.items():
        for match in pattern.finditer(text):
            value = match.group()
            if rule == 'email address':
                domain = value.rsplit('@', 1)[1].lower()
                if domain in {'example.com', 'example.org', 'example.invalid'}:
                    continue
            problems.append(f'{rule} near line {text.count(chr(10), 0, match.start()) + 1}')
    if path.suffix == '.json':
        try:
            content = json.loads(text)
            if isinstance(content, dict) and 'workouts' in content:
                unexpected = set(content) & {'trainees', 'substitution_history', 'note_for_app_builder'}
                if unexpected:
                    problems.append('private profile/conversation metadata in plan')
        except json.JSONDecodeError:
            problems.append('invalid JSON')
    return problems


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--staged', action='store_true', help='Check all exact staged files, including files with unstaged changes.')
    parser.add_argument("--identity", action="store_true", help="Require private-email protection for effective commit author and committer.")
    args = parser.parse_args()
    root = Path(git('rev-parse', '--show-toplevel').decode().strip())
    import os
    os.chdir(root)
    files = sorted(set(git('ls-files', '-z', *([] if args.staged else ['--cached', '--others', '--exclude-standard'])).decode().split('\0')) - {''})
    bad = 0
    if args.identity:
        for role in ["GIT_AUTHOR_IDENT", "GIT_COMMITTER_IDENT"]:
            result = subprocess.run(["git", "var", role], capture_output=True, text=True)
            email = re.search(r"<([^<>]+)>", result.stdout)
            if result.returncode or not email or not email.group(1).endswith("@users.noreply.github.com"):
                print(f"{role}: configure a GitHub-provided noreply email before committing; identity value withheld.")
                bad += 1
    for name in files:
        path = root / name
        if args.staged:
            entry = git('ls-files', '--stage', '--', name).decode()
            if entry.startswith(('120000 ', '160000 ')):
                issues = ['symlink/submodule requires manual review']
            else:
                issues = inspect(name, git('show', ':' + name))
        elif path.is_symlink():
            issues = ['symlink requires manual review']
        elif path.is_file():
            issues = inspect(name, path.read_bytes())
        else:
            continue
        for issue in issues:
            print(f'{name}: {issue}')
            bad += 1
    if bad:
        print(f'FAIL: {bad} finding(s). No matched values printed.')
        return 1
    print(f'PASS: {len(files)} public-source files checked; no findings in the configured rules.')
    return 0


if __name__ == '__main__':
    sys.exit(main())
