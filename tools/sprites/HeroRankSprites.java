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
 * Знак ранга героя: повязка на правом плече и золотые кольца под ней. Развёртка брони 64×32, занята только правая
 * рука (UV 40,16), её рисует HeroRankLayer поверх скина.
 * Ранг читается по числу колец (1, 2, 3) и по форме повязки: у ученика голая ткань, у ветерана
 * золотая бляха, у мастера ткань с бляхой закрывает и плечо сверху. Под каждым кольцом тёмная линия: кольцо видно
 * и на золотых доспехах. Цвета — бордовая ткань из ItemSprites (как знамя отряда) и золото из FocusSprites.
 *
 * Запуск из корня репозитория (Java 22+):
 *   java tools/sprites/HeroRankSprites.java core/src/main/resources/assets/adept_core [лист.png]
 */
public class HeroRankSprites {
    static final String[] RANKS = {"apprentice", "veteran", "master"};
    static final String[] NAMES = {"Ученик", "Ветеран", "Мастер"};
    static final int[] CLOTH = ItemSprites.EXTRA.get("burgundy"), GOLD = FocusSprites.METALS.get("gold");
    /** Стороны руки по кругу развёртки: внешняя, перед, внутренняя, спина — сдвиг тона (свет сверху-спереди). */
    static final int[] SIDE = {0, 0, 1, 1};

    static void px(BufferedImage t, int x, int y, int rgb) {
        t.setRGB(40 + x, 20 + y, 0xFF000000 | rgb);
    }

    static BufferedImage texture(int rank) {
        BufferedImage t = new BufferedImage(64, 32, BufferedImage.TYPE_INT_ARGB);
        for (int x = 0; x < 16; x++) {
            int s = SIDE[x / 4], edge = x % 4 == 0 ? 0 : 1;
            // Повязка: строки 0–2, нижняя — тёмный подгиб. Золота по краю нет: оно читалось бы как лишнее кольцо.
            for (int y = 0; y < 3; y++) {
                px(t, x, y, y == 2 ? CLOTH[4] : CLOTH[Math.min(3, 1 + s + (x % 4 == 3 ? 1 : 0))]);
            }
            // Кольца: строка золота, тёмная линия под ней и просвет, в котором видна рука.
            for (int r = 0; r < rank; r++) {
                px(t, x, 4 + r * 3, GOLD[(edge == 0 ? 0 : 1) + s]);
                px(t, x, 5 + r * 3, GOLD[5]);
            }
        }
        if (rank >= 2) {
            // Бляха 2×2 на внешней стороне и спереди.
            for (int side = 0; side < 2; side++) {
                px(t, side * 4 + 1, 0, GOLD[0]);
                px(t, side * 4 + 2, 0, GOLD[1]);
                px(t, side * 4 + 1, 1, GOLD[2]);
                px(t, side * 4 + 2, 1, GOLD[3]);
            }
        }
        if (rank == 3) {
            // Плечо сверху закрыто тканью, посередине такая же бляха.
            for (int y = 0; y < 4; y++) {
                for (int x = 0; x < 4; x++) {
                    boolean stud = x > 0 && x < 3 && y > 0 && y < 3;
                    t.setRGB(44 + x, 16 + y, 0xFF000000 | (stud ? GOLD[x + y - 2] : CLOTH[1]));
                }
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
