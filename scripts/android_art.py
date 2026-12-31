"""Render the existing Kip poses as Android density-independent source assets."""
from pathlib import Path
import cairosvg

root = Path(__file__).resolve().parents[1]
out = root / 'android/app/src/main/res/drawable-nodpi'
for name in 'wave privacy ready setup sleep happy reading party confused thinking'.split():
    cairosvg.svg2png(url=str(root / f'brand/kip/{name}.svg'), write_to=str(out / f'pose_{name}.png'),
                     output_width=640, output_height=640)
cairosvg.svg2png(url=str(root / 'brand/logos/wordmark.svg'), write_to=str(out / 'wordmark.png'),
                 output_width=640, output_height=119)
