package ml.mypals.vectorthree.mc;

import com.mojang.blaze3d.IndexType;
import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.renderer.rendertype.PreparedRenderType;

/** Draw into the caller's pass. PreparedRenderType in 26.2 would open a second pass. */
public final class Draw26 {
    private Draw26(){}
    public static void draw(PreparedRenderType type,GpuBuffer vertices,GpuBuffer indices,IndexType indexType,
                            int base,int first,int count,PrimitiveTopology mode,RenderPass pass){
        if(indices==null){
            var sequential=RenderSystem.getSequentialBuffer(mode);
            indices=sequential.getBuffer(first+count);
            indexType=sequential.type();
        }
        pass.setPipeline(type.pipeline());
        var clip=type.scissorState();
        if(clip.enabled())pass.enableScissor(clip.x(),clip.y(),clip.width(),clip.height());
        else pass.disableScissor();
        RenderSystem.bindDefaultUniforms(pass);
        pass.setUniform("DynamicTransforms",type.dynamicTransforms());
        pass.setVertexBuffer(0,vertices.slice());
        for(var tex:type.textures())pass.bindTexture(tex.name(),tex.textureView(),tex.sampler());
        pass.setIndexBuffer(indices,indexType);
        pass.drawIndexed(count,1,first,base,0);
    }
}
