# -*- coding: utf-8 -*-
"""基于 v1.1 修订稿生成 v1.2：只改口径冲突处 + 新增表 4-1 色板与表 14 修订记录。"""
import copy
import os
import shutil

from docx import Document
from docx.oxml import OxmlElement
from docx.oxml.ns import qn
from docx.shared import Pt
from docx.text.paragraph import Paragraph

BASE = r"C:\Users\Xcz\Desktop\java实训\MeadowJumpRescue_审阅修订"
SRC = os.path.join(BASE, "《MeadowJumpRescue》改版需求说明书_v1.1修订稿.docx")
DST = os.path.join(BASE, "《MeadowJumpRescue》改版需求说明书_v1.2修订稿.docx")
DESKTOP = r"C:\Users\Xcz\Desktop\《MeadowJumpRescue》改版需求说明书_v1.2修订稿.docx"

doc = Document(SRC)
T = list(doc.tables)


# ---------------------------------------------------------------------------
# 工具
# ---------------------------------------------------------------------------
def _find_para(prefix: str) -> Paragraph:
    hits = [p for p in doc.paragraphs if p.text.startswith(prefix)]
    if len(hits) != 1:
        raise RuntimeError(f"paragraph prefix not unique: {prefix!r} -> {len(hits)}")
    return hits[0]


def _base_rpr(p: Paragraph):
    for r in p.runs:
        if any("\u4e00" <= c <= "\u9fff" for c in r.text) and r._r.rPr is not None:
            return copy.deepcopy(r._r.rPr)
    for r in p.runs:
        if r._r.rPr is not None:
            return copy.deepcopy(r._r.rPr)
    raise RuntimeError("no run properties template: " + p.text[:30])


def _find_code_rpr():
    for p in doc.paragraphs:
        for r in p.runs:
            if r.text.strip() == "record-timed.txt" and r._r.rPr is not None:
                return copy.deepcopy(r._r.rPr)
    raise RuntimeError("code run template not found")


CODE_RPR = _find_code_rpr()


def _make_run(text: str, rpr) -> OxmlElement:
    r = OxmlElement("w:r")
    r.append(copy.deepcopy(rpr))
    t = OxmlElement("w:t")
    t.set("{http://www.w3.org/XML/1998/namespace}space", "preserve")
    t.text = text
    r.append(t)
    return r


def rebuild_para(p: Paragraph, text: str, base_rpr=None, code: bool = True) -> None:
    if base_rpr is None:
        base_rpr = _base_rpr(p)
    for child in list(p._p):
        if child.tag != qn("w:pPr"):
            p._p.remove(child)
    for i, part in enumerate(text.split("`")):
        if not part:
            continue
        p._p.append(_make_run(part, CODE_RPR if (code and i % 2 == 1) else base_rpr))


def set_text(prefix: str, text: str) -> None:
    rebuild_para(_find_para(prefix), text)


def new_para_like(template: Paragraph, text: str) -> OxmlElement:
    el = copy.deepcopy(template._p)
    par = Paragraph(el, template._parent)
    rebuild_para(par, text)
    return el


def set_tc_text(tc, new_text: str) -> None:
    p_el = tc.find(qn("w:p"))
    par = Paragraph(p_el, None)
    if par.text != new_text:
        rebuild_para(par, new_text, base_rpr=_base_rpr(par), code=False)
    if len(tc.findall(qn("w:p"))) != 1:
        raise RuntimeError("expected single-paragraph cell: " + par.text[:30])


def set_cell(ti: int, ri: int, ci: int, new_text: str) -> None:
    set_tc_text(T[ti].cell(ri, ci)._tc, new_text)


