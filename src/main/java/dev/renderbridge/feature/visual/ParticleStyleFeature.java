package dev.renderbridge.feature.visual;

import dev.renderbridge.gui.zxzx.client.ui.theme.basic.CrimsonTheme;

import dev.renderbridge.config.BooleanSettingEntry;
import dev.renderbridge.config.ColorSettingEntry;
import dev.renderbridge.config.ModeSettingEntry;
import dev.renderbridge.config.NumberSettingEntry;
import dev.renderbridge.event.events.AttackListener;
import dev.renderbridge.event.events.GameRenderListener;
import dev.renderbridge.event.events.PacketReceiveListener;
import dev.renderbridge.event.events.TickListener;
import dev.renderbridge.feature.Feature;
import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.feature.visual.particles.AuroraParticle3D;
import dev.renderbridge.feature.visual.particles.AuroraWorldMatrices;
import dev.renderbridge.gui.GuiText;
import dev.renderbridge.util.ProtectedText;
import dev.renderbridge.util.VeilHush;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.projectile.ArrowEntity;
import net.minecraft.entity.projectile.TridentEntity;
import net.minecraft.entity.projectile.thrown.ThrownEntity;
import net.minecraft.network.packet.s2c.play.EntityStatusS2CPacket;
import net.minecraft.util.math.Vec3d;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

public final class ParticleStyleFeature extends Feature implements AttackListener, TickListener, GameRenderListener, PacketReceiveListener {
    public enum ParticleMode {CUBES("Cubes"),CROWN("Crown"),CUBE_BLAST("Cube Blast"),DOLLAR("Dollar"),HEART("Heart"),LIGHTNING("Lightning"),LINE("Line"),RHOMBUS("Rhombus"),SNOWFLAKE("Snowflake"),STAR("Star"),STAR_ALT("Star Alt"),TRIANGLE("Triangle"),RANDOM("Random");private final String label;ParticleMode(String label){this.label=label;}@Override public String toString(){return label;}}
    public enum GlowMode {BLOOM("Bloom"),BLOOM_SAMPLE("Bloom Sample"),BOTH("Both");private final String label;GlowMode(String label){this.label=label;}@Override public String toString(){return label;}}
    private static final int[] RANDOM_COLORS={0xFFFF0000,0xFFFF7F00,0xFFFFFF00,0xFF00FF00,0xFF00FFFF,0xFF0000FF,0xFF8B00FF,0xFFFF00FF,0xFFFF1493,0xFFFFFFFF,0xFF00FF7F,0xFFFF6347};
    private final ModeSettingEntry<ParticleMode> mode=new ModeSettingEntry<>(ProtectedText.fromInts(new int[]{0x53,0x78,0x68,0x60}),ParticleMode.STAR,ParticleMode.class);
    private final ModeSettingEntry<GlowMode> glowMode=new ModeSettingEntry<>(ProtectedText.fromInts(new int[]{0x59,0x7b,0x63,0x72}),GlowMode.BLOOM_SAMPLE,GlowMode.class);
    private final BooleanSettingEntry attack=bool(ProtectedText.fromInts(new int[]{0x5f,0x63,0x78,0x64,0x61,0x50}),true),totem=bool(ProtectedText.fromInts(new int[]{0x4a,0x78,0x78,0x60,0x6f}),true),walking=bool(ProtectedText.fromInts(new int[]{0x49,0x76,0x60,0x6e,0x6b,0x55,0x57}),true),projectile=bool(ProtectedText.fromInts(new int[]{0x4e,0x65,0x63,0x6f,0x67,0x58,0x44,0x40,0x4a,0x3a}),true);
    private final NumberSettingEntry amount=number(ProtectedText.fromInts(new int[]{0x5f,0x7a,0x63,0x70,0x6c,0x4f}),10,40,40,1),walkAmount=number(ProtectedText.fromInts(new int[]{0x49,0x76,0x60,0x6e,0x22,0x7a,0x5d,0x46,0x53,0x31,0x20}),10,30,30,1),spread=number(ProtectedText.fromInts(new int[]{0x4d,0x67,0x7e,0x60,0x63,0x5f}),0.5,3,1,0.1),speed=number(ProtectedText.fromInts(new int[]{0x4d,0x67,0x69,0x60,0x66}),0.1,3,2,0.1),lifetime=number(ProtectedText.fromInts(new int[]{0x52,0x7e,0x6a,0x60,0x76,0x52,0x5d,0x4c}),0.5,10,2.5,0.1),size=number(ProtectedText.fromInts(new int[]{0x4d,0x7e,0x76,0x60}),0.1,1,1,0.1);
    private final BooleanSettingEntry randomColor=bool(ProtectedText.fromInts(new int[]{0x4c,0x76,0x62,0x61,0x6d,0x56,0x10,0x6a,0x49,0x33,0x3b,0x3f}),false); private final NumberSettingEntry red=number(ProtectedText.fromInts(new int[]{0x4c,0x72,0x68}),0,255,CrimsonTheme.PRIMARY.getRed(),1),green=number(ProtectedText.fromInts(new int[]{0x59,0x65,0x69,0x60,0x6c}),0,255,CrimsonTheme.PRIMARY.getGreen(),1),blue=number(ProtectedText.fromInts(new int[]{0x5c,0x7b,0x79,0x60}),0,255,CrimsonTheme.PRIMARY.getBlue(),1);
    /** The three channels above as one picker row: the random mode is what they hide behind. */
    private final ColorSettingEntry color = new ColorSettingEntry(GuiText.COLOR, red, green, blue)
            .visibleWhen(() -> !randomColor.getValue());
    private final List<AuroraParticle3D> particles=new ArrayList<>(); private final List<TotemEmitter> emitters=new ArrayList<>(); private float walkAccumulator;

