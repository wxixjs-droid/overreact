"""Original vector artwork. Each part uses a 256-unit local coordinate system."""
from pathlib import Path
import math
import re
import skia
from PIL import Image, ImageDraw
from shapely import Polygon, affinity, union_all

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / 'src/main/resources/assets/overreact'
SVG = ROOT / 'art/svg'
PNG = ASSETS / 'textures/reactions'
GUI = ASSETS / 'textures/gui'
PREVIEW = ROOT / 'previews'
for folder in (SVG, PNG, GUI, PREVIEW):
    folder.mkdir(parents=True, exist_ok=True)

INK = '#211829'
CREAM = '#fff7df'
red = ('#ff664a', '#f33038', '#bf122e')
gold = ('#fff390', '#ffcc21', '#ff8b19')
blue = ('#95faff', '#32c4ff', '#2072db')
mint = ('#b9fff0', '#43dfbd', '#14999d')
pink = ('#ffbfaf', '#ff605b', '#d22452')
violet = ('#8073dd', '#45399c', '#211c53')
navy = ('#5675d0', '#233876', '#161635')

def polygon(d):
    tokens = iter(re.findall(r'[MLCQZ]|-?\d+(?:\.\d+)?', d))
    points = []
    for token in tokens:
        if token == 'Z':
            break
        count = dict(M=1, L=1, C=3, Q=2)[token]
        nodes = [(float(next(tokens)), float(next(tokens))) for _ in range(count)]
        if count == 1:
            points.extend(nodes)
            continue
        nodes.insert(0, points[-1])
        steps = max(4, round(sum(math.dist(a, b) for a, b in zip(nodes, nodes[1:])) / 5))
        for step in range(1, steps + 1):
            t = step / steps
            points.append(tuple(sum(math.comb(count, i) * t**i * (1-t)**(count-i) * p[k]
                                    for i, p in enumerate(nodes)) for k in range(2)))
    return Polygon(points).buffer(0)

def path(shape):
    def ring(r):
        return 'M' + ' L'.join('%.2f %.2f' % p for p in list(r.coords)[:-1]) + ' Z'
    if shape.geom_type == 'Polygon':
        return ' '.join(map(ring, [shape.exterior, *shape.interiors]))
    return ' '.join(map(path, shape.geoms))

def render(xml, filename, size=512):
    surface = skia.Surface(size, size)
    canvas = surface.getCanvas()
    canvas.clear(0)
    canvas.scale(size / 256, size / 256)
    skia.SVGDOM.MakeFromStream(skia.MemoryStream(xml.encode())).render(canvas)
    surface.makeImageSnapshot().save(str(filename), skia.kPNG)

def part(name, colors, curves, highlights=(), border=9):
    face = union_all([polygon(c) for c in curves])
    rim = face.buffer(border, quad_segs=5).simplify(.25)
    assert all(0 <= v <= 256 for v in rim.bounds), (name, rim.bounds)
    stops = ''.join(f'<stop offset="{offset}" stop-color="{color}"/>' for offset, color in zip((0,.63,1), colors))
    glints = ''.join(f'<path fill="{CREAM}" d="{d}"/>' for d in highlights)
    svg = f'''<svg xmlns="http://www.w3.org/2000/svg" width="256" height="256" viewBox="0 0 256 256">
  <defs><linearGradient id="paint" x1="0" y1="0" x2="0" y2="1">{stops}</linearGradient></defs>
  <path id="ink" fill="{INK}" fill-rule="evenodd" d="{path(rim)}"/>
  <path id="face" fill="url(#paint)" fill-rule="evenodd" d="{path(face)}"/>
  <g id="shine">{glints}</g>
</svg>'''
    (SVG / f'{name}.svg').write_text(svg, encoding='utf8')
    render(svg, PNG / f'{name}.png')
    render(svg.split('  <path id="face"')[0] + '</svg>', PNG / f'{name}_ink.png')
    render(re.sub('<path id="ink".*?/>', '', svg), PNG / f'{name}_face.png')
    return face, rim

