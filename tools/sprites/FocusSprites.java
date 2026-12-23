import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Генератор спрайтов фокусов и игл 16×16 и моделей предметов (docs/context/models.md, «Спрайты предметов»).
 *
 * Фокус: огранка читается по силуэту, кристалл — по палитре, трещина — по форме: камень расколот на два осколка
 * со сколом у края. Фокусы лёгкой брони стоят в стальной лапке, оружейные — голый камень. Иглы: один силуэт,
 * материал — палитра. Свет сверху-слева, контур в тон материала: грани считаются по форме маски, поэтому
 * все камни огранены одинаково.
 *
 * Запуск из корня репозитория (Java 17+):
 *   java tools/sprites/FocusSprites.java core/src/main/resources/assets/adept_core [лист.png]
 *
 * Карты: «#» — камень, «K k j» — сталь, «o» — тёмный провал, «.» — пусто. Контур добавляется сам.
 * Порядок огранок и кристаллов — номер модели в focus.json; его же повторяет client/FocusModel.
 */
public class FocusSprites {
    static final int N = 16;

    /** Огранка: id, русское имя, карта, ось трещины (d — наискось, h — поперёк). */
    record Cut(String id, String name, boolean weapon, char crack, String[] map) {
    }

    static final String[] CLAMP = {"....KKkkkkjj....", ".....Kkkkjj....."};

    static final List<Cut> CUTS = List.of(
            new Cut("knockback", "Отталкивание", false, 'h', armor(
                    "................", "......####......", "....########....", "..############..", "..####....####..",
                    "..##........##..", "................", "......####......", "....########....", "..############..",
                    "..####....####..", "..##........##..", "................")),
            new Cut("flash", "Вспышка", false, 'd', armor(
                    "................", ".......##.......", ".......##.......", "......####......", "......####......",
                    "....########....", ".##############.", ".##############.", "....########....", "......####......",
                    "......####......", ".......##.......", ".......##.......")),
            new Cut("recharge", "Перезаряд", false, 'd', armor(
                    "................", "..####....####..", "..############..", "..############..", "..############..",
                    "..############..", "..############..", "...##########...", "...##########...", "....########....",
                    ".....######.....", "......####......", ".......##.......")),
            new Cut("slow", "Замедление", false, 'h', armor(
                    "................", "...##########...", "...##########...", "....########....", ".....######.....",
                    "......####......", ".......##.......", ".......##.......", "......####......", ".....######.....",
                    "....########....", "...##########...", "...##########...")),
            new Cut("steal", "Похищение", true, 'd', new String[]{
                    "................", ".......##.......", ".......##.......", "......####......", "......####......",
                    ".....######.....", ".....######.....", "....########....", "...##########...", "...##########...",
                    "...##########...", "...##########...", "....########....", ".....######.....", "................", "................"}),
            new Cut("execute", "Казнь", true, 'd', new String[]{
                    "................", "..........##....", "...##.....##....", "..####...###....", "..#############.",
                    "..#############.", "..#############.", "..#############.", "..####...###....", "...##.....##....",
                    "..........##....", "..........##....", "..........##....", "..........##....", "..........##....", "................"}),
            new Cut("disarm", "Разоружение", true, 'h', new String[]{
                    "................", "................", "..###......###..", "..####....####..", "..#####..#####..",
                    "...##########...", "....########....", ".....######.....", ".....######.....", "....########....",
                    "...##########...", "..#####..#####..", "..####....####..", "..###......###..", "................", "................"}),
            new Cut("fear", "Страх", true, 'd', new String[]{
                    "................", "..#..........#..", "..##........##..", "..###......###..", "..############..",
                    "..############..", "...#oo####oo#...", "...#ooo##ooo#...", "...####oo####...", "....########....",
                    "....########....", ".....######.....", "......####......", ".......##.......", "................", "................"}),
            new Cut("mark", "Метка", true, 'd', new String[]{
                    "................", ".......##.......", ".......##.......", ".....######.....", "....########....",
                    "...###....###...", "...##......##...", ".####..##..####.", ".####..##..####.", "...##......##...",
                    "...###....###...", "....########....", ".....######.....", ".......##.......", ".......##.......", "................"}),
            new Cut("stun", "Оглушение", true, 'h', new String[]{
                    "................", "........#####...", ".......#####....", "......#####.....", ".....#####......",
                    "....#####.......", "...##########...", "...#########....", ".......####.....", "......####......",
                    "......###.......", ".....###........", ".....##.........", "....##..........", "................", "................"}),
            new Cut("pull", "Притягивание", true, 'd', new String[]{
                    "................", "................", "..Kkkj....Kkkj..", "..Kkkj....Kkkj..", "..####....####..",
                    "..####....####..", "..####....####..", "..####....####..", "..####....####..", "..#####..#####..",
                    "..############..", "...##########...", ".....######.....", "................", "................", "................"}));

