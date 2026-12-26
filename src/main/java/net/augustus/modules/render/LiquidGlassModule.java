package net.augustus.modules.render;

import java.awt.Color;
import net.augustus.modules.Categorys;
import net.augustus.modules.Module;
import net.augustus.settings.DoubleValue;

public class LiquidGlassModule extends Module {
   public final DoubleValue edgeWidth;
   public final DoubleValue edgeShare;
   public final DoubleValue distortion;
   public final DoubleValue maxGrowth;
   public final DoubleValue zoom;
   public final DoubleValue dispersion;
   public final DoubleValue blur;
   public final DoubleValue saturation;
   public final DoubleValue shine;
   public final DoubleValue border;
   public final DoubleValue shadowAlpha;
   public final DoubleValue shadowSize;

   public LiquidGlassModule() {
      super("LiquidGlass", "LiquidGlass", new Color(170, 181, 182, 255), Categorys.RENDER);
      this.edgeWidth = new DoubleValue(this, "EdgeWidth", 1.0, 0.2, 3.0, 2);
      this.edgeShare = new DoubleValue(this, "EdgeShare", 0.35, 0.0, 1.0, 2);
      this.distortion = new DoubleValue(this, "Distortion", 1.0, 0.0, 3.0, 2);
      this.maxGrowth = new DoubleValue(this, "MaxGrowth", 2.0, 1.0, 4.0, 2);
      this.zoom = new DoubleValue(this, "Zoom", 1.0, 0.8, 1.3, 2);
      this.dispersion = new DoubleValue(this, "Dispersion", 1.0, 0.0, 3.0, 2);
      this.blur = new DoubleValue(this, "Blur", 1.0, 0.0, 3.0, 2);
      this.saturation = new DoubleValue(this, "Saturation", 1.0, 0.0, 2.0, 2);
      this.shine = new DoubleValue(this, "Shine", 1.0, 0.0, 3.0, 2);
      this.border = new DoubleValue(this, "Border", 1.0, 0.0, 3.0, 2);
      this.shadowAlpha = new DoubleValue(this, "ShadowAlpha", 1.0, 0.0, 3.0, 2);
      this.shadowSize = new DoubleValue(this, "ShadowSize", 1.0, 0.2, 3.0, 2);
      this.setToggled(true, false);
   }

   @Override
   public void onEnable() {
   }

   @Override
   public void onDisable() {
   }

   @Override
   public void updateEventSubscriptions() {
   }
}