def artwork():
    # The four bent wedges are separate around a diamond-shaped opening.
    arm = polygon('M23 91 C65 96 87 85 91 23 Q95 13 103 20 C131 63 107 109 77 113 Q44 120 22 103 Q13 95 23 91 Z')
    for i in range(4):
        shape = affinity.rotate(arm, 90*i, (128,128))
        part('anger'+str(i), red, [path(shape)], [path(affinity.rotate(
            polygon('M36 97 Q80 102 93 66 Q87 104 49 103 Z'), 90*i, (128,128)))], 7)
    part('drop', blue, ['M122 18 Q128 9 135 22 C152 77 209 126 202 174 C196 263 59 258 54 175 C48 119 111 66 122 18 Z'],
         ['M91 125 C114 91 122 104 105 137 Q96 154 94 174 C90 196 70 179 78 151 Z',
          'M163 203 Q180 190 185 170 Q191 206 151 217 Z'])
    for name, palette in [('surprise', gold), ('bang', pink)]:
        part(name, palette, ['M84 33 Q80 12 128 12 Q176 12 172 33 L149 169 Q145 185 128 185 Q111 185 107 169 Z'],
             ['M98 37 Q95 24 123 24 L116 108 Z'])
        part(name+'dot', palette, ['M128 193 C161 193 161 244 128 244 C95 244 95 193 128 193 Z'],
             ['M113 212 Q117 201 131 203 L120 215 Z'], 6)
    part('question', mint, ['M43 83 C37 5 170 -17 203 48 C243 126 150 122 149 166 Q148 182 124 181 Q99 181 100 162 C101 115 172 107 157 74 C147 47 95 51 90 83 Q86 98 68 97 Q45 96 43 83 Z',
                            'M124 193 C159 193 158 244 124 244 C91 244 91 193 124 193 Z'],
         ['M61 60 Q84 16 145 26 Q90 30 61 60 Z', 'M108 216 Q111 201 129 204 L116 216 Z'], 6)
    part('ba', pink, ['M22 182 Q65 138 75 78 Q77 62 91 68 L112 78 Q124 84 118 100 Q97 167 48 213 Q33 220 22 201 Q15 191 22 182 Z',
                      'M149 79 L167 69 Q177 66 184 77 Q225 135 236 191 Q239 203 228 209 L205 218 Q194 222 190 207 Q181 146 145 96 Q139 86 149 79 Z',
                      'M166 24 L182 17 L198 48 L182 55 Z', 'M204 20 L221 13 L237 44 L221 52 Z'],
         ['M83 83 L99 88 Q84 136 57 159 Z','M166 85 L175 81 L193 115 Z'], 6)
    part('ka', pink, ['M34 79 L103 75 L106 30 Q106 18 118 18 L144 18 Q154 18 153 30 L149 73 L221 70 Q236 70 234 88 L221 201 Q216 236 188 237 L152 233 Q141 231 141 221 L142 196 Q142 188 151 190 L168 192 Q178 192 179 181 L186 115 L143 117 Q129 198 61 239 Q51 244 42 233 L25 215 Q18 205 32 197 Q84 164 94 120 L36 123 Q24 124 24 113 L23 91 Q23 80 34 79 Z'],
         ['M36 91 L109 87 L60 100 Z', 'M116 29 L135 29 L116 65 Z', 'M165 86 L215 82 L213 122 L205 93 Z'], 7)
    for name, colors in [('gloom', navy),('violet', violet)]:
        part(name, colors, ['M101 26 Q102 10 128 10 Q154 10 155 26 L143 218 Q140 248 128 248 Q116 248 113 218 Z'],
             ['M110 32 Q112 20 123 20 L121 133 Z'], 5)

def expressions():
    part('heart', ('#ffc4dc','#ff5389','#c71257'),
         ['M128 231 C106 218 16 153 16 89 C16 22 89 6 128 67 C170 5 241 24 240 89 C239 155 150 220 128 231 Z'],
         ['M40 95 C32 67 64 37 88 55 Q59 58 54 89 Q48 106 40 95 Z',
          'M170 58 Q208 32 221 84 Q198 51 170 58 Z'], 10)
    part('spark', ('#fffbd5','#ffdb44','#ff8a17'),
         ['M118 22 Q128 4 138 22 Q151 102 230 117 Q249 128 230 139 Q155 151 139 232 Q128 248 117 232 Q101 155 23 139 Q6 128 23 117 Q105 100 118 22 Z'],
         ['M125 68 Q116 109 62 126 L111 125 Q127 119 125 68 Z',
          'M127 111 L143 128 L127 150 L111 128 Z'], 9)
    part('shock', ('#efffff','#72daff','#5163de'),
         ['M132 20 L212 20 Q223 20 215 34 L146 108 L199 99 Q215 97 202 113 L76 235 Q61 248 68 227 L104 148 L48 157 Q33 158 43 143 L119 26 Q122 20 132 20 Z'],
         ['M134 32 L174 32 L83 118 Z','M122 139 L158 125 L98 185 Z'], 9)
    for i, name in enumerate(('heart','spark','shock'),6):
        img = Image.open(PNG/f'{name}.png').convert('RGBA')
        img.resize((128,128),Image.Resampling.LANCZOS).save(GUI/f'reaction{i}.png')

