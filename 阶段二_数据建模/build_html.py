# -*- coding: utf-8 -*-
"""生成《阶段二 数据建模文档》的 HTML（精简单页交付版，供 html→docx 转换）。

精简原则：保留 6 张 UML 类图 / 类关系图、15 类清单、22 条类关系清单、测试与验收数据、
关键设计要点、绘图流程与工具记录；删去 Mermaid 源码附录（另存于「UML源码/」目录）、
合并重复的测试表与验收表、压缩各节长段与重复说明。
"""
import html
import os

BASE = os.path.dirname(os.path.abspath(__file__))

figures = [
    ("图1_精灵抽象与继承体系类图", "图1　精灵抽象与继承体系类图", 330),
    ("图2_游戏对象类图", "图2　游戏对象（Coin / Ball / Particle）与 Bounds 类图", 540),
    ("图3_规则容器与配置类图", "图3　规则容器 GameState 与配置 GameConfig 类图", 500),
    ("图4_生成器与生成规则类图", "图4　生成器与生成规则类图", 540),
    ("图5_存档类图", "图5　最高分存档类图", 430),
    ("图6_模型层类关系图", "图6　模型层类关系图（含多重性）", 530),
]

CSS = """
body { font-family: "宋体", SimSun, serif; font-size: 11pt; color: #1F2937; line-height: 1.55; }
h1 { font-family: "微软雅黑", "Microsoft YaHei", sans-serif; font-size: 20pt; color: #1F3864; text-align: center; margin: 6pt 0 4pt 0; }
.subtitle { font-family: "微软雅黑", "Microsoft YaHei", sans-serif; font-size: 12pt; color: #2F5597; text-align: center; text-indent: 0; margin: 0 0 10pt 0; }
h2 { font-family: "微软雅黑", "Microsoft YaHei", sans-serif; font-size: 14pt; color: #1F4E79; margin: 12pt 0 5pt 0; padding-bottom: 3pt; border-bottom: 1.5pt solid #2F5597; }
h3 { font-family: "微软雅黑", "Microsoft YaHei", sans-serif; font-size: 11.5pt; color: #2F5597; margin: 8pt 0 3pt 0; }
p { text-indent: 2em; margin: 4pt 0; }
p.noindent { text-indent: 0; }
ul, ol { margin: 3pt 0 3pt 0; }
li { margin: 2pt 0; }
table { border-collapse: collapse; width: 100%; font-family: "微软雅黑", "Microsoft YaHei", sans-serif; font-size: 9pt; margin: 5pt 0 8pt 0; }
th { background-color: #DCE6F1; color: #1F3864; border: 0.75pt solid #8EA9DB; padding: 3pt 4pt; text-align: center; font-weight: bold; }
td { border: 0.75pt solid #8EA9DB; padding: 3pt 4pt; vertical-align: top; }
td.c { text-align: center; }
.caption { font-family: "微软雅黑", "Microsoft YaHei", sans-serif; font-size: 10pt; color: #333333; text-align: center; text-indent: 0; margin: 3pt 0 8pt 0; }
.figure { text-align: center; text-indent: 0; margin: 6pt 0 2pt 0; }
pre { font-family: "Consolas", "Courier New", monospace; font-size: 8.5pt; background-color: #F5F7FA; border: 0.75pt solid #C9D6EA; padding: 6pt 8pt; line-height: 1.35; white-space: pre-wrap; margin: 4pt 0 8pt 0; }
.code { font-family: "Consolas", "Courier New", monospace; font-size: 9.5pt; }
.small { font-size: 10pt; color: #333333; }
.kv { width: 100%; font-size: 10pt; }
.kv td { text-align: center; }
.kv .k { background-color: #EAF1FB; font-weight: bold; color: #1F3864; width: 14%; }
"""


def table(headers, rows, widths=None, center_cols=()):
    out = ["<table>", "<tr>"]
    for i, h in enumerate(headers):
        w = f' width="{widths[i]}%"' if widths else ""
        out.append(f"<th{w}>{html.escape(h)}</th>")
    out.append("</tr>")
    for r in rows:
        out.append("<tr>")
        for i, cell in enumerate(r):
            cls = ' class="c"' if i in center_cols else ""
            out.append(f"<td{cls}>{cell}</td>")
        out.append("</tr>")
    out.append("</table>")
    return "\n".join(out)


