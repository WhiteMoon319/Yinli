"""Generate synthetic test inputs. Only silence is ever passed to a player."""
import ctypes as C
import hashlib
import random
import subprocess
import sys
import wave
from pathlib import Path

out = Path(sys.argv[1])
out.mkdir(exist_ok=True, parents=True)
lame = C.CDLL('libmp3lame.so.0')
lame.lame_init.restype = C.c_void_p


def encode_mp3(path, pcm):
    handle = C.c_void_p(lame.lame_init())
    if not handle:
        raise RuntimeError('lame_init')
    try:
        for key, value in [('in_samplerate', 44100), ('num_channels', 2), ('brate', 128),
                           ('bWriteVbrTag', 0), ('quality', 5)]:
            if getattr(lame, 'lame_set_' + key)(handle, value) != 0:
                raise RuntimeError(key)
        if lame.lame_init_params(handle) != 0:
            raise RuntimeError('lame_init_params')
        buf = C.create_string_buffer(40960)
        with path.open('wb') as dest:
            for i in range(0, len(pcm), 16384):
                block = C.create_string_buffer(pcm[i:i+16384])
                size = lame.lame_encode_buffer_interleaved(handle, block, (len(block)-1)//4, buf, len(buf))
                if size < 0:
                    raise RuntimeError('lame_encode')
                dest.write(buf.raw[:size])
            size = lame.lame_encode_flush(handle, buf, len(buf))
            if size < 0:
                raise RuntimeError('lame_flush')
            dest.write(buf.raw[:size])
    finally:
        lame.lame_close(handle)


for name, seconds in [('silent', 10), ('marker', 18), ('silent-long', 180)]:
    size = 44100 * seconds * 4
    pcm = random.Random(4590).randbytes(size) if name == 'marker' else bytes(size)
    if name != 'silent-long':
        wav = out / (name + '.wav')
        with wave.open(str(wav), 'wb') as writer:
            writer.setparams((2, 2, 44100, 0, 'NONE', 'not compressed'))
            writer.writeframes(pcm)
        subprocess.run(['flac', '--silent', '-f', '-0', str(wav)], check=True)
    encode_mp3(out / (name + '.mp3'), pcm)
    print(name, hashlib.sha256(pcm).hexdigest())
