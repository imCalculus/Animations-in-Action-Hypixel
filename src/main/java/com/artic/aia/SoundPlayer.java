package com.artic.aia;

import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

public final class SoundPlayer {
   private static final Identifier RARE_DROP = Identifier.fromNamespaceAndPath("animationinaction", "rare_drop");
   private static final Identifier FALLBACK = Identifier.fromNamespaceAndPath("minecraft", "entity.player.levelup");
   public static volatile String lastStatus = "not played yet";
   private static volatile SimpleSoundInstance activeSound;

   private SoundPlayer() {
   }

   public static void stopCurrent() {
      Minecraft mc = Minecraft.getInstance();
      SimpleSoundInstance prev = activeSound;
      activeSound = null;
      if (mc != null && prev != null) {
         mc.execute(() -> {
            try {
               mc.getSoundManager().stop(prev);
            } catch (Throwable ignored) {
            }
         });
      }
   }

   public static void play(Rarity rarity) {
      play(rarity, null);
   }

   public static void play(Rarity rarity, Consumer<String> statusCallback) {
      if (AIAConfig.sound && AIAConfig.volume > 0.0F) {
         Minecraft mc = Minecraft.getInstance();
         if (mc == null) {
            return;
         }

         float vol = AIAConfig.volume;
         mc.execute(() -> {
            try {
               SoundManager sm = mc.getSoundManager();
               SimpleSoundInstance prev = activeSound;
               if (prev != null) {
                  sm.stop(prev);
                  activeSound = null;
               }

               if (sm.getSoundEvent(RARE_DROP) == null) {
                  lastStatus = "animationinaction:rare_drop is NOT registered, played vanilla fallback";
                  AIAConfig.log("sound: " + lastStatus);
                  SimpleSoundInstance fb = SimpleSoundInstance.forUI(SoundEvent.createVariableRangeEvent(FALLBACK), 1.0F, 1.0F);
                  activeSound = fb;
                  sm.play(fb);
               } else {
                  SimpleSoundInstance inst = SimpleSoundInstance.forUI(SoundEvent.createVariableRangeEvent(RARE_DROP), 1.0F, vol);
                  activeSound = inst;
                  sm.play(inst);
                  lastStatus = "sent to the sound engine (volume " + vol + ")";
                  AIAConfig.log("sound: " + lastStatus);
               }
            } catch (Throwable t) {
               lastStatus = "FAILED: " + t;
               AIAConfig.log("sound failed: " + t);

               try {
                  SimpleSoundInstance fb = SimpleSoundInstance.forUI(SoundEvent.createVariableRangeEvent(FALLBACK), 1.0F, 1.0F);
                  activeSound = fb;
                  mc.getSoundManager().play(fb);
               } catch (Throwable ignored) {
               }
            }

            if (statusCallback != null) {
               statusCallback.accept(lastStatus);
            }
         });
      } else {
         lastStatus = "sound is off in the config (or volume is 0)";
         if (statusCallback != null) {
            statusCallback.accept(lastStatus);
         }
      }
   }
}
