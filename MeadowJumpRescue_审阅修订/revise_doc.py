# -*- coding: utf-8 -*-
"""从 v1.0 原件生成 v1.1 审阅修订稿；不修改原文件和任何源码。"""
import copy
import os
import sys

from docx import Document
from docx.oxml import OxmlElement
from docx.oxml.ns import qn
from docx.text.paragraph import Paragraph

SRC = r"C:\Users\Xcz\Desktop\《MeadowJumpRescue》改版需求说明书.docx"
OUT_DIR = r"C:\Users\Xcz\Desktop\java实训\MeadowJumpRescue_审阅修订"
DST = os.path.join(OUT_DIR, "《MeadowJumpRescue》改版需求说明书_v1.1修订稿.docx")

doc = Document(SRC)
T = list(doc.tables)  # 保留原始索引：0 封面信息 … 15 验收清单


# ---------------------------------------------------------------------------
# 基础工具
# ---------------------------------------------------------------------------
def _find_para(prefix: str) -> Paragraph:
    hits = [p for p in doc.paragraphs if p.text.startswith(prefix)]
    if len(hits) != 1:
        raise RuntimeError(f"paragraph prefix not unique: {prefix!r} -> {len(hits)}")
    return hits[0]


def _base_rpr(p: Paragraph):
    """优先取含中文的普通正文 run 的 rPr 作模板，避免拿到代码样式的 rPr。"""
    for r in p.runs:
        if any("\u4e00" <= c <= "\u9fff" for c in r.text) and r._r.rPr is not None:
            return copy.deepcopy(r._r.rPr)
    for r in p.runs:
        if r._r.rPr is not None:
            return copy.deepcopy(r._r.rPr)
    raise RuntimeError("no run properties template in paragraph: " + p.text[:30])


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
    """保留 pPr，按反引号拆分普通正文与行内代码，重建段落内容。"""
    if base_rpr is None:
        base_rpr = _base_rpr(p)
    for child in list(p._p):
        if child.tag != qn("w:pPr"):
            p._p.remove(child)
    parts = text.split("`")
    for i, part in enumerate(parts):
        if not part:
            continue
        if code and i % 2 == 1:
            p._p.append(_make_run(part, CODE_RPR))
        else:
            p._p.append(_make_run(part, base_rpr))


def set_text(prefix: str, text: str) -> None:
    p = _find_para(prefix)
    rebuild_para(p, text)


def new_para_like(template: Paragraph, text: str) -> OxmlElement:
    el = copy.deepcopy(template._p)
    par = Paragraph(el, template._parent)
    rebuild_para(par, text)
    return el


def add_after(anchor_el, elements):
    cur = anchor_el
    for el in elements:
        cur.addnext(el)
        cur = el
    return cur


def set_tc_text(tc, new_text: str) -> None:
    p_el = tc.find(qn("w:p"))
    if p_el is None:
        raise RuntimeError("tc has no paragraph")
    par = Paragraph(p_el, None)
    if par.text != new_text:
        rebuild_para(par, new_text, base_rpr=_base_rpr(par), code=False)
    # 本稿只改单段 cell；如有多余段落不应出现
    extra = tc.findall(qn("w:p"))
    if len(extra) != 1:
        raise RuntimeError("expected single-paragraph table cell: " + par.text[:30])


def set_cell(ti: int, ri: int, ci: int, new_text: str) -> None:
    tc = T[ti].cell(ri, ci)._tc
    set_tc_text(tc, new_text)


def clone_row(table, template_row_index: int):
    tbl = table._tbl
    tr = copy.deepcopy(tbl.tr_lst[template_row_index])
    tbl.append(tr)
    return len(tbl.tr_lst) - 1


# ---------------------------------------------------------------------------
# 1. 封面、摘要与范围
# ---------------------------------------------------------------------------
set_text("2026 年 12 月 22 日", "2026 年 12 月 23 日")
set_cell(0, 1, 1, "改版需求说明书（阶段三 · 修订稿）")
set_cell(0, 4, 1, "v1.1（2026-12-23 审阅修订稿，基于 v1.0；代码尚未改动）")

abstract_cell = T[1].cell(0, 0)
ap = abstract_cell.paragraphs
rebuild_para(
    ap[3],
    "关卡模式 5 关、每关 45–60 秒；目标为吃金币或踩死敌人；每关 3 ♥，达标后可主动结算，三星制共 15 ★。",
)
rebuild_para(
    ap[4],
    "控制器以 1/60 秒逻辑帧执行 10 步帧序；模式差异集中在 `GameMode`、`GameState`、`ContactPolicy` 与 `StageSpec`。",
)
rebuild_para(
    ap[5],
    "代码尚未改动；本版为 v1.1 审阅修订稿（基于 v1.0），数值均为设计基线，实施时集中在 `GameConfig` 与 `StageSpec` 配置。",
)

