package mygame;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import javax.swing.JPanel;
import javax.swing.Timer;
import mygame.audio.AudioEngine;
import mygame.audio.MusicLibrary;
import mygame.audio.MusicTrack;
import mygame.audio.SoundId;
import mygame.controller.CoopController;
import mygame.controller.CoopSnapshot;
import mygame.controller.ExploreController;
import mygame.controller.ExploreSnapshot;
import mygame.controller.FrameSnapshot;
import mygame.controller.GameController;
import mygame.model.AudioSettings;
import mygame.model.AudioSettingsStore;
import mygame.model.Campaign;
import mygame.model.CoopCatalog;
import mygame.model.CoopLevel;
import mygame.model.CoopProgress;
import mygame.model.CoopProgressStore;
import mygame.model.ExploreCatalog;
import mygame.model.ExploreFog;
import mygame.model.ExploreLevel;
import mygame.model.ExploreProgress;
import mygame.model.ExploreProgressStore;
import mygame.model.GameMode;
import mygame.model.GameState;
import mygame.model.LevelCatalog;
import mygame.model.LevelProgress;
import mygame.model.LevelProgressStore;
import mygame.model.LoopMode;
import mygame.model.ModeRecords;
import mygame.model.Player;
import mygame.model.StageSpec;
import mygame.model.Wallet;
import mygame.model.WalletStore;
import mygame.model.Weapon;
import mygame.view.CoopRenderer;
import mygame.view.ExploreRenderer;
import mygame.view.GameRenderer;
import mygame.view.PlayerArt;
import mygame.view.Skin;
import mygame.view.SkinFx;
import mygame.view.SkinVault;
import mygame.view.Skins;
import mygame.view.scene.SceneTheme;
import mygame.view.scene.Scenes;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 界面层状态机（菜单 / 选关 / 游戏 / 过关浮层 / 失败浮层 / 结算 / 总评）：
 * 支持键盘与鼠标操作。
 *
 * <p>线程约定：本类所有逻辑都在 EDT 上执行；游戏逻辑交给
 * {@link GameController} 的固定帧线程，本类只读取它发布的只读快照，
 * 并通过 {@link mygame.controller.InputState} 写入按住状态与边沿。</p>
 */
public final class GameScreen extends JPanel {

    /** 界面阶段（不进入模型层）。 */
    enum Phase { RULES, MENU, STAGE_SELECT, SKIN_SELECT, MUSIC, PLAYING, CLEAR_OVERLAY, FAIL_OVERLAY, RESULT, SUMMARY,
                 COOP_SELECT, COOP_PLAYING, COOP_CLEAR, COOP_FAIL,
                 EXPLORE_SELECT, EXPLORE_PLAYING, EXPLORE_CLEAR, EXPLORE_FAIL }

    private static final Color BG = new Color(0x12233B);
    private static final Logger LOG = LoggerFactory.getLogger(GameScreen.class);
    private static final Color PANEL = new Color(0x1B3552);
    private static final Color PANEL_SEL = new Color(0x24486E);
    private static final Color BORDER = new Color(0x31506E);
    private static final Color ACCENT = new Color(0xFFE066);
    private static final Color GREEN = new Color(0x8FD05F);
    private static final Color RED = new Color(0xFF6B7D);
    private static final Color MUTED = new Color(0x9FB3C8);
    private static final Color WHITE = new Color(0xF2F6FA);

    private static final Font F_TITLE = new Font("Microsoft YaHei", Font.BOLD, 38);
    private static final Font F_H2 = new Font("Microsoft YaHei", Font.BOLD, 24);
    private static final Font F_CARD = new Font("Microsoft YaHei", Font.BOLD, 18);
    private static final Font F_BODY = new Font("Microsoft YaHei", Font.PLAIN, 13);
    private static final Font F_SMALL = new Font("Microsoft YaHei", Font.PLAIN, 12);
    private static final Font F_BUTTON = new Font("Microsoft YaHei", Font.BOLD, 14);
    private static final Font F_BIG = new Font("Microsoft YaHei", Font.BOLD, 44);

    private static final GameMode[] MENU_MODES = {
            GameMode.TIMED, GameMode.SURVIVAL, GameMode.ENDLESS, GameMode.LEVELS};
    /** 主菜单第 5 张卡「双人闯关」的下标（前 4 张依次对应 {@link #MENU_MODES}）。 */
    private static final int MENU_COOP_INDEX = MENU_MODES.length;
    /** 主菜单第 6 张卡「探索闯关」的下标。 */
    private static final int MENU_EXPLORE_INDEX = MENU_MODES.length + 1;
    /** 主菜单卡片总数：4 个单人模式 + 双人闯关 + 探索闯关。 */
    private static final int MENU_CARD_COUNT = MENU_MODES.length + 2;
    private static final String COOP_CARD_NAME = "双人闯关";
    private static final String COOP_CARD_DESC = "炎与霜双人合作：\n踩板升桥、跨元素池、同时进门";
    private static final String EXPLORE_CARD_NAME = "探索闯关";
    private static final String EXPLORE_CARD_DESC = "多屏宽地图 · 检查点重生\n三把武器 · 藤蔓墙 · 限时棘门";

    private final ModeRecords records;
    private final LevelProgressStore progressStore;
    private final Campaign campaign;
    /** 金币钱包与账本存档（coins.txt）。 */
    private final Wallet wallet;
    private final WalletStore walletStore;
    /** 皮肤拥有记录（skin-owned.txt）。 */
    private final SkinVault skinVault;
    /** 音乐播放器设置存档（audio-settings.txt）。 */
    private final AudioSettingsStore audioSettingsStore;
    /** 歌单（启动时扫描 audio/music/ 得到，之后不变）。 */
    private List<MusicTrack> musicTracks = List.of();
    /** 最近一次选中 / 正在播放的歌曲文件名（写入设置存档用）。 */
    private String selectedTrack = "";
    /** 换肤页购买确认框：-1 未打开，否则为待购买皮肤下标。 */
    private int buyConfirmIndex = -1;
    /** 从「购买并装备」按钮进入确认框时为 true：购买成功后直接回主菜单。 */
    private boolean buyThenExit;

    /** 是否已经看过游戏规则（首次启动时强制先看一遍；标记文件写在游戏数据目录）。 */
    private static final Path RULES_FLAG = GamePaths.of("rules-seen.txt");
    private boolean rulesSeen;
    /** 是否从主菜单主动打开规则页（决定底部按钮文案）。 */
    private boolean rulesFromMenu;

    private Phase phase = Phase.MENU;
    private int menuIndex = 0;
    private int stageIndex = 1;
    /** 换肤页的光标位置（与"已装备"是两回事：光标只是预览，Enter / 点击卡片才装备）。 */
    private int skinIndex = 0;

    private GameController controller;
    private FrameSnapshot lastSnap;
    /** 上一帧快照（用于比对金币 / 踩敌 / 受伤 / 达标 / 起跳 / 落地等事件并放音效）。 */
    private FrameSnapshot lastEventSnap;
    /** 倒计时提醒上一次响过的秒数（避免同一秒重复响）。 */
    private int warnSecond = -1;
    /** 上一次“按键瞬发”起跳音效的时刻：帧快照的 justJumped 在这个时间窗内不再重复响。 */
    private long lastJumpSoundAtMs = -10_000L;
    /** 起跳音效去重时间窗（毫秒）：按键瞬发与帧快照兜底只响一声。 */
    private static final long JUMP_SOUND_DEDUPE_MS = 120L;
    /** 主动放弃的二次确认窗口（毫秒）：第一次 Esc 只提示，窗口内再按一次才真正放弃。 */
    private static final long ABANDON_CONFIRM_MS = 2500L;
    /** 第一次 Esc 的时刻（0 = 未处于确认状态）。 */
    private long abandonArmedAtMs;
    /** 过关浮层出现时刻与已响过的星星数（星星逐颗"叮"一声）。 */
    private long clearOverlayAtMs;
    private int clearStarsSounded;
    /** 本局入账金币与入账后的余额（结算页 / 浮层显示用）。 */
    private int lastGainCoins;
    private int lastBalanceCoins;
    /** 音乐页光标与滚动起点。 */
    private int musicSelected;
    private int musicScroll;
    /** 跳跃键是否按着（按住不连跳）。 */
    private boolean jumpKeyHeld;
    private String notice = "";

    // 非关卡模式结算页数据
    private GameMode resultMode = GameMode.TIMED;
    private String resultTitle = "";
    private int resultCoins;
    private int resultScore;
    private double resultSurviveSec;
    private boolean resultNewRecord;

    // 关卡过关浮层数据
    private int clearStageNo = 1;
    private int clearStars;
    private int clearCoins;
    private double clearTimeSec;

    // ===== 双人闯关（独立模式，状态与单人模式完全分开） =====
    /** 双人闯关进度存档（coop-progress.txt）。 */
    private final CoopProgressStore coopProgressStore;
    private final CoopProgress coopProgress;
    /** 双人闯关控制器（仅 COOP_PLAYING / 结算前非空）。 */
    private CoopController coop;
    /** 当前显示的双人快照；结算后保留最后一帧用作浮层垫底。 */
    private CoopSnapshot coopSnap;
    /** 上一帧双人快照（比对晶石 / 护符 / 爱心 / 吊桥变化放音效）。 */
    private CoopSnapshot coopPrevSnap;
    /** 两位玩家的跳跃键是否按着（按住不连跳，也用于按键瞬发音效去重）。 */
    private boolean coopP1JumpHeld;
    private boolean coopP2JumpHeld;
    private long coopP1JumpAtMs = -10_000L;
    private long coopP2JumpAtMs = -10_000L;
    /** 双人过关浮层出现时刻与已响过的星星数。 */
    private long coopOverlayAtMs;
    private int coopStarsSounded;
    /** 双人选关页当前光标所在关号（1 起始）。 */
    private int coopIndex = 1;
    /** 双人结算数据。 */
    private int coopLevelNo = 1;
    private int coopStars;
    private int coopCrystals;
    private int coopCrystalTotal;
    private double coopTimeSec;
    private boolean coopNewBest;

    // ===== 探索闯关（独立模式，状态与其它模式完全分开） =====
    /** 探索闯关进度存档（explore-progress.txt）。 */
    private final ExploreProgressStore exploreProgressStore;
    private final ExploreProgress exploreProgress;
    /** 探索闯关控制器（仅 EXPLORE_PLAYING / 结算前非空）。 */
    private ExploreController explore;
    /** 当前显示的探索快照；结算后保留最后一帧用作浮层垫底。 */
    private ExploreSnapshot exploreSnap;
    /** 上一帧探索快照（比对金币 / 踩敌 / 受伤 / 检查点变化放音效）。 */
    private ExploreSnapshot explorePrevSnap;
    /** 跳跃键是否按着（按住不连跳，也用于按键瞬发音效去重）。 */
    private boolean exploreJumpHeld;
    private long exploreJumpAtMs = -10_000L;
    /** 探索闯关当前关卡编号与失败重试时要恢复的检查点（-1 = 从出生点）。 */
    private int exploreLevelNo = 1;
    private int exploreRetryCheckpoint = -1;
    /** 入口页选中的武器（D 阶段：三把全开，默认短刃；只记在内存里，不写存档）。 */
    private Weapon exploreWeapon = Weapon.SWORD;
    /** 选关页当前光标关卡（1 起；C1 选关页：←/→ 切换，结算后停在本局关卡）。 */
    private int exploreSelectIndex = 1;
    /** 探索闯关结算数据。 */
    private int exploreCoinsCollected;
    private int exploreCoinsTotal;
    private int explorePearlsCollected;
    private int explorePearlsTotal;
    private double exploreTimeSec;
    private boolean exploreNewBest;
    /** 结算评价：本局星数（0~3）、逐颗点亮已响过颗数、开始时刻（毫秒）。 */
    private int exploreStars;
    private int exploreStarsSounded;
    private long exploreClearAtMs;
    /** 结算后的下一关编号；0 表示没有可去的下一关（重玩本关）。 */
    private int exploreNextLevel;
    /** 结算小字：本局武器击败数 / 踩踏击杀数。 */
    private int exploreKills;
    private int exploreStomps;
    /** C2：本局结算时的藤蔓墙破坏情况（第 1 关 wallsTotal=0，不显示破墙统计）。 */
    private int exploreWallsBroken;
    private int exploreWallsTotal;
    /** C3：本关限时藤门座数（结算小字显示「棘门 n 座」；无棘门的关卡为 0 不显示）。 */
    private int exploreTimedGateCount;
    /** Tab 全屏地图是否打开（打开期间控制器暂停）。 */
    private boolean exploreMapOpen;
    /** Tab 键是否按着（防自动重复连开连关）。 */
    private boolean exploreTabHeld;

    private final Timer uiTimer;

    public GameScreen() {
        setPreferredSize(new Dimension(800, 600));
        setBackground(BG);
        setDoubleBuffered(true);
        setFocusable(true);

        // 所有存档与歌单都相对游戏数据目录（GamePaths.home()），不再依赖“当前工作目录”
        LOG.info("游戏数据目录: {}（当前工作目录: {}）", GamePaths.home(), Path.of("").toAbsolutePath());
        progressStore = new LevelProgressStore(GamePaths.of("progress-levels.txt"));
        progressStore.setNotifier(msg -> notice = msg);
        records = new ModeRecords(GamePaths.home());
        campaign = new Campaign(progressStore);

        // 双人闯关进度（coop-progress.txt）：坏档隔离并提示，从空进度开始
        coopProgressStore = new CoopProgressStore(GamePaths.of(CoopProgressStore.DEFAULT_FILE));
        coopProgressStore.setNotifier(msg -> notice = msg);
        coopProgress = coopProgressStore.loadOrFresh();

        // 探索闯关进度（explore-progress.txt）：坏档隔离并提示，从空进度开始
        exploreProgressStore = new ExploreProgressStore(GamePaths.of(ExploreProgressStore.DEFAULT_FILE));
        exploreProgressStore.setNotifier(msg -> notice = msg);
        exploreProgress = exploreProgressStore.loadOrFresh();

        // 金币账本、皮肤拥有记录
        walletStore = new WalletStore(GamePaths.of("coins.txt"));
        walletStore.setNotifier(msg -> notice = msg);
        wallet = new Wallet(walletStore.loadOrFresh());
        skinVault = new SkinVault(GamePaths.of(SkinVault.FILE), Skins.current());

        // 音乐设置 + 歌单扫描 + 音频引擎启动（无音频设备时自动静默降级，不影响游戏）
        audioSettingsStore = new AudioSettingsStore(GamePaths.of("audio-settings.txt"));
        audioSettingsStore.setNotifier(msg -> notice = msg);
        AudioSettings savedAudio = audioSettingsStore.loadOrFresh();
        musicTracks = MusicLibrary.scan(GamePaths.of(MusicLibrary.DIR));
        selectedTrack = savedAudio.trackFile();
        int startTrack = 0;
        for (int i = 0; i < musicTracks.size(); i++) {
            if (musicTracks.get(i).fileName().equals(selectedTrack)) {
                startTrack = i;
                break;
            }
        }
        musicSelected = startTrack;
        musicScroll = Math.max(0, startTrack - 4);
        AudioEngine.init(musicTracks.stream().map(MusicTrack::path).toList(),
                savedAudio.loopMode(), savedAudio.musicVolume(), savedAudio.sfxVolume(), savedAudio.muted());
        if (!musicTracks.isEmpty()) {
            AudioEngine.playIndex(startTrack);
            if (selectedTrack.isEmpty()) {
                selectedTrack = musicTracks.get(startTrack).fileName();
            }
        }

        // 初次进入游戏先展示规则页，看完后才进入主菜单
        rulesSeen = rulesFlagExists();
        if (!rulesSeen) {
            phase = Phase.RULES;
        }

        addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                onKeyPressed(e.getKeyCode());
            }

