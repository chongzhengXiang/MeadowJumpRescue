package mygame.model;

/**
 * 金币钱包（纯模型）：只负责余额的入账与扣款，不接触文件与界面。
 *
 * <p>持久化交给 {@link WalletStore}；界面层在结算入账与皮肤购买时调用
 * {@link #credit(int)} / {@link #trySpend(int)}，写盘失败时可再调用 {@link #credit(int)}
 * 把已扣的金币回滚，因此本类只做内存运算，保证“先改内存、再写盘、失败回滚”的模式简单可靠。</p>
 */
public final class Wallet {

    private int balance;

    public Wallet() {
        this(0);
    }

    public Wallet(int initialBalance) {
        this.balance = Math.max(0, initialBalance);
    }

    /** 当前金币余额。 */
    public int balance() {
        return balance;
    }

    /**
     * 入账：增加金币并返回新余额。负数或 0 视为无变化；超过 int 上限时按最大值截断。
     */
    public int credit(int amount) {
        if (amount <= 0) {
            return balance;
        }
        long next = (long) balance + amount;
        balance = (int) Math.min(Integer.MAX_VALUE, next);
        return balance;
    }

    /** 余额是否足够支付 {@code cost}。 */
    public boolean canAfford(int cost) {
        return cost >= 0 && balance >= cost;
    }

    /**
     * 尝试扣款：余额足够才扣并返回 true；不足或金额为负返回 false，余额不变。
     */
    public boolean trySpend(int cost) {
        if (cost < 0 || balance < cost) {
            return false;
        }
        balance -= cost;
        return true;
    }
}
