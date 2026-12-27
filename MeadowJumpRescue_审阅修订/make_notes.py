# -*- coding: utf-8 -*-
"""生成配套的《v1.1 修订说明与待确认清单》DOCX。"""
import os

from docx import Document
from docx.enum.table import WD_TABLE_ALIGNMENT
from docx.enum.text import WD_ALIGN_PARAGRAPH
from docx.oxml import OxmlElement
from docx.oxml.ns import qn
from docx.shared import Cm, Pt, RGBColor

OUT_DIR = r"C:\Users\Xcz\Desktop\java实训\MeadowJumpRescue_审阅修订"
OUT = os.path.join(OUT_DIR, "《MeadowJumpRescue》改版需求说明书_v1.1修订说明与待确认清单.docx")

NAVY = RGBColor(0x2F, 0x4F, 0x7F)
TEAL = RGBColor(0x0B, 0x72, 0x85)
INK = RGBColor(0x1F, 0x29, 0x37)
MUTE = RGBColor(0x5B, 0x64, 0x72)

doc = Document()
sec = doc.sections[0]
sec.page_width, sec.page_height = Cm(21.0), Cm(29.7)
sec.left_margin = sec.right_margin = Cm(2.0)
sec.top_margin = sec.bottom_margin = Cm(2.0)


def set_run_font(run, name="Microsoft YaHei", size=10.5, bold=False, color=INK):
    run.font.name = name
    run.font.size = Pt(size)
    run.font.bold = bold
    run.font.color.rgb = color
    rpr = run._element.get_or_add_rPr()
    rfonts = rpr.get_or_add_rFonts()
    rfonts.set(qn("w:ascii"), name)
    rfonts.set(qn("w:hAnsi"), name)
    rfonts.set(qn("w:eastAsia"), name)
    rfonts.set(qn("w:cs"), name)
    rfonts.set(qn("w:hint"), "eastAsia")


def shade(cell, fill):
    tcPr = cell._tc.get_or_add_tcPr()
    shd = OxmlElement("w:shd")
    shd.set(qn("w:val"), "clear")
    shd.set(qn("w:color"), "auto")
    shd.set(qn("w:fill"), fill)
    tcPr.append(shd)


def set_cell_margins(cell, top=70, bottom=70, left=90, right=90):
    tcPr = cell._tc.get_or_add_tcPr()
    mar = tcPr.first_child_found_in("w:tcMar")
    if mar is None:
        mar = OxmlElement("w:tcMar")
        tcPr.append(mar)
    for tag, val in (("w:top", top), ("w:left", left), ("w:bottom", bottom), ("w:right", right)):
        el = mar.find(qn(tag))
        if el is None:
            el = OxmlElement(tag)
            mar.append(el)
        el.set(qn("w:w"), str(val))
        el.set(qn("w:type"), "dxa")


def borders(table, color="C9D3E0", sz="4"):
    tblPr = table._tbl.tblPr
    b = OxmlElement("w:tblBorders")
    for edge in ("top", "left", "bottom", "right", "insideH", "insideV"):
        e = OxmlElement("w:" + edge)
        e.set(qn("w:val"), "single")
        e.set(qn("w:sz"), sz)
        e.set(qn("w:space"), "0")
        e.set(qn("w:color"), color)
        b.append(e)
    tblPr.append(b)


def para(text="", size=10.5, bold=False, color=INK, before=0, after=4, line=1.35, align=None):
    p = doc.add_paragraph()
    pf = p.paragraph_format
    pf.space_before = Pt(before)
    pf.space_after = Pt(after)
    pf.line_spacing = line
    if align is not None:
        p.alignment = align
    if text:
        r = p.add_run(text)
        set_run_font(r, size=size, bold=bold, color=color)
    return p


def heading(text, level=1):
    if level == 1:
        p = para(text, size=15, bold=True, color=NAVY, before=16, after=6, line=1.25)
    else:
        p = para(text, size=12, bold=True, color=TEAL, before=10, after=4, line=1.25)
    return p


