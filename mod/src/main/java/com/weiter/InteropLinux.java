package com.weiter;

import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.backend.vulkan.VulkanDevice;
import it.unimi.dsi.fastutil.ints.Int2LongOpenHashMap;
import java.nio.IntBuffer;
import java.util.Set;
import org.lwjgl.PointerBuffer;
import org.lwjgl.opengl.GLCapabilities;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.linux.UNISTD;
import org.lwjgl.util.vma.Vma;
import org.lwjgl.util.vma.VmaAllocationCreateInfo;
import org.lwjgl.util.vma.VmaPoolCreateInfo;
import org.lwjgl.vulkan.KHRExternalMemoryFd;
import org.lwjgl.vulkan.KHRExternalSemaphoreFd;
import org.lwjgl.vulkan.VK11;
import org.lwjgl.vulkan.VkExportMemoryAllocateInfo;
import org.lwjgl.vulkan.VkExternalMemoryImageCreateInfo;
import org.lwjgl.vulkan.VkImageCreateInfo;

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
        throw new UnsupportedOperationException("Task 4/5");
    }

    @Override
    public long[] createSemaphore() {
        throw new UnsupportedOperationException("Task 4/5");
    }

    /** Only for an fd that was never handed to OpenGL: a successful glImport*FdEXT takes ownership of the fd. */
    @Override
    public void closeHandle(long fd) {
        UNISTD.nclose(0L, (int) fd);
    }
}
