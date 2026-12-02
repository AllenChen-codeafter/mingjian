from PIL import Image, ImageDraw, ImageFont, ImageFilter
from pathlib import Path
import math, random
ROOT=Path('/root/workspace/node-ts-starter')
OUT=ROOT/'design/ui-concept-v1/current-1.87'; OUT.mkdir(parents=True,exist_ok=True)
FONT='/system/fonts/DroidSansChinese.ttf'
W,H=560,1216
BG=(11,13,18,255); SURF=(21,24,32,255); SURF2=(28,32,42,255); LINE=(52,57,68,255)
TEXT=(245,246,248,255); MUTED=(170,176,190,255); LIME=(199,245,111,255); PURPLE=(185,169,255,255)

def f(s): return ImageFont.truetype(FONT,int(s))
def text(d,xy,s,size,color=TEXT,bold=False,anchor=None):
    ft=f(size)
    if bold: d.text(xy,s,font=ft,fill=color,anchor=anchor,stroke_width=max(1,int(size*0.02)),stroke_fill=color)
    else: d.text(xy,s,font=ft,fill=color,anchor=anchor)
def rr(d,box,r,fill=None,outline=None,w=1): d.rounded_rectangle(box,radius=r,fill=fill,outline=outline,width=w)
def cover(size,palette,seed=0):
    random.seed(seed); im=Image.new('RGBA',(size,size),(0,0,0,0)); d=ImageDraw.Draw(im)
    c1,c2,c3=palette
    for y in range(size):
        t=y/(size-1); col=tuple(int(c1[i]*(1-t)+c2[i]*t) for i in range(3))+(255,)
        d.line((0,y,size,y),fill=col)
    d.ellipse((size*.55,size*.05,size*1.15,size*.65),fill=c3+(120,))
    d.ellipse((size*.22,size*.55,size*.55,size*.88),fill=(255,255,255,28))
    d.line((size*.12,size*.82,size*.58,size*.34),fill=(255,255,255,50),width=max(2,size//45))
    mask=Image.new('L',(size,size),0); ImageDraw.Draw(mask).rounded_rectangle((0,0,size-1,size-1),radius=int(size*.10),fill=255)
    im.putalpha(mask); return im

PAL=[((29,58,82),(9,18,28),(199,245,111)),((91,43,38),(24,14,20),(255,176,119)),((36,32,70),(12,12,24),(185,169,255)),((22,59,52),(8,20,18),(145,233,190)),((70,44,22),(20,14,10),(240,188,105)),((45,45,52),(15,15,18),(210,214,225))]
def status(d):
    text(d,(30,18),'9:41',17,TEXT,True); x=W-150
    for i in range(4): d.rounded_rectangle((x+i*9,34-(5+i*3),x+i*9+5,34),radius=1,fill=TEXT)
    for r in (8,15,22): d.arc((W-118-r,20-r/2,W-118+r,20+r*1.2),200,340,fill=TEXT,width=2)
    d.rounded_rectangle((W-48,22,W-22,36),radius=3,outline=TEXT,width=2); d.rounded_rectangle((W-45,25,W-28,33),radius=1,fill=TEXT); d.rounded_rectangle((W-20,27,W-16,31),fill=TEXT)
def nav(im,active):
    d=ImageDraw.Draw(im); y=H-92
    d.line((0,y,W,y),fill=(28,32,42,255),width=1)
    for i,(label,kind) in enumerate([('播放','play'),('音乐库','library'),('电台','radio'),('设置','gear')]):
        cx=int((i+.5)*W/4); color=LIME if i==active else (130,136,150,255)
        if i==active: d.rounded_rectangle((cx-36,y+28,cx+36,H-12),radius=20,fill=(33,42,24,255))
        if kind=='play': d.polygon([(cx-7,y+14),(cx-7,y+32),(cx+11,y+23)],fill=color)
        elif kind=='library': d.ellipse((cx-13,y+14,cx+13,y+32),outline=color,width=2); d.ellipse((cx-5,y+20,cx+5,y+26),fill=color)
        elif kind=='radio': d.rounded_rectangle((cx-14,y+16,cx+14,y+32),radius=3,outline=color,width=2); d.line((cx-7,y+16,cx+2,y+9),fill=color,width=2); d.ellipse((cx-3,y+20,cx+5,y+28),fill=color)
        else: d.ellipse((cx-12,y+12,cx+12,y+32),outline=color,width=2); d.ellipse((cx-5,y+19,cx+5,y+25),outline=color,width=2)
        text(d,(cx,H-24),label,11,color,bold=(i==active),anchor='ms')

def header(d,title,plus=True):
    text(d,(30,76),title,30,TEXT,True)
    if plus:
        d.line((W-56,88,W-32,88),fill=TEXT,width=3); d.line((W-44,76,W-44,100),fill=TEXT,width=3)
def tabs(d,active):
    for i,(label,x) in enumerate([('播放列表 4',30),('歌手 6',205),('专辑库 12',380)]):
        on=i==active; text(d,(x,140),label,14,LIME if on else MUTED,bold=on)
        if on: rr(d,(x,162,x+95,166),2,fill=LIME)

def album_row(im,d,y,idx,title,artist,active=False):
    if active: rr(d,(20,y-4,W-20,y+70),12,fill=(32,41,27,255))
    c=cover(56,PAL[idx%len(PAL)],idx); im.alpha_composite(c,(30,y))
    text(d,(98,y+7),title,14,TEXT,True); text(d,(98,y+29),artist,12,MUTED)
    text(d,(W-40,y+18),'⋮',20,MUTED,anchor='ra')

def library_albums():
    im=Image.new('RGBA',(W,H),BG); d=ImageDraw.Draw(im); status(d); header(d,'音乐库'); tabs(d,2)
    text(d,(30,198),'长按专辑排序 · 星标始终在前',12,MUTED); text(d,(W-90,198),'调整顺序',12,MUTED)
    albums=[('我去2000年','朴树'),('陈升精选','陈升'),('成龙精选','成龙'),('春龙交响夜','罗大佑'),('天黑','阿杜'),('王菲精选','王菲')]
    for i,(t,a) in enumerate(albums):
        y=232+i*82; album_row(im,d,y,i,t,f'{a} · 11 首',i==0)
    nav(im,1); return im

def library_playlist():
    im=Image.new('RGBA',(W,H),BG); d=ImageDraw.Draw(im); status(d); header(d,'音乐库'); tabs(d,0)
    rr(d,(24,188,W-24,236),12,fill=SURF,outline=LINE)
    text(d,(40,202),'默认播放列表',13,TEXT,True); text(d,(40,219),'4 首 · 本地音乐',9,MUTED); text(d,(W-48,208),'切换 ▾',10,LIME,True,anchor='ra')
    tracks=[('他一定很愛妳','阿杜','3:28'),('天黑','阿杜','4:12'),('天天看到你','阿杜','3:46'),('春龙交响夜','罗大佑','5:06')]
    for i,(t,a,dur) in enumerate(tracks):
        y=256+i*82
        if i==0: rr(d,(20,y-4,W-20,y+70),12,fill=(32,41,27,255))
        c=cover(52,PAL[i],i); im.alpha_composite(c,(30,y+2))
        text(d,(96,y+8),t,13,TEXT,True); text(d,(96,y+30),a,10,MUTED); text(d,(W-52,y+12),dur,10,MUTED,anchor='ra')
    text(d,(30,600),'长按歌曲进入排序 · 左滑删除',9,MUTED)
    nav(im,1); return im

def artists():
    im=Image.new('RGBA',(W,H),BG); d=ImageDraw.Draw(im); status(d); header(d,'音乐库'); tabs(d,1)
    text(d,(30,198),'6 位歌手 · 长按排序',9,MUTED); text(d,(W-88,198),'排序',9,LIME,True)
    names=[('阿杜','3 张专辑 · 24 首'),('罗大佑','2 张专辑 · 22 首'),('陈升','2 张专辑 · 18 首'),('成龙','1 张专辑 · 14 首'),('王菲','2 张专辑 · 20 首')]
    for i,(name,sub) in enumerate(names):
        y=230+i*78
        d.ellipse((30,y,82,y+52),fill=(36,42,49,255))
        d.ellipse((47,y+13,65,y+29),outline=LIME,width=2); d.arc((40,y+26,72,y+48),200,340,fill=LIME,width=2)
        text(d,(96,y+4),name,15,TEXT,True); text(d,(96,y+27),sub,11,MUTED)
        text(d,(W-38,y+14),'⋮',16,MUTED,anchor='ra')
    nav(im,1); return im

def album_detail():
    im=Image.new('RGBA',(W,H),BG); d=ImageDraw.Draw(im); status(d)
    d.line((30,74,42,84),fill=TEXT,width=2); d.line((42,84,30,94),fill=TEXT,width=2)
    text(d,(W//2,72),'专辑',14,TEXT,True,anchor='ms'); text(d,(W-34,74),'☆',20,LIME,anchor='ra'); text(d,(W-72,74),'✎',17,MUTED,anchor='ra')
    c=cover(96,PAL[4],4); im.alpha_composite(c,(30,116))
    text(d,(146,120),'阿杜.2002 - 天黑【海蝶】',16,TEXT,True); text(d,(146,148),'阿杜',11,MUTED); text(d,(146,168),'10 首',10,MUTED)
    rr(d,(30,240,W-30,288),14,fill=LIME)
    d.polygon([(52,258),(52,274),(68,266)],fill=(24,33,14,255)); text(d,(86,254),'播放',12,(24,33,14,255),True)
    text(d,(30,312),'10 首歌曲',10,MUTED)
    for i,t in enumerate(['他一定很愛妳','天黑','天天看到你','一個人住','ANDY']):
        y=338+i*52
        if i==0: rr(d,(20,y-4,W-20,y+42),10,fill=(32,41,27,255))
        text(d,(38,y+9),f'{i+1:02d}',9,MUTED if i else LIME)
        text(d,(74,y+7),t,12,TEXT,True)
        text(d,(W-40,y+7),'⋮',13,MUTED,anchor='ra')
    nav(im,1); return im

def player():
    im=Image.new('RGBA',(W,H),(11,13,18,255)); d=ImageDraw.Draw(im); status(d)
    text(d,(30,60),'鸣涧潮生',26,TEXT,True)
    cs=300; cx=(W-cs)//2; cy=150
    c=cover(cs,PAL[0],1).convert('RGBA'); mask=Image.new('L',(cs,cs),0); ImageDraw.Draw(mask).ellipse((0,0,cs,cs),fill=255); c.putalpha(mask); im.alpha_composite(c,(cx,cy))
    d.ellipse((cx+cs//2-9,cy+cs//2-9,cx+cs//2+9,cy+cs//2+9),fill=BG); d.ellipse((cx+cs//2-3,cy+cs//2-3,cx+cs//2+3,cy+cs//2+3),fill=LIME)
    text(d,(W//2,500),'他一定很愛妳',24,TEXT,True,anchor='ms'); text(d,(W//2,536),'阿杜 · 阿杜.2002 - 天黑【海蝶】',11,MUTED,anchor='ms')
    y=600; d.rounded_rectangle((30,y,W-30,y+3),radius=2,fill=(70,75,88,255)); d.rounded_rectangle((30,y,178,y+3),radius=2,fill=LIME); d.ellipse((172,y-5,184,y+9),fill=LIME)
    text(d,(30,y+12),'01:08',9,MUTED); text(d,(W-30,y+12),'03:33',9,MUTED,anchor='ra')
    cy=700
    # shuffle
    d.line((44-12,cy-8,44+12,cy+8),fill=MUTED,width=2); d.line((44-12,cy+8,44+12,cy-8),fill=MUTED,width=2)
    d.polygon([(170,cy-10),(170,cy+10),(188,cy)],fill=TEXT); d.rectangle((168,cy-10,172,cy+10),fill=TEXT)
    d.ellipse((W//2-44,cy-44,W//2+44,cy+44),fill=LIME); d.polygon([(W//2-9,cy-16),(W//2-9,cy+16),(W//2+17,cy)],fill=(24,33,14,255))
    d.polygon([(W-188,cy-10),(W-188,cy+10),(W-170,cy)],fill=TEXT); d.rectangle((W-172,cy-10,W-168,cy+10),fill=TEXT)
    d.rounded_rectangle((W-56,cy-8,W-32,cy+8),radius=5,outline=MUTED,width=2); d.polygon([(W-54,cy-14),(W-44,cy-8),(W-54,cy-2)],fill=MUTED); d.polygon([(W-34,cy+14),(W-44,cy+8),(W-34,cy+2)],fill=MUTED)
    nav(im,0); return im

def radio():
    im=Image.new('RGBA',(W,H),BG); d=ImageDraw.Draw(im); status(d); header(d,'电台',False)
    rr(d,(30,188,W-30,236),12,fill=SURF,outline=LINE); text(d,(50,201),'搜索电台、节目或主播',10,MUTED)
    # segmented
    rr(d,(30,260,W-30,300),20,fill=SURF2); rr(d,(32,262,(W-32)//2,298),18,fill=(51,69,29,255))
    text(d,((W//2)//2+15,270),'搜索电台',10,LIME,True,anchor='ms'); text(d,(W//2+W//4,270),'我的电台 4',10,MUTED,anchor='ms')
    text(d,(30,330),'热门中文电台',13,TEXT,True)
    stations=[('城市民谣','正在直播 · 1.2 万人','FM'),('新闻早班车','今天 07:00','NEWS'),('爵士现场','正在直播 · 3,416 人','JAZZ'),('深夜电台','昨晚 · 情感','AM')]
    for i,(name,sub,tag) in enumerate(stations):
        y=365+i*110
        rr(d,(24,y,W-24,y+96),12,fill=SURF,outline=LINE)
        d.ellipse((40,y+18,88,y+66),fill=(36,42,49,255)); text(d,(64,y+36),tag,8,LIME,True,anchor='mm')
        text(d,(104,y+18),name,13,TEXT,True); text(d,(104,y+44),sub,9,MUTED)
        d.ellipse((W-72,y+34,W-40,y+66),outline=LIME,width=2); d.polygon([(W-60,y+42),(W-60,y+58),(W-48,y+50)],fill=LIME)
    nav(im,2); return im

def my_radio():
    im=Image.new('RGBA',(W,H),BG); d=ImageDraw.Draw(im); status(d); header(d,'电台',False)
    rr(d,(30,188,W-30,236),12,fill=SURF,outline=LINE); text(d,(50,201),'搜索电台、节目或主播',10,MUTED)
    rr(d,(30,260,W-30,300),20,fill=SURF2); rr(d,((W//2)+2,262,W-32,298),18,fill=(33,42,24,255))
    text(d,(W//2+W//4-40,270),'我的电台 4',10,LIME,True,anchor='ms')
    text(d,(30,328),'已保存 4 个 · 长按排序',9,MUTED); text(d,(W-104,328),'调整顺序',9,LIME,True)
    stations=[('城市民谣','http://radio.example/fm'),('新闻早班车','http://radio.example/news'),('爵士现场','http://radio.example/jazz'),('深夜电台','http://radio.example/night')]
    for i,(name,url) in enumerate(stations):
        y=360+i*90
        if i==0: rr(d,(20,y-4,W-20,y+78),12,fill=(32,41,27,255))
        text(d,(40,y+6),f'{i+1:02d}',13,LIME if i==0 else MUTED,True)
        text(d,(76,y+2),name,12,TEXT,True); text(d,(76,y+26),url,8,MUTED)
        d.ellipse((W-92,y+20,W-68,y+44),outline=LIME if i==0 else (90,96,110,255),width=2); d.polygon([(W-84,y+26),(W-84,y+38),(W-74,y+32)],fill=LIME if i==0 else (90,96,110,255))
        for row in (-1,0,1):
            for col in (-1,1): d.ellipse((W-40+col*3-1,y+32+row*4-1,W-40+col*3+1,y+32+row*4+1),fill=MUTED)
    rr(d,(30,740,W-30,788),18,fill=SURF,outline=LINE); text(d,(W//2,756),'＋ 手动添加直播地址',10,TEXT,True,anchor='ms')
    nav(im,2); return im

def import_sheet():
    base=library_albums(); dim=Image.new('RGBA',(W,H),(0,0,0,150)); base.alpha_composite(dim); d=ImageDraw.Draw(base)
    top=680; d.rounded_rectangle((0,top,W,H),radius=28,fill=(21,24,32,255))
    rr(d,(W//2-22,top+14,W//2+22,top+20),3,fill=(80,86,100,255))
    text(d,(30,top+45),'导入音乐',20,TEXT,True)
    # music icon
    d.line((62,top+100,62,top+78),fill=LIME,width=2); d.line((62,top+78,76,top+82),fill=LIME,width=2); d.ellipse((52,top+96,66,top+108),fill=LIME); d.ellipse((66,top+92,80,top+104),fill=LIME)
    text(d,(100,top+82),'选择音频文件',12,TEXT,True); text(d,(100,top+104),'MP3 / WAV / FLAC，支持多选',8,MUTED)
    # folder
    d.rounded_rectangle((48,top+164,80,top+186),radius=3,outline=LIME,width=2); d.rectangle((48,top+158,66,top+166),fill=LIME)
    text(d,(100,top+150),'选择专辑文件夹',12,TEXT,True); text(d,(100,top+172),'普通音频或 CUE，读取同目录封面',8,MUTED)
    text(d,(30,top+230),'看不到文件时，请在系统选择器侧栏进入“内部存储”。Android/data、Android/obb 和其他应用私有目录无法读取。',8,MUTED)
    text(d,(W//2,H-24),'取消',9,MUTED,anchor='ms')
    return base

def subtitle():
    im=Image.new('RGBA',(W,H),(9,11,16,255)); d=ImageDraw.Draw(im); status(d)
    text(d,(30,64),'实时字幕',22,TEXT,True); text(d,(W-34,68),'收起',9,LIME,anchor='ra')
    text(d,(W//2,108),'识别已暂停',10,LIME,anchor='ms')
    cx,cy=W//2,360; d.ellipse((cx-150,cy-150,cx+150,cy+150),outline=(40,60,54,255),width=2); d.ellipse((cx-115,cy-115,cx+115,cy+115),outline=(52,80,70,255),width=2)
    d.ellipse((cx-55,cy-55,cx+55,cy+55),fill=(33,42,24,255))
    for i,bh in enumerate((18,34,50,34,22,40,28)):
        x=cx-36+i*12; d.rounded_rectangle((x,cy-bh//2,x+5,cy+bh//2),radius=2,fill=LIME if i in (2,3) else (90,120,95,255))
    text(d,(W//2,620),'播放电台后开始识别',16,TEXT,True,anchor='ms'); text(d,(W//2,650),'字幕会在这里逐句显示',10,MUTED,anchor='ms')
    rr(d,(30,820,W-30,890),14,fill=SURF,outline=LINE); d.ellipse((46,846,58,858),fill=(90,96,110,255)); text(d,(70,842),'本机识别 · 不使用麦克风',9,TEXT,True); text(d,(70,860),'打开上方开关后启用',8,MUTED)
    return im

def settings():
    im=Image.new('RGBA',(W,H),BG); d=ImageDraw.Draw(im); status(d)
    d.line((30,76,42,86),fill=TEXT,width=2); d.line((42,86,30,96),fill=TEXT,width=2)
    text(d,(62,60),'设置',24,TEXT,True); text(d,(30,106),'本机数据、关于与异常诊断',10,MUTED)
    y=130
    def card(title,desc,actions=[]):
        nonlocal y
        h=70+len(actions)*24
        rr(d,(24,y,W-24,y+h),12,fill=SURF,outline=LINE)
        text(d,(40,y+14),title,12,TEXT,True); text(d,(40,y+34),desc,8,MUTED)
        for i,(a,c) in enumerate(actions): text(d,(W-48,y+16+i*24),a,8,c,anchor='ra')
        y+=h+10
    card('本机数据与网络','音乐库、电台收藏和 LRC 仅保存在本机',[('清空音乐库记录',(255,180,171,255)),('APE 缓存：231 MB  清理',LIME)])
    card('交互反馈','触感、完成提示音、后台完成通知',[('触感反馈  开',LIME),('完成提示音  关',MUTED),('后台通知  开',LIME)])
    card('配置备份','Documents/MingJian/library-backup.json',[('自动备份已开启',LIME),('立即备份 / 恢复备份',MUTED)])
    card('实时字幕 · sherpa-onnx','内置模型 · 仅前台识别',[('已关闭',MUTED)])
    card('关于鸣涧','Jetpack Compose + Media3 · 1.87-native',[])
    card('播放中断诊断','最近 20 条播放状态记录',[('12-02 13:39 · 播放错误',MUTED)])
    return im


def land_nav(im,active):
    d=ImageDraw.Draw(im)
    d.rounded_rectangle((12,12,72,H-12),radius=20,fill=SURF,outline=LINE)
    text(d,(42,30),'M',18,LIME,True,anchor='ms')
    labels=['播放','音乐库','电台','设置']
    for i,label in enumerate(labels):
        y=92+i*92
        if i==active: d.rounded_rectangle((20,y-12,64,y+36),radius=14,fill=(33,42,24,255))
        color=LIME if i==active else (130,136,150,255)
        if label=='播放': d.polygon([(34,y),(34,y+22),(52,y+11)],fill=color)
        elif label=='音乐库': d.ellipse((32,y,54,y+22),outline=color,width=2); d.ellipse((39,y+7,48,y+16),fill=color)
        elif label=='电台': d.rounded_rectangle((31,y+2,55,y+20),radius=3,outline=color,width=2); d.line((38,y+2,45,y-5),fill=color,width=2); d.ellipse((38,y+7,48,y+17),fill=color)
        else: d.ellipse((32,y,54,y+22),outline=color,width=2); d.ellipse((39,y+7,47,y+15),outline=color,width=2)
        text(d,(42,y+44),label,8,color,bold=(i==active),anchor='ms')

def land_player():
    global W,H
    W,H=1216,560
    im=Image.new('RGBA',(W,H),BG); d=ImageDraw.Draw(im); status(d); land_nav(im,0)
    text(d,(106,30),'鸣涧潮生',24,TEXT,True)
    cs=300; cx=360-cs//2+30; cy=110
    c=cover(cs,PAL[0],1).convert('RGBA'); mask=Image.new('L',(cs,cs),0); ImageDraw.Draw(mask).ellipse((0,0,cs,cs),fill=255); c.putalpha(mask); im.alpha_composite(c,(cx,cy))
    d.ellipse((cx+cs//2-9,cy+cs//2-9,cx+cs//2+9,cy+cs//2+9),fill=BG); d.ellipse((cx+cs//2-3,cy+cs//2-3,cx+cs//2+3,cy+cs//2+3),fill=LIME)
    x=700
    text(d,(x,120),'他一定很愛妳',24,TEXT,True); text(d,(x,158),'阿杜 · 阿杜.2002 - 天黑【海蝶】',11,MUTED)
    yy=230; d.rounded_rectangle((x,yy,W-50,yy+3),radius=2,fill=(70,75,88,255)); d.rounded_rectangle((x,yy,x+180,yy+3),radius=2,fill=LIME); d.ellipse((x+174,yy-5,x+186,yy+9),fill=LIME)
    text(d,(x,yy+12),'01:08',9,MUTED); text(d,(W-50,yy+12),'03:33',9,MUTED,anchor='ra')
    cy=390
    # shuffle
    d.line((x-4,cy-8,x+20,cy+8),fill=MUTED,width=2); d.line((x-4,cy+8,x+20,cy-8),fill=MUTED,width=2)
    d.polygon([(x+130,cy-10),(x+130,cy+10),(x+148,cy)],fill=TEXT); d.rectangle((x+128,cy-10,x+132,cy+10),fill=TEXT)
    d.ellipse((x+250,cy-44,x+338,cy+44),fill=LIME); d.polygon([(x+285,cy-16),(x+285,cy+16),(x+311,cy)],fill=(24,33,14,255))
    d.polygon([(W-166,cy-10),(W-166,cy+10),(W-148,cy)],fill=TEXT); d.rectangle((W-150,cy-10,W-146,cy+10),fill=TEXT)
    d.rounded_rectangle((W-80,cy-8,W-56,cy+8),radius=5,outline=MUTED,width=2)
    return im

def land_library():
    global W,H
    W,H=1216,560
    im=Image.new('RGBA',(W,H),BG); d=ImageDraw.Draw(im); status(d); land_nav(im,1)
    text(d,(106,52),'音乐库',26,TEXT,True)
    d.line((W-50,58,W-26,58),fill=TEXT,width=3); d.line((W-38,46,W-38,70),fill=TEXT,width=3)
    for i,(label,x) in enumerate([('播放列表 4',106),('歌手 6',360),('专辑库 12',600)]):
        on=i==2; text(d,(x,110),label,14,LIME if on else MUTED,bold=on)
        if on: d.rounded_rectangle((x,130,x+92,134),radius=2,fill=LIME)
    text(d,(106,158),'长按专辑排序 · 星标始终在前',10,MUTED)
    albums=[('我去2000年','朴树'),('陈升精选','陈升'),('成龙精选','成龙'),('春龙交响夜','罗大佑'),('天黑','阿杜'),('王菲精选','王菲')]
    for i,(t,a) in enumerate(albums):
        y=180+i*58; x=106
        c=cover(44,PAL[i%len(PAL)],i); im.alpha_composite(c,(x,y))
        text(d,(162,y+2),t,13,TEXT,True); text(d,(162,y+22),f'{a} · 11 首',10,MUTED)
        text(d,(W-44,y+12),'⋮',16,MUTED,anchor='ra')
    return im

def land_radio():
    global W,H
    W,H=1216,560
    im=Image.new('RGBA',(W,H),BG); d=ImageDraw.Draw(im); status(d); land_nav(im,2)
    text(d,(106,52),'电台',26,TEXT,True)
    rr(d,(106,110,560,154),12,fill=SURF,outline=LINE); text(d,(126,122),'搜索电台、节目或主播',9,MUTED)
    rr(d,(106,176,560,214),20,fill=SURF2); rr(d,(108,178,334,212),18,fill=(51,69,29,255))
    text(d,(220,186),'搜索电台',9,LIME,True,anchor='ms'); text(d,(447,186),'我的电台 4',9,MUTED,anchor='ms')
    text(d,(106,240),'热门中文电台',12,TEXT,True)
    stations=[('城市民谣','正在直播 · 1.2 万人'),('新闻早班车','今天 07:00'),('爵士现场','正在直播 · 3,416 人'),('深夜电台','昨晚 · 情感')]
    for i,(name,sub) in enumerate(stations):
        y=270+i*60
        rr(d,(106,y,760,y+52),10,fill=SURF,outline=LINE)
        d.ellipse((118,y+10,154,y+42),fill=(36,42,49,255))
        text(d,(166,y+8),name,11,TEXT,True); text(d,(166,y+27),sub,8,MUTED)
        d.ellipse((724,y+14,752,y+40),outline=LIME,width=2); d.polygon([(733,y+20),(733,y+34),(744,y+27)],fill=LIME)
    # right detail panel
    rr(d,(800,110,W-24,540),18,fill=SURF,outline=LINE)
    text(d,(824,140),'我的电台',12,TEXT,True)
    for i,(name,sub) in enumerate(stations):
        y=180+i*64
        text(d,(824,y),f'{i+1:02d}',11,LIME if i==0 else MUTED,True); text(d,(856,y),name,11,TEXT,True); text(d,(856,y+20),sub,8,MUTED)
    return im

for name,fn in [('01-player',player),('02-library-albums',library_albums),('03-library-playlist',library_playlist),('04-library-artists',artists),('05-album-detail',album_detail),('06-radio-search',radio),('07-radio-mine',my_radio),('08-import',import_sheet),('09-subtitle',subtitle),('10-settings',settings)]:
    im=fn().convert('RGB'); im.save(OUT/f'{name}.png',quality=94); print(OUT/f'{name}.png')
for name,fn in [('11-landscape-player',land_player),('12-landscape-library',land_library),('13-landscape-radio',land_radio)]:
    im=fn().convert('RGB'); im.save(OUT/f'{name}.png',quality=94); print(OUT/f'{name}.png')
