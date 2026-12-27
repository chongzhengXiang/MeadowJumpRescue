package mygame.model;

import java.util.List;

/**
 * 双人闯关关卡目录（手工关卡表，共 10 关）。
 *
 * <p>全部关卡共用同一套规则：炎（火）只安全穿过熔岩池、霜（水）只安全穿过水池；
 * 压力板有人站住 → 对应吊桥升起成为单向平台（多块板可并联控制同一座桥）；两人同时站进各自的门即过关；
 * 共享爱心、本关内晶石与护符。关卡只变布局、解题顺序与共享爱心数：</p>
 * <ul>
 *   <li><b>第 1 关 初遇熔岩</b>（星夜幻境）：教学关。两块板各管一座桥，一人踩板一人过桥，再互换。</li>
 *   <li><b>第 2 关 镜湖石阶</b>（暮光草甸）：霜先踩板送炎过湖，炎穿过熔岩到右岸踩板送霜过桥，
 *       最后两人跳上右侧高台进门。</li>
 *   <li><b>第 3 关 互换彼岸</b>（赤暮荆棘）：炎在左、霜在右，出口却在对方的起点侧。</li>
 *   <li><b>第 4 关 云梯回廊</b>（雪原极光）：压力板搬到上层平台；两块板同时控制同一座桥完成接力。</li>
 *   <li><b>第 5 关 熔心之巅</b>（熔岩终章）：终章。双方互送过池后各爬一侧三层高塔进门。</li>
 *   <li><b>第 6 关 三池回环</b>（萤沼秘境）：水—火—水三池串联。霜先踩中岛板送炎过第一座桥，
 *       炎穿过熔岩到右中岛踩板送霜过第二座桥，霜再跳上高台压板放炎过第三座桥，最后一起登台进门。</li>
 *   <li><b>第 7 关 彼岸交锁</b>（灯火庭院）：石板都搬上了高台，出口左右互换；
 *       两人先各自爬上起点侧高台取晶石，再轮流压板送对方过桥，最后各登对岸塔顶进门（需要用到下穿）。</li>
 *   <li><b>第 8 关 悬阶迷阵</b>（机械都市）：三层回廊。左塔顶的出口只能从第三层吊桥走过去，
 *       第二、三层各做一次「一人压板、一人过桥、过桥者踩并联板接力」的手递手。</li>
 *   <li><b>第 9 关 星陨双城</b>（星夜幻境）：共享爱心降为 2 颗。霜从右岸一路滑到左岸，
 *       先替炎放桥，再等在左岸连踩两块板送炎连过两桥；炎到右岸后要站在板上替霜托住中间的桥。</li>
 *   <li><b>第 10 关 熔渊终试</b>（熔岩终章）：2 颗爱心。炎要向右连过三池取回红晶石、再原路折返左塔，
 *       霜要在左岸先后切换两块板放行，最后一板托住火池桥送自己回右塔；两边都不能掉进池里。</li>
 * </ul>
 *
 * <p>坐标说明（800×600 单屏，地面顶 y=540，角色碰撞盒 32×48，跳跃最高约 105px，平跳水平约 115px，
 * 跳上高 84~90px 的平台约需 20 帧、平移 80px 左右）：</p>
 *
 * <pre>
 * 第 1 关 初遇熔岩（par 60s，3 心）
 * 左地面  0..235   炎出生 56，霜出生 96，压力板 L 160..216，左上平台 44..150 @456（红晶石 + 护符）
 * 熔岩池  235..395  吊桥 0：226..400 @456（压力板 L 控制）
 * 中间岛  395..455  蓝晶石 @414
 * 水池    455..610  吊桥 1：450..614 @456（压力板 R 控制）
 * 右地面  610..800  压力板 R 620..676，出口平台 632..790 @450
 * 出口    红门 664..704、蓝门 716..756 @394；红晶石 @644（出口平台）
 * 水池    蓝晶石 @520 浮在水面上方，霜蹚过水池去踩右压力板时顺手拾取
 *
 * 第 2 关 镜湖石阶（par 75s，3 心）
 * 左地面  0..230   炎 44，霜 88；左上平台 30..150 @450（红晶石 @64 + 护符 @112），压力板 0 128..184
 * 水池    230..350  吊桥 0：200..380 @456
 * 中地面  350..470  蓝晶石 @400
 * 熔岩池  470..600  吊桥 1：436..630 @456（压力板 1 在右地面 640..696）
 * 右地面  600..800  台阶平台 700..796 @450（蓝晶石 @760），高台 620..790 @360（红晶石 @698）
 * 出口    红门 640..680、蓝门 732..772 @304
 *
 * 第 3 关 互换彼岸（par 75s，3 心）
 * 左地面  0..230   蓝门 24..64 @484，炎出生 56；平台 96..212 @450
 * 水池    230..350  吊桥 0：200..380 @456（压力板 0 在右地面 600..656）
 * 中地面  350..450  压力板 1 352..408（控桥 1），蓝晶石 @416
 * 熔岩池  450..580  吊桥 1：420..610 @456
 * 右地面  580..800  霜出生 700；平台 640..756 @450；红门 736..776 @484
 *
 * 第 4 关 云梯回廊（par 75s，3 心）
 * 左地面  0..160   炎 34，霜 78；平台 A 20..130 @450（石板 0 70..126、红晶石 @30）
 * 水池    160..290
 * 中地面  290..420  护符 @360
 * 右地面  420..800
 * 吊桥 0  120..310 @450（石板 0 控）
 * 平台 B  300..430 @450（石板 1 302..358、蓝晶石 @396）
 * 吊桥 1  420..540 @360（石板 1 与石板 2 都可升起）
 * 顶层 D  520..780 @360（石板 2 524..580、红晶石 @594、蓝晶石 @756）
 * 出口    红门 640..680、蓝门 700..740 @304
 *
 * 第 5 关 熔心之巅（par 85s，3 心）
 * 左地面  0..170   压力板 1 100..156；塔 L1 16..146 @450 → L2 36..166 @360 → TL 110..310 @270
 * 水池    170..300  吊桥 0：160..330 @456（压力板 0 在中地面 416..472）
 * 中地面  300..500  炎 322，霜 376
 * 熔岩池  500..630  吊桥 1：470..640 @456（压力板 1 在左地面）
 * 右地面  630..800  塔 R1 654..784 @450 → R2 634..764 @360 → TR 490..690 @270
 * 出口    红门 246..286 @214（左塔顶 TL）、蓝门 528..568 @214（右塔顶 TR）
 *
 * 第 6 关 三池回环（par 85s，3 心）
 * 左地面  0..170   炎 52，霜 100；平台 LP 24..124 @450（红晶石 @48、护符 @80）
 * 水池 W1 170..280  吊桥 0：140..310 @456（石板 0 在中岛 M1 296..352）
 * 中岛 M1 280..370
 * 熔岩 F1 370..490  吊桥 1：340..520 @456（石板 1 在右中岛 M2 496..552）
 * 右中岛 M2 490..600 高台 MP 504..584 @450（石板 2 512..568、蓝晶石 @540）
 * 水池 W2 600..690  吊桥 2：570..740 @456（石板 2 控）
 * 右地面  690..800  台阶 RS 704..792 @450（蓝晶石 @740）
 * 顶层 RT 640..790 @360（红晶石 @770；蓝门 648..688、红门 712..752 @304）
 *
 * 第 7 关 彼岸交锁（par 85s，3 心）
 * 左地面  0..190   炎 40；平台 LP 20..140 @450（红晶石 @36、蓝晶石 @110）；塔 LT 56..206 @360（蓝门 100..140 @304）
 * 水池 W1 190..310  吊桥 0：160..340 @456（石板 0 在右高台 642..698）
 * 中地面  310..500  高台 MP 350..460 @450（石板 1 364..420、护符 @400）
 * 熔岩 F1 500..620  吊桥 1：470..650 @456（石板 1 控）
 * 右地面  620..800  霜 750；高台 RP 626..736 @450（石板 0 642..698）；
 *                 塔顶 R2 660..800 @360（蓝晶石 @672、红晶石 @768；红门 720..760 @304）
 *
 * 第 8 关 悬阶迷阵（par 95s，3 心）
 * 左地面  0..150   炎 28，霜 72；平台 A 16..124 @450（石板 0 40..96、红晶石 @32）
 * 水池    150..280  吊桥 0：110..300 @450（石板 0 控）
 * 中地面  280..420  平台 B 286..410 @450（石板 1 300..356）；护符 @330 在地面
 * 熔岩    420..560  吊桥 1：396..540 @360（石板 1 与顶层石板 2 都可升起；蓝晶石 @474）
 * 顶层 D  520..700 @360（石板 2 528..584、石板 3 624..680、红晶石 @600）
 * 顶层 B2 280..560 @270（石板 3 与左塔石板 4 都可升起）
 * 左塔 U  104..304 @270（石板 4 120..176、蓝晶石 @186；红门 212..252、蓝门 258..298 @214）
 *
 * 第 9 关 星陨双城（par 100s，2 心）
 * 左地面  0..170   炎 24；高台 LP 16..96 @450（红晶石 @26、蓝晶石 @72）；石板 2 98..148（控桥 2）；
 *                 左塔 LT 36..176 @360（蓝门 104..144 @304）
 * 水池 W1 170..250  吊桥 0：140..300 @456（石板 0 在右中地 438..494）
 * 中地 G1 250..320
 * 熔岩 F1 320..430  吊桥 1：290..470 @456（石板 1 在右中地 504..560；蓝晶石 @350 在桥面上；护符 @400 浮在火池上）
 * 右中 G2 430..580
 * 水池 W2 580..660  吊桥 2：550..710 @456（石板 2 控）
 * 右地面  660..800  霜 760；踏板 RS 722..794 @450；塔顶 RT 650..800 @360（红晶石 @760；红门 668..708 @304）
 *
 * 第 10 关 熔渊终试（par 110s，2 心）
 * 左地面  0..180   炎 130；平台 LP 16..132 @450 → 左塔 LT 40..190 @360（红门 98..138 @304）
 * 水池 W1 180..270  吊桥 0：150..310 @456（石板 0 在中地 280..336；并联石板 3 在右地面 688..748）
 * 中地 G1 270..350  霜 300（正好踩住石板 0）
 * 熔岩 F1 350..460  吊桥 1：320..490 @456（石板 1 在右中地 466..522）
 * 右中 G2 460..600  高台 GP 480..580 @450（护符 @496、红晶石 @518、蓝晶石 @548）；石板 2 530..590（控桥 2）
 * 水池 W2 600..680  吊桥 2：570..730 @456
 * 右地面  680..800  高台 RP 712..800 @450（红晶石 @760）；右塔 RT 650..800 @360（蓝晶石 @676；蓝门 720..760 @304）
 * </pre>
 */
