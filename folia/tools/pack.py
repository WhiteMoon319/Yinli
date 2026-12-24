"""Build the offline visualizers and a source archive. Run after npm ci in folia/tools."""
import hashlib
import json
import re
import shutil
import struct
import subprocess
from pathlib import Path
from zipfile import ZipFile, ZipInfo, ZIP_DEFLATED

here = Path(__file__).resolve().parent
root = here.parent
repo = root.parent
out = repo / 'src/main/assets/folia'
out.mkdir(parents=True, exist_ok=True)
inputs = json.loads((root/'upstream.json').read_text())['files']
for name, original in inputs.items():
    data = (root/name).read_bytes()
    if hashlib.sha1(b'blob '+str(len(data)).encode()+b'\0'+data).hexdigest() != original:
        raise ValueError('Upstream blob mismatch: '+name)
strokes = root/'data/nebbia-strokes.json'
if hashlib.sha256(strokes.read_bytes()).hexdigest() != '90c46509adeddec9d7ae6c42282e2121aefb1522e85009f1b45f01513ffebd2c':
    raise ValueError('Invalid AnimCJK stroke file')
subprocess.run(['node','build.mjs'],cwd=here,check=True)
subprocess.run(['node_modules/.bin/tailwindcss','-i','style.css','-o','theme.css','--minify'],cwd=here,check=True)
html = (here/'index.html').read_text().replace('/*TAILWIND*/',(here/'theme.css').read_text())
(out/'index.html').write_text(html)

def pack_strokes():
    table = json.loads(strokes.read_text())
    notice = ('YNB1\nModified on 2026-12-25 by Yinli. Converted Folia JSON to an indexed binary '
              'table without changing coordinates, stroke order or characters. Arphic Public License. '
              'Original, license and conversion script in source.zip under folia/.\n' + table.pop(' notice'))
    header = notice.encode() + b'\0'
    start = len(header) + 8 + 8 * len(table)
    index, payload = bytearray(), bytearray()
    for char, paths in sorted(table.items()):
        index.extend(struct.pack('<II', ord(char), start + len(payload)))
        payload.append(len(paths))
        for stroke in paths:
            payload.append(len(stroke))
            for x, y in stroke:
                payload.extend(struct.pack('<HH', x, y))
    return header + struct.pack('<II', start + len(payload), len(table)) + index + payload

(out/'nebbia-strokes.bin').write_bytes(pack_strokes())
(out/strokes.name).unlink(missing_ok=True)
for old in out.iterdir():
    if re.fullmatch(r'(chunk-[A-Z0-9]{8}\.js|media-[A-Z0-9]{8}\.(png|fpx))', old.name):
        old.unlink()
for asset in (here/'dist').iterdir():
    if not re.fullmatch(r'(stage\.js|chunk-[A-Z0-9]{8}\.js|media-[A-Z0-9]{8}\.(png|fpx))', asset.name):
        raise ValueError('Unexpected stage resource: '+asset.name)
    shutil.copyfile(asset,out/asset.name)

# These are the build inputs, never arbitrary files under the developer's home or the build directory.
sources = [root/k for k in [*inputs,'LICENSE','NOTICE.txt','upstream.json','README.md']]
sources += [strokes, *(root/'data/licenses/nebbia-strokes').glob('*.txt'),root/'data/licenses/nebbia-strokes/ARPHICPL.TXT']
sources.extend(here/f for f in ('build.mjs','strokeIndex.ts','adapter.ts','stage.ts','styles.ts','style.css','index.html','package.json','package-lock.json','pack.py'))
sources.extend(repo/f for f in ('LICENSE','AndroidManifest.xml','build.gradle.kts','settings.gradle.kts','build.sh','gradlew','gradlew.bat','proguard-rules.pro','gradle/wrapper/gradle-wrapper.jar','gradle/wrapper/gradle-wrapper.properties','provided/libxposed-api-102.jar','libs/SuperLyricApi-4.0.jar'))
for pattern in ('java/**/*.java','src/main/kotlin/**/*.kt','res/**/*.xml','meta/META-INF/xposed/*','tests/*.java','tests/*.sh','tests/check-folia.py','tests/folia-performance.mjs','tests/folia-memory.mjs','docs/licenses/*'):
    sources.extend(repo.glob(pattern))
with ZipFile(out/'source.zip','w') as z:
    def add(name, data):
        entry=ZipInfo(name,(2026,12,25,0,0,0))
        entry.external_attr = (0o100755 if name.endswith('.sh') or name=='gradlew' else 0o100644)<<16
        z.writestr(entry,data,compress_type=ZIP_DEFLATED,compresslevel=6)
    for path in sorted(set(sources)):
        add(path.relative_to(repo).as_posix(),path.read_bytes())
    props = [s for s in (repo/'gradle.properties').read_text().splitlines() if s.startswith(('org.gradle.jvmargs=','android.useAndroidX='))]
    add('gradle.properties', ('\n'.join(props)+'\n').encode())
print(len(inputs),'upstream files,',len(list(out.glob('*.js'))),'JS modules')