def fig(idx):
    name, caption, w = figures[idx]
    return (f'<p class="figure"><img src="图片/{name}.png" width="{w}"></p>\n'
            f'<p class="caption">{caption}</p>')


parts = []
A = parts.append

A(f"""<!DOCTYPE html>
<html lang="zh-CN">
<head><meta charset="utf-8"><title>阶段二 数据建模文档</title><style>{CSS}</style></head>
<body>

<h1>《面向对象程序设计》课程设计 · 第一次任务</h1>
<p class="subtitle">阶段二　数据建模文档——从 PlayerState 到游戏对象体系（mygame.model）</p>

<table class="kv">
<tr>
  <td class="k">姓　名</td><td>***</td>
  <td class="k">学　号</td><td>***</td>
  <td class="k">班　级</td><td>软件工程252班</td>
</tr>
<tr>
  <td class="k">小组名称</td><td>不编译不会队</td>
  <td class="k">完成阶段</td><td>任务一 · 阶段二（建模）</td>
  <td class="k">日　期</td><td>2026.12.22</td>
</tr>
</table>

<h2>一、阶段概述</h2>
<p>本阶段对应指导文档阶段二“建模：从 PlayerState 到游戏对象体系”。阶段一只有一个方块，状态都写在 PlayerState 中；阶段二在 <span class="code">mygame.model</span> 新增 15 个类，把“单个方块的状态”扩展为完整游戏对象体系与统一规则容器 GameState，为阶段三控制器、阶段四渲染分层提供稳定数据模型。阶段一基线类原样保留，每步均可编译并通过测试。</p>
<ul>
<li><b>模型层零 Swing / AWT 依赖：</b>碰撞盒用 record 重写，颜色用 int 的 RGB 值表示；精灵只保存状态与行为，不含 draw 方法，规则可在无窗口环境下测试。</li>
<li><b>常量单一来源、值对象不可变：</b>世界尺寸、重力、速度、分数、时限等集中在 GameConfig；Bounds 与 GameConfig.Platform 均为不可变 record。</li>
<li><b>继承 / 组合 / 聚合分工明确：</b>is-a 用继承（各精灵 → Sprite），同生命周期部分用组合，可独立存在用聚合。</li>
<li><b>并发安全：</b>精灵列表用 CopyOnWriteArrayList，计分加锁，生命 / 时间 / 结果用 volatile，金币计数用 AtomicInteger，结果结算用闩锁保证只通知一次。</li>
</ul>

<p><b>阶段成果：</b>常量与值对象 GameConfig、Bounds（含 Platform 记录）；精灵 7 类 Sprite、AnimatedSprite、Player、Enemy、Coin、Ball、Particle；规则容器 GameState；生成器与规则 EnemySpawner、BonusCoinSpawner、PearlSpawnRule；存档 HighScoreStore、InvalidSaveFileException；3 个测试类 30 项（连阶段一 5 项共 35 项全过）；阶段一基线保留。</p>

<h2>二、工程结构与实现结果</h2>
<h3>2.1 工程目录结构</h3>
<pre>第一次任务_阶段二_建模/   （基于阶段一，旧类与旧测试保留）
├─ pom.xml、logs/
├─ src/main/java/mygame/     GameWindow、GameScreen、PlayerState
│  ├─ GameLogger、CrashHandler        （阶段一基线）
│  └─ model/                 阶段二新增 15 个类
│     ├─ GameConfig.java      常量 + 嵌套 Platform 记录
│     ├─ Bounds.java          不可变碰撞盒
│     ├─ Sprite.java          抽象精灵基类
│     ├─ AnimatedSprite.java  抽象帧动画精灵
│     ├─ Player.java          玩家
│     ├─ Enemy.java           敌人（含枚举 Behaviour）
│     ├─ Coin.java / Ball.java / Particle.java
│     ├─ GameState.java       规则容器
│     ├─ EnemySpawner.java    敌人生成器线程（Runnable）
│     ├─ BonusCoinSpawner.java  金币生成器线程（Runnable）
│     ├─ PearlSpawnRule.java  随机金币规则（可注入种子）
│     ├─ HighScoreStore.java  最高分存档、坏档隔离
│     └─ InvalidSaveFileException.java  受检异常
└─ src/test/java/mygame/      PlayerStateTest（5 项）
   └─ model/   BoundsTest（9 项）、GameStateTest（13 项）、
               HighScoreStoreTest（8 项）</pre>

<h3>2.2 类清单与职责</h3>
""")

