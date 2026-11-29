package com.artic.aia;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.List;

public final class AIAConfig {
   public static CfgFile cfg;
   public static File dir;
   public static File logFile;
   public static boolean master = true;
   public static boolean flash = false;
   public static float flashIntensity = 0.35F;
   public static boolean dim = true;
   public static boolean sound = true;
   public static boolean aboveGui = true;
   public static boolean escDismiss = true;
   public static boolean compactHistory = true;
   public static boolean strict = true;
   public static boolean debug = false;
   public static float durationSec = 5.5F;
   public static float size = 7.0F;
   public static float spinSpeed = 30.0F;
   public static float rayIntensity = 1.0F;
   public static float volume = 0.6F;
   public static int queueLimit = 5;
   public static String serverFilter = "";
   private static final String DEFAULT_HEADERS = "INSANE RARE DROP!|CRAZY RARE DROP!|VERY RARE DROP!|INSANE DROP!|RARE DROP!|PET DROP!|RARE REWARD!";
   private static String headerRaw = DEFAULT_HEADERS;
   private static String[] headerList;

   private AIAConfig() {
   }

   public static void init(File configRoot) {
      dir = new File(configRoot, "animationinaction");
      dir.mkdirs();
      logFile = new File(dir, "chatlog.txt");
      cfg = new CfgFile(new File(dir, "animationinaction.cfg"));
      load();
   }

   private static String get(String key, String def, String comment) {
      return cfg.getString("general", key, def, comment);
   }

   private static void put(String key, String val) {
      cfg.set("general", key, val);
   }

   private static float f(String s, float def, float min, float max) {
      try {
         float v = Float.parseFloat(s.trim());
         return Math.max(min, Math.min(max, v));
      } catch (Exception ignored) {
         return def;
      }
   }

   public static void load() {
      master = Boolean.parseBoolean(get("enabled", "true", "Master switch"));
      flash = Boolean.parseBoolean(get("screenFlash", "false", "White flashes at the start/end of the animation (off by default for comfort/photosensitivity safety)"));
      flashIntensity = f(get("flashIntensity", "0.35", "0 - 1 (0% to 100% peak screen flash opacity)"), 0.35F, 0.0F, 1.0F);
      dim = Boolean.parseBoolean(get("dimBackground", "true", "Darken the screen behind the item"));
      sound = Boolean.parseBoolean(get("sound", "true", "Play a sound when an animation starts"));
      aboveGui = Boolean.parseBoolean(get("showOverMenus", "true", "Also draw while a menu/chest GUI is open"));
      escDismiss = Boolean.parseBoolean(get("escDismissesAnimation", "true", "Press Esc while looting an open chest/menu to clear an active reveal animation first"));
      compactHistory = Boolean.parseBoolean(get("compactDropHistory", "true", "Combine identical drops obtained within 1 hour into a single counted row (e.g. 30x Cropie)"));
      strict = Boolean.parseBoolean(
         get(
            "strictAntiSpoof",
            "true",
            "Only react to lines that START with a drop header AND carry the server's colour/bold formatting. Lines typed by players always start with their name, so pasted fakes are ignored."
         )
      );
      debug = Boolean.parseBoolean(get("debugLogChat", "false", "Write every chat line (with & colour codes) to chatlog.txt"));
      durationSec = f(get("durationSeconds", "5.5", "3 - 10"), 5.5F, 3.0F, 10.0F);
      size = f(get("itemSize", "7", "3 - 12"), 7.0F, 3.0F, 12.0F);
      spinSpeed = f(get("spinSpeedDegPerSec", "30", "30 - 360"), 30.0F, 30.0F, 360.0F);
      rayIntensity = f(get("rayIntensity", "1.0", "0.2 - 2"), 1.0F, 0.2F, 2.0F);
      volume = f(get("soundVolume", "0.6", "0 - 1"), 0.6F, 0.0F, 1.0F);
      int ver = Math.round(f(get("configVersion", "1", "internal - do not edit"), 1.0F, 0.0F, 99.0F));
      if (ver < 2) {
         spinSpeed = 30.0F;
      }

      put("configVersion", "2");
      queueLimit = Math.round(f(get("queueLimit", "5", "1 - 10"), 5.0F, 1.0F, 10.0F));
      serverFilter = get(
         "onlyOnServerContaining", "", "Leave empty to work on every server. Example: hypixel.net (matches against the server address you joined with)"
      );
      headerRaw = get(
         "dropHeaders",
         headerRaw,
         "Chat lines must START with one of these (separated by |) to be treated as a drop. Edit if your server words them differently."
      );
      rebuildHeaders();
      StringBuilder merged = new StringBuilder(headerRaw);

      for (String d : DEFAULT_HEADERS.split("\\|")) {
         boolean have = false;

         for (String h : headerList) {
            if (h.equalsIgnoreCase(d)) {
               have = true;
            }
         }

         if (!have) {
            merged.append('|').append(d);
         }
      }

      if (!merged.toString().equals(headerRaw)) {
         headerRaw = merged.toString();
         put("dropHeaders", headerRaw);
         rebuildHeaders();
      }

      cfg.save();
   }

   public static void save() {
      put("enabled", String.valueOf(master));
      put("screenFlash", String.valueOf(flash));
      put("flashIntensity", String.valueOf(flashIntensity));
      put("dimBackground", String.valueOf(dim));
      put("sound", String.valueOf(sound));
      put("showOverMenus", String.valueOf(aboveGui));
      put("escDismissesAnimation", String.valueOf(escDismiss));
      put("compactDropHistory", String.valueOf(compactHistory));
      put("strictAntiSpoof", String.valueOf(strict));
      put("debugLogChat", String.valueOf(debug));
      put("durationSeconds", String.valueOf(durationSec));
      put("itemSize", String.valueOf(size));
      put("spinSpeedDegPerSec", String.valueOf(spinSpeed));
      put("rayIntensity", String.valueOf(rayIntensity));
      put("soundVolume", String.valueOf(volume));
      put("queueLimit", String.valueOf(queueLimit));
      DropCatalog.saveInto(cfg);
      cfg.save();
   }

   private static void rebuildHeaders() {
      List<String> out = new ArrayList<>();

      for (String s : headerRaw.split("\\|")) {
         String t = s.trim();
         if (!t.isEmpty()) {
            out.add(t);
         }
      }

      Collections.sort(out, new Comparator<String>() {
         @Override
         public int compare(String a, String b) {
            return b.length() - a.length();
         }
      });
      headerList = out.toArray(new String[out.size()]);
   }

   public static String[] headers() {
      if (headerList == null) {
         rebuildHeaders();
      }

      return headerList;
   }

   private static final long MAX_LOG_BYTES = 2_097_152L;

   public static synchronized void log(String line) {
      if (logFile != null) {
         Writer w = null;

         try {
            if (logFile.isFile() && logFile.length() > MAX_LOG_BYTES) {
               File rotated = new File(logFile.getParentFile(), "chatlog.old.txt");
               try {
                  Files.move(logFile.toPath(), rotated.toPath(), StandardCopyOption.REPLACE_EXISTING);
               } catch (IOException ignored) {
                  logFile.delete();
               }
            }

            w = new OutputStreamWriter(new FileOutputStream(logFile, true), StandardCharsets.UTF_8);
            w.write(new SimpleDateFormat("HH:mm:ss").format(new Date()) + "  " + line + "\n");
         } catch (IOException ignored) {
         } finally {
            if (w != null) {
               try {
                  w.close();
               } catch (IOException ignored) {
               }
            }
         }
      }
   }
}