            @Override
            public void keyReleased(KeyEvent e) {
                onKeyReleased(e.getKeyCode());
            }
        });
        addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                onMouseClicked(e.getX(), e.getY());
            }
        });

        uiTimer = new Timer(16, e -> onUiTick());
        uiTimer.start();
    }

    // ===================== 每帧界面刷新（EDT） =====================

    private void onUiTick() {
        if (phase == Phase.PLAYING && controller != null) {
            FrameSnapshot snap = controller.snapshot();
            if (snap != null) {
                emitSnapshotSounds(snap);
                lastSnap = snap;
                if (snap.outcome() != GameState.Outcome.NONE) {
                    handleSettlement(snap);
                }
            }
        } else if (phase == Phase.CLEAR_OVERLAY) {
            tickClearStars();
        } else if (phase == Phase.COOP_PLAYING && coop != null) {
            CoopSnapshot snap = coop.snapshot();
            if (snap != null) {
                emitCoopSounds(snap);
                coopSnap = snap;
                if (snap.outcome() != GameState.Outcome.NONE) {
                    handleCoopSettlement(snap);
                }
            }
        } else if (phase == Phase.COOP_CLEAR) {
            tickCoopStars();
        } else if (phase == Phase.EXPLORE_PLAYING && explore != null) {
            ExploreSnapshot snap = explore.snapshot();
            if (snap != null) {
                emitExploreSounds(snap);
                exploreSnap = snap;
                if (snap.outcome() != GameState.Outcome.NONE) {
                    handleExploreSettlement(snap);
                }
            }
        } else if (phase == Phase.EXPLORE_CLEAR) {
            tickExploreStars();
        }
        repaint();
    }

    /**
     * 比对相邻两帧快照放玩法音效（视图层行为，不改模型）：
     * 起跳 / 落地读快照里的 justJumped、justLanded；金币 / 踩敌 / 受伤 / 达标用计数差分；
     * 剩余时间进入最后 10 秒时每秒响一次倒计时提醒。
     *
     * <p>起跳键按下时已经在 {@link #playJumpSoundInstantly()} 里瞬发过音效，这里只在
     * 时间窗之外兜底（例如提前按住跳跃键、落地瞬间才真正起跳的情况）。</p>
     */
    private void emitSnapshotSounds(FrameSnapshot snap) {
        FrameSnapshot prev = lastEventSnap;
        lastEventSnap = snap;
        if (prev == null) {
            return;
        }
        if (snap.justJumped() && System.currentTimeMillis() - lastJumpSoundAtMs > JUMP_SOUND_DEDUPE_MS) {
            AudioEngine.play(SoundId.JUMP);
        }
        if (snap.justLanded()) {
            AudioEngine.play(SoundId.LAND);
        }
        if (snap.coinsCollected() > prev.coinsCollected()) {
            AudioEngine.play(SoundId.COIN);
        }
        if (snap.stomps() > prev.stomps()) {
            AudioEngine.play(SoundId.STOMP);
        }
        if (snap.lives() < prev.lives()) {
            AudioEngine.play(SoundId.HURT);
        }
        if (!prev.targetReached() && snap.targetReached()) {
            AudioEngine.play(SoundId.GOAL);
        }
        double remain = snap.remainingMs();
        if (remain > 0 && remain <= 10_000.0) {
            int sec = (int) Math.ceil(remain / 1000.0);
            if (sec >= 1 && sec <= 10 && sec != warnSecond) {
                warnSecond = sec;
                AudioEngine.play(SoundId.WARNING);
            }
        } else if (remain > 10_000.0) {
            warnSecond = -1;
        }
    }

    /** 过关浮层：星星按 420ms 间隔逐颗点亮并各响一声（第一颗在 480ms 后）。 */
    private void tickClearStars() {
        long elapsed = System.currentTimeMillis() - clearOverlayAtMs;
        int want = elapsed < 480 ? 0 : (int) Math.min(clearStars, (elapsed - 480) / 420 + 1);
        while (clearStarsSounded < want) {
            clearStarsSounded++;
            AudioEngine.play(SoundId.STAR);
        }
    }

    /**
     * 结算入账：把本局实际拾取的金币计入钱包并落盘（所有模式一视同仁，失败 / 未完赛也保留已捡金币）。
     * 写盘失败时保留内存余额并通过 notice 提示。
     */
    private int creditCoins(int collected) {
        int gain = Math.max(0, collected);
        lastGainCoins = gain;
        lastBalanceCoins = gain > 0 ? wallet.credit(gain) : wallet.balance();
        if (gain > 0 && !walletStore.save(lastBalanceCoins)) {
            notice = "金币保存失败，余额仅在本次运行有效";
        }
        return lastBalanceCoins;
    }

    /** 一局结束：停止控制器，写入记录 / 进度 / 金币，切换结算页或浮层。 */
    private void handleSettlement(FrameSnapshot snap) {
        GameController finished = controller;
        controller = null;
        if (finished != null) {
            finished.stop();
        }
        GameMode mode = snap.mode();
        // 金币入账先于结算分支：不论胜负，本局捡到的金币都存入钱包
        creditCoins(snap.coinsCollected());
        if (mode.isLevelMode()) {
            StageSpec spec = LevelCatalog.stage(snap.stageNumber());
            if (snap.outcome() == GameState.Outcome.CLEARED) {
                double timeSec = LevelProgress.round1(snap.elapsedMs() / 1000.0);
                int stars = LevelProgress.computeStars(spec, snap.coinsCollected(), snap.remainingMs());
                boolean saved = campaign.onCleared(snap.stageNumber(), stars, snap.coinsCollected(), timeSec);
                if (!saved) {
                    notice = "进度保存失败，已保留旧档";
                }
                clearStageNo = snap.stageNumber();
                clearStars = stars;
                clearCoins = snap.coinsCollected();
                clearTimeSec = timeSec;
                clearOverlayAtMs = System.currentTimeMillis();
                clearStarsSounded = 0;
                AudioEngine.play(SoundId.CLEAR);
                phase = Phase.CLEAR_OVERLAY;
            } else {
                AudioEngine.play(SoundId.FAIL);
                phase = Phase.FAIL_OVERLAY;
            }
            return;
        }
        resultMode = mode;
        resultCoins = snap.coinsCollected();
        resultScore = snap.score();
        switch (mode) {
            case TIMED -> {
                resultTitle = "时间到！";
                resultNewRecord = records.submit(GameMode.TIMED, resultCoins);
                AudioEngine.play(SoundId.CLEAR);
            }
            case SURVIVAL -> {
                resultTitle = "爱心用完啦";
                resultSurviveSec = Math.floor(Math.max(0, snap.elapsedMs()) / 1000.0);
                resultNewRecord = records.submit(GameMode.SURVIVAL, (int) resultSurviveSec);
                AudioEngine.play(SoundId.FAIL);
            }
            case ENDLESS -> {
                resultTitle = "结算完成";
                resultNewRecord = records.submit(GameMode.ENDLESS, resultCoins);
                AudioEngine.play(SoundId.CLEAR);
            }
            default -> resultTitle = "结束";
        }
        phase = Phase.RESULT;
    }

    // ===================== 流程控制 =====================

    private void stopController() {
        if (controller != null) {
            controller.stop();
            controller = null;
        }
    }

    private void startMode(GameMode mode) {
        if (mode.isLevelMode()) {
            stageIndex = Math.min(Math.max(1, stageIndex), campaign.progress().unlocked());
            stageIndex = Math.min(stageIndex, campaign.progress().unlocked());
            phase = Phase.STAGE_SELECT;
            return;
        }
        launch(mode, null);
    }

    private void startStage(int stageNumber) {
        if (stageNumber < 1 || stageNumber > LevelCatalog.STAGE_COUNT) {
            return;
        }
        if (!campaign.progress().isUnlocked(stageNumber)) {
            return;
        }
        StageSpec spec = campaign.start(stageNumber);
        stageIndex = stageNumber;
        launch(GameMode.LEVELS, spec);
    }

    private void launch(GameMode mode, StageSpec stage) {
        stopController();
        notice = "";
        abandonArmedAtMs = 0;
        controller = new GameController(mode, stage);
        controller.input().clear();
        lastSnap = controller.snapshot();
        lastEventSnap = null;
        warnSecond = -1;
        lastJumpSoundAtMs = -10_000L;
        jumpKeyHeld = false;
        controller.start();
        phase = Phase.PLAYING;
    }

    private void toStageSelect() {
        stopController();
        phase = Phase.STAGE_SELECT;
        int unlocked = campaign.progress().unlocked();
        if (stageIndex > unlocked) {
            stageIndex = unlocked;
        }
        if (stageIndex < 1) {
            stageIndex = 1;
        }
    }

    // ===================== 规则页 =====================

    private static boolean rulesFlagExists() {
        try {
            return Files.exists(RULES_FLAG);
        } catch (RuntimeException e) {
            return false;
        }
    }

    private void markRulesSeen() {
        if (rulesSeen) {
            return;
        }
        rulesSeen = true;
        try {
            Files.writeString(RULES_FLAG, "DEEPREEF 1\n");
        } catch (Exception e) {
            // 写标记失败时下次启动会再展示一次规则页，不影响游戏
        }
    }

    private void openRules() {
        rulesFromMenu = true;
        phase = Phase.RULES;
    }

    private void dismissRules() {
        AudioEngine.play(SoundId.UI_CONFIRM);
        markRulesSeen();
        rulesFromMenu = false;
        phase = Phase.MENU;
    }

    /** Esc：无限模式 / 已达标关卡直接结算；其余情况需连按两次 Esc 确认后才放弃本局。 */
    private void handlePlayEscape() {
        if (controller == null) {
            return;
        }
        GameMode mode = controller.mode();
        if (mode == GameMode.ENDLESS) {
            controller.input().requestEnd();
            return;
        }
        if (mode == GameMode.LEVELS) {
            FrameSnapshot snap = controller.snapshot();
            if (snap != null && snap.targetReached()) {
                // 已达标但未结算：Esc 视为结算（写入进度后返回选关页）
                controller.input().requestEnd();
                return;
            }
        }
        // 放弃本局：第一次 Esc 只弹提示，2.5 秒内再按一次才真正退出（已捡金币照常入账）
        if (!armAbandonConfirm()) {
            return;
        }
        FrameSnapshot snap = controller.snapshot();
        if (snap != null) {
            creditCoins(snap.coinsCollected());
        }
        stopController();
        phase = mode == GameMode.LEVELS ? Phase.STAGE_SELECT : Phase.MENU;
    }

    /**
     * 放弃确认：第一次调用只记录时刻并放提示音（返回 false）；窗口内再次调用返回 true，表示可以真正放弃。
     */
    private boolean armAbandonConfirm() {
        long now = System.currentTimeMillis();
        if (abandonArmedAtMs > 0 && now - abandonArmedAtMs <= ABANDON_CONFIRM_MS) {
            abandonArmedAtMs = 0;
            return true;
        }
        abandonArmedAtMs = now;
        AudioEngine.play(SoundId.UI_BACK);
        return false;
    }

    /** 放弃提示条是否还在有效期内（绘制用）。 */
    private boolean abandonConfirmActive() {
        return abandonArmedAtMs > 0
                && System.currentTimeMillis() - abandonArmedAtMs <= ABANDON_CONFIRM_MS;
    }

    private void clearNext() {
        if (clearStageNo >= LevelCatalog.STAGE_COUNT) {
            phase = Phase.SUMMARY;
        } else if (campaign.progress().isUnlocked(clearStageNo + 1)) {
            startStage(clearStageNo + 1);
        } else {
            phase = Phase.STAGE_SELECT;
        }
    }

    // ===================== 双人闯关 =====================

    /** 主菜单第 {@code index} 张卡：前 4 张进单人模式，第 5 张双人闯关，第 6 张探索闯关。 */
    private void startMenuCard(int index) {
        if (index == MENU_COOP_INDEX) {
            openCoopSelect();
        } else if (index == MENU_EXPLORE_INDEX) {
            openExploreSelect();
        } else {
            startMode(MENU_MODES[index]);
        }
    }

    private void stopCoop() {
        if (coop != null) {
            coop.stop();
            coop = null;
        }
    }

    /** 进入双人选关页：默认把光标停到已解锁的最高关（通常是刚解锁的下一关）。 */
    private void openCoopSelect() {
        stopController();
        stopCoop();
        coopSnap = null;
        coopPrevSnap = null;
        int unlockedMax = 1;
        for (int n = 2; n <= CoopCatalog.LEVEL_COUNT; n++) {
            if (coopProgress.isUnlocked(n)) {
                unlockedMax = n;
            }
        }
        coopIndex = unlockedMax;
        notice = "";
        phase = Phase.COOP_SELECT;
    }

    /** 放弃当前双人关卡 / 离开浮层，回到双人选关页。 */
    private void backToCoopSelect() {
        stopCoop();
        coopSnap = null;
        coopPrevSnap = null;
        coopIndex = Math.max(1, Math.min(CoopCatalog.LEVEL_COUNT, coopIndex));
        phase = Phase.COOP_SELECT;
    }

    /** 当前双人关卡是否有已解锁的下一关。 */
    private boolean coopHasNextLevel() {
        return coopLevelNo < CoopCatalog.LEVEL_COUNT && coopProgress.isUnlocked(coopLevelNo + 1);
    }

    /** 过关浮层 Enter：有下一关就直接进下一关（最后一关或未解锁时重玩本关）。 */
    private void coopNextOrReplay() {
        if (coopHasNextLevel()) {
            startCoop(coopLevelNo + 1);
        } else {
            startCoop(coopLevelNo);
        }
    }

    /** 开始（或重开）双人闯关第 {@code levelNumber} 关。 */
    private void startCoop(int levelNumber) {
        int n = Math.max(1, Math.min(CoopCatalog.LEVEL_COUNT, levelNumber));
        stopController();
        stopCoop();
        notice = "";
        CoopLevel level = CoopCatalog.level(n);
        coopLevelNo = n;
        coopIndex = n;
        coop = new CoopController(level);
        coop.input(0).clear();
        coop.input(1).clear();
        coopSnap = coop.snapshot();
        coopPrevSnap = null;
        coopP1JumpHeld = false;
        coopP2JumpHeld = false;
        coopP1JumpAtMs = -10_000L;
        coopP2JumpAtMs = -10_000L;
        abandonArmedAtMs = 0;
        coop.start();
        phase = Phase.COOP_PLAYING;
    }

    /** 比对相邻两帧双人快照放音效：起跳（兜底）/ 落地 / 晶石 / 护符 / 受伤 / 吊桥升起。 */
    private void emitCoopSounds(CoopSnapshot snap) {
        CoopSnapshot prev = coopPrevSnap;
        coopPrevSnap = snap;
        if (prev == null) {
            return;
        }
        long now = System.currentTimeMillis();
        if (snap.p1().justJumped() || snap.p2().justJumped()) {
            long last = Math.max(coopP1JumpAtMs, coopP2JumpAtMs);
            if (now - last > JUMP_SOUND_DEDUPE_MS) {
                AudioEngine.play(SoundId.JUMP);
            }
        }
        if (snap.p1().justLanded() || snap.p2().justLanded()) {
            AudioEngine.play(SoundId.LAND);
        }
        if (snap.crystalsCollected() > prev.crystalsCollected()) {
            AudioEngine.play(SoundId.COIN);
        }
        if (prev.charmOnField() && !snap.charmOnField() && snap.charmHolder() >= 0) {
            AudioEngine.play(SoundId.EQUIP);
        }
        if (snap.lives() < prev.lives()) {
            AudioEngine.play(SoundId.HURT);
        }
        if ((snap.bridgeMask() & ~prev.bridgeMask()) != 0) {
            AudioEngine.play(SoundId.UI_MOVE);
        }
    }

    /** 双人过关浮层：星星按 420ms 间隔逐颗点亮并各响一声。 */
    private void tickCoopStars() {
        long elapsed = System.currentTimeMillis() - coopOverlayAtMs;
        int want = elapsed < 480 ? 0 : (int) Math.min(coopStars, (elapsed - 480) / 420 + 1);
        while (coopStarsSounded < want) {
            coopStarsSounded++;
            AudioEngine.play(SoundId.STAR);
        }
    }

    /** 双人本局结束：停控制器、记录最佳进度并落盘，切到过关 / 失败浮层。 */
    private void handleCoopSettlement(CoopSnapshot snap) {
        CoopController finished = coop;
        coop = null;
        if (finished != null) {
            finished.stop();
        }
        coopLevelNo = snap.levelNumber();
        coopTimeSec = Math.round(snap.elapsedMs() / 100.0) / 10.0;
        coopCrystals = snap.crystalsCollected();
        coopCrystalTotal = snap.crystalsTotal();
        if (snap.outcome() == GameState.Outcome.CLEARED) {
            CoopLevel level = CoopCatalog.level(coopLevelNo);
            int stars = CoopProgress.computeStars(level, coopTimeSec, coopCrystals);
            boolean changed = coopProgress.recordClear(coopLevelNo, stars, coopTimeSec, coopCrystals);
            if (changed && !coopProgressStore.save(coopProgress)) {
                notice = "双人闯关进度保存失败，旧存档已保留";
            }
            coopStars = stars;
            coopNewBest = changed;
            coopOverlayAtMs = System.currentTimeMillis();
            coopStarsSounded = 0;
            AudioEngine.play(SoundId.CLEAR);
            phase = Phase.COOP_CLEAR;
        } else {
            coopStars = 0;
            coopNewBest = false;
            AudioEngine.play(SoundId.FAIL);
            phase = Phase.COOP_FAIL;
        }
    }

    private String coopRecordText() {
        if (coopProgress.clearedCount() <= 0) {
            return "★ 0 / " + CoopCatalog.MAX_STARS + " · 尚未通关";
        }
        return "★ " + coopProgress.totalStars() + " / " + CoopCatalog.MAX_STARS
                + "\n已通关 " + coopProgress.clearedCount() + " / " + CoopCatalog.LEVEL_COUNT + " 关";
    }

    // ===================== 探索闯关 =====================

    /** 停止探索控制器前先把本局探索位图并入存档（有新增才落盘，失败保留旧档并提示）。 */
    private void stopExplore() {
        if (explore != null) {
            boolean fogChanged = mergeExploreFog(explore.snapshot());
            if (fogChanged && !exploreProgressStore.save(exploreProgress)) {
                notice = "探索闯关进度保存失败，旧存档已保留";
            }
            explore.stop();
            explore = null;
        }
    }

    /** 把快照里的探索位图并入内存进度，返回是否有新增格子。 */
    private boolean mergeExploreFog(ExploreSnapshot snap) {
        return snap != null && snap.fog() != null
                && exploreProgress.mergeExplored(snap.levelNumber(), snap.fog().explored());
    }

    /** 进入探索闯关选关页（光标停在 1..LEVEL_COUNT 范围内）。 */
    private void openExploreSelect() {
        stopController();
        stopCoop();
        notice = "";
        stopExplore(); // 停控制器前会把本局迷雾并入存档；写盘失败时 notice 会保留提示
        exploreSnap = null;
        explorePrevSnap = null;
        exploreRetryCheckpoint = -1;
        exploreMapOpen = false;
        exploreTabHeld = false;
        exploreSelectIndex = Math.max(1, Math.min(ExploreCatalog.LEVEL_COUNT, exploreSelectIndex));
        phase = Phase.EXPLORE_SELECT;
    }

    /** 从关卡出生点开始第 {@code levelNumber} 关。 */
    private void startExplore(int levelNumber) {
        startExplore(levelNumber, -1);
    }

    /** 开始（或重试）探索闯关第 {@code levelNumber} 关；{@code startCheckpoint} ≥ 0 时从该检查点开始。 */
    private void startExplore(int levelNumber, int startCheckpoint) {
        startExplore(levelNumber, startCheckpoint, exploreWeapon);
    }

    /** 开始（或重试）探索闯关第 {@code levelNumber} 关，并带入指定武器。 */
    private void startExplore(int levelNumber, int startCheckpoint, Weapon weapon) {
        int n = Math.max(1, Math.min(ExploreCatalog.LEVEL_COUNT, levelNumber));
        stopController();
        stopCoop();
        notice = "";
        stopExplore(); // 停旧局时先保存旧局迷雾，再开新局
        ExploreLevel level = ExploreCatalog.level(n);
        exploreLevelNo = n;
        exploreSelectIndex = n;
        exploreRetryCheckpoint = startCheckpoint;
        exploreWeapon = weapon == null ? Weapon.SWORD : weapon;
        // 恢复该关已探索的迷雾位图（重进 / 失败重试 / 中途退出再进都保留已点亮区域）
        explore = new ExploreController(level, startCheckpoint, exploreProgress.exploredOf(n), exploreWeapon);
        explore.input().clear();
        exploreSnap = explore.snapshot();
        explorePrevSnap = null;
        exploreJumpHeld = false;
        exploreJumpAtMs = -10_000L;
        exploreMapOpen = false;
        exploreTabHeld = false;
        abandonArmedAtMs = 0;
        explore.start();
        phase = Phase.EXPLORE_PLAYING;
    }

    /** 比对相邻两帧探索快照放音效：起跳（兜底）/ 落地 / 金币 / 踩敌 / 受伤 / 检查点激活。 */
    private void emitExploreSounds(ExploreSnapshot snap) {
        ExploreSnapshot prev = explorePrevSnap;
        explorePrevSnap = snap;
        if (prev == null) {
            return;
        }
        long now = System.currentTimeMillis();
        if (snap.justJumped() && now - exploreJumpAtMs > JUMP_SOUND_DEDUPE_MS) {
            AudioEngine.play(SoundId.JUMP);
        }
        if (snap.justLanded()) {
            AudioEngine.play(SoundId.LAND);
        }
        if (snap.coinsCollected() > prev.coinsCollected()) {
            AudioEngine.play(SoundId.COIN);
        }
        if (snap.stomps() > prev.stomps()) {
            AudioEngine.play(SoundId.STOMP);
        }
        if (snap.lives() < prev.lives()) {
            AudioEngine.play(SoundId.HURT);
        }
        if (snap.activeCheckpoint() != prev.activeCheckpoint() && snap.activeCheckpoint() >= 0) {
            AudioEngine.play(SoundId.EQUIP);
        }
        if (snap.pearlsCollected() > prev.pearlsCollected()) {
            AudioEngine.play(SoundId.STAR);
        }
        if (keyCountOf(snap) > keyCountOf(prev)) {
            AudioEngine.play(SoundId.EQUIP);
        }
        // A 阶段战斗音效：短刃 / 长枪起手帧、短弓出箭帧、命中（weaponKills 增加）、空箭袋按 J
        ExploreSnapshot.WeaponView curW = snap.weapon();
        ExploreSnapshot.WeaponView prevW = prev.weapon();
        if (curW != null && curW.weapon() != null) {
            int curFrame = curW.attackFrame();
            int prevFrame = prevW == null ? -1 : prevW.attackFrame();
            boolean frameAdvanced = curFrame >= 0 && curFrame != prevFrame;
            if (curW.weapon() == Weapon.BOW) {
                if (frameAdvanced && curFrame == Weapon.BOW.startup()) {
                    AudioEngine.play(SoundId.BOW);
                }
            } else if (frameAdvanced && curFrame == 0) {
                AudioEngine.play(curW.weapon() == Weapon.SPEAR ? SoundId.THRUST : SoundId.SWING);
            }
        }
        if (snap.weaponKills() > prev.weaponKills()) {
            AudioEngine.play(SoundId.HIT);
        }
        // C4：破墙 / 撞墙 / 棘门开关（全部用快照差分，不改模型与控制器）
        if (snap.wallsBroken() > prev.wallsBroken()) {
            AudioEngine.play(SoundId.WALL_BREAK);
        } else if (snap.wallHits() > prev.wallHits()) {
            AudioEngine.play(SoundId.HIT);
        }
        List<ExploreSnapshot.TimedGateView> curGates = snap.timedGates();
        List<ExploreSnapshot.TimedGateView> prevGates = prev.timedGates();
        if (curGates != null && prevGates != null && curGates.size() == prevGates.size()) {
            for (int i = 0; i < curGates.size(); i++) {
                if (curGates.get(i).open() == prevGates.get(i).open()) {
                    continue;
                }
                AudioEngine.play(curGates.get(i).open() ? SoundId.GATE_OPEN : SoundId.GATE_CLOSE);
                break;
            }
        }
        if (snap.attackDenied() && !prev.attackDenied()) {
            AudioEngine.play(SoundId.UI_BACK);
        }
        // C3：踩上压力板的上升沿播提示音（platePressedAtMs 只在踩上那一帧更新）
        if (snap.platePressedAtMs() > prev.platePressedAtMs()) {
            AudioEngine.play(SoundId.STAR);
        }
    }

    private static int keyCountOf(ExploreSnapshot snap) {
        int n = 0;
        for (ExploreSnapshot.KeyView kv : snap.keys()) {
            if (kv.collected()) {
                n++;
            }
        }
        return n;
    }

    /** 探索过关浮层：星星逐颗点亮并各响一声（首颗 480ms 后、每颗间隔 420ms，与双人评星一致）。 */
    private void tickExploreStars() {
        long elapsed = System.currentTimeMillis() - exploreClearAtMs;
        int want = elapsed < 480 ? 0 : (int) Math.min(exploreStars, (elapsed - 480) / 420 + 1);
        while (exploreStarsSounded < want) {
            exploreStarsSounded++;
            AudioEngine.play(SoundId.STAR);
        }
    }

    /** 探索本局结束：停控制器、记录星级评价与探索迷雾并落盘，切到过关 / 失败浮层。 */
    private void handleExploreSettlement(ExploreSnapshot snap) {
        ExploreController finished = explore;
        explore = null;
        boolean fogChanged = false;
        if (finished != null) {
            fogChanged = mergeExploreFog(finished.snapshot());
            finished.stop();
        }
        exploreLevelNo = snap.levelNumber();
        exploreTimeSec = Math.round(snap.elapsedMs() / 100.0) / 10.0;
        exploreCoinsCollected = snap.coinsCollected();
        exploreCoinsTotal = snap.coinsTotal();
        explorePearlsCollected = snap.pearlsCollected();
        explorePearlsTotal = snap.pearlsTotal();
        exploreKills = snap.weaponKills();
        exploreStomps = snap.stomps();
        exploreWallsBroken = snap.wallsBroken();
        exploreWallsTotal = snap.wallsTotal();
        exploreTimedGateCount = snap.timedGates().size();
        exploreMapOpen = false;
        exploreTabHeld = false;
        exploreSelectIndex = exploreLevelNo;
        // 金币入账：探索与其它模式一致，胜负都保留本局捡到的金币
        creditCoins(exploreCoinsCollected);
        if (snap.outcome() == GameState.Outcome.CLEARED) {
            ExploreLevel level = ExploreCatalog.level(exploreLevelNo);
            int stars = ExploreProgress.computeStars(level, exploreTimeSec, explorePearlsCollected);
            boolean changed = exploreProgress.recordClear(exploreLevelNo, stars, exploreTimeSec,
                    exploreCoinsCollected, explorePearlsCollected);
            if ((changed || fogChanged) && !exploreProgressStore.save(exploreProgress)) {
                notice = "探索闯关进度保存失败，旧存档已保留";
            }
            exploreNewBest = changed;
            exploreStars = stars;
            exploreStarsSounded = 0;
            exploreClearAtMs = System.currentTimeMillis();
            exploreNextLevel = exploreLevelNo < ExploreCatalog.LEVEL_COUNT
                    && exploreProgress.isUnlocked(exploreLevelNo + 1) ? exploreLevelNo + 1 : 0;
            exploreRetryCheckpoint = -1;
            AudioEngine.play(SoundId.CLEAR);
            phase = Phase.EXPLORE_CLEAR;
        } else {
            if (fogChanged && !exploreProgressStore.save(exploreProgress)) {
                notice = "探索闯关进度保存失败，旧存档已保留";
            }
            exploreNewBest = false;
            exploreStars = 0;
            exploreStarsSounded = 0;
            exploreNextLevel = 0;
            // 失败后重试从最近激活的检查点开始
            exploreRetryCheckpoint = snap.activeCheckpoint();
            AudioEngine.play(SoundId.FAIL);
            phase = Phase.EXPLORE_FAIL;
        }
    }

    /** 主菜单探索卡片记录：与双人卡片同风格（总星数 + 已通关关数）。 */
    private String exploreRecordText() {
        if (exploreProgress.clearedCount() <= 0) {
            return "★ 0 / " + ExploreCatalog.MAX_STARS + " · 尚未通关";
        }
        return "★ " + exploreProgress.totalStars() + " / " + ExploreCatalog.MAX_STARS
                + "\n已通关 " + exploreProgress.clearedCount() + " / " + ExploreCatalog.LEVEL_COUNT + " 关";
    }

    // ===================== 键盘 =====================

    private void onKeyPressed(int code) {
        switch (phase) {
            case RULES -> {
                if (code == KeyEvent.VK_ENTER || code == KeyEvent.VK_SPACE || code == KeyEvent.VK_ESCAPE) {
                    dismissRules();
                }
            }
            case MENU -> handleMenuKey(code);
            case STAGE_SELECT -> handleStageSelectKey(code);
            case SKIN_SELECT -> handleSkinSelectKey(code);
            case MUSIC -> handleMusicKey(code);
            case PLAYING -> handlePlayingKey(code);
            case CLEAR_OVERLAY -> {
                if (code == KeyEvent.VK_ENTER) {
                    AudioEngine.play(SoundId.UI_CONFIRM);
                    clearNext();
                } else if (code == KeyEvent.VK_R) {
                    AudioEngine.play(SoundId.UI_CONFIRM);
                    startStage(clearStageNo);
                } else if (code == KeyEvent.VK_ESCAPE) {
                    AudioEngine.play(SoundId.UI_BACK);
                    toStageSelect();
                }
            }
            case FAIL_OVERLAY -> {
                if (code == KeyEvent.VK_ENTER || code == KeyEvent.VK_R) {
                    AudioEngine.play(SoundId.UI_CONFIRM);
                    startStage(campaign.currentStage());
                } else if (code == KeyEvent.VK_ESCAPE) {
                    AudioEngine.play(SoundId.UI_BACK);
                    toStageSelect();
                }
            }
            case RESULT -> {
                if (code == KeyEvent.VK_ENTER || code == KeyEvent.VK_R) {
                    AudioEngine.play(SoundId.UI_CONFIRM);
                    launch(resultMode, null);
                } else if (code == KeyEvent.VK_ESCAPE) {
                    AudioEngine.play(SoundId.UI_BACK);
                    phase = Phase.MENU;
                }
            }
            case SUMMARY -> {
                if (code == KeyEvent.VK_ENTER) {
                    AudioEngine.play(SoundId.UI_CONFIRM);
                    toStageSelect();
                } else if (code == KeyEvent.VK_ESCAPE) {
                    AudioEngine.play(SoundId.UI_BACK);
                    phase = Phase.MENU;
                }
            }
            case COOP_SELECT -> handleCoopSelectKey(code);
            case COOP_PLAYING -> handleCoopPlayingKey(code);
            case COOP_CLEAR -> {
                if (code == KeyEvent.VK_ENTER || code == KeyEvent.VK_SPACE) {
                    AudioEngine.play(SoundId.UI_CONFIRM);
                    coopNextOrReplay();
                } else if (code == KeyEvent.VK_R) {
                    AudioEngine.play(SoundId.UI_CONFIRM);
                    startCoop(coopLevelNo);
                } else if (code == KeyEvent.VK_ESCAPE) {
                    AudioEngine.play(SoundId.UI_BACK);
                    backToCoopSelect();
                }
            }
            case COOP_FAIL -> {
                if (code == KeyEvent.VK_ENTER || code == KeyEvent.VK_R) {
                    AudioEngine.play(SoundId.UI_CONFIRM);
                    startCoop(coopLevelNo);
                } else if (code == KeyEvent.VK_ESCAPE) {
                    AudioEngine.play(SoundId.UI_BACK);
                    backToCoopSelect();
                }
            }
            case EXPLORE_SELECT -> handleExploreSelectKey(code);
            case EXPLORE_PLAYING -> handleExplorePlayingKey(code);
            case EXPLORE_CLEAR -> {
                if (code == KeyEvent.VK_ENTER || code == KeyEvent.VK_SPACE) {
                    AudioEngine.play(SoundId.UI_CONFIRM);
                    if (exploreNextLevel > 0) {
                        startExplore(exploreNextLevel, -1, exploreWeapon);
                    } else {
                        startExplore(exploreLevelNo);
                    }
                } else if (code == KeyEvent.VK_R) {
                    AudioEngine.play(SoundId.UI_CONFIRM);
                    startExplore(exploreLevelNo);
                } else if (code == KeyEvent.VK_ESCAPE) {
                    AudioEngine.play(SoundId.UI_BACK);
                    openExploreSelect();
                }
            }
            case EXPLORE_FAIL -> {
                if (code == KeyEvent.VK_ENTER || code == KeyEvent.VK_R) {
                    AudioEngine.play(SoundId.UI_CONFIRM);
                    startExplore(exploreLevelNo, exploreRetryCheckpoint);
                } else if (code == KeyEvent.VK_ESCAPE) {
                    AudioEngine.play(SoundId.UI_BACK);
                    openExploreSelect();
                }
            }
        }
    }

    private void handleMenuKey(int code) {
        if (code == KeyEvent.VK_LEFT || code == KeyEvent.VK_A) {
            menuIndex = (menuIndex + MENU_CARD_COUNT - 1) % MENU_CARD_COUNT;
            AudioEngine.play(SoundId.UI_MOVE);
        } else if (code == KeyEvent.VK_RIGHT || code == KeyEvent.VK_D) {
            menuIndex = (menuIndex + 1) % MENU_CARD_COUNT;
            AudioEngine.play(SoundId.UI_MOVE);
        } else if (code == KeyEvent.VK_ENTER || code == KeyEvent.VK_SPACE) {
            AudioEngine.play(SoundId.UI_CONFIRM);
            startMenuCard(menuIndex);
        } else if (code == KeyEvent.VK_1) {
            menuIndex = 0;
            AudioEngine.play(SoundId.UI_CONFIRM);
            startMode(GameMode.TIMED);
        } else if (code == KeyEvent.VK_2) {
            menuIndex = 1;
            AudioEngine.play(SoundId.UI_CONFIRM);
            startMode(GameMode.SURVIVAL);
        } else if (code == KeyEvent.VK_3) {
            menuIndex = 2;
            AudioEngine.play(SoundId.UI_CONFIRM);
            startMode(GameMode.ENDLESS);
        } else if (code == KeyEvent.VK_4) {
            menuIndex = 3;
            AudioEngine.play(SoundId.UI_CONFIRM);
            startMode(GameMode.LEVELS);
        } else if (code == KeyEvent.VK_5) {
            menuIndex = MENU_COOP_INDEX;
            AudioEngine.play(SoundId.UI_CONFIRM);
            openCoopSelect();
        } else if (code == KeyEvent.VK_6) {
            menuIndex = MENU_EXPLORE_INDEX;
            AudioEngine.play(SoundId.UI_CONFIRM);
            openExploreSelect();
        } else if (code == KeyEvent.VK_H) {
            AudioEngine.play(SoundId.UI_MOVE);
            openRules();
        } else if (code == KeyEvent.VK_C) {
            AudioEngine.play(SoundId.UI_MOVE);
            openSkinSelect();
        } else if (code == KeyEvent.VK_M) {
            AudioEngine.play(SoundId.UI_MOVE);
            openMusicPage();
        }
    }

    // ===================== 换肤页（含金币购买） =====================

    private void openSkinSelect() {
        skinIndex = Skins.currentIndex();
        buyConfirmIndex = -1;
        buyThenExit = false;
        notice = "";
        phase = Phase.SKIN_SELECT;
    }

    /** 把光标所在皮肤设为当前皮肤（写 skin-choice.txt，失败静默忽略）。 */
    private void equipCursorSkin() {
        Skins.selectIndex(skinIndex);
        notice = "已装备皮肤：" + Skins.current().name();
    }

    /**
     * 光标所在皮肤的 Enter / 点击行为：已拥有 → 装备；未拥有 → 打开购买确认框。
     *
     * @param exitAfterEquip true 表示由「装备并返回 / 购买并装备」按钮触发，成功后回主菜单
     */
    private void activateSkinCursor(boolean exitAfterEquip) {
        Skin s = Skins.ALL.get(skinIndex);
        if (!skinVault.isOwned(s)) {
            buyConfirmIndex = skinIndex;
            buyThenExit = exitAfterEquip;
            notice = "";
            AudioEngine.play(SoundId.UI_CONFIRM);
            return;
        }
        equipCursorSkin();
        AudioEngine.play(SoundId.EQUIP);
        if (exitAfterEquip) {
            phase = Phase.MENU;
        }
    }

    /** 确认购买：扣金币 → 写钱包存档 → 写入拥有列表 → 自动装备；任一步失败都回滚并提示。 */
    private void confirmBuySkin() {
        int idx = buyConfirmIndex;
        boolean exitAfter = buyThenExit;
        buyConfirmIndex = -1;
        buyThenExit = false;
        if (idx < 0 || idx >= Skins.ALL.size()) {
            return;
        }
        Skin s = Skins.ALL.get(idx);
        if (skinVault.isOwned(s)) {
            skinIndex = idx;
            equipCursorSkin();
            AudioEngine.play(SoundId.EQUIP);
            if (exitAfter) {
                phase = Phase.MENU;
            }
            return;
        }
        int price = s.price();
        if (!wallet.trySpend(price)) {
            notice = "金币不足：还差 " + (price - wallet.balance()) + " 金币";
            AudioEngine.play(SoundId.UI_BACK);
            return;
        }
        if (!walletStore.save(wallet.balance())) {
            wallet.credit(price); // 写盘失败：把刚扣的金币还回内存钱包
            notice = "金币存档写入失败，购买已取消";
            AudioEngine.play(SoundId.UI_BACK);
            return;
        }
        boolean vaultSaved = skinVault.grant(s);
        skinIndex = idx;
        Skins.selectIndex(idx);
        AudioEngine.play(SoundId.EQUIP);
        notice = vaultSaved
                ? "购买成功并已装备：" + s.name() + "（-" + price + " 金币，余额 " + wallet.balance() + "）"
                : "已购买并装备，但拥有记录写入失败，下次启动可能需要重新购买";
        if (exitAfter) {
            phase = Phase.MENU;
        }
    }

    private void handleBuyConfirmKey(int code) {
        if (code == KeyEvent.VK_ENTER || code == KeyEvent.VK_Y) {
            confirmBuySkin();
        } else if (code == KeyEvent.VK_ESCAPE || code == KeyEvent.VK_N) {
            buyConfirmIndex = -1;
            buyThenExit = false;
            AudioEngine.play(SoundId.UI_BACK);
        }
    }

    private void handleSkinSelectKey(int code) {
        if (buyConfirmIndex >= 0) {
            handleBuyConfirmKey(code);
            return;
        }
        int n = Skins.ALL.size();
        int cols = Math.max(1, SKIN_COLS);
        if (code == KeyEvent.VK_LEFT || code == KeyEvent.VK_A) {
            skinIndex = (skinIndex + n - 1) % n;
            AudioEngine.play(SoundId.UI_MOVE);
        } else if (code == KeyEvent.VK_RIGHT || code == KeyEvent.VK_D) {
            skinIndex = (skinIndex + 1) % n;
            AudioEngine.play(SoundId.UI_MOVE);
        } else if (code == KeyEvent.VK_UP || code == KeyEvent.VK_W) {
            skinIndex = (skinIndex + n - cols % n) % n;
            AudioEngine.play(SoundId.UI_MOVE);
        } else if (code == KeyEvent.VK_DOWN || code == KeyEvent.VK_S) {
            skinIndex = (skinIndex + cols) % n;
            AudioEngine.play(SoundId.UI_MOVE);
        } else if (code == KeyEvent.VK_ENTER || code == KeyEvent.VK_SPACE) {
            activateSkinCursor(true);
        } else if (code == KeyEvent.VK_ESCAPE || code == KeyEvent.VK_C) {
            AudioEngine.play(SoundId.UI_BACK);
            phase = Phase.MENU;
        }
    }

    // ===================== 音乐播放器页 =====================

    private void openMusicPage() {
        if (!musicTracks.isEmpty()) {
            int cur = AudioEngine.currentIndex();
            musicSelected = cur >= 0 && cur < musicTracks.size()
                    ? cur : Math.max(0, Math.min(musicTracks.size() - 1, musicSelected));
            ensureMusicVisible();
        }
        notice = "";
        phase = Phase.MUSIC;
    }

    /** 让光标所在行始终落在可见的 9 行窗口里。 */
    private void ensureMusicVisible() {
        int n = musicTracks.size();
        if (n == 0) {
            musicScroll = 0;
            return;
        }
        musicSelected = Math.max(0, Math.min(n - 1, musicSelected));
        if (musicSelected < musicScroll) {
            musicScroll = musicSelected;
        } else if (musicSelected >= musicScroll + MUSIC_VISIBLE_ROWS) {
            musicScroll = musicSelected - MUSIC_VISIBLE_ROWS + 1;
        }
        musicScroll = Math.max(0, Math.min(Math.max(0, n - MUSIC_VISIBLE_ROWS), musicScroll));
    }

    private static String loopModeLabel(LoopMode m) {
        return switch (m) {
            case ONE -> "单曲循环";
            case ALL -> "列表循环";
            case SHUFFLE -> "随机播放";
        };
    }

    /** 记住歌曲 / 循环 / 音量 / 静音到 audio-settings.txt；trackOverride 用于刚点播的新歌名。 */
    private void saveAudioSettings(String trackOverride) {
        String track = trackOverride;
        if (track == null) {
            int cur = AudioEngine.currentIndex();
            track = cur >= 0 && cur < musicTracks.size() ? musicTracks.get(cur).fileName() : selectedTrack;
        }
        selectedTrack = track == null ? "" : track;
        boolean ok = audioSettingsStore.save(new AudioSettings(selectedTrack, AudioEngine.loopMode(),
                AudioEngine.musicVolume(), AudioEngine.sfxVolume(), AudioEngine.isMuted()));
        if (!ok) {
            notice = "音乐设置保存失败，本次运行仍然有效";
        }
    }

    private void musicPlay(int idx) {
        if (musicTracks.isEmpty()) {
            return;
        }
        int i = Math.max(0, Math.min(musicTracks.size() - 1, idx));
        musicSelected = i;
        ensureMusicVisible();
        AudioEngine.playIndex(i);
        saveAudioSettings(musicTracks.get(i).fileName());
        AudioEngine.play(SoundId.UI_CONFIRM);
    }

    /** 手动上一首 / 下一首：随机模式随机换一首，其它模式按列表首尾环绕。 */
    private void musicStep(int dir) {
        int n = musicTracks.size();
        if (n == 0) {
            return;
        }
        int base = AudioEngine.currentIndex();
        if (base < 0 || base >= n) {
            base = musicSelected;
        }
        int target;
        if (AudioEngine.loopMode() == LoopMode.SHUFFLE && n > 1) {
            do {
                target = ThreadLocalRandom.current().nextInt(n);
            } while (target == base);
        } else {
            target = (base + dir + n) % n;
        }
        musicPlay(target);
    }

    private void adjustMusicVolume(int delta) {
        AudioEngine.setMusicVolume(AudioEngine.musicVolume() + delta);
        saveAudioSettings(null);
    }

    private void adjustSfxVolume(int delta) {
        AudioEngine.setSfxVolume(AudioEngine.sfxVolume() + delta);
        saveAudioSettings(null);
        AudioEngine.play(SoundId.UI_MOVE); // 立刻听到新的音效音量
    }

    private void handleMusicKey(int code) {
        int n = musicTracks.size();
        switch (code) {
            case KeyEvent.VK_UP, KeyEvent.VK_W -> {
                if (n > 0) {
                    musicSelected = (musicSelected - 1 + n) % n;
                    ensureMusicVisible();
                    AudioEngine.play(SoundId.UI_MOVE);
                }
            }
            case KeyEvent.VK_DOWN, KeyEvent.VK_S -> {
                if (n > 0) {
                    musicSelected = (musicSelected + 1) % n;
                    ensureMusicVisible();
                    AudioEngine.play(SoundId.UI_MOVE);
                }
            }
            case KeyEvent.VK_ENTER -> {
                if (n > 0) {
                    musicPlay(musicSelected);
                }
            }
            case KeyEvent.VK_SPACE -> {
                if (n > 0) {
                    AudioEngine.togglePause();
                }
            }
            case KeyEvent.VK_LEFT, KeyEvent.VK_A -> {
                if (n > 0) {
                    musicStep(-1);
                }
            }
            case KeyEvent.VK_RIGHT, KeyEvent.VK_D -> {
                if (n > 0) {
                    musicStep(1);
                }
            }
            case KeyEvent.VK_L -> {
                AudioEngine.cycleLoopMode();
                saveAudioSettings(null);
                AudioEngine.play(SoundId.UI_CONFIRM);
            }
            case KeyEvent.VK_N -> {
                boolean nowMuted = AudioEngine.toggleMuted();
                saveAudioSettings(null);
                notice = nowMuted ? "已静音（按 N 取消）" : "已取消静音";
                if (!nowMuted) {
                    AudioEngine.play(SoundId.UI_CONFIRM);
                }
            }
            case KeyEvent.VK_Z -> adjustMusicVolume(-5);
            case KeyEvent.VK_X -> adjustMusicVolume(+5);
            case KeyEvent.VK_C -> adjustSfxVolume(-5);
            case KeyEvent.VK_V -> adjustSfxVolume(+5);
            case KeyEvent.VK_ESCAPE, KeyEvent.VK_M -> {
                saveAudioSettings(null);
                AudioEngine.play(SoundId.UI_BACK);
                phase = Phase.MENU;
            }
            default -> {
                // 其它键忽略
            }
        }
    }

    /** 音乐页鼠标：点行播放、点 5 个控制按钮、点音量条直接设值。 */
    private void handleMusicClick(int mx, int my) {
        int n = musicTracks.size();
        if (n > 0) {
            for (int slot = 0; slot < MUSIC_VISIBLE_ROWS; slot++) {
                int idx = musicScroll + slot;
                if (idx >= n) {
                    break;
                }
                if (musicRowRect(slot).contains(mx, my)) {
                    musicSelected = idx;
                    musicPlay(idx);
                    return;
                }
            }
        }
        Rectangle[] bs = musicControlButtons();
        if (bs[0].contains(mx, my)) {
            if (n > 0) {
                musicStep(-1);
            }
        } else if (bs[1].contains(mx, my)) {
            if (n > 0) {
                AudioEngine.togglePause();
            }
        } else if (bs[2].contains(mx, my)) {
            if (n > 0) {
                musicStep(1);
            }
        } else if (bs[3].contains(mx, my)) {
            AudioEngine.cycleLoopMode();
            saveAudioSettings(null);
            AudioEngine.play(SoundId.UI_CONFIRM);
        } else if (bs[4].contains(mx, my)) {
            boolean nowMuted = AudioEngine.toggleMuted();
            saveAudioSettings(null);
            notice = nowMuted ? "已静音（按 N 取消）" : "已取消静音";
            if (!nowMuted) {
                AudioEngine.play(SoundId.UI_CONFIRM);
            }
        } else if (musicVolMinusRect(false).contains(mx, my)) {
            adjustMusicVolume(-5);
        } else if (musicVolPlusRect(false).contains(mx, my)) {
            adjustMusicVolume(+5);
        } else if (musicVolMinusRect(true).contains(mx, my)) {
            adjustSfxVolume(-5);
        } else if (musicVolPlusRect(true).contains(mx, my)) {
            adjustSfxVolume(+5);
        } else if (musicBarRect(false).contains(mx, my)) {
            int v = (mx - musicBarRect(false).x) * 100 / musicBarRect(false).width;
            AudioEngine.setMusicVolume(v);
            saveAudioSettings(null);
        } else if (musicBarRect(true).contains(mx, my)) {
            int v = (mx - musicBarRect(true).x) * 100 / musicBarRect(true).width;
            AudioEngine.setSfxVolume(v);
            saveAudioSettings(null);
            AudioEngine.play(SoundId.UI_MOVE);
        }
    }

    private void handleStageSelectKey(int code) {
        int unlocked = campaign.progress().unlocked();
        if (code == KeyEvent.VK_LEFT || code == KeyEvent.VK_A) {
            int next = Math.max(1, Math.min(unlocked, stageIndex - 1));
            if (next != stageIndex) {
                AudioEngine.play(SoundId.UI_MOVE);
            }
            stageIndex = next;
        } else if (code == KeyEvent.VK_RIGHT || code == KeyEvent.VK_D) {
            int next = Math.max(1, Math.min(unlocked, stageIndex + 1));
            if (next != stageIndex) {
                AudioEngine.play(SoundId.UI_MOVE);
            }
            stageIndex = next;
        } else if (code == KeyEvent.VK_ENTER || code == KeyEvent.VK_SPACE) {
            AudioEngine.play(SoundId.UI_CONFIRM);
            startStage(stageIndex);
        } else if (code == KeyEvent.VK_ESCAPE) {
            AudioEngine.play(SoundId.UI_BACK);
            phase = Phase.MENU;
        }
    }

    private void handlePlayingKey(int code) {
        if (controller == null) {
            return;
        }
        switch (code) {
            case KeyEvent.VK_LEFT, KeyEvent.VK_A -> controller.input().setLeft(true);
            case KeyEvent.VK_RIGHT, KeyEvent.VK_D -> controller.input().setRight(true);
            case KeyEvent.VK_SPACE, KeyEvent.VK_W, KeyEvent.VK_UP -> {
                controller.input().setJump(true);
                playJumpSoundInstantly();
            }
            case KeyEvent.VK_DOWN, KeyEvent.VK_S -> controller.input().setDown(true);
            case KeyEvent.VK_SHIFT -> controller.input().setSprint(true);
            case KeyEvent.VK_ESCAPE -> handlePlayEscape();
            case KeyEvent.VK_ENTER -> {
                if (controller.mode().isLevelMode()) {
                    FrameSnapshot snap = controller.snapshot();
                    if (snap != null && snap.targetReached()) {
                        controller.input().requestEnd();
                    }
                }
            }
            default -> {
                // 其它键忽略
            }
        }
    }

    /**
     * 按下跳跃键的瞬间直接放起跳音效（不等物理线程下一帧、不等界面定时器，听感上即时响应）。
     *
     * <p>只有最新快照显示角色正站在地面（且对局仍在进行）时才响：角色在空中时按跳跃不会起跳，
     * 自然也不该有声音。真正起跳后，帧快照里的 {@code justJumped} 会在
     * {@link #JUMP_SOUND_DEDUPE_MS} 时间窗内被去重，不会连响两声；如果按下时还没落地、
     * 靠落地缓冲才跳起来，则由快照兜底响一声。</p>
     */
    private void playJumpSoundInstantly() {
        if (jumpKeyHeld) {
            return; // 按住不放时系统发的重复按键，不重复发声
        }
        jumpKeyHeld = true;
        FrameSnapshot snap = controller.snapshot();
        if (snap == null || snap.outcome() != GameState.Outcome.NONE || !snap.player().onGround()) {
            return;
        }
        lastJumpSoundAtMs = System.currentTimeMillis();
        AudioEngine.play(SoundId.JUMP);
    }

    /** 双人选关页：←/→ 或 A/D 在已解锁关卡间移动，Enter/Space 或数字 1–9 / 0 开始，Esc 回主菜单。 */
    private void handleCoopSelectKey(int code) {
        if (code == KeyEvent.VK_LEFT || code == KeyEvent.VK_A) {
            int next = coopIndex;
            for (int n = coopIndex - 1; n >= 1; n--) {
                if (coopProgress.isUnlocked(n)) {
                    next = n;
                    break;
                }
            }
            if (next != coopIndex) {
                coopIndex = next;
                AudioEngine.play(SoundId.UI_MOVE);
            }
        } else if (code == KeyEvent.VK_RIGHT || code == KeyEvent.VK_D) {
            int next = coopIndex;
            for (int n = coopIndex + 1; n <= CoopCatalog.LEVEL_COUNT; n++) {
                if (coopProgress.isUnlocked(n)) {
                    next = n;
                    break;
                }
            }
            if (next != coopIndex) {
                coopIndex = next;
                AudioEngine.play(SoundId.UI_MOVE);
            }
        } else if (code == KeyEvent.VK_ENTER || code == KeyEvent.VK_SPACE) {
            if (coopProgress.isUnlocked(coopIndex)) {
                AudioEngine.play(SoundId.UI_CONFIRM);
                startCoop(coopIndex);
            }
        } else if (code >= KeyEvent.VK_0 && code <= KeyEvent.VK_9) {
            int n = code - KeyEvent.VK_0;
            if (n == 0) {
                n = 10;
            }
            if (n <= CoopCatalog.LEVEL_COUNT && coopProgress.isUnlocked(n)) {
                coopIndex = n;
                AudioEngine.play(SoundId.UI_CONFIRM);
                startCoop(n);
            }
        } else if (code == KeyEvent.VK_ESCAPE) {
            AudioEngine.play(SoundId.UI_BACK);
            phase = Phase.MENU;
        }
    }

    /** 双人键位：炎 A/D 移动、W 跳、S 下穿；霜 ←/→ 移动、↑ 跳、↓ 下穿；Esc 放弃本关回选关页。 */
    private void handleCoopPlayingKey(int code) {
        if (coop == null) {
            return;
        }
        switch (code) {
            case KeyEvent.VK_A -> coop.input(0).setLeft(true);
            case KeyEvent.VK_D -> coop.input(0).setRight(true);
            case KeyEvent.VK_W -> {
                coop.input(0).setJump(true);
                playCoopJumpSound(0);
            }
            case KeyEvent.VK_S -> coop.input(0).setDown(true);
            case KeyEvent.VK_LEFT -> coop.input(1).setLeft(true);
            case KeyEvent.VK_RIGHT -> coop.input(1).setRight(true);
            case KeyEvent.VK_UP -> {
                coop.input(1).setJump(true);
                playCoopJumpSound(1);
            }
            case KeyEvent.VK_DOWN -> coop.input(1).setDown(true);
            case KeyEvent.VK_ESCAPE -> {
                if (!armAbandonConfirm()) {
                    return;
                }
                notice = "已放弃本关，可重新选择关卡";
                backToCoopSelect();
            }
            default -> {
                // 其它键忽略
            }
        }
    }

    /** 双人模式跳跃瞬发音效：按下瞬间该角色站在地面才响，帧快照的 justJumped 在时间窗内去重。 */
    private void playCoopJumpSound(int index) {
        if (index == 0) {
            if (coopP1JumpHeld) {
                return;
            }
            coopP1JumpHeld = true;
        } else {
            if (coopP2JumpHeld) {
                return;
            }
            coopP2JumpHeld = true;
        }
        CoopSnapshot snap = coop == null ? null : coop.snapshot();
        if (snap == null || snap.outcome() != GameState.Outcome.NONE || !snap.player(index).onGround()) {
            return;
        }
        long now = System.currentTimeMillis();
        if (index == 0) {
            coopP1JumpAtMs = now;
        } else {
            coopP2JumpAtMs = now;
        }
        AudioEngine.play(SoundId.JUMP);
    }

    private void releaseCoopKey(int code) {
        if (coop == null) {
            return;
        }
        switch (code) {
            case KeyEvent.VK_A -> coop.input(0).setLeft(false);
            case KeyEvent.VK_D -> coop.input(0).setRight(false);
            case KeyEvent.VK_W -> {
                coopP1JumpHeld = false;
                coop.input(0).setJump(false);
            }
            case KeyEvent.VK_S -> coop.input(0).setDown(false);
            case KeyEvent.VK_LEFT -> coop.input(1).setLeft(false);
            case KeyEvent.VK_RIGHT -> coop.input(1).setRight(false);
            case KeyEvent.VK_UP -> {
                coopP2JumpHeld = false;
                coop.input(1).setJump(false);
            }
            case KeyEvent.VK_DOWN -> coop.input(1).setDown(false);
            default -> {
                // 其它键忽略
            }
        }
    }

    /** 探索选关页：←/→ 或 A/D 切关卡、Q/E 切武器、Enter / Space 开始、Esc 回主菜单。 */
    private void handleExploreSelectKey(int code) {
        if (code == KeyEvent.VK_LEFT || code == KeyEvent.VK_A) {
            moveExploreSelect(-1);
        } else if (code == KeyEvent.VK_RIGHT || code == KeyEvent.VK_D) {
            moveExploreSelect(1);
        } else if (code == KeyEvent.VK_Q) {
            exploreWeapon = exploreWeapon.cycle(-1);
            AudioEngine.play(SoundId.UI_MOVE);
        } else if (code == KeyEvent.VK_E) {
            exploreWeapon = exploreWeapon.cycle(1);
            AudioEngine.play(SoundId.UI_MOVE);
        } else if (code == KeyEvent.VK_ENTER || code == KeyEvent.VK_SPACE) {
            if (exploreProgress.isUnlocked(exploreSelectIndex)) {
                AudioEngine.play(SoundId.UI_CONFIRM);
                startExplore(exploreSelectIndex, -1, exploreWeapon);
            } else {
                AudioEngine.play(SoundId.UI_BACK);
                notice = "先通关第 " + (exploreSelectIndex - 1) + " 关才能解锁本关";
            }
        } else if (code == KeyEvent.VK_ESCAPE) {
            AudioEngine.play(SoundId.UI_BACK);
            phase = Phase.MENU;
        }
    }

    /** 选关页左右移动光标：在 1..LEVEL_COUNT 循环；只有 1 关时不动、不发声。 */
    private void moveExploreSelect(int delta) {
        if (ExploreCatalog.LEVEL_COUNT <= 1) {
            return;
        }
        exploreSelectIndex = Math.floorMod(exploreSelectIndex - 1 + delta, ExploreCatalog.LEVEL_COUNT) + 1;
        clearExploreSelectNotice();
        AudioEngine.play(SoundId.UI_MOVE);
    }

    /** 鼠标点关卡卡时同样移动光标；清掉上次「未解锁」提示（存档失败提示不清）。 */
    private void clearExploreSelectNotice() {
        if (notice.startsWith("先通关第")) {
            notice = "";
        }
    }

    /** 探索闯关键位：←/→ 或 A/D 移动、空格/W/↑ 跳、S/↓ 下穿、Tab 全屏地图、Esc 放弃本关回入口页。 */
    private void handleExplorePlayingKey(int code) {
        if (explore == null) {
            return;
        }
        if (code == KeyEvent.VK_TAB) {
            if (!exploreTabHeld) {
                exploreTabHeld = true;
                setExploreMapOpen(!exploreMapOpen);
            }
            return;
        }
        if (exploreMapOpen) {
            // 地图打开期间：Esc 只关地图，其余按键忽略（游戏已暂停）
            if (code == KeyEvent.VK_ESCAPE) {
                setExploreMapOpen(false);
            }
            return;
        }
        switch (code) {
            case KeyEvent.VK_LEFT, KeyEvent.VK_A -> explore.input().setLeft(true);
            case KeyEvent.VK_RIGHT, KeyEvent.VK_D -> explore.input().setRight(true);
            case KeyEvent.VK_SPACE, KeyEvent.VK_W, KeyEvent.VK_UP -> {
                if (!exploreJumpHeld) {
                    exploreJumpHeld = true;
                    explore.input().setJump(true);
                    playExploreJumpSound();
                }
            }
            case KeyEvent.VK_DOWN, KeyEvent.VK_S -> explore.input().setDown(true);
            case KeyEvent.VK_J -> explore.input().setAttack(true);
            case KeyEvent.VK_ESCAPE -> {
                if (!armAbandonConfirm()) {
                    return;
                }
                ExploreSnapshot snap = explore.snapshot();
                if (snap != null) {
                    creditCoins(snap.coinsCollected());
                }
                openExploreSelect();
                notice = "已放弃本关，本局金币已入账，可重新开始";
            }
            default -> {
                // 其它键忽略
            }
        }
    }

    /** 开关 Tab 全屏地图：打开时清空移动输入并暂停控制器逻辑，关闭时恢复。 */
    private void setExploreMapOpen(boolean open) {
        if (exploreMapOpen == open) {
            return;
        }
        exploreMapOpen = open;
        if (explore != null) {
            if (open) {
                clearExploreMoveInput();
                explore.setPaused(true);
            } else {
                explore.setPaused(false);
            }
        }
        AudioEngine.play(open ? SoundId.UI_CONFIRM : SoundId.UI_BACK);
    }

    /** 清空探索模式移动 / 跳跃输入（打开地图时冻结按键，避免关地图后角色继续走）。 */
    private void clearExploreMoveInput() {
        if (explore == null) {
            return;
        }
        explore.input().setLeft(false);
        explore.input().setRight(false);
        explore.input().setDown(false);
        explore.input().setJump(false);
        explore.input().setAttack(false);
        exploreJumpHeld = false;
    }

    /** 探索闯关跳跃瞬发音效：按下瞬间角色站在地面才响，帧快照的 justJumped 在时间窗内去重。 */
    private void playExploreJumpSound() {
        ExploreSnapshot snap = explore == null ? null : explore.snapshot();
        if (snap == null || snap.outcome() != GameState.Outcome.NONE || !snap.player().onGround()) {
            return;
        }
        exploreJumpAtMs = System.currentTimeMillis();
        AudioEngine.play(SoundId.JUMP);
    }

    private void releaseExploreKey(int code) {
        if (explore == null) {
            return;
        }
        switch (code) {
            case KeyEvent.VK_LEFT, KeyEvent.VK_A -> explore.input().setLeft(false);
            case KeyEvent.VK_RIGHT, KeyEvent.VK_D -> explore.input().setRight(false);
            case KeyEvent.VK_SPACE, KeyEvent.VK_W, KeyEvent.VK_UP -> {
                exploreJumpHeld = false;
                explore.input().setJump(false);
            }
            case KeyEvent.VK_DOWN, KeyEvent.VK_S -> explore.input().setDown(false);
            case KeyEvent.VK_J -> explore.input().setAttack(false);
            case KeyEvent.VK_TAB -> exploreTabHeld = false;
            default -> {
                // 其它键忽略
            }
        }
    }

    private void onKeyReleased(int code) {
        if (phase == Phase.EXPLORE_PLAYING) {
            releaseExploreKey(code);
            return;
        }
        if (phase == Phase.COOP_PLAYING) {
            releaseCoopKey(code);
            return;
        }
        if (phase != Phase.PLAYING || controller == null) {
            return;
        }
        switch (code) {
            case KeyEvent.VK_LEFT, KeyEvent.VK_A -> controller.input().setLeft(false);
            case KeyEvent.VK_RIGHT, KeyEvent.VK_D -> controller.input().setRight(false);
            case KeyEvent.VK_SPACE, KeyEvent.VK_W, KeyEvent.VK_UP -> {
                jumpKeyHeld = false;
                controller.input().setJump(false);
            }
            case KeyEvent.VK_DOWN, KeyEvent.VK_S -> controller.input().setDown(false);
            case KeyEvent.VK_SHIFT -> controller.input().setSprint(false);
            default -> {
                // 其它键忽略
            }
        }
    }

    // ===================== 鼠标 =====================

    private void onMouseClicked(int mx, int my) {
        requestFocusInWindow();
        switch (phase) {
            case RULES -> {
                if (rulesButton().contains(mx, my)) {
                    dismissRules();
                }
            }
            case MENU -> {
                for (int i = 0; i < MENU_CARD_COUNT; i++) {
                    if (cardRect(i).contains(mx, my)) {
                        menuIndex = i;
                        AudioEngine.play(SoundId.UI_CONFIRM);
                        startMenuCard(i);
                        return;
                    }
                }
                if (menuSkinButton().contains(mx, my)) {
                    AudioEngine.play(SoundId.UI_MOVE);
                    openSkinSelect();
                } else if (menuMusicButton().contains(mx, my)) {
                    AudioEngine.play(SoundId.UI_MOVE);
                    openMusicPage();
                } else if (menuRulesButton().contains(mx, my)) {
                    AudioEngine.play(SoundId.UI_MOVE);
                    openRules();
                }
            }
            case SKIN_SELECT -> {
                if (buyConfirmIndex >= 0) {
                    Rectangle[] cb = buyConfirmButtons();
                    if (cb[0].contains(mx, my)) {
                        confirmBuySkin();
                    } else if (cb[1].contains(mx, my)) {
                        buyConfirmIndex = -1;
                        buyThenExit = false;
                        AudioEngine.play(SoundId.UI_BACK);
                    }
                    return;
                }
                for (int i = 0; i < Skins.ALL.size(); i++) {
                    if (skinCardRect(i).contains(mx, my)) {
                        skinIndex = i;
                        activateSkinCursor(false);
                        return;
                    }
                }
                Rectangle[] bs = skinButtons();
                if (bs[0].contains(mx, my)) {
                    activateSkinCursor(true);
                } else if (bs[1].contains(mx, my)) {
                    AudioEngine.play(SoundId.UI_BACK);
                    phase = Phase.MENU;
                }
            }
            case MUSIC -> handleMusicClick(mx, my);
            case STAGE_SELECT -> {
                for (int i = 0; i < LevelCatalog.STAGE_COUNT; i++) {
                    if (nodeRect(i).contains(mx, my)) {
                        int n = i + 1;
                        if (campaign.progress().isUnlocked(n)) {
                            stageIndex = n;
                            AudioEngine.play(SoundId.UI_CONFIRM);
                            startStage(n);
                        } else {
                            AudioEngine.play(SoundId.UI_BACK);
                            notice = "先通关第 " + (n - 1) + " 关才能解锁本关";
                        }
                        return;
                    }
                }
            }
            case COOP_SELECT -> {
                for (int i = 0; i < CoopCatalog.LEVEL_COUNT; i++) {
                    if (coopCardRect(i).contains(mx, my)) {
                        int n = i + 1;
                        if (coopProgress.isUnlocked(n)) {
                            coopIndex = n;
                            AudioEngine.play(SoundId.UI_CONFIRM);
                            startCoop(n);
                        } else {
                            AudioEngine.play(SoundId.UI_BACK);
                            notice = "先通关第 " + (n - 1) + " 关才能解锁本关";
                        }
                        return;
                    }
                }
            }
            case EXPLORE_SELECT -> {
                Rectangle[] wcards = exploreWeaponCards();
                Weapon[] allWeapons = Weapon.values();
                for (int i = 0; i < wcards.length; i++) {
                    if (wcards[i].contains(mx, my)) {
                        if (exploreWeapon != allWeapons[i]) {
                            exploreWeapon = allWeapons[i];
                            AudioEngine.play(SoundId.UI_CONFIRM);
                        }
                        return;
                    }
                }
                Rectangle[] lcards = exploreLevelCards();
                for (int i = 0; i < lcards.length; i++) {
                    if (lcards[i].contains(mx, my)) {
                        int n = i + 1;
                        boolean unlocked = exploreProgress.isUnlocked(n);
                        if (exploreSelectIndex != n) {
                            exploreSelectIndex = n;
                            clearExploreSelectNotice();
                            if (unlocked) {
                                AudioEngine.play(SoundId.UI_CONFIRM);
                            }
                        }
                        if (!unlocked) {
                            AudioEngine.play(SoundId.UI_BACK);
                            notice = "先通关第 " + (n - 1) + " 关才能解锁本关";
                        }
                        return;
                    }
                }
                Rectangle[] bs = exploreSelectButtons();
                if (bs[0].contains(mx, my)) {
                    if (exploreProgress.isUnlocked(exploreSelectIndex)) {
                        AudioEngine.play(SoundId.UI_CONFIRM);
                        startExplore(exploreSelectIndex, -1, exploreWeapon);
                    } else {
                        AudioEngine.play(SoundId.UI_BACK);
                        notice = "先通关第 " + (exploreSelectIndex - 1) + " 关才能解锁本关";
                    }
                } else if (bs[1].contains(mx, my)) {
                    AudioEngine.play(SoundId.UI_BACK);
                    phase = Phase.MENU;
                }
            }
            case EXPLORE_CLEAR -> {
                Rectangle[] bs = exploreClearButtons();
                if (bs[0].contains(mx, my)) {
                    AudioEngine.play(SoundId.UI_CONFIRM);
                    if (exploreNextLevel > 0) {
                        startExplore(exploreNextLevel, -1, exploreWeapon);
                    } else {
                        startExplore(exploreLevelNo);
                    }
                } else if (bs[1].contains(mx, my)) {
                    AudioEngine.play(SoundId.UI_BACK);
                    openExploreSelect();
                }
            }
            case EXPLORE_FAIL -> {
                Rectangle[] bs = exploreFailButtons();
                if (bs[0].contains(mx, my)) {
                    AudioEngine.play(SoundId.UI_CONFIRM);
                    startExplore(exploreLevelNo, exploreRetryCheckpoint);
                } else if (bs[1].contains(mx, my)) {
                    AudioEngine.play(SoundId.UI_BACK);
                    openExploreSelect();
                }
            }
            case EXPLORE_PLAYING -> {
                // 游戏中鼠标不参与操作
            }
            case CLEAR_OVERLAY -> {
                Rectangle[] bs = clearButtons();
                if (bs[0].contains(mx, my)) {
                    AudioEngine.play(SoundId.UI_CONFIRM);
                    clearNext();
                } else if (bs[1].contains(mx, my)) {
                    AudioEngine.play(SoundId.UI_CONFIRM);
                    startStage(clearStageNo);
                } else if (bs[2].contains(mx, my)) {
                    AudioEngine.play(SoundId.UI_BACK);
                    toStageSelect();
                }
            }
            case FAIL_OVERLAY -> {
                Rectangle[] bs = failButtons();
                if (bs[0].contains(mx, my)) {
                    AudioEngine.play(SoundId.UI_CONFIRM);
                    startStage(campaign.currentStage());
                } else if (bs[1].contains(mx, my)) {
                    AudioEngine.play(SoundId.UI_BACK);
                    toStageSelect();
                }
            }
            case RESULT -> {
                Rectangle[] bs = resultButtons();
                if (bs[0].contains(mx, my)) {
                    AudioEngine.play(SoundId.UI_CONFIRM);
                    launch(resultMode, null);
                } else if (bs[1].contains(mx, my)) {
                    AudioEngine.play(SoundId.UI_BACK);
                    phase = Phase.MENU;
                }
            }
            case SUMMARY -> {
                Rectangle[] bs = summaryButtons();
                if (bs[0].contains(mx, my)) {
                    AudioEngine.play(SoundId.UI_CONFIRM);
                    toStageSelect();
                } else if (bs[1].contains(mx, my)) {
                    AudioEngine.play(SoundId.UI_BACK);
                    phase = Phase.MENU;
                }
            }
            case COOP_CLEAR -> {
                Rectangle[] bs = coopClearButtons();
                if (bs[0].contains(mx, my)) {
                    AudioEngine.play(SoundId.UI_CONFIRM);
                    coopNextOrReplay();
                } else if (bs[1].contains(mx, my)) {
                    AudioEngine.play(SoundId.UI_CONFIRM);
                    startCoop(coopLevelNo);
                } else if (bs[2].contains(mx, my)) {
                    AudioEngine.play(SoundId.UI_BACK);
                    backToCoopSelect();
                }
            }
            case COOP_FAIL -> {
                Rectangle[] bs = coopFailButtons();
                if (bs[0].contains(mx, my)) {
                    AudioEngine.play(SoundId.UI_CONFIRM);
                    startCoop(coopLevelNo);
                } else if (bs[1].contains(mx, my)) {
                    AudioEngine.play(SoundId.UI_BACK);
                    backToCoopSelect();
                }
            }
            default -> {
                // 游戏中不接受鼠标操作
            }
        }
    }

    // ===================== 布局矩形 =====================

    // 主菜单 6 张卡片：4 个单人模式 + 双人闯关 + 探索闯关，2 行 × 3 列网格
    private static final int CARD_W = 236, CARD_H = 128, CARD_COLS = 3;
    private static final int CARD_GAP_X = 14, CARD_GAP_Y = 12;
    private static final int CARD_X0 = (800 - (CARD_COLS * CARD_W + (CARD_COLS - 1) * CARD_GAP_X)) / 2;
    private static final int CARD_Y0 = 158;

    private static Rectangle cardRect(int i) {
        int col = i % CARD_COLS;
        int row = i / CARD_COLS;
        return new Rectangle(CARD_X0 + col * (CARD_W + CARD_GAP_X),
                CARD_Y0 + row * (CARD_H + CARD_GAP_Y), CARD_W, CARD_H);
    }

    /** 探索闯关照例页两个按钮：开始探索 / 返回主菜单。 */
    /** 探索选关页关卡卡片：按关卡数自适应居中排成一行（3 关 200×140、间距 16；4~5 关自动收窄，C4 前置）。 */
    private static Rectangle[] exploreLevelCards() {
        final int h = 140;
        int n = ExploreCatalog.LEVEL_COUNT;
        int gap = n >= 5 ? 10 : (n >= 4 ? 12 : 16);
        int w = Math.min(200, (800 - 60 - (n - 1) * gap) / n);
        int x0 = (800 - (n * w + (n - 1) * gap)) / 2;
        Rectangle[] rs = new Rectangle[n];
        for (int i = 0; i < n; i++) {
            rs[i] = new Rectangle(x0 + i * (w + gap), 84, w, h);
        }
        return rs;
    }

    /** 探索选关页按钮：开始探索 / 返回主菜单（y 430~472，在武器卡下方）。 */
    private static Rectangle[] exploreSelectButtons() {
        return new Rectangle[]{
                new Rectangle(216, 430, 170, 42),
                new Rectangle(414, 430, 170, 42)};
    }

    /** 探索选关页武器选择条：三张 160×74 卡片居中（y 342~416），在关卡详情面板下方、按钮上方。 */
    private static Rectangle[] exploreWeaponCards() {
        final int w = 160;
        final int h = 74;
        final int gap = 12;
        int x0 = (800 - (3 * w + 2 * gap)) / 2;
        Rectangle[] rs = new Rectangle[3];
        for (int i = 0; i < rs.length; i++) {
            rs[i] = new Rectangle(x0 + i * (w + gap), 342, w, h);
        }
        return rs;
    }

    /** 探索闯关过关浮层两个按钮：再玩一次 / 返回入口页。 */
    private static Rectangle[] exploreClearButtons() {
        return new Rectangle[]{
                new Rectangle(216, 414, 170, 42),
                new Rectangle(414, 414, 170, 42)};
    }

    /** 探索闯关失败浮层两个按钮：从检查点重试 / 返回入口页。 */
    private static Rectangle[] exploreFailButtons() {
        return new Rectangle[]{
                new Rectangle(216, 414, 170, 42),
                new Rectangle(414, 414, 170, 42)};
    }

    private static final int NODE_W = 140, NODE_H = 290, NODE_GAP = 15, NODE_Y = 150;

    private static Rectangle nodeRect(int i) {
        int x0 = (800 - (5 * NODE_W + 4 * NODE_GAP)) / 2;
        return new Rectangle(x0 + i * (NODE_W + NODE_GAP), NODE_Y, NODE_W, NODE_H);
    }

    private static Rectangle menuSkinButton() {
        return new Rectangle(168, 438, 148, 34);
    }

    private static Rectangle menuMusicButton() {
        return new Rectangle(326, 438, 148, 34);
    }

    private static Rectangle menuRulesButton() {
        return new Rectangle(484, 438, 148, 34);
    }

    /** 换肤页购买确认框的两个按钮：确认购买 / 取消。 */
    private static Rectangle[] buyConfirmButtons() {
        return new Rectangle[]{
                new Rectangle(246, 322, 150, 38),
                new Rectangle(414, 322, 150, 38)};
    }

    // 音乐页布局：列表 9 行 × 36px，5 个控制按钮，两条音量条
    private static final int MUSIC_LIST_X = 100, MUSIC_LIST_Y = 112, MUSIC_LIST_W = 600;
    private static final int MUSIC_ROW_H = 36, MUSIC_VISIBLE_ROWS = 9;

    private static Rectangle musicRowRect(int slot) {
        return new Rectangle(MUSIC_LIST_X, MUSIC_LIST_Y + slot * MUSIC_ROW_H, MUSIC_LIST_W, 32);
    }

    private static Rectangle[] musicControlButtons() {
        int bw = 118, bh = 32, gap = 8;
        int x0 = (800 - (5 * bw + 4 * gap)) / 2;
        Rectangle[] out = new Rectangle[5];
        for (int i = 0; i < 5; i++) {
            out[i] = new Rectangle(x0 + i * (bw + gap), 440, bw, bh);
        }
        return out;
    }

    private static Rectangle musicBarRect(boolean sfx) {
        return new Rectangle(236, sfx ? 520 : 488, 200, 16);
    }

    private static Rectangle musicVolMinusRect(boolean sfx) {
        return new Rectangle(446, sfx ? 517 : 485, 30, 22);
    }

    private static Rectangle musicVolPlusRect(boolean sfx) {
        return new Rectangle(480, sfx ? 517 : 485, 30, 22);
    }

    // 换肤页：3 列 × 2 行网格（6 款皮肤），每张卡片 232×204
    private static final int SKIN_CARD_W = 232, SKIN_CARD_H = 204;
    private static final int SKIN_COLS = 3, SKIN_GAP_X = 20, SKIN_GAP_Y = 10;
    private static final int SKIN_X0 = 32, SKIN_Y0 = 84;

    /** 第 i 张皮肤卡片矩形：按行优先排成 3 列网格。 */
    private static Rectangle skinCardRect(int i) {
        int cols = Math.max(1, SKIN_COLS);
        // 不足 3 款时单行居中，满 3 款以上按 3 列网格
        if (Skins.ALL.size() <= cols) {
            int n = Skins.ALL.size();
            int total = n * SKIN_CARD_W + Math.max(0, n - 1) * SKIN_GAP_X;
            int x0 = (800 - total) / 2;
            return new Rectangle(x0 + i * (SKIN_CARD_W + SKIN_GAP_X), 150, SKIN_CARD_W, SKIN_CARD_H);
        }
        int col = i % cols;
        int row = i / cols;
        return new Rectangle(SKIN_X0 + col * (SKIN_CARD_W + SKIN_GAP_X),
                SKIN_Y0 + row * (SKIN_CARD_H + SKIN_GAP_Y), SKIN_CARD_W, SKIN_CARD_H);
    }

    private static Rectangle[] skinButtons() {
        return new Rectangle[]{
                new Rectangle(220, 516, 170, 38),
                new Rectangle(410, 516, 170, 38)};
    }

    private static Rectangle rulesButton() {
        return new Rectangle(300, 548, 200, 38);
    }

    private static Rectangle[] clearButtons() {
        return new Rectangle[]{
                new Rectangle(180, 405, 136, 40),
                new Rectangle(332, 405, 136, 40),
                new Rectangle(484, 405, 136, 40)};
    }

    private static Rectangle[] failButtons() {
        return new Rectangle[]{
                new Rectangle(228, 360, 164, 42),
                new Rectangle(408, 360, 164, 42)};
    }

    private static Rectangle[] resultButtons() {
        return new Rectangle[]{
                new Rectangle(180, 470, 200, 44),
                new Rectangle(420, 470, 200, 44)};
    }

    private static Rectangle[] summaryButtons() {
        return new Rectangle[]{
                new Rectangle(180, 512, 200, 44),
                new Rectangle(420, 512, 200, 44)};
    }

    /** 双人过关浮层三个按钮：下一关/再玩一次 / 重玩本关 / 返回选关。 */
    private static Rectangle[] coopClearButtons() {
        return new Rectangle[]{
                new Rectangle(160, 414, 152, 42),
                new Rectangle(324, 414, 152, 42),
                new Rectangle(488, 414, 152, 42)};
    }

    /** 双人失败浮层两个按钮：重试本关 / 返回选关。 */
    private static Rectangle[] coopFailButtons() {
        return new Rectangle[]{
                new Rectangle(200, 414, 190, 42),
                new Rectangle(410, 414, 190, 42)};
    }

    // 双人选关 10 张卡：2 行 × 5 列，紧凑卡面适配一屏
    private static final int COOP_CARD_W = 140, COOP_CARD_H = 158, COOP_CARD_GAP_X = 15,
            COOP_CARD_GAP_Y = 12, COOP_CARD_Y = 114;

    /** 双人选关页第 {@code i}（0 起始）张关卡卡片：2 行 5 列。 */
    private static Rectangle coopCardRect(int i) {
        int row = i / 5;
        int col = i % 5;
        int x0 = (800 - (5 * COOP_CARD_W + 4 * COOP_CARD_GAP_X)) / 2;
        return new Rectangle(x0 + col * (COOP_CARD_W + COOP_CARD_GAP_X),
                COOP_CARD_Y + row * (COOP_CARD_H + COOP_CARD_GAP_Y), COOP_CARD_W, COOP_CARD_H);
    }

    // ===================== 绘制 =====================

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g.create();
        try {
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            switch (phase) {
                case RULES -> paintRules(g2);
                case MENU -> paintMenu(g2);
                case STAGE_SELECT -> paintStageSelect(g2);
                case SKIN_SELECT -> paintSkinSelect(g2);
                case MUSIC -> paintMusic(g2);
                case PLAYING -> paintPlaying(g2);
                case CLEAR_OVERLAY -> {
                    paintBackdrop(g2);
                    paintClearOverlay(g2);
                }
                case FAIL_OVERLAY -> {
                    paintBackdrop(g2);
                    paintFailOverlay(g2);
                }
                case RESULT -> paintResult(g2);
                case SUMMARY -> paintSummary(g2);
                case COOP_SELECT -> paintCoopSelect(g2);
                case COOP_PLAYING -> paintCoopPlaying(g2);
                case COOP_CLEAR -> {
                    paintCoopBackdrop(g2);
                    paintCoopClearOverlay(g2);
                }
                case COOP_FAIL -> {
                    paintCoopBackdrop(g2);
                    paintCoopFailOverlay(g2);
                }
                case EXPLORE_SELECT -> paintExploreSelect(g2);
                case EXPLORE_PLAYING -> paintExplorePlaying(g2);
                case EXPLORE_CLEAR -> {
                    paintExploreBackdrop(g2);
                    paintExploreClearOverlay(g2);
                }
                case EXPLORE_FAIL -> {
                    paintExploreBackdrop(g2);
                    paintExploreFailOverlay(g2);
                }
            }
            if (abandonConfirmActive()
                    && (phase == Phase.PLAYING || phase == Phase.COOP_PLAYING
                    || phase == Phase.EXPLORE_PLAYING)) {
                paintAbandonHint(g2);
            }
        } finally {
            g2.dispose();
        }
    }

    /** 放弃确认提示条：贴在画面底部，2.5 秒内不按第二次 Esc 就自动消失。 */
    private void paintAbandonHint(Graphics2D g2) {
        String text = phase == Phase.COOP_PLAYING
                ? "再按一次 Esc 放弃本关（返回选关页）"
                : "再按一次 Esc 放弃本局（已捡金币照常入账）";
        Font old = g2.getFont();
        g2.setFont(F_BODY);
        FontMetrics fm = g2.getFontMetrics();
        int w = fm.stringWidth(text) + 44;
        int x = (800 - w) / 2;
        g2.setColor(new Color(8, 16, 28, 225));
        g2.fillRoundRect(x, 516, w, 36, 12, 12);
        g2.setColor(new Color(0xFFD24A));
        g2.setStroke(new BasicStroke(1.5f));
        g2.drawRoundRect(x, 516, w, 36, 12, 12);
        g2.setStroke(new BasicStroke(1f));
        g2.drawString(text, (800 - fm.stringWidth(text)) / 2, 540);
        g2.setFont(old);
    }

    private void paintPlaying(Graphics2D g2) {
        if (lastSnap == null) {
            g2.setColor(BG);
            g2.fillRect(0, 0, 800, 600);
            return;
        }
        GameRenderer.draw(g2, lastSnap, bestText(lastSnap.mode()));
    }

    private String bestText(GameMode mode) {
        return switch (mode) {
            case TIMED -> "最高金币 " + records.best(GameMode.TIMED) + " 枚";
            case SURVIVAL -> "最长存活 " + records.best(GameMode.SURVIVAL) + " 秒";
            case ENDLESS -> "最高金币 " + records.best(GameMode.ENDLESS) + " 枚";
            case LEVELS -> "★ " + campaign.progress().totalStars() + " / " + LevelCatalog.MAX_STARS;
        };
    }

    private void paintBackdrop(Graphics2D g2) {
        if (lastSnap != null) {
            GameRenderer.drawScene(g2, lastSnap);
        } else {
            g2.setColor(BG);
            g2.fillRect(0, 0, 800, 600);
        }
        g2.setColor(new Color(6, 14, 24, 170));
        g2.fillRect(0, 0, 800, 600);
    }

    /** 规则页：左侧操作 / 障碍 / 得分，右侧四种模式规则，底部开始按钮。 */
    private void paintRules(Graphics2D g2) {
        g2.setColor(BG);
        g2.fillRect(0, 0, 800, 600);
        g2.setFont(F_TITLE);
        g2.setColor(ACCENT);
        drawCentered(g2, "游戏规则", 400, 56);
        g2.setFont(F_BODY);
        g2.setColor(MUTED);
        drawCentered(g2, "30 秒看懂怎么玩；进入游戏后可在主菜单按 H 随时重新查看", 400, 82);

        // 左右两块面板
        g2.setColor(PANEL);
        g2.fillRoundRect(40, 96, 356, 436, 16, 16);
        g2.fillRoundRect(408, 96, 352, 436, 16, 16);
        g2.setStroke(new BasicStroke(1.5f));
        g2.setColor(BORDER);
        g2.drawRoundRect(40, 96, 356, 436, 16, 16);
        g2.drawRoundRect(408, 96, 352, 436, 16, 16);
        g2.setStroke(new BasicStroke(1f));

        // 左列：基本操作 / 障碍说明 / 得分
        int y = drawRuleSection(g2, 58, 116, 322, "基本操作", new String[]{
                "← → / A D　左右移动",
                "Shift　冲刺（移动更快）",
                "空格 / W / ↑　跳跃",
                "↓ / S　空中下潜加速",
                "站在草方块平台上按住 ↓ / S　向下穿过一层",
                "Esc　放弃本局（再按一次确认）；无限模式为结算",
                "双人闯关：炎 A/D/W/S，霜 ←/→/↑/↓"
        });
        y = drawRuleSection(g2, 58, y + 8, 322, "障碍说明", new String[]{
                "蝙蝠：会飞，可从上方踩掉",
                "乌龟：可踩，踩后缩壳 0.25 秒",
                "史莱姆：原地弹跳，可踩",
                "刺猬：不能踩，只能绕开",
                "石球：只把角色撞开，不扣血"
        });
        drawRuleSection(g2, 58, y + 8, 322, "得分", new String[]{
                "拾取金币 +10 分　踩掉敌人 +10 分"
        });

        // 右列：六种玩法规则
        g2.setFont(F_CARD);
        g2.setColor(ACCENT);
        g2.drawString("六种玩法", 426, 132);
        g2.setColor(BORDER);
        g2.drawLine(426, 140, 742, 140);

        int ry = 164;
        ry = drawModeRule(g2, 426, ry, 316, "限时模式",
                "30 秒内多收金币；碰敌只击退、不扣生命。");
        ry = drawModeRule(g2, 426, ry, 316, "生存模式",
                "碰敌扣心并回出生点复活，3 颗心用完结算。");
        ry = drawModeRule(g2, 426, ry, 316, "无限模式",
                "无时间与生命限制；敌人越来越快，Esc 结算。");
        ry = drawModeRule(g2, 426, ry, 316, "关卡模式",
                "共 5 关；达标或收满金币即过关，逐关解锁。");
        ry = drawModeRule(g2, 426, ry, 316, "双人闯关（10 关）",
                "炎与霜同屏合作：同属性池安全、异属性扣心；\n踩板升桥、同时进门；每关 3★（满星 30★）。");
        ry = drawModeRule(g2, 426, ry, 316, "探索闯关（3 关）",
                "多屏宽地图：检查点重生、迷雾小地图；\n武器 J 攻击、Tab 看地图；每关满星 9★。");

        g2.setFont(F_SMALL);
        g2.setColor(MUTED);
        g2.drawString("评星：过关 1★；用时达标 +1★；集齐晶石 +1★。", 426, ry + 8);

        drawButton(g2, rulesButton(), rulesFromMenu ? "返回主菜单 (Enter)" : "开始游戏 (Enter)", GREEN);
    }

    /** 画一段规则小节（小标题 + 分隔线 + 自动折行的条目），返回下一节的起始 y。 */
    private static int drawRuleSection(Graphics2D g2, int x, int yTop, int width,
                                       String title, String[] items) {
        g2.setFont(F_CARD);
        g2.setColor(ACCENT);
        g2.drawString(title, x, yTop + 16);
        g2.setColor(BORDER);
        g2.drawLine(x, yTop + 24, x + width, yTop + 24);
        int y = yTop + 42;
        g2.setFont(F_BODY);
        for (String item : items) {
            g2.setColor(new Color(0xE2ECF6));
            for (String line : wrap(g2, "· " + item, width)) {
                g2.drawString(line, x, y);
                y += 19;
            }
        }
        return y + 4;
    }

    /** 右列单个模式的规则：模式名加粗 + 说明自动折行，返回下一块的起始 y。 */
    private static int drawModeRule(Graphics2D g2, int x, int yTop, int width,
                                    String name, String text) {
        g2.setFont(F_BUTTON);
        g2.setColor(WHITE);
        g2.drawString(name, x, yTop + 12);
        int y = yTop + 29;
        g2.setFont(F_BODY);
        g2.setColor(new Color(0xC9D8E8));
        for (String line : wrap(g2, text, width)) {
            g2.drawString(line, x, y);
            y += 17;
        }
        return y + 3;
    }

    private void paintMenu(Graphics2D g2) {
        g2.setColor(BG);
        g2.fillRect(0, 0, 800, 600);
        // 标题
        g2.setFont(F_TITLE);
        g2.setColor(WHITE);
        drawCentered(g2, "Meadow Jump Rescue", 400, 86);
        g2.setFont(F_BODY);
        g2.setColor(MUTED);
        drawCentered(g2, "像素平台跳跃 · 六种玩法 · 双人合作 · 探索闯关", 400, 110);
        // 金币余额胶囊：主页面查看累计金币
        drawCoinPill(g2, 300, 122, 200, 30, wallet.balance());

        for (int i = 0; i < MENU_CARD_COUNT; i++) {
            String cardName;
            String desc;
            String rec;
            if (i == MENU_COOP_INDEX) {
                cardName = COOP_CARD_NAME;
                desc = COOP_CARD_DESC;
                rec = coopRecordText();
            } else if (i == MENU_EXPLORE_INDEX) {
                cardName = EXPLORE_CARD_NAME;
                desc = EXPLORE_CARD_DESC;
                rec = exploreRecordText();
            } else {
                GameMode mode = MENU_MODES[i];
                cardName = mode.displayName();
                desc = mode.description();
                rec = switch (mode) {
                    case TIMED -> "最高金币 " + records.best(GameMode.TIMED) + " 枚";
                    case SURVIVAL -> "最长存活 " + records.best(GameMode.SURVIVAL) + " 秒";
                    case ENDLESS -> "最高金币 " + records.best(GameMode.ENDLESS) + " 枚";
                    case LEVELS -> "★ " + campaign.progress().totalStars() + "/" + LevelCatalog.MAX_STARS
                            + " · 解锁 " + campaign.progress().unlocked() + "/" + LevelCatalog.STAGE_COUNT;
                };
            }
            Rectangle r = cardRect(i);
            boolean selected = (i == menuIndex);
            g2.setColor(selected ? PANEL_SEL : PANEL);
            g2.fillRoundRect(r.x, r.y, r.width, r.height, 16, 16);
            g2.setStroke(new BasicStroke(selected ? 3f : 1.5f));
            g2.setColor(selected ? ACCENT : BORDER);
            g2.drawRoundRect(r.x, r.y, r.width, r.height, 16, 16);
            g2.setStroke(new BasicStroke(1f));

            // 序号
            g2.setFont(F_SMALL);
            g2.setColor(MUTED);
            g2.drawString(String.valueOf(i + 1), r.x + 12, r.y + 20);
            // 模式名
            g2.setFont(F_CARD);
            g2.setColor(selected ? ACCENT : WHITE);
            drawCentered(g2, cardName, r.x + r.width / 2, r.y + 40);
            // 描述（自动换行）
            g2.setFont(F_SMALL);
            g2.setColor(MUTED);
            int ty = r.y + 62;
            for (String line : wrap(g2, desc, r.width - 28)) {
                drawCentered(g2, line, r.x + r.width / 2, ty);
                ty += 16;
            }
            // 最高记录：贴着卡片底部对齐
            g2.setColor(GREEN);
            String[] recLines = wrap(g2, rec, r.width - 20);
            int ry = r.y + r.height - 12 - (recLines.length - 1) * 15;
            for (String line : recLines) {
                drawCentered(g2, line, r.x + r.width / 2, ry);
                ry += 15;
            }
        }
        drawButton(g2, menuSkinButton(), "换肤 (C)", GREEN);
        drawButton(g2, menuMusicButton(), "音乐 (M)", new Color(0x7FD4FF));
        drawButton(g2, menuRulesButton(), "游戏规则 (H)", ACCENT);
        g2.setFont(F_BODY);
        g2.setColor(MUTED);
        drawCentered(g2, "←/→ 选择    Enter 开始    1–6 直达    C 换肤    M 音乐    H 规则    鼠标点击", 400, 552);
        if (!notice.isBlank()) {
            g2.setColor(new Color(0xFFC857));
            drawCentered(g2, notice, 400, 580);
        }
    }

    private void paintStageSelect(Graphics2D g2) {
        g2.setColor(BG);
        g2.fillRect(0, 0, 800, 600);
        g2.setFont(F_H2);
        g2.setColor(WHITE);
        drawCentered(g2, "关卡模式 · 选择关卡", 400, 70);
        g2.setFont(F_BODY);
        g2.setColor(MUTED);
        drawCentered(g2, "总星数 ★ " + campaign.progress().totalStars() + " / " + LevelCatalog.MAX_STARS
                + "    已解锁 " + campaign.progress().unlocked() + " / " + LevelCatalog.STAGE_COUNT, 400, 100);

        LevelProgress p = campaign.progress();
        for (int i = 0; i < LevelCatalog.STAGE_COUNT; i++) {
            int n = i + 1;
            StageSpec spec = LevelCatalog.stage(n);
            Rectangle r = nodeRect(i);
            boolean unlocked = p.isUnlocked(n);
            boolean selected = unlocked && n == stageIndex;
            g2.setColor(!unlocked ? new Color(0x182B3F) : (selected ? PANEL_SEL : PANEL));
            g2.fillRoundRect(r.x, r.y, r.width, r.height, 14, 14);
            g2.setStroke(new BasicStroke(selected ? 3f : 1.5f));
            g2.setColor(selected ? ACCENT : BORDER);
            g2.drawRoundRect(r.x, r.y, r.width, r.height, 14, 14);
            g2.setStroke(new BasicStroke(1f));

            int cx = r.x + r.width / 2;
            SceneTheme scene = Scenes.forStage(n);
            g2.setFont(F_SMALL);
            g2.setColor(unlocked ? MUTED : new Color(0x5B7086));
            drawCentered(g2, "第 " + n + " 关 · " + scene.name(), cx, r.y + 26);
            g2.setFont(F_CARD);
            g2.setColor(unlocked ? (selected ? ACCENT : WHITE) : new Color(0x6B8095));
            drawCentered(g2, spec.name(), cx, r.y + 54);
            // 场景色条：本关固定场景的表层高光 / 主色 / 土层主色三色小条
            if (!unlocked) {
                g2.setColor(new Color(0x2C4258));
                g2.fillRoundRect(cx - 40, r.y + 272, 80, 4, 4, 4);
            } else {
                int[] seg = {scene.grassColors()[0], scene.grassColors()[1], scene.dirtColors()[1]};
                for (int k = 0; k < seg.length; k++) {
                    g2.setColor(new Color(seg[k]));
                    g2.fillRect(cx - 42 + k * 28, r.y + 272, 28, 4);
                }
            }

            if (!unlocked) {
                // 锁图标
                g2.setColor(new Color(0x4E647A));
                g2.fillRoundRect(cx - 14, r.y + 126, 28, 22, 6, 6);
                g2.setStroke(new BasicStroke(3f));
                g2.drawArc(cx - 10, r.y + 108, 20, 26, 0, 180);
                g2.setStroke(new BasicStroke(1f));
                g2.setFont(F_BODY);
                g2.setColor(new Color(0x7E93A8));
                drawCentered(g2, "未解锁", cx, r.y + 176);
                drawCentered(g2, "先通过上一关", cx, r.y + 198);
                continue;
            }
            // 星级
            drawStars(g2, cx, r.y + 90, p.starsOf(n), 3, 20);
            // 目标
            g2.setFont(F_SMALL);
            g2.setColor(MUTED);
            drawCentered(g2, spec.goalText(), cx, r.y + 128);
            drawCentered(g2, "时限 " + spec.timeLimitSeconds() + " 秒", cx, r.y + 148);
            // 记录
            g2.setColor(WHITE);
            drawCentered(g2, "最多金币 " + p.bestCoinsOf(n), cx, r.y + 192);
            double t = p.bestTimeOf(n);
            drawCentered(g2, "最佳用时 " + (t > 0 ? GameRenderer.oneDecimal(t) + " 秒" : "—"), cx, r.y + 214);
            g2.setColor(GREEN);
            drawCentered(g2, "金币星门槛 " + spec.coinStarMin(), cx, r.y + 238);
            g2.setColor(MUTED);
            drawCentered(g2, "目标 " + spec.goalCount(), cx, r.y + 260);
        }
        g2.setFont(F_BODY);
        g2.setColor(MUTED);
        drawCentered(g2, "←/→ 选择已解锁关卡    Enter 开始    Esc 返回主菜单    鼠标点击已解锁关卡", 400, 568);
        if (!notice.isBlank()) {
            g2.setColor(new Color(0xFFC857));
            drawCentered(g2, notice, 400, 590);
        }
    }

    private void paintSkinSelect(Graphics2D g2) {
        g2.setColor(BG);
        g2.fillRect(0, 0, 800, 600);
        g2.setFont(F_H2);
        g2.setColor(WHITE);
        drawCentered(g2, "角色皮肤", 400, 48);
        g2.setFont(F_BODY);
        g2.setColor(MUTED);
        drawCentered(g2, "只改外观：配色 + 配件点阵 + 专属特效，碰撞盒与手感保持不变", 400, 70);
        // 右上角显示金币余额（购买皮肤用）
        g2.setFont(F_CARD);
        g2.setColor(new Color(0xFFD24A));
        drawRight(g2, "金币 " + wallet.balance(), 764, 54);

        // 预览小兔按卡片错开相位循环：跑动（两帧交替 + 轻跳）→ 待机；同一 tick 驱动配件交替帧、闪光像素与展示台特效
        long now = System.currentTimeMillis();
        long tick = now / 16L;

        for (int i = 0; i < Skins.ALL.size(); i++) {
            Skin skin = Skins.ALL.get(i);
            Rectangle r = skinCardRect(i);
            boolean cursor = i == skinIndex;
            boolean equipped = skin == Skins.current();

            g2.setColor(cursor ? PANEL_SEL : PANEL);
            g2.fillRoundRect(r.x, r.y, r.width, r.height, 14, 14);
            g2.setStroke(new BasicStroke(cursor ? 3f : 1.5f));
            g2.setColor(cursor ? ACCENT : BORDER);
            g2.drawRoundRect(r.x, r.y, r.width, r.height, 14, 14);
            g2.setStroke(new BasicStroke(1f));

            // 展示台：深色圆角 + 站立投影 + 专属特效 + 大号点阵小兔（18×24 × 3 = 54×72）
            int sx = r.x + 12;
            int sy = r.y + 8;
            int sw = r.width - 24;
            int sh = 112;
            g2.setColor(new Color(0x0D2036));
            g2.fillRoundRect(sx, sy, sw, sh, 10, 10);
            g2.setColor(new Color(0x24405E));
            g2.drawRoundRect(sx, sy, sw, sh, 10, 10);

            int cx = r.x + r.width / 2;
            int floorY = sy + 98;
            g2.setColor(new Color(0x091829));
            g2.fillOval(cx - 27, floorY - 2, 54, 8);

            // 各卡片错开 380ms 相位，避免 6 只小兔整齐划一
            long local = now + i * 380L;
            boolean moving = (local / 1000) % 2 == 0;
            Player.Pose pose = moving
                    ? (((local / 110) % 2 == 0) ? Player.Pose.RUN_A : Player.Pose.RUN_B)
                    : Player.Pose.IDLE;
            int bob = (moving && ((local / 110) % 2 == 0)) ? -2 : 0;

            java.awt.Shape oldClip = g2.getClip();
            g2.clip(new java.awt.geom.RoundRectangle2D.Float(sx + 1, sy + 1, sw - 2, sh - 2, 9, 9));
            PlayerArt.drawLarge(g2, cx, floorY - 72 + bob, pose, 3, skin, tick + i * 11L);
            SkinFx.drawShowcase(g2, sx + 4, sy + 4, sw - 8, sh - 8, cx, floorY, tick, skin);
            g2.setClip(oldClip);

            // 名称与一句话说明
            g2.setFont(F_CARD);
            g2.setColor(cursor ? ACCENT : WHITE);
            drawCentered(g2, skin.name(), cx, r.y + 146);
            g2.setFont(F_SMALL);
            g2.setColor(MUTED);
            drawCentered(g2, skin.tag(), cx, r.y + 168);

            // 状态：使用中（绿底）/ 已拥有可选 / 未拥有显示金币价格（光标所在提示 Enter 购买）
            int py = r.y + 176;
            boolean owned = skinVault.isOwned(skin);
            if (equipped) {
                g2.setColor(GREEN);
                g2.fillRoundRect(cx - 42, py, 84, 20, 10, 10);
                g2.setColor(new Color(0x10261A));
                g2.setFont(F_SMALL);
                drawCentered(g2, "使用中", cx, py + 14);
            } else if (!owned) {
                g2.setColor(cursor ? ACCENT : new Color(0xE8B33C));
                g2.setFont(F_SMALL);
                drawCentered(g2, (cursor ? "Enter 购买 · " : "未拥有 · ") + skin.price() + " 金币", cx, py + 14);
            } else if (cursor) {
                g2.setColor(ACCENT);
                g2.setFont(F_SMALL);
                drawCentered(g2, "Enter 装备", cx, py + 14);
            } else {
                g2.setColor(new Color(0x4E647A));
                g2.setFont(F_SMALL);
                drawCentered(g2, "已拥有", cx, py + 14);
            }
        }

        Rectangle[] bs = skinButtons();
        boolean cursorOwned = skinVault.isOwned(Skins.ALL.get(skinIndex));
        drawButton(g2, bs[0], cursorOwned ? "装备并返回 (Enter)" : "购买并装备 (Enter)", ACCENT);
        drawButton(g2, bs[1], "返回主菜单 (Esc)", MUTED);
        g2.setFont(F_BODY);
        g2.setColor(MUTED);
        drawCentered(g2, "←/→ 或 ↑/↓ 选择    Enter 装备 / 购买    Esc 返回    未拥有的皮肤用金币购买", 400, 574);
        if (!notice.isBlank()) {
            g2.setColor(new Color(0xFFC857));
            drawCentered(g2, notice, 400, 594);
        }

        // 购买确认框（覆盖在卡片之上）
        if (buyConfirmIndex >= 0 && buyConfirmIndex < Skins.ALL.size()) {
            Skin target = Skins.ALL.get(buyConfirmIndex);
            g2.setColor(new Color(4, 10, 18, 175));
            g2.fillRect(0, 0, 800, 600);
            Rectangle panel = new Rectangle(200, 190, 400, 196);
            g2.setColor(new Color(12, 26, 42, 245));
            g2.fillRoundRect(panel.x, panel.y, panel.width, panel.height, 18, 18);
            g2.setStroke(new BasicStroke(2f));
            g2.setColor(ACCENT);
            g2.drawRoundRect(panel.x, panel.y, panel.width, panel.height, 18, 18);
            g2.setStroke(new BasicStroke(1f));
            g2.setFont(F_H2);
            g2.setColor(ACCENT);
            drawCentered(g2, "购买皮肤", 400, 228);
            g2.setFont(F_CARD);
            g2.setColor(WHITE);
            drawCentered(g2, "花费 " + target.price() + " 金币购买「" + target.name() + "」？", 400, 268);
            int bal = wallet.balance();
            g2.setFont(F_BODY);
            if (bal >= target.price()) {
                g2.setColor(GREEN);
                drawCentered(g2, "当前余额 " + bal + " → 购买后 " + (bal - target.price()) + " 金币", 400, 298);
            } else {
                g2.setColor(RED);
                drawCentered(g2, "当前余额 " + bal + "，金币不足（还差 " + (target.price() - bal) + " 金币）", 400, 298);
            }
            Rectangle[] cb = buyConfirmButtons();
            drawButton(g2, cb[0], "确认购买 (Enter)", GREEN);
            drawButton(g2, cb[1], "取消 (Esc)", MUTED);
        }
    }

    private void paintClearOverlay(Graphics2D g2) {
        Rectangle panel = new Rectangle(150, 130, 500, 340);
        g2.setColor(new Color(12, 26, 42, 235));
        g2.fillRoundRect(panel.x, panel.y, panel.width, panel.height, 18, 18);
        g2.setStroke(new BasicStroke(2f));
        g2.setColor(GREEN);
        g2.drawRoundRect(panel.x, panel.y, panel.width, panel.height, 18, 18);
        g2.setStroke(new BasicStroke(1f));

        g2.setFont(F_BIG);
        g2.setColor(ACCENT);
        drawCentered(g2, "过关！", 400, 195);
        g2.setFont(F_H2);
        g2.setColor(WHITE);
        StageSpec spec = LevelCatalog.stage(clearStageNo);
        drawCentered(g2, "第 " + clearStageNo + " 关 · " + spec.name(), 400, 235);
        // 星级
        drawStars(g2, 400, 268, clearStars, 3, 34);
        g2.setFont(F_BODY);
        g2.setColor(WHITE);
        drawCentered(g2, "本局金币：" + clearCoins + " 枚    用时：" + GameRenderer.oneDecimal(clearTimeSec) + " 秒",
                400, 330);
        g2.setFont(F_SMALL);
        g2.setColor(new Color(0xFFD24A));
        drawCentered(g2, "已存入金币账户 · 余额 " + lastBalanceCoins + " 枚", 400, 392);
        if (clearCoins >= spec.coinTotal()) {
            g2.setFont(F_BODY);
            g2.setColor(GREEN);
            drawCentered(g2, "本关 " + spec.coinTotal() + " 枚金币已全部拾取，自动过关！", 400, 304);
        }
        if (clearStageNo >= LevelCatalog.STAGE_COUNT) {
            g2.setFont(F_BODY);
            g2.setColor(GREEN);
            drawCentered(g2, "全部 5 关通关！是否查看总评？", 400, 362);
        } else {
            g2.setFont(F_H2);
            g2.setColor(WHITE);
            drawCentered(g2, "是否进入第 " + (clearStageNo + 1) + " 关？", 400, 364);
        }
        // 按钮
        Rectangle[] bs = clearButtons();
        drawButton(g2, bs[0], clearStageNo >= LevelCatalog.STAGE_COUNT ? "查看总评 (Enter)" : "进入下一关 (Enter)", GREEN);
        drawButton(g2, bs[1], "重玩本关 (R)", ACCENT);
        drawButton(g2, bs[2], "返回选关 (Esc)", MUTED);
    }

    private void paintFailOverlay(Graphics2D g2) {
        Rectangle panel = new Rectangle(200, 170, 400, 250);
        g2.setColor(new Color(12, 26, 42, 235));
        g2.fillRoundRect(panel.x, panel.y, panel.width, panel.height, 18, 18);
        g2.setStroke(new BasicStroke(2f));
        g2.setColor(RED);
        g2.drawRoundRect(panel.x, panel.y, panel.width, panel.height, 18, 18);
        g2.setStroke(new BasicStroke(1f));
        g2.setFont(F_BIG);
        g2.setColor(RED);
        drawCentered(g2, "挑战失败", 400, 240);
        g2.setFont(F_BODY);
        g2.setColor(WHITE);
        drawCentered(g2, "爱心用完或时间耗尽，本关未通过（不计进度）", 400, 280);
        g2.setColor(MUTED);
        drawCentered(g2, "第 " + campaign.currentStage() + " 关 · "
                + LevelCatalog.stage(campaign.currentStage()).name(), 400, 308);
        g2.setFont(F_BODY);
        g2.setColor(new Color(0xFFD24A));
        drawCentered(g2, "本局金币 +" + lastGainCoins + " 已存入 · 余额 " + lastBalanceCoins + " 枚", 400, 334);
        Rectangle[] bs = failButtons();
        drawButton(g2, bs[0], "重试本关 (Enter/R)", GREEN);
        drawButton(g2, bs[1], "返回选关 (Esc)", MUTED);
    }

    // ===================== 双人闯关绘制 =====================

    /** 双人选关页：5 张关卡卡（锁定 / 星数 / 最佳晶石 / 最佳用时 / 三星线）+ 选中关卡提示条。 */
    private void paintCoopSelect(Graphics2D g2) {
        g2.setColor(BG);
        g2.fillRect(0, 0, 800, 600);
        g2.setFont(F_H2);
        g2.setColor(WHITE);
        drawCentered(g2, "双人闯关 · 选择关卡", 400, 50);
        g2.setFont(F_BODY);
        g2.setColor(MUTED);
        drawCentered(g2, "总星数 ★ " + coopProgress.totalStars() + " / " + CoopCatalog.MAX_STARS
                + "    已通关 " + coopProgress.clearedCount() + " / " + CoopCatalog.LEVEL_COUNT
                + "    过关后解锁下一关", 400, 76);
        // 两侧键位小字提醒
        g2.setFont(F_SMALL);
        g2.setColor(new Color(0xFF9A58));
        g2.drawString("炎（男·火）：A/D 移动  W 跳  S 下穿", 34, 102);
        g2.setColor(new Color(0x7FD4FF));
        drawRight(g2, "霜（女·水）：←/→ 移动  ↑ 跳  ↓ 下穿", 766, 102);

        for (int i = 0; i < CoopCatalog.LEVEL_COUNT; i++) {
            int n = i + 1;
            CoopLevel level = CoopCatalog.level(n);
            SceneTheme scene = Scenes.byId(level.sceneId());
            Rectangle r = coopCardRect(i);
            boolean unlocked = coopProgress.isUnlocked(n);
            boolean selected = unlocked && n == coopIndex;
            g2.setColor(!unlocked ? new Color(0x182B3F) : (selected ? PANEL_SEL : PANEL));
            g2.fillRoundRect(r.x, r.y, r.width, r.height, 14, 14);
            g2.setStroke(new BasicStroke(selected ? 3f : 1.5f));
            g2.setColor(selected ? ACCENT : BORDER);
            g2.drawRoundRect(r.x, r.y, r.width, r.height, 14, 14);
            g2.setStroke(new BasicStroke(1f));

            int cx = r.x + r.width / 2;
            // 场景三色条（与单人选关一致），放在卡面顶部
            if (!unlocked) {
                g2.setColor(new Color(0x2C4258));
                g2.fillRoundRect(cx - 40, r.y + 8, 80, 4, 4, 4);
            } else {
                int[] seg = {scene.grassColors()[0], scene.grassColors()[1], scene.dirtColors()[1]};
                for (int k = 0; k < seg.length; k++) {
                    g2.setColor(new Color(seg[k]));
                    g2.fillRect(cx - 42 + k * 28, r.y + 8, 28, 4);
                }
            }
            g2.setFont(F_SMALL);
            g2.setColor(unlocked ? MUTED : new Color(0x5B7086));
            drawCentered(g2, "第 " + n + " 关 · " + scene.name(), cx, r.y + 28);
            g2.setFont(F_CARD);
            g2.setColor(unlocked ? (selected ? ACCENT : WHITE) : new Color(0x6B8095));
            drawCentered(g2, level.name(), cx, r.y + 52);

            if (!unlocked) {
                g2.setColor(new Color(0x4E647A));
                g2.fillRoundRect(cx - 14, r.y + 66, 28, 22, 6, 6);
                g2.setStroke(new BasicStroke(3f));
                g2.drawArc(cx - 10, r.y + 48, 20, 26, 0, 180);
                g2.setStroke(new BasicStroke(1f));
                g2.setFont(F_BODY);
                g2.setColor(new Color(0x7E93A8));
                drawCentered(g2, "未解锁", cx, r.y + 114);
                drawCentered(g2, "先通过第 " + (n - 1) + " 关", cx, r.y + 136);
                continue;
            }
            drawStars(g2, cx, r.y + 74, coopProgress.starsOf(n), CoopCatalog.STARS_PER_LEVEL, 18);
            g2.setFont(F_SMALL);
            g2.setColor(WHITE);
            drawCentered(g2, "共享 " + level.initialLives() + " 颗爱心", cx, r.y + 96);
            g2.setColor(MUTED);
            drawCentered(g2, "最佳晶石 " + coopProgress.bestCrystalsOf(n) + " / " + level.crystalTotal(), cx, r.y + 114);
            double t = coopProgress.bestTimeOf(n);
            drawCentered(g2, "最佳用时 " + (t > 0 ? GameRenderer.oneDecimal(t) + " 秒" : "—"), cx, r.y + 132);
            g2.setColor(new Color(0xFFD24A));
            drawCentered(g2, "三星线 ≤ " + (int) level.parTimeSec() + " 秒", cx, r.y + 150);
        }

        // 底部提示条：当前光标关卡的过关思路
        CoopLevel cur = CoopCatalog.level(coopIndex);
        g2.setColor(PANEL);
        g2.fillRoundRect(40, 454, 720, 88, 12, 12);
        g2.setStroke(new BasicStroke(1.5f));
        g2.setColor(BORDER);
        g2.drawRoundRect(40, 454, 720, 88, 12, 12);
        g2.setStroke(new BasicStroke(1f));
        g2.setFont(F_SMALL);
        g2.setColor(ACCENT);
        g2.drawString("第 " + coopIndex + " 关「" + cur.name() + "」思路", 56, 476);
        g2.setFont(F_BODY);
        g2.setColor(new Color(0xE2ECF6));
        int hy = 498;
        for (String line : wrap(g2, cur.hint(), 690)) {
            g2.drawString(line, 56, hy);
            hy += 18;
        }

        g2.setFont(F_BODY);
        g2.setColor(MUTED);
        drawCentered(g2, "←/→ 选择已解锁关卡    Enter 开始    1–9/0 直达    Esc 返回主菜单    鼠标点击关卡", 400, 566);
        if (!notice.isBlank()) {
            g2.setColor(new Color(0xFFC857));
            drawCentered(g2, notice, 400, 588);
        }
    }

    private void paintCoopPlaying(Graphics2D g2) {
        if (coopSnap == null) {
            g2.setColor(BG);
            g2.fillRect(0, 0, 800, 600);
            return;
        }
        CoopRenderer.draw(g2, coopSnap);
    }

    /** 双人过关 / 失败浮层垫底：最后一帧场景 + 半透明暗幕。 */
    private void paintCoopBackdrop(Graphics2D g2) {
        if (coopSnap != null) {
            CoopRenderer.drawScene(g2, coopSnap);
        } else {
            g2.setColor(BG);
            g2.fillRect(0, 0, 800, 600);
        }
        g2.setColor(new Color(6, 14, 24, 170));
        g2.fillRect(0, 0, 800, 600);
    }

    private static void drawOverlayPanel(Graphics2D g2, Rectangle panel, Color border) {
        g2.setColor(new Color(12, 26, 42, 235));
        g2.fillRoundRect(panel.x, panel.y, panel.width, panel.height, 18, 18);
        g2.setStroke(new BasicStroke(2f));
        g2.setColor(border);
        g2.drawRoundRect(panel.x, panel.y, panel.width, panel.height, 18, 18);
        g2.setStroke(new BasicStroke(1f));
    }

    private void paintCoopClearOverlay(Graphics2D g2) {
        CoopLevel level = CoopCatalog.level(coopLevelNo);
        drawOverlayPanel(g2, new Rectangle(150, 128, 500, 344), GREEN);
        g2.setFont(F_BIG);
        g2.setColor(ACCENT);
        drawCentered(g2, "过关！", 400, 188);
        g2.setFont(F_H2);
        g2.setColor(WHITE);
        drawCentered(g2, "双人闯关 · 第 " + coopLevelNo + " 关 · " + level.name(), 400, 224);
        drawStars(g2, 400, 260, coopStars, CoopCatalog.STARS_PER_LEVEL, 34);
        g2.setFont(F_BODY);
        g2.setColor(WHITE);
        drawCentered(g2, "用时：" + GameRenderer.oneDecimal(coopTimeSec)
                + " 秒    晶石：" + coopCrystals + " / " + coopCrystalTotal, 400, 300);
        g2.setFont(F_SMALL);
        g2.setColor(MUTED);
        drawCentered(g2, "过关 1★ · 用时 ≤ " + (int) level.parTimeSec()
                + " 秒 +1★ · 集齐晶石 +1★", 400, 324);
        g2.setFont(F_BODY);
        g2.setColor(coopNewBest ? new Color(0xFFD24A) : MUTED);
        drawCentered(g2, coopNewBest ? "刷新本关最佳记录，已保存进度" : "与历史最佳持平，进度未变化", 400, 350);
        if (coopHasNextLevel()) {
            g2.setFont(F_SMALL);
            g2.setColor(ACCENT);
            drawCentered(g2, "下一关「第 " + (coopLevelNo + 1) + " 关 · "
                    + CoopCatalog.level(coopLevelNo + 1).name() + "」已解锁，按 Enter 直接进入", 400, 372);
        } else if (coopLevelNo >= CoopCatalog.LEVEL_COUNT) {
            g2.setFont(F_SMALL);
            g2.setColor(ACCENT);
            drawCentered(g2, "十关全部通关！可按 R 再刷满分，或 Esc 回选关页", 400, 372);
        }
        if (!notice.isBlank()) {
            g2.setFont(F_SMALL);
            g2.setColor(new Color(0xFFC857));
            drawCentered(g2, notice, 400, 394);
        }
        Rectangle[] bs = coopClearButtons();
        drawButton(g2, bs[0], coopHasNextLevel() ? "下一关 (Enter)" : "再玩一次 (Enter)", GREEN);
        drawButton(g2, bs[1], "重玩本关 (R)", ACCENT);
        drawButton(g2, bs[2], "返回选关 (Esc)", MUTED);
    }

    private void paintCoopFailOverlay(Graphics2D g2) {
        CoopLevel level = CoopCatalog.level(coopLevelNo);
        drawOverlayPanel(g2, new Rectangle(150, 128, 500, 344), RED);
        g2.setFont(F_BIG);
        g2.setColor(RED);
        drawCentered(g2, "挑战失败", 400, 190);
        g2.setFont(F_H2);
        g2.setColor(WHITE);
        drawCentered(g2, "双人闯关 · 第 " + coopLevelNo + " 关 · " + level.name(), 400, 226);
        g2.setFont(F_BODY);
        g2.setColor(WHITE);
        drawCentered(g2, "共享的 " + level.initialLives() + " 颗爱心已用完，本关未通过（不计进度）", 400, 264);
        g2.setFont(F_SMALL);
        g2.setColor(MUTED);
        drawCentered(g2, "已拾晶石：" + coopCrystals + " / " + coopCrystalTotal
                + "    用时：" + GameRenderer.oneDecimal(coopTimeSec) + " 秒", 400, 294);
        g2.setColor(new Color(0xFFD24A));
        int hy = 324;
        for (String line : wrap(g2, "提示：" + level.hint(), 420)) {
            drawCentered(g2, line, 400, hy);
            hy += 18;
        }
        if (!notice.isBlank()) {
            g2.setFont(F_SMALL);
            g2.setColor(new Color(0xFFC857));
            drawCentered(g2, notice, 400, 392);
        }
        Rectangle[] bs = coopFailButtons();
        drawButton(g2, bs[0], "重试本关 (Enter/R)", GREEN);
        drawButton(g2, bs[1], "返回选关 (Esc)", MUTED);
    }

    // ===================== 探索闯关绘制 =====================

    private void paintExplorePlaying(Graphics2D g2) {
        if (exploreSnap == null) {
            g2.setColor(BG);
            g2.fillRect(0, 0, 800, 600);
            return;
        }
        ExploreRenderer.draw(g2, exploreSnap);
        if (exploreMapOpen) {
            ExploreRenderer.drawFullMap(g2, exploreSnap);
        }
    }

    /** 探索过关 / 失败浮层垫底：最后一帧宽世界画面 + 半透明暗幕。 */
    private void paintExploreBackdrop(Graphics2D g2) {
        if (exploreSnap != null) {
            ExploreRenderer.drawScene(g2, exploreSnap);
        } else {
            g2.setColor(BG);
            g2.fillRect(0, 0, 800, 600);
        }
        g2.setColor(new Color(6, 14, 24, 170));
        g2.fillRect(0, 0, 800, 600);
    }

    /** 探索闯关照例页：展示第 1 关的概况、规则与最佳记录。 */
    private void paintExploreSelect(Graphics2D g2) {
        g2.setColor(BG);
        g2.fillRect(0, 0, 800, 600);
        g2.setFont(F_H2);
        g2.setColor(WHITE);
        drawCentered(g2, "探索闯关 · 选择关卡", 400, 46);
        g2.setFont(F_BODY);
        g2.setColor(MUTED);
        drawCentered(g2, "总星数 ★ " + exploreProgress.totalStars() + " / " + ExploreCatalog.MAX_STARS
                + "    已通关 " + exploreProgress.clearedCount() + " / " + ExploreCatalog.LEVEL_COUNT
                + "    过关后解锁下一关", 400, 68);

        // 关卡卡片行：每张显示主题、关卡名、历史最高星、最佳记录与探索度；未解锁显示锁
        Rectangle[] cards = exploreLevelCards();
        for (int i = 0; i < cards.length; i++) {
            int n = i + 1;
            ExploreLevel level = ExploreCatalog.level(n);
            SceneTheme scene = Scenes.all().get(Math.floorMod(level.themeIndex(), Scenes.all().size()));
            Rectangle r = cards[i];
            boolean unlocked = exploreProgress.isUnlocked(n);
            boolean selected = n == exploreSelectIndex;
            int cx = r.x + r.width / 2;
            g2.setColor(!unlocked ? new Color(0x182B3F) : (selected ? PANEL_SEL : PANEL));
            g2.fillRoundRect(r.x, r.y, r.width, r.height, 14, 14);
            g2.setStroke(new BasicStroke(selected ? 3f : 1.5f));
            g2.setColor(selected ? ACCENT : BORDER);
            g2.drawRoundRect(r.x, r.y, r.width, r.height, 14, 14);
            g2.setStroke(new BasicStroke(1f));
            // 场景三色条
            if (!unlocked) {
                g2.setColor(new Color(0x2C4258));
                g2.fillRoundRect(cx - 40, r.y + 10, 80, 4, 4, 4);
            } else {
                int[] seg = {scene.grassColors()[0], scene.grassColors()[1], scene.dirtColors()[1]};
                for (int k = 0; k < seg.length; k++) {
                    g2.setColor(new Color(seg[k]));
                    g2.fillRect(cx - 42 + k * 28, r.y + 10, 28, 4);
                }
            }
            // 4 关起卡片会收窄，文字同步缩一号，避免贴边
            Font cardSmall = r.width < 190 ? F_SMALL.deriveFont(11f) : F_SMALL;
            Font cardBody = r.width < 190 ? F_BODY.deriveFont(11f) : F_BODY;
            g2.setFont(cardSmall);
            g2.setColor(unlocked ? MUTED : new Color(0x5B7086));
            drawCentered(g2, "第 " + n + " 关 · " + scene.name(), cx, r.y + 30);
            g2.setFont(F_CARD);
            g2.setColor(unlocked ? (selected ? ACCENT : WHITE) : new Color(0x6B8095));
            drawCentered(g2, level.name(), cx, r.y + 54);
            if (!unlocked) {
                // 锁图标（与双人选关页同画法）
                g2.setColor(new Color(0x4E647A));
                g2.fillRoundRect(cx - 14, r.y + 72, 28, 22, 6, 6);
                g2.setStroke(new BasicStroke(3f));
                g2.drawArc(cx - 10, r.y + 54, 20, 26, 0, 180);
                g2.setStroke(new BasicStroke(1f));
                g2.setFont(cardBody);
                g2.setColor(new Color(0x7E93A8));
                drawCentered(g2, "未解锁", cx, r.y + 112);
                drawCentered(g2, "先通过第 " + (n - 1) + " 关", cx, r.y + 130);
                continue;
            }
            drawStars(g2, cx, r.y + 80, exploreProgress.starsOf(n), ExploreCatalog.STARS_PER_LEVEL, 18);
            g2.setFont(cardSmall);
            if (exploreProgress.isCleared(n)) {
                g2.setColor(WHITE);
                drawCentered(g2, "最佳 " + GameRenderer.oneDecimal(exploreProgress.bestTimeOf(n))
                        + " 秒 · 金币 " + exploreProgress.bestCoinsOf(n) + "/" + level.coins().size(),
                        cx, r.y + 102);
                g2.setColor(MUTED);
                drawCentered(g2, "晶石 " + exploreProgress.bestPearlsOf(n) + "/" + level.pearls().size()
                        + " · 探索 " + exploreProgress.explorationPercent(n) + "%", cx, r.y + 122);
            } else {
                g2.setColor(MUTED);
                drawCentered(g2, "尚未通关 · 探索 " + exploreProgress.explorationPercent(n) + "%",
                        cx, r.y + 102);
                drawCentered(g2, "金币 " + level.coins().size() + " · 晶石 " + level.pearls().size()
                        + " · 敌人 " + totalEnemies(level), cx, r.y + 122);
            }
        }

        // 选中关卡详情面板
        Rectangle detail = new Rectangle(100, 236, 600, 80);
        g2.setColor(PANEL);
        g2.fillRoundRect(detail.x, detail.y, detail.width, detail.height, 12, 12);
        g2.setStroke(new BasicStroke(1.5f));
        g2.setColor(BORDER);
        g2.drawRoundRect(detail.x, detail.y, detail.width, detail.height, 12, 12);
        g2.setStroke(new BasicStroke(1f));

        int sel = exploreSelectIndex;
        ExploreLevel selLevel = ExploreCatalog.level(sel);
        SceneTheme selScene = Scenes.all().get(Math.floorMod(selLevel.themeIndex(), Scenes.all().size()));
        boolean selUnlocked = exploreProgress.isUnlocked(sel);
        boolean selCleared = exploreProgress.isCleared(sel);
        g2.setFont(F_SMALL);
        g2.setColor(ACCENT);
        drawCentered(g2, "第 " + sel + " 关「" + selLevel.name() + "」 · " + selScene.name()
                + " · " + selLevel.worldWidth() + "px（" + selLevel.rooms().size() + " 个区域）"
                + " · 金币 " + selLevel.coins().size() + " · 晶石 " + selLevel.pearls().size()
                + " · 检查点 " + selLevel.checkpoints().size() + " · 敌人 " + totalEnemies(selLevel)
                + (selLevel.walls().isEmpty() ? "" : " · 藤蔓墙 " + selLevel.walls().size())
                + (selLevel.timedGates().isEmpty() ? "" : " · 棘门 " + selLevel.timedGates().size()),
                400, detail.y + 22);

        if (!selUnlocked) {
            g2.setFont(F_SMALL);
            g2.setColor(new Color(0xFFC857));
            drawCentered(g2, "本关未解锁 —— 先通过第 " + (sel - 1) + " 关", 400, detail.y + 47);
            g2.setColor(MUTED);
            drawCentered(g2, "过关后自动解锁下一关，进度写入探索存档", 400, detail.y + 68);
        } else {
            // 三星条件逐项对照历史最佳：过关 1★ / 用时 ≤ par +1★ / 集齐晶石 +1★
            Color done = GREEN;
            Color todo = new Color(0x7E93A8);
            Color near = new Color(0xFFC857);
            double best = exploreProgress.bestTimeOf(sel);
            int totalPearls = selLevel.pearls().size();
            int bestPearls = exploreProgress.bestPearlsOf(sel);
            boolean timeStar = selCleared && best > 0 && best <= selLevel.parTimeSec();
            boolean pearlStar = selCleared && totalPearls > 0 && bestPearls >= totalPearls;
            String[] parts = {
                    selCleared ? "过关 √（1★）" : "过关（1★）",
                    "用时 ≤ " + GameRenderer.oneDecimal(selLevel.parTimeSec()) + " 秒"
                            + (selCleared && best > 0 ? "（最佳 " + GameRenderer.oneDecimal(best) + " 秒）" : "")
                            + " +1★" + (timeStar ? " √" : ""),
                    totalPearls > 0
                            ? "集齐晶石 " + bestPearls + "/" + totalPearls + " +1★" + (pearlStar ? " √" : "")
                            : "本关无晶石"
            };
            Color[] colors = {
                    selCleared ? done : todo,
                    !selCleared ? todo : (timeStar ? done : near),
                    !selCleared ? todo : (pearlStar ? done : near)
            };
            drawCenteredParts(g2, 400, detail.y + 47, parts, colors);

            g2.setFont(F_SMALL);
            g2.setColor(MUTED);
            int cells = ExploreFog.cols(selLevel.worldWidth()) * ExploreFog.rows();
            drawCentered(g2, "本关探索度 " + exploreProgress.explorationPercent(sel)
                    + "%（" + exploreProgress.exploredCount(sel) + "/" + cells + " 格）"
                    + (selCleared ? " · 历史最高 ★ " + exploreProgress.starsOf(sel) + " / "
                            + ExploreCatalog.STARS_PER_LEVEL : " · 尚未通关"),
                    400, detail.y + 68);
        }

        // 武器选择条（D 阶段：三把全开，选一把带入关卡）
        paintExploreWeaponCards(g2);

        Rectangle[] bs = exploreSelectButtons();
        drawButton(g2, bs[0], selUnlocked ? "开始探索 (Enter)" : "通关第 " + (sel - 1) + " 关解锁",
                selUnlocked ? GREEN : MUTED);
        drawButton(g2, bs[1], "返回主菜单 (Esc)", MUTED);
        g2.setFont(F_BODY);
        g2.setColor(MUTED);
        drawCentered(g2, "←/→ 或 A/D 选择关卡    Q/E 切换武器    Enter 开始    Esc 返回主菜单", 400, 492);
        g2.setFont(F_SMALL);
        g2.setColor(new Color(0xBFD3E6));
        drawCentered(g2, "检查点碰触激活，受伤回旗子重生（金币保留、区段不回刷）· Tab 看全屏地图 · 3 心用尽即失败", 400, 514);
        drawCentered(g2, "J 攻击：短刃 / 长枪 / 短弓（箭 12，检查点补满）· 高台藏晶石 · 钥匙开闸门 · 武器破藤墙 · 踩板开棘门", 400, 532);
        if (!notice.isBlank()) {
            g2.setFont(F_SMALL);
            g2.setColor(new Color(0xFFC857));
            drawCentered(g2, notice, 400, 558);
        }
    }

    /** 探索选关页的武器选择条：三张卡片，选中者高亮描边。 */
    private void paintExploreWeaponCards(Graphics2D g2) {
        Rectangle[] cards = exploreWeaponCards();
        Weapon[] all = Weapon.values();
        g2.setFont(F_SMALL);
        g2.setColor(MUTED);
        drawCentered(g2, "选择武器（Q/E 切换，也可鼠标点击）", 400, 334);
        for (int i = 0; i < cards.length; i++) {
            Rectangle r = cards[i];
            boolean selected = all[i] == exploreWeapon;
            g2.setColor(selected ? new Color(0x22384E) : PANEL);
            g2.fillRoundRect(r.x, r.y, r.width, r.height, 12, 12);
            g2.setStroke(new BasicStroke(selected ? 2.5f : 1.5f));
            g2.setColor(selected ? ACCENT : BORDER);
            g2.drawRoundRect(r.x, r.y, r.width, r.height, 12, 12);
            g2.setStroke(new BasicStroke(1f));
            String[] lines = exploreWeaponCardLines(all[i]);
            g2.setFont(F_H2);
            g2.setColor(selected ? ACCENT : WHITE);
            drawCentered(g2, all[i].label(), r.x + r.width / 2, r.y + 24);
            g2.setFont(F_SMALL);
            g2.setColor(selected ? WHITE : MUTED);
            drawCentered(g2, lines[0], r.x + r.width / 2, r.y + 44);
            g2.setColor(new Color(0xBFD3E6));
            drawCentered(g2, lines[1], r.x + r.width / 2, r.y + 62);
        }
    }

    private static String[] exploreWeaponCardLines(Weapon w) {
        return switch (w) {
            case SWORD -> new String[]{"近战 · 快砍", "18 帧 · 贴身压制"};
            case SPEAR -> new String[]{"中距 · 贯穿", "26 帧 · 一枪穿排"};
            case BOW -> new String[]{"远程 · 箭袋 12", "射程 420 · 检查点补箭"};
        };
    }

    private void paintExploreClearOverlay(Graphics2D g2) {
        ExploreLevel level = ExploreCatalog.level(exploreLevelNo);
        drawOverlayPanel(g2, new Rectangle(150, 128, 500, 344), GREEN);
        g2.setFont(F_BIG);
        g2.setColor(ACCENT);
        drawCentered(g2, "过关！", 400, 188);
        g2.setFont(F_H2);
        g2.setColor(WHITE);
        drawCentered(g2, "探索闯关 · 第 " + exploreLevelNo + " 关 · " + level.name(), 400, 222);
        // 星级：按 exploreStarsSounded 逐颗点亮（tickExploreStars 推进并各响一声）
        drawStars(g2, 400, 268, exploreStarsSounded, ExploreCatalog.STARS_PER_LEVEL, 34);

        // 三星条件明细：本局实际结果逐项对照
        boolean gotTime = exploreTimeSec > 0 && exploreTimeSec <= level.parTimeSec();
        boolean gotPearls = explorePearlsTotal > 0 && explorePearlsCollected >= explorePearlsTotal;
        Color done = new Color(0x8FD05F);
        Color miss = new Color(0x7E93A8);
        String[] parts = {
                "过关 1★ √",
                "用时 ≤ " + GameRenderer.oneDecimal(level.parTimeSec()) + " 秒 +1★" + (gotTime ? " √" : " ×"),
                "集齐晶石 " + explorePearlsCollected + "/" + explorePearlsTotal + " +1★"
                        + (gotPearls ? " √" : " ×")
        };
        Color[] colors = {done, gotTime ? done : miss, gotPearls ? done : miss};
        g2.setFont(F_SMALL);
        drawCenteredParts(g2, 400, 296, parts, colors);

        g2.setFont(F_BODY);
        g2.setColor(WHITE);
        drawCentered(g2, "用时 " + GameRenderer.oneDecimal(exploreTimeSec) + " 秒    金币 "
                + exploreCoinsCollected + " / " + exploreCoinsTotal + "（已入账）    晶石 "
                + explorePearlsCollected + " / " + explorePearlsTotal, 400, 322);
        g2.setFont(F_SMALL);
        g2.setColor(MUTED);
        drawCentered(g2, "全程 " + level.worldWidth() + "px · 检查点 " + level.checkpoints().size()
                + " 个 · 敌人 " + totalEnemies(level) + " 只 · 武器击败 " + exploreKills
                + " · 踩踏 " + exploreStomps
                + (exploreWallsTotal > 0 ? " · 破墙 " + exploreWallsBroken + "/" + exploreWallsTotal : "")
                + (exploreTimedGateCount > 0 ? " · 棘门 " + exploreTimedGateCount + " 座" : ""),
                400, 346);
        g2.setFont(F_BODY);
        g2.setColor(exploreNewBest ? new Color(0xFFD24A) : MUTED);
        int bestStars = exploreProgress.starsOf(exploreLevelNo);
        drawCentered(g2, exploreNewBest
                ? "刷新最佳记录（★ " + bestStars + " / " + ExploreCatalog.STARS_PER_LEVEL + "），已保存探索进度"
                : "历史最高 ★ " + bestStars + " / " + ExploreCatalog.STARS_PER_LEVEL + "，进度未变化", 400, 370);
        if (!notice.isBlank()) {
            g2.setFont(F_SMALL);
            g2.setColor(new Color(0xFFC857));
            drawCentered(g2, notice, 400, 394);
        }
        Rectangle[] bs = exploreClearButtons();
        drawButton(g2, bs[0], exploreNextLevel > 0 ? "下一关 (Enter/R)" : "再玩一次 (Enter/R)", GREEN);
        drawButton(g2, bs[1], "返回选关页 (Esc)", MUTED);
    }

    private void paintExploreFailOverlay(Graphics2D g2) {
        ExploreLevel level = ExploreCatalog.level(exploreLevelNo);
        drawOverlayPanel(g2, new Rectangle(150, 128, 500, 344), RED);
        g2.setFont(F_BIG);
        g2.setColor(RED);
        drawCentered(g2, "挑战失败", 400, 190);
        g2.setFont(F_H2);
        g2.setColor(WHITE);
        drawCentered(g2, "探索闯关 · 第 " + exploreLevelNo + " 关 · " + level.name(), 400, 226);
        g2.setFont(F_BODY);
        g2.setColor(WHITE);
        drawCentered(g2, "3 颗爱心已用完，本关未通过（不计进度）", 400, 264);
        g2.setFont(F_SMALL);
        g2.setColor(MUTED);
        drawCentered(g2, "已拾金币：" + exploreCoinsCollected + " / " + exploreCoinsTotal + "（已入账）"
                + "    晶石：" + explorePearlsCollected + " / " + explorePearlsTotal
                + "    用时：" + GameRenderer.oneDecimal(exploreTimeSec) + " 秒", 400, 294);
        g2.setColor(new Color(0xFFD24A));
        String cpLine = exploreRetryCheckpoint >= 0
                ? "最近检查点：第 " + (exploreRetryCheckpoint + 1) + " 面旗子 —— 重试将从这里继续"
                : "尚未到达检查点 —— 重试将从关卡起点开始";
        drawCentered(g2, cpLine, 400, 324);
        if (!notice.isBlank()) {
            g2.setColor(new Color(0xFFC857));
            drawCentered(g2, notice, 400, 392);
        }
        Rectangle[] bs = exploreFailButtons();
        drawButton(g2, bs[0], "重试本关 (Enter/R)", GREEN);
        drawButton(g2, bs[1], "返回选关页 (Esc)", MUTED);
    }

    private static int totalEnemies(ExploreLevel level) {
        int n = 0;
        for (ExploreLevel.Section sec : level.sections()) {
            n += sec.spawns().size();
        }
        return n;
    }

    private void paintResult(Graphics2D g2) {
        g2.setColor(BG);
        g2.fillRect(0, 0, 800, 600);
        g2.setFont(F_BIG);
        g2.setColor(ACCENT);
        drawCentered(g2, resultTitle, 400, 130);
        g2.setFont(F_H2);
        g2.setColor(MUTED);
        drawCentered(g2, resultMode.displayName(), 400, 172);

        g2.setFont(F_H2);
        g2.setColor(WHITE);
        int y = 244;
        drawCentered(g2, "金币：" + resultCoins + " 枚", 400, y);
        y += 38;
        g2.setFont(F_BODY);
        g2.setColor(new Color(0xFFD24A));
        drawCentered(g2, "已存入金币账户 · 当前余额 " + lastBalanceCoins + " 枚", 400, y);
        y += 40;
        if (resultMode == GameMode.SURVIVAL) {
            g2.setFont(F_H2);
            g2.setColor(WHITE);
            drawCentered(g2, "存活时间：" + (int) resultSurviveSec + " 秒", 400, y);
            y += 42;
        }
        g2.setColor(MUTED);
        g2.setFont(F_BODY);
        drawCentered(g2, "得分：" + resultScore, 400, y);
        y += 42;
        if (resultNewRecord) {
            g2.setFont(F_H2);
            g2.setColor(GREEN);
            drawCentered(g2, "★ 新纪录！", 400, y);
        } else {
            g2.setFont(F_BODY);
            g2.setColor(MUTED);
            String best = switch (resultMode) {
                case SURVIVAL -> "最长存活 " + records.best(GameMode.SURVIVAL) + " 秒";
                default -> "最高金币 " + records.best(resultMode) + " 枚";
            };
            drawCentered(g2, "历史最佳：" + best, 400, y);
        }
        Rectangle[] bs = resultButtons();
        drawButton(g2, bs[0], "再来一局 (Enter/R)", ACCENT);
        drawButton(g2, bs[1], "返回主菜单 (Esc)", MUTED);
    }

    /** 音乐页：歌单列表（9 行滚动）+ 播放控制 + 两条音量条 + 状态提示。 */
    private void paintMusic(Graphics2D g2) {
        g2.setColor(BG);
        g2.fillRect(0, 0, 800, 600);
        g2.setFont(F_H2);
        g2.setColor(WHITE);
        drawCentered(g2, "音乐播放器", 400, 46);
        g2.setFont(F_SMALL);
        g2.setColor(MUTED);
        drawCentered(g2, "自动扫描 audio/music/ 下的 .mp3 与 .wav（加歌后重启游戏生效）· 设置自动保存", 400, 68);

        int n = musicTracks.size();
        int playing = AudioEngine.currentIndex();
        boolean pausedNow = AudioEngine.isPaused();
        boolean mutedNow = AudioEngine.isMuted();

        // 正在播放状态（左：曲名；右：可见范围 / 总数）
        g2.setFont(F_BODY);
        if (n > 0 && playing >= 0 && playing < n) {
            g2.setColor(pausedNow ? MUTED : GREEN);
            String state = pausedNow ? "已暂停：" : "正在播放：";
            g2.drawString(state + musicTracks.get(playing).title() + (mutedNow ? "（已静音）" : ""),
                    MUSIC_LIST_X, 100);
        } else {
            g2.setColor(MUTED);
            g2.drawString("未在播放", MUSIC_LIST_X, 100);
        }
        if (n > 0) {
            g2.setFont(F_SMALL);
            g2.setColor(MUTED);
            int from = musicScroll + 1;
            int to = Math.min(n, musicScroll + MUSIC_VISIBLE_ROWS);
            drawRight(g2, "第 " + from + "–" + to + " 首 / 共 " + n + " 首", MUSIC_LIST_X + MUSIC_LIST_W, 100);
        }

        if (n == 0) {
            // 空歌单占位说明
            g2.setColor(PANEL);
            g2.fillRoundRect(MUSIC_LIST_X, MUSIC_LIST_Y, MUSIC_LIST_W, 200, 14, 14);
            g2.setStroke(new BasicStroke(1.5f));
            g2.setColor(BORDER);
            g2.drawRoundRect(MUSIC_LIST_X, MUSIC_LIST_Y, MUSIC_LIST_W, 200, 14, 14);
            g2.setStroke(new BasicStroke(1f));
            g2.setFont(F_CARD);
            g2.setColor(ACCENT);
            drawCentered(g2, "还没有找到歌曲", 400, MUSIC_LIST_Y + 62);
            g2.setFont(F_BODY);
            g2.setColor(WHITE);
            drawCentered(g2, "把 .mp3 或 .wav 文件放进游戏目录下的 audio/music/ 文件夹", 400, MUSIC_LIST_Y + 100);
            g2.setColor(MUTED);
            drawCentered(g2, "放好后重启游戏，歌曲会自动出现在这里", 400, MUSIC_LIST_Y + 128);
        } else {
            for (int slot = 0; slot < MUSIC_VISIBLE_ROWS; slot++) {
                int idx = musicScroll + slot;
                if (idx >= n) {
                    break;
                }
                MusicTrack t = musicTracks.get(idx);
                Rectangle r = musicRowRect(slot);
                boolean cursorRow = idx == musicSelected;
                boolean isPlaying = idx == playing;
                g2.setColor(cursorRow ? PANEL_SEL : PANEL);
                g2.fillRoundRect(r.x, r.y, r.width, r.height, 10, 10);
                if (cursorRow) {
                    g2.setStroke(new BasicStroke(2f));
                    g2.setColor(ACCENT);
                    g2.drawRoundRect(r.x, r.y, r.width, r.height, 10, 10);
                    g2.setStroke(new BasicStroke(1f));
                }
                // 序号 / 播放标记
                g2.setFont(F_SMALL);
                g2.setColor(isPlaying ? GREEN : MUTED);
                g2.drawString(isPlaying ? (pausedNow ? "II" : "●") : String.format("%02d", idx + 1),
                        r.x + 12, r.y + 21);
                // 曲名
                g2.setFont(cursorRow ? F_BUTTON : F_BODY);
                g2.setColor(cursorRow ? ACCENT : WHITE);
                g2.drawString(t.title(), r.x + 44, r.y + 21);
                // 右侧状态
                if (isPlaying) {
                    g2.setFont(F_SMALL);
                    g2.setColor(GREEN);
                    drawRight(g2, pausedNow ? "已暂停" : "播放中", r.x + r.width - 12, r.y + 21);
                }
            }
        }

        // 5 个控制按钮
        Rectangle[] bs = musicControlButtons();
        String[] labels = {
                "上一首 ←",
                pausedNow ? "继续 (空格)" : "暂停 (空格)",
                "下一首 →",
                "循环：" + loopModeLabel(AudioEngine.loopMode()),
                mutedNow ? "已静音 (N)" : "静音 (N)"
        };
        Color[] colors = {MUTED, ACCENT, MUTED, new Color(0x7FD4FF), mutedNow ? RED : MUTED};
        if (n == 0) {
            // 空歌单：与曲目相关的三个按钮置灰（循环 / 静音与曲目无关，仍可用）
            Color disabled = new Color(0x4E6072);
            colors[0] = disabled;
            colors[1] = disabled;
            colors[2] = disabled;
        }
        for (int i = 0; i < bs.length; i++) {
            drawButton(g2, bs[i], labels[i], colors[i]);
        }

        // 两条音量条（点击条身直接定位，或点 - / + 每次 5%）
        drawVolumeRow(g2, false, "音乐音量", AudioEngine.musicVolume(), new Color(0x7FD4FF));
        drawVolumeRow(g2, true, "音效音量", AudioEngine.sfxVolume(), ACCENT);

        g2.setFont(F_SMALL);
        g2.setColor(MUTED);
        drawCentered(g2, "↑/↓ 选曲   Enter 播放所选   空格 暂停/继续   ←/→ 上/下一首   L 循环   N 静音", 400, 560);
        drawCentered(g2, "Z / X 音乐音量   C / V 音效音量   Esc 返回主菜单（也可用鼠标点击）", 400, 576);
        if (!notice.isBlank()) {
            g2.setColor(new Color(0xFFC857));
            drawCentered(g2, notice, 400, 594);
        }
    }

    private void paintSummary(Graphics2D g2) {
        g2.setColor(BG);
        g2.fillRect(0, 0, 800, 600);
        LevelProgress p = campaign.progress();
        g2.setFont(F_BIG);
        g2.setColor(ACCENT);
        drawCentered(g2, "总评", 400, 78);
        g2.setFont(F_H2);
        g2.setColor(WHITE);
        drawCentered(g2, "累计金币 " + p.totalCoins() + " 枚   累计用时 "
                + GameRenderer.oneDecimal(p.totalTimeSeconds()) + " 秒   总星数 ★ "
                + p.totalStars() + " / " + LevelCatalog.MAX_STARS, 400, 124);

        // 表头
        int x0 = 110;
        g2.setFont(F_BODY);
        g2.setColor(MUTED);
        g2.drawString("关卡", x0, 172);
        g2.drawString("星级", x0 + 230, 172);
        g2.drawString("最多金币", x0 + 350, 172);
        g2.drawString("最快用时", x0 + 490, 172);
        g2.setColor(BORDER);
        g2.drawLine(x0 - 20, 184, 710, 184);

        int y = 222;
        for (int n = 1; n <= LevelCatalog.STAGE_COUNT; n++) {
            StageSpec spec = LevelCatalog.stage(n);
            g2.setFont(F_BODY);
            g2.setColor(WHITE);
            g2.drawString("第 " + n + " 关 · " + spec.name(), x0, y);
            drawStars(g2, x0 + 242, y, p.starsOf(n), 3, 16);
            g2.setColor(WHITE);
            g2.drawString(p.bestCoinsOf(n) + " 枚", x0 + 350, y);
            double t = p.bestTimeOf(n);
            g2.drawString(t > 0 ? GameRenderer.oneDecimal(t) + " 秒" : "—", x0 + 490, y);
            y += 44;
        }
        g2.setFont(F_SMALL);
        g2.setColor(MUTED);
        drawCentered(g2, "累计金币为五关各自历史最多金币之和；累计用时为五关各自最快用时之和；三项各自取最优。",
                400, 458);
        Rectangle[] bs = summaryButtons();
        drawButton(g2, bs[0], "返回选关 (Enter)", ACCENT);
        drawButton(g2, bs[1], "返回主菜单 (Esc)", MUTED);
    }

    // ===================== 绘制辅助 =====================

    private static void drawCentered(Graphics2D g2, String text, int cx, int baseline) {
        FontMetrics fm = g2.getFontMetrics();
        g2.drawString(text, cx - fm.stringWidth(text) / 2, baseline);
    }

    private static void drawRight(Graphics2D g2, String text, int rightX, int baseline) {
        FontMetrics fm = g2.getFontMetrics();
        g2.drawString(text, rightX - fm.stringWidth(text), baseline);
    }

    /** 主菜单的金币余额胶囊：金币图标 + “金币” + 数字。 */
    private static void drawCoinPill(Graphics2D g2, int x, int y, int w, int h, int balance) {
        g2.setColor(new Color(0x10233A));
        g2.fillRoundRect(x, y, w, h, h, h);
        g2.setStroke(new BasicStroke(1.5f));
        g2.setColor(new Color(0xE8B33C));
        g2.drawRoundRect(x, y, w, h, h, h);
        g2.setStroke(new BasicStroke(1f));
        int cy = y + h / 2;
        g2.setColor(new Color(0xFFD24A));
        g2.fillOval(x + 12, cy - 7, 14, 14);
        g2.setColor(new Color(0xF2A93B));
        g2.drawOval(x + 12, cy - 7, 14, 14);
        g2.setColor(new Color(0xFFF3C4));
        g2.fillOval(x + 16, cy - 4, 4, 4);
        g2.setFont(F_BUTTON);
        g2.setColor(WHITE);
        g2.drawString("金币", x + 34, cy + 5);
        g2.setFont(F_CARD);
        g2.setColor(ACCENT);
        String num = String.valueOf(balance);
        FontMetrics fm = g2.getFontMetrics();
        g2.drawString(num, x + w - 14 - fm.stringWidth(num), cy + 6);
    }

    /** 音量条一行：标签 + 百分比 + 条身 + 两端 -/+ 小按钮。 */
    private static void drawVolumeRow(Graphics2D g2, boolean sfx, String label, int value, Color fill) {
        Rectangle bar = musicBarRect(sfx);
        g2.setFont(F_BODY);
        g2.setColor(WHITE);
        g2.drawString(label + "  " + value + "%", 100, bar.y + 13);
        g2.setColor(new Color(0x0D2036));
        g2.fillRoundRect(bar.x, bar.y, bar.width, bar.height, 8, 8);
        int w = Math.round(bar.width * Math.max(0, Math.min(100, value)) / 100f);
        if (w > 0) {
            g2.setColor(fill);
            g2.fillRoundRect(bar.x, bar.y, w, bar.height, 8, 8);
        }
        g2.setColor(BORDER);
        g2.drawRoundRect(bar.x, bar.y, bar.width, bar.height, 8, 8);
        drawSmallButton(g2, musicVolMinusRect(sfx), "-");
        drawSmallButton(g2, musicVolPlusRect(sfx), "+");
    }

    private static void drawSmallButton(Graphics2D g2, Rectangle r, String label) {
        g2.setColor(new Color(0x1B3552));
        g2.fillRoundRect(r.x, r.y, r.width, r.height, 8, 8);
        g2.setColor(BORDER);
        g2.drawRoundRect(r.x, r.y, r.width, r.height, 8, 8);
        g2.setFont(F_BUTTON);
        g2.setColor(WHITE);
        drawCentered(g2, label, r.x + r.width / 2, r.y + r.height / 2 + 5);
    }

    private static void drawButton(Graphics2D g2, Rectangle r, String label, Color color) {
        g2.setColor(new Color(0x1B3552));
        g2.fillRoundRect(r.x, r.y, r.width, r.height, 12, 12);
        g2.setStroke(new BasicStroke(2f));
        g2.setColor(color);
        g2.drawRoundRect(r.x, r.y, r.width, r.height, 12, 12);
        g2.setStroke(new BasicStroke(1f));
        g2.setFont(F_BUTTON);
        g2.setColor(color);
        drawCentered(g2, label, r.x + r.width / 2, r.y + r.height / 2 + 5);
    }

    private static void drawStars(Graphics2D g2, int cx, int baseline, int filled, int total, int size) {
        Font old = g2.getFont();
        g2.setFont(new Font("Microsoft YaHei", Font.BOLD, size));
        FontMetrics fm = g2.getFontMetrics();
        String stars = "★".repeat(Math.max(0, filled)) + "☆".repeat(Math.max(0, total - filled));
        int w = fm.stringWidth(stars);
        // 已得星为金黄色，未得星为灰色：分段绘制
        String filledPart = "★".repeat(Math.max(0, filled));
        String emptyPart = "☆".repeat(Math.max(0, total - filled));
        int x = cx - w / 2;
        g2.setColor(new Color(0xFFD24A));
        g2.drawString(filledPart, x, baseline);
        g2.setColor(new Color(0x4A6278));
        g2.drawString(emptyPart, x + fm.stringWidth(filledPart), baseline);
        g2.setFont(old);
    }

    /** 居中绘制多段不同颜色的文字（同一基线、段间留固定空隙；字体取 g2 当前字体）。 */
    private static void drawCenteredParts(Graphics2D g2, int cx, int baseline, String[] parts, Color[] colors) {
        FontMetrics fm = g2.getFontMetrics();
        int gap = 16;
        int total = 0;
        for (int i = 0; i < parts.length; i++) {
            total += fm.stringWidth(parts[i]);
            if (i > 0) {
                total += gap;
            }
        }
        int x = cx - total / 2;
        for (int i = 0; i < parts.length; i++) {
            g2.setColor(colors[i]);
            g2.drawString(parts[i], x, baseline);
            x += fm.stringWidth(parts[i]) + gap;
        }
    }

    /** 不能出现在行首的标点：折行时宁可略超宽度，也不让标点孤零零落到下一行。 */
    private static final String NO_LINE_START = "，。；：、！？）》」』”’%";

    /** 按像素宽度折行（中文逐字判断，英文按字符；支持显式换行，且不让标点打头）。 */
    private static String[] wrap(Graphics2D g2, String text, int maxWidth) {
        FontMetrics fm = g2.getFontMetrics();
        java.util.List<String> lines = new java.util.ArrayList<>();
        StringBuilder cur = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (ch == '\n') {
                lines.add(cur.toString());
                cur.setLength(0);
                continue;
            }
            if (cur.length() > 0 && fm.stringWidth(cur.toString() + ch) > maxWidth
                    && NO_LINE_START.indexOf(ch) < 0) {
                lines.add(cur.toString());
                cur.setLength(0);
            }
            cur.append(ch);
        }
        if (cur.length() > 0) {
            lines.add(cur.toString());
        }
        return lines.toArray(new String[0]);
    }
}