public final class CoopCatalog {

    /** 双人闯关关卡总数。 */
    public static final int LEVEL_COUNT = 10;
    /** 双人闯关满星数：每关 3★。 */
    public static final int MAX_STARS = LEVEL_COUNT * 3;
    /** 每关最高星数。 */
    public static final int STARS_PER_LEVEL = 3;

    /** 第 1 关「初遇熔岩」：场景复用星夜幻境（深紫底上红/蓝元素池最醒目）。 */
    private static final CoopLevel LEVEL_1 = new CoopLevel(
            1,
            "初遇熔岩",
            "starlit",
            "炎踩住压力板让霜先过桥；霜到对岸再踩右边的压力板，炎就能过水池",
            3,
            60.0,
            List.of(
                    new GameConfig.Platform(44, 456, 106, 16),
                    new GameConfig.Platform(632, 450, 158, 16)),
            List.of(
                    new CoopLevel.Spawn(56, 492),
                    new CoopLevel.Spawn(96, 492)),
            List.of(
                    new CoopLevel.Pool(CoopElement.FIRE, 235, 522, 160, 18),
                    new CoopLevel.Pool(CoopElement.WATER, 455, 522, 155, 18)),
            List.of(
                    new CoopLevel.Crystal(CoopElement.FIRE, 64, 420),
                    new CoopLevel.Crystal(CoopElement.FIRE, 644, 404),
                    new CoopLevel.Crystal(CoopElement.WATER, 414, 486),
                    new CoopLevel.Crystal(CoopElement.WATER, 520, 484)),
            new CoopLevel.Charm(112, 426),
            List.of(
                    new CoopLevel.Plate(160, 540, 56, 0),
                    new CoopLevel.Plate(620, 540, 56, 1)),
            List.of(
                    new CoopLevel.Bridge(226, 456, 174, 10),
                    new CoopLevel.Bridge(450, 456, 164, 10)),
            List.of(
                    new CoopLevel.Door(CoopElement.FIRE, 664, 394, 40, 56),
                    new CoopLevel.Door(CoopElement.WATER, 716, 394, 40, 56)));

