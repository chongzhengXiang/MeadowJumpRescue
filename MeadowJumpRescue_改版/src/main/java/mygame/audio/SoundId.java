package mygame.audio;

/**
 * 游戏内全部音效编号。每个编号对应类路径资源 {@code /audio/sfx/} 下的一个 44.1kHz 单声道 16-bit WAV：
 * 17 个程序合成音效（含 A 阶段 4 个战斗音效）+ 由用户提供的「捡金币」MP3 裁剪而成的 {@code sfx_coin.wav}。
 */
public enum SoundId {
    /** 起跳。 */
    JUMP("sfx_jump.wav"),
    /** 落地。 */
    LAND("sfx_land.wav"),
    /** 吃金币（用户提供的素材，已裁剪静音并降混单声道）。 */
    COIN("sfx_coin.wav"),
    /** 踩中敌人。 */
    STOMP("sfx_stomp.wav"),
    /** 受伤扣心。 */
    HURT("sfx_hurt.wav"),
    /** 达到关卡目标。 */
    GOAL("sfx_goal.wav"),
    /** 过关 / 计时或无尽结算。 */
    CLEAR("sfx_clear.wav"),
    /** 关卡失败 / 生存结束。 */
    FAIL("sfx_fail.wav"),
    /** 结算页星星逐颗点亮。 */
    STAR("sfx_star.wav"),
    /** 倒计时最后 10 秒每秒一次。 */
    WARNING("sfx_warning.wav"),
    /** 界面光标移动。 */
    UI_MOVE("sfx_ui_move.wav"),
    /** 界面确认 / 开始。 */
    UI_CONFIRM("sfx_ui_confirm.wav"),
    /** 界面返回 / 取消。 */
    UI_BACK("sfx_ui_back.wav"),
    /** 装备皮肤 / 购买成功。 */
    EQUIP("sfx_equip.wav"),
    /** 探索闯关·短刃挥砍。 */
    SWING("sfx_swing.wav"),
    /** 探索闯关·长枪突刺。 */
    THRUST("sfx_thrust.wav"),
    /** 探索闯关·短弓放箭。 */
    BOW("sfx_bow.wav"),
    /** 探索闯关·武器命中。 */
    HIT("sfx_hit.wav"),
    /** 探索闯关·藤蔓墙被击破。 */
    WALL_BREAK("sfx_wall_break.wav"),
    /** 探索闯关·棘门开启。 */
    GATE_OPEN("sfx_gate_open.wav"),
    /** 探索闯关·棘门关闭。 */
    GATE_CLOSE("sfx_gate_close.wav");

    private final String file;

    SoundId(String file) {
        this.file = file;
    }

    /** 类路径资源路径。 */
    public String resourcePath() {
        return "/audio/sfx/" + file;
    }

    /** 资源文件名，便于测试核对。 */
    public String fileName() {
        return file;
    }
}
