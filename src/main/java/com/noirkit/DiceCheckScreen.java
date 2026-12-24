package com.noirkit;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

public class DiceCheckScreen extends Screen {
    private final String skill, subtitle;
    private final int dc, bonus;
    private boolean rolling = false, finished = false, success = false;
    private int d1 = 1, d2 = 1, finalD1 = 1, finalD2 = 1, spinTicks = 0;
    private String resultMsg = "";

    public DiceCheckScreen(String skill, int dc, int bonus, String subtitle) {
        super(Component.literal(skill));
        this.skill = skill; this.dc = dc; this.bonus = bonus; this.subtitle = subtitle;
    }

    @Override public boolean isPauseScreen() { return false; }
    @Override public boolean shouldCloseOnEsc() { return !rolling; }

    public void setResult(int r1, int r2, boolean ok, String msg) {
        this.finalD1 = r1; this.finalD2 = r2; this.success = ok; this.resultMsg = msg;
        this.rolling = true; this.spinTicks = 22;
    }

    @Override
    protected void init() {
        clearWidgets();
        int bw = 128, bx = (width - bw) / 2, by = height / 2 + 52;
        if (!rolling && !finished) {
            addRenderableWidget(Button.builder(Component.literal("§6Бросить 2d6"), b -> {
                b.active = false;
                NoirNetwork.CH.sendToServer(new NoirNetwork.C2SRollDice());
            }).bounds(bx, by, bw, 20).build());
        } else if (finished) {
            addRenderableWidget(Button.builder(Component.literal("Продолжить"), b -> {
                minecraft.setScreen(null);
                NoirNetwork.CH.sendToServer(new NoirNetwork.C2SDiceDone());
            }).bounds(bx, by, bw, 20).build());
        }
    }

    @Override
    public void tick() {
        if (!rolling) return;
        spinTicks--;
        if (spinTicks > 0) {
            d1 = 1 + (int) (Math.random() * 6); d2 = 1 + (int) (Math.random() * 6);
            if (spinTicks % 3 == 0 && minecraft != null && minecraft.player != null)
                minecraft.player.playSound(SoundEvents.WOODEN_BUTTON_CLICK_ON, 0.4F, 1.3F);
        } else {
            d1 = finalD1; d2 = finalD2; rolling = false; finished = true;
            if (minecraft != null && minecraft.player != null)
                minecraft.player.playSound(success ? SoundEvents.PLAYER_LEVELUP : SoundEvents.ITEM_BREAK, 0.6F, success ? 1.2F : 0.7F);
            init();
        }
    }

    private void drawDie(GuiGraphics g, int x, int y, int val, int border) {
        int s = 38;
        g.fill(x - 1, y - 1, x + s + 1, y + s + 1, 0xFF07080A);
        g.fill(x, y, x + s, y + s, 0xFFEAE0CE);
        g.renderOutline(x, y, s, s, border);
        int c = 0xFF1A1D23, l = x + 9, m = x + 19, r = x + 29, t = y + 9, mid = y + 19, b = y + 29;
        int[][] dots = switch (val) {
            case 1 -> new int[][]{{m, mid}};
            case 2 -> new int[][]{{l, t}, {r, b}};
            case 3 -> new int[][]{{l, t}, {m, mid}, {r, b}};
            case 4 -> new int[][]{{l, t}, {r, t}, {l, b}, {r, b}};
            case 5 -> new int[][]{{l, t}, {r, t}, {m, mid}, {l, b}, {r, b}};
            default -> new int[][]{{l, t}, {r, t}, {l, mid}, {r, mid}, {l, b}, {r, b}};
        };
        for (int[] p : dots) g.fill(p[0] - 3, p[1] - 3, p[0] + 3, p[1] + 3, c);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        renderBackground(g);
        int pw = 250, ph = 168, px = (width - pw) / 2, py = (height - ph) / 2;
        int accent = finished ? (success ? 0xFF7FBC84 : 0xFFD25233) : 0xFFD9A648;
        g.fill(px - 2, py - 2, px + pw + 2, py + ph + 2, 0xF514161A);
        g.renderOutline(px, py, pw, ph, accent);
        g.fill(px + 4, py + 4, px + pw - 4, py + 6, accent);
        g.drawCenteredString(font, skill, width / 2, py + 12, 0xFF74B3C7);
        g.drawCenteredString(font, subtitle, width / 2, py + 24, 0xFFEAE0CE);
        g.drawCenteredString(font, "Сложность: " + dc + (bonus != 0 ? "  |  Бонус: " + (bonus > 0 ? "+" : "") + bonus : ""), width / 2, py + 36, 0xFF9C9485);
        int jx = rolling ? ((spinTicks % 2 == 0) ? -2 : 2) : 0;
        drawDie(g, width / 2 - 46 + jx, py + 54, d1, accent);
        drawDie(g, width / 2 + 8 - jx, py + 54, d2, accent);
        if (finished) {
            int sum = d1 + d2 + bonus;
            g.drawCenteredString(font, (success ? "§aУСПЕХ! " : "§cПРОВАЛ ") + "§f(" + sum + " / " + dc + ")", width / 2, py + 100, 0xFFEAE0CE);
            g.drawCenteredString(font, resultMsg, width / 2, py + 114, 0xFFD9CEB8);
        }
        super.render(g, mx, my, pt);
    }
}
