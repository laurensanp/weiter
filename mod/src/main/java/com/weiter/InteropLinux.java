package com.weiter;

import com.weiter.mixin.VulkanGpuTextureAccessor;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.backend.vulkan.VulkanDevice;
import it.unimi.dsi.fastutil.ints.Int2LongOpenHashMap;
import java.nio.IntBuffer;
import java.nio.LongBuffer;
import java.util.Set;
import org.lwjgl.PointerBuffer;
import org.lwjgl.opengl.EXTMemoryObject;
import org.lwjgl.opengl.EXTMemoryObjectFD;
import org.lwjgl.opengl.EXTSemaphore;
import org.lwjgl.opengl.EXTSemaphoreFD;
import org.lwjgl.opengl.GL45C;
import org.lwjgl.opengl.GLCapabilities;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.linux.UNISTD;
import org.lwjgl.util.vma.Vma;
import org.lwjgl.util.vma.VmaAllocationCreateInfo;
import org.lwjgl.util.vma.VmaAllocationInfo;
import org.lwjgl.util.vma.VmaPoolCreateInfo;
import org.lwjgl.vulkan.KHRExternalMemoryFd;
import org.lwjgl.vulkan.KHRExternalSemaphoreFd;
import org.lwjgl.vulkan.VK11;
import org.lwjgl.vulkan.VkDevice;
import org.lwjgl.vulkan.VkExportMemoryAllocateInfo;
import org.lwjgl.vulkan.VkExportSemaphoreCreateInfo;
import org.lwjgl.vulkan.VkExternalMemoryImageCreateInfo;
import org.lwjgl.vulkan.VkImageCreateInfo;
import org.lwjgl.vulkan.VkMemoryGetFdInfoKHR;
import org.lwjgl.vulkan.VkSemaphoreCreateInfo;
import org.lwjgl.vulkan.VkSemaphoreGetFdInfoKHR;

/** {@link InteropImpl} over opaque file descriptors (EXT_memory_object_fd / EXT_semaphore_fd). */
final class InteropLinux implements InteropImpl {

    private static final int HANDLE_OPAQUE_FD = VK11.VK_EXTERNAL_MEMORY_HANDLE_TYPE_OPAQUE_FD_BIT;
    private static final int VMA_DEDICATED = Vma.VMA_ALLOCATION_CREATE_DEDICATED_MEMORY_BIT;

    private final Int2LongOpenHashMap pools = new Int2LongOpenHashMap();
    private VkExportMemoryAllocateInfo exportAllocate;

    @Override
    public boolean supported(VulkanDevice device) {
        return device != null && device.vkDevice().getCapabilities().VK_KHR_external_memory_fd
            && device.vkDevice().getCapabilities().VK_KHR_external_semaphore_fd;
    }

    @Override
    public boolean glSupported(GLCapabilities caps) {
        return caps.GL_EXT_memory_object && caps.GL_EXT_memory_object_fd && caps.GL_EXT_semaphore
            && caps.GL_EXT_semaphore_fd;
    }

    @Override
    public Set<String> deviceExtensions() {
        return Set.of(KHRExternalMemoryFd.VK_KHR_EXTERNAL_MEMORY_FD_EXTENSION_NAME,
            KHRExternalSemaphoreFd.VK_KHR_EXTERNAL_SEMAPHORE_FD_EXTENSION_NAME);
    }

    @Override
    public void prepareExport(long vma, VkImageCreateInfo image, VmaAllocationCreateInfo allocation, MemoryStack stack) {
        VkExternalMemoryImageCreateInfo external = VkExternalMemoryImageCreateInfo.calloc(stack).sType$Default()
            .handleTypes(HANDLE_OPAQUE_FD);
        external.pNext(image.pNext());
        image.pNext(external.address());
        IntBuffer typeIndex = stack.mallocInt(1);
        int result = Vma.vmaFindMemoryTypeIndexForImageInfo(vma, image, allocation, typeIndex);
        if (result != 0) {
            throw new IllegalStateException("WEITER: no memory type for a shared image (" + result + ")");
        }
        long pool = pools.get(typeIndex.get(0));
        if (pool == 0L) {
            if (exportAllocate == null) {
                exportAllocate = VkExportMemoryAllocateInfo.calloc().sType$Default().handleTypes(HANDLE_OPAQUE_FD);
            }
            VmaPoolCreateInfo poolInfo = VmaPoolCreateInfo.calloc(stack).memoryTypeIndex(typeIndex.get(0))
                .pMemoryAllocateNext(exportAllocate.address());
            PointerBuffer poolHandle = stack.mallocPointer(1);
            result = Vma.vmaCreatePool(vma, poolInfo, poolHandle);
            if (result != 0) {
                throw new IllegalStateException("WEITER: export pool failed (" + result + ")");
            }
            pool = poolHandle.get(0);
            pools.put(typeIndex.get(0), pool);
        }
        allocation.pool(pool).flags(allocation.flags() | VMA_DEDICATED);
    }

