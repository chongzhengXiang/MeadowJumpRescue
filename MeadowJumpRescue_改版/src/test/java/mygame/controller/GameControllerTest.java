package mygame.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import mygame.model.Ball;
import mygame.model.Bat;
import mygame.model.Coin;
import mygame.model.EnemyKind;
import mygame.model.GameConfig;
import mygame.model.GameMode;
import mygame.model.GameState;
import mygame.model.GameState.Outcome;
import mygame.model.Hedgehog;
import mygame.model.LevelCatalog;
import mygame.model.Player;
import mygame.model.Slime;
import mygame.model.Sprite;
import mygame.model.Turtle;

import org.junit.jupiter.api.Test;

/**
 * 控制器无界面跑帧测试（改版需求说明书 八（二））：
 * 直接调用 {@link GameController#stepFrame()} 手动推进，不启动生成器线程，结果可重复。
 */
class GameControllerTest {

    // ===================== 构造与工具 =====================

    private static GameController controller(GameMode mode) {
        GameController c = new GameController(mode, null, new Random(1));
        removeBalls(c);
        return c;
    }

    private static GameController level(int stageNumber) {
        GameController c = new GameController(GameMode.LEVELS, LevelCatalog.stage(stageNumber), new Random(1));
        removeBalls(c);
        return c;
    }

    private static void removeBalls(GameController c) {
        c.state().sprites().removeIf(s -> s instanceof Ball);
    }

    private static void removeEnemies(GameController c) {
        c.state().sprites().removeIf(s -> s instanceof mygame.model.Enemy);
    }

    private static void frames(GameController c, int n) {
        for (int i = 0; i < n; i++) {
            c.stepFrame();
        }
    }

    /** 在玩家当前位置放一枚金币并推进一帧（收集 1 枚）。 */
    private static void collectOneCoin(GameController c) {
        Player p = c.player();
        c.addCoinNow(new Coin(p.x, p.y));
        c.stepFrame();
    }

    /** 把乌龟摆到玩家身上并推进一帧（触发一次碰敌）。 */
    private static void hitWithTurtle(GameController c) {
        Player p = c.player();
        Turtle t = new Turtle(p.x, p.y + 12, 1);
        c.addEnemyNow(t);
        c.stepFrame();
        t.alive = false;
        c.state().removeDead();
    }

    // ===================== 1. 四种模式的结束条件 =====================

    @Test
    void timedEndsAfterExactly1800Frames() {
        GameController c = controller(GameMode.TIMED);
        frames(c, 1799);
        assertEquals(Outcome.NONE, c.state().getOutcome());
        assertTrue(c.snapshot().remainingMs() > 0);
        c.stepFrame();
        assertEquals(Outcome.CLEARED, c.state().getOutcome());
        assertEquals(Outcome.CLEARED, c.snapshot().outcome());
        assertEquals(0.0, c.snapshot().remainingMs(), 0.01);
    }

    @Test
    void survivalLosesHeartRespawnsWithInvincibilityThenSettlesAtZero() {
        GameController c = controller(GameMode.SURVIVAL);
        Player p = c.player();
        assertEquals(3, c.state().getLives());

        // 把玩家挪开出生点，检查碰敌后回到出生点
        p.x = 150;
        p.y = c.spawnY();
        p.onGround = true;
        Turtle t = new Turtle(150, GameConfig.GROUND_TOP - 24, 1);
        c.addEnemyNow(t);
        c.stepFrame();
        assertEquals(2, c.state().getLives(), "侧碰扣 1 颗心");
        assertEquals(c.spawnX(), p.x, "回出生点复活");
        assertEquals(c.spawnY(), p.y);
        assertEquals(0, p.stunFrames, "生存模式不进入硬直");
        assertEquals(GameConfig.INVINCIBLE_FRAMES - 1, p.invincibleFrames,
                "1.5s 无敌从受击当帧算起（受击帧为第 1 帧）");
        assertEquals(Outcome.NONE, c.state().getOutcome());

        // 无敌期间敌人持续重叠也不会再扣心
        for (int i = 0; i < 30; i++) {
            t.x = p.x;
            t.y = p.y + 12;
            c.stepFrame();
        }
        assertEquals(2, c.state().getLives());
        assertTrue(p.isInvincible());

        // 重复碰敌直到爱心归零
        int guard = 0;
        while (c.state().getLives() > 0 && guard++ < 600) {
            t.x = p.x;
            t.y = p.y + 12;
            c.stepFrame();
        }
        assertEquals(0, c.state().getLives());
        assertEquals(Outcome.CLEARED, c.state().getOutcome(), "生存模式爱心归零即结算");
    }