A(table(
    ["序号", "类名", "类型", "核心职责", "关键成员（节选）"],
    [
        ["1", "GameConfig", "final 类", "全部数值常量的唯一来源；定义平台列表", "WORLD_WIDTH、GRAVITY、TARGET_SCORE、PLATFORMS、嵌套 record Platform"],
        ["2", "Bounds", "record", "不可变碰撞盒，替代图形库矩形", "x、y、width、height；intersects()、contains()"],
        ["3", "Sprite", "抽象类", "所有精灵的抽象基类：位置、速度、尺寸、存活、落地", "x、y、vx、vy、alive、onGround；update()、move()、bounds()、placeAt()"],
        ["4", "AnimatedSprite", "抽象类", "帧动画状态：只回答“当前第几帧”", "frameCount、frame、ticksPerFrame；advanceAnimation()、getFrame()"],
        ["5", "Player", "类", "玩家：每帧推进、跳跃、朝向、受击闪烁", "WIDTH、HEIGHT、speed、facingLeft；jump()、hit()、flashAlpha()"],
        ["6", "Enemy", "类", "敌人：追击与巡逻两种行为；颜色用 int 表示", "SIZE、speed、baseSpeed、tint、Behaviour 枚举；aimAt()、reset()"],
        ["7", "Coin", "类", "金币：静止，可被高亮或收集", "SIZE、自增 id、highlighted；setHighlighted()"],
        ["8", "Ball", "类", "石球：场地内反弹，被玩家推开", "SIZE、tint；bounceInside()、bounceAwayFrom()、warningLightOn()"],
        ["9", "Particle", "类", "粒子：重力 + 阻力 + 寿命，耗尽后请求移除", "SIZE、MAX_FALL、tint；lifeRatio()"],
        ["10", "GameState", "类", "规则容器：精灵列表、分数、生命、倒计时、胜负、重置、边界约束", "sprites、score、lives、timeLeft、roundOver；collectPearl()、tick()、finishRound()"],
        ["11", "EnemySpawner", "线程类", "敌人生成器线程（实现 Runnable）：定时造敌入队，每 3 只出 1 只巡逻怪", "queue、liveEnemyCount、maxEnemies、intervalMs；makeEnemy()"],
        ["12", "BonusCoinSpawner", "线程类", "奖励金币生成器线程（实现 Runnable）：在随机平台上补金币", "queue、liveCoinCount、maxCoins；makeCoin()"],
        ["13", "PearlSpawnRule", "类", "随机撒币规则：可注入随机种子以复现测试", "MARGIN、Random；nextPearl()"],
        ["14", "HighScoreStore", "类", "最高分存档：解析校验、读写、坏档隔离、通知注入", "MAGIC、file、notifier；parse()、load()、loadOrFresh()、saveQuietly()"],
        ["15", "InvalidSaveFile<br>Exception", "异常类", "存档格式非法时抛出的受检异常", "两个构造器"],
    ],
    widths=[8, 23, 11, 29, 29], center_cols=(0, 2)))

A("""
<h3>2.3 测试与验收结果</h3>
<p>执行 <span class="code">mvn test</span>：4 个测试类共 35 项全部通过（Failures 0、Errors 0、Skipped 0），全部为 headless 测试，不创建任何窗口。</p>
""")

