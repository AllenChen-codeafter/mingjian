from pathlib import Path
from functools import lru_cache
from io import BytesIO
import math
import random

from PIL import Image, ImageDraw, ImageFont, ImageFilter
import cairosvg

ROOT = Path(__file__).resolve().parent
FONT_DIR = ROOT / "fonts"
OUT = ROOT
REGULAR = Path("/usr/share/fonts/opentype/noto/NotoSansCJK-Regular.ttc")
BOLD = Path("/usr/share/fonts/opentype/noto/NotoSansCJK-Bold.ttc")

BG = "#0B0D10"
SURFACE = "#14171B"
SURFACE_2 = "#1B1F24"
TEXT = "#F2F4EF"
MUTED = "#A2A9A3"
DIM = "#707872"
LINE = "#272C30"
ACCENT = "#C7F36B"
PURPLE = "#9B86FF"
BOARD = "#F1EFE9"
INK = "#171A18"

@lru_cache(maxsize=None)
def font(size, bold=False):
    return ImageFont.truetype(str(BOLD if bold else REGULAR), size=size, index=2)

class Screen:
    def __init__(self, w=360, h=780, scale=2, color=BG):
        self.w, self.h, self.s = w, h, scale
        self.image = Image.new("RGB", (w * scale, h * scale), color)
        self.draw = ImageDraw.Draw(self.image)

    def p(self, value):
        return int(round(value * self.s))

    def box(self, xy):
        return tuple(self.p(v) for v in xy)

    def rect(self, xy, fill=None, radius=0, outline=None, width=1):
        box = self.box(xy)
        if radius:
            self.draw.rounded_rectangle(box, radius=self.p(radius), fill=fill,
                                        outline=outline, width=self.p(width) if outline else 1)
        else:
            self.draw.rectangle(box, fill=fill, outline=outline,
                                width=self.p(width) if outline else 1)

    def line(self, xy, fill=LINE, width=1):
        self.draw.line(self.box(xy), fill=fill, width=max(1, self.p(width)))

    def circle(self, cx, cy, r, fill=None, outline=None, width=1):
        self.draw.ellipse(self.box((cx-r, cy-r, cx+r, cy+r)), fill=fill,
                          outline=outline, width=self.p(width) if outline else 1)

    def text(self, x, y, value, size=14, color=TEXT, bold=False, anchor="lt", max_width=None):
        f = font(self.p(size), bold)
        if max_width is not None:
            value = fit(value, f, self.p(max_width))
        self.draw.text((self.p(x), self.p(y)), value, font=f, fill=color, anchor=anchor)
        return value

    def paste(self, image, xy):
        self.image.paste(image, self.box(xy), image if image.mode == "RGBA" else None)

    def save(self, name):
        self.image.save(OUT / name, quality=96)


def fit(value, f, max_pixels):
    if f.getlength(value) <= max_pixels:
        return value
    while value and f.getlength(value + "…") > max_pixels:
        value = value[:-1]
    return value + "…"


def gradient(size, top, bottom):
    w, h = size
    a = Image.new("RGB", size)
    d = ImageDraw.Draw(a)
    t = tuple(int(top[i:i+2], 16) for i in (1, 3, 5))
    b = tuple(int(bottom[i:i+2], 16) for i in (1, 3, 5))
    for y in range(h):
        q = y / max(1, h-1)
        c = tuple(int(t[i]*(1-q)+b[i]*q) for i in range(3))
        d.line((0, y, w, y), fill=c)
    return a


def rounded(image, radius):
    mask = Image.new("L", image.size, 0)
    ImageDraw.Draw(mask).rounded_rectangle((0, 0, image.width-1, image.height-1), radius=radius, fill=255)
    out = image.convert("RGBA")
    out.putalpha(mask)
    return out