    /** 第 2 关「镜湖石阶」：先互送过湖，再依次跳上右侧两级高台。 */
    private static final CoopLevel LEVEL_2 = new CoopLevel(
            2,
            "镜湖石阶",
            "meadow",
            "霜踩左边的板送炎过湖，炎到对岸踩右板，霜再过桥；最后一起登上高台",
            3,
            75.0,
            List.of(
                    new GameConfig.Platform(30, 450, 120, 16),
                    new GameConfig.Platform(700, 450, 96, 16),
                    new GameConfig.Platform(620, 360, 170, 16)),
            List.of(
                    new CoopLevel.Spawn(44, 492),
                    new CoopLevel.Spawn(88, 492)),
            List.of(
                    new CoopLevel.Pool(CoopElement.WATER, 230, 522, 120, 18),
                    new CoopLevel.Pool(CoopElement.FIRE, 470, 522, 130, 18)),
            List.of(
                    new CoopLevel.Crystal(CoopElement.FIRE, 64, 408),
                    new CoopLevel.Crystal(CoopElement.FIRE, 698, 320),
                    new CoopLevel.Crystal(CoopElement.WATER, 412, 486),
                    new CoopLevel.Crystal(CoopElement.WATER, 760, 410)),
            new CoopLevel.Charm(112, 406),
            List.of(
                    new CoopLevel.Plate(128, 540, 56, 0),
                    new CoopLevel.Plate(640, 540, 56, 1)),
            List.of(
                    new CoopLevel.Bridge(200, 456, 180, 10),
                    new CoopLevel.Bridge(436, 456, 194, 10)),
            List.of(
                    new CoopLevel.Door(CoopElement.FIRE, 640, 304, 40, 56),
                    new CoopLevel.Door(CoopElement.WATER, 732, 304, 40, 56)));