def compact_table(tbl_el, pad_tb: int = 40, spacing: int = 0) -> None:
    """压紧行高：单元格上下内边距与段前段后间距收小。"""
    for tr in tbl_el.tr_lst:
        for tc in tr.findall(qn("w:tc")):
            tcPr = tc.find(qn("w:tcPr"))
            if tcPr is not None:
                mar = tcPr.find(qn("w:tcMar"))
                if mar is not None:
                    for side in ("top", "bottom"):
                        el = mar.find(qn("w:" + side))
                        if el is not None:
                            el.set(qn("w:w"), str(pad_tb))
            for p_el in tc.findall(qn("w:p")):
                Paragraph(p_el, None).paragraph_format.space_before = Pt(0)
                Paragraph(p_el, None).paragraph_format.space_after = Pt(0)


def keep_table_together(tbl_el) -> None:
    """行内禁止断页，且除最后一行外与下一行保持同页，避免表格被拆到两页。"""
    trs = tbl_el.tr_lst
    for i, tr in enumerate(trs):
        trPr = tr.find(qn("w:trPr"))
        if trPr is None:
            trPr = OxmlElement("w:trPr")
            tr.insert(0, trPr)
        if trPr.find(qn("w:cantSplit")) is None:
            trPr.append(OxmlElement("w:cantSplit"))
        if i < len(trs) - 1:
            for tc in tr.findall(qn("w:tc")):
                for p_el in tc.findall(qn("w:p")):
                    Paragraph(p_el, None).paragraph_format.keep_with_next = True


# 先留一份表 8 的 XML 作为新表的版式模板（3 列）
PAL_TBL_XML = copy.deepcopy(T[10]._tbl)


# ---------------------------------------------------------------------------
# 1. 封面、摘要
# ---------------------------------------------------------------------------
set_cell(0, 4, 1, "v1.2（2026-12-23 修订稿，基于 v1.1；代码尚未改动）")

ap = T[1].cell(0, 0).paragraphs
rebuild_para(
    ap[5],
    "代码尚未改动；本版为 v1.2 修订稿（基于 v1.1），数值均为设计基线，实施时集中在 `GameConfig` 与 `StageSpec` 配置。",
)

# ---------------------------------------------------------------------------
# 2. 表 1 碰敌后果 / 结束条件
# ---------------------------------------------------------------------------
set_cell(2, 3, 1, "击退 18px + 硬直 0.2s，同时获得 0.6s 无敌（同帧起算、重叠）；不死亡、不扣分")
set_cell(2, 3, 3, "同限时：击退 18px + 硬直 0.2s，同时获得 0.6s 无敌（同帧起算、重叠）")
set_cell(2, 3, 4, "原地扣 1 ♥、击退 18px + 硬直 0.2s，同时获得 1.5s 无敌（与硬直重叠），不传回出生点")
set_cell(2, 5, 4, "达标后可主动结算（已达标时 Esc 亦视为结算）；♥ 归零失败；时限到已达标自动过关、未达标失败")

# ---------------------------------------------------------------------------
# 3. 二（二）无限、二（三）Esc 语义
# ---------------------------------------------------------------------------
set_text(
    "无限模式既不倒计时也没有生命限制",
    "无限模式既不倒计时也没有生命限制，碰敌只击退并硬直 0.2 秒，同时获得 0.6 秒无敌（与硬直同帧起算、重叠生效）；玩家可一直收集金币，只有按 Esc 才主动结算，记录最多金币，写入 `record-endless.txt`。",
)
set_text(
    "游戏中的 HUD：",
    "游戏中的 HUD：左上显示模式名（关卡模式为“第 N 关 · 名称”），中部显示当前金币数，右侧按模式切换——限时显示“剩余 xx.x 秒”与进度条；生存显示 ♥♥♥ 与存活秒数；无限显示 ∞；关卡显示目标进度（如“金币 3/8”）、♥♥♥ 与倒计时。HUD 最右以小字显示该模式的最高记录；关卡进入“达标待结算”状态后在目标进度旁提示“已达标 · Enter 结算”。游戏中按 Esc 放弃本局并按模式返回主菜单或选关页；无限模式的 Esc 为主动结算；关卡已达标但尚未结算时按 Esc 视为结算（按结算瞬间成绩写入进度后返回选关页）。",
)