A(table(
    ["验收项", "实测结果（要求见指导文档阶段二验收标准）", "结论"],
    [
        ["PlayerStateTest（阶段一基线）", "5 项通过：旧类未改动，左右边界、跳跃、落地、冲刺继续全绿", "通过"],
        ["BoundsTest", "9 项通过：相交、贴边不算相交、参数化边界表、左闭右开包含", "通过"],
        ["GameStateTest", "13 项通过：达标 / 99 分不算胜、生命与时间归零、毫秒累计、同帧判负、重复收集、无窗口 update、结果闩锁、reset、拒绝 null、clamp、分数下限", "通过"],
        ["HighScoreStoreTest", "8 项通过：合法解析、错误魔数 / 非数字 / 负数 / 缺行 / 多行 / null、读写往返、缺文件返回 0、坏档隔离并通知", "通过"],
        ["零 Swing / AWT 依赖", "model 包全文搜索 javax.swing / java.awt 命中 0（首轮注释中有 2 处类名，已改中性描述，见 6.3）", "通过"],
        ["工程可编译、可运行", "mvn test 编译通过；阶段一基线类未改动，窗口程序仍可启动", "通过"],
    ],
    widths=[24, 63, 13], center_cols=(2,)))

A("""
<h2>三、UML 类图</h2>
<p>模型类较多，放进一张图会图幅过长、字号过小，因此按职责拆为 5 张类图（图 1～图 5），第四章再用图 6 汇总类之间的关系。图中 <span class="code">&lt;|--</span> 继承（泛化），<span class="code">*--</span> 组合，<span class="code">o--</span> 聚合，<span class="code">--&gt;</span> 关联，<span class="code">..&gt;</span> 依赖，<span class="code">..|&gt;</span> 实现接口；成员前 <span class="code">+</span> 为 public、<span class="code">-</span> 为 private、<span class="code">#</span> 为 protected。</p>

<h3>3.1 精灵抽象与继承体系</h3>
""")
A(fig(0))
A("""
<p>Sprite 是全部游戏对象的抽象基类，集中定义位置、速度、尺寸、alive 与 onGround，并把每帧推进声明为抽象方法 update(double delta)。AnimatedSprite 在其上增加帧动画状态（帧数、当前帧、每帧 tick 数、是否播放），仍不加载图片、不负责绘制。Player（移动、跳跃、受击闪烁、朝向）与 Enemy（默认追击 target，可切为巡逻；内部枚举 Behaviour 取 CHASE / PATROL）继承 AnimatedSprite。</p>

<h3>3.2 游戏对象与碰撞盒</h3>
""")
A(fig(1))
A("""
<p>Coin、Ball、Particle 直接继承 Sprite：Coin 静止并记录高亮；Ball 在固定场地内四边反弹，bounceAwayFrom(Bounds) 在被玩家碰到时沿中心差较大的轴弹开；Particle 受重力与阻力，寿命耗尽把 alive 置 false 待帧末移除。Bounds 为不可变 record：Sprite.bounds() 每次返回当前碰撞盒，Ball 只读取其坐标而不修改。</p>

<h3>3.3 规则容器与配置</h3>
""")
A(fig(2))
A("""
<p>GameState 是整局游戏的规则容器：以 CopyOnWriteArrayList 聚合 0..* 个 Sprite，对外提供 add、removeDead、update、collectPearl、addScore、loseLife、tick、isWon、isGameOver、finishRound、reset 与 clampToWorld；它依赖 Coin 完成收集（标记 alive=false 并加 10 分），依赖 GameConfig 的常量别名。GameConfig 通过组合持有 Platform 列表，6 个平台固定写在 PLATFORMS 中。</p>

<h3>3.4 生成器与生成规则</h3>
""")
A(fig(3))
A("""
<p>EnemySpawner 与 BonusCoinSpawner 都实现 Runnable：定时检查场上数量上限，把新建的 Enemy 或 Coin 放入 BlockingQueue，不直接修改 GameState 的精灵列表，由控制器在帧内排空队列后统一加入世界。PearlSpawnRule 只按世界尺寸与边缘留白随机计算金币坐标，提供无参和带种子两个构造器，便于测试复现。</p>

<h3>3.5 最高分存档</h3>
""")
A(fig(4))
A("""
<p>HighScoreStore 负责两行文本存档的读写：静态纯解析 parse(String) 逐项校验魔数、行数与分数范围，不合法时抛出受检异常 InvalidSaveFileException；load() 传播 IO 与格式异常；loadOrFresh() 捕获坏档后把原文件改名为 .corrupt 隔离，并通过注入的 notifier 通知视图，模型层不直接弹窗。</p>

<h2>四、模型层类关系图</h2>
<h3>4.1 关系图</h3>
""")
A(fig(5))
A("""
<p>图 6 去掉成员列表，只保留模型层核心类及相互关系：GameState 聚合 Sprite；Sprite 派生出 AnimatedSprite、Coin、Ball、Particle；AnimatedSprite 派生出 Player 与 Enemy；Enemy 通过 target 关联 Sprite 并组合内部枚举 Behaviour；Sprite 与 Ball 依赖 Bounds；GameState、Player、Enemy 依赖 GameConfig；GameConfig 组合 Platform。全部 22 条关系见下表。</p>

<h3>4.2 类关系清单</h3>
""")

