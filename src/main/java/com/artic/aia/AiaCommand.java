package com.artic.aia;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import java.util.List;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

public final class AiaCommand {
   private static final String USAGE = "/aia [test <id> [rarity] | history [gui|clear|remove <n>] | skip | sound | debug]";

   private AiaCommand() {
   }

   public static void register(CommandDispatcher<FabricClientCommandSource> dispatcher) {
      dispatcher.register(build("aia"));
      dispatcher.register(build("animationinaction"));
   }

   private static LiteralArgumentBuilder<FabricClientCommandSource> build(String name) {
      return ClientCommands.literal(name)
         .executes(ctx -> {
            AnimationInAction.openGuiNextTick = true;
            return 1;
         })
         .then(
            ClientCommands.literal("test")
               .executes(ctx -> {
                  test("warden_heart", null);
                  return 1;
               })
               .then(
                  ClientCommands.argument("id", StringArgumentType.word())
                     .suggests((ctx, builder) -> {
                        for (DropEntry d : DropCatalog.ALL) {
                           builder.suggest(d.id);
                        }

                        return builder.buildFuture();
                     })
                     .executes(ctx -> {
                        test(StringArgumentType.getString(ctx, "id"), null);
                        return 1;
                     })
                     .then(
                        ClientCommands.argument("rarity", StringArgumentType.word())
                           .suggests((ctx, builder) -> {
                              for (Rarity r : Rarity.values()) {
                                 builder.suggest(r.name().toLowerCase());
                              }

                              return builder.buildFuture();
                           })
                           .executes(ctx -> {
                              test(StringArgumentType.getString(ctx, "id"), StringArgumentType.getString(ctx, "rarity"));
                              return 1;
                           })
                     )
               )
         )
         .then(
            ClientCommands.literal("skip")
               .executes(ctx -> {
                  if (AnimationManager.INSTANCE.dismissCurrent()) {
                     say("§aDismissed active drop reveal.");
                  } else {
                     say("§7No active drop reveal is currently playing.");
                  }

                  return 1;
               })
         )
         .then(
            ClientCommands.literal("history")
               .executes(ctx -> {
                  List<DropHistory.RecordEntry> hist = DropHistory.snapshot();
                  if (hist.isEmpty()) {
                     say("§7No saved drops yet. Use §b/aia history gui§7 to open the Drop History panel.");
                  } else {
                     int limit = Math.min(10, hist.size());
                     say("§eSaved Drop History (§f" + hist.size() + "/100§e — showing latest " + limit + "):");

                     for (int i = 0; i < limit; i++) {
                        DropHistory.RecordEntry h = hist.get(i);
                        say("  §8#" + (i + 1) + " [" + h.timeFormatted + "] §" + h.rarity.code + h.displayTitle() + " §7(" + h.rarity.label + ")");
                     }

                     say("§7Use §b/aia history gui§7 to Replay/delete, or §b/aia history remove <#>§7.");
                  }

                  return 1;
               })
               .then(
                  ClientCommands.literal("gui")
                     .executes(ctx -> {
                        AnimationInAction.openHistoryNextTick = true;
                        return 1;
                     })
               )
               .then(
                  ClientCommands.literal("remove")
                     .then(
                        ClientCommands.argument("index", IntegerArgumentType.integer(1, DropHistory.MAX_ENTRIES))
                           .executes(ctx -> {
                              int idx = IntegerArgumentType.getInteger(ctx, "index") - 1;
                              List<DropHistory.RecordEntry> snap = DropHistory.snapshot();
                              if (idx >= 0 && idx < snap.size()) {
                                 String removedTitle = snap.get(idx).displayTitle();
                                 DropHistory.removeAt(idx);
                                 say("§aRemoved #" + (idx + 1) + " (" + removedTitle + ") from Drop History.");
                              } else {
                                 say("§cNo entry at #" + (idx + 1) + " (current history size: " + snap.size() + ").");
                              }

                              return 1;
                           })
                     )
               )
               .then(
                  ClientCommands.literal("clear")
                     .executes(ctx -> {
                        DropHistory.clear();
                        say("§aCleared all saved drop history.");
                        return 1;
                     })
               )
         )
         .then(
            ClientCommands.literal("debug")
               .executes(ctx -> {
                  AIAConfig.debug = !AIAConfig.debug;
                  AIAConfig.save();
                  say("Chat logging is now " + (AIAConfig.debug ? "§aON" : "§cOFF") + "§f -> " + AIAConfig.logFile.getPath());
                  return 1;
               })
         )
         .then(
            ClientCommands.literal("sound")
               .executes(ctx -> {
                  say("Sound requested. Sound enabled: " + AIAConfig.sound + ", volume: " + AIAConfig.volume + " (check your Master volume slider too)");
                  SoundPlayer.play(Rarity.LEGENDARY, status -> say("Result: " + status));
                  return 1;
               })
         );
   }

   private static void test(String id, String rarityName) {
      DropEntry d = DropCatalog.byId(id);
      if (d == null) {
         say("§cUnknown id. Press Tab after /aia test to see all ids.");
      } else {
         Rarity r = d.override != null ? d.override : d.defaultRarity;
         if (rarityName != null) {
            Rarity parsed = null;
            for (Rarity x : Rarity.values()) {
               if (x.name().equalsIgnoreCase(rarityName)) {
                  parsed = x;
                  break;
               }
            }

            if (parsed == null) {
               say("§cUnknown rarity '" + rarityName + "'. Press Tab to see valid rarities.");
               return;
            }

            r = parsed;
         }

         AnimationManager.INSTANCE.submit(d, d.name, r, true);
      }
   }

   static void say(String s) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player != null) {
         mc.gui.hud.getChat().addClientSystemMessage(Component.literal("§b[Animation in Action] §f" + s));
      }
   }
}