    @Test
    void endlessNeverEndsByItselfAndSettlesOnRequest() {
        GameController c = controller(GameMode.ENDLESS);
        frames(c, 5000);
        assertEquals(Outcome.NONE, c.state().getOutcome(), "无限模式不自动结束");
        assertEquals(0.0, c.state().getElapsedMs(), 1e-9, "无限模式不计回合时间");
        assertTrue(c.state().getLogicalMs() > 0);

        c.input().requestEnd();
        c.stepFrame();
        assertEquals(Outcome.CLEARED, c.state().getOutcome());
    }

    @Test
    void endlessStaysAliveEvenWhileOverlappingEnemiesForever() {
        GameController c = controller(GameMode.ENDLESS);
        c.state().add(new Coin(0, 0)); // 放一枚无关金币避免空场景
        Turtle t = new Turtle(c.player().x, c.spawnY() + 12, 1);
        c.addEnemyNow(t);
        frames(c, 200);
        assertEquals(Outcome.NONE, c.state().getOutcome(), "无限模式被撞只击退，不结束");
        assertEquals(0, c.state().getLives(), "无限模式没有爱心");
    }

    // ===================== 2. 金币与踩踏 =====================

    @Test
    void coinPickupCountsAndScoresOnce() {
        GameController c = controller(GameMode.TIMED);
        collectOneCoin(c);
        assertEquals(1, c.state().getCoins());
        assertEquals(10, c.state().getScore());
        assertEquals(1, c.snapshot().coinsCollected());
        frames(c, 3);
        assertEquals(1, c.state().getCoins(), "同一枚金币不会重复计数");
    }

    @Test
    void coinIsCollectedBeforeEnemyContactInSameFrame() {
        GameController c = controller(GameMode.TIMED);
        Player p = c.player();
        c.addCoinNow(new Coin(p.x, p.y));
        c.addEnemyNow(new Turtle(p.x, p.y + 12, 1));
        c.stepFrame();
        assertEquals(1, c.state().getCoins(), "金币先于敌人结算");
        assertTrue(p.isInvincible(), "同帧仍会被敌人撞到");
        assertEquals(GameConfig.KNOCKBACK_STUN_FRAMES - 1, p.stunFrames);
    }

    @Test
    void stompKillsEnemyScoresBouncesAndCounts() {
        GameController c = controller(GameMode.TIMED);
        Player p = c.player();
        p.x = 384;
        p.y = 460;
        p.onGround = false;
        p.vy = 10;
        Bat bat = new Bat(384, 510, 1);
        c.addEnemyNow(bat);
        c.stepFrame();
        assertFalse(bat.alive, "蝙蝠被踩死");
        assertEquals(10, c.state().getScore());
        assertEquals(1, c.state().getStomps());
        assertEquals(GameConfig.STOMP_BOUNCE, p.vy, "踩踏弹起 vy = -10");
        assertFalse(p.onGround);
        assertEquals(0, p.invincibleFrames, "踩踏不受伤、不触发无敌");
    }

    @Test
    void sameFrameOnlyOneStompOthersTreatedAsContact() {
        GameController c = controller(GameMode.TIMED);
        Player p = c.player();
        p.x = 384;
        p.y = 460;
        p.onGround = false;
        p.vy = 10;
        Turtle t1 = new Turtle(384, GameConfig.GROUND_TOP - 24, 1);
        Turtle t2 = new Turtle(390, GameConfig.GROUND_TOP - 24, 1);
        c.addEnemyNow(t1);
        c.addEnemyNow(t2);
        c.stepFrame();
        assertEquals(1, c.state().getStomps(), "一帧最多踩死一只");
        assertEquals(10, c.state().getScore());
        assertTrue(t1.isShell() ^ t2.isShell(), "只有第一只被踩");
        assertTrue(p.isInvincible(), "其余仍相交的敌人按接触处理");
        assertEquals(GameConfig.KNOCKBACK_IFRAME_FRAMES - 1, p.invincibleFrames);
    }