def add_table(headers, rows, widths, header_fill="EAF0F8", body_size=9.5):
    t = doc.add_table(rows=1 + len(rows), cols=len(headers))
    t.alignment = WD_TABLE_ALIGNMENT.CENTER
    t.autofit = False
    borders(t)
    for ci, h in enumerate(headers):
        cell = t.cell(0, ci)
        cell.width = Cm(widths[ci])
        shade(cell, header_fill)
        set_cell_margins(cell)
        cell.vertical_alignment = 1  # center
        p = cell.paragraphs[0]
        p.paragraph_format.space_before = Pt(0)
        p.paragraph_format.space_after = Pt(0)
        p.paragraph_format.line_spacing = 1.2
        r = p.add_run(h)
        set_run_font(r, size=9.5, bold=True, color=NAVY)
    for ri, row in enumerate(rows):
        for ci, val in enumerate(row):
            cell = t.cell(ri + 1, ci)
            cell.width = Cm(widths[ci])
            set_cell_margins(cell)
            cell.vertical_alignment = 1
            p = cell.paragraphs[0]
            p.paragraph_format.space_before = Pt(0)
            p.paragraph_format.space_after = Pt(0)
            p.paragraph_format.line_spacing = 1.25
            r = p.add_run(val)
            set_run_font(
                r,
                name="Consolas" if ci == 0 else "Microsoft YaHei",
                size=9.5 if ci != 0 else 9.0,
                bold=(ci == 0),
                color=NAVY if ci == 0 else INK,
            )
    # 表后留白
    para("", size=4, after=2)
    return t


# 页脚
footer_p = sec.footer.paragraphs[0]
footer_p.alignment = WD_ALIGN_PARAGRAPH.CENTER
fr = footer_p.add_run("Meadow Jump Rescue · v1.1 修订说明与待确认清单")
set_run_font(fr, size=8.5, color=MUTE)

# 标题区
para("软件工程实训 · 阶段三改版", size=10.5, bold=True, color=TEAL, before=6, after=4)
para("《Meadow Jump Rescue》改版需求说明书", size=23, bold=True, color=NAVY, before=0, after=0, line=1.15)
para("v1.1 修订说明与待确认清单", size=21, bold=True, color=NAVY, before=0, after=6, line=1.15)
para("对应文件：《Meadow Jump Rescue》改版需求说明书_v1.1修订稿.docx", size=10, color=MUTE, after=2)
para("修订日期：2026-12-23　｜　依据：v1.0（2026-12-22 定稿）　｜　范围：仅文档，不含代码", size=10, color=MUTE, after=12)

p = doc.add_paragraph()
p.paragraph_format.space_before = Pt(0)
p.paragraph_format.space_after = Pt(10)
p.paragraph_format.line_spacing = 1.35
rpr = OxmlElement("w:shd"); rpr.set(qn("w:val"), "clear"); rpr.set(qn("w:fill"), "EEF4FB")
p._p.get_or_add_pPr().append(rpr)
r = p.add_run(
    "阅读提示：v1.1 是“审阅修订稿”，不是最终定稿。第一部分的修订已写入修订稿；"
    "第二部分是本次为消除歧义而采用的建议口径与建议值，需由队伍确认；第三部分是本稿没有代填、仍建议后续补的内容。"
)
set_run_font(r, size=10.5, color=TEAL, bold=True)

# 一、已写入的修订
heading("一、已写入修订稿的改动")
para("以下改动均为文档层面的修正或补全，原件未被修改，也没有改任何源码。", size=10, color=MUTE, after=6)

