"""Check registry parity, immutable upstream files, offline modules and Android sources."""
import hashlib
import json
import re
import sys
from pathlib import Path
from zipfile import ZipFile

repo = Path(__file__).resolve().parents[1]
assets = repo/'build/folia/runtime'
main = repo/'src/main/kotlin/io/github/whitemoon319/yinli'
folia = repo/'folia'
inputs = json.loads((folia/'upstream.json').read_text())['files']
sys.path.insert(0,str(folia/'tools'))
from upstream import local
modes = (folia/'vendor/src/types/visualizerModes.ts').read_text().split('BUILTIN_VISUALIZER_MODES = [')[1].split(']')[0]
expected = set(re.findall(r"'([a-z]+)'", modes))
android = re.findall(r'\("([a-z-]+)", "Folia · [^"]+", "[^"]+", "([a-z]+)"\)',(main/'LyricScene.kt').read_text())
assert len(set(key for key, _ in android)) == len(android) == len(expected) == 19
assert 'classic' not in dict(android) and dict(android)['folia-classic']=='classic'
assert {style for _,style in android} == expected
js = (folia/'tools/styles.ts').read_text()+'\n'+(folia/'tools/stage.ts').read_text()
assert set(re.findall(r"^  ([a-z]+):\(\)=>import",js,re.M)) | set(re.findall(r"style==='([a-z]+)'",js)) == expected
with ZipFile(assets.parent/'Yinli-source.zip') as archive:
    paths=archive.namelist()
    assert len(paths)==len(set(paths)) and all('..' not in Path(n).parts and not Path(n).is_absolute() for n in paths)
    assert not any(n.startswith(('folia/src/','folia/dev/','folia/tools/node_modules/','build/','.git/')) for n in paths)
    for n in ['CHANGELOG.md','docs/releases/2.5.md','docs/images/yinli-2.5-settings.png','docs/images/yinli-2.5-order.png','folia/SOURCES.md','folia/package.json','folia/tools/upstream.py','folia/tools/backgrounds.ts','folia/tools/package-lock.json','tests/folia-browser.js','docs/folia-memory.csv']:
        assert n in paths,n
    for name, sha in inputs.items():
        data=archive.read(local(name).relative_to(repo).as_posix())
        assert data==local(name).read_bytes(), name
        assert hashlib.sha1(b'blob '+str(len(data)).encode()+b'\0'+data).hexdigest()==sha,name
    for name in archive.namelist():
        assert (repo/name).read_bytes()==archive.read(name),name
    for file in [*main.rglob('*.kt'),*repo.glob('java/**/*.java'),*repo.glob('tests/*.java'),*repo.glob('tests/*.sh'),repo/'LICENSE',folia/'LICENSE',folia/'NOTICE.txt',folia/'tools/pack.py', folia/'tools/strokeIndex.ts', repo/'tests/folia-memory.mjs']:
        assert file.relative_to(repo).as_posix() in archive.namelist(),file
    strokes=archive.read('folia/data/nebbia-strokes.json')
    assert hashlib.sha256(strokes).hexdigest()=='90c46509adeddec9d7ae6c42282e2121aefb1522e85009f1b45f01513ffebd2c'
    assert not (assets/'nebbia-strokes.json').exists()
    assert (assets/'nebbia-strokes.bin').read_bytes().startswith(b'YNB1')
    assert not any(s.endswith(('.keystore','.jks','local.properties')) for s in archive.namelist())
seen=set()
queue=['stage.js']
while queue:
    name=queue.pop()
    if name in seen:continue
    seen.add(name)
    assert re.fullmatch(r'(stage|chunk-[A-Z0-9]{8})\.js',name)
    queue.extend(re.findall(r'\./(chunk-[A-Z0-9]+\.js)',(assets/name).read_text()))
assert seen=={file.name for file in assets.glob('*.js')}
scripts=[(assets/name).read_text() for name in seen]
media={m for blob in scripts for m in re.findall(r'\./(media-[A-Z0-9]{8}\.(?:png|fpx))',blob)}
assert media and media=={file.name for file in assets.glob('media-*')}
originals=[local(name) for name in inputs if name.startswith('src/components/visualizer/') and name.endswith(('.png','.fpx'))]
assert {hashlib.sha256((assets/name).read_bytes()).digest() for name in media}=={hashlib.sha256(p.read_bytes()).digest() for p in originals}
assert any('nebbia-strokes.bin' in blob for blob in scripts)
spec=(main/'FoliaPackSpec.kt').read_text()
pack=assets.parent/re.search(r'NAME = "([^"]+)"',spec)[1]
sha=hashlib.sha256(pack.read_bytes()).hexdigest()
assert sha in spec and pack.name=='Yinli-Folia-'+sha[:16]+'.zip'
assert f'SIZE = {pack.stat().st_size}L' in spec
with ZipFile(pack) as z:
    assert len(set(z.namelist()))==len(z.namelist()) and f'COUNT = {len(z.namelist())}' in spec
    assert set(z.namelist())=={p.name for p in assets.iterdir()}
    for p in assets.iterdir(): assert z.read(p.name)==p.read_bytes(),p
if len(sys.argv)>1:
    with ZipFile(sys.argv[1]) as apk:
        assert not any(n.startswith('assets/folia/') or n.endswith('source.zip') or n.endswith(pack.name) for n in apk.namelist())
        assert sha.encode() in apk.read('classes.dex') and pack.name.encode() in apk.read('classes.dex')
        for n in ['LICENSE','NOTICE.txt']: assert apk.read('assets/legal/'+n)==(folia/n).read_bytes()
print('PASS',len(expected),'styles,',len(seen),'JS modules,',len(media),'media files,',len(inputs),'Folia files, local source archive', 'and APK' if len(sys.argv)>1 else '')
