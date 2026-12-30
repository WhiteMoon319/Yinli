"""Prepare Yinli release assets from one checked-out commit. No GitHub writes."""
import hashlib
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import sys
import time
from zipfile import ZipFile, ZipInfo, ZIP_DEFLATED, is_zipfile

ROOT = Path(__file__).resolve().parents[2]
OUT = ROOT / 'build/distribution'
APP = 'io.github.whitemoon319.yinli'
MAIN = 'WhiteMoon319/Yinli'
MODULE = 'Xposed-Modules-Repo/' + APP
CERT = 'f69ef8e5363e074fd0306aec1353708d2b0f25eff0fce4ec1c6557f265badd23'
KOTLIN = ROOT / 'src/main/kotlin/io/github/whitemoon319/yinli'


def require(ok, message):
    if not ok:
        raise ValueError(message)


def git(*args):
    return subprocess.check_output(['git', *args], cwd=ROOT).decode().strip()


def digest(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def one(pattern, text):
    matches = re.findall(pattern, text, re.M)
    require(len(matches) == 1, f'无法唯一确定 {pattern}')
    return matches[0]


def version_info(text, tag=''):
    version = one(r'^\s*versionName\s*=\s*"(\d+\.\d+(?:\.\d+)?)"\s*$', text)
    code = int(one(r'^\s*versionCode\s*=\s*(\d+)\s*$', text))
    require(code > 0 and (not tag or tag == 'v' + version), f'标签 {tag} 与版本 {version} 不符')
    return version, code


def version():
    return version_info((ROOT / 'build.gradle.kts').read_text(), os.getenv('RELEASE_TAG', ''))


def sections(markdown):
    matches = list(re.finditer(r'^##[ \t]+(.+)$', markdown, flags=re.M))
    for i, match in enumerate(matches):
        end = matches[i + 1].start() if i + 1 < len(matches) else len(markdown)
        heading = match.group(1).strip()
        if heading.startswith('[') and ']' in heading:
            token = heading[1:heading.index(']')]
        else:
            token = heading.split()[0] if heading else ''
        yield token.removeprefix('v').strip(), markdown[match.end():end].strip()


def section(markdown, ver):
    matches = [text for name, text in sections(markdown) if name == ver]
    require(len(matches) == 1 and matches[0], f'CHANGELOG.md 缺少唯一的非空 ## {ver} 章节')
    return matches[0]


def notes(ver, code):
    manual = ROOT / f'docs/releases/{ver}.md'
    if manual.is_file():
        body = manual.read_text().strip()
        require(re.match(rf'^# 音璃 {re.escape(ver)}(?:\s|$)', body) and body.partition('\n')[2].strip(),
                f'请检查 {manual.name} 标题和正文')
        base = manual.parent
    else:
        changelog = (ROOT / 'CHANGELOG.md').read_text()
        exact = [text for name, text in sections(changelog) if name == ver]
        if exact:
            require(len(exact) == 1 and exact[0], f'CHANGELOG.md 的 ## {ver} 章节为空或重复')
            body = exact[0]
        else:
            pending = [text for name, text in sections(changelog) if name.lower() in ('未发布', 'unreleased')]
            require(len(pending) == 1 and pending[0],
                    f'CHANGELOG.md 缺少 ## {ver} 章节，也未找到唯一的非空 ## 未发布/Unreleased 章节')
            body = pending[0]
        base = ROOT
    for declared in re.findall(r'版本码\s*(\d+)', body):
        require(int(declared) == code, '发布说明版本码不匹配')

    def absolute(m):
        link = m[1]
        if link.startswith(('https://', 'http://', '#')):
            return m[0]
        relative, _, anchor = link.partition('#')
        path = (base / relative).resolve()
        require(path.is_file(), f'发布说明链接无效 {link}')
        return f'](https://github.com/{MAIN}/blob/v{ver}/{path.relative_to(ROOT)}' + ('#'+anchor if anchor else '') + ')'

    body = re.sub(r'\]\(([^)\s]+)\)', absolute, body)
    return body + f'\n\n[源码与全部附件](https://github.com/{MAIN}/releases/tag/v{ver})'

def stage_info():
    spec = (KOTLIN / 'FoliaPackSpec.kt').read_text()
    name = one(r'NAME = "(Yinli-Folia-[a-f0-9]{16}\.zip)"', spec)
    sha = one(r'SHA256 = "([a-f0-9]{64})"', spec)
    require(name == f'Yinli-Folia-{sha[:16]}.zip', 'Folia 文件名和摘要不符')
    return name, int(one(r'SIZE = (\d+)L', spec)), sha


def fetch(tag, name, dest):
    folder = os.getenv('YINLI_FOLIA_DIR')
    if folder and (Path(folder) / name).is_file():
        shutil.copyfile(Path(folder) / name, dest)
    else:
        subprocess.run(['curl', '-fsSL', '--retry', '3', '--max-time', '150', '--proto', '=https',
                        f'https://github.com/{MAIN}/releases/download/{tag}/{name}', '-o', dest], check=True)


def folia():
    name, size, sha = stage_info()
    tag = one(r'stageTag = "(v[0-9.]+)"', (KOTLIN / 'StagePack.kt').read_text())
    dest = OUT / name
    cached = ROOT / 'build/folia-release-cache' / name
    for candidate in (cached, dest):
        if candidate.is_file() and candidate.stat().st_size == size and digest(candidate) == sha:
            if candidate != dest:
                dest.parent.mkdir(parents=True, exist_ok=True)
                shutil.copyfile(candidate, dest)
            return dest
    dest.parent.mkdir(parents=True, exist_ok=True)
    fetch(tag, name, dest)
    require(dest.stat().st_size == size and digest(dest) == sha, 'Folia 舞台包校验失败')
    cached.parent.mkdir(parents=True, exist_ok=True)
    shutil.copyfile(dest, cached)
    return dest


def git_blob(data):
    return hashlib.sha1(b'blob %d\0' % len(data) + data).hexdigest()


def source_inputs():
    # Restore only pinned vendor blobs; never copy a developer's entire worktree.
    inputs = json.loads((ROOT / 'folia/upstream.json').read_text())['files']
    files = {}
    for entry in git('ls-tree', '-rz', 'HEAD').rstrip('\0').split('\0'):
        header, path = entry.split('\t', 1)
        mode, kind, oid = header.split()
        require(kind == 'blob' and mode in ('100644', '100755'), path)
        require(not path.endswith(('.jks', '.keystore', '.p12', 'local.properties', 'keystore.properties')), path)
        files[path] = (int(mode, 8), oid)
    vendor = {}
    for path, oid in inputs.items():
        require('..' not in Path(path).parts and path.startswith(('src/', 'dev/', 'public/licenses/')), path)
        if path.startswith('public/'):
            require(files['folia/'+path][1] == oid, path)
        else:
            vendor['folia/vendor/'+path] = oid
    return files, vendor


def verify_source(path):
    files, vendor = source_inputs()
    expected = {name: oid for name, (_, oid) in files.items()}
    expected.update(vendor)
    with ZipFile(path) as archive:
        require(sorted(archive.namelist()) == sorted(expected), '源码文件清单与提交不符')
        for name, oid in expected.items():
            require(git_blob(archive.read(name)) == oid, '源码内容不匹配 '+name)


def source_zip(ver):
    files, vendor = source_inputs()
    # Reuse the published full source as a download cache for the pinned revision.
    missing = [p for p in vendor if not (ROOT / p).is_file()]
    if missing:
        cached = ROOT / 'build/folia-source-cache.zip'
        if not cached.is_file() or not is_zipfile(cached):
            fetch('v2.6', 'Yinli-2.6-source.zip', cached)
        with ZipFile(cached) as previous:
            available = set(previous.namelist())
            for path in missing:
                if path not in available:
                    continue
                data = previous.read(path)
                if git_blob(data) == vendor[path]:
                    target = ROOT / path
                    target.parent.mkdir(parents=True, exist_ok=True)
                    target.write_bytes(data)
    if any(not (ROOT / p).is_file() for p in vendor):
        subprocess.run([sys.executable, 'folia/tools/upstream.py'], cwd=ROOT, check=True)
    stamp = time.gmtime(int(git('show', '-s', '--format=%ct')))[:6]
    dest = OUT / f'Yinli-{ver}-source.zip'
    files.update({p: (0o100644, oid) for p, oid in vendor.items()})
    with ZipFile(dest, 'w') as archive:
        for path, (mode, oid) in sorted(files.items()):
            data = (ROOT / path).read_bytes()
            require(git_blob(data) == oid, f'源码与提交不符 {path}')
            info = ZipInfo(path, stamp)
            info.external_attr = mode << 16
            archive.writestr(info, data, compress_type=ZIP_DEFLATED)
    print(f'源码已核验 {len(files)} 个文件，含 {len(vendor)} 个 Folia 上游文件')
    return dest


def inspect_apk(apk, ver, code, signed):
    tools = Path(os.environ['ANDROID_HOME']) / 'build-tools/36.0.0'
    def tool(name):
        return shutil.which(name) or str(tools / name)
    badging = subprocess.check_output([tool('aapt'), 'dump', 'badging', apk], text=True)
    require(f"package: name='{APP}' versionCode='{code}' versionName='{ver}'" in badging, 'APK 包名或版本不符')
    require('application-debuggable' not in badging and 'testOnly' not in badging, '拒绝调试包')
    with ZipFile(apk) as z:
        require(len(set(z.namelist())) == len(z.namelist()) and not z.testzip(), 'APK 文件损坏或重名')
        for f in (ROOT / 'meta/META-INF/xposed').iterdir():
            require(z.read(str(f.relative_to(ROOT / 'meta'))) == f.read_bytes(), f.name)
        for f in (ROOT / 'assets/ext').glob('*.js'):
            require(z.read(str(f.relative_to(ROOT))) == f.read_bytes(), f.name)
        for name in ('classes.dex', 'assets/legal/NOTICE.txt', 'assets/legal/commonmark-BSD-2-Clause.txt',
                     'assets/legal/ext-runtime/THIRD_PARTY_NOTICES.md', 'lib/arm64-v8a/libquickjs-android-wrapper.so'):
            require(z.getinfo(name).file_size > 0, name)
    if signed:
        subprocess.run([tool('zipalign'), '-c', '-P', '16', '4', apk], check=True)
        report = subprocess.check_output([tool('apksigner'), 'verify', '--verbose', '--print-certs', apk], text=True)
        require(re.findall(r'Signer #\d+ certificate SHA-256 digest: ([a-f0-9]+)', report) == [CERT]
                and re.search(r'Verified using v3 scheme .*: true', report), '正式签名不符')


def assemble(signed, finalize=False):
    require(not git('status', '--porcelain', '--untracked-files=all'), '请从已提交的干净工作树构建')
    ver, code = version()
    body = notes(ver, code)
    OUT.mkdir(parents=True, exist_ok=True)
    apk = ROOT / ('build/Yinli.apk' if signed else 'build/work.apk')
    inspect_apk(apk, ver, code, signed)
    packaged = OUT / (f'Yinli-{ver}.apk' if signed else f'Yinli-{ver}-unsigned.apk')
    shutil.copyfile(apk, packaged)
    source = OUT / f'Yinli-{ver}-source.zip' if finalize else source_zip(ver)
    verify_source(source)
    assets = [packaged, source, folia()]
    sums = ''.join(f'{digest(p)}  {p.name}\n' for p in assets)
    (OUT / 'SHA256SUMS.txt').write_text(sums)
    (OUT / 'release-notes.md').write_text(body + f'\n\nAPK SHA-256 `{digest(packaged)}`\n')
    (OUT / 'commit.txt').write_text(git('rev-parse', 'HEAD')+'\n')
    print(sums)


if __name__ == '__main__':
    ver, code = version()
    print(f'Yinli v{ver} ({code})')
    if sys.argv[1:] == ['--check']:
        print(notes(ver, code)[:140])
    else:
        require(sys.argv[1:] in (['--signed'], ['--unsigned'], ['--finalize']), '参数无效')
        assemble(sys.argv[1] != '--unsigned', sys.argv[1] == '--finalize')