    @Test
    void hedgehogIsNeverStompedEvenFromAbove() {
        GameController c = controller(GameMode.TIMED);
        Player p = c.player();
        p.x = 384;
        p.y = 460;
        p.onGround = false;
        p.vy = 10;
        Hedgehog h = new Hedgehog(384, GameConfig.GROUND_TOP - 24, 1);
        c.addEnemyNow(h);
        c.stepFrame();
        assertEquals(0, c.state().getStomps());
        assertEquals(0, c.state().getScore());
        assertTrue(h.alive, "刺猬不可踩");
        assertTrue(p.isInvincible(), "从上方踩刺猬也算接触");
        // 水平中心重合时取玩家当前朝向的反方向：朝右（默认）→ 向左击退 18px
        assertEquals(384 - GameConfig.KNOCKBACK_PIXELS, p.x);
    }

    @Test
    void turtleShellDoesNotDoubleScoreAndDisappearsAfterQuarterSecond() {
        GameController c = controller(GameMode.TIMED);
        Player p = c.player();
        p.x = 384;
        p.y = 460;
        p.onGround = false;
        p.vy = 10;
        Turtle t = new Turtle(384, GameConfig.GROUND_TOP - 24, 1);
        c.addEnemyNow(t);
        c.stepFrame();
        assertTrue(t.isShell());
        assertTrue(t.alive);
        assertEquals(1, c.state().getStomps());
        assertEquals(10, c.state().getScore());

        // 缩壳期间玩家反复踩到 / 穿过都不再计分
        for (int i = 0; i < 20; i++) {
            p.x = t.x;
            p.y = t.y - 40;
            p.vx = 0;
            p.vy = 10;
            p.onGround = false;
            p.invincibleFrames = 0;
            p.stunFrames = 0;
            c.stepFrame();
            assertEquals(1, c.state().getStomps(), "缩壳期间不重复计分");
            assertEquals(10, c.state().getScore());
        }
        assertFalse(t.alive, "缩壳约 0.25s 后碎裂消失");
    }

    @Test
    void invincibleSkipsStompAndDamageAndBallPush() {
        GameController c = controller(GameMode.TIMED);
        Player p = c.player();
        p.x = 384;
        p.y = 460;
        p.onGround = false;
        p.vy = 10;
        p.invincibleFrames = 10;
        Bat bat = new Bat(384, 510, 1);
        c.addEnemyNow(bat);
        Ball ball = new Ball(p.x, p.y + 100, 0, 0, 0x6B7280, 800, 600);
        // 球摆在玩家身上，无敌期间也不应推开玩家
        ball.x = p.x - 20;
        ball.y = p.y + 12;
        c.state().add(ball);
        int playerXBefore = p.x;
        c.stepFrame();
        assertTrue(bat.alive, "无敌期间不触发踩踏");
        assertEquals(0, c.state().getStomps());
        assertEquals(0, c.state().getScore());
        assertEquals(playerXBefore, p.x, "无敌期间不被石球推开也不受伤");
        assertFalse(p.isStunned());
    }

    // ===================== 3. 硬直、无敌与击退 =====================

    @Test
    void timedKnockbackStunsIgnoresInputAndProtectsFor36Frames() {
        GameController c = controller(GameMode.TIMED);
        Player p = c.player();
        Turtle t = new Turtle(p.x, GameConfig.GROUND_TOP - 24, 1);
        c.addEnemyNow(t);

        // 第 1 帧：被撞 → 击退 18px（中心重合取朝向反方向：朝右→向左）、硬直、无敌
        c.stepFrame();
        assertEquals(p.x, 384 - 18);
        assertEquals(GameConfig.KNOCKBACK_STUN_FRAMES - 1, p.stunFrames, "硬直 12 帧含受击帧");
        assertEquals(GameConfig.KNOCKBACK_IFRAME_FRAMES - 1, p.invincibleFrames, "无敌 36 帧含受击帧");
        assertEquals(366, p.x);

        // 硬直期间输入无效：按住右键也不移动
        c.input().setRight(true);
        int x0 = p.x;
        t.x = p.x;
        t.y = p.y + 12;
        c.stepFrame();
        assertEquals(x0, p.x, "硬直期间忽略移动输入");
        c.input().setRight(false);
        // 此时处于无敌，依然不会再次被击退
        assertEquals(GameConfig.KNOCKBACK_STUN_FRAMES - 2, p.stunFrames);
        assertEquals(GameConfig.KNOCKBACK_IFRAME_FRAMES - 2, p.invincibleFrames);

        // 剩余无敌帧内（直到第 36 帧）敌人持续重叠也不再受击
        for (int i = 0; i < 34; i++) {
            t.x = p.x;
            t.y = p.y + 12;
            c.stepFrame();
            assertEquals(366, p.x, "无敌期间不会被连续击退");
        }
        assertEquals(0, p.invincibleFrames);
        assertEquals(0, p.stunFrames);

        // 第 37 帧（受击帧之后第 36 帧）保护结束，可以再次被撞
        t.x = p.x;
        t.y = p.y + 12;
        c.stepFrame();
        assertNotEquals(366, p.x, "36 帧保护结束后恢复可受击");
        assertEquals(GameConfig.KNOCKBACK_IFRAME_FRAMES - 1, p.invincibleFrames);
    }