# ---------------------------------------------------------------------------
# 4. 三（二）目标与胜负
# ---------------------------------------------------------------------------
set_text(
    "每关 3 ♥：碰敌原地扣 1 ♥",
    "每关 3 ♥：碰敌原地扣 1 ♥、击退 18px 并硬直 0.2 秒，同时获得 1.5 秒无敌闪烁（与硬直同帧起算、重叠），不传回出生点；爱心不跨关累计、每关重置；",
)
set_text(
    "达成目标后进入“达标待结算”状态",
    "达成目标后进入“达标待结算”状态，不立即强制结束：玩家可随时按 Enter 主动结算过关并立即解锁下一关，也可继续收集金币、踩敌以争取更高星级；达标后继续游戏期间 ♥ 归零仍判本关失败。时限耗尽时若已达标则自动过关，未达标则失败；失败可重试本关，不扣进度；已达标但未结算时按 Esc 视为结算，按结算瞬间成绩写入进度并返回选关页；未达标时按 Esc 为放弃本局，不计进度；",
)

# ---------------------------------------------------------------------------
# 5. 四（一）色板 + 新增表 4-1
# ---------------------------------------------------------------------------
set_text(
    "全部造型由代码点阵绘制（字符点阵 + 逐格填充）",
    "全部造型由代码点阵绘制（字符点阵 + 逐格填充），不引入图片素材；配色沿用从参考图提取的 23 色色板（角色 15 色 + 草方块与泥土块 8 色，见表 4-1），全部色值须作为常量集中列在 `PlayerArt` / `GameRenderer` 中，并于实现后以色板截图入档。换皮本身不改变碰撞盒、物理与既有判定测试；冲刺、下潜等玩法改动另按第五章执行。",
)

PALETTE = [
    ("H", "#2C2529", "头发主色（轮廓）"),
    ("h", "#4A4046", "头发高光"),
    ("S", "#F4C6AC", "皮肤主色"),
    ("d", "#E7A597", "皮肤暗部（耳内、下颌）"),
    ("B", "#F0A69B", "腮红"),
    ("K", "#1A1517", "眉毛、瞳孔、嘴线（最深）"),
    ("W", "#FBF7F2", "眼高光、袜子白"),
    ("M", "#8F3848", "嘴内部"),
    ("R", "#DC2F3E", "上衣主色"),
    ("r", "#A10B27", "上衣暗部、袖肩"),
    ("Y", "#E8D28A", "短裤主色"),
    ("y", "#CDB271", "短裤暗部"),
    ("w", "#F3EDE4", "袜子、鞋面高光"),
    ("O", "#E8A04A", "鞋主色"),
    ("o", "#F5BE7A", "鞋面高光"),
    ("G1", "#8FD05F", "草方块高光（草尖）"),
    ("G2", "#6DB14B", "草方块主色"),
    ("G3", "#4A8B3A", "草方块暗部（垂草）"),
    ("G4", "#37702E", "草方块底缘"),
    ("D1", "#A8734E", "泥土颗粒高光"),
    ("D2", "#8A5A3A", "泥土主色"),
    ("D3", "#6B422B", "泥土暗部"),
    ("D4", "#55341F", "泥土底缘、石子"),
]

pal = PAL_TBL_XML
trs = pal.tr_lst
for tr in trs[2:]:
    pal.remove(tr)
while len(pal.tr_lst) < len(PALETTE) + 1:
    pal.append(copy.deepcopy(trs[1]))
# 第 1 行作表头
hdr = pal.tr_lst[0]
for tc, txt in zip(hdr.findall(qn("w:tc")), ("色号", "色值", "用途")):
    set_tc_text(tc, txt)
for i, (code, hexv, use) in enumerate(PALETTE):
    tr = pal.tr_lst[i + 1]
    for tc, txt in zip(tr.findall(qn("w:tc")), (code, hexv, use)):
        set_tc_text(tc, txt)

