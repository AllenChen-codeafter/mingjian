from reportlab.pdfgen import canvas
from reportlab.lib.pagesizes import A4
from reportlab.pdfbase import pdfmetrics
from reportlab.pdfbase.ttfonts import TTFont
from reportlab.lib.colors import HexColor
from reportlab.lib.utils import ImageReader
from pathlib import Path

ROOT = Path('/root/workspace/node-ts-starter')
ASSETS = ROOT / 'artifacts' / 'design'
OUT = ROOT / 'artifacts' / 'MingJian-UI-Visual-Plan-v2.pdf'
TOTAL_PAGES = 14
W, H = A4
BG = HexColor('#0B0D12')
SURF = HexColor('#151820')
SURF2 = HexColor('#1C202A')
LINE = HexColor('#343944')
TEXT = HexColor('#F5F6F8')
MUTED = HexColor('#AAB0BE')
LIME = HexColor('#C7F56F')
LIME_DIM = HexColor('#33451D')
PURPLE = HexColor('#B9A9FF')

FONT_PATH = '/system/fonts/DroidSansChinese.ttf'
pdfmetrics.registerFont(TTFont('CN', FONT_PATH))
FONT = 'CN'

def font(c, size, color=TEXT):
    c.setFont(FONT, size)
    c.setFillColor(color)

def text(c, x, y, s, size=10, color=TEXT, bold=False, align='left'):
    c.setFont(FONT, size)
    c.setFillColor(color)
    if align == 'right':
        c.drawRightString(x, y, s)
    elif align == 'center':
        c.drawCentredString(x, y, s)
    else:
        c.drawString(x, y, s)
    if bold:
        # faux bold: same color stroke around glyphs
        c.saveState()
        t = c.beginText()
        t.setTextOrigin(x, y)
        t.setFont(FONT, size)
        t.setTextRenderMode(2)
        c.setStrokeColor(color)
        c.setLineWidth(0.28)
        if align == 'right':
            c.drawRightString(x, y, s)
        elif align == 'center':
            c.drawCentredString(x, y, s)
        else:
            c.drawString(x, y, s)
        c.restoreState()

def wrap(text, size, max_width):
    lines, cur = [], ''
    for ch in text:
        if ch == '\n':
            lines.append(cur); cur = ''; continue
        if pdfmetrics.stringWidth(cur + ch, FONT, size) <= max_width:
            cur += ch
        else:
            lines.append(cur); cur = ch
    if cur:
        lines.append(cur)
    return lines

def paragraph(c, x, y, s, width, size=9.5, leading=14, color=MUTED, bold=False):
    for line in wrap(s, size, width):
        text(c, x, y, line, size, color, bold)
        y -= leading
    return y

def rule(c, x1, y1, x2, y2, color=LINE, width=0.7):
    c.setStrokeColor(color); c.setLineWidth(width); c.line(x1, y1, x2, y2)

def bullet(c, x, y, s, width, size=9.5, color=MUTED, leading=13.5):
    c.setFillColor(LIME)
    c.circle(x + 2.2, y + 3.0, 1.5, fill=1, stroke=0)
    return paragraph(c, x + 10, y, s, width - 10, size=size, leading=leading, color=color)

def section(c, x, y, title, width):
    text(c, x, y, title, 10.5, LIME, True)
    rule(c, x, y - 6, x + width, y - 6, LINE, 0.6)
    return y - 22

def footer(c, page):
    rule(c, 40, 30, W - 40, 30, HexColor('#252A35'), 0.6)
    text(c, 40, 19, '鸣涧 · UI / 视觉提升方案 v2', 7.5, MUTED)
    text(c, W - 40, 19, f'{page:02d} / {TOTAL_PAGES:02d}', 7.5, MUTED, align='right')

def page_bg(c):
    c.setFillColor(BG); c.rect(0, 0, W, H, fill=1, stroke=0)

