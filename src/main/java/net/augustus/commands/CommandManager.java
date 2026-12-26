package net.augustus.commands;

import net.augustus.Augustus;
import net.augustus.ClientManagers;
import net.augustus.commands.impl.*;
import net.augustus.config.ConfigManager;
import net.augustus.utils.ChatUtil;
import net.augustus.events.EventChat;
import net.augustus.events.EventManager;
import net.augustus.events.listeners.ChatListener;
import net.augustus.modules.Module;
import net.augustus.modules.misc.MidClick;
import net.minecraft.client.Minecraft;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.network.NetHandlerPlayClient;
import net.minecraft.client.network.NetworkPlayerInfo;
import net.minecraft.entity.player.EntityPlayer;
import org.lwjgl.input.Keyboard;

public class CommandManager implements ChatListener {
   public final AlertCommand alertCommand;
   private final List<Command> commands = new ArrayList<>();

   public CommandManager() {
      EventManager.getEventBus().subscribe(5, this);
      this.commands.add(new BindCommand());
      this.commands.add(new BindsCommand());
      this.commands.add(new HelpCommand());
      this.commands.add(new IgnCommand());
      this.commands.add(new ToggleCommand());
      this.commands.add(new FuckerCommand());
      this.commands.add(new ClickerCommand());
      this.commands.add(new ArrayListSuffixCommand());
      this.commands.add(new KillMessageCommand());
      this.commands.add(new FriendCommand());
      this.commands.add(new VClipCommand());
      this.commands.add(new HClipCommand());
      this.commands.add(new PathFinderCommand());
      this.commands.add(new ClientSpooferCommand());
      this.commands.add(new SpammerCommand());
      this.commands.add(new MotionModifierCommand());
      this.commands.add(new AutoRegisterCommand());
      this.commands.add(new GcCommand());
      this.commands.add(new CrashCommand());
      this.commands.add(new DeathMessageCommand());
      this.commands.add(this.alertCommand = new AlertCommand());
      this.commands.add(new PanicCommand());
      this.commands.add(new ResetBindsCommand());
      this.commands.add(new IRCChatCommand());
      this.commands.add(new CustomSkinCommand());
   }

   public void onChat(EventChat event) {
      String message = event.getMessage();
      String prefix = Augustus.getInstance().getModuleManager().clientSettings.commandPrefixes.getSelectedValue();
      if (message == null || prefix == null || prefix.isEmpty() || !message.startsWith(prefix) || message.length() <= prefix.length()) {
         return;
      }

      // Cancel before running: a command that throws must never leak into public chat.
      event.cancel();
      String[] strings = message.split(" ");

      for (Command command : this.getCommands()) {
         if (strings[0].equalsIgnoreCase(command.getCommand())) {
            try {
               command.commandAction(strings, message);
            } catch (Exception e) {
               e.printStackTrace();
               ChatUtil.sendChat3("\u00a7cCommand failed: " + strings[0] + " (" + e.getClass().getSimpleName() + ")");
            }

            Augustus.getInstance().getConfigManager().snapshotAll();
            return;
         }
      }
   }

   public List<Command> getCommands() {
      return this.commands;
   }

   /**
    * Returns command / argument completions for the current input.
    * Top-level input completes command names; input after a command completes
    * known sub-commands and dynamic values (modules, players, keys, ...).
    */
   public List<String> getCompletions(String input) {
      if (input == null) {
         return Collections.emptyList();
      }

      String prefix = Augustus.getInstance().getModuleManager().clientSettings.commandPrefixes.getSelectedValue();
      if (prefix == null || prefix.isEmpty() || !input.startsWith(prefix)) {
         return Collections.emptyList();
      }

      try {
         String rest = input.substring(prefix.length());
         int firstSpace = rest.indexOf(' ');
         if (firstSpace == -1) {
            String token = rest.toLowerCase(Locale.ROOT);
            List<String> result = new ArrayList<>();
            for (Command command : this.commands) {
               if (command.command.toLowerCase(Locale.ROOT).startsWith(token)) {
                  result.add(command.command);
               }
            }
            return result;
         }

         String commandName = rest.substring(0, firstSpace);
         Command command = this.findCommand(commandName);
         if (command == null) {
            return Collections.emptyList();
         }

         String[] args = rest.substring(firstSpace + 1).split(" ", -1);
         String currentToken = args[args.length - 1].toLowerCase(Locale.ROOT);
         List<String> options = this.getArgumentCompletions(command, args);
         if (options.isEmpty()) {
            return Collections.emptyList();
         }

         Set<String> result = new LinkedHashSet<>();
         for (String option : options) {
            if (option != null && !option.isEmpty() && option.toLowerCase(Locale.ROOT).startsWith(currentToken)) {
               result.add(option);
            }
         }
         return new ArrayList<>(result);
      } catch (Exception e) {
         e.printStackTrace();
         return Collections.emptyList();
      }
   }

   private Command findCommand(String name) {
      for (Command command : this.commands) {
         if (command.command.equalsIgnoreCase(name)) {
            return command;
         }
      }
      return null;
   }

