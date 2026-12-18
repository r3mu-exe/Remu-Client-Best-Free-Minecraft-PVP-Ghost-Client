package dev.renderbridge.config;
/** Dynamic choices persist their ordinal, including historical enum ordinals. */
public final class ChoiceSettingEntry extends StringSettingEntry {
    private final CharSequence[] options;
    private Runnable onChange = () -> {};
    public ChoiceSettingEntry(CharSequence name, CharSequence[] options, int initial) {
        super(name,Integer.toString(initial));
        if (options.length==0) throw new IllegalArgumentException("Empty choices");
        this.options=options.clone();
    }
    public CharSequence[] options(){return options.clone();}
    public int index(){try{return Math.max(0,Math.min(options.length-1,Integer.parseInt(value)));}catch(NumberFormatException e){return 0;}}
    public void select(int index){setValue(Integer.toString(Math.floorMod(index,options.length)));}
    public CharSequence selected(){return options[index()];}

    public void onChange(Runnable callback) {
        onChange = callback;
    }

    @Override
    public void setValue(String value) {
        super.setValue(value);
        onChange.run();
    }
}
