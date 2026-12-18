package dev.renderbridge.feature.visual;

import dev.renderbridge.gui.zxzx.client.ui.theme.basic.CrimsonTheme;

import dev.renderbridge.config.BooleanSettingEntry;
import dev.renderbridge.config.ColorSettingEntry;
import dev.renderbridge.config.ModeSettingEntry;
import dev.renderbridge.config.NumberSettingEntry;
import dev.renderbridge.event.events.GameRenderListener;
import dev.renderbridge.event.events.TickListener;
import dev.renderbridge.feature.Feature;
import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.feature.visual.particles.AuroraParticleSpawner;
import dev.renderbridge.feature.visual.particles.AuroraWorldParticle;
import dev.renderbridge.feature.visual.particles.AuroraWorldMatrices;
import dev.renderbridge.gui.GuiText;
import dev.renderbridge.util.ProtectedText;
import dev.renderbridge.util.VeilHush;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.Vec3d;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

public final class WorldParticleStyleFeature extends Feature implements TickListener, GameRenderListener {
    public enum ParticleMode {
        CUBES_3D("3D Cubes"), CROWN("Crown"), CUBE_BLAST("Cube Blast"), DOLLAR("Dollar"), HEART("Heart"),
        LIGHTNING("Lightning"), LINE("Line"), RHOMBUS("Rhombus"), SNOWFLAKE("Snowflake"), STAR("Star"),
        STAR_ALT("Star Alt"), TRIANGLE("Triangle"), GLOW("Glow"), RANDOM("Random");
        private final String label; ParticleMode(String label){this.label=label;} @Override public String toString(){return label;}
    }
    private final ModeSettingEntry<ParticleMode> mode = new ModeSettingEntry<>(ProtectedText.fromInts(new int[]{0x53,0x78,0x68,0x60}), ParticleMode.STAR, ParticleMode.class);
    private final NumberSettingEntry amount=number(ProtectedText.fromInts(new int[]{0x5f,0x7a,0x63,0x70,0x6c,0x4f}),10,500,100,1), lifetime=number(ProtectedText.fromInts(new int[]{0x52,0x7e,0x6a,0x60,0x76,0x52,0x5d,0x4c}),2,60,10,0.5), size=number(ProtectedText.fromInts(new int[]{0x4d,0x7e,0x76,0x60}),0.1,1.5,1.5,0.1), glow=number(ProtectedText.fromInts(new int[]{0x59,0x7b,0x63,0x72}),0.1,5,3,0.1);
    private final BooleanSettingEntry physics=bool(ProtectedText.fromInts(new int[]{0x4e,0x7f,0x75,0x76,0x6b,0x58,0x43}),false), randomColor=bool(ProtectedText.fromInts(new int[]{0x4c,0x76,0x62,0x61,0x6d,0x56,0x10,0x6a,0x49,0x33,0x3b,0x3f}),false), whiteOnSpawn=bool(ProtectedText.fromInts(new int[]{0x49,0x7f,0x65,0x71,0x67,0x1b,0x5f,0x47,0x6,0xc,0x24,0x2c,0x3d,0x2d}),true), whiteCenter=bool(ProtectedText.fromInts(new int[]{0x49,0x7f,0x65,0x71,0x67,0x1b,0x73,0x4c,0x48,0x2b,0x31,0x3f}),false);
    private final NumberSettingEntry red=number(ProtectedText.fromInts(new int[]{0x4c,0x72,0x68}),0,255,CrimsonTheme.PRIMARY.getRed(),1), green=number(ProtectedText.fromInts(new int[]{0x59,0x65,0x69,0x60,0x6c}),0,255,CrimsonTheme.PRIMARY.getGreen(),1), blue=number(ProtectedText.fromInts(new int[]{0x5c,0x7b,0x79,0x60}),0,255,CrimsonTheme.PRIMARY.getBlue(),1);
    /** The three channels above as one picker row: the random mode is what they hide behind. */
    private final ColorSettingEntry color = new ColorSettingEntry(GuiText.COLOR, red, green, blue)
            .visibleWhen(() -> !randomColor.getValue());
    private final List<AuroraWorldParticle> particles=new ArrayList<>();
    private Vec3d lastPlayerPos=Vec3d.ZERO, playerVelocity=Vec3d.ZERO; private double playerSpeed; private long lastSpawnAt;

