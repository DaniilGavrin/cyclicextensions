package ru.bytewizard.cyclicextensions.pipes;

import java.util.Arrays;
import java.util.Locale;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

public final class PipeMetrics {
    private PipeMetrics() {}
    private static final long[] nanos = new long[600];
    private static int tick = -1;
    private static long calls, pulled, hops, delivered, refused, idle, lookups, started, elapsed, skipped;
    private static CommandSourceStack observer;
    private static String last = "Сначала запусти /cyclicpipes profile";

    public static void register() {
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent e) -> e.getDispatcher().register(
            Commands.literal("cyclicpipes").requires(src -> src.hasPermission(2))
                .then(Commands.literal("profile").executes(c -> {
                    if (observer != null) {
                        c.getSource().sendFailure(Component.literal("Замер уже идёт"));
                        return 0;
                    }
                    observer = c.getSource();
                    observer.sendSuccess(() -> Component.literal("Предметные трубы, замер на 600 тиков"), false);
                    return 1;
                }))
                .then(Commands.literal("stats").executes(c -> {
                    c.getSource().sendSuccess(() -> Component.literal(observer == null ? last :
                        "Замер идёт, обработано тиков " + Math.max(0, tick)), false);
                    return 1;
                }))));
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Pre e) -> {
            if (observer != null && tick < 0) {
                Arrays.fill(nanos, 0);
                calls = pulled = hops = delivered = refused = elapsed = idle = lookups = skipped = 0;
                tick = 0;
            }
            if (tick >= 0) started = System.nanoTime();
        });
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e) -> {
            if (tick < 0) return;
            elapsed += System.nanoTime() - started;
            if (++tick == nanos.length) {
                tick = -1;
                Arrays.sort(nanos);
                last = String.format(Locale.ROOT,
                    "Трубы за 600 тиков | %.1f труб/тик | среднее %.3f мс/тик | p95 %.3f | макс %.3f\n" +
                    "Извлечено %d | между трубами %d | во внешние приёмники %d | попыток без переноса %d",
                    calls/600.0, Arrays.stream(nanos).average().orElse(0)/1e6, nanos[569]/1e6, nanos[599]/1e6,
                    pulled, hops, delivered, refused);
                last += String.format(Locale.ROOT,
                    "\nАктивная маршрутизация %.3f%% тика | холостых %d | из них спящих %d | запросов к миру %d",
                    100.0 * Arrays.stream(nanos).sum() / Math.max(1L, elapsed), idle, skipped, lookups);
                var target = observer;
                observer = null;
                target.sendSuccess(() -> Component.literal(last), false);
            }
        });
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent e) -> {
            tick = -1;
            observer = null;
            last = "Сначала запусти /cyclicpipes profile";
        });
    }

    static void idle() { if (tick >= 0) idle++; }
    static void lookup() { if (tick >= 0) lookups++; }
    public static void sleeping() {
        if (tick >= 0) { calls++; idle++; skipped++; }
    }
    static long start() { return tick < 0 ? 0 : System.nanoTime(); }
    static void finish(long start) { nanos[tick] += System.nanoTime() - start; calls++; }
    static void pulled(int count) { if (tick >= 0) pulled += count; }
    static void forwarded(int count, boolean internal) {
        if (tick < 0) return;
        if (count == 0) refused++;
        else if (internal) hops += count;
        else delivered += count;
    }
}
