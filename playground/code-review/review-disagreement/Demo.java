import java.util.concurrent.BrokenBarrierException;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.atomic.AtomicInteger;

/** Debat "race-nya nggak bakal kejadian" diselesaikan pakai reproduksi. Jalankan: java Demo.java */
public class Demo {

    static final int QUOTA = 1;

    // Versi PR: cek dulu, baru tambah. betweenSteps memaksa dua thread sama-sama lolos cek.
    static boolean checkThenAct(AtomicInteger used, Runnable betweenSteps) {
        if (used.get() >= QUOTA) return false;
        betweenSteps.run();
        used.incrementAndGet();
        return true;
    }

    // Fix: cek dan tambah jadi satu langkah atomik.
    // Di database padanannya: UPDATE voucher SET used = used + 1 WHERE id = ? AND used < quota
    static boolean atomic(AtomicInteger used) {
        return used.getAndUpdate(u -> u < QUOTA ? u + 1 : u) < QUOTA;
    }

    public static void main(String[] args) throws InterruptedException {
        var sequential = new AtomicInteger();
        checkThenAct(sequential, () -> {});
        checkThenAct(sequential, () -> {});
        report("1. check-then-act, bergantian", sequential, 1);

        var barrier = new CyclicBarrier(2);
        var raced = new AtomicInteger();
        twice(() -> checkThenAct(raced, () -> await(barrier)));
        report("2. check-then-act, barengan", raced, 2);

        var fixed = new AtomicInteger();
        twice(() -> atomic(fixed));
        report("3. atomic, barengan", fixed, 1);
    }

    private static void twice(Runnable redeem) throws InterruptedException {
        var first = new Thread(redeem);
        var second = new Thread(redeem);
        first.start();
        second.start();
        first.join();
        second.join();
    }

    private static void await(CyclicBarrier barrier) {
        try {
            barrier.await();
        } catch (InterruptedException | BrokenBarrierException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void report(String title, AtomicInteger used, int expected) {
        System.out.println(title + ": kuota=" + QUOTA + " terpakai=" + used.get());
        if (used.get() != expected) throw new AssertionError(title + " terpakai=" + used.get());
    }
}
