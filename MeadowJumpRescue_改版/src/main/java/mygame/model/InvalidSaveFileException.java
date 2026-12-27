package mygame.model;

import java.io.IOException;

/**
 * 存档格式非法时抛出的受检异常（坏档、缺行、分数不是数字等）。
 *
 * <p>由 {@link HighScoreStore#parse(String)} 抛出，调用方可以选择传播异常，
 * 也可以走 {@link HighScoreStore#loadOrFresh()} 的“坏档从 0 开始”策略。</p>
 */
public class InvalidSaveFileException extends Exception {

    public InvalidSaveFileException(String message) {
        super(message);
    }

    public InvalidSaveFileException(String message, Throwable cause) {
        super(message, cause);
    }
}