set_text(
    "本说明书覆盖玩法规则、数值基线、界面流转、模型变更、控制器时序与验收标准",
    "本说明书覆盖玩法规则、数值基线、界面流转、模型变更、控制器时序与验收标准，不含具体代码实现。文中数值均为设计基线，实施时集中在 `GameConfig` 与 `StageSpec` 中，真机试玩后可微调。截至本修订稿，改版代码尚未改动；类图与建模文档将在编码完成后同步补齐关卡模式相关章节。",
)

# ---------------------------------------------------------------------------
# 2. 模式设计
# ---------------------------------------------------------------------------
set_text(
    "限时模式以 30 秒为限",
    "限时模式以 30 秒为限，时间到即结算，按本局拾取的金币数记成绩，得分与是否新纪录一并显示，记录写入 `record-timed.txt`。金币每枚 +10 分，踩踏敌人每次 +10 分；得分仅作过程展示，不设通关分数线，记录只比较金币数。",
)
set_text(
    "生存模式初始 3 颗爱心",
    "生存模式初始 3 颗爱心，HUD 以 ♥ 显示。侧面或下方碰到敌人视为碰敌：立即失去 1 颗爱心；若仍有爱心，则回出生点复活（无额外延迟，金币与得分保留）并附带 1.5 秒无敌闪烁，不进入硬直。存活时间从开局起连续计时，复活与无敌期间照常累计；爱心耗尽即结束，按存活秒数记录最长成绩，金币作为副指标展示。从上方踩敌人头顶仍然安全，踩死 +10 并弹起。",
)
set_text(
    "无限模式既不倒计时也没有生命限制",
    "无限模式既不倒计时也没有生命限制，碰敌只击退并硬直 0.2 秒，随后获得 0.6 秒无敌；玩家可一直收集金币，只有按 Esc 才主动结算，记录最多金币，写入 `record-endless.txt`。",
)
set_text(
    "主菜单为四张模式卡片",
    "主菜单为四张模式卡片（限时、生存、无限、关卡），每张卡片写一句规则与该模式的最高记录；关卡卡片的最高记录显示为“★ x / 15 · 已解锁 n / 5”。键盘 ←/→ 选择、Enter 开始，也支持数字键 1/2/3/4 直接进入，以及鼠标点击卡片。选择前三种模式直接开局；选择关卡模式先进入选关页（见第三章）。",
)
set_text(
    "游戏中的 HUD",
    "游戏中的 HUD：左上显示模式名（关卡模式为“第 N 关 · 名称”），中部显示当前金币数，右侧按模式切换——限时显示“剩余 xx.x 秒”与进度条；生存显示 ♥♥♥ 与存活秒数；无限显示 ∞；关卡显示目标进度（如“金币 3/8”）、♥♥♥ 与倒计时。HUD 最右以小字显示该模式的最高记录；关卡进入“达标待结算”状态后在目标进度旁提示“已达标 · Enter 结算”。游戏中按 Esc 放弃本局并按模式返回主菜单或选关页；无限模式的 Esc 为主动结算。",
)
set_text(
    "结算页显示对应模式的结束语",
    "结算页显示对应模式的结束语（如“时间到！”“爱心用完啦”）、金币数、得分、存活时间（仅生存）以及是否新纪录；Enter 再来一局，Esc 返回主菜单（换模式），鼠标可点击对应按钮。界面按菜单、游戏、结算（关卡另有选关页、过关与失败浮层、总评页）划分状态，由界面层状态机管理，不进入模型层。",
)
set_text(
    "模式差异集中在两处",
    "模式差异集中在规则模型：`GameMode` 枚举保存显示名、一句描述、回合秒数、初始爱心数、记录标签等配置字段（无倒计时或无生命时相应值为 0）；`ContactPolicy` 三值枚举表示碰敌策略，分别为 `KNOCKBACK`（击退，限时与无限）、`DRAIN_RESPAWN`（扣心并回出生点，生存）、`DRAIN_IN_PLACE`（扣心并原地击退，关卡）。",
)
set_text(
    "GameState 由模式驱动",
    "`GameState` 由模式驱动，负责计时、扣心与结束判定，对外提供 `isTimeUp()`、`isOutOfLives()`、`isGameOver()`、`isTargetMet()` 等方法；控制器只在“碰敌处理”这一处读取 `ContactPolicy`，其余规则分支（倒计时是否推进、达标/失败判定等）统一委托给 `GameState`。渲染与界面层只按模式选择样式与文案。",
)

