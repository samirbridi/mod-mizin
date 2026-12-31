"""Prepara os fundos com foto do MOD. Uso: python -I fundos.py PASTA_ORIGINAIS PASTA_RES PREVIA.jpg
Cada foto vira 1832x984 (tela sem a barra) com o carro na parte direita, porque a esquerda tem o relogio e os botoes.
Quando a foto anda para a direita, o vazio da esquerda e preenchido com ela espelhada e desfocada."""
import sys, pathlib
from PIL import Image, ImageFilter, ImageOps, ImageDraw
W, H = 1832, 984
# arquivo: (nome, escala sobre o cobrir, deslocamento x, posicao vertical 0..1, centro x da miniatura)
F = {'25': ('garagem', 1, 400, .5), '26': ('cidade', 1, 390, .35), '27': ('sol', 1, 330, .45), '28': ('transito', 1, 0, .6),
     '29': ('estudio', 1, 330, .5), '30': ('amanhecer', 1, 190, .55), '31': ('neblina', 1, 0, .5), '32': ('curva', 1, 0, 1)}
org, res, prev = map(pathlib.Path, sys.argv[1:4]); mapa = []
for n, (nome, e, dx, py) in F.items():
    m = Image.open(org/f'{n}.webp').convert('RGB')
    k = max(W/m.width, H/m.height)*e; m = m.resize((round(m.width*k), round(m.height*k)), Image.LANCZOS)
    y = round((m.height-H)*py)
    if dx == 0: x = round((m.width-W)*(.62 if n == '31' else .5)); f = m.crop((x, y, x+W, y+H))
    else:
        m = m.crop((0, y, m.width, y+H)); f = Image.new('RGB', (W, H))
        f.paste(m, (dx, 0)); f.paste(ImageOps.mirror(m.crop((0, 0, dx, H))), (0, 0))
        b = f.filter(ImageFilter.GaussianBlur(38)); ms = Image.new('L', (W, 1))
        for i in range(W): ms.putpixel((i, 0), max(0, min(255, round(255*(1-(i-dx*.45)/(dx*.75))))))
        f = Image.composite(b, f, ms.resize((W, H)))
    f.save(res/f'f_{nome}.webp', quality=96, method=6, use_sharp_yuv=True)
    p = f.crop((W-1500, 60, W, 60+900)).resize((400, 240), Image.LANCZOS); p.save(res/f'm_{nome}.webp', quality=92, method=6)
    mapa.append(f)
t = Image.new('RGB', (1840, 1000*2))
for i, f in enumerate(mapa): t.paste(f.resize((916, 492)), ((i % 2)*924, i//2*500))
t.save(prev, quality=85)