    public ParticleStyleFeature(){super(ProtectedText.fromInts(new int[]{0x4e,0x76,0x7e,0x71,0x6b,0x58,0x5c,0x4c,0x55}),ProtectedText.fromInts(new int[]{0x5d,0x62,0x7f,0x71,0x6d,0x56,0x10,0x59,0x47,0x2d,0x20,0x24,0x29,0x2f,0x1d,0x2,0x4e,0x14,0xe5,0xe6,0xe6,0xee,0xed}),-1,FeatureCategory.VISUAL);walkAmount.setVisible(walking::getValue);red.setVisible(ColorSettingEntry.channelsVisible(()->!randomColor.getValue()));green.setVisible(ColorSettingEntry.channelsVisible(()->!randomColor.getValue()));blue.setVisible(ColorSettingEntry.channelsVisible(()->!randomColor.getValue()));
        mode.setDescription("Choose the shape of the effect particles.");
        glowMode.setDescription("Choose how the particle glow is drawn.");
        attack.setDescription("Spawn particles when you hit an entity.");
        totem.setDescription("Spawn a particle burst when a totem activates.");
        walking.setDescription("Leave a particle trail while walking.");
        projectile.setDescription("Draw a particle trail behind projectiles.");
        amount.setDescription("Set how many particles a hit spawns.");
        walkAmount.setDescription("Change how densely walking particles spawn.");
        spread.setDescription("Set how far particles scatter from their origin.");
        speed.setDescription("Set how fast spawned particles move.");
        lifetime.setDescription("Set how many seconds particles stay visible.");
        size.setDescription("Set the size of each particle.");
        randomColor.setDescription("Choose a random color for each particle.");
        color.setDescription("Choose the fixed color of the effect particles.");
        addSettings(mode,glowMode,attack,totem,walking,projectile,amount,walkAmount,spread,speed,lifetime,size,randomColor,red,green,blue,color);
    }
    @Override public void onEnable(){eventBus.add(AttackListener.class,this);eventBus.add(TickListener.class,this);eventBus.add(GameRenderListener.class,this);eventBus.add(PacketReceiveListener.class,this);super.onEnable();}
    @Override public void onDisable(){eventBus.remove(AttackListener.class,this);eventBus.remove(TickListener.class,this);eventBus.remove(GameRenderListener.class,this);eventBus.remove(PacketReceiveListener.class,this);particles.clear();emitters.clear();walkAccumulator=0;super.onDisable();}