# ---------------------------------------------------------------------------
# 3. 关卡模式：结算规则、星级、界面
# ---------------------------------------------------------------------------
set_text(
    "每关 3 ♥：",
    "每关 3 ♥：碰敌原地扣 1 ♥、击退 18px 并硬直 0.2 秒、随后 1.5 秒无敌闪烁，不传回出生点；爱心不跨关累计、每关重置；",
)
set_text(
    "达成目标即过关并立即解锁下一关",
    "达成目标后进入“达标待结算”状态，不立即强制结束：玩家可随时按 Enter 主动结算过关并立即解锁下一关，也可继续收集金币、踩敌以争取更高星级；达标后继续游戏期间 ♥ 归零仍判本关失败。时限耗尽时若已达标则自动过关，未达标则失败；失败可重试本关，不扣进度；",
)
set_text(
    "同一帧内目标达成与时间耗尽",
    "同一帧内目标达成与 ♥ 归零或时间耗尽同时发生时，按目标达成处理并直接过关结算，不判失败；",
)
set_text(
    "5 关全部通过进入总评",
    "5 关全部通过进入总评：累计金币、累计用时、总星数（满分 15 ★）与各关最佳成绩。累计金币为五关各自历史最多金币之和，累计用时为五关各自最快用时之和，总星数为各关最高星级之和；三项各自取最优，不要求来自同一局。",
)
set_text(
    "三项同时满足即为三星",
    "三项同时满足即为三星；“过关时”与“本局金币数”均以结算瞬间为准（主动按 Enter 结算或时限耗尽自动过关）。例如第 1 关目标 6 枚、时限 45 秒：结算时剩余 ≥ 18 秒且金币 ≥ 8 枚，评为三星。各关金币星门槛 `coinStarMin` 建议依次为 8、10、6、12、14 枚（第 3 关为独立建议值，其余为金币目标 + 2 枚），关卡金币总投放量至少为 `coinStarMin` + 2 枚（见表 6-1）。每关记录历史最高星级、最多金币与最快用时，三者独立刷新；五关满星 15 ★。",
)
set_text(
    "图 1 关卡模式流程",
    "图 1 关卡模式简化流程：达到过关条件进入过关结算并解锁下一关；失败可无成本重试本关，也可返回选关页。",
)
set_text(
    "选关页：",
    "选关页：5 个关卡节点，显示编号、名称、目标、★ 评价、历史最多金币与最佳用时；未解锁关卡上锁灰显，不可进入；←/→ 选择已解锁关卡，Enter 开始，Esc 返回主菜单；鼠标点击已解锁节点可直接开始。",
)
set_text(
    "过关浮层：",
    "过关浮层：★ 评价、本局金币数、用时；Enter 进入下一关（第 5 关进入总评），R 重试，Esc 返回选关页；三个操作同时提供可点击按钮。",
)
set_text(
    "失败浮层：",
    "失败浮层：仅“重试本关”与“返回选关”两个选项；Enter/R 重试本关，Esc 返回选关，鼠标点击按钮同效。",
)
set_text(
    "总评页：",
    "总评页：累计金币、累计用时、总星级（x / 15）与各关最佳一览；Enter 返回选关页，Esc 返回主菜单，鼠标可点击对应按钮。",
)

