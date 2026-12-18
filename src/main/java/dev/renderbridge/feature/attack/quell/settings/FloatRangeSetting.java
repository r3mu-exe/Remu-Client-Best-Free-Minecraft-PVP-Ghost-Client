package dev.renderbridge.feature.attack.quell.settings;
import dev.renderbridge.config.*;
public final class FloatRangeSetting extends Setting { public final RangeSettingEntry row;
 public FloatRangeSetting(CharSequence name,float lower,float upper,float min,float max,float step){row=new RangeSettingEntry(name,min,max,step,lower,upper); row.setDescription(name);}
 public FloatRangeSetting(CharSequence name,float lower,float upper,float min,float max,float step,CharSequence unit){this(name,lower,upper,min,max,step);} public float getLower(){return row.getMinFloat();} public float getUpper(){return row.getMaxFloat();}
 public float sampleGaussian(){float lo=getLower(),hi=getUpper();float mean=(lo+hi)/2f,deviation=(hi-lo)/6f;return Math.max(lo,Math.min(hi,(float)(java.util.concurrent.ThreadLocalRandom.current().nextGaussian()*deviation+mean)));}
 public java.util.List<SettingEntry<?>> rows(){return java.util.List.of(row);}
}