def icons():
    # Hand-set bitmap lettering and navigation glyphs.
    alphabet = {'O':'01110 11011 11011 11011 11011 11011 01110',
                'V':'11011 11011 11011 11011 11011 01110 00100',
                'E':'11111 11000 11000 11110 11000 11000 11111',
                'R':'11110 11011 11011 11110 11100 11010 11011',
                'A':'01110 11011 11011 11111 11011 11011 11011',
                'C':'01111 11000 11000 11000 11000 11000 01111',
                'T':'111111 001100 001100 001100 001100 001100 001100'}
    pixels = []
    x = 2
    for letter in 'OVERREACT':
        for y, row in enumerate(alphabet[letter].split()):
            pixels.extend((x+i, y+2) for i, v in enumerate(row) if v=='1')
        x += len(row)+1
    logo = Image.new('RGBA',(x+2,13))
    draw = ImageDraw.Draw(logo)
    for dx,dy,color in [(0,3,INK),(0,2,'#9b2530'),(0,0,INK)]:
        for i,j in pixels:
            draw.rectangle((i-1+dx,j-1+dy,i+1+dx,j+1+dy),color)
    for i,j in pixels:
        draw.point((i,j), '#fff9dc' if j<5 else '#ffcf7e' if j<7 else '#ff6543')
    logo.save(GUI/'logo.png')
    Image.new('RGBA',(4,4),INK).save(PNG/'ink.png')
    Image.new('RGBA',(4,4),'#ffffff').save(PNG/'white.png')
    glyphs = ['0011100 0111110 1111111 1100011 1111111 0111110 0011100',
              '0010000 0110100 1111110 0111111 0011110 0010100 0000100',
              '0011100 0111110 1111111 1111111 1111100 0110000 0011000',
              '1000000 1100000 1110000 1111000 1111100 1111000 1100000',
              '0000001 0000111 0001111 0011100 0111000 1110000 1000000',
              '0011100 0100010 0000110 0001100 0001000 0000000 0001000']
    for n,glyph in enumerate(glyphs):
        image = Image.new('RGBA',(9,9))
        for y,row in enumerate(glyph.split()):
            for x,v in enumerate(row):
                if v=='1':
                    image.putpixel((x+1,y+1),(255,244,218,255))
        image.save(GUI/f'nav{n}.png')
    sheet = Image.new('RGB',(960,360),'#35343c')
    for i, name in enumerate(('anger','drop','surprise','gloom','question','baka')):
        img = Image.new('RGBA',(512,512))
        parts = {'anger':['anger'+str(k) for k in range(4)],'surprise':['surprise','surprisedot'],
                 'gloom':['gloom','violet'],'baka':['ba','ka','bang','bangdot']}.get(name,[name])
        for k,key in enumerate(parts):
            layer = Image.open(PNG/f'{key}.png').convert('RGBA')
            if name=='gloom':
                for stripe in range(7):
                    if stripe%2==k:
                        length = 400 + stripe%3*50
                        img.alpha_composite(layer.resize((240,length)),(stripe*64-62,22))
            elif name=='baka':
                img.alpha_composite(layer.resize((190,190)),(k*164,154) if k<2 else (330,154))
            else:
                img.alpha_composite(layer)
        if name=='anger':
            img.save(GUI/'icon.png')
        small = img.resize((128,128),Image.Resampling.LANCZOS)
        small.save(GUI/f'reaction{i}.png')
        sheet.paste(small,(16+i*160,140),small)
    sheet.paste(logo.resize((logo.width*6,78),Image.Resampling.NEAREST),((960-logo.width*6)//2,32))
    sheet.save(PREVIEW/'classic.png')

if __name__ == '__main__':
    artwork()
    expressions()
    icons()
