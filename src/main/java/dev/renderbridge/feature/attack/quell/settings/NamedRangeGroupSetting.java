package dev.renderbridge.feature.attack.quell.settings;
import dev.renderbridge.feature.attack.quell.settings.range.NamedRange;
import dev.renderbridge.config.*;
import dev.renderbridge.util.CharSequences;
import java.util.*;
public final class NamedRangeGroupSetting extends Setting {
    private final List<NamedRange> ranges; private final List<int[]> orders=new ArrayList<>();
    private final ChoiceSettingEntry order; private float maximum;
    public NamedRangeGroupSetting(CharSequence name,NamedRange... entries){ranges=List.of(entries); permute(new int[entries.length],new boolean[entries.length],0);CharSequence[] labels=new CharSequence[orders.size()];for(int i=0;i<labels.length;i++){CharSequence label="";for(int j:orders.get(i))label=CharSequences.concat(label,label.length()==0?"":" > ",ranges.get(j).getLabel());labels[i]=label;}order=new ChoiceSettingEntry(name,labels,0);}
    private void permute(int[] order,boolean[] used,int depth){if(depth==order.length){orders.add(order.clone());return;}for(int i=0;i<used.length;i++)if(!used[i]){used[i]=true;order[depth]=i;permute(order,used,depth+1);used[i]=false;}}
    public NamedRangeGroupSetting bounds(CharSequence label,float min,float max,float step,CharSequence unit){maximum=max;for(var range:ranges)range.bounds(min,max,step);return this;}
    public NamedRangeGroupSetting band(CharSequence name,float min,float max){return this;} // Preset shortcuts; all bands remain selectable with the two handles.
    public List<NamedRange> getRanges(){return Arrays.stream(orders.get(order.index())).mapToObj(ranges::get).toList();}
    public boolean contains(NamedRange range,float value){if(value<range.getLower())return false;return !(range.getUpper()<maximum)||value<range.getUpper();}
    public List<SettingEntry<?>> rows(){List<SettingEntry<?>> rows=new ArrayList<>();rows.add(order);for(var range:ranges){rows.add(range.enabled);rows.add(range.range);}return rows;}
}
