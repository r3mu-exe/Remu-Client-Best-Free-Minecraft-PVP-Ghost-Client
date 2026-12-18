package dev.renderbridge.gui.zxzx.api.utils.render.pipeline;


import com.mojang.blaze3d.vertex.VertexFormat.IndexType;
import com.mojang.blaze3d.vertex.VertexFormat.DrawMode;
import com.mojang.blaze3d.systems.ProjectionType;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.util.Window;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gl.GpuSampler;
import com.mojang.blaze3d.textures.GpuTextureView;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.util.BufferAllocator;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.util.math.MatrixStack;
import com.mojang.blaze3d.vertex.VertexFormat;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import dev.renderbridge.gui.zxzx.api.system.interfaces.QuickImports;

import java.util.ArrayList;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalDouble;
import java.util.Optional;
import net.minecraft.client.texture.TextureSetup;
import net.minecraft.client.render.RawProjectionMatrix;
import net.minecraft.client.gl.DynamicUniformStorage;

public final class ZxcvRenderer implements QuickImports {
    private static final ZxcvRenderer INSTANCE = new ZxcvRenderer();
    private static final int MIN_BUFFER_SIZE = 4096;

    private final BufferAllocator allocator = new BufferAllocator(786432);
    private final List<Command> commands = new ArrayList<>();
    private final Map<VertexFormat, VertexStorage> storages = new HashMap<>();
    private final MatrixStack matrices = new MatrixStack();

    private @Nullable DynamicUniformStorage<ZxcvUniform> uniforms;
    private @Nullable RawProjectionMatrix projection;
    private final ArrayDeque<ScissorBox> scissors = new ArrayDeque<>();

    public static ZxcvRenderer getInstance() {
        return INSTANCE;
    }

    public MatrixStack matrices() {
        return matrices;
    }

    public BufferBuilder begin(RenderPipeline pipeline) {
        return new BufferBuilder(allocator, pipeline.getVertexFormatMode(), pipeline.getVertexFormat());
    }

    public void submit(BufferBuilder builder, RenderPipeline pipeline, TextureSetup texture, ZxcvUniform uniform) {
        BuiltBuffer built = builder.endNullable();
        if (built == null) return;
        commands.add(new Command(built, pipeline, texture, uniform, scissors.peek()));
    }

    public void submit(BufferBuilder builder, RenderPipeline pipeline, ZxcvUniform uniform) {
        submit(builder, pipeline, TextureSetup.empty(), uniform);
    }

    public GpuBufferSlice writeUniform(ZxcvUniform uniform) {
        if (uniforms == null) uniforms = new DynamicUniformStorage<>("zxcv Params", ZxcvUniform.SIZE, 512);
        return uniforms.write(uniform);
    }

