package dev.renderbridge.feature.visual.particles;

import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.util.Identifier;
import org.joml.Matrix4f;

final class AuroraParticleRenderer {
    private static final Identifier GLOW = Identifier.of("rich", "textures/world/dashbloom.png");
    private static final Identifier GLOW_SAMPLE = Identifier.of("rich", "textures/world/dashbloomsample.png");
    static RenderLayer quads() { return AuroraParticlePipelines.QUADS; }
    static RenderLayer lines() { return AuroraParticlePipelines.LINES; }
    static RenderLayer glow() { return AuroraParticlePipelines.GLOW.apply(GLOW); }
    static RenderLayer glowSample() { return AuroraParticlePipelines.GLOW.apply(GLOW_SAMPLE); }
    static RenderLayer getQuadsLayer() { return quads(); }
    static RenderLayer getLinesLayer() { return lines(); }
    static RenderLayer getGlowLayer() { return glow(); }
    static RenderLayer getGlowLayerSecondary() { return glowSample(); }

    static void drawCube(VertexConsumer b, Matrix4f m, int color, float size) {
        float h = size / 2.0F; int r = color >> 16 & 255, g = color >> 8 & 255, bl = color & 255, a = color >>> 24;
        quad(b,m,-h,h,-h, -h,h,h, h,h,h, h,h,-h,r,g,bl,a);
        quad(b,m,-h,-h,-h, h,-h,-h, h,-h,h, -h,-h,h,r,g,bl,a);
        quad(b,m,-h,h,h, -h,-h,h, h,-h,h, h,h,h,r,g,bl,a);
        quad(b,m,-h,h,-h, h,h,-h, h,-h,-h, -h,-h,-h,r,g,bl,a);
        quad(b,m,-h,h,-h, -h,-h,-h, -h,-h,h, -h,h,h,r,g,bl,a);
        quad(b,m,h,h,-h, h,h,h, h,-h,h, h,-h,-h,r,g,bl,a);
    }
    static void drawLines(VertexConsumer b, Matrix4f m, int c, float size) {
        float h=size/2; int r=c>>16&255,g=c>>8&255,bl=c&255,a=c>>>24;
        line(b,m,-h,-h,-h,h,-h,-h,r,g,bl,a); line(b,m,h,-h,-h,h,-h,h,r,g,bl,a);
        line(b,m,h,-h,h,-h,-h,h,r,g,bl,a); line(b,m,-h,-h,h,-h,-h,-h,r,g,bl,a);
        line(b,m,-h,h,-h,h,h,-h,r,g,bl,a); line(b,m,h,h,-h,h,h,h,r,g,bl,a);
        line(b,m,h,h,h,-h,h,h,r,g,bl,a); line(b,m,-h,h,h,-h,h,-h,r,g,bl,a);
        line(b,m,-h,-h,-h,-h,h,-h,r,g,bl,a); line(b,m,h,-h,-h,h,h,-h,r,g,bl,a);
        line(b,m,h,-h,h,h,h,h,r,g,bl,a); line(b,m,-h,-h,h,-h,h,h,r,g,bl,a);
    }
    static void drawGlow(VertexConsumer b, Matrix4f m, int color, int alpha, float size) {
        int r=color>>16&255,g=color>>8&255,bl=color&255; float h=size/2;
        b.vertex(m,-h,-h,0).texture(0,0).color(r,g,bl,alpha); b.vertex(m,-h,h,0).texture(0,1).color(r,g,bl,alpha);
        b.vertex(m,h,h,0).texture(1,1).color(r,g,bl,alpha); b.vertex(m,h,-h,0).texture(1,0).color(r,g,bl,alpha);
    }
    private static void quad(VertexConsumer b, Matrix4f m,float x1,float y1,float z1,float x2,float y2,float z2,float x3,float y3,float z3,float x4,float y4,float z4,int r,int g,int bl,int a){
        b.vertex(m,x1,y1,z1).color(r,g,bl,a); b.vertex(m,x2,y2,z2).color(r,g,bl,a); b.vertex(m,x3,y3,z3).color(r,g,bl,a); b.vertex(m,x4,y4,z4).color(r,g,bl,a);
    }
    private static void line(VertexConsumer b, Matrix4f m,float x1,float y1,float z1,float x2,float y2,float z2,int r,int g,int bl,int a){
        b.vertex(m,x1,y1,z1).color(r,g,bl,a); b.vertex(m,x2,y2,z2).color(r,g,bl,a);
    }
}
