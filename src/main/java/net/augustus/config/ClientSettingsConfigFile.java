package net.augustus.config;

import net.augustus.modules.AbstractFeature;
import net.augustus.settings.property.BooleanProperty;

public class ClientSettingsConfigFile extends AbstractFeatureConfigFile {
   public static final AbstractFeature abstractFeature = new AbstractFeature(null);
   /**
    * Client-wide switch for named config handling. When enabled, loading a config also applies the
    * settings and enabled state of render-category modules, which normally keep their local values.
    */
   public static final BooleanProperty LOAD_RENDER_PARAMETERS = new BooleanProperty(abstractFeature, "LoadRenderParametersFromConfigs", false);

   public static boolean loadsRenderParametersFromConfigs() {
      return (Boolean)LOAD_RENDER_PARAMETERS.getValue();
   }

   @Override
   public String getSubDirectory() {
      return "settings";
   }

   @Override
   public String getName() {
      return "Client_Settings";
   }

   public ClientSettingsConfigFile() {
      super(new AbstractFeature[]{abstractFeature});
   }

   @Override
   public boolean alwaysReserializeOnSave() {
      return true;
   }
}
