"""Check a full device.sh run. Only the test markers and timings enter the summary."""
from pathlib import Path
import re
import sys

text = Path(sys.argv[1]).read_text(encoding='utf-8')
expected = 'decode.flac bytes.flac decode.mp3 bytes.mp3 write chain feed.mp3 feed.flac http.mp3 http.flac http.long.mp3 feed.long.mp3 fallback'.split()
blocks = [chunk.split('\n', 1) for chunk in text.split('CASE ')[1:]]
assert [name for name, _ in blocks] == expected, 'Missing, extra, or reordered cases'
assert 'FAILED' not in text and 'onError' not in text and 'Exception' not in text
cases = dict(blocks)
for name, block in blocks:
    assert block.strip().endswith('PASS ' + name), name
    assert re.search(r'^pid=\d+ uid=2000$', block, re.M), name
    if name.startswith(('bytes.', 'feed.')):
        assert 'closed=true' in block, name
    if name in expected[5:]:
        repeat = 3 if name == 'chain' else 1
        assert block.count('event onPrepared ') == repeat and block.count('event onSeekComplete ') == repeat, name
        assert block.count('clock=') == repeat and block.count('resume=') == repeat, name
        assert block.count('event onStateChanged [8]') == repeat, name
for fmt in ['mp3', 'flac']:
    outputs = [re.search(r'decoded=(\d+) hash=([a-f0-9]{64})', cases[source + '.' + fmt]).groups()
               for source in ['decode','bytes']]
    assert outputs[0] == outputs[1], fmt
    print('PASS same PCM via file and readAt', fmt, *outputs[0])
assert cases['write'].splitlines()[0] != cases['chain'].splitlines()[0]
for key in ('write','chain'):
    assert re.findall(r'verified local SongInfo (\d+)', cases[key]) == ['85001','85002','85003']
assert re.findall(r'^select (\d+)', cases['chain'], re.M) == ['1','2','1']
print('PASS separate processes, 3 host entries and manual MP3 / FLAC / MP3 selection')
http = cases['http.long.mp3']
prepared = int(re.search(r'prepared bytes=(\d+)', http)[1])
requests, sent, size = map(int, re.search(r'loopback requests=(\d+) bytes=(\d+) size=(\d+)', http).groups())
assert prepared < size and requests >= 2 and sent < size
assert any(int(n) > 1500000 for n in re.findall(r'range GET (\d+)\.\.', http))
print('PASS loopback HTTP', 'prepared', prepared, 'sent', sent, 'file', size)
print('PASS seek at 150 s', [re.search(r'resume=(\d+)', cases[k])[1] for k in ('http.long.mp3','feed.long.mp3')])
assert 'origin HTTP 503 before prepare' in cases['fallback'] and 'fallback validated queue id=85002' in cases['fallback']
print('PASS transport failure before prepare, approved local test file')
print('PASS', len(cases), 'cases')
