package dev.renderbridge.feature.attack.quell.modules;
import dev.renderbridge.config.*;
import dev.renderbridge.feature.*;
import dev.renderbridge.feature.attack.quell.event.EventBus;
import dev.renderbridge.feature.attack.quell.handlers.rotation.RotationManager;
import java.util.*;
public abstract class Module extends Feature {
    protected static final net.minecraft.client.MinecraftClient client=net.minecraft.client.MinecraftClient.getInstance();
    public final List<dev.renderbridge.feature.attack.quell.settings.Setting> settings=new ArrayList<>();
    private List<SettingEntry<?>> historical = List.of();
    private List<SettingEntry<?>> appended = List.of();
    protected Module(ModuleInfo info) { super(info.name(),info.description(),-1,FeatureCategory.ATTACK); dev.renderbridge.feature.attack.quell.QuellRuntime.ensure(); }
    public abstract void postInitialize();
    public CharSequence getSuffix() { return ""; }
    public boolean requiresMovementCorrection() { return false; }
    protected boolean isOutsideWorld() { return client.player==null || client.world==null; }
    protected RotationManager rotations() { return dev.renderbridge.feature.attack.quell.QuellRuntime.rotations; }
    protected final void finishSettings() {
        List<SettingEntry<?>> rows=new ArrayList<>();
        for(var setting:settings) rows.addAll(setting.rows());
        // Controls use Remu's layout while each value feeds the unchanged source algorithm.
        // Keep switches first, then registry pickers.  This puts the one compact searchable
        // selector directly below the main toggles rather than after every timing slider.
        rows.sort(Comparator.comparingInt(row -> row instanceof BooleanSettingEntry ? 0
                : row instanceof dev.renderbridge.feature.attack.quell.settings.RegistryPickerSettingEntry<?> ? 1
                : 2));
        getSettings().addAll(rows);
        var layout=dev.renderbridge.feature.attack.quell.init.LegacyRows.forModule(this);
        historical=layout.before();
        List<SettingEntry<?>> after=new ArrayList<>(layout.after());
        for(var row:rows)if(!historical.contains(row)&&!after.contains(row))after.add(row);
        appended=List.copyOf(after);
    }
    @Override public List<SettingEntry<?>> legacySettingOrder() { return LegacySettingOrder.build(historical,getSettings(),appended); }
    @Override public void onEnable() { EventBus.subscribe(this); super.onEnable(); }
    @Override public void onDisable() { EventBus.unsubscribe(this); super.onDisable(); }
}