   private List<String> getArgumentCompletions(Command command, String[] args) {
      int argIndex = args.length - 1;
      String commandName = command.command.toLowerCase(Locale.ROOT);
      if (argIndex == 0) {
         switch (commandName) {
            case "friend":
               return Arrays.asList("add", "permaAdd", "remove", "removeall", "list");
            case "bind":
               return this.getModuleNames(false);
            case "t":
               return this.getModuleNames(true);
            case "help":
               return this.getCommandNames();
            case "alert":
               return Arrays.asList("add", "remove", "clear", "list");
            case "clicker":
               return Arrays.asList("start", "stop", "abort");
            case "fucker":
               return Arrays.asList("set", "get");
            case "autoregister":
               return Arrays.asList("set", "get");
            case "pathfinder":
               return Arrays.asList("toggle", "teleportalong", "color");
            case "mm":
               return Arrays.asList("save", "load", "list");
            case "customskin":
               return Arrays.asList("set", "name", "file", "get", "reload");
            case "panic":
               return Arrays.asList("norender");
            default:
               return Collections.emptyList();
         }
      }

      if (argIndex == 1) {
         String subCommand = args[0].toLowerCase(Locale.ROOT);
         if ("friend".equals(commandName)) {
            if ("add".equals(subCommand) || "permaadd".equals(subCommand)) {
               return this.getOnlinePlayerNames();
            }
            if ("remove".equals(subCommand)) {
               return this.getFriendNames();
            }
         }

         if ("bind".equals(commandName)) {
            return this.getKeyNames();
         }

         if ("customskin".equals(commandName) && ("set".equals(subCommand) || "name".equals(subCommand))) {
            return this.getOnlinePlayerNames();
         }

         if ("autoregister".equals(commandName) && "get".equals(subCommand)) {
            return Arrays.asList("custom", "generated", "private", "private2");
         }
      }

      return Collections.emptyList();
   }

   private List<String> getCommandNames() {
      List<String> names = new ArrayList<>();
      for (Command command : this.commands) {
         names.add(command.command);
      }
      return names;
   }

   private List<String> getModuleNames(boolean hideHidden) {
      Set<String> names = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
      if (Augustus.getInstance() != null && Augustus.getInstance().getModuleManager() != null) {
         for (Module module : (Iterable<Module>)Augustus.getInstance().getModuleManager().getModules()) {
            if (module != null && (!hideHidden || !module.isHiddenInGui())) {
               String name = module.getName();
               if (name != null && !name.isEmpty()) {
                  names.add(name);
               }
            }
         }
      }
      return new ArrayList<>(names);
   }

   private List<String> getOnlinePlayerNames() {
      Set<String> names = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
      String selfName = null;
      try {
         Minecraft minecraft = Minecraft.getMinecraft();
         if (minecraft != null && minecraft.thePlayer != null) {
            EntityPlayerSP player = minecraft.thePlayer;
            selfName = player.getGameProfile() != null ? player.getGameProfile().getName() : player.getName();
            NetHandlerPlayClient connection = player.sendQueue;
            if (connection != null) {
               for (NetworkPlayerInfo info : (Iterable<NetworkPlayerInfo>)connection.getPlayerInfoMap()) {
                  if (info != null && info.getGameProfile() != null) {
                     this.addPlayerName(names, info.getGameProfile().getName());
                  }
               }
            }

            if (minecraft.theWorld != null) {
               for (EntityPlayer player2 : (Iterable<EntityPlayer>)minecraft.theWorld.playerEntities) {
                  if (player2 != null) {
                     String name = player2.getGameProfile() != null ? player2.getGameProfile().getName() : player2.getName();
                     this.addPlayerName(names, name);
                  }
               }
            }
         }
      } catch (Exception e) {
         // Return whatever online names were collected before the failure.
      }

      if (selfName != null) {
         names.remove(selfName);
      }
      return new ArrayList<>(names);
   }

   private List<String> getFriendNames() {
      Set<String> names = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
      MidClick midClick = ClientManagers.moduleManager != null ? ClientManagers.moduleManager.midClick : null;
      if (midClick != null) {
         for (Object object : midClick.friends) {
            if (object instanceof String) {
               this.addPlayerName(names, (String)object);
            }
         }
         for (Object object : midClick.savedFriendsCache) {
            if (object instanceof String) {
               this.addPlayerName(names, (String)object);
            }
         }
         for (Object object : midClick.friends2.getSet()) {
            if (object instanceof String) {
               this.addPlayerName(names, (String)object);
            }
         }
      }
      return new ArrayList<>(names);
   }

   private void addPlayerName(Set<String> names, String name) {
      if (name != null && !name.isEmpty() && name.length() <= 16) {
         names.add(name);
      }
   }

   private List<String> getKeyNames() {
      Set<String> names = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
      for (int i = 0; i < 84; i++) {
         String name = Keyboard.getKeyName(i);
         if (name != null && !name.isEmpty()) {
            names.add(name);
         }
      }
      return new ArrayList<>(names);
   }
}
