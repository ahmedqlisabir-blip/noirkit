package com.noirkit;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.*;

public class NoirWorldData extends SavedData {
    private static final String NAME = "noirkit_world_data";

    public static class LockedDoor {
        public BlockPos pos;
        public String dimension, keyId, label;
        public int lockpickDc;
        public CompoundTag save() {
            CompoundTag t = new CompoundTag();
            t.putLong("Pos", pos.asLong()); t.putString("Dim", dimension);
            t.putString("Key", keyId); t.putString("Lbl", label); t.putInt("Dc", lockpickDc);
            return t;
        }
        public static LockedDoor load(CompoundTag t) {
            LockedDoor d = new LockedDoor();
            d.pos = BlockPos.of(t.getLong("Pos")); d.dimension = t.getString("Dim");
            d.keyId = t.getString("Key"); d.label = t.getString("Lbl"); d.lockpickDc = t.getInt("Dc");
            return d;
        }
    }

    public static class ClueSpot {
        public String id, dimension, title, text, sound;
        public BlockPos pos;
        public int dc;
        public CompoundTag save() {
            CompoundTag t = new CompoundTag();
            t.putString("Id", id); t.putString("Dim", dimension); t.putLong("Pos", pos.asLong());
            t.putString("Title", title); t.putString("Text", text);
            t.putString("Sound", sound == null ? "" : sound); t.putInt("Dc", dc);
            return t;
        }
        public static ClueSpot load(CompoundTag t) {
            ClueSpot c = new ClueSpot();
            c.id = t.getString("Id"); c.dimension = t.getString("Dim"); c.pos = BlockPos.of(t.getLong("Pos"));
            c.title = t.getString("Title"); c.text = t.getString("Text");
            c.sound = t.getString("Sound"); c.dc = t.getInt("Dc");
            return c;
        }
    }

    public static class AtmosZone {
        public String id, dimension, sound;
        public double x, y, z, radius;
        public float fogEnd, r, g, b;
        public CompoundTag save() {
            CompoundTag t = new CompoundTag();
            t.putString("Id", id); t.putString("Dim", dimension); t.putString("Sound", sound == null ? "" : sound);
            t.putDouble("X", x); t.putDouble("Y", y); t.putDouble("Z", z); t.putDouble("Rad", radius);
            t.putFloat("Fog", fogEnd); t.putFloat("R", r); t.putFloat("G", g); t.putFloat("B", b);
            return t;
        }
        public static AtmosZone load(CompoundTag t) {
            AtmosZone z = new AtmosZone();
            z.id = t.getString("Id"); z.dimension = t.getString("Dim"); z.sound = t.getString("Sound");
            z.x = t.getDouble("X"); z.y = t.getDouble("Y"); z.z = t.getDouble("Z"); z.radius = t.getDouble("Rad");
            z.fogEnd = t.getFloat("Fog"); z.r = t.getFloat("R"); z.g = t.getFloat("G"); z.b = t.getFloat("B");
            return z;
        }
    }

    public static class PlayerJournal {
        public List<String> foundClues = new ArrayList<>();
        public String notes = "";
        public int checksWon = 0, checksLost = 0, doorsPicked = 0;
        public CompoundTag save() {
            CompoundTag t = new CompoundTag();
            ListTag fl = new ListTag(); foundClues.forEach(s -> fl.add(StringTag.valueOf(s))); t.put("Clues", fl);
            t.putString("Notes", notes);
            t.putInt("Won", checksWon); t.putInt("Lost", checksLost); t.putInt("Picked", doorsPicked);
            return t;
        }
        public static PlayerJournal load(CompoundTag t) {
            PlayerJournal pj = new PlayerJournal();
            ListTag fl = t.getList("Clues", Tag.TAG_STRING);
            for (int i = 0; i < fl.size(); i++) pj.foundClues.add(fl.getString(i));
            pj.notes = t.getString("Notes");
            pj.checksWon = t.getInt("Won"); pj.checksLost = t.getInt("Lost"); pj.doorsPicked = t.getInt("Picked");
            return pj;
        }
    }