A(table(
    ["序号", "源类", "关系（UML）", "目标类", "多重性", "语义说明"],
    [
        ["1", "AnimatedSprite", "继承 <span class='code'>&lt;|--</span>", "Sprite", "—", "抽象类扩展：复用坐标、碰撞与放置逻辑"],
        ["2", "Player", "继承 <span class='code'>&lt;|--</span>", "AnimatedSprite", "—", "玩家是一种动画精灵，实现自己的 update"],
        ["3", "Enemy", "继承 <span class='code'>&lt;|--</span>", "AnimatedSprite", "—", "敌人是一种动画精灵，支持追击 / 巡逻"],
        ["4", "Coin", "继承 <span class='code'>&lt;|--</span>", "Sprite", "—", "金币是一种精灵，每帧不移动"],
        ["5", "Ball", "继承 <span class='code'>&lt;|--</span>", "Sprite", "—", "石球是一种精灵，带反弹行为"],
        ["6", "Particle", "继承 <span class='code'>&lt;|--</span>", "Sprite", "—", "粒子是一种精灵，带寿命"],
        ["7", "GameConfig", "组合 <span class='code'>*--</span>", "Platform", "1 → 0..*", "Platform 为嵌套 record，随配置存在；PLATFORMS 共 6 项"],
        ["8", "Enemy", "组合 <span class='code'>*--</span>", "Behaviour", "1 → 1", "内部枚举，表示 CHASE / PATROL 行为状态"],
        ["9", "GameState", "聚合 <span class='code'>o--</span>", "Sprite", "1 → 0..*", "sprites 列表持有精灵；帧末 removeDead 统一清理"],
        ["10", "Enemy", "关联 <span class='code'>--&gt;</span>", "Sprite", "0..* → 0..1", "target 引用追击目标，可为空"],
        ["11", "GameState", "依赖 <span class='code'>..&gt;</span>", "Coin", "—", "collectPearl(Coin) 标记移除、加分、计数"],
        ["12", "GameState", "依赖 <span class='code'>..&gt;</span>", "GameConfig", "—", "常量别名与 platforms() 引用配置"],
        ["13", "Sprite", "依赖 <span class='code'>..&gt;</span>", "Bounds", "—", "bounds() 创建并返回不可变碰撞盒"],
        ["14", "Ball", "依赖 <span class='code'>..&gt;</span>", "Bounds", "—", "bounceAwayFrom() 读取对方坐标计算反弹"],
        ["15", "Player", "依赖 <span class='code'>..&gt;</span>", "GameConfig", "—", "读取重力、跳跃初速、最大下落速度、玩家速度"],
        ["16", "Enemy", "依赖 <span class='code'>..&gt;</span>", "GameConfig", "—", "读取重力、世界宽度、最大下落速度"],
        ["17", "EnemySpawner", "依赖 <span class='code'>..&gt;</span>", "Enemy、GameConfig", "—", "makeEnemy() 创建敌人；读取上限、间隔、巡逻频率"],
        ["18", "BonusCoinSpawner", "依赖 <span class='code'>..&gt;</span>", "Coin、GameConfig", "—", "makeCoin() 创建金币；读取平台列表与金币上限"],
        ["19", "PearlSpawnRule", "依赖 <span class='code'>..&gt;</span>", "Coin、GameConfig", "—", "nextPearl() 创建金币；读取世界宽高与金币尺寸"],
        ["20", "HighScoreStore", "依赖 <span class='code'>..&gt;</span>", "InvalidSaveFile<br>Exception", "—", "parse() 校验失败时抛出受检异常"],
        ["21", "EnemySpawner", "实现 <span class='code'>..|&gt;</span>", "Runnable", "—", "作为敌人生产者线程运行"],
        ["22", "BonusCoinSpawner", "实现 <span class='code'>..|&gt;</span>", "Runnable", "—", "作为金币生产者线程运行"],
    ],
    widths=[7, 22, 14, 19, 14, 24], center_cols=(0, 4)))