    /** 第 3 关「互换彼岸」：两人从两侧出发，出口在对方的起点侧。 */
    private static final CoopLevel LEVEL_3 = new CoopLevel(
            3,
            "互换彼岸",
            "thorn-dusk",
            "炎要往右、霜要往左：先互踩压力板送对方过桥，换位后再各自进门",
            3,
            75.0,
            List.of(
                    new GameConfig.Platform(96, 450, 116, 16),
                    new GameConfig.Platform(640, 450, 116, 16)),
            List.of(
                    new CoopLevel.Spawn(56, 492),
                    new CoopLevel.Spawn(700, 492)),
            List.of(
                    new CoopLevel.Pool(CoopElement.WATER, 230, 522, 120, 18),
                    new CoopLevel.Pool(CoopElement.FIRE, 450, 522, 130, 18)),
            List.of(
                    new CoopLevel.Crystal(CoopElement.FIRE, 108, 410),
                    new CoopLevel.Crystal(CoopElement.FIRE, 672, 410),
                    new CoopLevel.Crystal(CoopElement.WATER, 180, 410),
                    new CoopLevel.Crystal(CoopElement.WATER, 416, 486)),
            new CoopLevel.Charm(146, 404),
            List.of(
                    new CoopLevel.Plate(600, 540, 56, 0),
                    new CoopLevel.Plate(352, 540, 56, 1)),
            List.of(
                    new CoopLevel.Bridge(200, 456, 180, 10),
                    new CoopLevel.Bridge(420, 456, 190, 10)),
            List.of(
                    new CoopLevel.Door(CoopElement.FIRE, 736, 484, 40, 56),
                    new CoopLevel.Door(CoopElement.WATER, 24, 484, 40, 56)));

