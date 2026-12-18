import com.aerodynamics4mc.block.WindPressure;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.file.Path;
import java.nio.file.Files;
import java.util.Locale;
import java.util.TreeMap;
import java.util.zip.ZipFile;

/**
 * Compare potential transport windows in recorded weather with the in-game pressure law.
 * Compile with WindPressure.java. Pass the survey archive (seeds/N/wind.csv) or server folders.
 * Both ports see the recorded wind at a single station. This is not an item trajectory test.
 */
public final class WindCatchmentReplay {
    private static final int DAY = 375, WIDTH = 6; // six readings span 16 s at 20 TPS

    private static void measure(BufferedReader input, String seed) throws Exception {
        var sites = new TreeMap<String, double[]>();
        var counts = new TreeMap<String, Integer>();
        String line;
        while ((line = input.readLine()) != null) {
            if (!line.startsWith("base,")) continue;
            var r = line.split(",", 6);
            if (!r[2].startsWith("g")) continue;
            int i = counts.merge(r[2], 1, Integer::sum) - 1;
            if (Integer.parseInt(r[1]) != i * 64) throw new IllegalStateException("Bad sample time");
            for (int axis = 0; axis < 2; axis++) {
                double v = Double.parseDouble(r[3 + axis]);
                double dp = WindPressure.port(v) - WindPressure.port(-v);
                sites.computeIfAbsent(r[2] + (axis == 0 ? "_X" : "_Z"), key -> new double[3 * DAY])[i] =
                        WindPressure.speed(dp, 7, 12);
            }
        }
        if (counts.size() != 25 || counts.values().stream().anyMatch(n -> n != DAY * 3))
            throw new IllegalStateException("Incomplete wind survey " + seed);
        for (double limit : new double[]{WindPressure.LIGHT_SLIDE, WindPressure.SLIDE}) {
            String chosen = null;
            int best = -1;
            for (var entry : sites.entrySet()) {
                int[] first = windows(entry.getValue(), limit, 0);
                int score = Math.min(first[0], first[1]) * DAY + first[0] + first[1];
                if (score > best) {
                    best = score;
                    chosen = entry.getKey();
                }
            }
            int[] day2 = windows(sites.get(chosen), limit, DAY), day3 = windows(sites.get(chosen), limit, DAY * 2);
            System.out.printf(Locale.ROOT,"%s,%.2f,%s,%d,%d,%d,%d,%d%n", seed, limit, chosen,
                    DAY - WIDTH + 1, day2[0], day2[1], day3[0], day3[1]);
        }
    }

    private static int[] windows(double[] speeds, double limit, int start) {
        int[] counts = new int[2];
        for (int i = start; i <= start + DAY - WIDTH; i++) {
            double sign = Math.signum(speeds[i]);
            int j = 0;
            while (j < WIDTH && sign * speeds[i + j] >= limit) j++;
            if (j == WIDTH) counts[sign > 0 ? 0 : 1]++;
        }
        return counts;
    }

    public static void main(String[] args) throws Exception {
        if (args.length == 0) throw new IllegalArgumentException("Pass a survey ZIP or server directories");
        System.out.println("seed,threshold,site,starts_per_day,forward_2,reverse_2,forward_3,reverse_3");
        for (String arg:args) {
            if (arg.endsWith(".zip")) {
                try (var zip = new ZipFile(arg)) {
                    var entries = zip.stream().filter(e -> e.getName().matches("seeds/-?[0-9]+/wind.csv")).toList();
                    if (entries.isEmpty()) throw new IllegalArgumentException("No wind recordings");
                    for (var entry:entries) {
                        try (var input = new BufferedReader(new InputStreamReader(zip.getInputStream(entry)))) {
                            measure(input, entry.getName().split("/")[1]);
                        }
                    }
                }
            } else try (var meta = Files.newBufferedReader(Path.of(arg,"sites.csv"));
                        var input = Files.newBufferedReader(Path.of(arg,"wind.csv"))) {
                meta.readLine();
                measure(input, meta.readLine().split(",")[0]);
            }
        }
    }
}