    public WorldParticleStyleFeature(){
        super(ProtectedText.fromInts(new int[]{0x49,0x78,0x7e,0x69,0x66,0x6b,0x51,0x5b,0x52,0x36,0x37,0x21,0x2f,0x30}),ProtectedText.fromInts(new int[]{0x58,0x7b,0x75,0x6c,0x6c,0x5c,0x10,0x59,0x47,0x2d,0x20,0x24,0x29,0x2f,0x1d,0x2,0x4e,0xe,0xf2,0xb5,0xe6,0xe3,0xe5,0x99,0xc1,0xc0,0xd6,0xb1,0xbe}),-1,FeatureCategory.VISUAL);
        whiteCenter.setVisible(()->mode.getMode()!=ParticleMode.CUBES_3D); red.setVisible(ColorSettingEntry.channelsVisible(()->!randomColor.getValue())); green.setVisible(ColorSettingEntry.channelsVisible(()->!randomColor.getValue())); blue.setVisible(ColorSettingEntry.channelsVisible(()->!randomColor.getValue()));
        mode.setDescription("Choose the shape used for world particles.");
        amount.setDescription("Limit how many world particles can be visible at once.");
        lifetime.setDescription("Set how many seconds world particles last.");
        size.setDescription("Set the size of each world particle.");
        glow.setDescription("Set the strength of the glow around particles.");
        physics.setDescription("Make world particles react to gravity and surfaces.");
        randomColor.setDescription("Give world particles random colors.");
        whiteOnSpawn.setDescription("Start particles white before their color appears.");
        whiteCenter.setDescription("Keep the center of glowing sprites white.");
        color.setDescription("Choose the fixed color of world particles.");
        addSettings(mode,amount,lifetime,size,glow,physics,randomColor,whiteOnSpawn,whiteCenter,red,green,blue,color);
    }
    @Override public void onEnable(){eventBus.add(TickListener.class,this);eventBus.add(GameRenderListener.class,this);super.onEnable();}
    @Override public void onDisable(){eventBus.remove(TickListener.class,this);eventBus.remove(GameRenderListener.class,this);particles.clear();lastPlayerPos=Vec3d.ZERO;playerVelocity=Vec3d.ZERO;playerSpeed=0;super.onDisable();}
    @Override public void onTick(){
        if(mc.player==null||mc.world==null)return; Vec3d current=mc.player.getEntityPos();
        if(lastPlayerPos!=Vec3d.ZERO){playerVelocity=current.subtract(lastPlayerPos);playerSpeed=playerVelocity.horizontalLength();} lastPlayerPos=current;
        double despawn=AuroraParticleSpawner.getDespawnDistanceSquared(); for(AuroraWorldParticle p:particles)if(!p.isFadingOut()&&p.getHorizontalDistanceSquaredTo(current)>despawn)p.startFadeOut();
        int delay=AuroraParticleSpawner.calculateSpawnDelay(playerSpeed); long now=System.currentTimeMillis();
        if(particles.size()<amount.getValueInt()&&now-lastSpawnAt>=delay){
            int count=AuroraParticleSpawner.calculateSpawnCount(playerSpeed,particles.size(),amount.getValueInt()); long lifeMs=(long)(lifetime.getValue()*1000.0); AuroraWorldParticle.ParticleType type=particleType();
            for(int i=0;i<count&&particles.size()<amount.getValueInt();i++)particles.add(AuroraParticleSpawner.createParticle(current,playerVelocity,playerSpeed,lifeMs,type).setPhysics(physics.getValue()).setSize(size.getValueFloat())); lastSpawnAt=now;
        }
    }
    @Override public void onGameRender(GameRenderEvent event){
        if (VeilHush.mutesVista()) return;
        if(particles.isEmpty()||mc.world==null)return; VertexConsumerProvider.Immediate immediate=mc.getBufferBuilders().getEntityVertexConsumers(); Vec3d camera=mc.gameRenderer.getCamera().getCameraPos(); long now=System.currentTimeMillis(); float rotation=(float)(now%9000L)/9000.0F*360.0F;
        MatrixStack worldView = AuroraWorldMatrices.cameraView(
            mc.gameRenderer.getCamera().getYaw(), mc.gameRenderer.getCamera().getPitch());
        Iterator<AuroraWorldParticle> it=particles.iterator(); while(it.hasNext()){AuroraWorldParticle p=it.next();p.update(now);if(p.shouldRemove())it.remove();}
        int color=0xFF000000|red.getValueInt()<<16|green.getValueInt()<<8|blue.getValueInt();
        for(AuroraWorldParticle p:particles)if(p.getDistanceSquaredTo(camera)<22500.0)p.render(worldView,immediate,camera,color,rotation,mc.gameRenderer.getCamera().getYaw(),mc.gameRenderer.getCamera().getPitch(),glow.getValueFloat(),randomColor.getValue(),whiteOnSpawn.getValue(),whiteCenter.getValue());
        immediate.draw();
    }
    private AuroraWorldParticle.ParticleType particleType(){return switch(mode.getMode()){
        case CUBES_3D->AuroraWorldParticle.ParticleType.CUBE_3D;case CROWN->AuroraWorldParticle.ParticleType.CROWN;case CUBE_BLAST->AuroraWorldParticle.ParticleType.CUBE_BLAST;case DOLLAR->AuroraWorldParticle.ParticleType.DOLLAR;case HEART->AuroraWorldParticle.ParticleType.HEART;case LIGHTNING->AuroraWorldParticle.ParticleType.LIGHTNING;case LINE->AuroraWorldParticle.ParticleType.LINE;case RHOMBUS->AuroraWorldParticle.ParticleType.RHOMBUS;case SNOWFLAKE->AuroraWorldParticle.ParticleType.SNOWFLAKE;case STAR->AuroraWorldParticle.ParticleType.STAR;case STAR_ALT->AuroraWorldParticle.ParticleType.STAR_ALT;case TRIANGLE->AuroraWorldParticle.ParticleType.TRIANGLE;case GLOW->AuroraWorldParticle.ParticleType.GLOW;case RANDOM->AuroraWorldParticle.ParticleType.RANDOM;};}
    private static NumberSettingEntry number(ProtectedText n,double min,double max,double value,double step){return new NumberSettingEntry(n,min,max,value,step);} private static BooleanSettingEntry bool(ProtectedText n,boolean value){return new BooleanSettingEntry(n,value);}
}
