package com.artic.aia;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.regex.Pattern;

public final class DropCatalog {
   public static final List<DropEntry> ALL = new ArrayList<>();
   private static final Map<Category, List<DropEntry>> BY_CAT = new EnumMap<>(Category.class);
   private static final Map<Category, List<DropCatalog.Row>> ROWS = new EnumMap<>(Category.class);
   private static final Random RNG = new Random();
   private static boolean built;

   private DropCatalog() {
   }

   private static synchronized void build() {
      if (!built) {
         built = true;

         for (Category c : Category.values()) {
            BY_CAT.put(c, new ArrayList<>());
         }

         BufferedReader r = null;

         try {
            InputStream in = DropCatalog.class.getResourceAsStream("/assets/animationinaction/drops.tsv");
            if (in == null) {
               AIAConfig.log("drops.tsv is missing from the jar!");
               return;
            }

            r = new BufferedReader(new InputStreamReader(in, "UTF-8"));

            String line;
            while ((line = r.readLine()) != null) {
               if (!line.isEmpty() && line.charAt(0) != '#') {
                  String[] c = line.split("\t", -1);
                  if (c.length >= 9) {
                     try {
                        Category cat = Category.valueOf(c[1]);
                        String rarStr = c[3].trim();
                        Rarity rar = rarStr.isEmpty() || rarStr.equalsIgnoreCase("AUTO") ? Rarity.RARE : Rarity.valueOf(rarStr);
                        Pattern p = c[4].isEmpty() ? null : Pattern.compile(c[4], Pattern.CASE_INSENSITIVE);
                        DropEntry d = new DropEntry(cat, c[0], c[2], p, rar, ItemLook.parse(c[7], c[8]));
                        if (!c[5].isEmpty()) {
                           d.headers = c[5].split("\\|");
                        }

                        for (String f : c[6].split(",")) {
                           f = f.trim();
                           if (f.equals("book")) {
                              d.book = true;
                           } else if (f.equals("inv")) {
                              d.preferInventory = true;
                           } else if (f.equals("catch")) {
                              d.generic = true;
                           } else if (f.equals("fixed")) {
                              d.fixedRarity = true;
                           } else if (f.startsWith("group:")) {
                              d.group = f.substring(6);
                           } else if (f.startsWith("section:")) {
                              d.section = f.substring(8);
                           }
                        }

                        if (p == null) {
                           d.generic = true;
                        }

                        ALL.add(d);
                        BY_CAT.get(cat).add(d);
                     } catch (Exception e) {
                        AIAConfig.log("bad drops.tsv line: " + line.substring(0, Math.min(60, line.length())) + " -> " + e);
                     }
                  }
               }
            }
         } catch (Exception e) {
            AIAConfig.log("could not read drops.tsv: " + e);
         } finally {
            if (r != null) {
               try {
                  r.close();
               } catch (Exception ignored) {
               }
            }
         }

         buildRows();
      }
   }

   @SuppressWarnings("unchecked")
   private static void buildRows() {
      for (Category c : Category.values()) {
         List<DropCatalog.Row> rows = new ArrayList<>();
         Map<String, List<DropEntry>> groups = new LinkedHashMap<>();
         List<Object> order = new ArrayList<>();

         for (DropEntry d : BY_CAT.get(c)) {
            if (d.section != null) {
               order.add(d.section);
            }

            if (d.group == null) {
               order.add(d);
            } else {
               List<DropEntry> g = groups.get(d.group);
               if (g == null) {
                  g = new ArrayList<>();
                  groups.put(d.group, g);
                  order.add(g);
               }

               g.add(d);
            }
         }

         for (Object o : order) {
            DropCatalog.Row r;
            if (o instanceof String) {
               r = new DropCatalog.Row((String)o, null, true);
            } else if (o instanceof DropEntry d) {
               r = new DropCatalog.Row(d.name, null, false);
               r.members.add(d);
            } else {
               List<DropEntry> g = (List<DropEntry>)o;
               r = new DropCatalog.Row("All " + titleCase(g.get(0).group) + " (" + g.size() + ")", summarize(g), false);
               r.members.addAll(g);
            }

            rows.add(r);
         }

         ROWS.put(c, rows);
      }
   }

   private static String titleCase(String key) {
      StringBuilder sb = new StringBuilder();

      for (String w : key.split("_")) {
         if (!w.isEmpty()) {
            if (sb.length() > 0) {
               sb.append(' ');
            }

            sb.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
         }
      }

      return sb.toString();
   }

   private static String summarize(List<DropEntry> g) {
      List<String[]> words = new ArrayList<>();
      int min = Integer.MAX_VALUE;

      for (DropEntry m : g) {
         String[] w = m.name.split("\\s+");
         words.add(w);
         min = Math.min(min, w.length);
      }

      int pre;
      for (pre = 0; pre < min - 1; pre++) {
         boolean same = true;

         for (String[] w : words) {
            if (!w[pre].equals(words.get(0)[pre])) {
               same = false;
               break;
            }
         }

         if (!same) {
            break;
         }
      }

      int suf;
      for (suf = 0; suf < min - 1 - pre; suf++) {
         boolean same = true;

         for (String[] wx : words) {
            if (!wx[wx.length - 1 - suf].equals(words.get(0)[words.get(0).length - 1 - suf])) {
               same = false;
               break;
            }
         }

         if (!same) {
            break;
         }
      }

      StringBuilder sb = new StringBuilder();

      for (String[] wxx : words) {
         if (sb.length() > 0) {
            sb.append(", ");
         }

         for (int i = pre; i < wxx.length - suf; i++) {
            sb.append(i > pre ? " " : "").append(wxx[i]);
         }
      }

      return sb.toString();
   }