    /** 第 4 关「云梯回廊」：石板搬到上层平台，两块石板同时控制同一座桥完成接力。 */
    private static final CoopLevel LEVEL_4 = new CoopLevel(
            4,
            "云梯回廊",
            "snowfield",
            "霜先踩住上层石板送炎过湖；到中层后两人接力踩板，一起上最高处",
            3,
            75.0,
            List.of(
                    new GameConfig.Platform(20, 450, 110, 16),
                    new GameConfig.Platform(300, 450, 130, 16),
                    new GameConfig.Platform(520, 360, 260, 16)),
            List.of(
                    new CoopLevel.Spawn(34, 492),
                    new CoopLevel.Spawn(78, 492)),
            List.of(
                    new CoopLevel.Pool(CoopElement.WATER, 160, 522, 130, 18)),
            List.of(
                    new CoopLevel.Crystal(CoopElement.FIRE, 30, 410),
                    new CoopLevel.Crystal(CoopElement.FIRE, 594, 320),
                    new CoopLevel.Crystal(CoopElement.WATER, 396, 410),
                    new CoopLevel.Crystal(CoopElement.WATER, 756, 320)),
            new CoopLevel.Charm(360, 486),
            List.of(
                    new CoopLevel.Plate(70, 450, 56, 0),
                    new CoopLevel.Plate(302, 450, 56, 1),
                    new CoopLevel.Plate(524, 360, 56, 1)),
            List.of(
                    new CoopLevel.Bridge(120, 450, 190, 10),
                    new CoopLevel.Bridge(420, 360, 120, 10)),
            List.of(
                    new CoopLevel.Door(CoopElement.FIRE, 640, 304, 40, 56),
                    new CoopLevel.Door(CoopElement.WATER, 700, 304, 40, 56)));

    /** 第 5 关「熔心之巅」：两侧各一座三层高塔，两人各登一侧塔顶进门。 */
    private static final CoopLevel LEVEL_5 = new CoopLevel(
            5,
            "熔心之巅",
            "lava",
            "霜踩中间板送炎过湖，炎到左岸踩板送霜过熔岩，再各爬一侧高塔进门",
            3,
            85.0,
            List.of(
                    new GameConfig.Platform(16, 450, 130, 16),
                    new GameConfig.Platform(36, 360, 130, 16),
                    new GameConfig.Platform(110, 270, 200, 16),
                    new GameConfig.Platform(654, 450, 130, 16),
                    new GameConfig.Platform(634, 360, 130, 16),
                    new GameConfig.Platform(490, 270, 200, 16)),
            List.of(
                    new CoopLevel.Spawn(322, 492),
                    new CoopLevel.Spawn(376, 492)),
            List.of(
                    new CoopLevel.Pool(CoopElement.WATER, 170, 522, 130, 18),
                    new CoopLevel.Pool(CoopElement.FIRE, 500, 522, 130, 18)),
            List.of(
                    new CoopLevel.Crystal(CoopElement.FIRE, 30, 410),
                    new CoopLevel.Crystal(CoopElement.FIRE, 160, 230),
                    new CoopLevel.Crystal(CoopElement.WATER, 740, 410),
                    new CoopLevel.Crystal(CoopElement.WATER, 620, 230)),
            new CoopLevel.Charm(84, 320),
            List.of(
                    new CoopLevel.Plate(416, 540, 56, 0),
                    new CoopLevel.Plate(100, 540, 56, 1)),
            List.of(
                    new CoopLevel.Bridge(160, 456, 170, 10),
                    new CoopLevel.Bridge(470, 456, 170, 10)),
            List.of(
                    new CoopLevel.Door(CoopElement.FIRE, 246, 214, 40, 56),
                    new CoopLevel.Door(CoopElement.WATER, 528, 214, 40, 56)));