A("""
<h3>4.3 关系语义说明</h3>
<p>继承用于 is-a：6 条继承全部指向 Sprite 体系，子类复用坐标、碰撞、放置等通用逻辑，只重写 update(double)。组合用于同生命周期的部分：Platform 嵌套于 GameConfig，Behaviour 枚举嵌套于 Enemy。聚合用于可独立存在的部分：GameState 只持有精灵引用，精灵由控制器创建、在帧末移除。关联用于长期持有引用：Enemy.target 可为空，故多重性为 0..* → 0..1。依赖用于方法参数、返回值、局部使用或静态常量引用，如 Sprite.bounds() 新建 Bounds、GameState.collectPearl(Coin)。Bounds 与 Platform 只打包不可变数据，选用 record 自动获得构造器、访问器、equals、hashCode 与 toString，且不依赖图形库。</p>

<h2>五、关键设计要点</h2>
<h3>5.1 Sprite：所有精灵的公共状态与行为</h3>
""")

A(table(
    ["成员", "类型", "说明"],
    [
        ["x、y；vx、vy", "int", "左上角坐标与速度（像素 / 帧）；x、vx 向右为正，y、vy 向下为正"],
        ["width、height", "final int", "宽高，创建后不可变"],
        ["alive", "boolean", "存活标志；false 表示请求在帧末移除"],
        ["prevY、onGround", "int / boolean", "本帧起始 y（单向平台穿越判定）；是否站在支撑面上"],
        ["update(double delta)", "abstract void", "每帧推进，子类给出各自运动规则"],
        ["move(double delta)", "void", "先记录 prevY，再按速度平移"],
        ["bounds()、intersects(Sprite)", "Bounds / boolean", "返回当前不可变碰撞盒；相交判定委托 bounds().intersects（左闭右开）"],
        ["placeAt(int newX, int newY)", "void", "传送精灵；越界抛 IllegalArgumentException"],
    ],
    widths=[27, 15, 58], center_cols=(0, 1)))

A("""
<h3>5.2 GameState：规则与并发设计</h3>
""")

A(table(
    ["成员", "类型 / 做法", "设计说明"],
    [
        ["sprites", "CopyOnWriteArrayList", "写时复制列表：遍历期间生成线程仍可安全添加；removeDead() 用 removeIf 清理"],
        ["score", "int + scoreLock", "所有加分 / 扣分在 synchronized(scoreLock) 内完成，Math.max(0, …) 保证下限为 0"],
        ["lives、timeLeft", "volatile int", "初始 3 条生命、45 秒；loseLife() 递减最低为 0"],
        ["msSinceTick", "long", "累计不足 1 秒的毫秒零头，跨帧保留，避免逐帧取整丢时间"],
        ["roundOver、lastRoundWon", "volatile boolean", "结算闩锁与结果；finishRound() 仅首次调用生效，之后返回 false"],
        ["pearlsCollected", "AtomicInteger", "已收集金币数，支持并发自增"],
        ["collectPearl(Coin c)", "void", "唯一收币入口：已 dead 的金币直接忽略；否则 alive=false、加 10 分、计数 +1"],
        ["isWon()、isGameOver()", "boolean", "isWon = score ≥ 100 且 !isGameOver；isGameOver = lives ≤ 0 或 timeLeft ≤ 0，同帧失败优先"],
        ["reset()、clampToWorld(Sprite)", "void", "清空精灵并复位全部状态；把精灵按世界边界夹回（不出左右、不穿顶、不穿地）"],
    ],
    widths=[25, 26, 49], center_cols=()))

