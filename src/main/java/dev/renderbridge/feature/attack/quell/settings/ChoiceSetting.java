package dev.renderbridge.feature.attack.quell.settings;
import dev.renderbridge.config.*;
import dev.renderbridge.util.ProtectedText;
public final class ChoiceSetting extends Setting {
    public final ChoiceSettingEntry row;
    public ChoiceSetting(CharSequence name,CharSequence selected,CharSequence[] options) { row=new ChoiceSettingEntry(name,options,0); for(int i=0;i<options.length;i++) if(ProtectedText.equalsIgnoreCase(options[i],selected)) row.select(i); row.setDescription(name); }
    public boolean isSelected(CharSequence value) { return ProtectedText.equalsIgnoreCase(row.options()[row.index()],value); }
    public java.util.List<SettingEntry<?>> rows(){return java.util.List.of(row);}
}
