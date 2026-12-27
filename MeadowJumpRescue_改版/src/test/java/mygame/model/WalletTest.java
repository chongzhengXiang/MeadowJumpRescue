package mygame.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** 金币钱包：入账、扣款、余额不足与边界值。 */
class WalletTest {

    @Test
    void newWalletStartsAtZeroOrGivenBalance() {
        assertEquals(0, new Wallet().balance());
        assertEquals(120, new Wallet(120).balance());
        assertEquals(0, new Wallet(-50).balance());
    }

    @Test
    void creditAddsCoinsAndReturnsNewBalance() {
        Wallet w = new Wallet(100);
        assertEquals(130, w.credit(30));
        assertEquals(130, w.balance());
        // 0 与负数不改变余额
        assertEquals(130, w.credit(0));
        assertEquals(130, w.credit(-20));
        assertEquals(130, w.balance());
    }

    @Test
    void creditClampsAtIntegerMax() {
        Wallet w = new Wallet(Integer.MAX_VALUE - 5);
        assertEquals(Integer.MAX_VALUE, w.credit(100));
        assertEquals(Integer.MAX_VALUE, w.balance());
    }

    @Test
    void trySpendSucceedsOnlyWhenEnoughBalance() {
        Wallet w = new Wallet(200);
        assertTrue(w.canAfford(200));
        assertTrue(w.trySpend(200));
        assertEquals(0, w.balance());

        assertFalse(w.trySpend(1));
        assertEquals(0, w.balance());

        w.credit(50);
        assertFalse(w.canAfford(51));
        assertFalse(w.trySpend(51));
        assertEquals(50, w.balance());
    }

    @Test
    void negativeCostIsRejected() {
        Wallet w = new Wallet(100);
        assertFalse(w.canAfford(-1));
        assertFalse(w.trySpend(-1));
        assertEquals(100, w.balance());
    }
}