    /** 第 6 关「三池回环」：水—火—水三池串联，三次「压板—过桥」接力，一次比一次靠上一层。 */
    private static final CoopLevel LEVEL_6 = new CoopLevel(
            6,
            "三池回环",
            "swamp",
            "霜先蹚水去中岛踩板送炎过第一座桥；炎穿熔岩到右中岛踩板送霜过第二座桥；霜再跳上高台压板，放炎过第三座桥，最后一起上顶层进门",
            3,
            85.0,
            List.of(
                    new GameConfig.Platform(24, 450, 100, 16),
                    new GameConfig.Platform(504, 450, 80, 16),
                    new GameConfig.Platform(704, 450, 88, 16),
                    new GameConfig.Platform(640, 360, 150, 16)),
            List.of(
                    new CoopLevel.Spawn(52, 492),
                    new CoopLevel.Spawn(100, 492)),
            List.of(
                    new CoopLevel.Pool(CoopElement.WATER, 170, 522, 110, 18),
                    new CoopLevel.Pool(CoopElement.FIRE, 370, 522, 120, 18),
                    new CoopLevel.Pool(CoopElement.WATER, 600, 522, 90, 18)),
            List.of(
                    new CoopLevel.Crystal(CoopElement.FIRE, 48, 410),
                    new CoopLevel.Crystal(CoopElement.FIRE, 770, 320),
                    new CoopLevel.Crystal(CoopElement.WATER, 540, 410),
                    new CoopLevel.Crystal(CoopElement.WATER, 740, 410)),
            new CoopLevel.Charm(80, 410),
            List.of(
                    new CoopLevel.Plate(296, 540, 56, 0),
                    new CoopLevel.Plate(496, 540, 56, 1),
                    new CoopLevel.Plate(512, 450, 56, 2)),
            List.of(
                    new CoopLevel.Bridge(140, 456, 170, 10),
                    new CoopLevel.Bridge(340, 456, 180, 10),
                    new CoopLevel.Bridge(570, 456, 170, 10)),
            List.of(
                    new CoopLevel.Door(CoopElement.WATER, 648, 304, 40, 56),
                    new CoopLevel.Door(CoopElement.FIRE, 712, 304, 40, 56)));

    /** 第 7 关「彼岸交锁」：石板全在高台上、出口左右互换，各自先取起点侧晶石，再轮流压板送对方过桥。 */
    private static final CoopLevel LEVEL_7 = new CoopLevel(
            7,
            "彼岸交锁",
            "lantern",
            "霜先跳上右侧高台连取晶石并压住石板放炎过水池；炎到中岛跳上高台压板放霜过熔岩；之后两人各自到对岸登塔进门（站在高台上按 S 可下穿）",
            3,
            85.0,
            List.of(
                    new GameConfig.Platform(20, 450, 120, 16),
                    new GameConfig.Platform(56, 360, 150, 16),
                    new GameConfig.Platform(350, 450, 110, 16),
                    new GameConfig.Platform(660, 450, 80, 16),
                    new GameConfig.Platform(660, 360, 140, 16)),
            List.of(
                    new CoopLevel.Spawn(40, 492),
                    new CoopLevel.Spawn(750, 492)),
            List.of(
                    new CoopLevel.Pool(CoopElement.WATER, 190, 522, 120, 18),
                    new CoopLevel.Pool(CoopElement.FIRE, 500, 522, 90, 18)),
            List.of(
                    new CoopLevel.Crystal(CoopElement.FIRE, 36, 410),
                    new CoopLevel.Crystal(CoopElement.FIRE, 700, 410),
                    new CoopLevel.Crystal(CoopElement.WATER, 110, 410),
                    new CoopLevel.Crystal(CoopElement.WATER, 672, 320)),
            new CoopLevel.Charm(400, 410),
            List.of(
                    new CoopLevel.Plate(668, 450, 56, 0),
                    new CoopLevel.Plate(364, 450, 56, 1)),
            List.of(
                    new CoopLevel.Bridge(160, 456, 180, 10),
                    new CoopLevel.Bridge(470, 456, 180, 10)),
            List.of(
                    new CoopLevel.Door(CoopElement.FIRE, 720, 304, 40, 56),
                    new CoopLevel.Door(CoopElement.WATER, 100, 304, 40, 56)));