    @Override
    public Interop.SharedTexture createTexture(String label, int usage, GpuFormat format, int glFormat, int width, int height) {
        int stale = GL45C.glGetError();
        if (stale != 0) {
            // An earlier call's error, not this import's (-Dweiter.glDebug=true names it).
            Weiter.LOGGER.warn("WEITER: GL error {} left before importing {}", stale, label);
        }
        GpuTexture texture;
        Interop.exportNext = true;
        try {
            texture = RenderSystem.getDevice().createTexture(label, usage, format, width, height, 1, 1);
        } finally {
            Interop.exportNext = false;
        }
        VulkanDevice device = Interop.device();
        try (MemoryStack stack = MemoryStack.stackPush()) {
            VmaAllocationInfo info = VmaAllocationInfo.calloc(stack);
            Vma.vmaGetAllocationInfo(device.vma(), ((VulkanGpuTextureAccessor) texture).weiter$vmaAllocation(), info);
            VkMemoryGetFdInfoKHR fdInfo = VkMemoryGetFdInfoKHR.calloc(stack).sType$Default()
                .memory(info.deviceMemory()).handleType(HANDLE_OPAQUE_FD);
            IntBuffer fd = stack.mallocInt(1);
            check(KHRExternalMemoryFd.vkGetMemoryFdKHR(device.vkDevice(), fdInfo, fd), "memory fd");
            // Dedicated allocation: the memory object is exactly this image, at offset 0.
            long size = info.offset() + info.size();
            int memory = EXTMemoryObject.glCreateMemoryObjectsEXT();
            try {
                EXTMemoryObject.glMemoryObjectParameterivEXT(memory, EXTMemoryObject.GL_DEDICATED_MEMORY_OBJECT_EXT,
                    new int[] {GL45C.GL_TRUE});
                EXTMemoryObjectFD.glImportMemoryFdEXT(memory, size, EXTMemoryObjectFD.GL_HANDLE_TYPE_OPAQUE_FD_EXT, fd.get(0));
            } catch (Throwable t) {
                closeHandle(fd.get(0));
                throw t;
            }
            // A successful import hands the fd to OpenGL, so it is not closed here.
            int glTexture = GL45C.glCreateTextures(GL45C.GL_TEXTURE_2D);
            GL45C.glTextureParameteri(glTexture, EXTMemoryObject.GL_TEXTURE_TILING_EXT, EXTMemoryObject.GL_OPTIMAL_TILING_EXT);
            EXTMemoryObject.glTextureStorageMem2DEXT(glTexture, 1, glFormat, width, height, memory, info.offset());
            // AMD's driver may still be using the import after it returned (issue #3): wait until GL is done.
            GL45C.glFinish();
            int error = GL45C.glGetError();
            if (error != 0) {
                throw new IllegalStateException("WEITER: OpenGL could not import " + label + " (GL error " + error + ")");
            }
            return new Interop.SharedTexture(texture, RenderSystem.getDevice().createTextureView(texture), glTexture, memory);
        }
    }

    @Override
    public long[] createSemaphore() {
        VkDevice device = Interop.device().vkDevice();
        try (MemoryStack stack = MemoryStack.stackPush()) {
            VkExportSemaphoreCreateInfo export = VkExportSemaphoreCreateInfo.calloc(stack).sType$Default()
                .handleTypes(VK11.VK_EXTERNAL_SEMAPHORE_HANDLE_TYPE_OPAQUE_FD_BIT);
            VkSemaphoreCreateInfo info = VkSemaphoreCreateInfo.calloc(stack).sType$Default().pNext(export.address());
            LongBuffer semaphore = stack.mallocLong(1);
            check(VK11.vkCreateSemaphore(device, info, null, semaphore), "semaphore");
            VkSemaphoreGetFdInfoKHR fdInfo = VkSemaphoreGetFdInfoKHR.calloc(stack).sType$Default()
                .semaphore(semaphore.get(0)).handleType(VK11.VK_EXTERNAL_SEMAPHORE_HANDLE_TYPE_OPAQUE_FD_BIT);
            IntBuffer fd = stack.mallocInt(1);
            check(KHRExternalSemaphoreFd.vkGetSemaphoreFdKHR(device, fdInfo, fd), "semaphore fd");
            int glSemaphore;
            try {
                glSemaphore = EXTSemaphore.glGenSemaphoresEXT();
                EXTSemaphoreFD.glImportSemaphoreFdEXT(glSemaphore, EXTSemaphoreFD.GL_HANDLE_TYPE_OPAQUE_FD_EXT, fd.get(0));
            } catch (Throwable t) {
                closeHandle(fd.get(0));
                throw t;
            }
            // A successful import hands the fd to OpenGL, so it is not closed here.
            return new long[] {semaphore.get(0), glSemaphore};
        }
    }

    private static void check(int result, String what) {
        if (result != 0) {
            throw new IllegalStateException("WEITER: Vulkan failed to export the " + what + " (" + result + ")");
        }
    }

    /** Only for an fd that was never handed to OpenGL: a successful glImport*FdEXT takes ownership of the fd. */
    @Override
    public void closeHandle(long fd) {
        UNISTD.nclose(0L, (int) fd);
    }
}