    static final Map<String, int[]> CRYSTALS = new LinkedHashMap<>();
    static final Map<String, String> CRYSTAL_NAMES = Map.of("quartz", "Кварц", "lapis", "Лазурит", "amethyst", "Аметист",
            "emerald", "Изумруд", "diamond", "Алмаз", "node", "Узел");
    static final Map<String, int[]> METALS = new LinkedHashMap<>();
    static final Map<String, String> METAL_NAMES = Map.of("iron", "Железо", "copper", "Медь", "gold", "Золото",
            "steel", "Сталь", "red_gold", "Кр. золото");

    static {
        CRYSTALS.put("quartz", new int[]{0xFFFFFF, 0xF4E8E2, 0xDFCAC2, 0xB99F99, 0x8A7074, 0x3E3038});
        CRYSTALS.put("lapis", new int[]{0x9DB2FF, 0x5B78E6, 0x3450C4, 0x21348F, 0x152262, 0x0B1238});
        CRYSTALS.put("amethyst", new int[]{0xF5DAFF, 0xD3A0F4, 0xAA6FDA, 0x7B49AE, 0x52307E, 0x2E1A4D});
        CRYSTALS.put("emerald", new int[]{0xD2FFDF, 0x76EB9D, 0x2FBF66, 0x1C8447, 0x125732, 0x0A331F});
        CRYSTALS.put("diamond", new int[]{0xF2FFFF, 0xAAF5F0, 0x62DCDA, 0x32AAB4, 0x1F7284, 0x123F52});
        // Кристалл узла — палитра маны: светлое ядро, насыщенные синие края.
        CRYSTALS.put("node", new int[]{0xFFFFFF, 0xE6F6FF, 0xA9D8FF, 0x2F8CFF, 0x153F9E, 0x0A1F5C});
        METALS.put("iron", new int[]{0xFFFFFF, 0xE4DFD8, 0xBDB6AC, 0x8E867D, 0x625C55, 0x35312D});
        METALS.put("copper", new int[]{0xFBB08C, 0xE5825A, 0xBF5C3C, 0x91432E, 0x66302A, 0x3E1D1C});
        METALS.put("gold", new int[]{0xFFFACC, 0xFFE25A, 0xEDB624, 0xB47C14, 0x774E0E, 0x40280A});
        METALS.put("steel", new int[]{0xD5DCE4, 0x9EA8B4, 0x6F7986, 0x4C5560, 0x333A43, 0x1C2026});
        METALS.put("red_gold", new int[]{0xFFE3DC, 0xFFAEA8, 0xE8727E, 0xB3415C, 0x762A46, 0x401628});
    }

    /** Игла: тонкое остриё вверху справа, к хвосту толще; стальной поясок в толщину тела, без гарды — не меч. */
    static final String[] NEEDLE = {
            "................", ".............#..", "............#...", "...........##...", "..........##....", ".........##.....",
            "........##......", ".......###......", "......###.......", ".....###........", "....kK#.........", "...##kk.........",
            "..####..........", "..###...........", "................", "................"};

    static final int[] GUN = {0x7C818D, 0x555964, 0x353740, 0x1E1F26};

    static String[] armor(String... rows) {
        String[] out = new String[N];
        System.arraycopy(rows, 0, out, 0, 13);
        out[13] = CLAMP[0];
        out[14] = CLAMP[1];
        out[15] = ".".repeat(N);
        return out;
    }

