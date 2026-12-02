package com.weiter.mixin;

import com.mojang.renderpearl.backend.vulkan.VulkanFeatureSets;
import com.mojang.renderpearl.backend.vulkan.init.FeatureSet;
import com.weiter.Interop;
import java.util.Set;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The game's VkDevice gets the extensions OpenGL needs to share images and semaphores, when the GPU has them. */
@Mixin(VulkanFeatureSets.class)
public class VulkanFeatureSetsMixin {

    // Order 900: before mods that replace the set at RETURN (Sulkan), which ends the method (issue #10).
    @Inject(method = "optionalFeatureSets", order = 900, at = @At("RETURN"))
    private static void weiter$interop(CallbackInfoReturnable<Set<FeatureSet>> cir) {
        // Built here rather than in a static initialiser so Interop is not loaded while mixins are still being applied.
        Set<String> extensions = Interop.deviceExtensions();
        if (!extensions.isEmpty()) {
            cir.getReturnValue().add(new FeatureSet("WEITER OpenGL interop", extensions, Set.of()));
        }
    }
}