   public static List<DropCatalog.Row> rows(Category c) {
      build();
      return ROWS.get(c);
   }

   public static List<DropCatalog.Row> search(String query) {
      build();
      if (query == null) {
         return new ArrayList<>();
      } else {
         String q = query.trim().toLowerCase();
         if (q.isEmpty()) {
            return new ArrayList<>();
         } else {
            String[] tokens = q.split("\\s+");
            List<DropCatalog.Row> out = new ArrayList<>();

            for (Category c : Category.values()) {
               if (c != Category.GENERAL) {
                  List<DropCatalog.Row> catMatches = new ArrayList<>();

                  for (DropCatalog.Row row : rows(c)) {
                     if (!row.isHeader() && matchesRow(c, row, tokens)) {
                        catMatches.add(row);
                     }
                  }

                  if (!catMatches.isEmpty()) {
                     out.add(new DropCatalog.Row(c.title + " (" + catMatches.size() + ")", null, true));
                     out.addAll(catMatches);
                  }
               }
            }

            return out;
         }
      }
   }

   private static boolean matchesRow(Category c, DropCatalog.Row row, String[] tokens) {
      String catTitle = c.title.toLowerCase();
      String catEnum = c.name().toLowerCase();
      String rowLabel = row.label != null ? row.label.toLowerCase() : "";
      String rowSummary = row.summary != null ? row.summary.toLowerCase() : "";

      for (String tok : tokens) {
         if (!tok.isEmpty()) {
            boolean tokMatched = catTitle.contains(tok) || catEnum.contains(tok) || rowLabel.contains(tok) || rowSummary.contains(tok);
            if (!tokMatched) {
               for (DropEntry m : row.members) {
                  if (m.name.toLowerCase().contains(tok)
                     || m.id.toLowerCase().contains(tok)
                     || (m.section != null && m.section.toLowerCase().contains(tok))
                     || (m.group != null && m.group.toLowerCase().contains(tok))) {
                     tokMatched = true;
                     break;
                  }
               }
            }

            if (!tokMatched) {
               return false;
            }
         }
      }

      return true;
   }

   public static List<DropEntry> byCategory(Category c) {
      build();
      return BY_CAT.get(c);
   }

   public static DropEntry byId(String id) {
      build();

      for (DropEntry d : ALL) {
         if (d.id.equalsIgnoreCase(id)) {
            return d;
         }
      }

      return null;
   }

   public static void init() {
      build();
      CfgFile cfg = AIAConfig.cfg;

      for (DropEntry d : ALL) {
         String en = cfg.getString("drops", d.id + "_enabled", "true", d.name + " animation on/off");
         d.enabled = Boolean.parseBoolean(en);
         String r = cfg.getString("drops", d.id + "_rarity", "AUTO", d.name + " rarity: AUTO (from chat colour) or " + rarityList());
         d.override = null;

         for (Rarity x : Rarity.values()) {
            if (x.name().equalsIgnoreCase(r.trim())) {
               d.override = x;
            }
         }
      }

      for (Category c : Category.values()) {
         for (DropCatalog.Row row : rows(c)) {
            if (row.isGroup()) {
               boolean on = row.lead().enabled;
               Rarity o = row.lead().override;

               for (DropEntry m : row.members) {
                  m.enabled = on;
                  m.override = o;
               }
            }
         }
      }

      cfg.save();
   }

   public static void saveInto(CfgFile cfg) {
      for (DropEntry d : ALL) {
         cfg.set("drops", d.id + "_enabled", String.valueOf(d.enabled));
         cfg.set("drops", d.id + "_rarity", d.override == null ? "AUTO" : d.override.name());
      }
   }

   private static String rarityList() {
      StringBuilder sb = new StringBuilder();

      for (Rarity r : Rarity.values()) {
         sb.append(sb.length() == 0 ? "" : ", ").append(r.name());
      }

      return sb.toString();
   }

   public static final class Row {
      public final String label;
      public final String summary;
      public final boolean header;
      public final List<DropEntry> members = new ArrayList<>();

      Row(String label, String summary, boolean header) {
         this.label = label;
         this.summary = summary;
         this.header = header;
      }

      public boolean isHeader() {
         return this.header;
      }

      public DropEntry lead() {
         return this.members.get(0);
      }

      public boolean enabled() {
         return !this.header && this.lead().enabled;
      }

      public void setEnabled(boolean on) {
         for (DropEntry m : this.members) {
            m.enabled = on;
         }
      }

      public void cycleRarity(boolean forward) {
         if (!this.header) {
            this.lead().cycleRarity(forward);
            Rarity o = this.lead().override;

            for (DropEntry m : this.members) {
               m.override = o;
            }
         }
      }

      public DropEntry previewTarget() {
         return this.members.get(DropCatalog.RNG.nextInt(this.members.size()));
      }

      public boolean isGroup() {
         return this.members.size() > 1;
      }
   }

   static {
      build();
   }
}