    public void fullscreen(RenderPipeline pipeline, Framebuffer target, GpuTextureView source, GpuSampler sampler, ZxcvUniform uniform) {
        GpuBufferSlice slice = writeUniform(uniform);

        try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "zxcv post", target.getColorAttachmentView(), java.util.OptionalInt.empty(), null, OptionalDouble.empty())) {
            pass.setPipeline(pipeline);
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform(ZxcvPipelines.UBO, slice);
            pass.bindTexture("InSampler", source, sampler);
            pass.draw(0, 3);
        }
    }

    public void pushScissor(float x, float y, float width, float height) {
        float scale = (float) mc.getWindow().getScaleFactor();
        int bottom = mc.getFramebuffer().textureHeight - (int) Math.ceil((y + height) * scale);
        int left = (int) Math.floor(x * scale);
        int right = (int) Math.ceil((x + width) * scale);
        int top = mc.getFramebuffer().textureHeight - (int) Math.floor(y * scale);
        ScissorBox parent = scissors.peek();
        if (parent != null) {
            left = Math.max(left, parent.x);
            bottom = Math.max(bottom, parent.y);
            right = Math.min(right, parent.x + parent.width);
            top = Math.min(top, parent.y + parent.height);
        }
        scissors.push(new ScissorBox(left, bottom, Math.max(0, right - left), Math.max(0, top - bottom)));
    }

    public void popScissor() {
        scissors.poll();
    }

    public void flush() {
        try {
            drawCommands();
        } finally {
            finishFrame();
        }
    }

    public void finishFrame() {
        if (uniforms != null) uniforms.clear();
        for (Command command : commands) command.built.close();
        commands.clear();
        scissors.clear();
        allocator.clear();
    }

    private void drawCommands() {
        if (commands.isEmpty()) {
            return;
        }

        Window window = mc.getWindow();
        Framebuffer framebuffer = mc.getFramebuffer();
        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();

        if (projection == null) projection = new RawProjectionMatrix("zxcv");
        if (uniforms == null) uniforms = new DynamicUniformStorage<>("zxcv Params", ZxcvUniform.SIZE, 512);

        int[] baseVertices = uploadVertices(encoder);

        int maxIndices = 0;
        for (Command command : commands) maxIndices = Math.max(maxIndices, command.built.getDrawParameters().indexCount());

        RenderSystem.ShapeIndexBuffer shape = RenderSystem.getSequentialBuffer(DrawMode.QUADS);
        GpuBuffer indexBuffer = shape.getIndexBuffer(maxIndices);
        IndexType indexType = shape.getIndexType();

        RenderSystem.backupProjectionMatrix();
        try {
        float guiWidth = (float) window.getWidth() / (float) window.getScaleFactor();
        float guiHeight = (float) window.getHeight() / (float) window.getScaleFactor();
        Matrix4f projectionMatrix = new Matrix4f().setOrtho(0.0f, guiWidth, guiHeight, 0.0f, 1000.0f, 21000.0f);
        RenderSystem.setProjectionMatrix(projection.set(projectionMatrix), ProjectionType.ORTHOGRAPHIC);
        GpuBufferSlice transforms = RenderSystem.getDynamicUniforms().write(new Matrix4f().setTranslation(0f, 0f, -11000f), new Vector4f(1f, 1f, 1f, 1f), new Vector3f(), new Matrix4f());

        GpuBufferSlice[] slices = new GpuBufferSlice[commands.size()];
        for (int i = 0; i < commands.size(); i++) slices[i] = uniforms.write(commands.get(i).uniform);

        try (RenderPass pass = encoder.createRenderPass(() -> "zxcv GUI", framebuffer.getColorAttachmentView(), java.util.OptionalInt.empty(), null, OptionalDouble.empty())) {
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("DynamicTransforms", transforms);

            for (int i = 0; i < commands.size(); i++) {
                Command command = commands.get(i);

                pass.setPipeline(command.pipeline);
                pass.setVertexBuffer(0, storages.get(command.pipeline.getVertexFormat()).buffer);
                pass.setUniform(ZxcvPipelines.UBO, slices[i]);

                if (command.scissor != null) {
                    int left = Math.max(0, command.scissor.x);
                    int bottom = Math.max(0, command.scissor.y);
                    int right = Math.min(framebuffer.textureWidth, command.scissor.x + command.scissor.width);
                    int top = Math.min(framebuffer.textureHeight, command.scissor.y + command.scissor.height);
                    if (right <= left || top <= bottom) continue;
                    pass.enableScissor(left, bottom, right - left, top - bottom);
                } else {
                    pass.disableScissor();
                }

                if (command.texture.texure0() != null) pass.bindTexture("Sampler0", command.texture.texure0(), command.texture.sampler0());

                pass.setIndexBuffer(indexBuffer, indexType);
                pass.drawIndexed(baseVertices[i], 0, command.built.getDrawParameters().indexCount(), 1);
            }
        }

        } finally {
            RenderSystem.restoreProjectionMatrix();
        }
    }

    private int[] uploadVertices(CommandEncoder encoder) {
        Map<VertexFormat, Integer> sizes = new HashMap<>();
        int[] offsets = new int[commands.size()];
        int[] baseVertices = new int[commands.size()];

        for (int i = 0; i < commands.size(); i++) {
            Command command = commands.get(i);
            VertexFormat format = command.pipeline.getVertexFormat();
            int offset = sizes.getOrDefault(format, 0);

            offsets[i] = offset;
            baseVertices[i] = offset / format.getVertexSize();
            sizes.put(format, offset + command.built.getDrawParameters().vertexCount() * format.getVertexSize());
        }

        sizes.forEach((format, size) -> storages.computeIfAbsent(format, VertexStorage::new).ensureCapacity(size));

        for (int i = 0; i < commands.size(); i++) {
            Command command = commands.get(i);
            VertexFormat format = command.pipeline.getVertexFormat();
            int size = command.built.getDrawParameters().vertexCount() * format.getVertexSize();
            encoder.writeToBuffer(storages.get(format).buffer.slice(offsets[i], size), command.built.getBuffer());
        }

        return baseVertices;
    }

    private static final class VertexStorage {
        private final VertexFormat format;
        private GpuBuffer buffer;
        private int capacity;

        private VertexStorage(VertexFormat format) {
            this.format = format;
        }

        private void ensureCapacity(int size) {
            if (buffer != null && capacity >= size) return;
            if (buffer != null) buffer.close();
            capacity = Math.max(size, MIN_BUFFER_SIZE);
            buffer = RenderSystem.getDevice().createBuffer(() -> "zxcv vertices " + format, GpuBuffer.USAGE_VERTEX | GpuBuffer.USAGE_COPY_DST, capacity);
        }
    }

    private record Command(BuiltBuffer built, RenderPipeline pipeline, TextureSetup texture, ZxcvUniform uniform, @Nullable ScissorBox scissor) { }

    private record ScissorBox(int x, int y, int width, int height) { }
}