def header(c, kicker, title, subtitle=''):
    text(c, 40, H - 48, kicker, 8.5, LIME, True)
    text(c, 40, H - 74, title, 24, TEXT, True)
    if subtitle:
        text(c, 40, H - 94, subtitle, 9.5, MUTED)

def rounded(c, x, y, w, h, r=10, fill=None, stroke=None, lw=0.8):
    if fill is not None:
        c.setFillColor(fill)
    if stroke is not None:
        c.setStrokeColor(stroke); c.setLineWidth(lw)
    c.roundRect(x, y, w, h, r, fill=1 if fill is not None else 0, stroke=1 if stroke is not None else 0)

def phone(c, path, x, y, width=250):
    img = ImageReader(str(path))
    iw, ih = img.getSize()
    height = width * ih / iw
    c.drawImage(img, x, y, width=width, height=height, mask='auto')
    c.setStrokeColor(HexColor('#303540')); c.setLineWidth(0.8)
    c.roundRect(x - 2, y - 2, width + 4, height + 4, 10, fill=0, stroke=1)
    return height

# ---------------- Page 1: cover ----------------
def page_cover(c):
    page_bg(c)
    # decorative rings
    c.setStrokeColor(HexColor('#232A22')); c.setLineWidth(1.1)
    for r in (150, 120, 90):
        c.circle(W - 75, 585, r, fill=0, stroke=1)
    c.setStrokeColor(LIME); c.setLineWidth(1.4)
    c.circle(W - 75, 585, 150, fill=0, stroke=1)
    c.setFillColor(HexColor('#26311D'))
    c.circle(W - 75, 585, 42, fill=1, stroke=0)
    c.setFillColor(LIME); c.circle(W - 75, 585, 8, fill=1, stroke=0)

    text(c, 42, 760, 'MINGJIAN / PRODUCT DESIGN', 8.5, LIME, True)
    text(c, 42, 680, '鸣涧', 58, TEXT, True)
    text(c, 42, 632, 'UI / 视觉提升方案', 27, TEXT, True)
    paragraph(c, 42, 594, '以专辑封面为中心，重新组织音乐库、播放页和设置。保持现有功能与导航，只做视觉与信息层级的升级。', 318, 10, 16, MUTED)

    chips = ['专辑网格', '播放氛围', '设置折叠', '颜色收敛']
    x = 42
    for chip in chips:
        tw = pdfmetrics.stringWidth(chip, FONT, 8.5) + 22
        rounded(c, x, 475, tw, 24, 12, fill=None, stroke=HexColor('#3B4430'), lw=0.8)
        text(c, x + 11, 482, chip, 8.5, HexColor('#D8E8BB'))
        x += tw + 8

    text(c, 42, 420, 'DESIGN REVIEW 02', 8, HexColor('#6E7584'), True)
    text(c, 42, 400, '三张关键界面 · 一套可落地的设计 token', 9, MUTED)
    text(c, 42, 378, '2026.12 · 鸣涧原生', 9, MUTED)

    rule(c, 42, 80, W - 42, 80, HexColor('#252A35'))
    text(c, 42, 60, '内部设计评审稿', 8, MUTED)
    text(c, W - 42, 60, '01 / 14', 8, MUTED, align='right')