    static char[][] grid(String[] map) {
        char[][] c = new char[N][];
        for (int y = 0; y < N; y++) {
            if (map[y].length() != N) {
                throw new IllegalStateException("Строка не 16 знаков: " + map[y]);
            }
            c[y] = map[y].toCharArray();
        }
        return c;
    }

    /**
     * Трещина: камень делится зигзагом на два осколка, нижний уходит вниз и вправо, между ними просвет,
     * у края выпадает скол. Лапка брони и сталь остаются на месте.
     */
    static char[][] crack(char[][] src, char axis) {
        char[][] out = new char[N][N];
        for (char[] row : out) {
            java.util.Arrays.fill(row, '.');
        }
        int[] zig = {0, 1, 2, 1};
        for (int y = 0; y < N; y++) {
            for (int x = 0; x < N; x++) {
                char ch = src[y][x];
                if (ch == '.') {
                    continue;
                }
                boolean stone = ch == '#' || ch == 'o';
                double line = axis == 'd' ? x + y - 14 - zig[Math.floorMod(x - y, 8) / 2] * 1.0 : y - 6.5 - zig[(x / 2) % 4] * 1.0;
                if (!stone) {
                    out[y][x] = ch;
                } else if (line < -0.6) {
                    out[y][x] = ch;
                } else if (line > 0.6 && y + 1 < N - 1 && x + 1 < N - 1) {
                    if (out[y + 1][x + 1] == '.' && src[y + 1][x + 1] != 'K' && src[y + 1][x + 1] != 'k' && src[y + 1][x + 1] != 'j') {
                        out[y + 1][x + 1] = ch;
                    }
                }
            }
        }
        return out;
    }

    static boolean stone(char[][] c, int x, int y) {
        return x >= 0 && y >= 0 && x < N && y < N && (c[y][x] == '#' || c[y][x] == 'o');
    }

    static BufferedImage render(char[][] c, int[] mat, boolean sparkle) {
        BufferedImage img = new BufferedImage(N, N, BufferedImage.TYPE_INT_ARGB);
        double sx = 0, sy = 0;
        int count = 0;
        for (int y = 0; y < N; y++) {
            for (int x = 0; x < N; x++) {
                if (stone(c, x, y)) {
                    sx += x;
                    sy += y;
                    count++;
                }
            }
        }
        sx /= count;
        sy /= count;
        boolean lit = false;
        for (int y = 0; y < N; y++) {
            for (int x = 0; x < N; x++) {
                int rgb;
                char ch = c[y][x];
                if (ch == '#') {
                    // Нормаль кромки — от камня наружу; свет сверху-слева. Внутри — площадка с переходом.
                    double nx = 0, ny = 0;
                    for (int dy = -1; dy <= 1; dy++) {
                        for (int dx = -1; dx <= 1; dx++) {
                            if (!stone(c, x + dx, y + dy)) {
                                nx += dx;
                                ny += dy;
                            }
                        }
                    }
                    double dot = -(nx + ny);
                    int tone;
                    if (nx == 0 && ny == 0) {
                        double diag = (x - sx) + (y - sy);
                        tone = diag < -1.5 ? 1 : diag < 2.5 ? 2 : 3;
                        if (sparkle && !lit && diag < 0) {
                            tone = 0;
                            lit = true;
                        }
                    } else {
                        tone = dot >= 3 ? 0 : dot > 0 ? 1 : dot > -3 ? 3 : 4;
                    }
                    rgb = mat[tone];
                } else if (ch == 'o') {
                    rgb = mat[5];
                } else if (ch == 'K' || ch == 'k' || ch == 'j') {
                    rgb = GUN[ch == 'K' ? 0 : ch == 'k' ? 1 : 2];
                } else {
                    boolean nearStone = stone(c, x - 1, y) || stone(c, x + 1, y) || stone(c, x, y - 1) || stone(c, x, y + 1);
                    boolean nearSteel = steel(c, x - 1, y) || steel(c, x + 1, y) || steel(c, x, y - 1) || steel(c, x, y + 1);
                    if (!nearStone && !nearSteel) {
                        continue;
                    }
                    rgb = nearSteel ? GUN[3] : mat[5];
                }
                img.setRGB(x, y, 0xFF000000 | rgb);
            }
        }
        return img;
    }