# ---------------------------------------------------------------------------
# 4. 玩家、场景与障碍；帧序与判定口径
# ---------------------------------------------------------------------------
set_text(
    "全部造型由代码点阵绘制",
    "全部造型由代码点阵绘制（字符点阵 + 逐格填充），不引入图片素材；配色沿用从参考图提取的 16 色板，16 个色值须作为常量集中列在 `PlayerArt` / `GameRenderer` 中，并于实现后以色板截图入档。换皮本身不改变碰撞盒、物理与既有判定测试；冲刺、下潜等玩法改动另按第五章执行。",
)
set_text(
    "“按模式处理”指：",
    "“按模式处理”指：限时与无限模式原地击退 18px、硬直 0.2 秒，随后获得 0.6 秒无敌；生存模式扣 1 颗爱心并回出生点复活（1.5 秒无敌，见二（二））；关卡模式原地扣 1 颗爱心并击退 18px、硬直 0.2 秒，随后 1.5 秒无敌。石球的接触在任何模式下都不扣血、不计碰敌；无敌期间跳过与敌人、石球的全部判定。详细口径见三（二）与二（一）。",
)
set_text(
    "踩踏判定：",
    "踩踏判定：玩家下落（vy > 0）、上一帧脚底 y ≤ 敌人顶部 y、当前帧发生相交，且该敌人可被踩；不满足则计入“接触”。同一帧最多踩死一只，踩中首只后 vy 已改为向上弹起，其余仍相交的敌人按接触处理；",
)
set_text(
    "出场预警：",
    "出场预警：新障碍出现前 0.6 秒（36 帧）在落点闪烁标记（复用 `Enemy.spawned`），预警期间不参与碰撞；预警中的障碍计入同屏上限；",
)
set_text(
    "无敌帧：",
    "无敌帧：生存/关卡受伤后 1.5 秒（90 帧）内跳过与敌人、石球的全部判定——既不受伤，也不触发踩踏、击杀、计分或被石球推开；金币照常拾取，期间角色闪烁。限时/无限被击退后另有 0.6 秒（36 帧）无敌，规则相同。",
)

# 在“无敌帧”之后补两条边界口径（沿用同样的项目符号样式）
p_invincible = _find_para("无敌帧：")
extra_bullets_43 = [
    "预警落点冲突：预警结束正式入场时，若敌人碰撞盒与玩家相交，则取消本次生成并归还配额；被取消的预警敌人随即移出同屏计数。",
    "同帧多目标与缩壳：同一帧只结算最先命中的一只可踩敌人，其余仍相交的敌人按接触处理。乌龟被踩中的当帧立即 +10、计入踩死数并弹起；缩壳 0.25s 仅播放死亡动画，期间不再参与碰撞、不再计分，也不占同屏上限。",
]
add_after(p_invincible._p, [new_para_like(p_invincible, s) for s in extra_bullets_43])

set_text(
    "game-loop 线程：",
    "game-loop 线程：唯一允许修改 `GameState` 的线程；逻辑帧固定为 1/60s（≈16.67ms），用纳秒累加器补帧并结转不足一帧的余量，单次最多连补 3 帧，超过 3 帧的欠账直接丢弃以防卡顿后的连锁补帧。所有倒计时、状态计时和成绩计时均以逻辑时间为准。",
)

p_restart = _find_para("结束与重开：")
new_timer_bullet = new_para_like(
    p_restart,
    "计时与纪录：关卡用时与 HUD 秒数保留 1 位小数（四舍五入），生存存活时间以整秒向下取整；任何记录只在严格优于历史值时刷新并显示“新纪录”（更多金币、更高星、更快用时或更长存活），相等不算；无历史记录时首局成绩即建档。",
)
p_restart._p.addnext(new_timer_bullet)

set_text(
    "踩踏：玩家 vy > 0",
    "踩踏：玩家 vy > 0，且 prevY + height ≤ 敌人 y，且当前帧与敌人相交，且敌人可被踩；第一次踩踏命中后 vy 改为向上弹起（同一帧最多踩死一只，其余仍相交的敌人按接触处理）；",
)
set_text(
    "击退与无敌：",
    "击退与硬直：限时、无限与关卡模式的碰敌处理中，玩家向远离敌人水平中心的方向一次性位移 18px（水平中心重合时取玩家当前朝向的反方向），并硬直 12 帧；硬直期间忽略移动、跳跃、冲刺与下潜输入，水平速度清零，重力照常生效。生存模式改为立即回出生点复活，不进入硬直。",
)
p_knock = _find_para("击退与硬直：")
new_invincible_bullet = new_para_like(
    p_knock,
    "无敌：生存/关卡受伤后 90 帧（1.5s）；限时/无限被击退后 36 帧（0.6s）。无敌期间跳过与敌人、石球的全部判定：不受伤、不触发踩踏击杀或计分，也不被石球推开；金币照常拾取，角色闪烁。",
)
p_knock._p.addnext(new_invincible_bullet)

set_text(
    "结束判定：",
    "结束判定：每种模式只允许结算一次（结果闩锁）；限时看时间耗尽，生存看爱心归零，无限只在收到主动结束请求时结算；关卡中先登记“达标”状态，已达标时收到结算请求（Enter）或时限耗尽即过关并立即解锁下一关，未达标时 ♥ 归零或时限耗尽即失败；同一帧达标与失败条件同时触发时达标优先。过关后进入过关浮层，由关卡流程写入进度并切换下一关。",
)

