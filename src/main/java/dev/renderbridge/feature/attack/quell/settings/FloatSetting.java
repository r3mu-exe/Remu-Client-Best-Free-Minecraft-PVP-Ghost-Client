package dev.renderbridge.feature.attack.quell.settings;
import dev.renderbridge.config.*;
public final class FloatSetting extends Setting { public final NumberSettingEntry row;
 public FloatSetting(CharSequence name,float value,float min,float max,float step){row=new NumberSettingEntry(name,min,max,value,step); row.setDescription(name);}
 public FloatSetting(CharSequence name,float value,float min,float max,float step,CharSequence unit){this(name,value,min,max,step);} public float getValue(){return row.getValueFloat();}
 public java.util.List<SettingEntry<?>> rows(){return java.util.List.of(row);}
}
