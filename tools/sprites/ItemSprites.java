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
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Генератор спрайтов остальных предметов 16×16 и их моделей: литьё, грубые детали, узлы, души, артефакты, трофеи,
 * значок лёгкой брони. Карты — items.txt, правила — docs/context/models.md, «Спрайты предметов».
 * Палитры общие: материалы из ComponentSprites, кристаллы и металлы из FocusSprites, недостающие — в EXTRA.
 *
 * Запуск из корня репозитория (Java 22+, соседние генераторы подхватываются сами):
 *   java tools/sprites/ItemSprites.java core/src/main/resources/assets/adept_core [лист.png]
 *
 * Стиль — как у компонентов: карта рисуется вручную вместе с контуром.
 *   1–5 O       тона палитры A от блика к тени и её контур
 *   q s t u v x то же у палитры B;  d e f g h i — у палитры E
 *   остальное   как в ComponentSprites: K k j o — сталь, W M m n R — мана, C c D — красный, w — блик
 *   .           пусто
 * Карты «auto» (временные значки артефактов): A B E F G — области палитр, грани и контур считаются по форме.
 */
public class ItemSprites {
    static final int N = 16;

    static final Map<String, int[]> EXTRA = Map.of(
            "soul", new int[]{0xF6FFF6, 0xCBF5DD, 0x8ADBB8, 0x4C9F88, 0x2B6A62, 0x12393A},
            "glass", new int[]{0xFFFFFF, 0xE2F2F6, 0xBAD8E0, 0x88ACB8, 0x5B7C8A, 0x293C48},
            "wood", new int[]{0xD9B27C, 0xB98A54, 0x946839, 0x6E4A28, 0x4C321C, 0x2C1C10},
            "leather", new int[]{0xC98A5E, 0xA0623C, 0x7C4629, 0x5A301C, 0x3E2014, 0x24120C},
            "canvas", new int[]{0xE6DCB4, 0xC6BA8A, 0x9F9466, 0x776E49, 0x534C33, 0x302C1E},
            "paper", new int[]{0xFFFBEA, 0xF3E7C4, 0xDCCB9E, 0xB7A277, 0x857250, 0x463A28},
            "burgundy", new int[]{0xE78A94, 0xC04C5C, 0x942F43, 0x6A2034, 0x471526, 0x280B17},
            "fire", new int[]{0xFFF6BE, 0xFFD257, 0xF7962A, 0xC95A1C, 0x8A3414, 0x481A0C});

    /** Группы листа: заголовок и id предметов. */
    static final Map<String, List<String>> GROUPS = new LinkedHashMap<>();

    static {
        GROUPS.put("Компоненты", List.of("wiring_1", "coil_1_tech", "emitter_1_magic", "mana_circuit_1", "capacitor_2_tech", "control_board_2_tech"));
        GROUPS.put("Рамы и панели", List.of("frame_1", "armor_panel_1", "frame_2", "armor_panel_2", "frame_3", "armor_panel_3"));
        GROUPS.put("Пластины", metals("_plate"));
        GROUPS.put("Болты", metals("_bolt"));
        GROUPS.put("Пыль и слитки", List.of("iron_dust", "copper_dust", "gold_dust", "steel_ingot", "red_gold_ingot"));
        GROUPS.put("Грубые детали", List.of("crude_wiring", "crude_coil", "crude_emitter", "crude_mana_circuit"));
        GROUPS.put("Узлы", List.of("node_shard", "node_cluster_1", "node_cluster_2", "node_cluster_3", "node_cluster_4", "node_cluster_5"));
        GROUPS.put("Души", List.of("soul_core", "glass_soul_vessel", "quartz_soul_vessel"));
        GROUPS.put("Артефакты", List.of("key", "resonator", "accumulator", "soul_cauldron", "camp"));
        GROUPS.put("Трофеи", List.of("commander_order", "hero_banner", "hero_emblem"));
        GROUPS.put("Броня", List.of("light_chestplate"));
    }

    record Sprite(char[][] map, Map<Character, int[]> palettes, boolean auto) {
    }

    static List<String> metals(String suffix) {
        return FocusSprites.METALS.keySet().stream().map(m -> m + suffix).toList();
    }

    static int[] palette(String id) {
        for (Map<String, int[]> set : List.of(FocusSprites.METALS, ComponentSprites.MATERIALS, FocusSprites.CRYSTALS, EXTRA)) {
            if (set.containsKey(id)) {
                return set.get(id);
            }
        }
        throw new IllegalArgumentException("Нет палитры: " + id);
    }

