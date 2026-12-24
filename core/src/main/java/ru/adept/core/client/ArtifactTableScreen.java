package ru.adept.core.client;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import ru.adept.core.artifact.StepTexts;
import ru.adept.core.config.BalanceConfig;
import ru.adept.core.table.ArtifactTableMenu;
import ru.adept.core.table.CostList;
import ru.adept.core.table.TableActions;

/**
 * Экран стола артефактов (срез 1, без 3D-превью): выбор пары, грубые компоненты,
 * прототип клинка и ступень «Кромка I». Цвета — палитра интерфейсов из «Артефактов».
 */
public class ArtifactTableScreen extends AbstractContainerScreen<ArtifactTableMenu> {
    private static final int BG = 0xF01A1720;
    private static final int FRAME = 0xFFB08D57;      // латунь
    private static final int MANA = 0xFF3D6BFF;       // мана — синий
    private static final int TEXT = 0xFFE8E0D0;
    private static final int MUTED = 0xFF9A9080;

    /** Вкладки: 0 — ближний бой, 1 — броня, 2 — дальний бой, 3 — одиночные артефакты (срез 3). */
    private int tab;
    private int shownState = -1;
    /** Выбранный, но ещё не подтверждённый вариант пары: -1 — нет. */
    private int pendingChoice = -1;
    /** Поворот превью мышью, общий для обеих карточек. */
    private float userSpin;
    private boolean spinning;
    /** Перестроить кнопки на следующем тике (не внутри обработчика нажатия). */
    private boolean dirty;

    public ArtifactTableScreen(ArtifactTableMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = 280;
        this.imageHeight = 180;
    }

    /** Открыть окно на вкладке с уже отмеченным вариантом (сцена показа выбора пары). */
    ArtifactTableScreen preselect(int tab, int button) {
        this.tab = tab;
        this.pendingChoice = button;
        return this;
    }

    // ---- выбор пары: две карточки с 3D-превью ----

    /** Вариант пары: ключ текстов, кнопка меню, предмет и ракурс модели ({@code null} — модели нет, вращается значок). */
    private record Variant(String key, int button, ItemStack stack, GaussUpgradeScreen.Subject subject) {
    }

    /** Варианты вкладки слева направо. */
    private Variant[] variants() {
        return switch (tab) {
            case 1 -> new Variant[]{
                    new Variant("heavy", ArtifactTableMenu.BTN_CHOOSE_HEAVY, GaussUpgradeScreen.Subject.HEAVY.item().get(), GaussUpgradeScreen.Subject.HEAVY),
                    new Variant("light", ArtifactTableMenu.BTN_CHOOSE_LIGHT, new ItemStack(ru.adept.core.registry.ModItems.LIGHT_CHESTPLATE.get()), null)};
            case 2 -> new Variant[]{
                    new Variant("gauss", ArtifactTableMenu.BTN_CHOOSE_GAUSS, GaussUpgradeScreen.Subject.GAUSS.item().get(), GaussUpgradeScreen.Subject.GAUSS),
                    new Variant("rail", ArtifactTableMenu.BTN_CHOOSE_RAIL, GaussUpgradeScreen.Subject.RAIL.item().get(), GaussUpgradeScreen.Subject.RAIL)};
            default -> new Variant[]{
                    new Variant("blade", ArtifactTableMenu.BTN_CHOOSE_BLADE, GaussUpgradeScreen.Subject.BLADE.item().get(), GaussUpgradeScreen.Subject.BLADE),
                    // Молота в коде ещё нет: на его месте ванильная булава.
                    new Variant("hammer", ArtifactTableMenu.BTN_CHOOSE_HAMMER, new ItemStack(net.minecraft.world.item.Items.MACE), null)};
        };
    }

    private boolean choosing() {
        return tab != 3 && choice() == 0;
    }

    /** Карточка превью: x, y, ширина, высота на экране. */
    private int[] card(int index) {
        return new int[]{leftPos + 10 + index * 134, topPos + 40, 126, 62};
    }

    private int cardAt(double mx, double my) {
        if (choosing()) {
            for (int i = 0; i < 2; i++) {
                int[] c = card(i);
                if (mx >= c[0] && mx < c[0] + c[2] && my >= c[1] && my < c[1] + c[3] + 18) {
                    return i;
                }
            }
        }
        return -1;
    }

