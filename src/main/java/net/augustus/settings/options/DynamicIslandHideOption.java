package net.augustus.settings.options;

import net.augustus.settings.SelectableOption;

public enum DynamicIslandHideOption implements SelectableOption {
   IDLE("Idle"),
   NOT_PLAYING("NotPlaying");

   private final String name;
   private boolean selected;

   DynamicIslandHideOption(String name) {
      this.name = name;
   }

   @Override
   public String getName() {
      return this.name;
   }

   @Override
   public boolean isSelected() {
      return this.selected;
   }

   @Override
   public void setSelected(boolean selected) {
      this.selected = selected;
   }
}