rows1 = [
    ("01", "封面、摘要、一章（三）", "版本改为 v1.1（2026-12-23 审阅修订稿，基于 v1.0）；“需求定稿”改为“修订稿”；摘要与范围同步新的结算口径和逻辑帧。"),
    ("02", "二章（二）生存", "写清：复活无额外延迟，金币与得分保留，不进入硬直；存活时间从开局起连续计时，复活与无敌期间照常累计。"),
    ("03", "二章（三）界面", "关卡卡片记录定义为“★ x/15 · 已解锁 n/5”；HUD 增加“已达标 · Enter 结算”提示；结束语“星星用完啦”改为“爱心用完啦”；明确 Esc 语义。"),
    ("04", "二章（四）建模", "把“其余代码不出现按模式分支”改为可实现的表述：模式相关规则分支收敛到 GameMode / GameState / ContactPolicy / StageSpec，不再声称只有一处分支。"),
    ("05", "三章（二）（三）（五）", "引入“达标待结算”：达标后可继续收集，按 Enter 主动结算，超时且已达标自动过关；继续冒险时 ♥ 归零仍失败。三颗星一律按结算瞬间判定；明确“累计金币/用时/总星数”是各关独立最优的汇总。"),
    ("06", "四章（一）表 4", "地面尺寸改为“顶部 y=540、可见高 60px；草方块 32px + 泥土块只显示 28px，余下 4px 裁在窗口外”，保留既有 GROUND_TOP=540，不动物理。"),
    ("07", "四章（二）表 5、（三）", "乌龟命中当帧即 +10、计入踩死，缩壳 0.25s 仅播放死亡动画；史莱姆明确无水平位移；石球无视平台、不与敌人交互。补充：预警重叠取消生成、预警计入上限；同帧多目标只结算一只；无敌期间不踩踏、不击杀、不计分、不被石球推开。"),
    ("08", "四章（四）表 6、新增表 6-1", "补逐关参数表（敌人配额、同屏上限、间隔、速度系数、石球、金币总投放、金币星门槛）与出怪规则；明确关卡金币固定点位、非关卡沿用阶段二金币生成器。"),
    ("09", "五章 表 7、表 8", "键位表补齐 Esc / Enter / R 在各状态的行为；数值表把秒换算为明确帧数，并补限时/无限击退后的 36 帧无敌。"),
    ("10", "六章 表 9–11", "StageSpec 增补 coinStarMin、金币总投放、敌人配额等字段；GameState 补 elapsedMs 等；GameConfig 列新增常量；存档字段改为“最高星 / 最多金币 / 最短用时”三项独立最优。"),
    ("11", "六章（三）存档", "明确 unlocked 为最大已解锁关号（1–5）；最优成绩严格更优才覆盖；过关即原子写盘；字段越界也按坏档隔离。"),
    ("12", "七章 线程与判定", "逻辑步长由 16ms 改为 1/60s（≈16.67ms），统一所有秒/帧换算；补硬直锁输入、击退方向、36/90 帧无敌、达标后结算与同帧优先级等可测试口径。"),
    ("13", "七章 表 12 十步帧序", "同步只读/预警/上限/无敌/状态计时/结算等步骤；明确刚生效状态从下一帧开始递减，避免差一帧。"),
    ("14", "八章 测试与验收", "撤销“原 35 项全部原样保留”的不可行表述，改为保留/改写/删除清单；补时钟与随机种子注入；新增验收 A9–A11（边界、重开、放弃与结算）。"),
    ("15", "九章 未纳入项、待调数值", "粒子改为“只保留既有 Particle 通道，不新增拾取/踩踏粒子反馈”；待调数值加入表 6-1 与新增参数说明。"),
    ("16", "全文交叉引用与措辞", "修正“见 3.2 与 2.1”为“见三（二）与二（一）”；美术说明把“换皮不改物理”与新增冲刺/下潜区分开；要求 16 个色值集中列出。"),
]
add_table(["编号", "位置", "修订内容"], rows1, [1.1, 3.4, 12.5])

# 二、建议口径
heading("二、本次替你们选定的建议口径（请确认）")
para("这些是为消除歧义而写进 v1.1 的规则或数值，不是 v1.0 的原意。若与队伍设想不同，直接按编号改回即可。", size=10, color=MUTE, after=6)