# ---------------------------------------------------------------------------
# 5. 表格修订
# ---------------------------------------------------------------------------
# 表 1 四种模式的规则对照
set_cell(2, 3, 1, "击退 18px + 硬直 0.2s，随后 0.6s 无敌；不死亡、不扣分")
set_cell(2, 3, 2, "立即失去 1 颗爱心并回出生点复活，1.5s 无敌闪烁；不进入硬直")
set_cell(2, 3, 3, "同限时：击退 + 硬直 + 0.6s 无敌")
set_cell(2, 3, 4, "原地扣 1 ♥、击退 18px + 硬直 0.2s、1.5s 无敌，不传回出生点")
set_cell(2, 5, 4, "达标后可主动结算；♥ 归零失败；时限到已达标自动过关、未达标失败")
set_cell(2, 6, 4, "每关最高★、最多金币与最快用时；总星数满分 15 ★")

# 表 2 关卡一览
set_cell(3, 0, 4, "敌人配额 / 石球")
set_cell(3, 5, 4, "蝙蝠×2、乌龟×2、史莱姆×2、刺猬×2、石球×1；速度 ×1.2")

# 表 3 每关星级判定
set_cell(4, 2, 1, "结算过关时剩余时间不少于时限的 40%")
set_cell(
    4,
    3,
    1,
    "结算过关时，本局金币数达到该关的 coinStarMin；金币关为“目标枚数 + 2”，第 3 关（踩怪关）为 6 枚",
)

# 表 4 像素美术规格（采用泥土行窗口底边裁切 4px 的方案，保留 GROUND_TOP=540）
set_cell(5, 3, 1, "顶部 y=540，可见高 60px")
set_cell(
    5,
    3,
    2,
    "1 行草方块（32px，540–572）+ 1 行泥土块（只显示 572–600 的 28px，余下 4px 裁在窗口外）；800 宽正好 25 块整",
)

# 表 5 障碍行为与交互
set_cell(
    6,
    2,
    3,
    "命中当帧 +10、计入踩死数并弹起；缩壳约 0.25s 后碎裂消失，缩壳期间不再参与碰撞、不再计分",
)
set_cell(6, 3, 2, "受重力；无水平位移，原地约每 1.2–1.6s 起跳一次（vy=−11）；落地压扁 2 帧")
set_cell(6, 5, 2, "场地内四边反弹；无视平台，不与敌人交互")

# 表 6 各模式障碍生成参数
set_cell(7, 0, 1, "障碍权重 / 配额（蝙蝠/乌龟/史莱姆/刺猬）")
set_cell(7, 3, 2, "8s 起步，每 4s 减 1s，下限 2s")
set_cell(7, 4, 1, "按关卡固定配额（见表 6-1）")
set_cell(7, 4, 2, "见表 6-1")
set_cell(7, 4, 3, "见表 6-1")
set_cell(7, 4, 4, "见表 6-1")

# 表 7 键位表
set_cell(
    8,
    5,
    1,
    "游戏中：限时/生存放弃本局并返回主菜单（不写记录）；无限主动结算；关卡放弃本局并返回选关页（不计进度）",
)
set_cell(8, 6, 1, "确认；关卡达标待结算时按 Enter 结算；过关浮层 Enter 进下一关、R 重试；失败浮层 Enter/R 重试；结算页 Enter 再来一局")

# 表 8 数值基线
set_cell(9, 4, 2, "世界 800×600；逻辑帧 1/60s；地面顶 y=540（草方块 32px + 泥土可见 28px）")
set_cell(
    9,
    6,
    1,
    "硬直 12 帧（0.2s）；击退 18px；无敌：生存/关卡 90 帧（1.5s），限时/无限 36 帧（0.6s）",
)
set_cell(9, 6, 2, "无敌期间角色闪烁，并跳过敌人与石球的全部判定")
set_cell(9, 7, 1, "预警 36 帧（0.6s）；敌人寿命 900 帧（15s）")
set_cell(9, 8, 1, "限时 1800 帧（30s）；生存 3 ♥；关卡每关 3 ♥")

# 表 9 新增类与职责
set_cell(
    10,
    4,
    1,
    "单关参数：编号、名称、布局 id、目标类型与数量、时限、♥ 数、金币星门槛 coinStarMin 与金币总投放、敌人配额、刷怪间隔与同屏上限、速度系数",
)
set_cell(10, 6, 1, "已解锁进度、每关最高星、最多金币与最快用时；isUnlocked / starsOf / recordClear")
set_cell(10, 10, 1, "固定 1/60s 循环线程、输入采集、碰撞与踩踏判定、结束判定与快照发布")

