package dev.renderbridge.feature.attack.quell.settings;
import dev.renderbridge.config.*;
public final class BooleanSetting extends Setting { public final BooleanSettingEntry row;
 public BooleanSetting(CharSequence name, boolean value){row=new BooleanSettingEntry(name,value); row.setDescription(name);}
  public boolean getValue(){return row.getValue();}
 public java.util.List<SettingEntry<?>> rows(){return java.util.List.of(row);}
}
