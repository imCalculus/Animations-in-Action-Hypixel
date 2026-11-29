package com.artic.aia;

import com.mojang.authlib.properties.Property;
import java.util.Collection;
import java.util.LinkedList;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ResolvableProfile;

public class AnimationManager {
   public static final AnimationManager INSTANCE = new AnimationManager();
   public static final long BURST_WINDOW_MS = 150L;
   private static final int MAX_WAIT_TICKS = 10;
   private final LinkedList<DropAnimation> queue = new LinkedList<>();
   private volatile DropAnimation current;
   private long burstStartMs = -1L;
   private int warmIdx;
   private int warmTick;

   public void submit(DropEntry entry, String name, Rarity rarity, boolean immediate) {
      this.submit(entry, name, rarity, immediate, System.currentTimeMillis());
   }

   public synchronized void submit(DropEntry entry, String name, Rarity rarity, boolean immediate, long nowMs) {
      Rarity resolvedRarity = rarity != null ? rarity : (entry != null ? entry.effectiveDefault() : Rarity.COMMON);
      if (!immediate) {
         DropHistory.record(entry, name, resolvedRarity, nowMs);
      }

      DropAnimation incoming = this.build(entry, name, resolvedRarity);

      if (this.current != null && this.current.finished(nowMs)) {
         this.current = null;
      }

      if (immediate) {
         incoming.startMs = nowMs;
         this.current = incoming;
         this.burstStartMs = -1L;
         SoundPlayer.play(this.current.rarity);
      } else if (this.current == null) {
         incoming.startMs = nowMs;
         this.current = incoming;
         this.burstStartMs = nowMs;
         SoundPlayer.play(this.current.rarity);
      } else if (this.burstStartMs >= 0L && nowMs - this.burstStartMs <= BURST_WINDOW_MS) {
         if (comparePriority(incoming.entry, incoming.rarity, this.current.entry, this.current.rarity) > 0) {
            incoming.startMs = nowMs;
            this.current = incoming;
            SoundPlayer.play(this.current.rarity);
         }
      } else {
         this.enqueue(incoming);
      }
   }

   public static int comparePriority(DropEntry aEntry, Rarity aRarity, DropEntry bEntry, Rarity bRarity) {
      Rarity effA = aRarity != null ? aRarity : (aEntry != null ? aEntry.effectiveDefault() : Rarity.COMMON);
      Rarity effB = bRarity != null ? bRarity : (bEntry != null ? bEntry.effectiveDefault() : Rarity.COMMON);
      int cmp = Integer.compare(effA.ordinal(), effB.ordinal());
      if (cmp != 0) {
         return cmp;
      }

      int tierA = tierPriority(aEntry);
      int tierB = tierPriority(bEntry);
      cmp = Integer.compare(tierA, tierB);
      if (cmp != 0) {
         return cmp;
      }

      Rarity defA = aEntry != null && aEntry.defaultRarity != null ? aEntry.defaultRarity : effA;
      Rarity defB = bEntry != null && bEntry.defaultRarity != null ? bEntry.defaultRarity : effB;
      cmp = Integer.compare(defA.ordinal(), defB.ordinal());
      if (cmp != 0) {
         return cmp;
      }

      int idxA = aEntry != null ? DropCatalog.ALL.indexOf(aEntry) : Integer.MAX_VALUE;
      int idxB = bEntry != null ? DropCatalog.ALL.indexOf(bEntry) : Integer.MAX_VALUE;
      if (idxA < 0) {
         idxA = Integer.MAX_VALUE;
      }
      if (idxB < 0) {
         idxB = Integer.MAX_VALUE;
      }
      return Integer.compare(idxB, idxA);
   }

   private static int tierPriority(DropEntry e) {
      if (e == null) {
         return 0;
      }
      String id = e.id != null ? e.id.toLowerCase() : "";
      String name = e.name != null ? e.name.toLowerCase() : "";
      if (id.contains("rune") || name.contains("rune")) {
         return 0;
      }
      if (id.contains("catalyst") || name.contains("catalyst")) {
         return 1;
      }
      if (e.book) {
         return 2;
      }
      return 3;
   }

   public synchronized DropAnimation current() {
      return this.current;
   }

   public synchronized boolean isPlaying() {
      return this.current != null && !this.current.finished(System.currentTimeMillis());
   }

   public boolean dismissCurrent() {
      return this.dismissCurrent(System.currentTimeMillis());
   }

   public synchronized boolean dismissCurrent(long nowMs) {
      if (this.current != null && !this.current.finished(nowMs)) {
         this.current = null;
         this.burstStartMs = -1L;
         SoundPlayer.stopCurrent();
         return true;
      } else {
         if (this.current != null) {
            this.current = null;
         }
         return false;
      }
   }

   public synchronized int queueSize() {
      return this.queue.size();
   }

   public synchronized void reset() {
      this.queue.clear();
      this.current = null;
      this.burstStartMs = -1L;
   }

   private void enqueue(DropAnimation a) {
      if (this.queue.size() < Math.max(1, AIAConfig.queueLimit)) {
         this.queue.add(a);
      }
   }

