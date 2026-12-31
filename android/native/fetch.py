"""Fetch pinned TinyASR build inputs. No runtime downloads."""
from pathlib import Path
from concurrent.futures import ThreadPoolExecutor
import hashlib, subprocess, shutil, gzip, os
os.chdir(Path(__file__).resolve().parent)
revision = 'c2e03f26442ab2e4b9e14c3919a85eede2f86d84'
pack = '0b8ad96c026b90e3d47e20fa2b3d7b0c87a68239'
assets = Path('out/assets')
assets.mkdir(parents=True, exist_ok=True)
def fetch(job):
    url, path, expected = job
    path.parent.mkdir(parents=True, exist_ok=True)
    def matches(p):
        if not p.exists(): return False
        data = p.read_bytes()
        digest = (hashlib.sha1(b'blob %d\0'%len(data)+data) if len(expected)==40 else hashlib.sha256(data))
        return digest.hexdigest()==expected
    if not matches(path):
        tmp = path.with_suffix(path.suffix+'.part')
        subprocess.run(['curl','--max-time','90','--retry','3','-fsSL',url,'-o',str(tmp)],check=True)
        if not matches(tmp): raise ValueError(f'Unexpected contents for {path}')
        tmp.replace(path)
    if path.suffix=='.gz':
        with gzip.open(path) as src, (assets / path.stem).open('wb') as dst:
            shutil.copyfileobj(src,dst)
jobs = [(f'https://huggingface.co/TelegramMessenger/TinyASR/resolve/{pack}/models/{name}',Path('cache')/name,sha) for name,sha in [
    ('en-ru-uk.tzf.gz','5215d4e6c90b9c119f1267862d83833ba5b6ea9c28c5df4ebefe4265e26f2f53'),
    ('hi-mr-ur.tzf.gz','e3e961db0dfb0fc7508b70015280a1e7aae97d5a458840ca08b7d475e59a94ed'),
    ('tinylid.bin.gz','40237963d6012b31ac8a62a3efe887f0a1a1a07ed6dd99bf0b3e48b739029876'),
    ('silero_vad.onnx.gz','4f4fd094f7d05a852d037c5c190c91fd2c0b87047f4f788da63ad7322e7fbc13')]]
jobs.append((f'https://raw.githubusercontent.com/dkaraush/tinyasr/{revision}/models/tinypar.tpar.gz',
             Path('cache/tinypar.tpar.gz'), 'e8b35212b43fd673de7fd86ced813fe44a2b126132a52b1c394d227e04917f4c'))
for line in Path('sources.txt').read_text().splitlines():
    sha,name=line.split()
    jobs.append((f'https://raw.githubusercontent.com/dkaraush/tinyasr/{revision}/{name}',Path('upstream')/name,sha))
with ThreadPoolExecutor(6) as pool: list(pool.map(fetch,jobs))
shutil.copyfile('upstream/LICENSE',assets/'TinyASR-LICENSE.txt')