    @Test
    void levelContactDrainsLifeInPlaceWithKnockbackAndNinetyFrameInvincibility() {
        GameController c = level(1);
        Player p = c.player();
        p.x = 200;
        p.y = c.spawnY();
        p.onGround = true;
        Turtle t = new Turtle(200, GameConfig.GROUND_TOP - 24, 1);
        c.addEnemyNow(t);
        c.stepFrame();
        assertEquals(2, c.state().getLives(), "关卡碰敌原地扣 1 心");
        assertEquals(200 - 18, p.x, "原地击退 18px，不传回出生点");
        assertEquals(c.spawnY(), p.y);
        assertEquals(GameConfig.KNOCKBACK_STUN_FRAMES - 1, p.stunFrames);
        assertEquals(GameConfig.INVINCIBLE_FRAMES - 1, p.invincibleFrames,
                "关卡受伤无敌 90 帧（含受击帧为第 1 帧）");

        // 硬直期间按跳跃无效
        c.input().setJump(true);
        c.stepFrame();
        assertEquals(0, p.vy, "硬直期间忽略跳跃输入");
    }

    @Test
    void ballOnlyPushesPlayerWithoutDamageOrStun() {
        GameController c = controller(GameMode.SURVIVAL);
        Player p = c.player();
        Ball ball = new Ball(p.x - 20, p.y + 12, 3, 2, 0x6B7280, 800, 600);
        c.state().add(ball);
        int livesBefore = c.state().getLives();
        int xBefore = p.x;
        c.stepFrame();
        assertEquals(livesBefore, c.state().getLives(), "石球不扣心");
        assertEquals(xBefore + GameConfig.KNOCKBACK_PIXELS, p.x, "石球只推开玩家");
        assertEquals(0, p.stunFrames, "石球不造成硬直");
        assertEquals(0, p.invincibleFrames, "石球不触发无敌");
        assertEquals(-3, ball.vx, "石球被双向弹开（水平翻转）");
    }

    // ===================== 4. 关卡模式 =====================

    @Test
    void levelPlacesFixedCoinsAtStartup() {
        GameController c = level(1);
        assertEquals(10, c.snapshot().coins().size(), "第 1 关开局即有 10 枚固定金币");
        assertEquals(10, c.state().liveCoinCount());
    }

    @Test
    void levelTargetReachedWaitsForEnterToSettle() {
        GameController c = level(1);
        for (int i = 0; i < 5; i++) {
            collectOneCoin(c);
        }
        assertFalse(c.state().hasTargetReached());
        // 未达标时按结算请求无效
        c.input().requestEnd();
        c.stepFrame();
        assertEquals(Outcome.NONE, c.state().getOutcome(), "未达标时 Enter 不结算");

        // 第 6 枚金币：达标待结算
        collectOneCoin(c);
        assertTrue(c.state().hasTargetReached());
        assertEquals(Outcome.NONE, c.state().getOutcome(), "达标后不强制结束，进入待结算");
        assertTrue(c.snapshot().targetReached());

        // 可以继续冒险，不自动过关
        frames(c, 200);
        assertEquals(Outcome.NONE, c.state().getOutcome());
        assertEquals(6, c.state().getCoins());

        // Enter 主动结算
        c.input().requestEnd();
        c.stepFrame();
        assertEquals(Outcome.CLEARED, c.state().getOutcome());
        assertEquals(Outcome.CLEARED, c.snapshot().outcome());
    }

    @Test
    void levelEscSettleRequestWorksSameAsEnterAfterTarget() {
        GameController c = level(1);
        for (int i = 0; i < 6; i++) {
            collectOneCoin(c);
        }
        c.input().requestEnd(); // Esc（已达标时界面层转成结算请求）
        c.stepFrame();
        assertEquals(Outcome.CLEARED, c.state().getOutcome());
    }