   private DropAnimation build(DropEntry e, String name, Rarity rarity) {
      ItemLook look = e != null ? e.look : null;
      Visual visual = null;
      boolean fromInv = false;
      if (e != null && e.preferInventory) {
         ItemStack st = this.findInInventory(e, name);
         if (st != null) {
            visual = fromStack(st);
            fromInv = true;
         }
      }

      if (visual == null && look != null) {
         if (look.mode() == ItemLook.Mode.VOXEL) {
            VoxelModel vox = VoxelModel.get(look);
            if (vox != null) {
               visual = Visual.voxel(vox);
            } else if (Minecraft.getInstance() != null) {
               try {
                  visual = Visual.item(look.fallbackStack());
               } catch (Throwable ignored) {
               }
            }
         } else {
            visual = Visual.head(look.headKey());
         }
      }

      DropAnimation anim = new DropAnimation(e, name, rarity, visual);
      anim.inventoryResolved = fromInv || e == null || !e.preferInventory;
      return anim;
   }

   private static Visual fromStack(ItemStack st) {
      if (st.is(Items.PLAYER_HEAD)) {
         String key = headKeyOf(st);
         if (key != null) {
            HeadTextures.warm(key);
            return Visual.head(key);
         }
      }

      ItemStack one = st.copy();
      one.setCount(1);
      return Visual.item(one);
   }

   private static String headKeyOf(ItemStack st) {
      try {
         ResolvableProfile profile = st.get(DataComponents.PROFILE);
         if (profile == null) {
            return null;
         }

         Collection<Property> props = profile.partialProfile().properties().get("textures");
         if (props == null) {
            return null;
         }

         for (Property pr : props) {
            String value = propertyValue(pr);
            if (value != null && !value.isEmpty()) {
               String url = ItemLook.urlFromValue(value);
               if (url != null) {
                  return "url:" + url;
               }
            }
         }
      } catch (Throwable t) {
         AIAConfig.log("could not read head texture from inventory stack: " + t);
      }

      return null;
   }

   private static String propertyValue(Property p) {
      try {
         return (String)p.getClass().getMethod("value").invoke(p);
      } catch (Throwable ignored) {
         try {
            return (String)p.getClass().getMethod("getValue").invoke(p);
         } catch (Throwable ignored2) {
            return null;
         }
      }
   }

   public synchronized void tick(Minecraft mc) {
      if (mc.player != null && mc.level != null || mc.gui.screen() instanceof ConfigScreen) {
         if ((++this.warmTick & 1) == 0 && this.warmIdx < DropCatalog.ALL.size()) {
            DropEntry d = DropCatalog.ALL.get(this.warmIdx++);
            if (d.enabled && d.look.headKey() != null) {
               HeadTextures.warm(d.look.headKey());
            }
         }

         long now = System.currentTimeMillis();
         if (this.current != null && this.current.finished(now)) {
            this.current = null;
         }

         if (this.current != null && !this.current.inventoryResolved) {
            this.current.invTicksChecked++;
            ItemStack st = this.findInInventory(this.current.entry, this.current.name);
            if (st != null) {
               this.current.visual = fromStack(st);
               this.current.inventoryResolved = true;
            } else if (this.current.invTicksChecked >= MAX_WAIT_TICKS) {
               this.current.inventoryResolved = true;
            }
         }

         if (this.current == null && !this.queue.isEmpty()) {
            this.current = this.queue.poll();
            this.current.startMs = now;
            this.burstStartMs = now;
            if (!this.current.inventoryResolved) {
               ItemStack st = this.findInInventory(this.current.entry, this.current.name);
               if (st != null) {
                  this.current.visual = fromStack(st);
                  this.current.inventoryResolved = true;
               }
            }

            SoundPlayer.play(this.current.rarity);
         }
      } else {
         this.queue.clear();
         this.current = null;
         this.burstStartMs = -1L;
         this.warmIdx = 0;
      }
   }

   public void draw(GuiGraphicsExtractor ctx, int w, int h) {
      DropAnimation a = this.current;
      if (a != null && !a.finished(System.currentTimeMillis())) {
         a.render(ctx, w, h);
      }
   }

   private static String strip(String s) {
      String r = ChatFormatting.stripFormatting(s);
      return r == null ? "" : r.trim();
   }

   private ItemStack findInInventory(DropEntry entry, String name) {
      Minecraft mc = Minecraft.getInstance();
      if (mc == null || mc.player == null || name == null) {
         return null;
      } else {
         String want = name.toLowerCase();
         boolean usePattern = entry != null && entry.pattern != null && !entry.generic;

         for (ItemStack st : mc.player.getInventory().getNonEquipmentItems()) {
            if (st != null && !st.isEmpty()) {
               String n = strip(st.getHoverName().getString());
               String nl = n.toLowerCase();
               if (nl.equals(want) || want.length() > 3 && nl.contains(want)) {
                  return st.copy();
               }

               if (usePattern && entry.pattern.matcher(n).find()) {
                  return st.copy();
               }
            }
         }

         return null;
      }
   }
}
