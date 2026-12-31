package com.explorationremix.world.terrain;

import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** {@link PerThread} gives each thread a value of its own, as a ThreadLocal does, and lets go of those of threads that have ended. */
class PerThreadTest {
    /** More threads at once than the table has places, all asking all the time. */
    @Test
    void eachThreadHasItsOwn() throws InterruptedException {
        AtomicInteger made = new AtomicInteger(), wrong = new AtomicInteger();
        PerThread<int[]> values = PerThread.withInitial(() -> new int[]{0, made.incrementAndGet()});
        int threads = 600, times = 3000;
        CountDownLatch all = new CountDownLatch(threads), go = new CountDownLatch(1);
        Thread[] some = new Thread[threads];
        for (int i = 0; i < threads; i++) {
            some[i] = new Thread(() -> {
                int number = values.get()[1];
                all.countDown();
                try {
                    go.await();
                } catch (InterruptedException e) {
                    wrong.incrementAndGet();
                }
                for (int k = 0; k < times; k++) {
                    int[] mine = values.get();
                    if (mine[1] != number || mine[0]++ != k) wrong.incrementAndGet();
                }
            });
            some[i].start();
        }
        all.await();
        int held = values.held();
        go.countDown();
        for (Thread t : some) t.join();
        assertEquals(0, wrong.get());
        assertEquals(threads, made.get());
        assertTrue(held > 100, held + "");
    }

    @Test
    void endedThreadsLeaveNothingBehind() throws InterruptedException {
        PerThread<int[]> values = PerThread.withInitial(() -> new int[1]);
        for (int i = 0; i < 400; i++) {
            Thread t = new Thread(values::get);
            t.start();
            t.join();
        }
        values.get();
        assertEquals(1, values.held());
    }
}