    @Test
    void levelTimeUpAutoClearsWhenTargetAlreadyReached() {
        GameController c = level(1);
        for (int i = 0; i < 6; i++) {
            collectOneCoin(c);
        }
        assertTrue(c.state().hasTargetReached());
        // 45s = 2700 帧；已过 6 帧
        frames(c, 2700 - 6 - 1);
        assertEquals(Outcome.NONE, c.state().getOutcome());
        c.stepFrame();
        assertEquals(Outcome.CLEARED, c.state().getOutcome(), "时限耗尽且已达标自动过关");
    }

    @Test
    void levelTimeUpFailsWhenTargetNotReached() {
        GameController c = level(1);
        frames(c, 2699);
        assertEquals(Outcome.NONE, c.state().getOutcome());
        c.stepFrame();
        assertEquals(Outcome.FAILED, c.state().getOutcome(), "时限耗尽未达标判失败");
        assertEquals(0, c.state().getCoins());
    }

    @Test
    void levelLivesZeroAfterReachedFails() {
        GameController c = level(1);
        for (int i = 0; i < 6; i++) {
            collectOneCoin(c);
        }
        assertTrue(c.state().hasTargetReached());
        // 达标后继续冒险：爱心被扣至 0 → 本关失败
        int guard = 0;
        while (c.state().getLives() > 0 && guard++ < 500) {
            Player p = c.player();
            Turtle t = new Turtle(p.x, p.y + 12, 1);
            c.addEnemyNow(t);
            c.stepFrame();
            t.alive = false;
            c.state().removeDead();
        }
        assertEquals(0, c.state().getLives());
        assertEquals(Outcome.FAILED, c.state().getOutcome(), "达标后爱心归零仍判失败");
    }

    @Test
    void levelSameFrameTargetAndLivesZeroClears() {
        GameController c = level(1);
        // 先碰敌两次，只留最后 1 颗心
        for (int livesWanted = 2; livesWanted >= 1; livesWanted--) {
            int guard = 0;
            while (c.state().getLives() > livesWanted && guard++ < 300) {
                Player p = c.player();
                p.invincibleFrames = 0;
                p.stunFrames = 0;
                Turtle t = new Turtle(p.x, p.y + 12, 1);
                c.addEnemyNow(t);
                c.stepFrame();
                t.alive = false;
                c.state().removeDead();
            }
            assertEquals(livesWanted, c.state().getLives());
        }
        // 再收集 5 枚（还没达标）
        for (int i = 0; i < 5; i++) {
            collectOneCoin(c);
        }
        assertFalse(c.state().hasTargetReached());
        assertEquals(1, c.state().getLives());

        // 同一帧：第 6 枚金币（达标）与碰敌（最后 1 颗心归零）
        Player p = c.player();
        p.invincibleFrames = 0;
        p.stunFrames = 0;
        c.addCoinNow(new Coin(p.x, p.y));
        c.addEnemyNow(new Turtle(p.x, p.y + 12, 1));
        c.stepFrame();
        assertEquals(0, c.state().getLives());
        assertTrue(c.state().hasTargetReached());
        assertEquals(Outcome.CLEARED, c.state().getOutcome(), "同帧达标与失心同时发生时达标优先");
    }

    @Test
    void levelCollectingAllCoinsAutoClearsImmediately() {
        GameController c = level(1);
        assertEquals(10, c.stage().coinTotal());
        for (int i = 0; i < 9; i++) {
            collectOneCoin(c);
            assertEquals(Outcome.NONE, c.state().getOutcome(), "未收满前不结束");
        }
        assertFalse(c.state().allCoinsCollected());
        // 第 10 枚：收满本关全部金币 → 同帧直接过关（不必按 Enter，也不用等倒计时）
        collectOneCoin(c);
        assertTrue(c.state().allCoinsCollected());
        assertEquals(Outcome.CLEARED, c.state().getOutcome());
        assertEquals(Outcome.CLEARED, c.snapshot().outcome());
        assertEquals(10, c.snapshot().coinsCollected());
        // 过关后结果保持
        frames(c, 10);
        assertEquals(Outcome.CLEARED, c.state().getOutcome());
        assertEquals(Outcome.CLEARED, c.snapshot().outcome());
    }

    @Test
    void levelStompStageAlsoAutoClearsWhenAllCoinsCollected() {
        GameController c = level(3);
        assertEquals(mygame.model.StageGoal.STOMP_ENEMIES, c.stage().goal());
        assertEquals(8, c.stage().coinTotal());
        for (int i = 0; i < 8; i++) {
            collectOneCoin(c);
        }
        assertFalse(c.state().hasTargetReached(), "踩敌目标尚未达成");
        assertEquals(Outcome.CLEARED, c.state().getOutcome(), "收满全部金币同样立即过关");
    }