# 表 10 已有类的改动
set_cell(
    11,
    1,
    1,
    "ROUND_SECONDS 由 45 改为 30；删除 TARGET_SCORE、STING_POINTS、STING_COOLDOWN_FRAMES；新增 SPRINT_SPEED=7、FAST_FALL_SPEED=12、STOMP_BOUNCE、INVINCIBLE_FRAMES=90、KNOCKBACK_STUN_FRAMES=12、KNOCKBACK_IFRAME_FRAMES=36、INITIAL_COINS；写死的 6 块平台拆成 3 套布局；逻辑步长由 FRAME_MS=16 改为 1/60s（16_666_667ns）",
)
set_cell(
    11,
    2,
    1,
    "构造改为 (GameMode, StageSpec)；isWon() 由 isStageCleared() / isFailed() 取代；tick() 驱动逻辑计时：限时与关卡推进倒计时，生存累计 elapsedMs（含复活与无敌期），无限不计时；新增 stomp(Enemy)、getRemainingMs()、getElapsedMs()、isTargetMet() 与主动结算入口；reset() 按模式恢复",
)

# 表 11 存档文件一览
set_cell(12, 1, 1, "限时模式最多金币（枚）")
set_cell(12, 2, 1, "生存模式最长存活秒数（整秒）")
set_cell(12, 3, 1, "无限模式最多金币（枚）")
set_cell(12, 4, 1, "已解锁进度；每关最高星、历史最多金币、最快用时（0.1s）")

# 表 12 每帧固定执行顺序
set_cell(
    14,
    2,
    2,
    "取出队列全部对象，逐个校验同屏上限（含预警中）后加入精灵列表；新障碍标记未正式出场并进入 0.6s（36 帧）落点预警；超限丢弃；入场落点与玩家重叠时取消生成",
)
set_cell(
    14,
    3,
    2,
    "移除上一帧标记为死亡的精灵；逻辑时钟推进 1 帧（1/60s）；仅限时与关卡推进倒计时；取一次当前时刻",
)
set_cell(
    14,
    4,
    2,
    "若硬直中或已结算则跳过玩家输入；否则左右互斥定水平速度（走 5 / 冲刺 7），跳跃边沿触发起跳，按住下潜把 vy 提到至少 12",
)
set_cell(14, 4, 3, "在物理更新前写入速度，由 update 统一积分；硬直期间输入无效")
set_cell(
    14,
    7,
    2,
    "先金币；再敌人（玩家无敌时整段跳过，否则按踩踏或接触处理）；再石球（无敌时跳过）；预警中的障碍与已标记死亡的精灵不参与",
)
set_cell(
    14,
    8,
    2,
    "敌人超过寿命标记死亡；对上一帧已存在的预警、无敌、硬直、受击闪烁各减 1 帧；本帧新生效的状态从下一帧起才递减",
)
set_cell(14, 8, 3, "保证刚生效的状态完整持续约定帧数")
set_cell(
    14,
    9,
    2,
    "已结算则跳过；限时：时间耗尽结算；生存：爱心归零结算；无限：仅在收到主动结束请求时结算；关卡：已达标时收到结算请求或时限耗尽→过关，未达标时 ♥ 归零或时限耗尽→失败（同帧达标与失败同时触发时达标优先）",
)
set_cell(14, 9, 3, "目标达成优先于同帧失败；过关后由关卡流程解锁并弹层")

