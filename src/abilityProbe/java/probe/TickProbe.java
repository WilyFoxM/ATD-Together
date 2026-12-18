package probe;

import java.lang.management.ManagementFactory;
import java.util.Arrays;
import java.util.Locale;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.commands.Commands;

// Runs only in the disposable test jar. Sample the previous completed vanilla tick.
final class TickProbe {
    private static final long[] samples = new long[200];
    private static int index = -1;
    private static long start, gc, peak;
    private static int players;

    private static long gcMillis() {
        return ManagementFactory.getGarbageCollectorMXBeans().stream()
                .mapToLong(bean -> Math.max(0, bean.getCollectionTime()))
                .sum();
    }

    static void register() {
        CommandRegistrationCallback.EVENT.register(
                (dispatcher, registry, environment) ->
                        dispatcher.register(
                                Commands.literal("atdmeasure")
                                        .requires(s -> s.getEntity() == null)
                                        .executes(
                                                c -> {
                                                    if (index != -1) return 0;
                                                    index = 0;
                                                    return 1;
                                                })));
        ServerTickEvents.START_SERVER_TICK.register(
                server -> {
                    if (index < 0) return;
                    if (index == 0) {
                        gc = gcMillis();
                        peak = 0;
                        players = server.getPlayerCount();
                        start = System.nanoTime();
                        index++;
                        return;
                    }
                    if (players != server.getPlayerCount()) players = -1;
                    var rt = Runtime.getRuntime();
                    peak = Math.max(peak, rt.totalMemory() - rt.freeMemory());
                    var times = server.getTickTimesNanos();
                    // Two complete rotations avoid depending on the injection point of tickCount++.
                    if (index % times.length == 0)
                        System.arraycopy(times, 0, samples, index - times.length, times.length);
                    if (index++ < samples.length) return;
                    double seconds = (System.nanoTime() - start) / 1e9;
                    index = -1;
                    Arrays.sort(samples);
                    System.out.printf(
                            Locale.ROOT,
                            "TICK_RESULT players=%d tps=%.2f mean=%.3f p95=%.3f max=%.3f over50=%d heapMiB=%d gcMs=%d%n",
                            players,
                            samples.length / seconds,
                            Arrays.stream(samples).average().orElseThrow() / 1e6,
                            samples[189] / 1e6,
                            samples[199] / 1e6,
                            Arrays.stream(samples).filter(t -> t > 50000000).count(),
                            peak / 1048576,
                            gcMillis() - gc);
                });
    }
}
