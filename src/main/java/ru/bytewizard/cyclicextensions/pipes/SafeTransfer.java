package ru.bytewizard.cyclicextensions.pipes;

import java.util.function.Consumer;
import java.util.function.Predicate;

/** Stack-size bounded transfer with simulation and explicit remainder recovery. */
public final class SafeTransfer {
    private SafeTransfer() {}
    public interface Port<S> {
        int slots();
        default boolean stableSource() { return false; }
        default int next(int start, boolean input) { return start; }
        S extract(int slot, int amount, boolean simulate);
        S insert(int slot, S stack, boolean simulate);
    }
    public interface Stacks<S> {
        int count(S stack);
        int limit(S stack);
        S withCount(S stack, int count);
        boolean same(S a, S b);
    }
    private static <S> S insertAll(Port<S> target, S stack, Stacks<S> ops, boolean simulate) {
        for (int i = target.next(0, true); ops.count(stack) > 0 && i < target.slots(); i = target.next(i + 1, true)) {
            stack = target.insert(i, stack, simulate);
        }
        return stack;
    }
    private static <S> void recover(Port<S> source, int slot, S stack, Stacks<S> ops, Consumer<S> overflow) {
        if (ops.count(stack) == 0) return;
        S rest = source.insert(slot, stack, false);
        if (ops.count(rest) > 0) overflow.accept(rest);
    }
    public static <S> int move(Port<S> source, Port<S> target, int budget, Stacks<S> ops,
                               Predicate<S> filter, Consumer<S> overflow) {
        if (source == target || budget <= 0) return 0;
        int moved = 0;
        // Reuse a failed simulation only for identical consecutive offers from
        // a local pipe, before any mutation, within this one destination call.
        S refusedOffer = null;
        for (int slot = source.next(0, false); moved < budget && slot < source.slots(); slot = source.next(slot + 1, false)) {
            while (moved < budget) {
                S preview = source.extract(slot, Math.min(64, budget - moved), true);
                if (ops.count(preview) == 0 || !filter.test(preview)) break;
                int wanted = Math.min(Math.min(ops.count(preview), ops.limit(preview)), budget - moved);
                if (wanted <= 0) break;
                S offered = wanted == ops.count(preview) ? preview : ops.withCount(preview, wanted);
                if (refusedOffer != null && wanted == ops.count(refusedOffer) && ops.same(offered, refusedOffer)) break;
                S refused = insertAll(target, offered, ops, true);
                int accepted = wanted - ops.count(refused);
                if (accepted <= 0 || accepted > wanted) {
                    if (source.stableSource() && accepted == 0) refusedOffer = offered;
                    break;
                }
                refusedOffer = null;
                S actual = source.extract(slot, accepted, false);
                int taken = ops.count(actual);
                if (taken <= 0) break;
                if (taken > accepted || !ops.same(preview, actual)) {
                    recover(source, slot, actual, ops, overflow);
                    break;
                }
                S rest = insertAll(target, actual, ops, false);
                int delivered = taken - ops.count(rest);
                recover(source, slot, rest, ops, overflow);
                if (delivered <= 0) break;
                moved += delivered;
                // Don't repeatedly hit an inconsistent/partially refusing target.
                if (delivered != accepted) break;
            }
        }
        return moved;
    }
}
