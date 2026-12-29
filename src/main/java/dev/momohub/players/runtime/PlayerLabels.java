package dev.momohub.players.runtime;

import static dev.momohub.Texts.t;

import dev.momohub.platform.ScreenCompat;
import dev.momohub.players.PlayerOptions;
import dev.momohub.players.PlayerOptions.Detail;
import dev.momohub.players.runtime.PlayerDisplay.Anchor;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;

/** Screen-space labels use the same GUI item renderer as the inventory, including custom models. */
final class PlayerLabels {
    private static final int TEXT = 0xFFFFFFFF;
    private static final int GOLD = 0xFFFFDF87;
    private static final List<EquipmentSlot> ORDER = List.of(EquipmentSlot.MAINHAND, EquipmentSlot.HEAD,
        EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.OFFHAND);

    private PlayerLabels() {}

    static void draw(GuiGraphicsExtractor g, Collection<Anchor> anchors, PlayerOptions options) {
        var client = Minecraft.getInstance();
        if (client.level == null || client.player == null) return;
        var renderer = client.gameRenderer;
        var camera = ScreenCompat.camera(renderer);
        if (!camera.isInitialized()) return;
        var origin = camera.position();
        var view = camera.forwardVector();
        // The nearest player wins if two tags overlap.
        var ordered = new ArrayList<>(anchors);
        ordered.sort(Comparator.comparingDouble(Anchor::distanceSq).reversed());
        for (var anchor : ordered) {
            if (!(client.level.getEntity(anchor.id()) instanceof Player player)) continue;
            var diff = anchor.position().subtract(origin);
            if (diff.x * view.x() + diff.y * view.y() + diff.z * view.z() <= 0.05) continue;
            var point = renderer.projectPointToScreen(anchor.position());
            if (!Double.isFinite(point.x) || !Double.isFinite(point.y) || Math.abs(point.x) > 1 || point.y < -1) continue;
            // A HUD element has no world depth buffer. Don't reveal equipment through walls.
            var block = client.level.clip(new ClipContext(origin, player.getEyePosition(), ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, client.player));
            if (block.getType() != HitResult.Type.MISS) continue;
            float x = (float) ((point.x + 1) * g.guiWidth() / 2);
            float bottom = (float) ((1 - point.y) * g.guiHeight() / 2) - 3;
            drawTag(g, client.font, x, bottom, player, options);
        }
    }

    record Stat(String text, int color) {}
    record Enchant(String name, String level, int order) {}
    record Column(ItemStack stack, List<Enchant> enchants, int width) {}

    static List<Stat> stats(Player player, PlayerOptions options) {
        var client = Minecraft.getInstance();
        var parts = new ArrayList<Stat>(4);
        var details = options.details;
        if (details.contains(Detail.HEALTH))
            parts.add(new Stat("♥" + decimal(player.getHealth()) + "/" + decimal(player.getMaxHealth()), 0xFFFF939B));
        if (details.contains(Detail.LATENCY) || details.contains(Detail.MODE)) {
            var connection = client.getConnection();
            var info = connection == null ? null : connection.getPlayerInfo(player.getUUID());
            if (details.contains(Detail.LATENCY))
                parts.add(new Stat(info == null || info.getLatency() < 0 ? "— ms" : info.getLatency() + " ms", 0xFF82E9BF));
            if (details.contains(Detail.MODE))
                parts.add(new Stat(info == null ? t("ui.unknown_mode","模式未知") : info.getGameMode().getShortDisplayName().getString(), 0xFFCCE7FF));
        }
        if (details.contains(Detail.DISTANCE))
            parts.add(new Stat(decimal(client.player.distanceTo(player)) + "m", 0xFFE3EAF3));
        return parts;
    }

    private static String decimal(float value) {
        int tenths = Math.round(value * 10);
        return tenths % 10 == 0 ? Integer.toString(tenths / 10) : tenths / 10 + "." + tenths % 10;
    }

