import os, random, glob, io
import cairosvg, chess
from PIL import Image, ImageDraw, ImageFont
random.seed(7)
SETS_DIR='sets'
os.makedirs('setpng',exist_ok=True)
sets={}
def load_set(name, srcdir):
    d=f'setpng/{name}'
    os.makedirs(d,exist_ok=True)
    out={}
    for p in [c+t for c in 'wb' for t in 'KQRBNP']:
        f=f'{d}/{p}.png'
        try:
            cairosvg.svg2png(url=f'{srcdir}/{p}.svg',write_to=f,output_width=160,output_height=160)
            out[p]=Image.open(f).convert('RGBA')
        except Exception as e:
            return None
    return out
sets['cburnett']=load_set('cburnett','svg')
for s in sorted(os.listdir(SETS_DIR)):
    r=load_set(s,f'{SETS_DIR}/{s}')
    if r: sets[s]=r
print('loaded sets:',len(sets),sorted(sets))
themes=[((240,217,181),(181,136,99)),((238,238,210),(118,150,86)),((222,227,230),(140,162,173)),((235,236,208),(119,149,86)),((230,230,230),(120,120,120)),((240,230,200),(160,110,70)),((200,215,235),(90,120,170))]
font=ImageFont.load_default()
def render(fen_board, setname, theme, sq, highlight=True, labels=True, pscale=None):
    ps=sets[setname]
    img=Image.new('RGB',(sq*8,sq*8))
    d=ImageDraw.Draw(img)
    for r in range(8):
        for c in range(8):
            col=theme[0] if (r+c)%2==0 else theme[1]
            d.rectangle([c*sq,r*sq,(c+1)*sq-1,(r+1)*sq-1],fill=col)
    img=img.convert('RGBA')
    if highlight:
        hl=random.sample([(r,c) for r in range(8) for c in range(8)],2)
        ov=Image.new('RGBA',img.size,(0,0,0,0)); od=ImageDraw.Draw(ov)
        for (r,c) in hl: od.rectangle([c*sq,r*sq,(c+1)*sq-1,(r+1)*sq-1],fill=(246,246,105,110))
        img=Image.alpha_composite(img,ov)
    rows=fen_board.split('/')
    k=pscale or random.uniform(0.86,1.0)
    for r,row in enumerate(rows):
        c=0
        for ch in row:
            if ch.isdigit(): c+=int(ch); continue
            key=('w' if ch.isupper() else 'b')+ch.upper()
            pim=ps[key].resize((int(sq*k),int(sq*k)),Image.LANCZOS)
            off=(sq-pim.size[0])//2
            img.alpha_composite(pim,(c*sq+off,r*sq+off))
            c+=1
    if labels:
        d=ImageDraw.Draw(img)
        for i in range(8):
            d.text((2,i*sq+2),str(8-i),fill=(90,70,50,255),font=font)
            d.text(((i+1)*sq-9,8*sq-12),'abcdefgh'[i],fill=(90,70,50,255),font=font)
    return img.convert('RGB')
def rand_fen():
    b=chess.Board()
    for _ in range(random.randint(12,90)):
        mv=list(b.legal_moves)
        if not mv or b.is_game_over(): break
        b.push(random.choice(mv))
    return b.board_fen()
train=['cburnett','merida','alpha','california','chess7','maestro','companion','leipzig','kosal','tatiana']
test=[s for s in sets if s not in train]
os.makedirs('testboards',exist_ok=True)
n=0
manifest=[]
for s in test+train:
    for i in range(5):
        fen=rand_fen(); theme=random.choice(themes); sq=random.choice([64,72,88,100,120])
        board=render(fen,s,theme,sq)
        # embed into phone-like screenshot half the time
        if i%2==0:
            W,H=1080,2160
            bg=random.choice([(32,30,28),(250,250,250),(22,34,50),(60,60,64)])
            shot=Image.new('RGB',(W,H),bg)
            bs=int(W*random.uniform(0.86,0.98)); board=board.resize((bs,bs),Image.LANCZOS)
            x=(W-bs)//2; y=random.randint(380,700)
            sd=ImageDraw.Draw(shot)
            sd.rectangle([0,0,W,140],fill=(50,50,55)); sd.rectangle([40,y-120,500,y-60],fill=(120,120,130)); sd.rectangle([0,H-300,W,H],fill=(45,45,50))
            sd.rectangle([60,y+bs+60,400,y+bs+110],fill=(120,120,130))
            shot.paste(board,(x,y)); board=shot
        name=f'testboards/{s}_{i}.png'
        board.save(name)
        manifest.append((name,s,fen,'train' if s in train else 'test'))
with open('testboards/manifest.txt','w') as f:
    for m in manifest: f.write('\t'.join(m)+'\n')
print('boards:',len(manifest),'test sets:',test)
# also template raster for kotlin: 6 types x train sets, filled silhouettes at 16x16 coverage
