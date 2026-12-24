"""Check registry parity, immutable upstream files, offline modules and Android sources."""
import hashlib
import json
import re
import sys
from pathlib import Path
from zipfile import ZipFile

repo = Path(__file__).resolve().parents[1]
assets = repo/'src/main/assets/folia'
main = repo/'src/main/kotlin/io/github/whitemoon319/yinli'
folia = repo/'folia'
inputs = json.loads((folia/'upstream.json').read_text())['files']
modes = (folia/'src/types/visualizerModes.ts').read_text().split('BUILTIN_VISUALIZER_MODES = [')[1].split(']')[0]
expected = set(re.findall(r"'([a-z]+)'", modes))
android = re.findall(r'\("([a-z-]+)", "Folia · [^"]+", "[^"]+", "([a-z]+)"\)',(main/'LyricScene.kt').read_text())
assert len(set(key for key, _ in android)) == len(android) == len(expected) == 19
assert 'classic' not in dict(android) and dict(android)['folia-classic']=='classic'
assert {style for _,style in android} == expected
js = (folia/'tools/styles.ts').read_text()+'\n'+(folia/'tools/stage.ts').read_text()
assert set(re.findall(r"^  ([a-z]+):\(\)=>import",js,re.M)) | set(re.findall(r"style==='([a-z]+)'",js)) == expected
with ZipFile(assets/'source.zip') as archive:
    for name, sha in inputs.items():
        data=archive.read('folia/'+name)
        assert data==(folia/name).read_bytes(), name
        assert hashlib.sha1(b'blob '+str(len(data)).encode()+b'\0'+data).hexdigest()==sha,name
    for name in archive.namelist():
        assert (repo/name).read_bytes()==archive.read(name),name
    for file in [*main.glob('*.kt'),*repo.glob('java/**/*.java'),repo/'LICENSE',folia/'LICENSE',folia/'NOTICE.txt',folia/'tools/pack.py', folia/'tools/strokeIndex.ts', repo/'tests/folia-memory.mjs']:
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
originals=[folia/name for name in inputs if name.startswith('src/components/visualizer/') and name.endswith(('.png','.fpx'))]
assert {hashlib.sha256((assets/name).read_bytes()).digest() for name in media}=={hashlib.sha256(p.read_bytes()).digest() for p in originals}
assert any('nebbia-strokes.bin' in blob for blob in scripts)
if len(sys.argv)>1:
    with ZipFile(sys.argv[1]) as apk:
        assert {name for name in apk.namelist() if name.startswith('assets/folia/')}=={'assets/folia/'+p.name for p in assets.iterdir()}
        for file in assets.iterdir():
            name='assets/folia/'+file.name
            assert apk.read(name)==file.read_bytes(),name
            assert name.endswith('.zip') or apk.getinfo(name).compress_type==0,name
print('PASS',len(expected),'styles,',len(seen),'JS modules,',len(media),'media files,',len(inputs),'Folia files, local source archive', 'and APK' if len(sys.argv)>1 else '')
