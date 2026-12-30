"""Bundle the playground into an offline HTML file without a dev server."""
from pathlib import Path
import base64,re,subprocess,sys
root=Path(__file__).resolve().parents[1]
subprocess.run([sys.executable,str(root/'scripts/art.py')],check=True)
s=(root/'prototype/index.html').read_text()
def uri(p):
 mime='image/svg+xml' if p.suffix=='.svg' else 'font/woff2'
 return 'data:'+mime+';base64,'+base64.b64encode(p.read_bytes()).decode()
import json
assets={'../'+p.relative_to(root).as_posix():uri(p) for folder in ['motion','brand/kip'] for p in (root/folder).glob('*.svg')}
s=re.sub(r'\.\./(?:motion|brand)/[a-z/-]+\.(?:svg|woff2)',lambda m:uri(root/m[0][3:]),s)
s=s.replace("const motion=name=>","const assets="+json.dumps(assets)+";\nconst motion=name=>assets[").replace("'.svg',still=name=>","'.svg'],still=name=>assets[").replace("'.svg'\nlet live","'.svg']\nlet live")
(root/'Thumbnapp.html').write_text(s)