    private void initChoice() {
        Variant[] variants = variants();
        for (int i = 0; i < variants.length; i++) {
            Variant v = variants[i];
            int[] c = card(i);
            // Выбранный вариант отмечен и стрелкой в названии, и рамкой карточки.
            MutableComponent name = Component.translatable("adept_core.table." + v.key());
            addRenderableWidget(Button.builder(pendingChoice == v.button() ? Component.literal("▶ ").append(name).withStyle(ChatFormatting.GOLD) : name,
                    b -> {
                        pendingChoice = v.button();
                        dirty = true;
                    }).bounds(c[0], c[1] + c[3] + 2, c[2], 16).build());
        }
        boolean picked = pendingChoice >= 0;
        Button confirm = Button.builder(picked ? Component.translatable("adept_core.table.confirm").withStyle(ChatFormatting.GOLD)
                        : Component.translatable("adept_core.table.choose.first"),
                b -> {
                    press(pendingChoice);
                    pendingChoice = -1;
                    dirty = true;
                }).bounds(leftPos + 150, topPos + 160, 120, 16).build();
        confirm.active = picked;
        addRenderableWidget(confirm);
    }

    private void drawCards(GuiGraphics g, int mouseX, int mouseY) {
        Variant[] variants = variants();
        int hovered = cardAt(mouseX, mouseY);
        float seconds = (net.minecraft.Util.getMillis() % 3_600_000L) / 1000f;
        for (int i = 0; i < variants.length; i++) {
            int[] c = card(i);
            boolean picked = pendingChoice == variants[i].button();
            g.fill(c[0], c[1], c[0] + c[2], c[1] + c[3], 0xFF0F0D14);
            g.renderOutline(c[0], c[1], c[2], c[3], picked ? 0xFFF2C94C : i == hovered ? TEXT : 0x80B08D57);
            drawModel(g, c, variants[i], seconds * 30f + userSpin);
        }
    }