    static boolean steel(char[][] c, int x, int y) {
        return x >= 0 && y >= 0 && x < N && y < N && (c[y][x] == 'K' || c[y][x] == 'k' || c[y][x] == 'j');
    }

    // ---- проверки ----

    /** Доля общих пикселей двух силуэтов: у разных огранок не должна быть близка к единице. */
    static double same(BufferedImage a, BufferedImage b) {
        int both = 0, any = 0;
        for (int y = 0; y < N; y++) {
            for (int x = 0; x < N; x++) {
                boolean p = (a.getRGB(x, y) >>> 24) != 0, q = (b.getRGB(x, y) >>> 24) != 0;
                both += p && q ? 1 : 0;
                any += p || q ? 1 : 0;
            }
        }
        return both / (double) any;
    }

    static double luma(int rgb) {
        double[] v = {(rgb >> 16 & 255) / 255.0, (rgb >> 8 & 255) / 255.0, (rgb & 255) / 255.0};
        for (int i = 0; i < 3; i++) {
            v[i] = v[i] <= 0.03928 ? v[i] / 12.92 : Math.pow((v[i] + 0.055) / 1.055, 2.4);
        }
        return 0.2126 * v[0] + 0.7152 * v[1] + 0.0722 * v[2];
    }

    static double contrast(int a, int b) {
        double p = luma(a), q = luma(b);
        return (Math.max(p, q) + 0.05) / (Math.min(p, q) + 0.05);
    }

    // ---- запись ----

    static final String GENERATED = """
            {
              "parent": "minecraft:item/generated",
              "textures": {
                "layer0": "adept_core:item/%s"
              }
            }
            """;

    public static void main(String[] args) throws IOException {
        Path assets = Path.of(args.length > 0 ? args[0] : "core/src/main/resources/assets/adept_core");
        Path tex = assets.resolve("textures/item/focus"), models = assets.resolve("models/item/focus");
        Files.createDirectories(tex);
        Files.createDirectories(models);
        List<String> crystals = List.copyOf(CRYSTALS.keySet());
        StringBuilder overrides = new StringBuilder();
        BufferedImage[][][] all = new BufferedImage[CUTS.size()][crystals.size()][2];
        int index = 0;
        for (int i = 0; i < CUTS.size(); i++) {
            Cut cut = CUTS.get(i);
            for (int k = 0; k < crystals.size(); k++) {
                for (int broken = 0; broken < 2; broken++) {
                    String id = cut.id + "_" + crystals.get(k) + (broken == 1 ? "_cracked" : "");
                    char[][] g = grid(cut.map);
                    BufferedImage img = render(broken == 1 ? crack(g, cut.crack) : g, CRYSTALS.get(crystals.get(k)), broken == 0);
                    all[i][k][broken] = img;
                    ImageIO.write(img, "png", tex.resolve(id + ".png").toFile());
                    Files.writeString(models.resolve(id + ".json"), GENERATED.formatted("focus/" + id), StandardCharsets.UTF_8);
                    index++;
                    overrides.append("    {\"predicate\": {\"adept_core:focus\": ").append(String.format(java.util.Locale.ROOT, "%.4f", (index - 0.5) / 1000))
                            .append("}, \"model\": \"adept_core:item/focus/").append(id).append("\"},\n");
                }
            }
        }
        // Предмет без данных — первый камень списка из кварца.
        Files.writeString(assets.resolve("models/item/focus.json"), "{\n  \"parent\": \"minecraft:item/generated\",\n  \"textures\": {\n"
                + "    \"layer0\": \"adept_core:item/focus/knockback_quartz\"\n  },\n  \"overrides\": [\n"
                + overrides.substring(0, overrides.length() - 2) + "\n  ]\n}\n", StandardCharsets.UTF_8);
        Map<String, BufferedImage> needles = new LinkedHashMap<>();
        for (Map.Entry<String, int[]> e : METALS.entrySet()) {
            BufferedImage img = render(grid(NEEDLE), e.getValue(), false);
            needles.put(e.getKey(), img);
            ImageIO.write(img, "png", assets.resolve("textures/item/" + e.getKey() + "_needle.png").toFile());
            Files.writeString(assets.resolve("models/item/" + e.getKey() + "_needle.json"),
                    GENERATED.formatted(e.getKey() + "_needle"), StandardCharsets.UTF_8);
        }

        for (int i = 0; i < CUTS.size(); i++) {
            for (int j = i + 1; j < CUTS.size(); j++) {
                double s = same(all[i][0][0], all[j][0][0]);
                if (s > 0.82) {
                    System.out.printf("  похожие силуэты: %s и %s (%.2f)%n", CUTS.get(i).id, CUTS.get(j).id, s);
                }
            }
            double c = same(all[i][0][0], all[i][0][1]);
            if (c > 0.93) {
                System.out.printf("  трещина мало меняет силуэт: %s (%.2f)%n", CUTS.get(i).id, c);
            }
        }
        for (Map<String, int[]> set : List.of(CRYSTALS, METALS)) {
            set.forEach((id, m) -> {
                if (contrast(m[5], 0x8B8B8B) < 3) {
                    System.out.println("  контур не держит 3:1 на слоте: " + id);
                }
            });
        }
        if (args.length > 1) {
            ImageIO.write(sheet(all, crystals, needles), "png", Path.of(args[1]).toFile());
        }
        System.out.println("Фокусов: " + index + ", игл: " + needles.size());
    }