cap_tpl = _find_para("表 4 像素美术规格")
body_tpl = _find_para("全部造型由代码点阵绘制")
cap_el = new_para_like(cap_tpl, "表 4-1 像素色板（23 色：角色 15 色 + 草方块/泥土块 8 色）")
note_el = new_para_like(
    body_tpl,
    "色值取自阶段二像素样张的字符点阵色表（`.workbuddy/tmp/make_sheet.py`）：角色 15 色、草方块与泥土块 8 色；字符点阵中的 `.` 表示透明，不计入色板。实现时以 `0xRRGGBB` 常量分别集中在 `PlayerArt`（角色）与 `GameRenderer`（场景）中，并于实现后以色板截图入档。",
)
compact_table(pal)
keep_table_together(pal)
Paragraph(cap_el, None).paragraph_format.keep_with_next = True
cur = body_tpl._p
cur.addnext(cap_el)
cur = cap_el
cur.addnext(pal)
cur = pal
cur.addnext(note_el)

# ---------------------------------------------------------------------------
# 6. 四（二）“按模式处理”段、四（三）无敌帧
# ---------------------------------------------------------------------------
set_text(
    "“按模式处理”指：",
    "“按模式处理”指：限时与无限模式原地击退 18px、硬直 0.2 秒，同时获得 0.6 秒无敌（与硬直同帧起算、重叠）；生存模式扣 1 颗爱心并回出生点复活（1.5 秒无敌，见二（二））；关卡模式原地扣 1 颗爱心并击退 18px、硬直 0.2 秒，同时获得 1.5 秒无敌（与硬直重叠）。石球的接触在任何模式下都不扣血、不计碰敌；无敌期间跳过与敌人、石球的全部判定。详细口径见三（二）与二（一）。",
)
set_text(
    "无敌帧：生存/关卡受伤后",
    "无敌帧：生存/关卡受伤后 1.5 秒（90 帧）内跳过与敌人、石球的全部判定——既不受伤，也不触发踩踏、击杀、计分或被石球推开；金币照常拾取，期间角色闪烁。限时/无限被击退后另有 0.6 秒（36 帧）无敌，从受击当帧起算、与 12 帧硬直重叠，规则相同。",
)

# ---------------------------------------------------------------------------
# 7. 表 7 Esc 行
# ---------------------------------------------------------------------------
set_cell(
    9, 5, 1,
    "游戏中：限时/生存放弃本局并返回主菜单（不写记录）；无限主动结算；关卡放弃本局并返回选关页（不计进度），已达标但未结算时按 Esc 视为结算（写入进度后返回选关页）",
)

# ---------------------------------------------------------------------------
# 8. 表 8 数值基线：跳跃说明、新增踩踏弹起行、无敌行
# ---------------------------------------------------------------------------
set_cell(10, 2, 2, "沿用阶段一数值，跳跃峰值约 120px；滞空 30 帧 ≈ 0.5s（1/60s 逻辑帧）")
set_cell(
    10, 6, 1,
    "硬直 12 帧（0.2s）；击退 18px；无敌：生存/关卡 90 帧（1.5s），限时/无限 36 帧（0.6s）；无敌与硬直同帧起算、重叠",
)
set_cell(
    10, 6, 2,
    "无敌期间角色闪烁，并跳过敌人与石球的全部判定；限时/无限受击后实际受保护 36 帧（含 12 帧硬直）",
)
# 在“计分”行后插入“踩踏弹起”行
tbl8 = T[10]._tbl
new_tr = copy.deepcopy(tbl8.tr_lst[5])
tbl8.tr_lst[5].addnext(new_tr)
for tc, txt in zip(new_tr.findall(qn("w:tc")), ("踩踏弹起", "STOMP_BOUNCE = −10 px/帧", "踩中可踩敌人后 vy 置为 −10（弹起峰值约 55px）；同一帧最多触发一次")):
    set_tc_text(tc, txt)