    @Test
    void levelStompTargetReachedStillWaitsForEnter() {
        GameController c = level(3);
        for (int i = 0; i < 4; i++) {
            c.state().stomp(new Slime(10, 10, new Random(i)));
        }
        assertTrue(c.state().hasTargetReached());
        c.stepFrame();
        assertEquals(Outcome.NONE, c.state().getOutcome(), "达成踩敌目标后仍等 Enter 结算");
        c.input().requestEnd();
        c.stepFrame();
        assertEquals(Outcome.CLEARED, c.state().getOutcome());
    }

    @Test
    void levelLastLifeAndLastCoinSameFrameStillClears() {
        GameController c = level(1);
        for (int i = 0; i < 9; i++) {
            collectOneCoin(c);
        }
        while (c.state().getLives() > 1) {
            c.state().loseLife();
        }
        Player p = c.player();
        p.invincibleFrames = 0;
        p.stunFrames = 0;
        c.addCoinNow(new Coin(p.x, p.y));
        c.addEnemyNow(new Turtle(p.x, p.y + 12, 1));
        c.stepFrame();
        assertEquals(0, c.state().getLives());
        assertEquals(Outcome.CLEARED, c.state().getOutcome(), "同帧收满金币与失心，收满优先过关");
    }

    @Test
    void levelThreeStarsReachableViaCollectedCoinsAndTime() {
        // 第 1 关：6 枚过关、45s、金币星门槛 8（固定共 10 枚）
        GameController c = level(1);
        for (int i = 0; i < 8; i++) {
            collectOneCoin(c);
        }
        c.input().requestEnd();
        c.stepFrame();
        assertEquals(Outcome.CLEARED, c.state().getOutcome());
        FrameSnapshot snap = c.snapshot();
        int stars = mygame.model.LevelProgress.computeStars(
                LevelCatalog.stage(1), snap.coinsCollected(), snap.remainingMs());
        assertEquals(3, stars);
        assertTrue(snap.remainingMs() >= 18000.0, "8 帧后剩余时间远超 40%");
    }

    // ===================== 5. 预警、寿命与配额 =====================

    @Test
    void warningEnemyIsNotInteractiveAndCancelledIfOverlappingAtEntry() {
        GameController c = level(1);
        Player p = c.player();
        int remainingBefore = c.quota().remaining(EnemyKind.TURTLE);
        assertEquals(2, remainingBefore);
        Turtle t = new Turtle(p.x, GameConfig.GROUND_TOP - 24, 1); // 落点正好压在玩家身上
        c.enqueueEnemy(t);
        c.stepFrame(); // 排空队列 → 进入 36 帧预警
        assertEquals(1, c.quota().remaining(EnemyKind.TURTLE), "生成一只即消耗配额");
        assertFalse(t.spawned, "预警中未正式入场");
        assertEquals(36, t.warningFrames, "预警 36 帧（本帧新生效不递减）");
        assertEquals(1, c.state().liveEnemyCount(), "预警中的障碍计入同屏计数");
        assertEquals(3, c.state().getLives(), "预警期间不参与碰撞");
        assertEquals(384, p.x, "预警期间玩家不会被撞退");
    }

    @Test
    void warningOverlapCancelsSpawnReturnsQuotaAndLeavesNoCollision() {
        GameController c = level(1);
        Player p = c.player();
        assertEquals(3, c.state().getLives());
        Turtle t = new Turtle(p.x, GameConfig.GROUND_TOP - 24, 1);
        c.enqueueEnemy(t);
        c.stepFrame(); // 排空 → 预警
        assertEquals(36, t.warningFrames);

        // 预警期间玩家落到与落点重叠的位置：不算踩踏、不受伤
        p.y = 460;
        p.vy = 10;
        p.onGround = false;
        c.stepFrame();
        assertEquals(0, c.state().getStomps());
        assertEquals(0, c.state().getScore());
        assertEquals(3, c.state().getLives());

        // 跑完预警：结束时与玩家相交 → 取消生成、归还配额、移出同屏计数
        frames(c, 40);
        assertFalse(t.alive, "落点重叠时取消生成");
        assertEquals(2, c.quota().remaining(EnemyKind.TURTLE), "取消生成归还配额");
        assertEquals(0, c.state().liveEnemyCount(), "取消后不占同屏计数");
        assertEquals(3, c.state().getLives(), "取消的敌人从未参与碰撞");
        String snapshotEnemy = c.snapshot().enemies().toString();
        assertFalse(snapshotEnemy.contains("TURTLE"), "快照里不再出现该敌人");
    }

