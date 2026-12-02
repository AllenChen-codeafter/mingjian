from PIL import Image, ImageDraw, ImageFont, ImageFilter
from pathlib import Path
import math, random

ROOT = Path('/root/workspace/node-ts-starter')
OUT = ROOT / 'artifacts' / 'design'
OUT.mkdir(parents=True, exist_ok=True)
FONT_PATH = '/system/fonts/DroidSansChinese.ttf'
S = 2  # supersampling for phone mockups

BG = (11,13,18,255)
SURF = (21,24,32,255)
SURF2 = (28,32,42,255)
SURF3 = (35,40,51,255)
LINE = (52,57,68,255)
TEXT = (245,246,248,255)
MUTED = (170,176,190,255)
LIME = (199,245,111,255)
LIME_DIM = (51,69,29,255)
PURPLE = (185,169,255,255)
PURPLE_DIM = (66,56,117,255)

def font(size, bold=False):
    f = ImageFont.truetype(FONT_PATH, int(size))
    return f

def text(draw, xy, s, size, color=TEXT, bold=False, anchor=None):
    f = font(size, bold)
    if bold:
        draw.text(xy, s, font=f, fill=color, anchor=anchor, stroke_width=max(1,int(size*0.025)), stroke_fill=color)
    else:
        draw.text(xy, s, font=f, fill=color, anchor=anchor)

def rounded(draw, box, radius, fill=None, outline=None, width=1):
    draw.rounded_rectangle(box, radius=radius, fill=fill, outline=outline, width=width)