# ---------------------------------------------------------------------------
# 9. 表 10 GameConfig / GameState
# ---------------------------------------------------------------------------
set_cell(
    12, 1, 1,
    "ROUND_SECONDS 由 45 改为 30；删除 TARGET_SCORE、STING_POINTS、STING_COOLDOWN_FRAMES（不新增 INITIAL_COINS）；新增 SPRINT_SPEED=7、FAST_FALL_SPEED=12、STOMP_BOUNCE=−10、INVINCIBLE_FRAMES=90、KNOCKBACK_STUN_FRAMES=12、KNOCKBACK_IFRAME_FRAMES=36；写死的 6 块平台拆成 3 套布局；逻辑步长由 FRAME_MS=16 改为 1/60s（16_666_667ns）。帧常量只在此定义一次，传给模型层毫秒制 API（tick(ms)、ageMs()、ENEMY_LIFETIME_MS、COIN_SPAWN_MS）时统一按 1 帧 = 1000/60 ms 换算，不在两处各存一套数",
)
set_cell(
    12, 2, 1,
    "构造改为 (GameMode, StageSpec)；isWon() 由 isStageCleared() / isFailed() 取代；tick(ms) 每帧传入固定 1000/60 ms 的逻辑帧：限时与关卡推进倒计时，生存累计 elapsedMs（含复活与无敌期），无限不计时；新增 stomp(Enemy)、getRemainingMs()、getElapsedMs()、isTargetMet() 与主动结算入口；reset() 按模式恢复",
)

# ---------------------------------------------------------------------------
# 10. 表 12 步 2 / 步 3 / 步 8
# ---------------------------------------------------------------------------
set_cell(
    15, 2, 2,
    "取出队列全部对象，逐个校验同屏上限（含预警中）后加入精灵列表；新障碍标记未正式出场（spawned=false）并进入 0.6s（36 帧）落点预警；超限丢弃；落点是否与玩家重叠不在本步判定，统一在预警结束时检查（步 8）",
)
set_cell(
    15, 3, 2,
    "移除上一帧标记为死亡的精灵；逻辑时钟推进 1 帧（1/60s）；限时与关卡推进倒计时，生存累计存活时间（elapsedMs，含复活与无敌期），无限不计时；取一次当前时刻",
)
set_cell(
    15, 8, 2,
    "敌人超过寿命标记死亡；对上一帧已存在的预警、无敌、硬直、受击闪烁各减 1 帧；本帧新生效的状态从下一帧起才递减；预警减到 0 时正式入场——若此刻与玩家碰撞盒相交则取消生成、归还配额并移出同屏计数；无敌与硬直同帧起算、各自计时、重叠生效",
)

# ---------------------------------------------------------------------------
# 11. 七（三）击退与硬直 / 无敌
# ---------------------------------------------------------------------------
set_text(
    "击退与硬直：限时、无限与关卡模式的碰敌处理中",
    "击退与硬直：限时、无限与关卡模式的碰敌处理中，玩家向远离敌人水平中心的方向一次性位移 18px（水平中心重合时取玩家当前朝向的反方向），并硬直 12 帧，同时获得无敌（限时/无限 36 帧，关卡 90 帧；与硬直同帧起算、重叠）；硬直期间忽略移动、跳跃、冲刺与下潜输入，水平速度清零，重力照常生效。生存模式改为立即回出生点复活，不进入硬直。",
)
set_text(
    "无敌：生存/关卡受伤后 90 帧",
    "无敌：生存/关卡受伤后 90 帧（1.5s）；限时/无限被击退后 36 帧（0.6s）。两者均从受击当帧起算，与 12 帧硬直重叠生效（限时/无限实际受保护 36 帧，其中前 12 帧同时处于硬直）。无敌期间跳过与敌人、石球的全部判定：不受伤、不触发踩踏击杀或计分，也不被石球推开；金币照常拾取，角色闪烁。",
)