    @Override public void onTick(){if(mc.player==null||mc.world==null)return;if(walking.getValue())walkParticles();if(projectile.getValue())projectileParticles();Iterator<TotemEmitter> eit=emitters.iterator();while(eit.hasNext()){TotemEmitter e=eit.next();e.age++;if(e.alive())totemBurst(e.entity,e.age/20f);else eit.remove();}Iterator<AuroraParticle3D> it=particles.iterator();while(it.hasNext()){AuroraParticle3D p=it.next();p.update();if(p.isDead())it.remove();}}
    private void walkParticles(){boolean moving=mc.player.getVelocity().lengthSquared()>0.0001&&!mc.player.isSneaking();if(!moving){walkAccumulator=0;return;}walkAccumulator+=walkAmount.getValueFloat()/20f;int count=(int)walkAccumulator;walkAccumulator-=count;if(count<=0)return;float yaw=mc.player.getYaw();double rad=Math.toRadians(yaw+90),offX=Math.cos(rad)*0.5,offZ=Math.sin(rad)*0.5;float spreadValue=spread.getValueFloat()*0.05f,speedValue=speed.getValueFloat();for(int i=0;i<count;i++){Vec3d pos=new Vec3d(mc.player.getX()-offX+(Math.random()-0.5)*0.3,mc.player.getY()+0.3+Math.random()*(mc.player.getHeight()-0.3),mc.player.getZ()-offZ+(Math.random()-0.5)*0.3);Vec3d velocity=new Vec3d((Math.random()-0.5)*spreadValue*speedValue,(Math.random()-0.5)*spreadValue*0.5*speedValue,(Math.random()-0.5)*spreadValue*speedValue);particles.add(make(pos,velocity,getColor(),size.getValueFloat()*0.6f,lifetime.getValueFloat()*0.5f));}}
    private void projectileParticles(){float spreadValue=spread.getValueFloat()*0.03f,speedValue=speed.getValueFloat();for(Entity entity:mc.world.getEntities()){if(!(entity instanceof ThrownEntity||entity instanceof ArrowEntity||entity instanceof TridentEntity))continue;boolean moving=Math.abs(entity.getX()-entity.lastX)>0.01||Math.abs(entity.getY()-entity.lastY)>0.01||Math.abs(entity.getZ()-entity.lastZ)>0.01||entity.getVelocity().lengthSquared()>0.01;if(!moving)continue;for(int i=0;i<2;i++){Vec3d pos=new Vec3d(entity.getX()+(Math.random()-0.5)*0.5,entity.getY()+Math.random()*entity.getHeight(),entity.getZ()+(Math.random()-0.5)*0.5);Vec3d velocity=new Vec3d((Math.random()-0.5)*2*spreadValue*speedValue,(Math.random()-0.5)*2*spreadValue*speedValue,(Math.random()-0.5)*2*spreadValue*speedValue);particles.add(make(pos,velocity,getColor(),size.getValueFloat()*0.5f,lifetime.getValueFloat()*0.3f));}}}
    @Override public void onAttack(AttackEvent event){if(!attack.getValue()||event.getTarget()==null)return;Entity target=event.getTarget();float spreadValue=spread.getValueFloat()*0.15f,speedValue=speed.getValueFloat();for(int i=0;i<amount.getValueInt();i++){Vec3d pos=new Vec3d(target.getX(),target.getY()+Math.random()*target.getHeight(),target.getZ());Vec3d velocity=new Vec3d((Math.random()-0.5)*2*spreadValue*speedValue,(Math.random()-0.5)*2*spreadValue*speedValue,(Math.random()-0.5)*2*spreadValue*speedValue);particles.add(make(pos,velocity,getColor(),size.getValueFloat(),lifetime.getValueFloat()));}}
    @Override public void onPacketReceive(PacketReceiveEvent event){if(!totem.getValue()||mc.world==null||!(event.packet instanceof EntityStatusS2CPacket packet)||packet.getStatus()!=35)return;Entity entity=packet.getEntity(mc.world);if(entity!=null)emitters.add(new TotemEmitter(entity));}
    private void totemBurst(Entity entity,float progress){if(entity==null||entity.isRemoved())return;float spreadMultiplier=1-progress*0.5f,spreadValue=spread.getValueFloat(),speedValue=speed.getValueFloat();int[] colors={0xFF7CFC00,0xFFFFD700,0xFF32CD32,0xFFFFA500,0xFF00FF00,0xFFADFF2F};for(int i=0;i<4;i++){double d=Math.random()*2-1,e=Math.random()*2-1,f=Math.random()*2-1;if(d*d+e*e+f*f>1)continue;Vec3d pos=new Vec3d(entity.getX()+d*entity.getWidth()*0.5,entity.getBodyY(0.5)+e*entity.getHeight()*0.5,entity.getZ()+f*entity.getWidth()*0.5);double velocityScale=spreadValue*0.18*spreadMultiplier*speedValue,up=(Math.random()<0.4?0.15+Math.random()*0.2:0.03+Math.random()*0.07)*speedValue;particles.add(make(pos,new Vec3d(d*velocityScale,up,f*velocityScale),colors[(int)(Math.random()*colors.length)],size.getValueFloat()*0.8f,lifetime.getValueFloat()*0.8f).setVelocityMultiplier(0.98f));}}
    @Override public void onGameRender(GameRenderEvent event){if(VeilHush.mutesVista())return;if(particles.isEmpty())return;VertexConsumerProvider.Immediate immediate=mc.getBufferBuilders().getEntityVertexConsumers();MatrixStack worldView=AuroraWorldMatrices.cameraView(mc.gameRenderer.getCamera().getYaw(),mc.gameRenderer.getCamera().getPitch());for(AuroraParticle3D p:particles)p.render(worldView,immediate,7.5f,event.delta);immediate.draw();}
    private AuroraParticle3D make(Vec3d pos,Vec3d velocity,int color,float scale,float life){return new AuroraParticle3D(pos,velocity,color,scale,life).setGravity(0.004f).setVelocityMultiplier(0.99f).setMode(particleMode()).setGlowMode(particleGlow());}
    private int getColor(){return randomColor.getValue()?RANDOM_COLORS[ThreadLocalRandom.current().nextInt(RANDOM_COLORS.length)]:0xFF000000|red.getValueInt()<<16|green.getValueInt()<<8|blue.getValueInt();}
    private AuroraParticle3D.ParticleMode particleMode(){return switch(mode.getMode()){case CUBES->AuroraParticle3D.ParticleMode.CUBES;case CROWN->AuroraParticle3D.ParticleMode.CROWN;case CUBE_BLAST->AuroraParticle3D.ParticleMode.CUBE_BLAST;case DOLLAR->AuroraParticle3D.ParticleMode.DOLLAR;case HEART->AuroraParticle3D.ParticleMode.HEART;case LIGHTNING->AuroraParticle3D.ParticleMode.LIGHTNING;case LINE->AuroraParticle3D.ParticleMode.LINE;case RHOMBUS->AuroraParticle3D.ParticleMode.RHOMBUS;case SNOWFLAKE->AuroraParticle3D.ParticleMode.SNOWFLAKE;case STAR->AuroraParticle3D.ParticleMode.STAR;case STAR_ALT->AuroraParticle3D.ParticleMode.STAR_ALT;case TRIANGLE->AuroraParticle3D.ParticleMode.TRIANGLE;case RANDOM->AuroraParticle3D.ParticleMode.RANDOM;};}
    private AuroraParticle3D.GlowMode particleGlow(){return switch(glowMode.getMode()){case BLOOM->AuroraParticle3D.GlowMode.BLOOM;case BLOOM_SAMPLE->AuroraParticle3D.GlowMode.BLOOM_SAMPLE;case BOTH->AuroraParticle3D.GlowMode.BOTH;};}
    private static NumberSettingEntry number(ProtectedText n,double min,double max,double value,double step){return new NumberSettingEntry(n,min,max,value,step);}private static BooleanSettingEntry bool(ProtectedText n,boolean value){return new BooleanSettingEntry(n,value);}private static final class TotemEmitter{final Entity entity;int age;TotemEmitter(Entity entity){this.entity=entity;}boolean alive(){return age<20&&entity!=null&&!entity.isRemoved();}}
}
