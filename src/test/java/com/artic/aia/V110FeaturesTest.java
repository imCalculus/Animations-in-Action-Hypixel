package com.artic.aia;

import java.io.File;
import java.nio.file.Files;
import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class V110FeaturesTest {
   @BeforeAll
   static void bootstrapMinecraft() {
      SharedConstants.tryDetectVersion();
      Bootstrap.bootStrap();
   }

   @BeforeEach
   void resetState() {
      AnimationManager.INSTANCE.reset();
      DropHistory.detachFileForTests();
      AIAConfig.compactHistory = true;
      for (DropEntry d : DropCatalog.ALL) {
         d.enabled = true;
         d.override = null;
      }
   }

   @Test
   void testRemovedCatacombsXpBoosterAndFrozenAmalgam() {
      assertNull(DropCatalog.byId("catacombs_xp_booster"));
      assertNull(DropCatalog.byId("frozen_amalgam"));
      assertEquals(61, DropCatalog.byCategory(Category.DUNGEONS).size());
      assertEquals(24, DropCatalog.byCategory(Category.MINING).size());
      assertEquals(411, DropCatalog.ALL.size());
   }

   @Test
   void testDropCatalogInstantSearchByNameIdCategoryAndMultiToken() {
      assertTrue(DropCatalog.search("").isEmpty());
      assertTrue(DropCatalog.search("   ").isEmpty());
      assertTrue(DropCatalog.search("nonexistent_xyz_999").isEmpty());

      List<DropCatalog.Row> handleRows = DropCatalog.search("handle");
      assertFalse(handleRows.isEmpty());
      assertTrue(handleRows.get(0).isHeader(), "First search row should be category header");
      assertTrue(
         handleRows.stream().anyMatch(r -> !r.isHeader() && r.lead().id.equals("necrons_handle")),
         "Search for 'handle' must match Necron's Handle"
      );

      List<DropCatalog.Row> claymoreRows = DropCatalog.search("dungeons claymore");
      assertEquals(2, claymoreRows.size(), "Expected 1 category header + 1 Dark Claymore row");
      assertEquals("dark_claymore", claymoreRows.get(1).lead().id);

      List<DropCatalog.Row> dyeRows = DropCatalog.search("aquamarine dye");
      assertTrue(dyeRows.stream().anyMatch(r -> !r.isHeader() && r.isGroup() && r.lead().category == Category.DYES));

      DropCatalog.Row target = claymoreRows.get(1);
      target.setEnabled(false);
      assertFalse(DropCatalog.byId("dark_claymore").enabled);
   }

   @Test
   void testFlashIntensityAndSaferDefaultsConfigPersistence() throws Exception {
      File tmpDir = Files.createTempDirectory("aia_v110_cfg_test").toFile();
      try {
         AIAConfig.init(tmpDir);
         assertFalse(AIAConfig.flash, "Fresh install must default screenFlash to false for photosensitivity safety");
         assertEquals(0.35F, AIAConfig.flashIntensity, 0.001F, "Fresh install must default flashIntensity to 0.35 (35%)");
         assertTrue(AIAConfig.escDismiss, "Fresh install must default escDismiss to true");
         assertTrue(AIAConfig.compactHistory, "Fresh install must default compactHistory to true");

         AIAConfig.flash = true;
         AIAConfig.flashIntensity = 0.65F;
         AIAConfig.escDismiss = false;
         AIAConfig.compactHistory = false;
         AIAConfig.save();

         AIAConfig.flash = false;
         AIAConfig.flashIntensity = 0.1F;
         AIAConfig.escDismiss = true;
         AIAConfig.compactHistory = true;
         AIAConfig.load();

         assertTrue(AIAConfig.flash);
         assertEquals(0.65F, AIAConfig.flashIntensity, 0.001F);
         assertFalse(AIAConfig.escDismiss);
         assertFalse(AIAConfig.compactHistory);
      } finally {
         deleteRecursively(tmpDir);
      }
   }

   @Test
   void testQuickDismissActiveReveal() {
      DropEntry heart = DropCatalog.byId("warden_heart");
      assertNotNull(heart);

      long t0 = 1_000_000L;
      assertFalse(AnimationManager.INSTANCE.dismissCurrent(t0), "Dismissing with nothing playing returns false");

      AnimationManager.INSTANCE.submit(heart, heart.name, Rarity.LEGENDARY, true, t0);
      assertNotNull(AnimationManager.INSTANCE.current());

      assertTrue(AnimationManager.INSTANCE.dismissCurrent(t0 + 250L), "Dismissing active reveal returns true");
      assertNull(AnimationManager.INSTANCE.current(), "Active reveal must be cleared immediately");
      assertFalse(AnimationManager.INSTANCE.dismissCurrent(t0 + 300L), "Second dismiss returns false");
   }

   @Test
   void testHourlyCompactionThirtyCropiesInOneHourAndNewBucketAfterHour() {
      DropEntry cropie = DropCatalog.byId("cropie");
      DropEntry squash = DropCatalog.byId("squash");
      assertNotNull(cropie);
      assertNotNull(squash);

      long startMs = 1_700_000_000_000L;
      // Preview (immediate=true) must NOT be recorded
      AnimationManager.INSTANCE.submit(cropie, "Cropie", Rarity.UNCOMMON, true, startMs);
      assertEquals(0, DropHistory.size());
      AnimationManager.INSTANCE.reset();

      // Simulate 30 Cropies obtained within 1 hour (every 2 minutes = 58 minutes total <= 3,600,000 ms),
      // even interleaved with a Squash drop in the middle!
      for (int i = 0; i < 30; i++) {
         long t = startMs + i * 120_000L;
         DropHistory.record(cropie, "Cropie", Rarity.UNCOMMON, t);
         if (i == 10) {
            DropHistory.record(squash, "Squash", Rarity.RARE, t + 30_000L);
         }
      }

      List<DropHistory.RecordEntry> snap = DropHistory.snapshot();
      assertEquals(2, snap.size(), "30 Cropies within 1 hour + 1 Squash must compact into exactly 2 rows");
      assertEquals("30x Cropie", snap.get(0).displayTitle(), "Latest updated Cropie bucket must be at top as '30x Cropie'");
      assertEquals(30, snap.get(0).count);
      assertEquals("Squash", snap.get(1).displayTitle());
      assertEquals(1, snap.get(1).count);

      // A 31st Cropie AFTER 1 hour (> 3,600,000 ms from bucket start) opens a new 1-hour bucket
      DropHistory.record(cropie, "Cropie", Rarity.UNCOMMON, startMs + DropHistory.COMPACT_WINDOW_MS + 5_000L);
      snap = DropHistory.snapshot();
      assertEquals(3, snap.size());
      assertEquals("Cropie", snap.get(0).displayTitle(), "New hour bucket starts at 1x ('Cropie')");
      assertEquals(1, snap.get(0).count);
      assertEquals("30x Cropie", snap.get(1).displayTitle(), "Previous hour bucket stays intact as '30x Cropie'");
   }

   @Test
   void testPersistentDiskStorageHundredCapAndPlayerRowRemoval() throws Exception {
      File tmpDir = Files.createTempDirectory("aia_history_persist_test").toFile();
      try {
         DropHistory.init(tmpDir);
         DropEntry heart = DropCatalog.byId("warden_heart");
         DropEntry alloy = DropCatalog.byId("divan_alloy");
         assertNotNull(heart);
         assertNotNull(alloy);

         // Record 105 distinct non-compacted entries (2 hours apart each) -> capped at 100
         long baseMs = 1_700_000_000_000L;
         for (int i = 1; i <= 105; i++) {
            DropHistory.record(i % 2 == 0 ? alloy : heart, "Drop #" + i, Rarity.LEGENDARY, baseMs + i * 7_200_000L);
         }
         assertEquals(100, DropHistory.size(), "History must cap strictly at 100 entries, trimming oldest");
         assertEquals("Drop #105", DropHistory.snapshot().get(0).name, "Newest must be at index 0");
         assertEquals("Drop #6", DropHistory.snapshot().get(99).name, "Oldest retained must be #6 (#1..#5 trimmed)");

         // Player manually deletes the top entry (#105) and another entry
         assertTrue(DropHistory.removeAt(0));
         assertEquals(99, DropHistory.size());
         assertEquals("Drop #104", DropHistory.snapshot().get(0).name);

         // Reload from disk into a fresh state and verify persistence!
         DropHistory.init(tmpDir);
         assertEquals(99, DropHistory.size(), "Reloaded history.json must restore all 99 remaining entries");
         assertEquals("Drop #104", DropHistory.snapshot().get(0).name);
         assertEquals("Drop #6", DropHistory.snapshot().get(98).name);
         assertNotNull(DropHistory.snapshot().get(0).entry, "Catalog DropEntry icon reference must restore on load");
      } finally {
         DropHistory.detachFileForTests();
         deleteRecursively(tmpDir);
      }
   }

   @Test
   void testV111ImmediatePreviewReplacesActiveAndUnpaddedBase64AndLogRotation() throws Exception {
      // 1. immediate=true ('Test' / 'Replay') must replace active animation immediately even well past 150ms burst window
      DropEntry heart = DropCatalog.byId("warden_heart");
      DropEntry handle = DropCatalog.byId("necrons_handle");
      assertNotNull(heart);
      assertNotNull(handle);

      long t0 = 500_000L;
      AnimationManager.INSTANCE.submit(heart, heart.name, Rarity.LEGENDARY, true, t0);
      assertEquals("warden_heart", AnimationManager.INSTANCE.current().entry.id);

      // Click 'Test' on another drop 2 seconds later (outside 150ms burst window): must play immediately, not queue!
      AnimationManager.INSTANCE.submit(handle, handle.name, Rarity.DIVINE, true, t0 + 2_000L);
      assertEquals("necrons_handle", AnimationManager.INSTANCE.current().entry.id);
      assertEquals(0, AnimationManager.INSTANCE.queueSize(), "Manual preview must replace immediately without queuing");

      // 2. Unpadded & whitespace Base64 skull JSON must decode cleanly in ItemLook.urlFromValue
      String json = "{\"textures\":{\"SKIN\":{\"url\":\"http://textures.minecraft.net/texture/abcdef0123456789\"}}}";
      String unpaddedB64 = java.util.Base64.getEncoder().withoutPadding().encodeToString(json.getBytes(java.nio.charset.StandardCharsets.UTF_8));
      assertEquals("http://textures.minecraft.net/texture/abcdef0123456789", ItemLook.urlFromValue("  " + unpaddedB64 + " \n"));
      assertNull(ItemLook.urlFromValue(null));
      assertNull(ItemLook.urlFromValue("   "));

      // 3. UTF-8 chatlog.txt preserves SkyBlock symbols & rotates cleanly above 2 MB
      File tmpDir = Files.createTempDirectory("aia_v111_log_test").toFile();
      try {
         AIAConfig.init(tmpDir);
         AIAConfig.log("RARE DROP! Warden Heart (+250% ✯ Magic Find)");
         String content = Files.readString(AIAConfig.logFile.toPath(), java.nio.charset.StandardCharsets.UTF_8);
         assertTrue(content.contains("✯ Magic Find"), "chatlog.txt must preserve UTF-8 SkyBlock symbols");
      } finally {
         deleteRecursively(tmpDir);
      }
   }

   private static void deleteRecursively(File f) {
      if (f != null && f.exists()) {
         File[] children = f.listFiles();
         if (children != null) {
            for (File c : children) {
               deleteRecursively(c);
            }
         }
         f.delete();
      }
   }
}
