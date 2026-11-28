package com.weiter.mixin;

import com.weiter.GlContext;
import me.cortex.voxy.client.core.gl.GlPersistentMappedBuffer;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL45C;
import org.lwjgl.system.MemoryUtil;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * AMD path (issue #3): persistently mapped read buffers failed once external memory objects existed. Voxy's read
 * buffer (only DownloadStream's) becomes plain host memory, filled by {@link DownloadStreamMixin}.
 */
@Mixin(value = GlPersistentMappedBuffer.class, remap = false)
public class GlPersistentMappedBufferMixin {

    @Unique
    private boolean weiter$host;

    @Redirect(method = "<init>(JI)V", at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/GL45C;glNamedBufferStorage(IJI)V"))
    private void weiter$storage(int buffer, long size, int flags) {
        weiter$host = GlContext.amd() && (flags & GL30C.GL_MAP_READ_BIT) != 0;
        if (!weiter$host) {
            GL45C.glNamedBufferStorage(buffer, size, flags);
        }
    }

    @Redirect(method = "<init>(JI)V", at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/GL45C;nglMapNamedBufferRange(IJJI)J"))
    private long weiter$map(int buffer, long offset, long length, int access) {
        return weiter$host ? MemoryUtil.nmemAlloc(length) : GL45C.nglMapNamedBufferRange(buffer, offset, length, access);
    }

    @Redirect(method = "free", at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/GL45C;glUnmapNamedBuffer(I)Z"))
    private boolean weiter$unmap(int buffer) {
        if (weiter$host) {
            MemoryUtil.nmemFree(((GlPersistentMappedBuffer) (Object) this).addr());
            return true;
        }
        return GL45C.glUnmapNamedBuffer(buffer);
    }
}
