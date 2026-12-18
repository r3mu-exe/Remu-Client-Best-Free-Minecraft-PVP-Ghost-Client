package dev.renderbridge.gui.kit;

import dev.renderbridge.feature.attack.quell.settings.RegistryPickerSettingEntry;
import dev.renderbridge.gui.sidebar.Profiles;
import dev.renderbridge.render.nanovg.Renderer;
import dev.renderbridge.util.ProtectedText;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

/** Searchable image grid used by registry-backed settings. */
public final class RegistryPicker extends Control {
    private static final CharSequence SEARCH = ProtectedText.fromInts(new int[]{0x4d,0x72,0x6d,0x77,0x61,0x53,0x10,0x4b,0x4a,0x30,0x37,0x26,0x39,0x6d,0x56,0x5f});
    private static final CharSequence SELECTED = ProtectedText.fromInts(new int[]{0x6d,0x72,0x60,0x60,0x61,0x4f,0x55,0x4d});
    private final RegistryPickerSettingEntry<?> setting;
    private final Transition reveal = new Transition(0.0F, 175, 110, Transition.Easing.EASE_OUT_SETTLE, Transition.Easing.EASE_IN_CUBIC);
    private boolean open;
    private String query = "";
    private float scroll;
    private float bottomLimit = Float.MAX_VALUE;
    private List<RegistryPickerSettingEntry.Option<?>> view = List.of();
    private String viewQuery = "\u0000";
    /** Texture lookups touch NanoVG's image cache; cache the result per registry id, including misses. */
    private final Map<Identifier, Integer> images = new HashMap<>();

    public RegistryPicker(float x,float y,float width,float height,float scale,RegistryPickerSettingEntry<?> setting){super(x,y,width,height,scale);this.setting=setting;}
    public void setBottomLimit(float value){bottomLimit=value;}
    @Override public boolean capturesInput(){return open&&active&&visible;}
    @Override public void dismiss(){open=false;reveal.set(0);query="";scroll=0;}

    @Override public void draw(float mouseX,float mouseY){
        boolean hover=active&&inside(mouseX,mouseY);
        Draw.rect(x,y,width,height,px(4),hover?Theme.CONTROL_ACTIVE:Theme.FIELD);
        Draw.outline(x,y,width,height,px(4),1,open?Theme.accent(.75F):Theme.HAIRLINE);
        if (width >= px(54)) {
            CharSequence count=setting.selectedCount()+" "+SELECTED;
            UiText.drawCenteredY(UiText.fit(count,width-px(22),px(7)),x+px(7),centerY(),px(7),Theme.TEXT,false);
            Draw.icon(Icons.SEARCH,right()-px(15),centerY()-px(4),px(8),Theme.DIM);
        } else {
            Draw.icon(Icons.SEARCH,x + width / 2.0F - px(4),centerY()-px(4),px(8),hover?Theme.TEXT:Theme.DIM);
        }
    }

    private float popupWidth(){return Math.max(px(220),width);}
    private float popupHeight(){return Math.min(px(210),Math.max(px(105),bottomLimit-px(8)));}
    private float popupX(){return Math.max(px(4),right()-popupWidth());}
    private float popupY(){float below=bottom()+px(4);return below+popupHeight()<=bottomLimit?below:Math.max(px(4),y-popupHeight()-px(4));}
    private float gridTop(){return popupY()+px(34);}
    private float cardW(){return (popupWidth()-px(16))/3F;}
    private float cardH(){return px(38);}
    private boolean inPopup(double mx,double my){return mx>=popupX()&&mx<popupX()+popupWidth()&&my>=popupY()&&my<popupY()+popupHeight();}
    private boolean inSearch(double mx,double my){return mx>=popupX()+px(8)&&mx<popupX()+popupWidth()-px(8)&&my>=popupY()+px(7)&&my<popupY()+px(28);}

    private List<RegistryPickerSettingEntry.Option<?>> filtered(){
        String needle=query.trim().toLowerCase(java.util.Locale.ROOT);
        if (needle.equals(viewQuery) && !view.isEmpty()) return view;
        List<RegistryPickerSettingEntry.Option<?>> out=new ArrayList<>();
        for(Object raw:setting.options()){
            RegistryPickerSettingEntry.Option<?> option=(RegistryPickerSettingEntry.Option<?>)raw;
            if(needle.isEmpty()||option.label().toString().toLowerCase(java.util.Locale.ROOT).contains(needle)||option.id().toString().contains(needle))out.add(option);
        }
        view=List.copyOf(out);viewQuery=needle;return view;
    }
    private float maxScroll(){int rows=(filtered().size()+2)/3;return Math.max(0,rows*cardH()-(popupHeight()-px(42)));}
    private int optionAt(double mx,double my){
        if(mx<popupX()+px(5)||mx>=popupX()+popupWidth()-px(5)||my<gridTop()||my>=popupY()+popupHeight()-px(4))return -1;
        int col=(int)((mx-popupX()-px(5))/cardW());
        int row=(int)((my-gridTop()+scroll)/cardH());
        int index=row*3+Math.max(0,Math.min(2,col));
        return index<filtered().size()?index:-1;
    }