A("""
<h3>5.3 倒计时与胜负判定</h3>
<pre>// 毫秒零头累计满 1 秒才扣 1 秒，避免逐帧取整丢时间
public void tick(long elapsedMs) {
    if (elapsedMs &lt;= 0) return;
    msSinceTick += elapsedMs;
    while (msSinceTick &gt;= 1000 &amp;&amp; timeLeft &gt; 0) { msSinceTick -= 1000; timeLeft--; }
}
public boolean isWon()     { return score &gt;= TARGET_SCORE &amp;&amp; !isGameOver(); }
public boolean isGameOver() { return lives &lt;= 0 || timeLeft &lt;= 0; }</pre>
<p>300+300+300+100ms 会准确扣 1 秒而不是逐帧各扣 1 秒；isWon() 内含 !isGameOver()，保证同一帧既达标又扣完生命时判负，测试 losingBeatsWinningOnTheSameFrame 专门守住这条规则。</p>

<h3>5.4 存档格式与坏档降级</h3>
<pre>DEEPREEF 1
120</pre>
<p>存档仅两行：第一行为魔数 DEEPREEF 1，第二行为非负整数分数。parse() 忽略空行后要求：魔数一致、非空行恰好 2 行、分数可解析且 ≥ 0，任一失败抛 InvalidSaveFileException。坏档处理：loadOrFresh() 调 load() 失败后，quarantine() 把原文件改名为同名 .corrupt 隔离；再经注入的 notifier 提示 “Your saved high score could not be read (原因). Starting fresh with 0.”，返回 0 继续启动。IO 异常与 saveQuietly() 写盘失败只记日志，不影响本局。</p>

<h3>5.5 生成器的生产者—队列—消费者模型</h3>
<pre>EnemySpawner ----+
BonusCoinSpawner-+--> BlockingQueue&lt;Enemy / Coin&gt;
PearlSpawnRule ---+        | 控制器每帧 drainSpawnQueues()
                           v
                   GameState.sprites</pre>
<p>生成器只负责造对象入队，不直接操作精灵列表；控制器每帧固定阶段排空队列并加入世界。这样避免遍历时结构被并发修改，也让“生成”与“规则”解耦，测试可直接调用 makeEnemy() / makeCoin() / nextPearl() 验证输出。</p>

<h3>5.6 PlayerState → Player 演进对照</h3>
""")

A(table(
    ["维度", "PlayerState（阶段一）", "Player（阶段二）"],
    [
        ["包与定位", "mygame 包中的独立 final 类", "mygame.model 包，继承 AnimatedSprite"],
        ["常量来源", "类内定义 public static final double 常量", "统一引用 GameConfig，常量类型统一为 int"],
        ["每帧推进", "step()：加重力、移动、落地判断、自做 clamp()", "update(delta)：驱动动画、加重力、调用 move()；边界交给 GameState.clampToWorld()"],
        ["跳跃与状态", "void jump()；仅 onGround 与 sprint 开关", "boolean jump()（离地返回 false）；新增 facingLeft、hitFlashTicks、hit()、isFlashing()、flashAlpha()"],
        ["兼容性", "原类保留不删，旧测试继续运行", "新类独立测试，待阶段三控制器接管后再移除旧类"],
    ],
    widths=[14, 40, 46], center_cols=()))

A("""
<h2>六、绘图流程、AI 工具使用与小结</h2>
<h3>6.1 UML 类图绘制流程</h3>
<ol>
<li><b>整理输入：</b>把 mygame.model 的 15 个源文件交给 AI，要求只按真实字段、方法与调用关系建模，不虚构成员。</li>
<li><b>生成 Mermaid：</b>提示词要求输出 Mermaid classDiagram，标注继承、组合、聚合、关联、依赖、实现与多重性，得到 6 段源码。</li>
<li><b>导入 draw.io：</b>Arrange → Insert → Advanced → Mermaid（或 Extras → Edit Diagram）粘贴源码，生成可编辑类图。</li>
<li><b>调整与拆分：</b>调整节点、连线、字号与配色避免交叉截断；过长的图按职责拆分。</li>
<li><b>导出与插入：</b>File → Export as → PNG（白底）插入 Word；同目录保留 .mmd 源码，可随时再导入 draw.io 编辑。</li>
</ol>

<h3>6.2 AI 工具使用记录</h3>
""")

