package dev.renderbridge.config;
import java.util.*;
/** Explicit multi-selection. An empty set is meaningful and is never filled implicitly. */
public final class SelectionSettingEntry extends StringSettingEntry {
    private final List<String> keys;
    private final List<CharSequence> labels;
    public SelectionSettingEntry(CharSequence name,List<String> keys,List<CharSequence> labels){
        super(name,"");
        if(keys.size()!=labels.size())throw new IllegalArgumentException("Mismatched choices");
        this.keys=List.copyOf(keys);this.labels=List.copyOf(labels);
    }
    public List<String> keys(){return keys;}
    public List<CharSequence> labels(){return labels;}
    public Set<String> selectedKeys(){Set<String> result=new LinkedHashSet<>();if(value!=null&&!value.isEmpty())for(String key:value.split(","))if(keys.contains(key))result.add(key);return result;}
    public int count(){return selectedKeys().size();}
    public boolean isSelected(int index){return index>=0&&index<keys.size()&&selectedKeys().contains(keys.get(index));}
    public void setSelected(int index,boolean selected){if(index<0||index>=keys.size())return;var set=selectedKeys();if(selected)set.add(keys.get(index));else set.remove(keys.get(index));setValue(String.join(",",set));}
}