    @Test
    void warningEnemyThatDoesNotOverlapEntersNormally() {
        GameController c = level(1);
        Player p = c.player();
        Turtle t = new Turtle(20, GameConfig.GROUND_TOP - 24, 1);
        c.enqueueEnemy(t);
        frames(c, 38);
        assertTrue(t.spawned, "预警结束且不与玩家重叠 → 正式入场");
        assertTrue(t.alive);
        assertEquals(1, c.state().liveEnemyCount());
        assertEquals(1, c.quota().remaining(EnemyKind.TURTLE));
    }

    @Test
    void enemyLifetimeIs900Frames() {
        GameController c = controller(GameMode.TIMED);
        Bat bat = new Bat(100, 100, 1);
        c.addEnemyNow(bat);
        frames(c, 899);
        assertTrue(bat.alive, "899 帧（含出生帧共 900 帧内的前 899 帧）仍在场");
        c.stepFrame();
        assertFalse(bat.alive, "第 900 帧满 15s 寿命标记死亡");
    }

    @Test
    void overCapEnemyIsDiscardedAndQuotaReturned() {
        GameController c = level(1); // 同屏上限 2，乌龟配额 2
        c.addEnemyNow(new Turtle(20, 540 - 24, 1));
        c.addEnemyNow(new Turtle(180, 540 - 24, 1));
        assertEquals(2, c.state().liveEnemyCount());
        Turtle extra = new Turtle(400, 540 - 24, 1);
        c.enqueueEnemy(extra); // 模拟生成器生成并消耗 1 只配额
        assertEquals(1, c.quota().remaining(EnemyKind.TURTLE));
        c.stepFrame(); // 排空时已满 → 丢弃并归还配额
        assertEquals(2, c.state().liveEnemyCount(), "超限敌人不加入场上");
        assertEquals(2, c.quota().remaining(EnemyKind.TURTLE), "超限丢弃归还配额");
        assertFalse(extra.spawned);
    }

    // ===================== 6. 玩家手感（走 / 冲刺 / 跳跃 / 下潜） =====================

    @Test
    void allMovingModelsSpeedsAreReducedTenPercentAgain() {
        assertEquals(4.05, GameConfig.PLAYER_SPEED, 1e-9, "普通速度 4.5 → 4.05（再 -10%）");
        assertEquals(5.67, GameConfig.SPRINT_SPEED, 1e-9, "冲刺速度 6.3 → 5.67（再 -10%）");
        GameController c = controller(GameMode.TIMED);
        Player p = c.player();
        int startX = p.x;
        c.input().setRight(true);
        for (int i = 0; i < 20; i++) {
            c.stepFrame();
        }
        assertEquals(startX + 81, p.x, "走 4.05 px/帧，20 帧共 81px");
        c.input().setSprint(true);
        int beforeSprint = p.x;
        for (int i = 0; i < 20; i++) {
            c.stepFrame();
        }
        assertEquals(beforeSprint + 113, p.x, "Shift 冲刺 5.67 px/帧，20 帧共 113px");
        // 左右同时按 → 互斥停止
        c.input().setLeft(true);
        int beforeStop = p.x;
        c.stepFrame();
        assertEquals(beforeStop, p.x, "左右互斥");
    }

    @Test
    void jumpAndFastFallWithinSpecNumbers() {
        GameController c = controller(GameMode.TIMED);
        Player p = c.player();
        int groundY = p.y;
        c.input().setJump(true);
        c.stepFrame();
        assertEquals(GameConfig.JUMP_VELOCITY + GameConfig.GRAVITY, p.vy, "起跳帧先重力后位移");
        assertTrue(p.y < groundY);
        // 上升到顶点
        c.input().setJump(false);
        int peakTop = p.y;
        while (p.vy < 0) {
            c.stepFrame();
            peakTop = Math.min(peakTop, p.y);
        }
        int rise = groundY - peakTop;
        assertTrue(rise > 90 && rise <= 110, "跳跃峰值约 105px，实际 " + rise);

        // 空中按住下潜：vy 至少 12
        c.input().setDown(true);
        c.stepFrame();
        assertTrue(p.vy >= GameConfig.FAST_FALL_SPEED, "下潜 vy 至少 12");
    }