    /** 第 8 关「悬阶迷阵」：三层回廊，第二、三层各做一次并联石板接力，顶层出口只能从第三层吊桥走过去。 */
    private static final CoopLevel LEVEL_8 = new CoopLevel(
            8,
            "悬阶迷阵",
            "mech-city",
            "霜压左台石板送炎上中台接力；霜自己蹚水过去上桥与炎会合，再在顶层压板送霜上第三层；霜走到左塔踩并联板，炎才能过第三层吊桥一起进左塔顶",
            3,
            95.0,
            List.of(
                    new GameConfig.Platform(16, 450, 108, 16),
                    new GameConfig.Platform(286, 450, 124, 16),
                    new GameConfig.Platform(520, 360, 180, 16),
                    new GameConfig.Platform(104, 270, 200, 16)),
            List.of(
                    new CoopLevel.Spawn(28, 492),
                    new CoopLevel.Spawn(72, 492)),
            List.of(
                    new CoopLevel.Pool(CoopElement.WATER, 150, 522, 130, 18),
                    new CoopLevel.Pool(CoopElement.FIRE, 420, 522, 140, 18)),
            List.of(
                    new CoopLevel.Crystal(CoopElement.FIRE, 32, 410),
                    new CoopLevel.Crystal(CoopElement.FIRE, 600, 320),
                    new CoopLevel.Crystal(CoopElement.WATER, 474, 320),
                    new CoopLevel.Crystal(CoopElement.WATER, 186, 230)),
            new CoopLevel.Charm(330, 486),
            List.of(
                    new CoopLevel.Plate(40, 450, 56, 0),
                    new CoopLevel.Plate(300, 450, 56, 1),
                    new CoopLevel.Plate(528, 360, 56, 1),
                    new CoopLevel.Plate(624, 360, 56, 2),
                    new CoopLevel.Plate(120, 270, 56, 2)),
            List.of(
                    new CoopLevel.Bridge(110, 450, 190, 10),
                    new CoopLevel.Bridge(396, 360, 144, 10),
                    new CoopLevel.Bridge(280, 270, 280, 10)),
            List.of(
                    new CoopLevel.Door(CoopElement.FIRE, 212, 214, 40, 56),
                    new CoopLevel.Door(CoopElement.WATER, 258, 214, 40, 56)));

    /** 第 9 关「星陨双城」：2 颗爱心。霜从右岸蹚水到右中岛放桥，炎穿熔岩接力放桥，两人各登对岸高塔进门。 */
    private static final CoopLevel LEVEL_9 = new CoopLevel(
            9,
            "星陨双城",
            "starlit",
            "只有 2 颗爱心：霜从右岸蹚水到右中岛踩石板 0，放炎过左侧水池；炎穿熔岩（途中拿护符）到右中岛踩石板 1，放霜过火池；霜到左岸后踩石板 2 托住第三座桥，炎过桥登右塔取红晶石，霜再登左塔进蓝门",
            2,
            100.0,
            List.of(
                    new GameConfig.Platform(16, 450, 80, 16),
                    new GameConfig.Platform(36, 360, 140, 16),
                    new GameConfig.Platform(722, 450, 72, 16),
                    new GameConfig.Platform(650, 360, 150, 16)),
            List.of(
                    new CoopLevel.Spawn(24, 492),
                    new CoopLevel.Spawn(760, 492)),
            List.of(
                    new CoopLevel.Pool(CoopElement.WATER, 170, 522, 80, 18),
                    new CoopLevel.Pool(CoopElement.FIRE, 320, 522, 110, 18),
                    new CoopLevel.Pool(CoopElement.WATER, 580, 522, 80, 18)),
            List.of(
                    new CoopLevel.Crystal(CoopElement.FIRE, 26, 410),
                    new CoopLevel.Crystal(CoopElement.FIRE, 760, 320),
                    new CoopLevel.Crystal(CoopElement.WATER, 72, 410),
                    new CoopLevel.Crystal(CoopElement.WATER, 350, 408)),
            new CoopLevel.Charm(400, 486),
            List.of(
                    new CoopLevel.Plate(438, 540, 56, 0),
                    new CoopLevel.Plate(504, 540, 56, 1),
                    new CoopLevel.Plate(98, 540, 50, 2)),
            List.of(
                    new CoopLevel.Bridge(140, 456, 160, 10),
                    new CoopLevel.Bridge(290, 456, 180, 10),
                    new CoopLevel.Bridge(550, 456, 160, 10)),
            List.of(
                    new CoopLevel.Door(CoopElement.WATER, 104, 304, 40, 56),
                    new CoopLevel.Door(CoopElement.FIRE, 668, 304, 40, 56)));

