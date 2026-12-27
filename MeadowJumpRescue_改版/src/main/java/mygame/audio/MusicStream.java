package mygame.audio;

/**
 * 背景音乐解码流：统一输出 44.1kHz 立体声浮点帧（-1..1）。
 */
interface MusicStream extends AutoCloseable {

    /**
     * 尽力读满 {@code outStereo.length / 2} 帧交错的左右声道浮点样本。
     *
     * @return 实际读到的帧数；0 表示曲目结束（或解码失败）
     */
    int read(float[] outStereo);

    @Override
    void close();
}