rows2 = [
    ("Q1", "“达标待结算”方案", "保留三星设计的最省事做法：达标不立即强制结束，按 Enter 结算；超时且已达标自动过关；继续冒险时 ♥ 归零失败。若想保留“达标即过关”，则金币星必须改为能在过关瞬间判定的指标（如无伤），否则满星不可达。"),
    ("Q2", "新增 36 帧（0.6s）击退无敌", "原稿限时/无限只有击退 + 0.2s 硬直，没有 i-frame，贴脸后可能被连续击退。新增 KNOCKBACK_IFRAME_FRAMES=36；生存/关卡仍用 90 帧。"),
    ("Q3", "表 6-1 的逐关数值", "原表 2 的“×N”统一解释为“整关配额”。新填的同屏上限 2/3/4/2/6、刷怪间隔 8/6/5/8/4 秒、第 5 关各 2 只 + 石球 1 个 + 速度 1.20 均为建议基线；第 3 关不是金币目标关，coinStarMin=6、金币总投放 8 枚也是建议值。其余关 coinStarMin=目标+2，总投放=coinStarMin+2。"),
    ("Q4", "关卡金币改为固定点位", "随机金币无法保证金币星可达。v1.1 写为关卡开局摆出全部金币（数量见表 6-1），不消失；非关卡沿用阶段二随机生成器（COIN_SPAWN_MS=3500、MAX_COINS=12，两者为现有代码值）。若关卡也要随机，需另写“保底投放量”规则。"),
    ("Q5", "若干交互边界", "① 无敌期间连踩踏、击杀、计分也一并跳过（沿用原 4.3“跳过与敌人、石球的判定”的宽口径）；② 史莱姆原地跳、无水平位移；③ 乌龟命中当帧就计踩死；④ 预警入场时与玩家重叠则取消生成；⑤ 石球无视平台、不与敌人交互；⑥ 限时/生存按 Esc 放弃不写记录。"),
    ("Q6", "成绩精度与纪录", "关卡用时与 HUD 秒数四舍五入保留 1 位（与示例 31.5 / 38.0 一致）；生存存活时间用整秒向下取整（对应 HighScoreStore 的 int 与“不修改 HighScoreStore”）。任何纪录严格更优才刷新，相等不算。"),
    ("Q7", "文档修正时的取舍", "原稿 4.1 写“物理和测试不因换皮而改变”，但本次又要补冲刺、下潜；已改成“换皮本身不改，玩法改动另按第五章”。另将“存档只记最高星与最快用时”与表 11 的“金币”字段统一为三项独立最优。"),
    ("Q8", "无限模式刷怪间隔曲线", "原稿只写“8s 逐步压到 2s”，无法测试也无法调参。v1.1 量化为“8s 起步，每 4s 减 1s，下限 2s”，表 6 已同步；这是建议节奏，可按试玩调整步长与下限。"),
]
add_table(["编号", "建议口径", "说明 / 可改回的点"], rows2, [1.1, 3.4, 12.5])

# 三、仍建议后续补的
heading("三、本稿没有代填、仍建议后续补的")
rows3 = [
    ("1", "16 色板的具体 hex 色值、参考图出处", "v1.1 只要求把 16 个色值作为常量集中列在 PlayerArt / GameRenderer 并截图入档；没有编造具体颜色。"),
    ("2", "动画帧持续时间", "跑动 A/B 各停几帧、蝙蝠扇翅 2 帧的节拍、受击闪烁的亮灭周期等，仍属实现时确定的手感参数。"),
    ("3", "踩踏弹起速度 STOMP_BOUNCE 的具体数值", "原稿就列为待调数值，保持待试玩确定。"),
    ("4", "旧版存档的迁移策略", "v1.0 未提旧 highscore / 记录文件是否需要迁移；v1.1 没有替你们定。建议明确：旧记录忽略或迁移并写进验收。"),
    ("5", "文档属性中的 AIGC 标识", "原件 docx 的 custom.xml 内有 AIGC 自定义属性；如学校对提交材料有要求，交前自行确认是否清除。本次未改这项元数据。"),
]
add_table(["序号", "待补事项", "说明"], rows3, [1.1, 4.4, 11.5])

para(
    "建议使用顺序：先确认 Q1（结算方式）和 Q3（逐关数值），再按确认结果同步更新测试与代码；若 Q1 改成“达标即过关”，"
    "表 3 的金币星与表 6-1 的 coinStarMin 需要一起替换。",
    size=10,
    color=TEAL,
    before=8,
    after=4,
)

doc.save(OUT)
print("saved:", OUT)
