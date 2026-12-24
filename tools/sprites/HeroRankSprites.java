import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.file.Path;

/**
 * Знак ранга героя: стальной наплечник и тёмная пластина с золотыми заклёпками под ним, в языке компонентов. Развёртка брони
 * 64×32, занята только правая рука (UV 40,16), её рисует HeroRankLayer поверх скина.
 * Ранг читается по числу заклёпок (1, 2, 3) и по длине пластины; у мастера сверху на плече золотая накладка.
 * Пластина тёмная: золото видно и на золотых доспехах. Сталь — GUN и steel из ComponentSprites, золото — FocusSprites.
 *
 * Запуск из корня репозитория (Java 22+):
 *   java tools/sprites/HeroRankSprites.java core/src/main/resources/assets/adept_core [лист.png]
 */
public class HeroRankSprites {
    static final String[] RANKS = {"apprentice", "veteran", "master"};
    static final String[] NAMES = {"Ученик", "Ветеран", "Мастер"};
    static final int[] STEEL = ComponentSprites.MATERIALS.get("steel"), GOLD = FocusSprites.METALS.get("gold"), GUN = ComponentSprites.GUN;

    static void px(BufferedImage t, int x, int y, int rgb) {
        t.setRGB(40 + x, 20 + y, 0xFF000000 | rgb);
    }

    static BufferedImage texture(int rank) {
        BufferedImage t = new BufferedImage(64, 32, BufferedImage.TYPE_INT_ARGB);
        for (int x = 0; x < 16; x++) {
            int col = x % 4;
            // Стороны по кругу развёртки: внешняя, перед, внутренняя, спина. Пластина — на всех, кроме внутренней.
            boolean inner = x / 4 == 2;
            // Наплечник: строки 0–2, снизу тёмная кромка.
            px(t, x, 0, STEEL[col == 3 ? 1 : 0]);
            px(t, x, 1, STEEL[col == 3 ? 3 : 2]);
            px(t, x, 2, STEEL[5]);
            if (inner) {
                continue;
            }
            // Заклёпка: золотой квадрат 2×2 посередине тёмной пластины, между ними тёмная линия.
            for (int r = 0; r < rank; r++) {
                int y = 3 + r * 3;
                boolean edge = col == 0 || col == 3;
                px(t, x, y, edge ? GUN[col == 0 ? 1 : 2] : GOLD[col - 1]);
                px(t, x, y + 1, edge ? GUN[col == 0 ? 1 : 2] : GOLD[col + 1]);
                px(t, x, y + 2, GUN[3]);
            }
        }
        // Плечо сверху: стальная крышка с контуром, у мастера с золотой накладкой.
        for (int y = 0; y < 4; y++) {
            for (int x = 0; x < 4; x++) {
                boolean mid = x > 0 && x < 3 && y > 0 && y < 3;
                t.setRGB(44 + x, 16 + y, 0xFF000000 | (mid ? rank == 3 ? GOLD[x] : STEEL[1] : STEEL[2]));
            }
        }
        return t;
    }

    public static void main(String[] args) throws IOException {
        File dir = Path.of(args[0], "textures/entity/hero").toFile();
        BufferedImage[] tex = new BufferedImage[3];
        for (int i = 0; i < 3; i++) {
            tex[i] = texture(i + 1);
            ImageIO.write(tex[i], "png", new File(dir, "rank_" + RANKS[i] + ".png"));
        }
        if (args.length > 1) {
            ImageIO.write(sheet(dir, tex), "png", new File(args[1]));
        }
        System.out.println("Знаков ранга: 3");
    }

    /** Строки — ранги; в строке герои спереди и со стороны правой руки, справа развёртка руки ×12. */
    static BufferedImage sheet(File dir, BufferedImage[] tex) throws IOException {
        String[] skins = {"warrior_1", "commander_1", "mage_1", "tracker_2", "healer_3"};
        int k = 6, row = 32 * k + 40, step = 16 * k + 22, side = 8 * k + 24, left = 96;
        int unfold = left + skins.length * (step + side) + 10;
        BufferedImage out = new BufferedImage(unfold + 16 * 12 + 20, 3 * row + 10, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(new Color(0x6E8F5A));
        g.fillRect(0, 0, out.getWidth(), out.getHeight());
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 14));
        for (int r = 0; r < 3; r++) {
            int y = 20 + r * row;
            g.setColor(Color.WHITE);
            g.drawString(NAMES[r], 12, y + 100);
            for (int i = 0; i < skins.length; i++) {
                BufferedImage s = ImageIO.read(new File(dir, skins[i] + ".png"));
                int x = left + i * (step + side);
                for (int o = 0; o < 2; o++) {
                    HeroSheet.part(g, s, 8 + 32 * o, 8, 8, 8, x + 4 * k, y, k);
                    HeroSheet.part(g, s, 20, 20 + 16 * o, 8, 12, x + 4 * k, y + 8 * k, k);
                    HeroSheet.part(g, s, 44, 20 + 16 * o, 4, 12, x, y + 8 * k, k);
                    HeroSheet.part(g, s, o == 0 ? 36 : 52, 52, 4, 12, x + 12 * k, y + 8 * k, k);
                    HeroSheet.part(g, s, 4, 20 + 16 * o, 4, 12, x + 4 * k, y + 20 * k, k);
                    HeroSheet.part(g, s, o == 0 ? 20 : 4, 52, 4, 12, x + 8 * k, y + 20 * k, k);
                    int sx = x + step;
                    HeroSheet.part(g, s, 32 * o, 8, 8, 8, sx, y, k);
                    HeroSheet.part(g, s, 40, 20 + 16 * o, 4, 12, sx + 2 * k, y + 8 * k, k);
                    HeroSheet.part(g, s, 0, 20 + 16 * o, 4, 12, sx + 2 * k, y + 20 * k, k);
                }
                // Слой раздут на 1,15 пикселя модели, как в HeroRankLayer.
                puffed(g, tex[r], 44, x, y + 8 * k, k);
                puffed(g, tex[r], 40, x + step + 2 * k, y + 8 * k, k);
            }
            g.drawImage(tex[r], unfold, y, unfold + 16 * 12, y + 16 * 12, 40, 16, 56, 32, null);
        }
        g.dispose();
        return out;
    }

    static void puffed(Graphics2D g, BufferedImage t, int u, int x, int y, int k) {
        int d = Math.round(1.15f * k);
        g.drawImage(t, x - d, y - d, x + 4 * k + d, y + 12 * k + d, u, 20, u + 4, 32, null);
    }
}
