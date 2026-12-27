package mygame.controller;

/**
 * 单帧输入快照：第 1 步由控制器从 {@link InputState} 读出并清掉跳跃边沿，
 * 帧中不再变化。
 */
public record FrameInput(boolean left, boolean right, boolean jump, boolean down,
                         boolean sprint, boolean endRequested) {
}
