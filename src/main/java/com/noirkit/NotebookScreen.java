package com.noirkit;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.util.ArrayList;
import java.util.List;

public class NotebookScreen extends Screen {
    private final List<String[]> found = new ArrayList<>();
    private final int totalClues, won, lost, picked;
    private String notes;
    private int tab = 0, cIdx = 0;
    private EditBox bNotes;

    public NotebookScreen(CompoundTag t) {
        super(Component.literal("Блокнот детектива"));
        ListTag fl = t.getList("Found", Tag.TAG_COMPOUND);
        for (int i = 0; i < fl.size(); i++) {
            CompoundTag ct = fl.getCompound(i);
            found.add(new String[]{ct.getString("Title"), ct.getString("Text")});
        }
        this.totalClues = t.getInt("TotalClues");
        this.notes = t.getString("Notes");
        this.won = t.getInt("Won"); this.lost = t.getInt("Lost"); this.picked = t.getInt("Picked");
    }

    @Override public boolean isPauseScreen() { return false; }

    @Override
    protected void init() {
        clearWidgets();
        int pw = Math.min(360, width - 20), ph = 220, px = (width - pw) / 2, py = (height - ph) / 2;
        addRenderableWidget(Button.builder(Component.literal((tab == 0 ? "§6" : "") + "Улики (" + found.size() + "/" + totalClues + ")"), b -> { saveNote(); tab = 0; init(); }).bounds(px + 10, py + 10, 108, 18).build());
        addRenderableWidget(Button.builder(Component.literal((tab == 1 ? "§6" : "") + "Заметки"), b -> { saveNote(); tab = 1; init(); }).bounds(px + 122, py + 10, 74, 18).build());
        addRenderableWidget(Button.builder(Component.literal((tab == 2 ? "§6" : "") + "Итоги"), b -> { saveNote(); tab = 2; init(); }).bounds(px + 200, py + 10, 68, 18).build());
        addRenderableWidget(Button.builder(Component.literal("Закрыть"), b -> { saveNote(); onClose(); }).bounds(px + pw - 74, py + ph - 26, 64, 18).build());
        if (tab == 0 && found.size() > 1) {
            addRenderableWidget(Button.builder(Component.literal("<"), b -> { cIdx = (cIdx - 1 + found.size()) % found.size(); init(); }).bounds(px + 12, py + ph - 26, 22, 18).build());
            addRenderableWidget(Button.builder(Component.literal(">"), b -> { cIdx = (cIdx + 1) % found.size(); init(); }).bounds(px + 38, py + ph - 26, 22, 18).build());
        } else if (tab == 1) {
            bNotes = new EditBox(font, px + 14, py + 44, pw - 28, 18, Component.empty());
            bNotes.setMaxLength(1800); bNotes.setValue(notes); addRenderableWidget(bNotes);
            addRenderableWidget(Button.builder(Component.literal("Сохранить заметку"), b -> saveNote()).bounds(px + 14, py + 72, 128, 18).build());
        }
    }

    private void saveNote() {
        if (tab == 1 && bNotes != null) {
            notes = bNotes.getValue();
            NoirNetwork.CH.sendToServer(new NoirNetwork.C2SSaveNotes(notes));
        }
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        renderBackground(g);
        int pw = Math.min(360, width - 20), ph = 220, px = (width - pw) / 2, py = (height - ph) / 2;
        g.fill(px - 2, py - 2, px + pw + 2, py + ph + 2, 0xF316191F);
        g.renderOutline(px, py, pw, ph, 0xFFA5844C);
        g.fill(px + 4, py + 4, px + pw - 4, py + 6, 0xFFD25233);
        if (tab == 0) {
            if (found.isEmpty()) g.drawString(font, "Улики ещё не найдены. Ищи их с Лупой детектива!", px + 14, py + 48, 0xFF9C9485, false);
            else {
                String[] c = found.get(Math.min(cIdx, found.size() - 1));
                g.drawString(font, "§6" + c[0] + " §7(" + (cIdx + 1) + "/" + found.size() + ")", px + 14, py + 42, 0xFFEAE0CE, false);
                g.fill(px + 14, py + 54, px + pw - 14, py + 55, 0xFF494238);
                int y = py + 62;
                for (FormattedCharSequence line : font.split(Component.literal(c[1]), pw - 28)) {
                    g.drawString(font, line, px + 14, y, 0xFFEAE0CE, false); y += 11;
                }
            }
        } else if (tab == 1) {
            g.drawString(font, "Личные заметки по делу:", px + 14, py + 32, 0xFF74B3C7, false);
        } else {
            g.drawString(font, "СТАТИСТИКА ДЕЛА", px + 14, py + 42, 0xFFD9A648, false);
            g.drawString(font, "Найдено улик: " + found.size() + " / " + totalClues, px + 14, py + 62, 0xFFEAE0CE, false);
            g.drawString(font, "Взломано дверей: " + picked, px + 14, py + 76, 0xFFEAE0CE, false);
            g.drawString(font, "Успешных проверок 2d6: §a" + won, px + 14, py + 90, 0xFFEAE0CE, false);
            g.drawString(font, "Провалов 2d6: §c" + lost, px + 14, py + 104, 0xFFEAE0CE, false);
        }
        super.render(g, mx, my, pt);
    }
}
