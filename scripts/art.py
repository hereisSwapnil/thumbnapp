"""Build vector originals, outlined logos and self-contained motion files."""
from pathlib import Path
from io import BytesIO
from fontTools.ttLib import TTFont
from fontTools.varLib.instancer import instantiateVariableFont
from fontTools.pens.svgPathPen import SVGPathPen
from fontTools.pens.transformPen import TransformPen
import uharfbuzz as hb
import json
root=Path(__file__).resolve().parents[1]
def write(file,text):
 (root/file).write_text(text)
colors=dict(butter='#FFCE70',plum='#41192F',cream='#FFF6DC',milk='#FFFCF5',peach='#FFAB89',mint='#BADACE',lilac='#CFC2F9',pink='#FFBBCF',night='#20151D')
write('design/colors.json',json.dumps(colors,indent=2))
I=colors['plum'];Y=colors['butter'];P=colors['peach'];W=colors['milk']
def svg(art,v='0 0 100 100',name='Kip'):
 return f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="{v}" role="img" aria-label="{name}">{art}</svg>'
def path(d,c=I):return f'<path d="{d}" fill="{c}"/>'
def line(d,c=Y,w=3):return f'<path d="{d}" fill="none" stroke="{c}" stroke-width="{w}" stroke-linecap="round" stroke-linejoin="round"/>'
def dot(x,y,r,c=I):return f'<circle cx="{x}" cy="{y}" r="{r}" fill="{c}"/>'
def group(a,t):return f'<g transform="{t}">{a}</g>'
def part(a,n):return f'<g class="kip-{n}">{a}</g>'
def star(x,y,s,c=I):return group(path('M0 -8Q1 -1 7 0Q1 1 0 8Q-1 1 -7 0Q-1 -1 0 -8Z',c),f'translate({x} {y}) scale({s})')
zz=line('M67 35h7l-7 8h7M79 22h10L79 33h10',I,3.2)
def kip(mode='sleep',mini=False):
 body=path('M20 62V42C20 12 66 11 66 42V61C80 47 95 62 78 78Q67 89 45 89Q20 89 20 62Z')
 cap=path('M17 36C19 12 48 4 77 22Q61 23 64 37Z')+line('M20 37Q42 29 65 37',Y,13)+line('M20 37Q42 29 65 37',I,8)+part(dot(79,23,6.5),'pom')
 eyes=line('M28 50q5 6 10 0M48 50q5 6 10 0',Y,3.5)
 mouth='<ellipse cx="43" cy="61" rx="3.4" ry="4.5" fill="'+Y+'"/>'
 extra=zz
 if mode in ('ready','listening','thinking','confused','wave','stretch','reading','setup','privacy'):
  eyes=dot(33,50,3.1,Y)+dot(53,50,3.1,Y)
  mouth=line('M39 60q4 4 8 0',Y,2.8)
  extra=''
 if mode=='listening':
  extra=line('M73 45q5 5 0 10M80 40q10 10 0 20M87 35q15 15 0 30',I,3)
  mouth=dot(43,60,3,Y)
 if mode=='thinking':
  extra=''.join(dot(x,36,2.8) for x in [69,78,87]);mouth=line('M41 60h6',Y,3)
 if mode in ('happy','party','stretch'):
  eyes=line('M28 53q5-7 10 0M48 53q5-7 10 0',Y,3.6)
  mouth=path('M36 58H50Q43 74 36 58Z',Y)
  extra=star(78,37,1)+star(89,49,.58)+star(11,66,.6)
  if mode=='party':extra+=line('M8 35l6 1M6 47l6-2M82 18l4-5M91 27l5-2',I,3)
 if mode=='confused':
  extra=line('M73 35c0-10 16-9 14 0-1 5-7 4-7 9',I,4)+dot(80,51,2.4)
  mouth=line('M38 62q5-4 10 0')
 if mode=='sad':mouth=line('M38 62q5-4 10 0');extra=path('M77 29Q63 46 77 47Q91 46 77 29Z')
 if mode=='snore':extra=dot(77,44,10,W)+line('M72 43q1-4 5-4',I,2)+dot(87,28,4,W)
 if mode=='wave':extra=line('M75 36l3-6M82 42l6-4M84 50h7',I,3)
 if mode=='reading':eyes+=line('M22 46h18v6q-8 11-16 0ZM46 46h18l-2 6q-8 11-16 0ZM40 48h6',Y,2)
 if mode=='setup':extra=line('M70 42l6 6 13-16',I,4)
 if mode=='privacy':extra=path('M77 29l11 4v8q0 10-11 15-11-5-11-15v-8Z')+line('M72 41l4 4 6-8',Y,2.5)
 if mode=='vacation':eyes=path('M22 46H64L61 53Q55 60 48 53L45 49H41L38 53Q31 60 24 53Z',Y);extra=star(78,38,1)
 if mini:cap='';extra='';eyes=group(eyes,'translate(-5 -15) scale(1.12)');mouth=group(mouth,'translate(0 -8)')
 face=part(eyes,'eyes')+mouth
 crease=line('M35 74q8 4 16 0',Y,2.8)
 return part(group(body+cap+face+crease,'rotate(-17 50 55)'),'body')+part(extra,'signal')