# 表 13 功能验收清单
set_cell(
    15,
    5,
    2,
    "5 关可逐关通关：达标进入“达标待结算”，按 Enter 主动结算过关并解锁下一关（时限耗尽已达标则自动过关）；继续冒险时 ♥ 归零失败；失败可重试；关闭后重开进度仍在（progress-levels.txt）",
)
set_cell(
    15,
    6,
    2,
    "星级判定符合表 3，金币星可达；每关记录最高星、最多金币与最快用时；全通后总评显示累计金币、累计用时与总星数",
)
set_cell(
    15,
    7,
    2,
    "四类生物障碍行为符合表 5：蝙蝠/乌龟/史莱姆可踩，刺猬不可踩，石球只推开；出场前 0.6 秒有落点预警；无敌期间不触发踩踏与计分",
)
new_acceptance = [
    (
        "A9",
        "计时与边界",
        "逻辑帧固定 1/60s；无敌、硬直、预警、寿命按表 8 帧数生效；硬直期间输入无效；限时/无限被击退后 36 帧内不会连续受击；同帧多目标只踩一只；乌龟缩壳期间不重复计分",
    ),
    (
        "A10",
        "进度与重开",
        "重打已通关卡不清空解锁与历史最优；更差成绩不覆盖；反复进出、重开 20 次后无生成线程泄漏，旧局队列不会串入新局",
    ),
    (
        "A11",
        "放弃与结算",
        "限时/生存游戏中按 Esc 不写记录；无限按 Esc 结算；各浮层与总评页的 Enter、Esc、鼠标行为符合第二章与键位表",
    ),
]
for vals in new_acceptance:
    ri = clone_row(T[15], 1)
    for ci, val in enumerate(vals):
        set_cell(15, ri, ci, val)

# ---------------------------------------------------------------------------
# 6. 存档、测试范围、未纳入项、待调数值
# ---------------------------------------------------------------------------
set_text(
    "关卡进度文件为多行文本",
    "关卡进度文件为多行文本，首行为格式版本，其后为解锁进度与每关一行最佳记录（关号 最高星数 历史最多金币 最快用时秒），如下所示：",
)

# 在代码块（T[13]）之后插一段各字段口径
p_after_code = _find_para("沿用 HighScoreStore 的坏档口径")
progress_note = "字段口径：`unlocked` 为已解锁的最大关号（1–5；初始 1，通关第 N 关后至少为 N+1，封顶 5）；每关星数取历史最大、金币取历史最多、用时取历史最短，三项独立刷新，仅严格更优时覆盖。成绩只在过关结算时写入；写入先落同目录临时文件再原子替换，失败时保留旧档并提示。"
T[13]._tbl.addnext(new_para_like(p_after_code, progress_note))

set_text(
    "沿用 HighScoreStore 的坏档口径",
    "沿用 `HighScoreStore` 的坏档口径：解析失败或字段越界（星数不在 0–3、关号不在 1–5、用时为负等）时，把文件改名为 `.corrupt` 隔离并提示玩家，不阻断启动，用默认进度继续运行。",
)
set_text(
    "阶段二已有的 35 项测试全部保留并通过",
    "阶段二已有测试按“保留 / 改写 / 删除”三类给出清单：与本次改动无关的用例（如 `BoundsTest`、`HighScoreStoreTest` 中既有行为）保留并通过；依赖被删除或改写的 API 与规则的用例（如 `GameStateTest` 中围绕 `ROUND_SECONDS=45`、`TARGET_SCORE`、`isWon()`、`Behaviour` 的断言）按新规则改写或删除，不要求原样保留。新增测试覆盖：`GameModeTest`（四模式字段与碰敌策略）、`StageSpecTest` / `LevelCatalogTest`（5 关表、表 6-1 参数与 3 套布局）、`LevelProgressTest`（三星判定、解锁、最优记录、坏档隔离）、`PlatformsTest`（单向平台四条件）、`GameControllerTest`（无界面跑帧：限时 1800 帧结束、生存扣心到 0、无限不自动结束、拾币计数、踩踏得分、关卡达标主动结算、超时自动过关、达标后 ♥ 归零失败）。另补边界测试：金币星可达、无敌期间不踩踏、限时/无限连续击退保护、乌龟缩壳不重复计分、存档只被更优成绩覆盖。为让 `GameControllerTest` 可重复，构造时注入逻辑时钟与随机种子。`mvn test` 全部通过为验收前提，之后用 `mvn exec:java` 走一遍“选模式 → 一局 → 结算 → 记录落盘 → 再来一局”的手动闭环。",
)
set_text(
    "屏震、分数飘字、拾取与踩踏粒子反馈；",
    "屏震、分数飘字；粒子只保留既有 `Particle` 的快照 / 更新通道，不新增拾取与踩踏粒子反馈；",
)
set_text(
    "表 6 的初始生成参数",
    "表 6 与表 6-1 的初始生成参数、无限模式刷怪间隔曲线、各关敌人配额与间隔、金币总投放、速度系数、击退保护与硬直手感、`coinStarMin` 等均为建议基线（表 6-1、金币投放规则与无限间隔曲线为 v1.1 新增），均需在编码后真机试玩时微调，调整入口统一为 `GameConfig` 与 `StageSpec`。编码完成后需在《阶段二 数据建模文档》中补齐关卡模式的新增类图、关系清单与流程说明，并把本说明书中的规则口径同步进测试用例。",
)

