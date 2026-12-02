package com.weiter;

import com.weiter.mixin.FrontendGpuDeviceAccessor;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.mojang.renderpearl.backend.vulkan.VulkanDevice;
import java.util.Set;
import org.lwjgl.opengl.EXTMemoryObject;
import org.lwjgl.opengl.GL45C;
import org.lwjgl.opengl.GLCapabilities;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.vma.VmaAllocationCreateInfo;
import org.lwjgl.vulkan.VkImageCreateInfo;

/**
 * Vulkan images and semaphores that the OpenGL context imports. The images are ordinary RenderPearl textures whose
 * memory comes from a VMA pool of exportable dedicated allocations ({@code VulkanGpuTextureMixin}), so the game samples
 * them like any other texture while Voxy's GL code draws into them. How memory and semaphores cross over is up to the
 * platform's {@link InteropImpl}.
 */
public final class Interop {

    private static final InteropImpl IMPL = isWindows() ? new InteropWin32() : isLinux() ? new InteropLinux() : null;

    /** Set by the impl while a shared texture is created: its image gets exportable memory. */
    static boolean exportNext;

    private Interop() {
    }

    private static boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase().startsWith("windows");
    }

    private static boolean isLinux() {
        return System.getProperty("os.name", "").toLowerCase().contains("linux");
    }

    /** This OS has an interop path at all (the driver may still lack it). */
    public static boolean platformSupported() {
        return IMPL != null;
    }

    /** The game's Vulkan device, or null on another backend. */
    public static VulkanDevice device() {
        return RenderSystem.tryGetDevice() instanceof FrontendGpuDeviceAccessor frontend
            && frontend.weiter$backend() instanceof VulkanDevice vulkan ? vulkan : null;
    }

    /** The device was created with the platform's external memory and semaphore extensions. */
    public static boolean supported() {
        return IMPL != null && IMPL.supported(device());
    }

    /** The OpenGL driver can import this platform's Vulkan memory and semaphores. */
    public static boolean glSupported(GLCapabilities caps) {
        return IMPL != null && IMPL.glSupported(caps);
    }

    /** Vulkan device extensions to request, empty on a platform without interop. */
    public static Set<String> deviceExtensions() {
        return IMPL == null ? Set.of() : IMPL.deviceExtensions();
    }

    public static boolean exportingNext() {
        return exportNext;
    }

    /** Called from VulkanGpuTextureMixin right before vmaCreateImage of a shared texture. */
    public static void prepareExport(long vma, VkImageCreateInfo image, VmaAllocationCreateInfo allocation, MemoryStack stack) {
        IMPL.prepareExport(vma, image, allocation, stack);
    }

    /** A RenderPearl texture whose memory OpenGL sees as {@code glTexture}. */
    public record SharedTexture(GpuTexture texture, GpuTextureView view, int glTexture, int glMemory) {

        public void close() {
            GL45C.glDeleteTextures(glTexture);
            EXTMemoryObject.glDeleteMemoryObjectsEXT(glMemory);
            view.close();
            texture.close();
        }
    }

    public static SharedTexture createTexture(String label, int usage, GpuFormat format, int glFormat, int width, int height) {
        return IMPL.createTexture(label, usage, format, glFormat, width, height);
    }

    /** A binary semaphore both APIs see: {vkSemaphore, glSemaphore}. */
    public static long[] createSemaphore() {
        return IMPL.createSemaphore();
    }
}