A(table(
    ["环节", "工具", "提示要点", "AI 输出", "核验与修改"],
    [
        ["模型编码", "WorkBuddy", "“按指导文档阶段二实现 mygame.model 的 15 个类，补 Bounds、GameState、HighScoreStore 的 headless 测试，模型层不得依赖 Swing/AWT”", "15 个模型类 + 3 个测试类", "逐类对照字段与方法；mvn test 35 项通过；grep 复检 0 命中；修正注释中 AWT 字样"],
        ["类图源码", "WorkBuddy + Mermaid", "“阅读 model 源码，输出 Mermaid classDiagram，标出继承、组合、聚合、关联、依赖、实现与多重性”", "6 段 Mermaid 类图源码", "对照源码修正关系标签与成员，补充多重性，拆为 6 张聚焦图"],
        ["成图导出", "Mermaid CLI / draw.io", "“将 Mermaid 转为 PNG，白底，可在 draw.io 编辑”", "6 张 PNG 图片", "逐张检查文字截断与连线压字，调整图 1 高度与图 4 实现关系写法后重绘"],
        ["文档整理", "WorkBuddy", "“把阶段二成果整理成数据建模文档，含类图、关系图、测试与验收记录”", "本文档", "核对图号、测试数字、关系清单与源码一致"],
    ],
    widths=[11, 16, 30, 18, 25], center_cols=(0,)))

A("""
<h3>6.3 遇到的问题与解决</h3>
<ul>
<li><b>零命中误判：</b>源码未导入图形库，但 Javadoc 写了 java.awt.Rectangle / Color，按“全文搜索零命中”口径不达标。保留代码不动，注释改为“图形库的矩形类型 / 颜色对象”，复检 0 命中。</li>
<li><b>倒计时丢毫秒：</b>逐帧 elapsedMs / 1000 取整会丢零头。改为 msSinceTick 跨帧累计，满 1000ms 扣 1 秒，并补 300+300+300+100ms 单元测试。</li>
<li><b>坏档不能崩溃、模型不能弹窗：</b>解析失败抛受检异常；loadOrFresh() 捕获后将坏档改名 .corrupt 隔离，再经注入的 Consumer&lt;String&gt; notifier 通知视图。</li>
<li><b>类图过大与关系表达：</b>11 类一张图过长，改按职责拆 6 张并裁剪成员；删除“Sprite 依赖 Coin 标为父类”的错误，继承统一为子类指向父类；补 GameState 1 o-- 0..* Sprite 与 Enemy 0..* --&gt; 0..1 Sprite；图 4 两条实现关系改写为 Runnable &lt;|.. X 后均正确显示。</li>
</ul>

<h3>6.4 小结</h3>
<p>阶段二完成了从“单个 PlayerState”到“游戏对象体系 + 规则容器”的建模：以 Sprite 为抽象基类建立两层继承体系，用 GameConfig 统一常量，用 Bounds 替代图形库矩形，用 GameState 集中管理精灵、分数、生命、倒计时与胜负，用生成器与随机规则把“造对象”拆出主循环，用 HighScoreStore 完成存档与坏档隔离。模型层零 Swing / AWT 依赖，30 项新增 headless 测试与原有 5 项全部通过，类图及关系清单与源码一一对应，为阶段三控制器与阶段四渲染打下基础。</p>

<h3>附：配套交付文件</h3>
<ul class="small">
<li>源码工程：<span class="code">第一次任务_阶段二_建模\\</span>（mvn test 35 项通过）</li>
<li>类图图片：<span class="code">阶段二_数据建模\\图片\\</span>（图 1～图 6，共 6 张 PNG）</li>
<li>图形源码：<span class="code">阶段二_数据建模\\UML源码\\</span>（6 个 .mmd 文件，可直接粘贴到 draw.io 再编辑）</li>
</ul>

</body></html>""")

with open(os.path.join(BASE, "数据建模文档.html"), "w", encoding="utf-8") as f:
    f.write("\n".join(parts))
print("HTML written:", len("\n".join(parts)), "chars")
