package com.artic.aia;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedList;
import java.util.List;
import java.util.Locale;

public final class DropHistory {
   public static final int MAX_ENTRIES = 100;
   public static final long COMPACT_WINDOW_MS = 3_600_000L;
   private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
   private static final LinkedList<DropHistory.RecordEntry> ENTRIES = new LinkedList<>();
   private static File historyFile;

   private DropHistory() {
   }

   public static synchronized void init(File configDir) {
      ENTRIES.clear();
      if (configDir == null) {
         historyFile = null;
      } else {
         configDir.mkdirs();
         historyFile = new File(configDir, "history.json");
         load();
      }
   }

   public static synchronized void detachFileForTests() {
      historyFile = null;
      ENTRIES.clear();
   }

   public static synchronized void record(DropEntry entry, String name, Rarity rarity, long timestampMs) {
      String cleanName = name != null && !name.isEmpty() ? name : (entry != null ? entry.name : "Unknown Drop");
      String entryId = entry != null && entry.id != null ? entry.id : "";
      Rarity resolvedRarity = rarity != null ? rarity : (entry != null ? entry.effectiveDefault() : Rarity.COMMON);

      if (AIAConfig.compactHistory) {
         for (int i = 0; i < ENTRIES.size(); i++) {
            DropHistory.RecordEntry ex = ENTRIES.get(i);
            boolean sameDrop = !entryId.isEmpty() ? entryId.equalsIgnoreCase(ex.entryId) : cleanName.equalsIgnoreCase(ex.name);
            if (sameDrop
               && ex.rarity == resolvedRarity
               && timestampMs >= ex.firstTimestampMs
               && timestampMs - ex.firstTimestampMs <= COMPACT_WINDOW_MS) {
               ENTRIES.remove(i);
               long lastMs = Math.max(ex.lastTimestampMs, timestampMs);
               ENTRIES.addFirst(
                  new DropHistory.RecordEntry(
                     entry != null ? entry : ex.entry,
                     !entryId.isEmpty() ? entryId : ex.entryId,
                     ex.name,
                     resolvedRarity,
                     ex.firstTimestampMs,
                     lastMs,
                     ex.count + 1
                  )
               );
               save();
               return;
            }
         }
      }

      ENTRIES.addFirst(new DropHistory.RecordEntry(entry, entryId, cleanName, resolvedRarity, timestampMs, timestampMs, 1));

      while (ENTRIES.size() > MAX_ENTRIES) {
         ENTRIES.removeLast();
      }

      save();
   }

   public static synchronized boolean removeAt(int index) {
      if (index >= 0 && index < ENTRIES.size()) {
         ENTRIES.remove(index);
         save();
         return true;
      } else {
         return false;
      }
   }

   public static synchronized List<DropHistory.RecordEntry> snapshot() {
      if (ENTRIES.isEmpty()) {
         return Collections.emptyList();
      } else {
         return Collections.unmodifiableList(new ArrayList<>(ENTRIES));
      }
   }

   public static synchronized int size() {
      return ENTRIES.size();
   }

   public static synchronized void clear() {
      ENTRIES.clear();
      save();
   }

   private static void load() {
      if (historyFile != null && historyFile.isFile()) {
         try {
            String raw = Files.readString(historyFile.toPath(), StandardCharsets.UTF_8);
            if (raw == null || raw.trim().isEmpty()) {
               return;
            }

            JsonElement root = JsonParser.parseString(raw);
            if (!root.isJsonArray()) {
               return;
            }

            for (JsonElement el : root.getAsJsonArray()) {
               if (ENTRIES.size() >= MAX_ENTRIES) {
                  break;
               }

               if (el.isJsonObject()) {
                  JsonObject o = el.getAsJsonObject();
                  String id = o.has("id") && !o.get("id").isJsonNull() ? o.get("id").getAsString() : "";
                  DropEntry d = !id.isEmpty() ? DropCatalog.byId(id) : null;
                  String nm = o.has("name") && !o.get("name").isJsonNull()
                     ? o.get("name").getAsString()
                     : (d != null ? d.name : "Unknown Drop");
                  Rarity rar = d != null ? d.effectiveDefault() : Rarity.COMMON;
                  if (o.has("rarity") && !o.get("rarity").isJsonNull()) {
                     try {
                        rar = Rarity.valueOf(o.get("rarity").getAsString());
                     } catch (IllegalArgumentException ignored) {
                     }
                  }

                  long firstMs = o.has("firstMs") ? o.get("firstMs").getAsLong() : System.currentTimeMillis();
                  long lastMs = o.has("lastMs") ? o.get("lastMs").getAsLong() : firstMs;
                  int count = o.has("count") ? Math.max(1, o.get("count").getAsInt()) : 1;
                  ENTRIES.add(new DropHistory.RecordEntry(d, id, nm, rar, firstMs, lastMs, count));
               }
            }
         } catch (Throwable t) {
            AIAConfig.log("could not read history.json: " + t);
         }
      }
   }

   private static void save() {
      if (historyFile != null) {
         try {
            JsonArray arr = new JsonArray();

            for (DropHistory.RecordEntry e : ENTRIES) {
               JsonObject o = new JsonObject();
               o.addProperty("id", e.entryId);
               o.addProperty("name", e.name);
               o.addProperty("rarity", e.rarity.name());
               o.addProperty("firstMs", e.firstTimestampMs);
               o.addProperty("lastMs", e.lastTimestampMs);
               o.addProperty("count", e.count);
               arr.add(o);
            }

            if (historyFile.getParentFile() != null) {
               historyFile.getParentFile().mkdirs();
            }

            Files.writeString(historyFile.toPath(), GSON.toJson(arr), StandardCharsets.UTF_8);
         } catch (Throwable t) {
            AIAConfig.log("could not save history.json: " + t);
         }
      }
   }

   public static final class RecordEntry {
      public final DropEntry entry;
      public final String entryId;
      public final String name;
      public final Rarity rarity;
      public final long firstTimestampMs;
      public final long lastTimestampMs;
      public final int count;
      public final String timeFormatted;

      public RecordEntry(
         DropEntry entry,
         String entryId,
         String name,
         Rarity rarity,
         long firstTimestampMs,
         long lastTimestampMs,
         int count
      ) {
         this.entry = entry;
         this.entryId = entryId != null ? entryId : "";
         this.name = name;
         this.rarity = rarity;
         this.firstTimestampMs = firstTimestampMs;
         this.lastTimestampMs = lastTimestampMs;
         this.count = Math.max(1, count);
         this.timeFormatted = formatRange(firstTimestampMs, lastTimestampMs, this.count);
      }

      public String displayTitle() {
         return this.count > 1 ? this.count + "x " + this.name : this.name;
      }

      public String categoryTitle() {
         return this.entry != null && this.entry.category != null ? this.entry.category.title : "Drop";
      }

      private static String formatRange(long firstMs, long lastMs, int count) {
         SimpleDateFormat fullFmt = new SimpleDateFormat("MMM d, HH:mm", Locale.ENGLISH);
         SimpleDateFormat hmFmt = new SimpleDateFormat("HH:mm", Locale.ENGLISH);
         String startFull = fullFmt.format(new Date(firstMs));
         if (count <= 1 || lastMs <= firstMs) {
            return startFull;
         } else {
            String startHm = hmFmt.format(new Date(firstMs));
            String endHm = hmFmt.format(new Date(lastMs));
            return startHm.equals(endHm) ? startFull : startFull + "-" + endHm;
         }
      }
   }
}