    /** 第 10 关「熔渊终试」：2 颗爱心。炎连过三池取双红晶石再原路折返；霜在中地/右岸两处反复压板放行与托桥。 */
    private static final CoopLevel LEVEL_10 = new CoopLevel(
            10,
            "熔渊终试",
            "lava",
            "只有 2 颗爱心：霜在中地压板送炎过第一座桥；炎穿熔岩到右中岛拿红晶石并压板，送霜过熔岩；霜在右中岛拿蓝晶石并踩住另一块板，放炎过第三座桥取红晶石再折返；霜走到右岸压住并联板接炎回左岸，最后炎登左塔、霜登右塔",
            2,
            110.0,
            List.of(
                    new GameConfig.Platform(16, 450, 116, 16),
                    new GameConfig.Platform(40, 360, 150, 16),
                    new GameConfig.Platform(480, 450, 100, 16),
                    new GameConfig.Platform(712, 450, 88, 16),
                    new GameConfig.Platform(650, 360, 150, 16)),
            List.of(
                    new CoopLevel.Spawn(130, 492),
                    new CoopLevel.Spawn(300, 492)),
            List.of(
                    new CoopLevel.Pool(CoopElement.WATER, 180, 522, 90, 18),
                    new CoopLevel.Pool(CoopElement.FIRE, 350, 522, 110, 18),
                    new CoopLevel.Pool(CoopElement.WATER, 600, 522, 60, 18)),
            List.of(
                    new CoopLevel.Crystal(CoopElement.FIRE, 518, 410),
                    new CoopLevel.Crystal(CoopElement.FIRE, 760, 410),
                    new CoopLevel.Crystal(CoopElement.WATER, 548, 410),
                    new CoopLevel.Crystal(CoopElement.WATER, 676, 320)),
            new CoopLevel.Charm(496, 410),
            List.of(
                    new CoopLevel.Plate(280, 540, 56, 0),
                    new CoopLevel.Plate(466, 540, 56, 1),
                    new CoopLevel.Plate(530, 540, 60, 2),
                    new CoopLevel.Plate(688, 540, 60, 0)),
            List.of(
                    new CoopLevel.Bridge(150, 456, 160, 10),
                    new CoopLevel.Bridge(320, 456, 170, 10),
                    new CoopLevel.Bridge(570, 456, 160, 10)),
            List.of(
                    new CoopLevel.Door(CoopElement.FIRE, 98, 304, 40, 56),
                    new CoopLevel.Door(CoopElement.WATER, 720, 304, 40, 56)));

    private static final List<CoopLevel> LEVELS = List.of(
            LEVEL_1, LEVEL_2, LEVEL_3, LEVEL_4, LEVEL_5,
            LEVEL_6, LEVEL_7, LEVEL_8, LEVEL_9, LEVEL_10);

    private CoopCatalog() {
        throw new AssertionError("CoopCatalog is a constants holder");
    }

    /** 全部双人关卡（按编号顺序）。 */
    public static List<CoopLevel> levels() {
        return LEVELS;
    }

    /**
     * 取第 {@code number} 关（1 起始）。
     *
     * @throws IllegalArgumentException 关号越界
     */
    public static CoopLevel level(int number) {
        if (number < 1 || number > LEVEL_COUNT) {
            throw new IllegalArgumentException("coop level out of range: " + number);
        }
        return LEVELS.get(number - 1);
    }
}
