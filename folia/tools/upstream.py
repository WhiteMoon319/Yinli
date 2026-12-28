"""Restore only the Folia files named in the pinned manifest. No Node or Git checkout required."""
from concurrent.futures import ThreadPoolExecutor
from hashlib import sha1
import argparse
import base64
import shutil
import subprocess
import json
from pathlib import Path, PurePosixPath
from tempfile import NamedTemporaryFile
from urllib.parse import quote
from urllib.request import urlopen
import time

root = Path(__file__).resolve().parent.parent
manifest = json.loads((root/'upstream.json').read_text())
files = manifest['files']
revision = manifest['revision']
if manifest['repository'] != 'https://github.com/chthollyphile/folia-major' or len(revision) != 40 or not all(c in '0123456789abcdef' for c in revision):
    raise ValueError('Invalid Folia origin')


def local(name):
    path = PurePosixPath(name)
    if path.is_absolute() or '..' in path.parts or '\\' in name or not name.startswith(('src/', 'dev/', 'public/licenses/')):
        raise ValueError('Unexpected path '+name)
    # The Android legal resources also have to be available on a Kotlin-only checkout.
    return (root if name.startswith('public/licenses/') else root/'vendor') / name


def verify(name, data):
    if sha1(b'blob '+str(len(data)).encode()+b'\0'+data).hexdigest() != files[name]:
        raise ValueError('Upstream blob mismatch: '+name)


def request(url):
    if shutil.which('curl'):
        return subprocess.check_output(['curl','--fail','--silent','--show-error','--location',
            '--proto','=https','--max-time','36','--connect-timeout','10','--max-filesize','8388608',url])
    with urlopen(url,timeout=20) as response:
        return response.read(8*1024*1024)


def download(name):
    raw = f'https://raw.githubusercontent.com/chthollyphile/folia-major/{revision}/{quote(name)}'
    blob = 'https://api.github.com/repos/chthollyphile/folia-major/git/blobs/'+files[name]
    for url in (raw, blob, raw):
        try:
            data = request(url)
            if url == blob:
                data = base64.b64decode(json.loads(data)['content'])
        except (OSError, subprocess.CalledProcessError, KeyError, ValueError):
            time.sleep(1)
            continue
        verify(name, data)
        return data
    raise OSError('Could not retrieve '+name+'. Use --from-dir or the complete source archive.')


def restore(name, source=None, check=False):
    target = local(name)
    if target.is_file():
        verify(name, target.read_bytes())
        return
    if check:
        raise FileNotFoundError(name+' is missing. Run python3 folia/tools/upstream.py')
    data = (source/name).read_bytes() if source else download(name)
    verify(name, data)
    target.parent.mkdir(parents=True,exist_ok=True)
    with NamedTemporaryFile(dir=target.parent,delete=False) as f:
        f.write(data)
    Path(f.name).replace(target)


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    inputs = parser.add_mutually_exclusive_group()
    inputs.add_argument('--from-dir',type=Path,help='Read an offline copy of the pinned Folia tree')
    inputs.add_argument('--check',action='store_true',help='Check only, without fetching anything')
    args = parser.parse_args()
    with ThreadPoolExecutor(5) as pool:
        list(pool.map(lambda name: restore(name,args.from_dir,args.check),files))
    print(f'Checked {len(files)} Folia inputs at {revision}')