    @Override public void drawLayer(float mouseX,float mouseY){
        float shown=reveal.value();if(!open&&shown<=.01F)return;
        float px=popupX(),py=popupY(),pw=popupWidth(),ph=popupHeight();
        Opacity.with(shown,()->{
            Draw.shadow(px,py,pw,ph,this.px(7),0x88000000,this.px(12));
            Draw.bordered(px,py,pw,ph,this.px(7),Theme.POPUP,Theme.POPUP_BORDER);
            Draw.rect(px+this.px(7),py+this.px(6),pw-this.px(14),this.px(22),this.px(5),Theme.FIELD);
            Draw.icon(Icons.SEARCH,px+this.px(13),py+this.px(13),this.px(8),Theme.DIM);
            CharSequence text=query.isEmpty()?SEARCH:query;
            UiText.drawCenteredY(UiText.fit(text,pw-this.px(42),this.px(7)),px+this.px(26),py+this.px(17),this.px(7),query.isEmpty()?Theme.DIM:Theme.TEXT,false);
            List<RegistryPickerSettingEntry.Option<?>> options=filtered();
            Clip.with(px+this.px(4),gridTop(),pw-this.px(8),ph-this.px(38),()->{
                for(int i=0;i<options.size();i++){
                    int col=i%3,row=i/3;float cx=px+this.px(5)+col*cardW(),cy=gridTop()+row*cardH()-scroll;
                    if(cy+cardH()<gridTop()||cy>py+ph)continue;
                    var option=options.get(i);boolean selected=selected(option);boolean hover=i==optionAt(mouseX,mouseY);
                    Draw.rect(cx,cy,cardW()-this.px(3),cardH()-this.px(3),this.px(5),selected?Theme.CONTROL_ACTIVE:(hover?Theme.HOVER:Theme.ROW));
                    if(selected)Draw.outline(cx,cy,cardW()-this.px(3),cardH()-this.px(3),this.px(5),1,Theme.accent(.8F));
                    int image=load(option);
                    Draw.imageRounded(image,cx+this.px(6),cy+this.px(7),this.px(20),this.px(20),this.px(3),0xFFFFFFFF);
                    CharSequence label=UiText.fit(option.label(),cardW()-this.px(34),this.px(6.5F));
                    UiText.drawCenteredY(label,cx+this.px(31),cy+cardH()/2,this.px(6.5F),selected?Theme.TEXT:Theme.DIM,false);
                    if(selected)Draw.icon(Icons.CHECK,cx+cardW()-this.px(12),cy+this.px(5),this.px(7),Theme.accent(1));
                }
            });
        });
    }

    @SuppressWarnings({"rawtypes","unchecked"}) private boolean selected(RegistryPickerSettingEntry.Option<?> option){return ((RegistryPickerSettingEntry)setting).selected(option);}
    @SuppressWarnings({"rawtypes","unchecked"}) private void toggle(RegistryPickerSettingEntry.Option<?> option){((RegistryPickerSettingEntry)setting).toggle(option);viewQuery="\u0000";Profiles.save();}
    private int load(RegistryPickerSettingEntry.Option<?> option){
        return images.computeIfAbsent(option.id(),id->{
            String base="assets/"+id.getNamespace()+"/textures/";
            int image=Renderer.loadImage(base+"block/"+id.getPath()+".png");
            return image>0?image:Renderer.loadImage(base+"item/"+id.getPath()+".png");
        });
    }

    @Override public boolean click(float mx,float my,int button){
        if(!active||!visible)return false;
        if(open){
            if(inSearch(mx,my))return true;
            int index=optionAt(mx,my);if(button==0&&index>=0){toggle(filtered().get(index));return true;}
            if(!inPopup(mx,my)){dismiss();return inside(mx,my);}return true;
        }
        if(button==0&&inside(mx,my)){open=true;reveal.set(1);scroll=0;return true;}return false;
    }
    @Override public boolean key(int key,int modifiers){if(!open)return false;if(key==GLFW.GLFW_KEY_ESCAPE){dismiss();return true;}if(key==GLFW.GLFW_KEY_BACKSPACE&&!query.isEmpty()){query=query.substring(0,query.length()-1);viewQuery="\u0000";scroll=0;}return true;}
    @Override public boolean typed(char c){if(!open)return false;if(!Character.isISOControl(c)&&query.length()<64){query+=c;viewQuery="\u0000";scroll=0;}return true;}
    @Override public boolean mouseScrolled(double mx,double my,double amount){if(!open||!inPopup(mx,my))return false;scroll=Math.max(0,Math.min(scroll-(float)amount*cardH(),maxScroll()));return true;}
}