modes='sleep snore ready listening thinking happy confused sad party reading setup privacy stretch wave vacation'.split()
for m in modes:
 art=kip(m)
 write('brand/kip/'+m+'.svg',svg(art,name='Kip '+m))
 duration={'listening':.68,'thinking':.85,'happy':.7,'party':.9,'confused':1.4}.get(m,3.2)
 peak={'happy':'translateY(-7px) rotate(6deg)','party':'translateY(-8px) rotate(-8deg)','confused':'rotate(8deg)','listening':'scale(1.025,1.04)','wave':'rotate(7deg)','stretch':'scale(1,1.08)'}.get(m,'scale(1.025,.955) rotate(-2deg)')
 css=f'''<style>@media(prefers-reduced-motion:no-preference){{
 .kip-body{{transform-origin:50px 84px;animation:breath {duration}s ease-in-out infinite}}
 .kip-signal{{transform-origin:78px 42px;animation:drift {duration*.75}s ease-in-out infinite}}
 .kip-pom{{animation:nod {duration}s ease-in-out infinite}}
 @keyframes breath{{50%{{transform:{peak}}}}}
 @keyframes drift{{50%{{transform:translate(1px,-3px) scale(1.08);opacity:.58}}}}
 @keyframes nod{{50%{{transform:translateY(2px)}}}}
 }}</style>'''
 write('motion/'+m+'.svg',svg(css+art,name='Kip '+m))
for n,r,art in [('launcher',23,kip()),('bubble',50,group(kip('sleep',True),'translate(2 -10) scale(1.02)')),('square',0,kip())]:
 write('brand/icons/'+n+'.svg',svg(f'<rect width="100" height="100" rx="{r}" fill="{Y}"/>'+art))
write('brand/icons/adaptive-foreground.svg',svg(group(kip(),'translate(17 17) scale(.66)')))
write('brand/icons/adaptive-background.svg',svg(path('M0 0H100V100H0Z',Y)))
write('brand/icons/monochrome.svg',svg(group(kip('sleep',True).replace(Y,'white').replace(I,'black'),'translate(17 17) scale(.66)')))
# Shape with kerning, then outline for predictable rendering without installed fonts.
font=TTFont(root/'brand/fonts/bricolage-grotesque.woff2')
instantiateVariableFont(font,{'wght':800},inplace=True)
font.flavor=None;stream=BytesIO();font.save(stream)
hf=hb.Font(hb.Face(stream.getvalue()));b=hb.Buffer();b.add_str('thumbnapp');b.guess_segment_properties();hb.shape(hf,b)
gs=font.getGlyphSet();pen=SVGPathPen(gs);x=0
for info,pos in zip(b.glyph_infos,b.glyph_positions):
 gs[font.getGlyphName(info.codepoint)].draw(TransformPen(pen,(.1,0,0,-.1,x,78)))
 x+=pos.x_advance*.1-2.8
word=path(pen.getCommands())
for label,art,width in [('wordmark',word,x+6),('horizontal',kip()+group(word,'translate(101 0)'),x+107)]:
 write('brand/logos/'+label+'.svg',svg(art,f'-1 0 {width} 105','thumbnapp'))
 write('brand/logos/'+label+'-reverse.svg',svg(art.replace(I,Y) if label=='wordmark' else art.replace(I,'TEMP').replace(Y,I).replace('TEMP',Y),f'-1 0 {width} 105','thumbnapp'))