def cover(size, palette, seed=0):
    random.seed(seed)
    im = Image.new('RGBA', (size,size), (0,0,0,0))
    d = ImageDraw.Draw(im)
    c1,c2,c3 = palette
    for y in range(size):
        t = y/(size-1)
        col = tuple(int(c1[i]*(1-t)+c2[i]*t) for i in range(3)) + (255,)
        d.line((0,y,size,y), fill=col)
    # abstract vinyl / shapes
    d.ellipse((size*0.52,size*0.04,size*1.16,size*0.68), fill=(*c3,150))
    d.ellipse((size*0.60,size*0.12,size*1.02,size*0.54), outline=(255,255,255,80), width=max(2,size//40))
    d.ellipse((size*0.22,size*0.55,size*0.55,size*0.88), fill=(255,255,255,24))
    d.line((size*0.10,size*0.82,size*0.58,size*0.34), fill=(255,255,255,55), width=max(2,size//45))
    d.line((0,size*0.92,size,size*0.92), fill=(0,0,0,60), width=max(2,size//35))
    mask = Image.new('L',(size,size),0)
    ImageDraw.Draw(mask).rounded_rectangle((0,0,size-1,size-1), radius=int(size*0.10), fill=255)
    im.putalpha(mask)
    return im

PALETTES = [
    ((29,58,82),(9,18,28),(199,245,111)),
    ((91,43,38),(24,14,20),(255,176,119)),
    ((36,32,70),(12,12,24),(185,169,255)),
    ((22,59,52),(8,20,18),(145,233,190)),
    ((70,44,22),(20,14,10),(240,188,105)),
    ((45,45,52),(15,15,18),(210,214,225)),
]

def status_bar(d, w):
    text(d,(34*S,20*S),'9:41',17*S,TEXT,True)
    # signal
    x=w-160*S
    for i in range(4):
        h=(5+i*3)*S
        d.rounded_rectangle((x+i*9*S,34*S-h,x+i*9*S+5*S,34*S),radius=1*S,fill=TEXT)
    # wifi
    x=w-104*S
    for r in range(8,26,7):
        d.arc((x-r*S,20*S-r*S/2,x+r*S,20*S+r*S*1.2),200,340,fill=TEXT,width=2*S)
    # battery
    d.rounded_rectangle((w-48*S,22*S,w-22*S,36*S),radius=3*S,outline=TEXT,width=2*S)
    d.rounded_rectangle((w-45*S,25*S,w-28*S,33*S),radius=1*S,fill=TEXT)
    d.rounded_rectangle((w-20*S,27*S,w-16*S,31*S),radius=1*S,fill=TEXT)

def nav_icon(d, kind, x, y, color):
    if kind=='play':
        d.polygon([(x,y),(x+22*S,y+13*S),(x,y+26*S)],fill=color)
    elif kind=='library':
        d.ellipse((x,y+2*S,x+26*S,y+28*S),outline=color,width=2*S)
        d.ellipse((x+8*S,y+10*S,x+18*S,y+20*S),fill=color)
    elif kind=='radio':
        d.rounded_rectangle((x,y+8*S,x+28*S,y+24*S),radius=3*S,outline=color,width=2*S)
        d.line((x+7*S,y+8*S,x+15*S,y),fill=color,width=2*S)
        d.ellipse((x+11*S,y+13*S,x+19*S,y+21*S),fill=color)
    else:
        d.ellipse((x+5*S,y+5*S,x+23*S,y+23*S),outline=color,width=2*S)
        d.ellipse((x+11*S,y+11*S,x+17*S,y+17*S),outline=color,width=2*S)

def bottom_nav(im, active=1):
    d=ImageDraw.Draw(im)
    w,h=im.size
    y=h-92*S
    d.line((0,y,w,y),fill=(28,32,42,255),width=1*S)
    items=[('play','播放'),('library','音乐库'),('radio','电台'),('gear','设置')]
    for i,(kind,label) in enumerate(items):
        cx=int((i+0.5)*w/4)
        color=LIME if i==active else (130,136,150,255)
        if i==active:
            d.rounded_rectangle((cx-36*S,y+28*S,cx+36*S,h-12*S),radius=20*S,fill=(33,42,24,255))
        nav_icon(d,kind,cx-14*S,y+14*S,color)
        text(d,(cx,h-24*S),label,11*S,color,bold=(i==active),anchor='ms')

def album_grid_mockup():
    w,h=560*S,1216*S
    im=Image.new('RGBA',(w,h),BG); d=ImageDraw.Draw(im)
    status_bar(d,w)
    text(d,(30*S,62*S),'MINGJIAN',11*S,LIME,True)
    text(d,(30*S,86*S),'专辑库',30*S,TEXT,True)
    # plus and view toggle
    d.line((w-56*S,92*S,w-32*S,92*S),fill=TEXT,width=3*S); d.line((w-44*S,80*S,w-44*S,104*S),fill=TEXT,width=3*S)
    # grid icon
    for gx in range(2):
        for gy in range(2):
            d.rounded_rectangle((w-94*S+gx*12*S,82*S+gy*12*S,w-84*S+gx*12*S,92*S+gy*12*S),radius=2*S,fill=LIME)
    # tabs
    tabs=[('播放列表 4',30,False),('歌手 6',205,False),('专辑库 12',380,True)]
    for s,x,active in tabs:
        text(d,(x*S,148*S),s,15*S,LIME if active else MUTED,bold=active)
        if active:
            d.rounded_rectangle((x*S,171*S,(x+95)*S,175*S),radius=2*S,fill=LIME)
    # count + sort
    text(d,(30*S,206*S),'共 12 张 · 星标优先',11*S,MUTED)
    text(d,(w-90*S,206*S),'排序',11*S,LIME,True)
    # grid
    x0=30*S; gap=10*S; cell=(w-60*S-gap*2)//3
    titles=['我去2000年','陈升精选','成龙精选','春龙交响夜','天黑','王菲精选','骆驼·飞鸟·鱼','山丘','八度空间','范特西','叶惠美','七里香']
    artists=['朴树','陈升','成龙','罗大佑','阿杜','王菲','齐豫','李宗盛','周杰伦','周杰伦','周杰伦','周杰伦']
    for idx in range(12):
        col=idx%3; row=idx//3
        x=x0+col*(cell+gap); y=242*S+row*220*S
        c=cover(cell, PALETTES[idx%len(PALETTES)], idx)
        im.alpha_composite(c,(x,y))
        if idx==0:
            d.rounded_rectangle((x-2*S,y-2*S,x+cell+2*S,y+cell+2*S),radius=int(cell*0.11),outline=LIME,width=3*S)
            # equalizer badge
            d.rounded_rectangle((x+cell-34*S,y+8*S,x+cell-8*S,y+30*S),radius=6*S,fill=(11,13,18,220))
            for bi,bh in enumerate((7,12,9)):
                d.rounded_rectangle((x+cell-29*S+bi*7*S,y+26*S-bh*S,x+cell-26*S+bi*7*S,y+26*S),radius=1*S,fill=LIME)
        if idx in (2,5):
            # star badge
            cx,cy=x+cell-14*S,y+14*S
            pts=[]
            for k in range(10):
                ang=-math.pi/2+k*math.pi/5
                r=9*S if k%2==0 else 4*S
                pts.append((cx+r*math.cos(ang),cy+r*math.sin(ang)))
            d.polygon(pts,fill=(11,13,18,220))
            pts2=[]
            for k in range(10):
                ang=-math.pi/2+k*math.pi/5
                r=7*S if k%2==0 else 3*S
                pts2.append((cx+r*math.cos(ang),cy+r*math.sin(ang)))
            d.polygon(pts2,fill=LIME)
        text(d,(x,y+cell+12*S),titles[idx],12*S,TEXT,True)
        text(d,(x,y+cell+29*S),artists[idx],10*S,MUTED)
    bottom_nav(im,1)
    return im

def draw_shuffle(d,cx,cy,color):
    d.line((cx-13*S,cy-9*S,cx+13*S,cy+9*S),fill=color,width=2*S)
    d.line((cx-13*S,cy+9*S,cx+13*S,cy-9*S),fill=color,width=2*S)
    d.polygon([(cx+7*S,cy-11*S),(cx+14*S,cy-8*S),(cx+10*S,cy-3*S)],fill=color)
    d.polygon([(cx+7*S,cy+11*S),(cx+14*S,cy+8*S),(cx+10*S,cy+3*S)],fill=color)

def draw_repeat(d,cx,cy,color):
    d.rounded_rectangle((cx-14*S,cy-9*S,cx+14*S,cy+9*S),radius=5*S,outline=color,width=2*S)
    d.polygon([(cx+6*S,cy-15*S),(cx+14*S,cy-9*S),(cx+6*S,cy-3*S)],fill=color)
    d.polygon([(cx-6*S,cy+15*S),(cx-14*S,cy+9*S),(cx-6*S,cy+3*S)],fill=color)

def player_mockup():
    w,h=560*S,1216*S
    im=Image.new('RGBA',(w,h),BG)
    # ambient gradient
    amb=Image.new('RGBA',(w,h),(0,0,0,0)); ad=ImageDraw.Draw(amb)
    for y in range(h):
        t=y/h
        col=(18+int(26*(1-t)),28+int(32*(1-t)),38+int(40*(1-t)),30)
        ad.line((0,y,w,y),fill=col)
    im.alpha_composite(amb)
    glow=Image.new('RGBA',(w,h),(0,0,0,0)); gd=ImageDraw.Draw(glow)
    gd.ellipse((-180*S,180*S,430*S,720*S),fill=(46,96,128,55))
    gd.ellipse((250*S,550*S,780*S,1050*S),fill=(130,75,45,42))
    glow=glow.filter(ImageFilter.GaussianBlur(70*S))
    im.alpha_composite(glow)
    d=ImageDraw.Draw(im)
    status_bar(d,w)
    text(d,(30*S,62*S),'MINGJIAN',11*S,LIME,True)
    text(d,(30*S,86*S),'鸣涧潮生',26*S,TEXT,True)
    # cover
    cs=300*S; cx=(w-cs)//2; cy=170*S
    d.ellipse((cx-8*S,cy-8*S,cx+cs+8*S,cy+cs+8*S),fill=(0,0,0,80))
    c=cover(cs,((31,82,112),(10,18,26),(199,245,111)),11).convert('RGBA')
    mask=Image.new('L',(cs,cs),0); ImageDraw.Draw(mask).ellipse((0,0,cs,cs),fill=255)
    c.putalpha(mask)
    im.alpha_composite(c,(cx,cy))
    d.ellipse((cx+cs//2-10*S,cy+cs//2-10*S,cx+cs//2+10*S,cy+cs//2+10*S),fill=(11,13,18,255))
    d.ellipse((cx+cs//2-4*S,cy+cs//2-4*S,cx+cs//2+4*S,cy+cs//2+4*S),fill=LIME)
    # metadata
    text(d,(w//2,530*S),'他一定很愛妳',25*S,TEXT,True,anchor='ms')
    text(d,(w//2,570*S),'阿杜 · 阿杜.2002 - 天黑【海蝶】',11*S,MUTED,anchor='ms')
    # progress
    y=635*S; x0=30*S; x1=w-30*S
    d.rounded_rectangle((x0,y,x1,y+3*S),radius=2*S,fill=(70,75,88,255))
    d.rounded_rectangle((x0,y,x0+int((x1-x0)*0.32),y+3*S),radius=2*S,fill=LIME)
    d.ellipse((x0+int((x1-x0)*0.32)-6*S,y-5*S,x0+int((x1-x0)*0.32)+6*S,y+9*S),fill=LIME)
    text(d,(x0,y+14*S),'01:08',9*S,MUTED)
    text(d,(x1,y+14*S),'03:33',9*S,MUTED,anchor='ra')
    # controls
    cy=745*S
    draw_shuffle(d,54*S,cy,MUTED)
    d.polygon([(176*S,cy-12*S),(176*S,cy+12*S),(156*S,cy)],fill=TEXT)
    d.rounded_rectangle((154*S,cy-12*S,158*S,cy+12*S),fill=TEXT)
    d.ellipse((w//2-46*S,cy-46*S,w//2+46*S,cy+46*S),fill=LIME)
    d.polygon([(w//2-9*S,cy-17*S),(w//2-9*S,cy+17*S),(w//2+18*S,cy)],fill=(24,33,14,255))
    d.polygon([(w-176*S,cy-12*S),(w-176*S,cy+12*S),(w-156*S,cy)],fill=TEXT)
    d.rounded_rectangle((w-158*S,cy-12*S,w-154*S,cy+12*S),fill=TEXT)
    draw_repeat(d,w-54*S,cy,MUTED)
    # secondary actions (P1)
    text(d,(w//2,850*S),'收藏    ·    播放队列    ·    更多',10*S,MUTED,anchor='ms')
    # up-next card
    rounded(d,(30*S,888*S,w-30*S,1048*S),14*S,fill=(21,24,32,210),outline=(45,50,62,255),width=1*S)
    text(d,(46*S,906*S),'接下来',9*S,LIME,True)
    d.line((46*S,928*S,w-46*S,928*S),fill=(45,50,62,255),width=1*S)
    for i,(t,sub) in enumerate([('天黑','阿杜'),('坚持到底','阿杜')]):
        yy=948*S+i*48*S
        d.ellipse((46*S,yy+2*S,58*S,yy+14*S),outline=MUTED,width=1*S)
        d.polygon([(50*S,yy+5*S),(50*S,yy+11*S),(55*S,yy+8*S)],fill=MUTED)
        text(d,(70*S,yy+1*S),t,10*S,TEXT,True)
        text(d,(70*S,yy+18*S),sub,8*S,MUTED)
    bottom_nav(im,0)
    return im

def switch(d,x,y,on):
    d.rounded_rectangle((x,y,x+34*S,y+20*S),radius=10*S,fill=(55,92,36,255) if on else (48,52,63,255))
    cx=x+24*S if on else x+10*S
    d.ellipse((cx-8*S,y+2*S,cx+8*S,y+18*S),fill=LIME if on else (130,136,150,255))

def settings_mockup():
    w,h=560*S,1216*S
    im=Image.new('RGBA',(w,h),BG); d=ImageDraw.Draw(im)
    status_bar(d,w)
    text(d,(30*S,64*S),'‹',22*S,TEXT)
    text(d,(56*S,62*S),'设置',28*S,TEXT,True)
    text(d,(30*S,104*S),'外观、反馈与数据',11*S,MUTED)
    y=132*S
    def card(y,title,summary='',open=False,rows=None):
        hgt=(236 if open else 66)*S
        rounded(d,(24*S,y,w-24*S,y+hgt),14*S,fill=SURF,outline=LINE,width=1*S)
        text(d,(40*S,y+15*S),title,13*S,TEXT,True)
        if not open and summary:
            text(d,(40*S,y+36*S),summary,9*S,MUTED)
        cx=w-48*S; cy=y+22*S
        if open:
            d.line((cx-5*S,cy+3*S,cx,cy-3*S),fill=MUTED,width=2*S)
            d.line((cx,cy-3*S,cx+5*S,cy+3*S),fill=MUTED,width=2*S)
        else:
            d.line((cx-5*S,cy-3*S,cx,cy+3*S),fill=MUTED,width=2*S)
            d.line((cx,cy+3*S,cx+5*S,cy-3*S),fill=MUTED,width=2*S)
        if open and rows:
            yy=y+50*S
            for label,desc,on in rows:
                text(d,(40*S,yy),label,12*S,TEXT,True)
                text(d,(40*S,yy+20*S),desc,9*S,MUTED)
                switch(d,w-64*S,yy+2*S,on)
                yy+=57*S
        return y+hgt+12*S
    y=card(y,'交互反馈',open=True,rows=[('触感反馈','播放、队列、收藏、排序、导入结果',True),('完成提示音','仅导入完成 · 播放时自动静音',False),('后台完成通知','后台只发通知，不振动不播音',True)])
    y=card(y,'本机数据','缓存、音乐库记录与网络')
    y=card(y,'配置备份','Documents/MingJian · 自动备份')
    y=card(y,'实时字幕','本机识别 · 播放时启用')
    y=card(y,'关于与诊断','版本、许可与异常日志')
    text(d,(30*S,h-42*S),'设置项改为“摘要 + 展开”，危险操作收进分组内。',9*S,MUTED)
    return im

def save(im,name):
    im=im.convert('RGB').resize((560,1216),Image.LANCZOS)
    p=OUT/name; im.save(p,quality=94); print(p)

album=album_grid_mockup(); save(album,'album_grid.png')
player=player_mockup(); save(player,'player.png')
settings=settings_mockup(); save(settings,'settings.png')

# ---------------- Additional screens ----------------

def chevron(d,cx,cy,color,size=6,right=True):
    if right:
        d.line((cx-size*S,cy-size*S,cx,cy),fill=color,width=2*S)
        d.line((cx,cy,cx-size*S,cy+size*S),fill=color,width=2*S)
    else:
        d.line((cx+size*S,cy-size*S,cx,cy),fill=color,width=2*S)
        d.line((cx,cy,cx+size*S,cy+size*S),fill=color,width=2*S)

def search_icon(d,cx,cy,color):
    d.ellipse((cx-8*S,cy-8*S,cx+6*S,cy+6*S),outline=color,width=2*S)
    d.line((cx+5*S,cy+5*S,cx+11*S,cy+11*S),fill=color,width=2*S)

def drag_handle(d,cx,cy,color):
    for row in (-1,0,1):
        for col in (-1,1):
            d.ellipse((cx+col*3*S-1*S,cy+row*4*S-1*S,cx+col*3*S+1*S,cy+row*4*S+1*S),fill=color)

def folder_icon(d,cx,cy,color):
    d.rounded_rectangle((cx-12*S,cy-5*S,cx+12*S,cy+9*S),radius=3*S,outline=color,width=2*S)
    d.rounded_rectangle((cx-12*S,cy-10*S,cx-1*S,cy-4*S),radius=2*S,fill=color)

def music_icon(d,cx,cy,color):
    d.line((cx+5*S,cy-12*S,cx+5*S,cy+5*S),fill=color,width=2*S)
    d.line((cx+5*S,cy-12*S,cx+13*S,cy-9*S),fill=color,width=2*S)
    d.ellipse((cx-4*S,cy+2*S,cx+6*S,cy+10*S),fill=color)
    d.ellipse((cx+4*S,cy,cy*0+cx+14*S,cy+8*S),fill=color)

def library_header(d,w,title='音乐库'):
    text(d,(30*S,62*S),'MINGJIAN',11*S,LIME,True)
    text(d,(30*S,86*S),title,30*S,TEXT,True)
    d.line((w-56*S,92*S,w-32*S,92*S),fill=TEXT,width=3*S)
    d.line((w-44*S,80*S,w-44*S,104*S),fill=TEXT,width=3*S)

def library_tabs(d,w,active):
    tabs=[('播放列表 4',30,0),('歌手 6',205,1),('专辑库 12',380,2)]
    for label,x,idx in tabs:
        on=idx==active
        text(d,(x*S,148*S),label,15*S,LIME if on else MUTED,bold=on)
        if on:
            d.rounded_rectangle((x*S,171*S,(x+95)*S,175*S),radius=2*S,fill=LIME)

def small_play(d,cx,cy,color,size=14):
    d.polygon([(cx-size*S,cy-size*S),(cx-size*S,cy+size*S),(cx+size*S,cy)],fill=color)

def playlist_mockup():
    w,h=560*S,1216*S
    im=Image.new('RGBA',(w,h),BG); d=ImageDraw.Draw(im)
    status_bar(d,w); library_header(d,w); library_tabs(d,w,0)
    # playlist selector
    rounded(d,(24*S,196*S,w-24*S,244*S),12*S,fill=SURF,outline=LINE)
    text(d,(40*S,212*S),'默认播放列表',13*S,TEXT,True)
    text(d,(40*S,228*S),'4 首 · 本地音乐',8.5*S,MUTED)
    text(d,(w-48*S,214*S),'切换 ▾',9*S,LIME,True,anchor='ra')
    tracks=[('他一定很愛妳','阿杜','3:28',0),('天黑','阿杜','4:12',1),('天天看到你','阿杜','3:46',2),('春龙交响夜','罗大佑','5:06',3),('少年游','优客李林','4:36',4)]
    for i,(title,artist,dur,idx) in enumerate(tracks):
        y=262*S+i*82*S
        if idx==0:
            rounded(d,(20*S,y-6*S,w-20*S,y+68*S),12*S,fill=(32,41,27,255))
        c=cover(52*S,PALETTES[idx],idx); im.alpha_composite(c,(30*S,y))
        text(d,(96*S,y+8*S),title,13*S,TEXT,True)
        text(d,(96*S,y+30*S),artist,10*S,MUTED)
        if idx==0:
            for bi,bh in enumerate((6,10,8)):
                d.rounded_rectangle((w-94*S+bi*7*S,y+28*S-bh*S,w-91*S+bi*7*S,y+28*S),radius=1*S,fill=LIME)
        else:
            text(d,(w-50*S,y+10*S),dur,9*S,MUTED,anchor='ra')
        d.ellipse((w-38*S,y+20*S,w-30*S,y+28*S),outline=(90,96,110,255),width=1*S)
        d.ellipse((w-36*S,y+22*S,w-32*S,y+26*S),fill=(90,96,110,255))
    text(d,(30*S,700*S),'长按歌曲进入排序 · 左滑删除',9*S,MUTED)
    bottom_nav(im,1)
    return im

def artists_mockup():
    w,h=560*S,1216*S
    im=Image.new('RGBA',(w,h),BG); d=ImageDraw.Draw(im)
    status_bar(d,w); library_header(d,w); library_tabs(d,w,1)
    text(d,(30*S,200*S),'6 位歌手 · 长按排序',9*S,MUTED)
    text(d,(w-88*S,200*S),'排序',9*S,LIME,True)
    artists=[('阿杜','3 张专辑 · 24 首'),('罗大佑','2 张专辑 · 22 首'),('陈升','2 张专辑 · 18 首'),('成龙','1 张专辑 · 14 首'),('王菲','2 张专辑 · 20 首'),('朴树','1 张专辑 · 11 首')]
    for i,(name,sub) in enumerate(artists):
        y=232*S+i*86*S
        c=cover(54*S,PALETTES[i],i+7)
        mask=Image.new('L',(54*S,54*S),0); ImageDraw.Draw(mask).ellipse((0,0,54*S,54*S),fill=255)
        c.putalpha(mask); im.alpha_composite(c,(30*S,y))
        text(d,(98*S,y+6*S),name,14*S,TEXT,True)
        text(d,(98*S,y+30*S),sub,9*S,MUTED)
        chevron(d,w-38*S,y+22*S,MUTED)
    bottom_nav(im,1)
    return im

def album_detail_mockup():
    w,h=560*S,1216*S
    im=Image.new('RGBA',(w,h),BG)
    amb=Image.new('RGBA',(w,h),(0,0,0,0)); ad=ImageDraw.Draw(amb)
    for y in range(h):
        t=y/h; ad.line((0,y,w,y),fill=(18+int(28*(1-t)),30+int(30*(1-t)),34+int(24*(1-t)),55))
    im.alpha_composite(amb); d=ImageDraw.Draw(im)
    status_bar(d,w)
    text(d,(30*S,64*S),'‹',24*S,TEXT)
    text(d,(56*S,62*S),'专辑',13*S,TEXT,True)
    text(d,(w-34*S,62*S),'⋯',20*S,TEXT,anchor='ra')
    cs=230*S; cx=(w-cs)//2; cy=110*S
    c=cover(cs,PALETTES[4],4).convert('RGBA')
    mask=Image.new('L',(cs,cs),0); ImageDraw.Draw(mask).rounded_rectangle((0,0,cs-1,cs-1),radius=int(cs*0.08),fill=255)
    c.putalpha(mask); im.alpha_composite(c,(cx,cy))
    text(d,(w//2,370*S),'阿杜.2002 - 天黑【海蝶】',19*S,TEXT,True,anchor='ms')
    text(d,(w//2,400*S),'阿杜 · 10 首 · 2002',10*S,MUTED,anchor='ms')
    # actions
    rounded(d,(30*S,432*S,270*S,480*S),24*S,fill=LIME)
    small_play(d,62*S,456*S,(24,33,14,255),7)
    text(d,(82*S,448*S),'播放全部',12*S,(24,33,14,255),True)
    rounded(d,(282*S,432*S,w-30*S,480*S),24*S,fill=(25,29,38,235),outline=LINE)
    text(d,(w//2+126*S,448*S),'☆ 收藏',11*S,TEXT,True,anchor='ms')
    # track list
    tracks=[('01','他一定很愛妳'),('02','天黑'),('03','天天看到你'),('04','一個人住'),('05','ANDY')]
    for i,(num,title) in enumerate(tracks):
        y=510*S+i*54*S
        if i==0:
            d.rounded_rectangle((24*S,y-4*S,w-24*S,y+44*S),radius=9*S,fill=(31,40,26,255))
            for bi,bh in enumerate((5,9,7)):
                d.rounded_rectangle((32*S+bi*4*S,y+26*S-bh*S,35*S+bi*4*S,y+26*S),radius=1*S,fill=LIME)
        else:
            text(d,(44*S,y+12*S),num,9*S,MUTED)
        text(d,(82*S,y+8*S),title,11*S,TEXT,True)
        text(d,(w-38*S,y+8*S),'⋯',13*S,MUTED,anchor='ra')
    bottom_nav(im,1)
    return im

def radio_header(d,w,active=0):
    text(d,(30*S,62*S),'MINGJIAN',11*S,LIME,True)
    text(d,(30*S,86*S),'电台',30*S,TEXT,True)
    search_icon(d,w-40*S,94*S,TEXT)
    for i,(label,on) in enumerate([('发现',active==0),('我的电台',active==1)]):
        xx=30*S+i*96*S
        text(d,(xx,148*S),label,14*S,LIME if on else MUTED,bold=on)
        if on:
            d.rounded_rectangle((xx,170*S,xx+50*S,174*S),radius=2*S,fill=LIME)

def radio_discovery_mockup():
    w,h=560*S,1216*S
    im=Image.new('RGBA',(w,h),BG); d=ImageDraw.Draw(im)
    status_bar(d,w); radio_header(d,w,0)
    rounded(d,(30*S,196*S,w-30*S,242*S),22*S,fill=SURF,outline=LINE)
    text(d,(50*S,210*S),'搜索电台、节目或主播',10*S,MUTED)
    chips=['推荐','音乐','新闻','故事']
    x=30*S
    for i,ch in enumerate(chips):
        tw=58*S
        fill=LIME if i==0 else SURF2
        rounded(d,(x,260*S,x+tw,288*S),14*S,fill=fill)
        text(d,(x+tw//2,268*S),ch,9*S,(24,33,14,255) if i==0 else MUTED,anchor='mt')
        x+=tw+10*S
    text(d,(30*S,318*S),'为你推荐',14*S,TEXT,True)
    cards=[('城市民谣','正在直播 · 1.2 万人',(31,58,82),'FM'),('深夜电台','昨晚 · 情感',(70,44,22),'AM'),('新闻早班车','今天 07:00',(45,32,70),'NEWS'),('爵士现场','正在直播 · 3,416 人',(22,59,52),'JAZZ')]
    for i,(name,sub,col,tag) in enumerate(cards):
        colx=30*S+(i%2)*(265*S); y=350*S+(i//2)*190*S
        rounded(d,(colx,y,colx+245*S,y+160*S),14*S,fill=col)
        d.ellipse((colx+16*S,y+16*S,colx+62*S,y+62*S),fill=(11,13,18,145))
        text(d,(colx+39*S,y+34*S),tag,8*S,LIME,True,anchor='mm')
        text(d,(colx+16*S,y+94*S),name,13*S,TEXT,True)
        text(d,(colx+16*S,y+116*S),sub,8*S,(220,225,235,210))
        d.ellipse((colx+206*S,y+108*S,colx+236*S,y+138*S),fill=(11,13,18,180))
        small_play(d,colx+221*S,y+123*S,LIME,6)
    bottom_nav(im,2)
    return im

def my_radio_mockup():
    w,h=560*S,1216*S
    im=Image.new('RGBA',(w,h),BG); d=ImageDraw.Draw(im)
    status_bar(d,w); radio_header(d,w,1)
    text(d,(30*S,198*S),'已保存 4 个 · 长按排序',9*S,MUTED)
    text(d,(w-98*S,198*S),'调整顺序',9*S,LIME,True)
    stations=[('城市民谣','http://radio.example/fm'),('新闻早班车','http://radio.example/news'),('爵士现场','http://radio.example/jazz'),('深夜电台','http://radio.example/night')]
    for i,(name,url) in enumerate(stations):
        y=230*S+i*92*S
        if i==0:
            rounded(d,(24*S,y-6*S,w-24*S,y+78*S),12*S,fill=(32,41,27,255))
        text(d,(44*S,y+8*S),f'{i+1:02d}',14*S,LIME if i==0 else MUTED,True)
        text(d,(78*S,y+6*S),name,13*S,TEXT,True)
        text(d,(78*S,y+30*S),url,8*S,MUTED)
        d.ellipse((w-90*S,y+22*S,w-70*S,y+42*S),outline=LIME if i==0 else (90,96,110,255),width=2*S)
        small_play(d,w-80*S,y+32*S,LIME if i==0 else (90,96,110,255),4)
        drag_handle(d,w-38*S,y+32*S,MUTED)
    rounded(d,(30*S,640*S,w-30*S,688*S),18*S,fill=SURF,outline=LINE)
    text(d,(w//2,656*S),'＋  手动添加直播地址',10*S,TEXT,True,anchor='ms')
    bottom_nav(im,2)
    return im

def import_sheet_mockup():
    base=album_grid_mockup()
    w,h=base.size
    dim=Image.new('RGBA',(w,h),(0,0,0,155)); base.alpha_composite(dim)
    d=ImageDraw.Draw(base)
    top=1420
    d.rounded_rectangle((0,top,w,h),radius=28*S,fill=(21,24,32,255))
    d.rounded_rectangle((w//2-22*S,top+14*S,w//2+22*S,top+20*S),radius=3*S,fill=(80,86,100,255))
    text(d,(30*S,top+50*S),'导入音乐',20*S,TEXT,True)
    text(d,(30*S,top+82*S),'选择文件或整个专辑文件夹',9*S,MUTED)
    # option cards
    cards=[('选择音频文件','MP3 / WAV / FLAC，支持多选','♪'),('选择专辑文件夹','读取 CUE、APE 与同目录封面','▤')]
    for i,(title,desc,icon) in enumerate(cards):
        y=top+120*S+i*118*S
        rounded(d,(30*S,y,w-30*S,y+100*S),14*S,fill=(28,32,42,255),outline=(52,57,68,255))
        d.ellipse((46*S,y+20*S,86*S,y+60*S),fill=(51,69,29,255))
        if i==0:
            music_icon(d,66*S,y+40*S,LIME)
        else:
            folder_icon(d,66*S,y+40*S,LIME)
        text(d,(102*S,y+20*S),title,12*S,TEXT,True)
        text(d,(102*S,y+44*S),desc,8*S,MUTED)
        text(d,(w-48*S,y+32*S),'›',17*S,MUTED,anchor='ra')
    text(d,(30*S,top+368*S),'最近导入',9*S,MUTED)
    for i,name in enumerate(['阿杜.2002 - 天黑【海蝶】','罗大佑《春龙交响夜》']):
        rounded(d,(30*S,top+390*S+i*36*S,w-30*S,top+422*S+i*36*S),8*S,fill=(28,32,42,255))
        text(d,(42*S,top+400*S+i*36*S),name,8*S,MUTED)
    text(d,(w//2,h-22*S),'取消',9*S,MUTED,anchor='ms')
    return base

def subtitle_mockup():
    w,h=560*S,1216*S
    im=Image.new('RGBA',(w,h),(9,11,16,255))
    glow=Image.new('RGBA',(w,h),(0,0,0,0)); gd=ImageDraw.Draw(glow)
    gd.ellipse((-150*S,100*S,450*S,700*S),fill=(46,96,128,40))
    glow=glow.filter(ImageFilter.GaussianBlur(60*S)); im.alpha_composite(glow)
    d=ImageDraw.Draw(im)
    status_bar(d,w)
    text(d,(30*S,66*S),'×',21*S,TEXT)
    text(d,(w//2,78*S),'实时字幕',13*S,TEXT,True,anchor='ms')
    text(d,(w//2,104*S),'正在收听 · 城市民谣',8*S,MUTED,anchor='ms')
    # visual
    cx,cy=w//2,330*S
    d.ellipse((cx-130*S,cy-130*S,cx+130*S,cy+130*S),outline=(48,64,80,255),width=2*S)
    d.ellipse((cx-92*S,cy-92*S,cx+92*S,cy+92*S),outline=(52,80,74,255),width=2*S)
    for i,bh in enumerate((24,48,72,96,72,48,24,60,90,60,30,50)):
        x=cx-96*S+i*16*S
        d.rounded_rectangle((x,cy-bh*S//2,x+6*S,cy+bh*S//2),radius=2*S,fill=LIME if i in (3,4,8) else (70,100,80,255))
    # transcript
    lines=[('前一句识别内容，显示为灰色。',9*S,MUTED),('今天想和大家聊一聊，',13*S,TEXT),('那些陪伴我们很多年的歌。',13*S,TEXT),('下一句还会继续出现。',9*S,MUTED)]
    y=650*S
    for s,size,color in lines:
        text(d,(w//2,y),s,size,color,anchor='ms'); y+=38*S
    # status card
    rounded(d,(30*S,820*S,w-30*S,890*S),14*S,fill=SURF,outline=LINE)
    d.ellipse((46*S,844*S,58*S,856*S),fill=LIME)
    text(d,(70*S,842*S),'本机识别中',10*S,TEXT,True)
    text(d,(70*S,860*S),'不上传音频，不使用麦克风',8*S,MUTED)
    text(d,(w-42*S,850*S),'自动滚动',8*S,LIME,True,anchor='ra')
    text(d,(w//2,h-44*S),'观看完整字幕时保持封面背景，不黑屏。',8*S,MUTED,anchor='ms')
    return im

# generate additions
save(playlist_mockup(),'playlist.png')
save(artists_mockup(),'artists.png')
save(album_detail_mockup(),'album_detail.png')
save(radio_discovery_mockup(),'radio_discovery.png')
save(my_radio_mockup(),'my_radio.png')
save(import_sheet_mockup(),'import_sheet.png')
save(subtitle_mockup(),'subtitle.png')