    /** Модель (или значок-заглушка) в карточке, вращается вокруг вертикальной оси. */
    private void drawModel(GuiGraphics g, int[] c, Variant v, float angle) {
        if (minecraft == null) {
            return;
        }
        com.mojang.blaze3d.vertex.PoseStack pose = g.pose();
        g.enableScissor(c[0] + 1, c[1] + 1, c[0] + c[2] - 1, c[1] + c[3] - 1);
        pose.pushPose();
        pose.translate(c[0] + c[2] / 2f, c[1] + c[3] / 2f, 150f);
        GaussUpgradeScreen.Subject s = v.subject();
        float zoom = s == null ? c[3] * 0.72f : Math.min(c[2] / s.spanX(), c[3] / s.spanY()) * 0.95f;
        pose.scale(zoom, zoom, -zoom);
        pose.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(180f));
        pose.mulPose(com.mojang.math.Axis.XP.rotationDegrees(12f));
        if (s != null && s.roll() != 0f) {
            pose.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(s.roll()));
        }
        pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees((s == null ? 0f : s.whole()[4]) + angle));
        if (s != null) {
            pose.translate(-s.whole()[0] / 16f, -s.whole()[1] / 16f - 0.01f, -s.whole()[2] / 16f);
        }
        com.mojang.blaze3d.platform.Lighting.setupForEntityInInventory();
        minecraft.getItemRenderer().renderStatic(v.stack(), net.minecraft.world.item.ItemDisplayContext.NONE, 0xF000F0,
                net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY, pose, g.bufferSource(), minecraft.level, 0);
        g.flush();
        com.mojang.blaze3d.platform.Lighting.setupFor3DItems();
        pose.popPose();
        g.disableScissor();
    }

    /** Подсказка, описание варианта под курсором (или выбранного) и предупреждение, что выбор навсегда. */
    private void drawChoiceText(GuiGraphics g, int mouseX, int mouseY) {
        g.drawWordWrap(font, Component.translatable("adept_core.table.choose.hint." + tab), 10, 21, 260, MUTED);
        Variant[] variants = variants();
        int shown = cardAt(mouseX, mouseY);
        for (int i = 0; shown < 0 && i < variants.length; i++) {
            if (pendingChoice == variants[i].button()) {
                shown = i;
            }
        }
        Component text = shown < 0 ? Component.translatable("adept_core.table.choose.preview")
                : Component.translatable("adept_core.table." + variants[shown].key() + ".desc");
        var lines = font.split(text, 260);
        for (int i = 0; i < Math.min(4, lines.size()); i++) {
            g.drawString(font, lines.get(i), 10, 123 + i * 9, shown < 0 ? MUTED : TEXT, false);
        }
        g.drawString(font, Component.translatable("adept_core.table.choose.warning"), 10, 164, 0xFFFF8060, false);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        // Карточка раньше super: окно контейнера считает обработанным любой клик. Кнопка с названием — под моделью, её не трогаем.
        int card = button == 0 ? cardAt(mx, my) : -1;
        if (card < 0 || my >= card(card)[1] + card(card)[3]) {
            return super.mouseClicked(mx, my, button);
        }
        spinning = true;
        pendingChoice = variants()[card].button();
        dirty = true;
        return true;
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (spinning && choosing()) {
            userSpin += (float) dx * 1.5f;
            return true;
        }
        return super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        spinning = false;
        return super.mouseReleased(mx, my, button);
    }

    /** Описание вкладки: выбор, собран ли прототип, ступень, кнопки и ключи текстов. */
    private record Tab(String first, String second, int choiceFirst, int choiceSecond, int prototype, int step,
                       String stepKey, String prototypeCost, String stepCost, String later) {
    }

    private Tab tabInfo() {
        if (tab == 2 && menu.rangedChoice.get() == 2) {
            return new Tab("gauss", "rail", ArtifactTableMenu.BTN_CHOOSE_GAUSS, ArtifactTableMenu.BTN_CHOOSE_RAIL,
                    ArtifactTableMenu.BTN_RAIL_PROTOTYPE, ArtifactTableMenu.BTN_RAIL_PIERCE, TableActions.RAIL_PIERCE,
                    ru.adept.core.config.RuneConfig.TABLE_RAIL_PROTOTYPE.get(), ru.adept.core.config.RuneConfig.TABLE_RAIL_PIERCE_1.get(), "rail");
        }
        if (tab == 1 && menu.armorChoice.get() == 1) {
            return new Tab("light", "heavy", ArtifactTableMenu.BTN_CHOOSE_LIGHT, ArtifactTableMenu.BTN_CHOOSE_HEAVY,
                    ArtifactTableMenu.BTN_LIGHT_PROTOTYPE, ArtifactTableMenu.BTN_LIGHT_CAPACITY, TableActions.LIGHT_CAPACITY,
                    ru.adept.core.config.FocusConfig.TABLE_LIGHT_PROTOTYPE.get(), ru.adept.core.config.FocusConfig.TABLE_LIGHT_CAPACITY_1.get(), "light");
        }
        return switch (tab) {
            case 1 -> new Tab("light", "heavy", ArtifactTableMenu.BTN_CHOOSE_LIGHT, ArtifactTableMenu.BTN_CHOOSE_HEAVY,
                    ArtifactTableMenu.BTN_HEAVY_PROTOTYPE, ArtifactTableMenu.BTN_HEAVY_BASTION, TableActions.HEAVY_BASTION,
                    BalanceConfig.TABLE_HEAVY_PROTOTYPE.get(), BalanceConfig.TABLE_HEAVY_BASTION_1.get(), "light");
            case 2 -> new Tab("gauss", "rail", ArtifactTableMenu.BTN_CHOOSE_GAUSS, ArtifactTableMenu.BTN_CHOOSE_RAIL,
                    ArtifactTableMenu.BTN_GAUSS_PROTOTYPE, ArtifactTableMenu.BTN_GAUSS_TEMPO, TableActions.GAUSS_TEMPO,
                    BalanceConfig.TABLE_GAUSS_PROTOTYPE.get(), BalanceConfig.TABLE_GAUSS_TEMPO_1.get(), "rail");
            default -> new Tab("blade", "hammer", ArtifactTableMenu.BTN_CHOOSE_BLADE, ArtifactTableMenu.BTN_CHOOSE_HAMMER,
                    ArtifactTableMenu.BTN_BLADE_PROTOTYPE, ArtifactTableMenu.BTN_BLADE_EDGE, TableActions.BLADE_EDGE,
                    BalanceConfig.TABLE_BLADE_PROTOTYPE.get(), BalanceConfig.TABLE_BLADE_EDGE_1.get(), "hammer");
        };
    }

    /** Выбор вкладки: 0 — нет, 1 — первый вариант (с прототипом в срезе), 2 — второй (позже). */
    private int choice() {
        return switch (tab) {
            case 1 -> menu.armorChoice.get() == 2 ? 1 : menu.armorChoice.get() == 1 ? 2 : 0;
            case 2 -> menu.rangedChoice.get();
            default -> menu.choice.get();
        };
    }

    /** У выбранного варианта вкладки есть прототип в срезе (броня — оба варианта, остальное — первый). */
    private boolean hasPrototype() {
        return choice() == 1 || (tab != 0 && choice() == 2);
    }

    private int built() {
        return switch (tab) {
            case 1 -> menu.armorChoice.get() == 1 ? menu.lightBuilt.get() : menu.heavyBuilt.get();
            case 2 -> menu.rangedChoice.get() == 2 ? menu.railBuilt.get() : menu.gaussBuilt.get();
            default -> menu.bladeBuilt.get();
        };
    }

    private int stepDone() {
        return switch (tab) {
            case 1 -> menu.armorChoice.get() == 1 ? menu.lightCapacity.get() : menu.heavyBastion.get();
            case 2 -> menu.rangedChoice.get() == 2 ? menu.railPierce.get() : menu.gaussTempo.get();
            default -> menu.bladeEdge.get();
        };
    }

    private int state() {
        if (tab == 3) {
            return 3000 + menu.carverPrecision.get() * 500 + menu.accumulatorBuilt.get() * 100 + menu.accumulatorCapacity.get() * 10
                    + menu.cauldronBuilt.get() * 5 + menu.cauldronYield.get() + 7;
        }
        return tab * 1000 + choice() * 100 + built() * 10 + stepDone();
    }

    @Override
    protected void init() {
        super.init();
        shownState = state();
        String[] tabs = {"melee", "armor", "ranged", "singles"};
        for (int i = 0; i < tabs.length; i++) {
            int index = i;
            Button t = Button.builder(Component.translatable("adept_core.table.tab." + tabs[i]), b -> {
                tab = index;
                pendingChoice = -1;
                dirty = true;
            }).bounds(leftPos + 96 + i * 44, topPos + 4, 42, 12).build();
            t.active = tab != i;
            addRenderableWidget(t);
        }
        if (tab == 3) {
            initSingles(leftPos + 10, topPos + 26);
            return;
        }
        if (choice() == 0) {
            initChoice();
            return;
        }
        Tab info = tabInfo();
        int x = leftPos + 10;
        int y = topPos + 26;
        // Грубые компоненты — всегда доступны после выбора пары.
        for (int i = 0; i < TableActions.CRUDE.size(); i++) {
            TableActions.Craft craft = TableActions.CRUDE.get(i);
            int id = ArtifactTableMenu.BTN_CRUDE_FIRST + i;
            Button button = Button.builder(new ItemStack(craft.output().get()).getHoverName(), b -> press(id))
                    .bounds(x + (i % 2) * 112, y + 12 + (i / 2) * 22, 108, 20)
                    .tooltip(Tooltip.create(costText(craft.costList()))).build();
            addRenderableWidget(button);
        }
        addRenderableWidget(Button.builder(Component.translatable("item.adept_core.resonator"),
                        b -> press(ArtifactTableMenu.BTN_RESONATOR))
                .bounds(x, y + 56, 72, 18)
                .tooltip(Tooltip.create(costText(CostList.parse(BalanceConfig.TABLE_RESONATOR.get())))).build());
        addRenderableWidget(Button.builder(Component.translatable("item.adept_core.key"),
                        b -> press(ArtifactTableMenu.BTN_KEY))
                .bounds(x + 148, y + 56, 72, 18)
                .tooltip(Tooltip.create(costText(CostList.parse(BalanceConfig.TABLE_KEY.get())))).build());
        addRenderableWidget(Button.builder(Component.translatable("item.adept_core.camp"),
                        b -> press(ArtifactTableMenu.BTN_CAMP))
                .bounds(x + 74, y + 56, 72, 18)
                .tooltip(Tooltip.create(costText(CostList.parse(BalanceConfig.TABLE_CAMP.get())))).build());
        if (hasPrototype()) {
            String variant = tab == 1 ? (menu.armorChoice.get() == 1 ? "light" : "heavy")
                    : tab == 2 ? (menu.rangedChoice.get() == 2 ? "rail" : "gauss") : info.first();
            addRenderableWidget(Button.builder(Component.translatable(built() > 0
                            ? "adept_core.table." + variant + ".rebuild" : "adept_core.table." + variant + ".build"),
                            b -> press(info.prototype()))
                    .bounds(x, y + 78, 220, 20)
                    .tooltip(Tooltip.create(costText(CostList.parse(info.prototypeCost())))).build());
            Button step = Button.builder(Component.translatable("adept_core.table.open",
                            StepTexts.find(info.stepKey(), 1).map(StepTexts.Step::name).orElse(Component.empty())),
                            b -> press(info.step()))
                    .bounds(x, y + 120, 220, 20)
                    .tooltip(Tooltip.create(StepTexts.find(info.stepKey(), 1)
                            .map(st -> StepTexts.tooltip(st).append(Component.literal("\n\n")))
                            .orElse(Component.empty())
                            .append(costText(CostList.parse(info.stepCost()))))).build();
            step.active = built() > 0 && stepDone() == 0;
            addRenderableWidget(step);
            // Гаусс-пушка, рельса, энергоклинок и тяжёлая броня прокачиваются по сегментам в мастерской с 3D-проекцией.
            boolean workshop = tab == 0 || (tab == 1 && menu.armorChoice.get() == 2) || tab == 2;
            if (workshop) {
                step.visible = false;
                boolean rail = tab == 2 && menu.rangedChoice.get() == 2;
                GaussUpgradeScreen.Subject subject = rail ? GaussUpgradeScreen.Subject.RAIL : tab == 2 ? GaussUpgradeScreen.Subject.GAUSS
                        : tab == 0 ? GaussUpgradeScreen.Subject.BLADE : GaussUpgradeScreen.Subject.HEAVY;
                java.util.function.IntSupplier look = rail ? menu::railLook : tab == 2 ? menu::gaussLook : tab == 0 ? menu::bladeLook : menu::heavyLook;
                Button upgrades = Button.builder(Component.translatable("adept_core.gauss_table.open"),
                                b -> minecraft.setScreen(new GaussUpgradeScreen(subject, this, look, this::press)))
                        .bounds(x, y + 120, 220, 20)
                        .tooltip(Tooltip.create(Component.translatable("adept_core.gauss_table.open.desc"))).build();
                upgrades.active = built() > 0;
                addRenderableWidget(upgrades);
            }
        }
    }

    /** Строка одиночного артефакта: сборка и первая ступень. */
    private record Single(String id, int build, int step, String stepKey, String buildCost, String stepCost, int built, int stepDone) {
    }

    private Single[] singles() {
        return new Single[]{
                new Single("accumulator", ArtifactTableMenu.BTN_ACCUMULATOR, ArtifactTableMenu.BTN_ACCUMULATOR_CAPACITY,
                        TableActions.ACCUMULATOR_CAPACITY, ru.adept.core.config.ManaConfig.TABLE_ACCUMULATOR.get(),
                        ru.adept.core.config.ManaConfig.TABLE_ACCUMULATOR_CAPACITY_1.get(),
                        menu.accumulatorBuilt.get(), menu.accumulatorCapacity.get()),
                new Single("soul_cauldron", ArtifactTableMenu.BTN_CAULDRON, ArtifactTableMenu.BTN_CAULDRON_YIELD,
                        TableActions.CAULDRON_YIELD, ru.adept.core.config.ManaConfig.TABLE_CAULDRON.get(),
                        ru.adept.core.config.ManaConfig.TABLE_CAULDRON_YIELD_1.get(),
                        menu.cauldronBuilt.get(), menu.cauldronYield.get()),
                new Single("rune_carver", -1, ArtifactTableMenu.BTN_CARVER_PRECISION,
                        TableActions.CARVER_PRECISION, "", ru.adept.core.config.RuneConfig.TABLE_CARVER_PRECISION_1.get(),
                        1, menu.carverPrecision.get())};
    }

    private void initSingles(int x, int y) {
        Single[] rows = singles();
        for (int i = 0; i < rows.length; i++) {
            Single s = rows[i];
            int rowY = y + 30 + i * 34;
            if (s.build() < 0) {
                // Машина базы строится на верстаке, здесь только её ступени: кнопка выключена, причина — в подсказке.
                Button machine = Button.builder(Component.translatable("block.adept_core." + s.id()), b -> { })
                        .bounds(x, rowY, 118, 20)
                        .tooltip(Tooltip.create(Component.translatable("adept_core.table." + s.id() + ".desc"))).build();
                machine.active = false;
                addRenderableWidget(machine);
            } else {
                addRenderableWidget(Button.builder(Component.translatable("item.adept_core." + s.id()), b -> press(s.build()))
                        .bounds(x, rowY, 118, 20)
                        .tooltip(Tooltip.create(Component.translatable("adept_core.table." + s.id() + ".desc")
                                .append(Component.literal("\n\n")).append(costText(CostList.parse(s.buildCost()))))).build());
            }
            Button step = Button.builder(Component.translatable("adept_core.table.open",
                            StepTexts.find(s.stepKey(), 1).map(StepTexts.Step::name).orElse(Component.empty())),
                            b -> press(s.step()))
                    .bounds(x + 124, rowY, 136, 20)
                    .tooltip(Tooltip.create(StepTexts.find(s.stepKey(), 1)
                            .map(st -> StepTexts.tooltip(st).append(Component.literal("\n\n")))
                            .orElse(Component.empty())
                            .append(costText(CostList.parse(s.stepCost()))))).build();
            step.active = s.built() > 0 && s.stepDone() == 0;
            addRenderableWidget(step);
        }
    }

    private void press(int id) {
        if (minecraft != null && minecraft.gameMode != null) {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id);
        }
    }

    private static Component costText(CostList cost) {
        MutableComponent text = Component.translatable("adept_core.table.cost").withStyle(ChatFormatting.GOLD);
        for (ItemStack stack : cost.items()) {
            text.append(Component.literal("\n" + stack.getCount() + " × ").withStyle(ChatFormatting.GRAY))
                    .append(stack.getHoverName());
        }
        return text;
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        if (dirty || state() != shownState) {
            dirty = false;
            rebuildWidgets();
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        g.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, BG);
        g.renderOutline(leftPos, topPos, imageWidth, imageHeight, FRAME);
        g.renderOutline(leftPos + 2, topPos + 2, imageWidth - 4, imageHeight - 4, 0x80B08D57);
        g.fill(leftPos + 10, topPos + 18, leftPos + imageWidth - 10, topPos + 19, MANA);
        if (choosing()) {
            drawCards(g, mouseX, mouseY);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        g.drawString(font, title, 10, 7, TEXT, false);
        if (tab == 3) {
            g.drawWordWrap(font, Component.translatable("adept_core.table.singles.hint"), 10, 26, 260, MUTED);
            Single[] rows = singles();
            for (int i = 0; i < rows.length; i++) {
                if (rows[i].stepDone() > 0) {
                    g.drawString(font, Component.translatable("adept_core.table.done"), 134, 78 + i * 34, 0xFF60D060, false);
                }
            }
            drawResult(g);
            return;
        }
        if (choosing()) {
            drawChoiceText(g, mouseX, mouseY);
            return;
        }
        Tab info = tabInfo();
        g.drawString(font, Component.translatable("adept_core.table.components"), 10, 26, MUTED, false);
        if (hasPrototype()) {
            MutableComponent label = Component.translatable("adept_core.table.segment." + tab);
            StepTexts.find(info.stepKey(), 1).ifPresent(step -> label.append(": ").append(step.name()));
            g.drawString(font, label, 10, 136, MUTED, false);
            if (stepDone() > 0) {
                g.drawString(font, Component.translatable("adept_core.table.done"), 170, 136, 0xFF60D060, false);
            }
        } else {
            g.drawWordWrap(font, Component.translatable("adept_core.table." + info.later() + ".later"), 10, 106, 220, MUTED);
        }
        drawResult(g);
    }

    private void drawResult(GuiGraphics g) {
        int result = menu.lastResult.get();
        if (result > 1) {
            TableActions.Result r = TableActions.Result.values()[result - 1];
            g.drawString(font, Component.translatable("adept_core.table.result." + r.name().toLowerCase()), 10,
                    imageHeight - 12, 0xFFFF8060, false);
        }
    }
}