    static Map<String, Sprite> load(Path file) throws IOException {
        Map<String, Sprite> out = new LinkedHashMap<>();
        List<String> rows = new ArrayList<>();
        String head = null;
        List<String> lines = new ArrayList<>(Files.readAllLines(file, StandardCharsets.UTF_8));
        lines.add("==");
        for (String raw : lines) {
            String line = raw.strip();
            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }
            if (!line.startsWith("==")) {
                rows.add(line);
                continue;
            }
            if (head != null) {
                if (rows.size() != N) {
                    throw new IllegalStateException(head + ": строк " + rows.size());
                }
                boolean auto = head.startsWith("auto ");
                String[] t = (auto ? head.substring(5) : head).split("\\s+");
                char[][] map = FocusSprites.grid(rows.toArray(String[]::new));
                Map<Character, int[]> palettes = new LinkedHashMap<>();
                for (int i = 1; i < t.length; i++) {
                    palettes.put(t[i].charAt(0), palette(t[i].substring(2)));
                }
                if (t[0].startsWith("*")) {
                    FocusSprites.METALS.forEach((metal, tones) -> out.put(metal + t[0].substring(1), new Sprite(map, Map.of('A', tones), false)));
                } else {
                    out.put(t[0], new Sprite(map, palettes, auto));
                }
            }
            head = line.substring(2).strip();
            rows.clear();
        }
        return out;
    }

    static char at(char[][] c, int x, int y) {
        return x >= 0 && y >= 0 && x < N && y < N ? c[y][x] : '.';
    }

    static boolean region(char ch) {
        return "ABEFG".indexOf(ch) >= 0;
    }

    /** Палитра области или ручного тона; null — общий символ стали, маны, красного. */
    static int[] tones(Sprite s, char ch) {
        return region(ch) ? s.palettes.get(ch) : ch >= '1' && ch <= '5' ? s.palettes.get('A') : "qstuv".indexOf(ch) >= 0 ? s.palettes.get('B') : null;
    }

    static final String TONES = "12345Oqstuvxdefghi", OWNERS = "ABE";

    /** Рисованная вручную карта: контур уже в ней, как у компонентов. */
    static BufferedImage drawn(Sprite s) {
        BufferedImage img = new BufferedImage(N, N, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < N; y++) {
            for (int x = 0; x < N; x++) {
                char ch = s.map[y][x];
                int i = TONES.indexOf(ch);
                if (ch != '.') {
                    img.setRGB(x, y, 0xFF000000 | (i >= 0 ? s.palettes.get(OWNERS.charAt(i / 6))[i % 6] : ComponentSprites.color(ch, null, false)));
                }
            }
        }
        return img;
    }

    static BufferedImage render(Sprite s) {
        if (!s.auto) {
            return drawn(s);
        }
        char[][] c = s.map;
        Map<Character, double[]> centers = new LinkedHashMap<>();
        for (int y = 0; y < N; y++) {
            for (int x = 0; x < N; x++) {
                double[] m = centers.computeIfAbsent(c[y][x], k -> new double[3]);
                m[0] += x;
                m[1] += y;
                m[2]++;
            }
        }
        BufferedImage img = new BufferedImage(N, N, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < N; y++) {
            for (int x = 0; x < N; x++) {
                char ch = c[y][x];
                int rgb;
                if (region(ch)) {
                    int nx = 0, ny = 0;
                    for (int dy = -1; dy <= 1; dy++) {
                        for (int dx = -1; dx <= 1; dx++) {
                            char o = at(c, x + dx, y + dy);
                            // Ручные тона той же палитры — часть той же детали, кромки между ними нет.
                            if (o != ch && !(ch == 'A' && o >= '1' && o <= '5') && !(ch == 'B' && "qstuv".indexOf(o) >= 0)) {
                                nx += dx;
                                ny += dy;
                            }
                        }
                    }
                    int dot = -(nx + ny), tone;
                    if (nx == 0 && ny == 0) {
                        double[] m = centers.get(ch);
                        double diag = x - m[0] / m[2] + y - m[1] / m[2];
                        tone = diag < -1.5 ? 1 : diag < 2.5 ? 2 : 3;
                    } else {
                        tone = dot >= 3 ? 0 : dot > 0 ? 1 : dot > -3 ? 3 : 4;
                    }
                    rgb = tones(s, ch)[tone];
                } else if (ch >= '1' && ch <= '5') {
                    rgb = tones(s, ch)[ch - '1'];
                } else if ("qstuv".indexOf(ch) >= 0) {
                    rgb = tones(s, ch)["qstuv".indexOf(ch)];
                } else if (ch != '.') {
                    rgb = ComponentSprites.color(ch, null, false);
                } else {
                    rgb = -1;
                    for (int[] d : new int[][]{{0, -1}, {-1, 0}, {1, 0}, {0, 1}}) {
                        char o = at(c, x + d[0], y + d[1]);
                        if (o != '.') {
                            int edge = edge(s, o);
                            rgb = rgb == -1 || FocusSprites.luma(edge) < FocusSprites.luma(rgb) ? edge : rgb;
                        }
                    }
                    if (rgb == -1) {
                        continue;
                    }
                }
                img.setRGB(x, y, 0xFF000000 | rgb);
            }
        }
        return img;
    }

    static int edge(Sprite s, char ch) {
        int[] own = tones(s, ch);
        return own != null ? own[5] : "WMmnRr".indexOf(ch) >= 0 ? FocusSprites.CRYSTALS.get("node")[5]
                : "CcD".indexOf(ch) >= 0 ? 0x4A0A0E : ComponentSprites.GUN[3];
    }

    public static void main(String[] args) throws IOException {
        Path assets = Path.of(args.length > 0 ? args[0] : "core/src/main/resources/assets/adept_core");
        Map<String, Sprite> sprites = load(Path.of("tools/sprites/items.txt"));
        Map<String, BufferedImage> all = new LinkedHashMap<>();
        int written = 0;
        for (List<String> ids : GROUPS.values()) {
            for (String id : ids) {
                if (!sprites.containsKey(id)) {
                    // Компоненты пишет ComponentSprites; здесь они только образец стиля для сравнения.
                    all.put(id, ImageIO.read(assets.resolve("textures/item/component/" + id + ".png").toFile()));
                    continue;
                }
                BufferedImage img = render(sprites.get(id));
                all.put(id, img);
                ImageIO.write(img, "png", assets.resolve("textures/item/" + id + ".png").toFile());
                Files.writeString(assets.resolve("models/item/" + id + ".json"), FocusSprites.GENERATED.formatted(id), StandardCharsets.UTF_8);
                written++;
            }
        }
        check(assets, all);
        if (args.length > 1) {
            ImageIO.write(sheet(assets, all), "png", Path.of(args[1]).toFile());
        }
        System.out.println("Спрайтов и моделей: " + written);
    }

    /** Силуэты разных предметов не должны совпадать ни между собой, ни с компонентами и фокусами. */
    static void check(Path assets, Map<String, BufferedImage> all) throws IOException {
        Map<String, BufferedImage> known = new LinkedHashMap<>(all);
        for (String dir : List.of("component", "focus")) {
            try (var files = Files.list(assets.resolve("textures/item/" + dir))) {
                for (Path p : files.sorted().toList()) {
                    String name = p.getFileName().toString().replace(".png", "");
                    if (dir.equals("component") ? name.contains("_1") : name.endsWith("_quartz")) {
                        known.putIfAbsent(name, ImageIO.read(p.toFile()));
                    }
                }
            }
        }
        List<String> ids = List.copyOf(known.keySet());
        for (String a : all.keySet()) {
            for (String b : ids.subList(ids.indexOf(a) + 1, ids.size())) {
                double same = FocusSprites.same(known.get(a), known.get(b));
                boolean family = a.substring(a.lastIndexOf('_') + 1).equals(b.substring(b.lastIndexOf('_') + 1))
                        && FocusSprites.METALS.keySet().stream().anyMatch(a::startsWith) || a.contains("_") && b.startsWith(a.replaceAll("_[1-3].*", "_"));
                if (same > 0.9 && !family) {
                    System.out.printf("  похожие силуэты: %s и %s (%.2f)%n", a, b, same);
                }
            }
        }
        EXTRA.forEach((id, m) -> {
            if (FocusSprites.contrast(m[5], 0x8B8B8B) < 3) {
                System.out.println("  контур не держит 3:1 на слоте: " + id);
            }
        });
    }

    static BufferedImage sheet(Path assets, Map<String, BufferedImage> all) throws IOException {
        String lang = Files.readString(assets.resolve("lang/ru_ru.json"), StandardCharsets.UTF_8);
        int cell = 112, left = 150, row = cell + 36, cols = 6;
        int w = left + cols * (cell + 24) + 16, h = 12 + GROUPS.size() * row + 130;
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(new Color(0xC6C6C6));
        g.fillRect(0, 0, w, h);
        int y = 12;
        for (Map.Entry<String, List<String>> e : GROUPS.entrySet()) {
            g.setColor(new Color(0x26262B));
            g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 14));
            g.drawString(e.getKey(), 12, y + cell / 2);
            g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 11));
            for (int i = 0; i < e.getValue().size(); i++) {
                String id = e.getValue().get(i);
                int x = left + i * (cell + 24);
                FocusSprites.slot(g, all.get(id), x, y, cell, 6);
                g.setColor(new Color(0x26262B));
                Matcher m = Pattern.compile("\"item\\.adept_core\\." + id + "\": \"([^\"]*)\"").matcher(lang);
                String name = m.find() ? m.group(1) : id;
                name = name.replace("Пластина брони: ", "").replace("Лёгкий экзокостюм: ", "Экзо: ").replace(" для душ", "");
                // Длинное название — в две строки, чтобы не заходило на соседа.
                int cut = g.getFontMetrics().stringWidth(name) > cell + 18 ? name.lastIndexOf(' ') : -1;
                g.drawString(cut < 0 ? name : name.substring(0, cut), x, y + cell + 12);
                if (cut > 0) {
                    g.drawString(name.substring(cut + 1), x, y + cell + 25);
                }
            }
            y += row;
        }
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 14));
        g.drawString("В слоте, ×2", 12, y + 24);
        int i = 0, per = (w - left - 16) / 38;
        for (BufferedImage img : all.values()) {
            FocusSprites.slot(g, img, left + i % per * 38, y + i / per * 38, 38, 2);
            i++;
        }
        g.dispose();
        return out;
    }
}