# ---------------------------------------------------------------------------
# 7. 在表 6 后插入表 6-1 及两段说明（放在所有原表修改完成之后）
# ---------------------------------------------------------------------------
orig_t6 = T[7]
WIDTHS = [1500, 2200, 850, 850, 850, 750, 1000, 1026]
assert sum(WIDTHS) == 9026
LEVEL_ROWS = [
    ["关卡", "敌人配额（共几只）", "同屏上限", "刷怪间隔", "速度系数", "石球数", "金币总投放（枚）", "金币星门槛"],
    ["1 草坪启程", "乌龟×2（共 2）", "2", "8s", "1.00", "0", "10", "8"],
    ["2 夜空蝠影", "蝙蝠×3、乌龟×1（共 4）", "3", "6s", "1.00", "0", "12", "10"],
    ["3 黏黏草地", "史莱姆×3、乌龟×2（共 5）", "4", "5s", "1.00", "0", "8", "6"],
    ["4 荆棘通道", "刺猬×2（共 2）", "2", "8s", "1.00", "1", "14", "12"],
    [
        "5 终章冲刺",
        "蝙蝠×2、乌龟×2、史莱姆×2、刺猬×2（共 8）",
        "6",
        "4s",
        "1.20",
        "1",
        "16",
        "14",
    ],
]

new_tbl = copy.deepcopy(orig_t6._tbl)
# 原表 6 为 1 行表头 + 4 行模式；表 6-1 需要 1 行表头 + 5 行关卡，先补一行。
new_tbl.append(copy.deepcopy(new_tbl.findall(qn("w:tr"))[-1]))
grid = new_tbl.find(qn("w:tblGrid"))
for gc in list(grid):
    grid.remove(gc)
for w in WIDTHS:
    gc = OxmlElement("w:gridCol")
    gc.set(qn("w:w"), str(w))
    grid.append(gc)

for ri, tr in enumerate(new_tbl.findall(qn("w:tr"))):
    while len(tr.findall(qn("w:tc"))) < 8:
        tr.append(copy.deepcopy(tr.findall(qn("w:tc"))[-1]))
    tcs = tr.findall(qn("w:tc"))
    assert len(tcs) == 8
    for ci, (tc, w) in enumerate(zip(tcs, WIDTHS)):
        tc.tcPr.tcW.set(qn("w:w"), str(w))
        tc.tcPr.tcW.set(qn("w:type"), "dxa")
        set_tc_text(tc, LEVEL_ROWS[ri][ci])

cap_template = _find_para("表 6 各模式障碍生成参数")
body_template = _find_para("本说明书覆盖玩法规则")
cap_el = new_para_like(cap_template, "表 6-1 关卡逐关参数（v1.1 建议基线，待试玩确认）")
note1_el = new_para_like(
    body_template,
    "关卡出怪：开局立即正式入场 1 只；之后每经过一个刷怪间隔，在未超过同屏上限时从尚未用尽的配额中随机生成 1 只（预警中的敌人计入上限，间隔与上限见表 6-1）。已出场即消耗配额，被击杀或到寿命都不再补足；敌人寿命默认沿用 15s。速度系数只乘敌人的水平移动速度，不影响玩家、跳跃初速度、刷新间隔或计分。",
)
note2_el = new_para_like(
    body_template,
    "金币生成：限时、生存、无限沿用阶段二随机金币生成器（`COIN_SPAWN_MS=3500`、`MAX_COINS=12`，金币无寿命）；关卡模式不启用随机金币生成器，改由 `LevelCatalog` 按布局的固定点位摆放本关全部金币，开局即可见、不消失，数量见表 6-1 且满足“金币总投放 ≥ `coinStarMin` + 2”。金币不可被敌人或石球销毁。",
)
add_after(orig_t6._tbl, [cap_el, new_tbl, note1_el, note2_el])

# ---------------------------------------------------------------------------
# 保存并做最小自检
# ---------------------------------------------------------------------------
os.makedirs(OUT_DIR, exist_ok=True)
doc.save(DST)

check = Document(DST)
print("saved:", DST)
print("paragraphs:", len(check.paragraphs), "tables:", len(check.tables))
print("v1.1 in cover:", check.tables[0].cell(4, 1).text)
print("new table caption present:", any(p.text.startswith("表 6-1") for p in check.paragraphs))
print("acceptance rows:", len(check.tables[-1].rows))
