package com.weiter;

import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.backend.vulkan.VulkanDevice;
import java.util.Set;
import org.lwjgl.opengl.GLCapabilities;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.vma.VmaAllocationCreateInfo;
import org.lwjgl.vulkan.VkImageCreateInfo;

/** Platform specific half of {@link Interop}: how Vulkan memory and semaphores are exported to OpenGL. */
public interface InteropImpl {

    boolean supported(VulkanDevice device);

    /** The OpenGL driver exposes the memory object and semaphore import extensions for this platform's handle type. */
    boolean glSupported(GLCapabilities caps);

    /** Vulkan device extensions the game's VkDevice must be created with. */
    Set<String> deviceExtensions();

    void prepareExport(long vma, VkImageCreateInfo image, VmaAllocationCreateInfo allocation, MemoryStack stack);

    Interop.SharedTexture createTexture(String label, int usage, GpuFormat format, int glFormat, int width, int height);

    /** Returns {@code [vkSemaphore, glSemaphore]}. */
    long[] createSemaphore();

    /** CloseHandle on Win32, close(fd) on Linux. */
    void closeHandle(long handle);
}