    /** Лист: строки — огранки, столбцы — кристаллы целые и треснувшие; ниже иглы и всё в размере ×2, как в слоте. */
    static BufferedImage sheet(BufferedImage[][][] all, List<String> crystals, Map<String, BufferedImage> needles) {
        int cell = 76, left = 150, top = 58, n = crystals.size(), gap = 16;
        int w = left + n * 2 * cell + gap + 20, rows = top + CUTS.size() * cell;
        int h = rows + 40 + cell + 24 + 40 + 2 * 38 + 20;
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(new Color(0xC6C6C6));
        g.fillRect(0, 0, w, h);
        g.setColor(new Color(0x26262B));
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 15));
        g.drawString("Целые", left, 22);
        g.drawString("Треснувшие", left + n * cell + gap, 22);
        g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 13));
        for (int broken = 0; broken < 2; broken++) {
            for (int k = 0; k < n; k++) {
                int x = left + (broken * n + k) * cell + broken * gap;
                g.setColor(new Color(0x26262B));
                g.drawString(CRYSTAL_NAMES.get(crystals.get(k)), x + 6, 46);
                for (int i = 0; i < CUTS.size(); i++) {
                    slot(g, all[i][k][broken], x, top + i * cell, cell, 4);
                }
            }
        }
        for (int i = 0; i < CUTS.size(); i++) {
            g.setColor(new Color(0x26262B));
            g.drawString(CUTS.get(i).name, 12, top + i * cell + 34);
            g.setColor(new Color(0x55555C));
            g.drawString(CUTS.get(i).weapon ? "оружие" : "лёгкая броня", 12, top + i * cell + 51);
        }
        int y = rows + 34, x = left;
        g.setColor(new Color(0x26262B));
        g.drawString("Иглы", 12, y + 40);
        for (Map.Entry<String, BufferedImage> e : needles.entrySet()) {
            slot(g, e.getValue(), x, y, cell, 4);
            g.setColor(new Color(0x26262B));
            g.drawString(METAL_NAMES.get(e.getKey()), x + 4, y - 6);
            x += cell;
        }
        y += cell + 22;
        g.drawString("В слоте, ×2", 12, y + 22);
        x = left;
        for (int i = 0; i < CUTS.size(); i++) {
            slot(g, all[i][i % n][0], x + i * 38, y, 36, 2);
            slot(g, all[i][i % n][1], x + i * 38, y + 38, 36, 2);
        }
        x += CUTS.size() * 38 + 12;
        for (BufferedImage img : needles.values()) {
            slot(g, img, x, y, 36, 2);
            x += 38;
        }
        g.dispose();
        return out;
    }

    static void slot(Graphics2D g, BufferedImage img, int x, int y, int cell, int scale) {
        g.setColor(new Color(0x8B8B8B));
        g.fillRect(x, y, cell - 2, cell - 2);
        int pad = (cell - 2 - N * scale) / 2;
        g.drawImage(img, x + pad, y + pad, N * scale, N * scale, null);
    }
}