    static List<Column> columns(Font font, Player player, PlayerOptions options) {
        var columns = new ArrayList<Column>(6);
        for (var slot : ORDER) {
            boolean hand = slot == EquipmentSlot.MAINHAND || slot == EquipmentSlot.OFFHAND;
            if (!options.details.contains(hand ? Detail.HANDS : Detail.ARMOR)) continue;
            // Always read the real stack. The world renderer may have hidden this slot.
            var stack = player.getItemBySlot(slot);
            if (stack.isEmpty()) continue;
            var enchants = new ArrayList<Enchant>();
            int width = 26;
            for (var entry : EnchantmentHelper.getEnchantmentsForCrafting(stack).entrySet()) {
                var enchant = entry.getKey();
                String name = enchant.value().description().getString();
                int level = entry.getIntValue();
                // Vanilla omits the suffix on single-level enchantments such as Mending.
                String rank = level >= 1 && level <= 10
                    ? Component.translatable("enchantment.level." + level).getString() : Integer.toString(level);
                // Put protection first across armor slots. Utility enchants follow each item's effects.
                int order = enchant.is(Enchantments.PROTECTION) ? 0 : enchant.is(Enchantments.UNBREAKING) ? 2
                    : enchant.is(Enchantments.MENDING) ? 3 : 1;
                enchants.add(new Enchant(name, rank, order));
                width = Math.max(width, font.width(name) + font.width(rank) + 11);
            }
            enchants.sort(Comparator.comparingInt(Enchant::order).thenComparing(Enchant::name));
            columns.add(new Column(stack, enchants, width));
        }
        return columns;
    }

    private static void drawTag(GuiGraphicsExtractor g, Font font, float x, float bottom, Player player, PlayerOptions options) {
        var columns = columns(font, player, options);
        var stats = stats(player, options);
        if (columns.isEmpty() && stats.isEmpty()) return;
        int rows = 0, gearWidth = 4, statsWidth = 4;
        for (var column : columns) {
            gearWidth += column.width();
            rows = Math.max(rows, column.enchants().size());
        }
        for (var stat : stats) statsWidth += font.width(stat.text()) + 12;
        int gearHeight = columns.isEmpty() ? 0 : 24 + rows * 11;
        int height = gearHeight + (stats.isEmpty() ? 0 : 16) + (columns.isEmpty() || stats.isEmpty() ? 0 : 2);
        int width = Math.max(gearWidth, statsWidth);
        int alpha = Math.round((100 - options.backgroundTransparency) * 255 / 100f);
        int background = (alpha << 24) | 0x1C2026;
        var layout = LabelLayout.fit(x, bottom, width, height, g.guiWidth(), g.guiHeight(),
            Minecraft.getInstance().getWindow().getGuiScale(), options.labelScale);
        var pose = g.pose();
        pose.pushMatrix();
        pose.translate(layout.center(), layout.top());
        pose.scale(layout.scale());
        if (!columns.isEmpty()) {
            int start = -gearWidth / 2 + 2;
            for (var column : columns) {
                int center = start + column.width() / 2;
                g.item(column.stack(), center - 8, 3);
                if (column.stack().getCount() > 1) {
                    String count = Integer.toString(column.stack().getCount());
                    g.text(font, count, center + 9 - font.width(count), 12, TEXT, true);
                }
                // Leave the icons, gaps and empty rows completely transparent.
                if (!column.enchants().isEmpty()) {
                    panel(g, start + 2, 20, column.width() - 4, 11 * column.enchants().size() + 1, background);
                }
                int y = 22;
                for (var enchant : column.enchants()) {
                    int nameWidth = font.width(enchant.name());
                    int tx = center - (nameWidth + 3 + font.width(enchant.level())) / 2;
                    g.text(font, enchant.name(), tx, y, TEXT, true);
                    g.text(font, enchant.level(), tx + nameWidth + 3, y, GOLD, true);
                    y += 11;
                }
                start += column.width();
            }
        }
        if (!stats.isEmpty()) {
            int left = -statsWidth / 2, top = height - 16;
            panel(g, left, top, statsWidth, 16, background);
            int tx = left + 8;
            for (var stat : stats) {
                g.text(font, stat.text(), tx, top + 4, stat.color(), true);
                tx += font.width(stat.text()) + 12;
            }
        }
        pose.popMatrix();
    }

    private static void panel(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
        if ((color >>> 24) == 0) return;
        g.fill(x + 1, y, x + w - 1, y + 1, color);
        g.fill(x, y + 1, x + w, y + h - 1, color);
        g.fill(x + 1, y + h - 1, x + w - 1, y + h, color);
    }
}