# ---------------------------------------------------------------------------
# 12. 验收 A9
# ---------------------------------------------------------------------------
set_cell(
    16, 9, 2,
    "逻辑帧固定 1/60s；无敌、硬直、预警、寿命按表 8 帧数生效；硬直期间输入无效；限时/无限被击退后 36 帧内不会连续受击（无敌与硬直同帧起算、重叠）；预警结束入场与玩家重叠时取消生成且不占配额；同帧多目标只踩一只；乌龟缩壳期间不重复计分",
)
# A10 保持 v1.1 原文（位置在 A9 的下一行，勿错位）
set_cell(
    16, 10, 2,
    "重打已通关卡不清空解锁与历史最优；更差成绩不覆盖；反复进出、重开 20 次后无生成线程泄漏，旧局队列不会串入新局",
)

# ---------------------------------------------------------------------------
# 13. 九（二）待调数值
# ---------------------------------------------------------------------------
set_text(
    "表 6 与表 6-1 的初始生成参数",
    "表 6 与表 6-1 的初始生成参数、无限模式刷怪间隔曲线、各关敌人配额与间隔、金币总投放、速度系数、击退保护与硬直手感、coinStarMin 等均为建议基线（表 6-1、金币投放规则与无限间隔曲线为 v1.1 新增），均需在编码后真机试玩时微调，调整入口统一为 `GameConfig` 与 `StageSpec`。踩踏弹起 `STOMP_BOUNCE`=−10 与 23 色色板（表 4-1）已在 v1.2 定稿，不再列为待调；跑动/扇翅/闪烁的动画节拍仍待实现时确定。编码完成后需在《阶段二 数据建模文档》中补齐关卡模式的新增类图、关系清单与流程说明，并把本说明书中的规则口径同步进测试用例。",
)

# ---------------------------------------------------------------------------
# 14. 文末新增 表 14 修订记录
# ---------------------------------------------------------------------------
rev_tpl = copy.deepcopy(T[16]._tbl)
rtrs = rev_tpl.tr_lst
for tr in rtrs[4:]:
    rev_tpl.remove(tr)
REVISIONS = [
    ("v1.0", "2026-12-22", "初版定稿：限时/生存/无限三模式与关卡模式、像素角色与草方块、四类障碍 + 石球、控制器 10 步帧序、验收 A1–A8。"),
    ("v1.1", "2026-12-23", "审阅修订：达标待结算、限时/无限 36 帧无敌、表 6-1 逐关参数、关卡金币固定点位、逻辑帧 1/60s、验收 A9–A11。"),
    ("v1.2", "2026-12-23", "消除口径冲突：无敌与硬直改为同帧起算、重叠生效（表 1、表 7、表 8、表 10、表 12 及二、三、四、七章）；关卡已达标时 Esc 视为结算；预警落点重叠改在预警结束时检查；表 12 步 3 补生存计时；删除 INITIAL_COINS、定 STOMP_BOUNCE=−10、帧常量单一来源；新增表 4-1 像素色板（23 色）。"),
]
for i, (ver, day, txt) in enumerate(REVISIONS):
    for tc, s in zip(rtrs[i + 1].findall(qn("w:tc")), (ver, day, txt)):
        set_tc_text(tc, s)
for tc, s in zip(rtrs[0].findall(qn("w:tc")), ("版本", "日期", "修订内容")):
    set_tc_text(tc, s)

keep_table_together(rev_tpl)
rev_cap = new_para_like(cap_tpl, "表 14 修订记录（v1.0 → v1.2）")
Paragraph(rev_cap, None).paragraph_format.keep_with_next = True
last_p = doc.paragraphs[-1]._p
# 文末若有 sectPr 之前追加
body = last_p.getparent()
sect = body.find(qn("w:sectPr"))
if sect is not None:
    sect.addprevious(rev_cap)
    sect.addprevious(rev_tpl)
else:
    last_p.addnext(rev_cap)
    rev_cap.addnext(rev_tpl)

doc.save(DST)
shutil.copyfile(DST, DESKTOP)
print("saved:", DST)
print("tables:", len(Document(DST).tables))