    @Test
    void oneWayPlatformLandingAndDropThrough() {
        GameController c = controller(GameMode.TIMED);
        Player p = c.player();
        // 布局 A 的第一块平台 (90,450,170,16)：把玩家放到平台正上方下落
        p.x = 120;
        p.y = 400;
        p.prevY = 400;
        p.vx = 0;
        p.vy = 2;
        p.onGround = false;
        frames(c, 12);
        assertEquals(450 - p.height, p.y, "从上方落到平台顶并站住");
        assertTrue(p.onGround);

        // 从平台下方往上跳：穿过平台不吸附
        p.y = 470;
        p.prevY = 470;
        p.vy = -10;
        p.onGround = false;
        c.stepFrame();
        assertTrue(p.y < 470 && p.y > 440, "起跳穿过平台向上");
    }

    @Test
    void holdingDownOrSDropsThroughPlatformToLowerLayer() {
        GameController c = controller(GameMode.TIMED);
        Player p = c.player();
        // 站上布局 A 的第一块平台 (90,450,170,16)
        p.x = 120;
        p.y = 450 - p.height;
        p.prevY = p.y;
        p.vx = 0;
        p.vy = 0;
        p.onGround = true;
        frames(c, 3);
        assertEquals(450 - p.height, p.y, "不按下键时稳站平台顶");

        // 按住 ↓（或 S，二者都写入 down）：开始向下穿落，离开平台并继续下落
        c.input().setDown(true);
        c.stepFrame();
        assertTrue(p.y > 450 - p.height, "按住向下后脚底越过平台顶");
        assertEquals(0, p.stunFrames);
        // 一直按住：穿过草方块平台落到地面，不会反复吸附回原平台
        int guard = 0;
        while (!(p.onGround && p.y + p.height == GameConfig.GROUND_TOP) && guard++ < 90) {
            c.stepFrame();
        }
        assertEquals(GameConfig.GROUND_TOP - p.height, p.y, "穿透平台后落到下一层地面");
        assertTrue(p.onGround);
        // 地面不是单向平台：继续按住也不会穿出地面
        frames(c, 30);
        assertEquals(GameConfig.GROUND_TOP - p.height, p.y, "地面不可穿透");
    }

    @Test
    void batsAreCappedOnScreen() {
        GameController c = controller(GameMode.TIMED);
        Bat b1 = new Bat(100, 460, 1);
        Bat b2 = new Bat(300, 470, -1);
        c.addEnemyNow(b1);
        c.addEnemyNow(b2);
        assertEquals(GameConfig.MAX_BATS_ON_SCREEN, c.state().liveBatCount());
        Bat extra = new Bat(500, 460, 1);
        c.enqueueEnemy(extra);
        c.stepFrame();
        assertEquals(2, c.state().liveBatCount(), "场上蝙蝠不超过上限");
        assertFalse(extra.spawned, "超限蝙蝠被丢弃，不加入场上");
        assertFalse(c.state().sprites().contains(extra));
    }

    // ===================== 7. 线程生命周期（A10） =====================

    @Test
    void repeatedStartStopLeavesNoGeneratorThreadsBehind() throws Exception {
        for (int i = 0; i < 20; i++) {
            GameMode mode = i % 2 == 0 ? GameMode.TIMED : GameMode.LEVELS;
            GameController c = mode == GameMode.LEVELS
                    ? new GameController(mode, LevelCatalog.stage(1), new Random(i))
                    : new GameController(mode, null, new Random(i));
            c.start();
            Thread.sleep(15);
            c.stop();
            assertFalse(c.isRunning());
            // 每局都是全新的状态与队列，不会串入旧局
            assertEquals(0, c.state().getCoins());
        }
        Thread.sleep(120);
        long alive = Thread.getAllStackTraces().keySet().stream()
                .filter(Thread::isAlive)
                .filter(t -> {
                    String n = t.getName();
                    return n.equals("game-loop") || n.equals("enemy-spawner") || n.equals("coin-spawner");
                })
                .count();
        assertEquals(0, alive, "反复重开 20 次后不应残留游戏线程");
    }

    @Test
    void newControllerDoesNotReuseStateFromPreviousRound() {
        GameController first = controller(GameMode.TIMED);
        collectOneCoin(first);
        assertEquals(1, first.state().getCoins());
        GameController second = controller(GameMode.TIMED);
        assertEquals(0, second.state().getCoins());
        assertEquals(0, second.state().getScore());
        assertEquals(0, second.snapshot().coinsCollected());
        assertTrue(second.state().sprites() != first.state().sprites());
    }
}