# ---------------- Page 2: system ----------------
def page_system(c):
    page_bg(c)
    header(c, 'DESIGN SYSTEM', '设计原则与基础 token', '先收敛颜色和层级，再改页面。')
    cards = [
        ('封面优先', '专辑库以封面为主角，列表作为可切换的浏览方式。'),
        ('克制强调', '青柠绿只表达播放与主操作，淡紫只服务电台。'),
        ('暗色层次', '用表面提亮和边框区分层级，不依赖阴影。'),
    ]
    x = 40
    for title, desc in cards:
        rounded(c, x, 610, 165, 92, 10, fill=SURF, stroke=LINE)
        text(c, x + 12, 680, title, 11, TEXT, True)
        paragraph(c, x + 12, 662, desc, 140, 8.2, 12, MUTED)
        x += 175

    text(c, 40, 565, 'COLOR TOKENS', 8, LIME, True)
    swatches = [
        ('背景', '#0B0D12', BG), ('表面', '#151820', SURF), ('卡片', '#1C202A', SURF2),
        ('主色', '#C7F56F', LIME), ('强调', '#B9A9FF', PURPLE), ('文字', '#F5F6F8', TEXT),
    ]
    x = 40
    for name, hexv, color in swatches:
        rounded(c, x, 505, 78, 36, 6, fill=color, stroke=HexColor('#3A3F4A'))
        text(c, x, 488, name, 8, MUTED)
        text(c, x, 477, hexv, 7, HexColor('#6E7584'))
        x += 86

    text(c, 40, 430, 'TYPE SCALE', 8, LIME, True)
    rows = [('页面标题', '24 / 30', 20), ('区块标题', '16 / 22', 15), ('行标题', '15 / 20', 13), ('辅助信息', '12 / 16', 10)]
    y = 400
    for label, spec, size in rows:
        text(c, 40, y, label, 9, MUTED)
        text(c, 135, y, '登录 / 专辑 / 设置', size, TEXT, True)
        text(c, 365, y, spec, 8, HexColor('#6E7584'), align='right')
        y -= 28

    text(c, 40, 280, 'SHAPE & SPACING', 8, LIME, True)
    paragraph(c, 40, 260, '圆角：8 / 12 / 20。页面边距 16，卡片内边距 14，行高 76，触控目标不小于 48。', 500, 9, 14, MUTED)
    paragraph(c, 40, 232, '网格：3 列，左右 16，列距 12，封面 1:1；列表行沿用现有 56dp 封面与 12dp 文本间距。', 500, 9, 14, MUTED)

    text(c, 40, 195, 'COMPONENT RULES', 8, LIME, True)
    rules = [('卡片', '14 内边距 · 12 圆角 · 1px outline'),
             ('按钮', '主操作青柠实心，次操作描边/文字'),
             ('列表', '76 行高 · 56 封面 · 12 文本间距'),
             ('开关', '青柠轨道 · 关闭态中性灰')]
    for i, (name, desc) in enumerate(rules):
        yy = 170 - (i // 2) * 28
        xx = 40 + (i % 2) * 255
        text(c, xx, yy, name, 9, TEXT, True)
        text(c, xx + 44, yy, desc, 8, MUTED)
    footer(c, 2)

# ---------------- Page 3: album grid ----------------
def page_album(c, page_no=4):
    page_bg(c)
    header(c, '01 / ALBUM LIBRARY', '专辑库：从列表到封面优先', '默认三列网格，保留列表模式和排序能力。')
    h = phone(c, ASSETS / 'album_grid.png', 40, 105, 250)
    text(c, 40, 92, '建议稿 · 3 列网格 / 列表可切换', 7.5, MUTED)

    x = 315; w = 240
    y = 700
    y = section(c, x, y, '要解决的问题', w)
    for s in ['专辑只有 56dp 小封面，音乐库缺少视觉记忆点。',
              '排序说明长期占首行，压缩了内容空间。',
              '星标专辑在列表中不可见，只能进菜单确认。']:
        y = bullet(c, x, y, s, w)
        y -= 5

    y -= 12
    y = section(c, x, y, '设计改动', w)
    for s in ['三列方形封面，圆角 10dp，标题两行、艺术家一行。',
              '当前播放：青柠描边 + 小均衡器；星标：右上角星徽。',
              '顶部增加网格/列表切换，选择持久化。',
              '排序提示收进更多菜单，排序只保留列表模式。']:
        y = bullet(c, x, y, s, w)
        y -= 5

    y -= 12
    y = section(c, x, y, '验收', w)
    for s in ['360dp 宽度不溢出；100 张专辑滚动流畅。',
              '切换后重启仍保留视图模式。']:
        y = bullet(c, x, y, s, w)
        y -= 3
    footer(c, page_no)

# ---------------- Page 4: player ----------------
def page_player(c, page_no=8):
    page_bg(c)
    header(c, '05 / PLAYER', '播放页：让封面影响整个页面', '用封面主色做低透明度氛围，不牺牲可读性。')
    phone(c, ASSETS / 'player.png', 40, 105, 250)
    text(c, 40, 92, '建议稿 · 氛围背景 / 主控制 / 接下来', 7.5, MUTED)

    x = 315; w = 240
    y = 700
    y = section(c, x, y, '要解决的问题', w)
    for s in ['大面积纯黑，封面和页面之间没有联系。',
              '播放、切歌、随机、循环的视觉权重过于接近。',
              '播放页缺少收藏、队列等低频但常用的入口。']:
        y = bullet(c, x, y, s, w)
        y -= 5

    y -= 12
    y = section(c, x, y, '设计改动', w)
    for s in ['从封面提取主色，生成 12%～20% 透明度径向渐变。',
              '不使用实时模糊；Android 10 用 Palette/低分辨率采样。',
              '主播放键 64dp 青柠实心；切歌 48dp；随机/循环 44dp。',
              '增加“接下来”卡片，展示下一首/队列方向。']:
        y = bullet(c, x, y, s, w)
        y -= 5

    y -= 12
    y = section(c, x, y, '兼容性', w)
    for s in ['不使用 API 31 RenderEffect；无封面时用品牌渐变兜底。',
              '静态渐变，不参与每帧绘制，避免耗电。']:
        y = bullet(c, x, y, s, w)
        y -= 3
    footer(c, page_no)

# ---------------- Page 5: settings ----------------
def page_settings(c, page_no=13):
    page_bg(c)
    header(c, '10 / SETTINGS', '设置页：从长文到可扫描分组', '摘要 + 展开，危险操作收进分组。')
    phone(c, ASSETS / 'settings.png', 40, 105, 250)
    text(c, 40, 92, '建议稿 · 折叠分组 / 摘要 / 开关', 7.5, MUTED)

    x = 315; w = 240
    y = 700
    y = section(c, x, y, '要解决的问题', w)
    for s in ['长段落、多个按钮堆在同一张卡里，扫描成本高。',
              '清空音乐库、清理缓存等危险操作直接暴露。',
              '设置项之间缺少统一的分组语义。']:
        y = bullet(c, x, y, s, w)
        y -= 5

    y -= 12
    y = section(c, x, y, '设计改动', w)
    for s in ['五个折叠分组：交互反馈、本机数据、配置备份、实时字幕、关于与诊断。',
              '标题 + 摘要 + 箭头；展开后显示说明和操作。',
              '默认展开交互反馈与备份状态，其余收起。',
              '危险操作放进分组内部，并加二次确认。']:
        y = bullet(c, x, y, s, w)
        y -= 5
    footer(c, page_no)


def page_inventory(c):
    page_bg(c)
    header(c, 'SCREEN MAP', '完整界面清单', '10 个界面，统一下面的视觉语言与交互规则。')
    items = [
        ('01', '音乐库 · 专辑库', '三列网格 / 列表切换 / 星标 / 导入进度'),
        ('02', '音乐库 · 播放列表', '播放列表切换 / 当前曲目 / 长按排序'),
        ('03', '音乐库 · 歌手', '头像 / 专辑与曲目数 / 排序'),
        ('04', '专辑详情', '封面氛围 / 播放全部 / 曲目列表'),
        ('05', '播放页', '封面氛围 / 主控制 / 接下来'),
        ('06', '电台 · 发现', '搜索 / 分类 / 推荐卡片'),
        ('07', '电台 · 我的电台', '保存列表 / 拖动排序 / 手动添加'),
        ('08', '导入音乐', '文件与文件夹入口 / 最近导入'),
        ('09', '实时字幕', '波形视觉 / 当前句 / 本机识别状态'),
        ('10', '设置', '分组折叠 / 交互反馈 / 备份与诊断'),
    ]
    for i, (num, name, desc) in enumerate(items):
        colx = 40 + (i % 2) * 262
        y = 665 - (i // 2) * 105
        rounded(c, colx, y, 245, 82, 10, fill=SURF, stroke=LINE)
        text(c, colx + 12, y + 54, num, 15, LIME, True)
        text(c, colx + 44, y + 56, name, 10.5, TEXT, True)
        paragraph(c, colx + 44, y + 38, desc, 185, 7.3, 10, MUTED)
    paragraph(c, 40, 120, '跨界面原则：封面优先、当前状态用青柠绿、次级强调只用淡紫、暗色层级靠表面与边框、所有排序都有拿起/放下触感。', 515, 8.5, 13, MUTED)
    footer(c, 3)

def screen_page(c, page_no, kicker, title, subtitle, image, caption, problems, changes, extra_title, extra):
    page_bg(c)
    header(c, kicker, title, subtitle)
    phone(c, ASSETS / image, 40, 105, 250)
    text(c, 40, 92, caption, 7.5, MUTED)
    x = 315; w = 240; y = 700
    y = section(c, x, y, '要解决的问题', w)
    for item in problems:
        y = bullet(c, x, y, item, w, size=9.0)
        y -= 5
    y -= 12
    y = section(c, x, y, '设计改动', w)
    for item in changes:
        y = bullet(c, x, y, item, w, size=9.0)
        y -= 5
    y -= 12
    y = section(c, x, y, extra_title, w)
    for item in extra:
        y = bullet(c, x, y, item, w, size=9.0)
        y -= 3
    footer(c, page_no)

def page_playlist(c):
    screen_page(c, 5, '02 / PLAYLIST', '播放列表：先看见当前列表', '播放列表切换与曲目信息放在同一层级。', 'playlist.png', '建议稿 · 列表切换 / 当前曲目 / 时长', [
        '播放列表切换入口不够明显，多个列表时容易迷路。',
        '曲目行只有标题和艺术家，缺少时长和更多操作。',
        '当前播放、排序、删除三个状态没有统一表达。',
    ], [
        '顶部使用独立列表面板，显示名称、曲目数与切换。',
        '行高 76，封面 48，右侧时长用等宽数字。',
        '当前曲目使用青柠底色 + 均衡器，不额外加图标。',
        '长按排序、左滑删除、更多菜单保持同一套手势。',
    ], '规格', [
        '列表名 13sp，曲目 15sp，艺术家 12sp，时长 12sp。',
        '空列表时显示“从专辑库添加歌曲”的主按钮。',
    ])

def page_artists(c):
    screen_page(c, 6, '03 / ARTISTS', '歌手：让关系可读', '歌手页需要同时表达“是谁”和“有多少内容”。', 'artists.png', '建议稿 · 圆形头像 / 专辑数 / 排序', [
        '只有歌手名，缺少专辑数和曲目数，信息密度低。',
        '排序入口藏在长按里，用户不知道可以调整。',
        '歌手详情与专辑详情的视觉语言不连续。',
    ], [
        '48dp 圆形头像，用封面主色生成，不额外加载图片。',
        '每行显示专辑数、曲目数；右侧箭头进入歌手详情。',
        '顶部显示“6 位歌手 · 长按排序”，保留排序按钮。',
        '进入歌手详情后沿用专辑详情的封面头部。',
    ], '验收', [
        '长列表滚动时不重复加载头像；无头像时用首字占位。',
        '排序拿起/放下都有触感，与专辑排序一致。',
    ])

def page_album_detail(c):
    screen_page(c, 7, '04 / ALBUM DETAIL', '专辑详情：把封面带进内容', '从专辑库进入详情，视觉上不能像换了一个 App。', 'album_detail.png', '建议稿 · 封面头部 / 播放全部 / 曲目列表', [
        '详情页与播放页缺少联系，封面进入后突然变小。',
        '缺少“播放全部”主操作，用户需要逐首点。',
        '当前曲目、收藏状态、更多操作不够明确。',
    ], [
        '顶部封面 240dp，背景用封面主色低透明度渐变。',
        '主按钮“播放全部”青柠实心；收藏用描边按钮。',
        '曲目行 54dp，当前曲目青柠底色 + 均衡器。',
        '底部保留播放条/导航，返回不打断播放上下文。',
    ], '规格', [
        '标题 19sp/24，艺术家 10sp，曲目 11sp/14。',
        '封面到详情做共享元素过渡（P2）。',
    ])

def page_radio_discovery(c):
    screen_page(c, 9, '06 / RADIO DISCOVERY', '电台发现：搜索先行，卡片推荐', '把搜索、分类和推荐拆成清晰的三层。', 'radio_discovery.png', '建议稿 · 搜索 / 分类 chips / 推荐卡片', [
        '搜索、推荐、已保存混在一起，入口层级不清。',
        '电台卡片信息密度低，缺少直播状态与听众数。',
        '搜索空态和错误态没有统一处理。',
    ], [
        '顶部“发现 / 我的电台”分段导航。',
        '搜索框置顶，分类 chips 横滑，推荐用两列卡片。',
        '卡片包含台标、名称、状态/听众数、播放按钮。',
        '空态提供热门分类，而不是只显示“没有结果”。',
    ], '验收', [
        '卡片 2 列，间距 10，窄屏不换行；状态文字最多 1 行。',
        '点击卡片直接播放，长按/更多用于收藏。',
    ])

def page_my_radio(c):
    screen_page(c, 10, '07 / MY RADIO', '我的电台：排序与手动添加', '已保存列表更像可整理的收藏夹。', 'my_radio.png', '建议稿 · 编号 / 拖动 / 手动添加', [
        'URL 信息过重，名称和当前状态反而不突出。',
        '拖动排序与手动添加入口不明显。',
        '当前播放电台缺少清晰标识。',
    ], [
        '编号 01/02 代替复述 URL；URL 降到 8sp 灰色。',
        '右侧固定播放按钮 + 拖动柄；当前台青柠高亮。',
        '底部“手动添加直播地址”作为次级主操作。',
        '排序模式只保留拖动，不显示播放按钮干扰。',
    ], '规格', [
        '行高 92，编号 14sp，名称 13sp，URL 8sp。',
        '空状态提供“去发现”和“手动添加”两个入口。',
    ])

def page_import(c):
    screen_page(c, 11, '08 / IMPORT', '导入音乐：减少选择成本', '把两个入口做成真正的主操作。', 'import_sheet.png', '建议稿 · 文件/文件夹 / 最近导入', [
        '导入说明文字偏长，真正的入口不够突出。',
        '没有最近导入，重复导入同一专辑成本高。',
        '底部弹层缺少明确的关闭和取消路径。',
    ], [
        '两个大选项卡：选择音频文件、选择专辑文件夹。',
        '最近导入最多 3 条，点击直接再次导入。',
        '背景保留专辑库并压暗，用户知道自己在哪。',
        '右上角关闭 + 底部取消，两个退出路径一致。',
    ], '验收', [
        '弹层高度不超过 70%，小屏可滚动。',
        '导入进行中回到专辑库，封面进度环可见。',
    ])

def page_subtitle(c):
    screen_page(c, 12, '09 / SUBTITLE', '实时字幕：不要黑屏', '无字幕时用动态视觉承接等待。', 'subtitle.png', '建议稿 · 波形 / 当前句 / 本机状态', [
        '没有字幕内容时容易黑屏，用户不知道是否在工作。',
        '正文与上下文层级接近，长时间阅读容易疲劳。',
        '识别状态缺少明确反馈。',
    ], [
        '无内容时显示波形/均衡器动态背景，而不是纯黑。',
        '当前句 13sp 白色，上下文 9sp 灰色，逐句滚动。',
        '底部显示“本机识别中 · 不上传音频”，并保留开关。',
        '关闭字幕返回播放页，不销毁播放状态。',
    ], '规格', [
        '字幕区最大 4 行；当前句居中，前后句降低透明度。',
        '自动滚动只在用户未手动上滑时启用。',
    ])

# ---------------- Page 6: roadmap ----------------
def page_roadmap(c):
    page_bg(c)
    header(c, '04 / ROADMAP', '分阶段落地，先拿最大视觉收益', '不改导航结构，不重做功能。')

    rows = [
        ('1.88', '基础视觉', '颜色 token、底部导航、字体层级、排序提示收起', '1–2 天', '高'),
        ('1.89', '专辑网格', '网格/列表切换、星标徽记、空状态 CTA', '2 天', '最高'),
        ('1.90', '播放氛围', '主色渐变、控制层级、接下来卡片', '1–2 天', '高'),
        ('1.91', '设置折叠', '五组折叠、摘要、危险操作内收', '1 天', '中'),
    ]
    x = 40; y = 650
    widths = [48, 92, 290, 70]
    headers = ['版本', '主题', '内容', '工作量']
    for i, htxt in enumerate(headers):
        text(c, x + sum(widths[:i]), y, htxt, 8, LIME, True)
    rule(c, 40, y - 6, W - 40, y - 6, LINE, 0.7)
    y -= 28
    for row in rows:
        for i, cell in enumerate(row[0:4]):
            text(c, x + sum(widths[:i]), y, cell, 8.5, TEXT if i < 2 else MUTED)
        y -= 32
        rule(c, 40, y + 10, W - 40, y + 10, HexColor('#252A35'), 0.5)

    y = 470
    y = section(c, 40, y, '首版验收清单', W - 80)
    items = [
        '360dp 和 411dp 宽度不溢出；100 张专辑滚动不卡顿。',
        '网格/列表选择重启后保留；排序仍只在列表模式可用。',
        '播放页氛围不降低标题、歌词和控制的对比度。',
        'Android 10 不使用 API 31 的模糊效果，静态渐变不耗电。',
        '现有触感、导入、备份、字幕功能不回归。',
    ]
    for s in items:
        y = bullet(c, 40, y, s, W - 80, size=9.5)
        y -= 4

    rounded(c, 40, 95, W - 80, 92, 10, fill=HexColor('#16200F'), stroke=LIME_DIM)
    text(c, 56, 155, '建议先做 1.88 + 1.89', 11, LIME, True)
    paragraph(c, 56, 137, '颜色收敛和专辑网格的视觉收益最大，风险最低；播放氛围和设置折叠随后跟进。', W - 112, 9, 14, HexColor('#D8E8BB'))
    footer(c, 14)

def main():
    c = canvas.Canvas(str(OUT), pagesize=A4, pageCompression=1)
    c.setTitle('鸣涧 UI / 视觉提升方案 v2')
    c.setSubject('鸣涧原生完整 UI/视觉设计方案：10 个主界面、设计规范与实施路线')
    c.setAuthor('MingJian Design Review')
    pages = [
        ('cover', '封面', page_cover),
        ('system', '设计原则与 token', page_system),
        ('inventory', '完整界面清单', page_inventory),
        ('album', '专辑库', page_album),
        ('playlist', '播放列表', page_playlist),
        ('artists', '歌手', page_artists),
        ('album-detail', '专辑详情', page_album_detail),
        ('player', '播放页', page_player),
        ('radio', '电台发现', page_radio_discovery),
        ('my-radio', '我的电台', page_my_radio),
        ('import', '导入音乐', page_import),
        ('subtitle', '实时字幕', page_subtitle),
        ('settings', '设置', page_settings),
        ('roadmap', '实施路线', page_roadmap),
    ]
    for key, title, draw in pages:
        draw(c)
        c.bookmarkPage(key)
        c.addOutlineEntry(title, key, level=0)
        c.showPage()
    c.save()
    print(OUT, OUT.stat().st_size)

if __name__ == '__main__':
    main()