    public final Map<String, LockedDoor> doors = new LinkedHashMap<>();
    public final Map<String, ClueSpot> clues = new LinkedHashMap<>();
    public final Map<String, AtmosZone> zones = new LinkedHashMap<>();
    public final Map<UUID, PlayerJournal> journals = new HashMap<>();

    public static String doorKey(String dim, BlockPos pos) { return dim + "|" + pos.asLong(); }
    public static NoirWorldData get(ServerLevel sl) {
        return sl.getServer().overworld().getDataStorage()
                .computeIfAbsent(NoirWorldData::load, NoirWorldData::new, NAME);
    }

    public PlayerJournal journal(UUID pid) { return journals.computeIfAbsent(pid, k -> new PlayerJournal()); }
    public LockedDoor getDoor(String dim, BlockPos pos) { return doors.get(doorKey(dim, pos)); }
    public void putDoor(LockedDoor d) { doors.put(doorKey(d.dimension, d.pos), d); setDirty(); }
    public LockedDoor removeDoor(String dim, BlockPos pos) {
        LockedDoor r = doors.remove(doorKey(dim, pos)); if (r != null) setDirty(); return r;
    }

    public CompoundTag buildZonesTag() {
        CompoundTag t = new CompoundTag(); ListTag l = new ListTag();
        zones.values().forEach(z -> l.add(z.save())); t.put("Zones", l); return t;
    }
    public CompoundTag buildCluePositionsTag(String dim) {
        CompoundTag t = new CompoundTag(); ListTag l = new ListTag();
        clues.values().forEach(c -> {
            if (c.dimension.equals(dim)) {
                CompoundTag ct = new CompoundTag(); ct.putLong("Pos", c.pos.asLong()); ct.putString("Id", c.id); l.add(ct);
            }
        });
        t.put("Clues", l); return t;
    }
    public CompoundTag buildNotebookTag(UUID pid) {
        PlayerJournal pj = journal(pid); CompoundTag t = new CompoundTag(); ListTag cl = new ListTag();
        for (String cid : pj.foundClues) {
            ClueSpot c = clues.get(cid);
            if (c != null) { CompoundTag ct = new CompoundTag(); ct.putString("Title", c.title); ct.putString("Text", c.text); cl.add(ct); }
        }
        t.put("Found", cl); t.putInt("TotalClues", clues.size()); t.putString("Notes", pj.notes);
        t.putInt("Won", pj.checksWon); t.putInt("Lost", pj.checksLost); t.putInt("Picked", pj.doorsPicked);
        return t;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag dl = new ListTag(); doors.values().forEach(d -> dl.add(d.save())); tag.put("Doors", dl);
        ListTag cl = new ListTag(); clues.values().forEach(c -> cl.add(c.save())); tag.put("Clues", cl);
        ListTag zl = new ListTag(); zones.values().forEach(z -> zl.add(z.save())); tag.put("Zones", zl);
        CompoundTag jl = new CompoundTag(); journals.forEach((k, v) -> jl.put(k.toString(), v.save())); tag.put("Journals", jl);
        return tag;
    }

    public static NoirWorldData load(CompoundTag tag) {
        NoirWorldData d = new NoirWorldData();
        ListTag dl = tag.getList("Doors", Tag.TAG_COMPOUND);
        for (int i = 0; i < dl.size(); i++) { LockedDoor ld = LockedDoor.load(dl.getCompound(i)); d.doors.put(doorKey(ld.dimension, ld.pos), ld); }
        ListTag cl = tag.getList("Clues", Tag.TAG_COMPOUND);
        for (int i = 0; i < cl.size(); i++) { ClueSpot cs = ClueSpot.load(cl.getCompound(i)); d.clues.put(cs.id, cs); }
        ListTag zl = tag.getList("Zones", Tag.TAG_COMPOUND);
        for (int i = 0; i < zl.size(); i++) { AtmosZone az = AtmosZone.load(zl.getCompound(i)); d.zones.put(az.id, az); }
        CompoundTag jl = tag.getCompound("Journals");
        for (String k : jl.getAllKeys()) {
            try { d.journals.put(UUID.fromString(k), PlayerJournal.load(jl.getCompound(k))); } catch (Exception ignored) {}
        }
        return d;
    }
}