def station_art(px=600):
    im = gradient((px, px), "#2A214A", "#101E2D").convert("RGBA")
    d = ImageDraw.Draw(im)
    d.ellipse((int(px*.52), -int(px*.12), int(px*1.08), int(px*.44)), fill="#C7F36B")
    d.ellipse((int(px*.57), -int(px*.10), int(px*1.06), int(px*.39)), fill="#293046")
    for i in range(7):
        y = int(px*(.55+i*.035))
        d.arc((int(px*.08), y-int(px*.12), int(px*.92), y+int(px*.20)), 200, 340,
              fill=(199, 243, 107, 80+i*15), width=max(2, px//180))
    f1 = font(int(px*.065), True)
    f2 = font(int(px*.026), False)
    d.text((int(px*.09), int(px*.10)), "NIGHT", font=f1, fill=TEXT)
    d.text((int(px*.09), int(px*.18)), "STORIES / 07", font=f2, fill="#D5D9D2")
    d.text((int(px*.09), int(px*.86)), "FUN RADIO FOR KIDS", font=f2, fill="#D5D9D2")
    return im


def album_art(kind, px=240):
    palettes = [("#672D35", "#1B1017"), ("#CEA45D", "#4B2E28"),
                ("#173D38", "#111827"), ("#373449", "#14151B"), ("#323033", "#111214")]
    im = gradient((px, px), *palettes[kind % len(palettes)]).convert("RGBA")
    d = ImageDraw.Draw(im)
    if kind == 0:
        d.ellipse((px*.44, px*.10, px*.88, px*.54), fill="#D4B49B")
        d.polygon([(px*.42, px*.95), (px*.50, px*.42), (px*.78, px*.42), (px*.96, px*.95)], fill="#17151A")
        d.text((px*.09, px*.08), "極品", font=font(int(px*.14), True), fill="#F2E6D1")
        d.text((px*.09, px*.23), "天碟", font=font(int(px*.14), True), fill="#F2E6D1")
    elif kind == 1:
        d.ellipse((px*.60, px*.12, px*.82, px*.34), fill="#F6DA8C")
        for i in range(4):
            y = px*(.45+i*.10)
            d.polygon([(0, px), (0, y), (px*.35, y-px*.16), (px*.72, y+px*.03), (px, y-px*.10), (px, px)],
                      fill=["#73533C", "#554234", "#372F2B", "#211F21"][i])
        d.text((px*.08, px*.08), "小年游", font=font(int(px*.12), True), fill="#FFF1D4")
    elif kind == 2:
        random.seed(4)
        for x in range(0, px, max(4, px//24)):
            h = random.uniform(.12, .72)*px
            color = ["#E5634F", "#E6BD55", "#66C49A", "#7D85D8"][int(x/max(1,px)*4) % 4]
            d.rounded_rectangle((x, (px-h)/2, x+px*.025, (px+h)/2), radius=px*.01, fill=color)
        d.text((px*.07, px*.08), "春龍", font=font(int(px*.13), True), fill=TEXT)
        d.text((px*.07, px*.80), "交響夜 2025", font=font(int(px*.055), False), fill=TEXT)
    else:
        d.ellipse((px*.22, px*.18, px*.78, px*.74), outline="#A9A2D2", width=max(2, px//50))
        d.ellipse((px*.34, px*.30, px*.66, px*.62), outline="#746C9A", width=max(2, px//60))
        d.text((px*.08, px*.08), ["191", "BEDTIME", "RADIO"][kind % 3], font=font(int(px*.09), True), fill=TEXT)
    return im


@lru_cache(maxsize=1)
def brand_image():
    svg = Path('/root/workspace/node-ts-starter/docs/branding/mingjian-mark.svg').read_bytes()
    data = cairosvg.svg2png(bytestring=svg, output_width=674, output_height=380)
    return Image.open(BytesIO(data)).convert("RGBA")


def brand(s, x=20, y=29, w=34, title=None):
    im = brand_image()
    h = w * im.height / im.width
    im = im.resize((s.p(w), s.p(h)), Image.Resampling.LANCZOS)
    s.paste(im, (x, y))
    if title:
        s.text(x+w+10, y-5, title, 20, TEXT, True)


def status(s):
    s.text(20, 12, "9:41", 10, TEXT, True)
    for i in range(4):
        s.rect((292+i*4, 18-i*2, 294+i*4, 22), TEXT, 1)
    s.circle(319, 19, 4, outline=TEXT, width=1)
    s.rect((329, 15, 344, 22), outline=TEXT, width=1)
    s.rect((331, 17, 340, 20), TEXT, 1)


def icon(s, name, x, y, size=20, color=TEXT, width=2):
    u = size / 24
    def ln(points, w=width):
        s.line(tuple(v for point in points for v in (x+point[0]*u, y+point[1]*u)), color, w*u)
    if name == "plus":
        ln([(12,5),(12,19)]); ln([(5,12),(19,12)])
    elif name == "more":
        for yy in (6,12,18): s.circle(x+12*u, y+yy*u, 1.25*u, color)
    elif name == "search":
        s.circle(x+10*u, y+10*u, 6*u, outline=color, width=max(1,int(width*u)))
        ln([(14.5,14.5),(20,20)])
    elif name == "play":
        s.draw.polygon([ (s.p(x+8*u),s.p(y+5*u)), (s.p(x+8*u),s.p(y+19*u)), (s.p(x+19*u),s.p(y+12*u)) ], fill=color)
    elif name == "pause":
        s.rect((x+7*u,y+5*u,x+10*u,y+19*u),color,1*u)
        s.rect((x+14*u,y+5*u,x+17*u,y+19*u),color,1*u)
    elif name == "prev":
        s.draw.polygon([(s.p(x+17*u),s.p(y+5*u)),(s.p(x+17*u),s.p(y+19*u)),(s.p(x+7*u),s.p(y+12*u))],fill=color)
        s.rect((x+5*u,y+5*u,x+7*u,y+19*u),color)
    elif name == "next":
        s.draw.polygon([(s.p(x+7*u),s.p(y+5*u)),(s.p(x+7*u),s.p(y+19*u)),(s.p(x+17*u),s.p(y+12*u))],fill=color)
        s.rect((x+17*u,y+5*u,x+19*u,y+19*u),color)
    elif name == "back":
        ln([(15,5),(8,12),(15,19)])
    elif name == "chevron":
        ln([(9,6),(15,12),(9,18)])
    elif name == "down":
        ln([(6,9),(12,15),(18,9)])
    elif name == "eq":
        for i,h in enumerate((7,15,10)):
            s.rect((x+(6+i*5)*u,y+(19-h)*u,x+(8+i*5)*u,y+19*u),color,1*u)
    elif name == "handle":
        for yy in (8,12,16):
            s.circle(x+10*u,y+yy*u,1*u,color); s.circle(x+14*u,y+yy*u,1*u,color)
    elif name == "home":
        ln([(4,11),(12,4),(20,11)]); ln([(6,10),(6,20),(18,20),(18,10)])
    elif name == "library":
        for xx in (5,10,15): s.rect((x+xx*u,y+5*u,x+(xx+2)*u,y+19*u),color)
    elif name == "radio":
        s.circle(x+12*u,y+13*u,6*u,outline=color,width=max(1,int(width*u)))
        s.circle(x+12*u,y+13*u,2*u,fill=color)
        ln([(12,2),(12,6)])
    elif name == "settings":
        s.circle(x+12*u,y+12*u,7*u,outline=color,width=max(1,int(width*u)))
        s.circle(x+12*u,y+12*u,2*u,fill=color)


def switch(s, x, y, on=True):
    s.rect((x,y,x+44,y+26), ACCENT if on else SURFACE_2, 13)
    s.circle(x+(33 if on else 13), y+13, 10, BG if on else MUTED)


def bottom_nav(s, active=0):
    s.rect((0,716,360,780), "#0E1114")
    s.line((0,716,360,716), LINE, .7)
    items = [("播放","home"),("音乐库","library"),("电台","radio")]
    for i,(label,ic) in enumerate(items):
        x = 90 + i*90
        c = ACCENT if i==active else DIM
        icon(s,ic,x-10,728,20,c,1.7)
        s.text(x,754,label,11,c,i==active,"mt")
        if i==active: s.circle(x,720,2,ACCENT)


def mini_player(s, y=638, floating=False):
    if floating:
        x,w,h = 112,232,56
    else:
        x,w,h = 16,328,58
    s.rect((x,y,x+w,y+h), "#191D20", 18, "#30362F", .7)
    icon(s,"handle",x+5,y+17,20,DIM,1)
    art = station_art(s.p(40))
    art = rounded(art,s.p(10))
    s.paste(art,(x+24,y+9))
    s.text(x+74,y+10,"Bedtime Stories",13,TEXT,True,max_width=w-140)
    s.text(x+74,y+32,"正在播放 · LIVE",12,ACCENT,max_width=w-140)
    s.circle(x+w-28,y+h/2,18,ACCENT)
    icon(s,"pause",x+w-38,y+h/2-10,20,BG)


def playback_screen():
    s=Screen(); status(s); brand(s,20,31,32,"鸣涧"); icon(s,"settings",314,31,22,MUTED)
    art=station_art(s.p(288)); art=rounded(art,s.p(26)); s.paste(art,(36,82))
    s.circle(27,398,3,ACCENT); s.text(38,391,"LIVE · FUN RADIO FOR KIDS",11,ACCENT,True)
    s.text(24,418,"Bedtime Stories",26,TEXT,True,max_width=312)
    s.text(24,455,"陪伴入睡的轻声故事",13,MUTED)
    icon(s,"prev",94,514,26,MUTED); icon(s,"next",240,514,26,MUTED)
    s.circle(180,528,34,ACCENT); icon(s,"pause",167,515,26,BG)
    s.line((24,606,336,606),LINE,.8)
    s.text(24,625,"实时字幕",14,TEXT,True); switch(s,288,619,False)
    bottom_nav(s,0)
    s.save("01-playback.png")
    return s.image


def album_row(s,y,title,meta,kind,active=False,expanded=False):
    if active or expanded:
        s.rect((8,y-7,352,y+69),"#141A16" if active else SURFACE,14)
    art=rounded(album_art(kind,s.p(54)),s.p(11)); s.paste(art,(20,y))
    s.text(88,y+3,title,16,TEXT,True,max_width=218)
    s.text(88,y+32,meta,12,MUTED,max_width=218)
    if active: icon(s,"eq",302,y+18,20,ACCENT)
    elif expanded: icon(s,"down",312,y+16,20,MUTED)
    else: icon(s,"more",312,y+16,20,DIM)


def library_screen():
    s=Screen(); status(s); brand(s,20,31,32); s.text(64,25,"音乐库",26,TEXT,True); icon(s,"plus",314,30,24,TEXT)
    s.text(20,91,"单曲 1",14,DIM); s.text(104,91,"专辑 5",14,TEXT,True)
    s.rect((104,121,158,124),ACCENT,1)
    s.text(20,145,"按专辑浏览",11,MUTED)
    album_row(s,174,"191","未知艺术家 · 9 首",3)
    s.line((88,241,336,241),LINE,.6)
    album_row(s,253,"小年游","炫音论坛 · 10 首",1)
    s.line((88,320,336,320),LINE,.6)
    album_row(s,332,"春龙交响夜2025之〈诞生〉","炫音论坛 · 12 首",2,expanded=True)
    s.text(46,405,"01  沧海一声笑",12,TEXT)
    s.text(46,437,"02  追梦人",12,TEXT)
    s.line((88,466,336,466),LINE,.6)
    album_row(s,480,"极品天碟 王菲 (1)","王菲 · 17 首",0)
    s.line((88,547,336,547),LINE,.6)
    album_row(s,559,"极品天碟 王菲 (2)","王菲 · 18 首",4)
    mini_player(s,640)
    bottom_nav(s,1)
    s.save("02-library.png")
    return s.image


def station_row(s,y,name,host,idx,active=False,saved=True):
    if active: s.rect((8,y-6,352,y+62),"#141A16",14)
    art=rounded(station_art(s.p(46)) if idx==0 else album_art(idx+1,s.p(46)),s.p(12)); s.paste(art,(20,y))
    s.text(78,y+2,name,16,TEXT,True,max_width=220)
    s.text(78,y+32,host,12,MUTED,max_width=220)
    if active: icon(s,"eq",308,y+14,20,ACCENT)
    elif saved: s.circle(324,y+23,3,DIM)
    else: icon(s,"plus",313,y+12,20,MUTED)


def radio_screen():
    s=Screen(); status(s); brand(s,20,31,32); s.text(64,25,"网络电台",26,TEXT,True); icon(s,"plus",314,30,24,TEXT)
    s.rect((20,80,340,128),SURFACE,14); icon(s,"search",34,93,20,MUTED); s.text(66,94,"搜索电台或直播地址",12,DIM)
    s.text(20,153,"收藏 12",14,TEXT,True); s.text(104,153,"发现",14,DIM)
    s.rect((20,183,76,186),ACCENT,1)
    station_row(s,211,"Fun Radio for Kids","正在播放 · Bedtime Stories",0,True)
    s.line((78,274,336,274),LINE,.6)
    station_row(s,287,"经典音乐广播","classical.example.org",1)
    s.line((78,350,336,350),LINE,.6)
    station_row(s,363,"夜读电台","night.example.org",2)
    s.line((78,426,336,426),LINE,.6)
    station_row(s,439,"轻音乐频道","calm.example.org",3)
    s.line((78,502,336,502),LINE,.6)
    station_row(s,515,"城市之声","city.example.org",4)
    s.line((78,578,336,578),LINE,.6)
    station_row(s,591,"清晨新闻","morning.example.org",5)
    mini_player(s,640)
    bottom_nav(s,2)
    s.save("03-radio.png")
    return s.image


def captions_screen():
    s=Screen(); status(s)
    icon(s,"back",20,31,24,TEXT); s.text(58,27,"实时字幕",20,TEXT,True); switch(s,292,29,True)
    s.text(24,83,"Fun Radio for Kids · Bedtime Stories",12,MUTED,max_width=312)
    s.line((24,116,336,116),LINE,.8)
    s.text(24,153,"Once upon a time, in a quiet little town,",18,"#7E877F")
    s.text(24,184,"there was a child who loved the rain.",18,"#7E877F")
    s.text(24,241,"The evening was calm, and the lights",18,"#7E877F")
    s.text(24,272,"were slowly going out.",18,"#7E877F")
    s.rect((24,340,27,438),ACCENT,1)
    s.text(42,333,"Every drop on the",26,TEXT,True)
    s.text(42,375,"window seemed to",26,TEXT,True)
    s.text(42,417,"whisper a story.",26,TEXT,True)
    s.text(24,485,"Then, softly, the wind began to sing…",18,MUTED)
    s.rect((126,568,234,600),SURFACE,16,LINE,.8)
    s.text(180,576,"回到最新",11,TEXT,anchor="mt")
    s.line((24,632,336,632),LINE,.8)
    s.circle(52,674,24,ACCENT); icon(s,"pause",40,662,24,BG)
    s.text(90,654,"正在聆听电台声音",13,TEXT,True)
    s.text(90,679,"识别内容可能不准确",10,DIM)
    s.text(304,666,"收起",12,MUTED)
    s.save("04-captions.png")
    return s.image


def landscape_screen():
    s=Screen(800,360,2); s.rect((0,0,64,360),"#0E1114")
    for i,(ic,y) in enumerate((("home",46),("library",126),("radio",206),("settings",286))):
        icon(s,ic,20,y,24,ACCENT if i==0 else DIM)
        if i==0: s.rect((0,y+2,3,y+22),ACCENT,1)
    art=rounded(station_art(s.p(238)),s.p(24)); s.paste(art,(94,61))
    s.circle(378,66,3,ACCENT); s.text(389,59,"LIVE · NIGHT STORIES",10,ACCENT,True)
    s.text(374,91,"Bedtime Stories",28,TEXT,True)
    s.text(374,133,"Fun Radio for Kids",13,MUTED)
    icon(s,"prev",436,201,26,MUTED); s.circle(550,214,34,ACCENT); icon(s,"pause",537,201,26,BG); icon(s,"next",642,201,26,MUTED)
    s.line((374,278,754,278),LINE,.8)
    s.text(374,297,"实时字幕",14,TEXT,True); switch(s,704,292,False)
    s.save("05-landscape.png")
    return s.image


def add_shadow(board, box, radius=28):
    layer=Image.new("RGBA",board.size,(0,0,0,0)); d=ImageDraw.Draw(layer)
    d.rounded_rectangle(box,radius=radius,fill=(0,0,0,65))
    layer=layer.filter(ImageFilter.GaussianBlur(18)); board.alpha_composite(layer)


def paste_round(board, image, xy, size, radius=24, shadow=True):
    im=image.resize(size,Image.Resampling.LANCZOS).convert("RGBA")
    mask=Image.new("L",size,0); ImageDraw.Draw(mask).rounded_rectangle((0,0,size[0]-1,size[1]-1),radius=radius,fill=255)
    im.putalpha(mask)
    x,y=xy
    if shadow: add_shadow(board,(x,y,x+size[0],y+size[1]),radius)
    board.alpha_composite(im,(x,y))


def board_text(d,xy,value,size,color=INK,bold=False,anchor="lt"):
    d.text(xy,value,font=font(size,bold),fill=color,anchor=anchor)


def make_board(screens):
    board=Image.new("RGBA",(2240,1740),BOARD); d=ImageDraw.Draw(board)
    board_text(d,(80,58),"鸣涧 · 静谧之声",52,INK,True)
    board_text(d,(82,132),"QUIET LISTENING  /  UI ART DIRECTION 01",18,"#656A63",True)
    board_text(d,(2160,82),"静态概念稿  ·  非开发验收图",18,"#656A63",anchor="rt")
    labels=[("01  播放","让作品成为主角"),("02  专辑库","减少容器与状态噪声"),("03  电台","一个列表滚动到底"),("04  实时字幕","阅读优先，控制常驻")]
    xs=[80,620,1160,1700]
    for i,im in enumerate(screens):
        x=xs[i]
        board_text(d,(x,205),labels[i][0],24,INK,True)
        board_text(d,(x+460,209),labels[i][1],16,"#6B706A",anchor="rt")
        paste_round(board,im,(x,255),(460,997),28)
    notes=[
        ["方形封面保留作品比例","只有一个主播放按钮","电台不再显示伪进度"],
        ["去卡片化，以分隔线分组","选中与播放状态分离","默认停靠，拖动后浮起"],
        ["标题与元信息层级稳定","列表占满剩余高度","辅助信息不低于 12sp"],
        ["18 / 26sp 阅读层级","回最新与播放控制常驻","当前句不再突然降级"],
    ]
    for i,lines in enumerate(notes):
        x=xs[i]
        d.line((x,1300,x+460,1300),fill="#D4D1C9",width=2)
        for j,line in enumerate(lines):
            d.ellipse((x,1330+j*39,x+7,1337+j*39),fill="#7D9170")
            board_text(d,(x+20,1321+j*39),line,18,"#454A44")
    d.line((80,1480,2160,1480),fill="#D4D1C9",width=2)
    swatches=[(BG,"涧黑"),(SURFACE,"薄墨"),(TEXT,"雾白"),(MUTED,"石灰"),(ACCENT,"新芽")]
    for i,(c,name) in enumerate(swatches):
        x=80+i*190
        d.rounded_rectangle((x,1515,x+48,1563),radius=12,fill=c,outline="#C9C6BE")
        board_text(d,(x+60,1524),name,17,"#454A44")
    board_text(d,(1130,1514),"TYPE  26 / 24 / 16 / 14 / 12 / 11",18,INK,True)
    board_text(d,(1130,1550),"SPACE  8pt 网格 · 页面 20dp · 行高 76dp",18,"#555B54")
    board_text(d,(80,1650),"保留品牌 m 与荧光绿；去掉无意义的大圆盘、厚卡片、亮描边和重复播放键。",22,INK,True)
    board.convert("RGB").save(OUT/"MingJian-UI-Concept-01.png",quality=96)


def make_system_board(landscape):
    board=Image.new("RGBA",(2240,1500),BOARD); d=ImageDraw.Draw(board)
    board_text(d,(80,58),"适配与组件语言",48,INK,True)
    board_text(d,(82,124),"LANDSCAPE / MINI PLAYER / DESIGN TOKENS",18,"#656A63",True)
    board_text(d,(80,190),"05  横屏：左侧作品，右侧控制，导航转为侧栏",22,INK,True)
    paste_round(board,landscape,(80,240),(1520,684),28)
    board_text(d,(1680,238),"色彩角色",24,INK,True)
    for i,(c,name,desc) in enumerate([
        (BG,"涧黑","页面背景"),(SURFACE,"薄墨","仅用于输入与浮层"),(ACCENT,"新芽","当前态 / 主操作"),(PURPLE,"涧紫","品牌与作品点缀")]):
        y=292+i*92
        d.rounded_rectangle((1680,y,1732,y+52),radius=12,fill=c,outline="#C9C6BE")
        board_text(d,(1750,y-2),name,19,INK,True)
        board_text(d,(1750,y+29),desc,15,"#656A63")
    board_text(d,(1680,690),"排版与触控",24,INK,True)
    specs=["页面标题 26sp / 34sp","条目标题 16sp / 24sp","正文 14sp / 22sp","辅助信息不低于 12sp","触控目标 ≥ 48dp","封面方形 12dp 圆角"]
    for i,line in enumerate(specs): board_text(d,(1680,738+i*38),line,17,"#454A44")
    board_text(d,(80,1000),"迷你播放条：默认停靠，拖动后浮起",24,INK,True)
    # Docked state drawn as a separate logical screen for consistency.
    dock=Screen(720,112,2,"#E7E4DC")
    dock.rect((16,20,704,88),"#191D20",20)
    icon(dock,"handle",28,42,22,"#737B74")
    art=rounded(album_art(0,dock.p(44)),dock.p(11)); dock.paste(art,(62,32))
    dock.text(122,31,"可否抱紧我",15,TEXT,True); dock.text(122,57,"王菲 · 正在播放",11,ACCENT)
    dock.circle(656,54,22,ACCENT); icon(dock,"pause",644,42,24,BG)
    paste_round(board,dock.image,(80,1050),(1080,168),22,False)
    floating=Screen(480,120,2,"#E7E4DC")
    floating.rect((16,22,464,88),"#191D20",22)
    icon(floating,"handle",28,43,22,"#737B74")
    art=rounded(album_art(2,floating.p(42)),floating.p(12)); floating.paste(art,(60,34))
    floating.text(116,34,"可否抱紧我",14,TEXT,True); floating.text(116,59,"拖动把手 · 松手吸附",10,MUTED)
    floating.circle(420,55,21,ACCENT); icon(floating,"pause",409,44,22,BG)
    paste_round(board,floating.image,(1220,1050),(720,180),22,False)
    board_text(d,(80,1250),"停靠态：完整标题、明确播放键、64dp 底部安全间距。",18,"#454A44")
    board_text(d,(1220,1250),"浮动态：按住把手拖动；松手吸附边缘；可一键复位。",18,"#454A44")
    board_text(d,(80,1370),"动效只表达状态：150–220ms 淡入与位置变化；不让专辑封面持续旋转，不使用无意义弹跳。",20,INK,True)
    board.convert("RGB").save(OUT/"MingJian-UI-Concept-02.png",quality=96)


def main():
    for path in (REGULAR,BOLD):
        if not path.exists() or path.stat().st_size < 1000000:
            raise RuntimeError(f"Font missing or incomplete: {path}")
    screens=[playback_screen(),library_screen(),radio_screen(),captions_screen()]
    land=landscape_screen()
    make_board(screens)
    make_system_board(land)
    print("Rendered design concept boards and five screens to",OUT)

if __name__ == "__main__":
    main()
